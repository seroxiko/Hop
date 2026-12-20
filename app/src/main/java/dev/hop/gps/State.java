package dev.hop.gps;

import android.content.Context;
import android.content.SharedPreferences;
import android.location.Location;
import android.os.SystemClock;
import org.json.JSONArray;
import org.json.JSONException;
import java.util.List;

final class State {
    static Output.Method method=Output.Method.SMALI;
    static boolean scoped(){return method==Output.Method.LSPOSED;}
    static final String DEMO = "com.example.debug";
    static final int DEFAULT_INTERVAL_MS = 250;
    static final int MIN_INTERVAL_MS = 50;
    static final int MAX_INTERVAL_MS = 5000;
    static final Motion m = new Motion();
    static SharedPreferences prefs;
    static boolean running;
    static String target;
    static int intervalMs = DEFAULT_INTERVAL_MS;
    static int clampInterval(int ms) { return Math.max(MIN_INTERVAL_MS, Math.min(MAX_INTERVAL_MS, ms)); }
    private static java.lang.ref.WeakReference<SimulationService> live=new java.lang.ref.WeakReference<>(null);
    static void attach(SimulationService service) { live=new java.lang.ref.WeakReference<>(service); }
    static SimulationService service() { return live.get(); }
    static Runnable listener;
    static void init(Context c) {
        if(prefs!=null) return;
        prefs=c.getApplicationContext().getSharedPreferences("hop",0);
        m.showRoute(false);
        m.route.clear();m.favorites.clear();
        target=prefs.getString("target",DEMO);
        method=Output.Method.read(prefs.getString("method",null));
        m.loop=prefs.getBoolean("loop",false);
        m.speedIndex=prefs.getInt("speed",0);
        intervalMs=clampInterval(prefs.getInt("interval_ms",DEFAULT_INTERVAL_MS));
        for(int i=0;i<3;i++) m.speeds[i]=prefs.getFloat("preset"+i,(float)m.speeds[i]);
        try {
            m.place(new Motion.Point(Double.parseDouble(prefs.getString("lat","55.751244")),
                                   Double.parseDouble(prefs.getString("lon","37.618423"))));
            read("route",m.route); read("favorites",m.favorites);
        } catch(Exception ignored) {}
    }
    static void read(String key,List<Motion.Point> list) throws JSONException {
        JSONArray array=new JSONArray(prefs.getString(key,"[]"));
        for(int i=0;i<array.length() && i<Motion.LIMIT;i++){
            JSONArray p=array.getJSONArray(i);
            list.add(new Motion.Point(p.getDouble(0),p.getDouble(1)));
        }
    }
    static String json(List<Motion.Point> list) {
        JSONArray array=new JSONArray();
        try { for(Motion.Point p:list) array.put(new JSONArray().put(p.lat).put(p.lon)); }
        catch(JSONException e) { throw new IllegalStateException(e); }
        return array.toString();
    }
    static boolean setMethod(Output.Method next){
        if(running || service()!=null)return false;
        method=next;
        prefs.edit().putString("method",method.name()).apply();
        changed();
        return true;
    }
    static void savePosition() {
        prefs.edit().putString("lat",Double.toString(m.fixed.lat)).putString("lon",Double.toString(m.fixed.lon)).apply();
    }
    static void save() {
        savePosition();
        SharedPreferences.Editor ed=prefs.edit()
            .putString("target",target).putBoolean("loop",m.loop).putInt("speed",m.speedIndex)
            .putInt("interval_ms",intervalMs)
            .putString("route",json(m.route)).putString("favorites",json(m.favorites));
        for(int i=0;i<3;i++) ed.putFloat("preset"+i,(float)m.speeds[i]);
        ed.apply();
        changed();
    }
    static void changed() { if(listener!=null) listener.run(); }
    static Location location() {
        Location p=new Location("gps");
        p.setLatitude(m.pos.lat); p.setLongitude(m.pos.lon);
        p.setAccuracy(5); p.setTime(System.currentTimeMillis());
        p.setSpeed(m.routeMode?(float)m.velocity:0f);
        if(m.routeMode && m.velocity>0) p.setBearing((float)m.bearing);
        p.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
        if(android.os.Build.VERSION.SDK_INT>=31) p.setMock(true);
        android.os.Bundle extras = new android.os.Bundle();
        extras.putBoolean("hop_test",true);
        p.setExtras(extras);
        return p;
    }
}
