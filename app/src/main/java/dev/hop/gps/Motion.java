package dev.hop.gps;

import java.util.ArrayList;
import java.util.Locale;

final class Motion {
    static final double R = 6371008.8;
    static final int LIMIT = 5000;
    static final class Point {
        final double lat, lon;
        Point(double lat, double lon) {
            if (!(Math.abs(lat) <= 90 && Math.abs(lon) <= 180)) throw new IllegalArgumentException("Coordinates out of range");
            this.lat = lat; this.lon = lon;
        }
        String label() { return String.format(Locale.US, "%.6f, %.6f", lat, lon); }
        double distance(Point b) {
            double u = Math.sin(Math.toRadians(b.lat - lat) / 2);
            double v = Math.sin(Math.toRadians(b.lon - lon) / 2);
            double h = u*u + Math.cos(Math.toRadians(lat))*Math.cos(Math.toRadians(b.lat))*v*v;
            return 2*R*Math.asin(Math.sqrt(Math.min(1, h)));
        }
        double heading(Point b) {
            double a = Math.toRadians(lat), c = Math.toRadians(b.lat), d = Math.toRadians(b.lon - lon);
            return (360 + Math.toDegrees(Math.atan2(Math.sin(d)*Math.cos(c),
                    Math.cos(a)*Math.sin(c) - Math.sin(a)*Math.cos(c)*Math.cos(d)))) % 360;
        }
        Point move(double angle, double meters) {
            double a = Math.toRadians(lat), b = Math.toRadians(angle), d = meters/R;
            double n = Math.sin(a)*Math.cos(d) + Math.cos(a)*Math.sin(d)*Math.cos(b);
            double phi = Math.asin(Math.max(-1, Math.min(1,n)));
            double lambda = Math.atan2(Math.sin(b)*Math.sin(d)*Math.cos(a),
                    Math.cos(d) - Math.sin(a)*Math.sin(phi));
            return new Point(Math.toDegrees(phi), (lon + Math.toDegrees(lambda) + 540)%360 - 180);
        }
    }
    Point pos = new Point(55.751244, 37.618423);
    Point fixed = pos;
    boolean routeMode;
    final ArrayList<Point> route = new ArrayList<>();
    final ArrayList<Point> favorites = new ArrayList<>();
    final double[] speeds = {5, 15, 50};
    int speedIndex, next = -1;
    boolean loop, paused;
    double bearing, velocity;

    void stopRoute() { next = -1; paused = false; velocity = 0; bearing = 0; }
    void showRoute(boolean enabled) {
        stopRoute();
        routeMode=enabled;
        pos=enabled && !route.isEmpty()?route.get(0):fixed;
    }
    void place(Point p) {
        stopRoute();
        pos=p;
        if(!routeMode) fixed=p;
    }
    void play() {
        if (route.size() < 2) return;
        showRoute(true);
        next = 1;
    }
    void togglePause() { if (next >= 0) { paused = !paused; velocity = 0; } }
    double length() {
        double d=0;
        for(int i=1;i<route.size();i++) d+=route.get(i-1).distance(route.get(i));
        if(loop && route.size()>1) d+=route.get(route.size()-1).distance(route.get(0));
        return d;
    }
    void tick(double seconds) {
        velocity=0;
        if (!routeMode) { pos=fixed; bearing=0; return; }
        if (next<0 || paused || !(seconds>0)) return;
        double max = speeds[speedIndex]/3.6;
        double left = max*seconds;
        int emptyLegs=0;
        while (next >= 0 && left > 0) {
            Point goal=route.get(next);
            double d=pos.distance(goal);
            if (d>0.00001) {
                bearing=pos.heading(goal);
                velocity=max;
                if(d>left){ pos=pos.move(bearing,left); break; }
                left-=d;
                emptyLegs=0;
            } else if (++emptyLegs > route.size()) { stopRoute(); break; }
            pos=goal;
            if (++next==route.size()) {
                if (loop) next=0;
                else stopRoute();
            }
        }
    }
}
