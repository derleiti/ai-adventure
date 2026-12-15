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
        LinearLayout form=new LinearLayout(activity); form.setOrientation(1);
        int pad=(int)(16*activity.getResources().getDisplayMetrics().density);
        form.setPadding(pad,pad,pad,pad);
        TextView status=new TextView(activity);
        status.setText((name.isEmpty()?"Guest — play without registration":"Public gamertag: "+name)
            +"\nOptional fantasy name and public gameplay statistics. Never use your real name. Scores are client-reported.");
        form.addView(status);
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("Online rankings")
            .setView(form).setNegativeButton("Close",null).create();
        String[] labels={"Register / change gamertag","View rankings in game","Revoke registration","Open rankings website"};
        for(int i=0;i<labels.length;i++){
            final int action=i;
            Button button=new Button(activity);button.setText(labels[i]);
            button.setEnabled(i!=2||!name.isEmpty());
            button.setOnClickListener(v->{dialog.dismiss();
                if(action==0)register();
                else if(action==1)rankings();
                else if(action==2)retire();
                else activity.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(BASE)));
            });form.addView(button);
        }
        dialog.show();
    }
    private void rankings(){
        if(busy||!alive())return;
        busy=true;
        worker.execute(()->{
            HttpsURLConnection c=null;
            try{
                c=(HttpsURLConnection)new URL(BASE+"/api/leaderboard").openConnection();
                c.setInstanceFollowRedirects(false);c.setConnectTimeout(8000);c.setReadTimeout(10000);
                if(c.getResponseCode()!=200)throw new IOException("Ranking unavailable");
                JSONObject data;
                try(InputStream in=c.getInputStream()){data=new JSONObject(SaveTransfer.read(in));}
                StringBuilder out=new StringBuilder("Active adventurers: "+data.getInt("active_players")+"\nClient-reported statistics\n");
                JSONObject ranks=data.getJSONObject("rankings");
                for(String metric:new String[]{"rooms","monsters","chapter","party","power"}){
                    out.append("\n").append(metric.toUpperCase(java.util.Locale.ROOT)).append("\n");
                    org.json.JSONArray rows=ranks.getJSONArray(metric);
                    for(int i=0;i<rows.length();i++){
                        JSONObject row=rows.getJSONObject(i);
                        out.append(i+1).append(". ").append(row.getString("name")).append(" — ").append(row.getInt(metric)).append("\n");
                    }
                    if(rows.length()==0)out.append("No entries yet\n");
                }
                String result=out.toString();
                activity.runOnUiThread(()->{busy=false;if(alive())new AlertDialog.Builder(activity).setTitle("Highscores").setMessage(result).setPositiveButton("Close",null).show();});
            }catch(Exception e){activity.runOnUiThread(()->{busy=false;notice("Rankings unavailable. Offline play remains available.");});}
            finally{if(c!=null)c.disconnect();}
        });
    }
    private void register(){
        LinearLayout form=new LinearLayout(activity);form.setOrientation(1);
        EditText first=new EditText(activity),last=new EditText(activity);
        first.setHint("Fantasy first name");last.setHint("Fantasy last name");
        form.addView(first);form.addView(last);
        new AlertDialog.Builder(activity).setTitle("Public adventurer name")
            .setMessage("Changing your name removes the previous ranking and reserves the old name for at least three calendar months. Do not enter your real name.")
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
        new AlertDialog.Builder(activity).setTitle("Revoke public registration?")
            .setMessage("Your public ranking will be removed immediately on server confirmation; the name stays reserved for at least three calendar months.")
            .setNegativeButton("Cancel",null).setPositiveButton("Revoke",(d,w)->{
                if(busy)return;busy=true;String token=prefs.getString("credential","");
                worker.execute(()->{
                    try{post("/api/retire",new JSONObject(),token);prefs.edit().clear().commit();
                        activity.runOnUiThread(()->{busy=false;notice("Registration revoked. Offline play remains available.");});
                    }catch(Exception e){activity.runOnUiThread(()->{busy=false;notice("Revocation not confirmed. Registration may still be active; reconnect and retry.");});}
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
