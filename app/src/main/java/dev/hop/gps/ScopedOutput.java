package dev.hop.gps;

import android.content.Context;
import android.content.Intent;
import android.location.Location;

final class ScopedOutput extends Output {
    private Context context;
    private String target;
    void open(Context c) { context=c; target=State.target; }
    void publish(Location p) {
        context.sendBroadcast(new Intent(Output.ACTION)
            .setPackage(target).addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY)
            .putExtra("position",p));
    }
    void close() { if(context!=null){publish(null);context=null;} }
}
