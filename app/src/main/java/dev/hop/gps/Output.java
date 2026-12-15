package dev.hop.gps;

import android.content.Context;
import android.location.Location;

/** A single transport is selected before a session opens and retained until close. */
abstract class Output {
    static final String ACTION=BuildConfig.APPLICATION_ID+".FIX";
    static final String PERMISSION=BuildConfig.APPLICATION_ID+".SEND_FIX";

    enum Method {
        SMALI("Smali"), LSPOSED("LSPosed");
        final String label;
        Method(String label){this.label=label;}
        static Method read(String name){return LSPOSED.name().equals(name)?LSPOSED:SMALI;}
        Output create(){return this==LSPOSED?new ScopedOutput():new SystemOutput();}
    }
    abstract void open(Context context);
    abstract void publish(Location location);
    abstract void close();
}
