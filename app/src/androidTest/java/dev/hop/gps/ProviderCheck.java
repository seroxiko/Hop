package dev.hop.gps;

import android.app.Instrumentation;
import android.content.Context;
import android.location.LocationManager;
import android.os.Bundle;
import java.util.HashSet;
import java.util.Set;

/** Device diagnostic. Uses the same access check as the service, without publishing any coordinates. */
public final class ProviderCheck extends Instrumentation {
    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        start();
    }
    @Override public void onStart(){
        Context c=getTargetContext();
        Bundle report=new Bundle();
        report.putString("target",c.getPackageName());
        LocationManager manager=c.getSystemService(LocationManager.class);
        Set<String> initial=new HashSet<>(manager.getAllProviders());
        boolean ok=false;
        try {
            SystemOutput.checkAccess(c);
            report.putString("access","registered_enabled_and_removed");
            ok=true;
        }catch(RuntimeException e){
            report.putString("access",e.getClass().getName()+": "+e.getMessage());
        }
        boolean clean=initial.equals(new HashSet<>(manager.getAllProviders()));
        report.putBoolean("provider_list_restored",clean);
        finish(ok && clean?-1:0,report);
    }
}
