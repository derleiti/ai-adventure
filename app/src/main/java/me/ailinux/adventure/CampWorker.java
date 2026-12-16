package me.ailinux.adventure;

import android.app.*;
import android.content.*;
import androidx.work.*;
import java.io.File;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;

/** A live activity owns the run. Only a cold process may advance a snapshot. */
public final class CampWorker extends Worker {
    private static final String WORK="rolling-camp";
    private static int owners;
    static synchronized void attach(){owners++;}
    static synchronized void detach(){owners=Math.max(0,owners-1);}

    public CampWorker(Context context,WorkerParameters params){super(context,params);}
    static void schedule(Context context,boolean enabled){
        WorkManager manager=WorkManager.getInstance(context);
        if(!enabled){manager.cancelUniqueWork(WORK);return;}
        PeriodicWorkRequest request=new PeriodicWorkRequest.Builder(CampWorker.class,15,TimeUnit.MINUTES)
            .setInitialDelay(15,TimeUnit.MINUTES).build();
        manager.enqueueUniquePeriodicWork(WORK,ExistingPeriodicWorkPolicy.KEEP,request);
    }

    static void notifyPlayer(Context c,String text){
        NotificationManager manager=c.getSystemService(NotificationManager.class);
        if(!manager.areNotificationsEnabled())return;
        manager.createNotificationChannel(new NotificationChannel(WORK,"Rolling camp",NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent open=PendingIntent.getActivity(c,0,new Intent(c,MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE);
        try{
            manager.notify(45,new Notification.Builder(c,WORK).setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("AI Adventure").setContentText(text).setContentIntent(open)
                .setStyle(new Notification.BigTextStyle().bigText(text)).setAutoCancel(true).build());
        }catch(SecurityException ignored){ /* Permission revoked after the check. */ }
    }

    @Override public Result doWork(){
        Context c=getApplicationContext();
        synchronized(CampWorker.class){
            if(owners!=0||isStopped())return Result.success();
            try{
                String run=c.getSharedPreferences("ai-adventure",Context.MODE_PRIVATE).getString("snapshot_run","legacy");
                SnapshotStore store=new SnapshotStore(new File(c.getFilesDir(),"snapshots/"+run));
                java.util.List<File> files=store.list();
                if(files.isEmpty())return Result.success();
                JSONObject data=store.read(files.get(0));
                GameState g=SaveTransfer.parse(data.toString());
                if(!g.camp.autopilot){schedule(c,false);return Result.success();}
                String msg;
                if(data.optBoolean("generatingDungeon")||!data.optString("pendingLine").isEmpty()){
                    g.camp.autopilot=false;
                    msg="Autopilot paused. Return to finish the conversation or dungeon.";
                }else msg=g.backgroundStep();
                g.recordJournal(msg,Journal.STORY);
                data.put("game",new JSONObject(g.toJson()));
                SaveTransfer.parse(data.toString());
                if(isStopped())return Result.success();
                store.save(data);
                notifyPlayer(c,msg);
                if(!g.camp.autopilot)schedule(c,false);
                return Result.success();
            }catch(Exception ex){
                notifyPlayer(c,"Autopilot paused. Check the latest save.");
                schedule(c,false);
                return Result.failure();
            }
        }
    }
}