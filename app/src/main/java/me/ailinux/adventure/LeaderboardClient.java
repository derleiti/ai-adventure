package me.ailinux.adventure;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.widget.*;
import org.json.JSONObject;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.io.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

final class LeaderboardClient {
    static final String BASE="https://aiadventure.ailinux.me";
    private final Activity activity;
    private final SharedPreferences prefs;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private boolean busy, closed;
    private long lastSubmit;
    LeaderboardClient(Activity a) {
        activity=a; prefs=a.getSharedPreferences("adventure-ranking",0);
    }
    void close(){closed=true;worker.shutdownNow();}
    private boolean alive(){return !closed&&!activity.isFinishing()&&!activity.isDestroyed();}
    private JSONObject post(String path,JSONObject body,String credential)throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)new URL(BASE+path).openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(8000);c.setReadTimeout(10000);
        c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");
        if(!credential.isEmpty())c.setRequestProperty("Authorization","Bearer "+credential);
        try{
            try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes("UTF-8"));}
            if(c.getResponseCode()!=200)throw new IOException("Ranking request rejected");
            try(InputStream in=c.getInputStream()){return new JSONObject(SaveTransfer.read(in));}
        }finally{c.disconnect();}
    }
    private void notice(String message){
        if(alive())new AlertDialog.Builder(activity).setMessage(message).setPositiveButton("OK",null).show();
    }
    void settings(){
        if(busy||!alive())return;
        String name=prefs.getString("name","");
        new AlertDialog.Builder(activity).setTitle("Online rankings")
            .setMessage((name.isEmpty()?"Not registered":"Active name: "+name)
                +"\nOptional public fantasy name and gameplay records. Statistics are client-reported, not cheat-proof.")
            .setItems(new String[]{"Register / change name","Open rankings","Retire name"},(d,i)->{
                if(i==0)register();
                else if(i==1)activity.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(BASE)));
                else retire();
            }).setNegativeButton("Close",null).show();
    }
    private void register(){
        LinearLayout form=new LinearLayout(activity);form.setOrientation(1);
        EditText first=new EditText(activity),last=new EditText(activity);
        first.setHint("Fantasy first name");last.setHint("Fantasy last name");
        form.addView(first);form.addView(last);
        new AlertDialog.Builder(activity).setTitle("Public adventurer name")
            .setMessage("Changing your name removes the previous ranking and reserves the old name for 90 days. Do not enter your real name.")
            .setView(form).setNegativeButton("Cancel",null).setPositiveButton("Register",(d,w)->{
                if(busy)return;busy=true;
                String f=first.getText().toString(),l=last.getText().toString(),token=prefs.getString("credential","");
                worker.execute(()->{
                    try{
                        JSONObject result=post("/api/register",new JSONObject().put("first",f).put("last",l),token);
                        if(!prefs.edit().putString("name",result.getString("name")).putString("credential",result.getString("token")).commit())throw new IOException("Local storage unavailable");
                        activity.runOnUiThread(()->{busy=false;lastSubmit=0;notice("Name registered. Progress will appear after gameplay.");});
                    }catch(Exception e){activity.runOnUiThread(()->{busy=false;notice("Name unavailable or ranking server offline.");});}
                });
            }).show();
    }
    private void retire(){
        if(prefs.getString("credential","").isEmpty())return;
        new AlertDialog.Builder(activity).setTitle("Retire public name?")
            .setMessage("Your ranking will be removed; the name is reserved for 90 days.")
            .setNegativeButton("Cancel",null).setPositiveButton("Retire",(d,w)->{
                if(busy)return;busy=true;String token=prefs.getString("credential","");
                worker.execute(()->{
                    try{post("/api/retire",new JSONObject(),token);prefs.edit().clear().commit();
                        activity.runOnUiThread(()->{busy=false;notice("Name retired.");});
                    }catch(Exception e){activity.runOnUiThread(()->{busy=false;notice("Retirement failed; retry later.");});}
                });
            }).show();
    }
    void submit(GameState g){
        String token=prefs.getString("credential","");
        long now=android.os.SystemClock.elapsedRealtime();
        if(token.isEmpty()||busy||closed||(lastSubmit!=0&&now-lastSubmit<60000))return;
        final JSONObject data=new JSONObject();
        try{data.put("rooms",g.roomsCompleted).put("monsters",g.monstersDefeated).put("chapter",g.chapter)
            .put("party",g.partySize()).put("power",g.partyPower());}catch(Exception e){return;}
        busy=true;lastSubmit=now;
        worker.execute(()->{
            try{post("/api/stats",data,token);}catch(Exception ignored){}
            activity.runOnUiThread(()->busy=false);
        });
    }
}
