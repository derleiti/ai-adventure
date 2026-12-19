package me.ailinux.adventure;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.ScrollView;
import android.widget.TextView;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

final class GithubUpdater {
    private final Activity activity;
    private final Runnable saveBeforeInstall;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private boolean busy, closed;
    private AlertDialog activeDialog;
    GithubUpdater(Activity activity,Runnable saveBeforeInstall){
        this.activity=activity;this.saveBeforeInstall=saveBeforeInstall;
    }
    private boolean alive(){return !closed&&!activity.isFinishing()&&!activity.isDestroyed();}
    void close(){closed=true;worker.shutdownNow();if(activeDialog!=null){activeDialog.dismiss();activeDialog=null;}}
    // Exactly one updater dialog at a time. Only the body scrolls; native
    // AlertDialog buttons remain outside the scrollable content.
    private void showDialog(String title,String message,String negative,
                            String positive,Runnable action){
        if(!alive())return;
        if(activeDialog!=null){activeDialog.dismiss();activeDialog=null;}
        ScrollView scroll=new ScrollView(activity);
        scroll.setFillViewport(false);
        TextView body=new TextView(activity);
        int pad=(int)(20*activity.getResources().getDisplayMetrics().density);
        body.setPadding(pad,pad,pad,pad);
        body.setTextSize(16);
        body.setText(message);
        body.setTextIsSelectable(true);
        scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        AlertDialog.Builder builder=new AlertDialog.Builder(activity)
            .setTitle(title).setView(scroll);
        if(negative!=null)builder.setNegativeButton(negative,null);
        builder.setPositiveButton(positive,(d,w)->{
            d.dismiss();
            if(action!=null&&alive())action.run();
        });
        AlertDialog dialog=builder.create();
        activeDialog=dialog;
        dialog.setOnDismissListener(d->{if(activeDialog==dialog)activeDialog=null;});
        dialog.show();
    }
    private void notice(String title,String message){
        showDialog(title,message,null,"OK",null);
    }
    private long installedCode() throws Exception {
        return code(activity.getPackageManager().getPackageInfo(activity.getPackageName(),0));
    }
    private static long code(PackageInfo p){
        return Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode;
    }
    private static HttpsURLConnection connect(String address) throws Exception {
        URL url=new URL(address);
        for(int i=0;i<6;i++){
            if(!"https".equals(url.getProtocol())||!UpdateInfo.allowedHost(url.getHost())
                ||url.getUserInfo()!=null||(url.getPort()!=-1&&url.getPort()!=443))throw new IOException("Untrusted update URL");
            HttpsURLConnection c=(HttpsURLConnection)url.openConnection();
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(30000);
            c.setRequestProperty("User-Agent","AIAdventure-Updater");
            c.setRequestProperty("Accept-Encoding","identity");
            int status=c.getResponseCode();
            if(status>=300&&status<400){
                String target=c.getHeaderField("Location");c.disconnect();
                if(target==null)throw new IOException("Missing redirect");
                url=new URL(url,target);continue;
            }
            if(status!=200){c.disconnect();throw new IOException("GitHub HTTP "+status);}
            return c;
        }
        throw new IOException("Too many redirects");
    }
    private static String text(String address) throws Exception{
        HttpsURLConnection c=connect(address);
        try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];int n;
            while((n=in.read(buf))!=-1){if(out.size()+n>1024*1024)throw new IOException("Metadata too large");out.write(buf,0,n);}
            return out.toString("UTF-8");
        }finally{c.disconnect();}
    }
    void checkOnResume(SharedPreferences preferences){
        long now=System.currentTimeMillis();
        if(busy||!alive()||activeDialog!=null||!UpdateCheckPolicy.due(
                preferences.getBoolean(UpdateCheckPolicy.ENABLED,false),
                preferences.getLong(UpdateCheckPolicy.LAST_ATTEMPT,0L),now))return;
        // Count failed attempts as well: offline starts must not hammer GitHub.
        preferences.edit().putLong(UpdateCheckPolicy.LAST_ATTEMPT,now).apply();
        check(true);
    }
    void check(){
        if(busy && alive()){
            android.widget.Toast.makeText(activity,"Update check or download already running.",android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        check(false);
    }
    private void check(boolean automatic){
        if(busy||!alive()||activeDialog!=null)return;
        busy=true;
        worker.execute(()->{
            try{
                JSONObject release=new JSONObject(text("https://api.github.com/repos/"+UpdateInfo.REPO+"/releases/latest"));
                if(release.optBoolean("draft")||release.optBoolean("prerelease"))throw new IOException("No stable release");
                String tag=release.getString("tag_name");
                UpdateInfo info=UpdateInfo.parse(tag,new JSONObject(text(UpdateInfo.assetUrl(tag,UpdateInfo.METADATA))));
                long current=installedCode();
                activity.runOnUiThread(()->{
                    busy=false;if(!alive())return;
                    if(automatic){
                        if(info.newer(current) && activity.hasWindowFocus()){
                            android.widget.Toast.makeText(activity,
                                "AI Adventure "+info.version+" is available. See Game settings.",
                                android.widget.Toast.LENGTH_LONG).show();
                        }
                        return; // Foreground metadata check only: never download or install.
                    }
                    if(!info.newer(current)){notice("Updates","You already have the latest version.");return;}
                    String notes=release.optString("body","");
                    if(notes.length()>4000)notes=notes.substring(0,4000)+"…";
                    showDialog("Update "+info.version,
                        "Build "+current+" → "+info.code+"\nDownload "+String.format(java.util.Locale.ROOT,"%.1f MiB",info.size/1048576.0)+"\n\n"+notes,
                        "Cancel","Download",()->download(info));
                });
            }catch(Exception e){activity.runOnUiThread(()->{
                busy=false;
                if(!automatic)notice("Update check","No verified release available. "+safeError(e));
            });}
        });
    }
    private static String safeError(Exception e){
        return e instanceof IOException?e.getMessage():"Update verification failed.";
    }
    private void download(UpdateInfo info){
        if(busy||!alive())return;
        if(!activity.getPackageManager().canRequestPackageInstalls()){
            showDialog("Allow app updates",
                "Android requires permission to install updates from AI Adventure. Enable it, then check for updates again.",
                "Cancel","Settings",()->activity.startActivity(
                    new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+activity.getPackageName()))));
            return;
        }
        busy=true;
        android.widget.Toast.makeText(activity,"Downloading and verifying update…",android.widget.Toast.LENGTH_LONG).show();
        worker.execute(()->{
            File temp=null;
            try{
                temp=File.createTempFile("update-",".apk",activity.getCacheDir());
                HttpsURLConnection c=connect(UpdateInfo.assetUrl(info.tag,UpdateInfo.APK));
                MessageDigest digest=MessageDigest.getInstance("SHA-256");
                long size=0;
                try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(temp)){
                    byte[] buf=new byte[32768];int n;
                    while((n=in.read(buf))!=-1){
                        if(Thread.currentThread().isInterrupted())throw new IOException("Download cancelled");
                        size+=n;if(size>info.size)throw new IOException("APK exceeds expected size");
                        digest.update(buf,0,n);out.write(buf,0,n);
                    }
                    out.getFD().sync();
                }finally{c.disconnect();}
                StringBuilder hash=new StringBuilder();for(byte b:digest.digest())hash.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
                if(size!=info.size||!info.sha256.equals(hash.toString()))throw new IOException("APK checksum mismatch");
                verifyPackage(temp,info);
                Files.move(temp.toPath(),UpdateApkProvider.file(activity).toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
                activity.runOnUiThread(()->{
                    busy=false;if(!alive())return;
                    showDialog("Update verified",
                        "Install "+info.version+"? Your adventure is saved before Android opens the installer.",
                        "Later","Install",()->install());
                });
            }catch(Exception e){activity.runOnUiThread(()->{busy=false;notice("Update failed",safeError(e));});}
            finally{if(temp!=null)temp.delete();}
        });
    }
    private void verifyPackage(File apk,UpdateInfo info)throws Exception{
        PackageManager pm=activity.getPackageManager();
        int flags=Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
        PackageInfo installed=pm.getPackageInfo(activity.getPackageName(),flags);
        PackageInfo candidate=pm.getPackageArchiveInfo(apk.getAbsolutePath(),flags);
        if(candidate==null||!installed.packageName.equals(candidate.packageName)||code(candidate)!=info.code
            ||!info.version.equals(candidate.versionName)||!info.newer(code(installed)))throw new IOException("Wrong APK package or version");
        Signature[] a=signers(installed),b=signers(candidate);
        if(a==null||b==null||a.length==0||b.length==0||!new HashSet<>(Arrays.asList(a)).equals(new HashSet<>(Arrays.asList(b))))
            throw new IOException("APK signature differs. Export your adventure before switching signing keys.");
    }
    private static Signature[] signers(PackageInfo info){
        return Build.VERSION.SDK_INT>=28?(info.signingInfo==null?null:info.signingInfo.getApkContentsSigners()):info.signatures;
    }
    private void install(){
        if(!alive())return;
        try{
            saveBeforeInstall.run();
            Intent intent=new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(UpdateApkProvider.URI,UpdateApkProvider.MIME);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.setClipData(android.content.ClipData.newRawUri("APK",UpdateApkProvider.URI));
            activity.startActivity(intent);
        }catch(Exception e){notice("Install failed","Android could not open the installer.");}
    }
}
