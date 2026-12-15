package dev.hop.probe;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.location.Location;
import android.location.LocationManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;

public final class ProbeActivity extends Activity {
    private final Handler h=new Handler(Looper.getMainLooper());
    private TextView status,coords;
    private long ticks;
    private TextView text(LinearLayout box,int size,int color,String text) {
        TextView t=new TextView(this);
        t.setTextSize(size); t.setTextColor(color); t.setText(text);
        t.setPadding(0,16,0,16); box.addView(t);
        return t;
    }
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL); box.setGravity(android.view.Gravity.CENTER_VERTICAL);
        int d=(int)(getResources().getDisplayMetrics().density*26);
        box.setPadding(d,d,d,d); box.setBackgroundColor(0xff0c161c);
        text(box,14,0xff6fe4bf,getString(R.string.probe_header));
        status=text(box,26,0xfff0f8f6,getString(R.string.probe_waiting));
        coords=text(box,20,0xffa7bfcb,"");
        text(box,15,0xffa7bfcb,getString(R.string.probe_info));
        android.widget.ScrollView scroll=new android.widget.ScrollView(this);
        scroll.setFillViewport(true);scroll.setBackgroundColor(0xff0c161c);
        scroll.addView(box);setContentView(scroll);
    }
    final Runnable sample=new Runnable(){
        // This is a negative-permission test. Only a synthetic fix can succeed.
        // A stock Android SecurityException is the expected idle state.
        @android.annotation.SuppressLint("MissingPermission")
        @Override public void run(){
            Location p=null;
            try { p=getSystemService(LocationManager.class).getLastKnownLocation("gps"); }
            catch(SecurityException ignored) {}
            if(p!=null && p.getExtras()!=null && p.getExtras().getBoolean("hop_test")){
                status.setText(getString(R.string.probe_working));
                coords.setText(String.format(Locale.US,getString(R.string.probe_coords_fmt),
                        p.getLatitude(),p.getLongitude(),p.getSpeed()*3.6,p.getBearing(),++ticks));
            } else {
                status.setText(getString(R.string.probe_waiting_coords));
                coords.setText(getString(R.string.probe_hint));
            }
            h.postDelayed(this,500);
        }
    };
    @Override protected void onResume(){ super.onResume(); h.post(sample); }
    @Override protected void onPause(){ h.removeCallbacks(sample); super.onPause(); }
}
