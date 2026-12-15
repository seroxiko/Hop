package dev.hop.gps;

import android.content.Context;
import android.location.Location;
import android.location.LocationManager;
import android.location.provider.ProviderProperties;
import android.os.Build;
import java.util.UUID;

/** All operations go through Android's public test-provider API. */
final class SystemOutput extends Output {
    private static final String GPS=LocationManager.GPS_PROVIDER;
    private static final String NETWORK=LocationManager.NETWORK_PROVIDER;
    private LocationManager manager;
    private boolean gpsAdded,networkAdded;

    private static boolean present(LocationManager lm,String name){
        if(Build.VERSION.SDK_INT>=31)return lm.hasProvider(name);
        return lm.getAllProviders().contains(name);
    }

    // Some releases ignore a refused registration without throwing. Require a real,
    // new provider that can be enabled and removed. Do not send a position here.
    static void checkAccess(Context c) {
        String deniedMsg=c.getString(R.string.err_mock_denied);
        LocationManager lm=c.getSystemService(LocationManager.class);
        if(lm==null)throw new IllegalStateException(c.getString(R.string.err_no_location_service));
        if(Build.VERSION.SDK_INT>=28 && !lm.isLocationEnabled())
            throw new IllegalStateException(c.getString(R.string.err_enable_location));
        String name="hop_check_"+UUID.randomUUID().toString().replace("-","");
        if(present(lm,name))throw new IllegalStateException(c.getString(R.string.err_retry_check));
        try {
            register(lm,name);
            if(!present(lm,name))throw new SecurityException(deniedMsg);
            lm.setTestProviderEnabled(name,true);
            if(!lm.isProviderEnabled(name))throw new SecurityException(deniedMsg);
        } catch(SecurityException denied) {
            throw new SecurityException(deniedMsg,denied);
        } finally {
            if(present(lm,name)){
                lm.removeTestProvider(name);
                if(present(lm,name))throw new IllegalStateException(c.getString(R.string.err_remove_temp_failed));
            }
        }
    }

    void open(Context c) {
        checkAccess(c);
        manager=c.getSystemService(LocationManager.class);
        // Decide before registering anything. Do not introduce a network provider
        // on GPS-only devices or enable a source the user has turned off.
        boolean useNetwork=present(manager,NETWORK) && manager.isProviderEnabled(NETWORK);
        try {
            register(manager,GPS);
            gpsAdded=true;
            enable(c,GPS);
            if(useNetwork){
                register(manager,NETWORK);
                networkAdded=true;
                enable(c,NETWORK);
            }
        } catch(RuntimeException failure){
            try {close();} catch(RuntimeException cleanup){failure.addSuppressed(cleanup);}
            throw failure;
        }
    }

    private void enable(Context c,String name){
        manager.setTestProviderEnabled(name,true);
        if(!manager.isProviderEnabled(name))
            throw new IllegalStateException(c.getString(R.string.err_enable_provider_failed,name));
    }

    private static void register(LocationManager lm,String name){
        try {
            addProvider(lm,name);
        } catch(IllegalArgumentException stale) {
            // Recover if an OEM battery manager killed the app while a test provider was still registered.
            try { lm.removeTestProvider(name); } catch(RuntimeException ignored) {}
            addProvider(lm,name);
        }
    }
    private static void addProvider(LocationManager lm,String name){
        if(Build.VERSION.SDK_INT>=31){
            ProviderProperties props=new ProviderProperties.Builder()
                .setHasNetworkRequirement(NETWORK.equals(name)).setHasSatelliteRequirement(!NETWORK.equals(name))
                .setHasSpeedSupport(true).setHasBearingSupport(true)
                .setPowerUsage(ProviderProperties.POWER_USAGE_LOW)
                .setAccuracy(ProviderProperties.ACCURACY_FINE).build();
            lm.addTestProvider(name,props);
        }else legacyProvider(lm,name);
    }
    @SuppressWarnings("deprecation")
    @android.annotation.SuppressLint("WrongConstant")
    private static void legacyProvider(LocationManager lm,String name) {
        boolean network=NETWORK.equals(name);
        lm.addTestProvider(name,network,!network,false,false,false,true,true,
                android.location.Criteria.POWER_LOW,android.location.Criteria.ACCURACY_FINE);
    }
    void publish(Location p) {
        manager.setTestProviderLocation(GPS,p);
        if(networkAdded){
            // Preserve the timestamp, accuracy and mock flag of this exact fix.
            Location network=new Location(p);
            network.setProvider(NETWORK);
            manager.setTestProviderLocation(NETWORK,network);
        }
    }
    void close() {
        try {
            if(networkAdded){
                manager.removeTestProvider(NETWORK);
                networkAdded=false;
            }
        } finally {
            if(gpsAdded){
                manager.removeTestProvider(GPS);
                gpsAdded=false;
            }
        }
    }
}
