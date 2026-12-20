package dev.hop.gps;

import android.app.*;
import android.content.Context;
import android.content.Intent;
import android.os.*;
import static dev.hop.gps.Ui.*;

public final class SimulationService extends Service {
    private static final String STOP="stop";
    private final Handler h=new Handler(Looper.getMainLooper());
    private Output output;
    static final int INTERVAL_MS=State.DEFAULT_INTERVAL_MS;
    private long last;
    private boolean closed;
    @Override protected void attachBaseContext(Context base){super.attachBaseContext(AppLocale.wrap(base));}
    @Override public IBinder onBind(Intent intent){return null;}

    @Override public void onCreate(){super.onCreate(); State.init(this);}
    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        if(intent==null || STOP.equals(intent.getAction())) { finishSession();return START_NOT_STICKY; }
        if(State.running)return START_NOT_STICKY;
        closed=false;
        try {
            if(State.m.routeMode && (State.m.route.size()<2 || State.m.length()<=.01))
                throw new IllegalArgumentException(getString(R.string.toast_need_two_different_short));
            Output.Method method=State.method;
            NotificationManager nm=getSystemService(NotificationManager.class);
            if(nm!=null) nm.createNotificationChannel(new NotificationChannel("simulation",getString(R.string.notif_channel_name),NotificationManager.IMPORTANCE_LOW));
            PendingIntent main=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE);
            PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,SimulationService.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE);
            Notification n=new Notification.Builder(this,"simulation")
                .setSmallIcon(R.drawable.ic_stat).setContentTitle(getString(State.m.routeMode?R.string.notif_title_route:R.string.notif_title_fixed))
                .setContentText(method==Output.Method.LSPOSED?getString(R.string.notif_text_lsposed,State.target):getString(R.string.notif_text_smali))
                .setContentIntent(main).setOngoing(true)
                .addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,getString(R.string.notif_action_stop),stop).build())
                .build();
            if(Build.VERSION.SDK_INT>=34) startForeground(17,n,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(17,n);
            output=method.create();
            output.open(this);
            State.attach(this); State.running=true;
            if(State.m.routeMode) State.m.play();
            else State.m.showRoute(false);
            last=SystemClock.elapsedRealtime();
            tick.run();
            if(State.running && !State.m.routeMode)State.changed();
        } catch(RuntimeException e) { fail(e); }
        return START_NOT_STICKY;
    }
    private void fail(RuntimeException e) {
        toast(this,getString(R.string.toast_gps_failed,e.getMessage()==null?getString(R.string.toast_default_check_settings):e.getMessage()));
        finishSession();
    }
    // Called on the main thread after the user confirms a new fixed point.
    void refreshFixed(){
        if(closed || State.m.routeMode)return;
        h.removeCallbacks(tick);
        tick.run();
    }
    private final Runnable tick=new Runnable() {
        public void run(){
            if(closed)return;
            long now=SystemClock.elapsedRealtime();
            State.m.tick(Math.min(5.0,Math.max(0.0,(now-last)/1000d))); last=now;
            try { output.publish(State.location()); }
            catch(RuntimeException e) { fail(e);return; }
            if(State.m.routeMode) State.changed();
            h.postDelayed(this,State.intervalMs);
        }
    };
    void finishSession(){
        release();stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
    }
    private void release(){
        if(closed)return;
        closed=true; h.removeCallbacks(tick);
        Output session=output;output=null;
        try {if(session!=null)session.close();}catch(RuntimeException e){ toast(this,getString(R.string.toast_check_mock_off)); }
        State.running=false; State.attach(null); State.m.stopRoute();State.save();
    }
    @Override public void onDestroy(){release();super.onDestroy();}
}
