package dev.hop.gps;

import android.app.Application;
import android.app.Instrumentation;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.location.Criteria;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.location.LocationRequest;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * Lives only in a user-selected, debuggable app. No system_server hooks.
 * Supports Android 8–17 (API 26–37) LocationManager APIs and providers (gps, network, fused, passive).
 */
public final class HopModule implements IXposedHookLoadPackage {
    private static final String ACTION = Output.ACTION;
    private static final String PERMISSION = Output.PERMISSION;
    private static final long TTL = 3000;
    private static volatile Location latest;
    private static boolean installed;
    private static final IdentityHashMap<LocationListener, Subscription> subscriptions = new IdentityHashMap<>();

    private static final class Subscription {
        final LocationListener listener;
        final Executor executor;
        final String provider;
        final long interval;
        final float distance;
        volatile boolean active = true;
        Location previous;

        Subscription(LocationListener listener, Executor executor, String provider, long interval, float distance) {
            this.listener = listener;
            this.executor = executor;
            this.provider = provider;
            this.interval = Math.max(0L, interval);
            this.distance = Math.max(0f, distance);
        }

        synchronized void deliver(Location p) {
            if (!active || p == null) return;
            if (previous != null && ((p.getElapsedRealtimeNanos() - previous.getElapsedRealtimeNanos()) / 1_000_000L < interval
                    || previous.distanceTo(p) < distance)) return;
            previous = p;
            Location out = copyFor(p, provider);
            try {
                executor.execute(() -> {
                    if (active && current() != null) listener.onLocationChanged(new Location(out));
                });
            } catch (java.util.concurrent.RejectedExecutionException ignored) {
                active = false;
            }
        }
    }

    private static boolean supportedProvider(Object raw) {
        if (!(raw instanceof String)) return false;
        String name = (String) raw;
        return LocationManager.GPS_PROVIDER.equals(name)
                || LocationManager.NETWORK_PROVIDER.equals(name)
                || LocationManager.PASSIVE_PROVIDER.equals(name)
                || "fused".equals(name);
    }

    private static Location copyFor(Location base, String provider) {
        Location copy = new Location(base);
        copy.setProvider(provider != null ? provider : LocationManager.GPS_PROVIDER);
        return copy;
    }

    private static Location current() {
        Location p = latest;
        if (p == null) return null;
        long age = SystemClock.elapsedRealtime() - p.getElapsedRealtimeNanos() / 1_000_000L;
        return age >= 0 && age < TTL ? p : null;
    }

    private static void clear() {
        latest = null;
        synchronized (subscriptions) {
            for (Subscription s : subscriptions.values()) s.active = false;
            subscriptions.clear();
        }
    }

    private static Executor looperExecutor(Looper loop) {
        Looper target = loop != null ? loop : Looper.myLooper();
        if (target == null) target = Looper.getMainLooper();
        if (target == null) return null;
        Handler h = new Handler(target);
        return h::post;
    }

    private static void safeHook(Class<?> cls, String method, Object... paramTypesAndCallback) {
        try {
            XposedHelpers.findAndHookMethod(cls, method, paramTypesAndCallback);
        } catch (Throwable ignored) {
            // OEM or Android version may omit deprecated or newer overloads; keep other hooks active.
        }
    }

    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {
        ApplicationInfo info = lp.appInfo;
        if (info == null || !lp.isFirstApplication || (info.flags & ApplicationInfo.FLAG_DEBUGGABLE) == 0
                || (info.flags & ApplicationInfo.FLAG_SYSTEM) != 0 || (lp.packageName.equals(BuildConfig.APPLICATION_ID) || lp.packageName.startsWith("dev.hop.gps"))
                || !lp.packageName.equals(lp.processName)) return;
        safeHook(Instrumentation.class, "callApplicationOnCreate", Application.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Application app = (Application) param.args[0];
                if (installed || app == null || !lp.packageName.equals(app.getPackageName())) return;
                installed = true;
                try { install(app); } catch (Throwable failure) { XposedBridge.log(failure); }
            }
        });
    }

    @SuppressWarnings({"unchecked", "deprecation"})
    private static void install(Application app) {
        Handler handler = new Handler(Looper.getMainLooper());
        Runnable timeout = () -> { if (current() == null) clear(); };
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent intent) {
                if (!ACTION.equals(intent.getAction()) || !c.getPackageName().equals(intent.getPackage())) return;
                Location p = intent.getParcelableExtra("position");
                handler.removeCallbacks(timeout);
                if (p == null || p.getExtras() == null || !p.getExtras().getBoolean("hop_test")) {
                    clear();
                    return;
                }
                if (Build.VERSION.SDK_INT >= 31) p.setMock(true);
                latest = p;
                if (current() == null) { clear(); return; }
                handler.postDelayed(timeout, TTL + 50);
                ArrayList<Subscription> copy;
                synchronized (subscriptions) { copy = new ArrayList<>(subscriptions.values()); }
                for (Subscription s : copy) s.deliver(p);
            }
        };
        IntentFilter filter = new IntentFilter(ACTION);
        // Accepts fixes strictly from Hop with its signature permission.
        int flags = Build.VERSION.SDK_INT >= 33 ? Context.RECEIVER_EXPORTED : 0;
        app.registerReceiver(receiver, filter, PERMISSION, handler, flags);

        // 1. Last known location (gps, network, fused, passive)
        safeHook(LocationManager.class, "getLastKnownLocation", String.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Location p = current();
                if (p != null && supportedProvider(param.args[0])) {
                    param.setResult(copyFor(p, (String) param.args[0]));
                }
            }
        });

        // 2. Provider enabled check while active synthetic session is live (helps Wi-Fi-only tablets & OEM quirks)
        safeHook(LocationManager.class, "isProviderEnabled", String.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (current() != null && supportedProvider(param.args[0])) {
                    param.setResult(Boolean.TRUE);
                }
            }
        });

        // 3. getCurrentLocation — API 30 (4-arg) and API 31+ (5-arg with LocationRequest)
        if (Build.VERSION.SDK_INT >= 30) {
            XC_MethodHook currentFix = new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    Location p = current();
                    if (p == null || !supportedProvider(param.args[0])) return;
                    int offset = param.args.length == 5 ? 1 : 0;
                    CancellationSignal signal = (CancellationSignal) param.args[1 + offset];
                    Executor exec = (Executor) param.args[2 + offset];
                    Consumer<Location> consumer = (Consumer<Location>) param.args[3 + offset];
                    if (exec == null || consumer == null) return;
                    Location out = copyFor(p, (String) param.args[0]);
                    exec.execute(() -> {
                        if (signal == null || !signal.isCanceled()) consumer.accept(new Location(out));
                    });
                    param.setResult(null);
                }
            };
            safeHook(LocationManager.class, "getCurrentLocation", String.class,
                    CancellationSignal.class, Executor.class, Consumer.class, currentFix);
            if (Build.VERSION.SDK_INT >= 31) {
                safeHook(LocationManager.class, "getCurrentLocation", String.class, LocationRequest.class,
                        CancellationSignal.class, Executor.class, Consumer.class, currentFix);
            }
        }

        // 4. requestLocationUpdates — all Android 8–16 overloads
        XC_MethodHook subscribeClassic = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Location p = current();
                if (p == null) return;
                String provider;
                long minTime;
                float minDist;
                Executor exec;
                LocationListener listener;

                if (param.args[0] instanceof String) {
                    if (!supportedProvider(param.args[0])) return;
                    provider = (String) param.args[0];
                    minTime = (Long) param.args[1];
                    minDist = (Float) param.args[2];
                    if (param.args.length == 4) {
                        listener = (LocationListener) param.args[3];
                        exec = looperExecutor(null);
                    } else if (param.args[3] instanceof Executor) {
                        exec = (Executor) param.args[3];
                        listener = (LocationListener) param.args[4];
                    } else {
                        listener = (LocationListener) param.args[3];
                        exec = looperExecutor((Looper) param.args[4]);
                    }
                } else {
                    // Criteria-based overloads: (long minTime, float minDist, Criteria, ...)
                    provider = LocationManager.GPS_PROVIDER;
                    minTime = (Long) param.args[0];
                    minDist = (Float) param.args[1];
                    if (param.args[3] instanceof Executor) {
                        exec = (Executor) param.args[3];
                        listener = (LocationListener) param.args[4];
                    } else {
                        listener = (LocationListener) param.args[3];
                        exec = looperExecutor((Looper) param.args[4]);
                    }
                }
                registerSub(param, p, listener, exec, provider, minTime, minDist);
            }
        };

        safeHook(LocationManager.class, "requestLocationUpdates", String.class,
                long.class, float.class, LocationListener.class, subscribeClassic);
        safeHook(LocationManager.class, "requestLocationUpdates", String.class,
                long.class, float.class, LocationListener.class, Looper.class, subscribeClassic);
        safeHook(LocationManager.class, "requestLocationUpdates", long.class, float.class,
                Criteria.class, LocationListener.class, Looper.class, subscribeClassic);
        if (Build.VERSION.SDK_INT >= 30) {
            safeHook(LocationManager.class, "requestLocationUpdates", String.class,
                    long.class, float.class, Executor.class, LocationListener.class, subscribeClassic);
            safeHook(LocationManager.class, "requestLocationUpdates", long.class, float.class,
                    Criteria.class, Executor.class, LocationListener.class, subscribeClassic);
        }
        if (Build.VERSION.SDK_INT >= 31) {
            safeHook(LocationManager.class, "requestLocationUpdates", String.class,
                    LocationRequest.class, Executor.class, LocationListener.class, new XC_MethodHook() {
                        @Override protected void beforeHookedMethod(MethodHookParam param) {
                            Location p = current();
                            if (p == null || !supportedProvider(param.args[0])) return;
                            LocationRequest req = (LocationRequest) param.args[1];
                            Executor exec = (Executor) param.args[2];
                            LocationListener listener = (LocationListener) param.args[3];
                            long interval = req != null ? req.getMinUpdateIntervalMillis() : 0L;
                            float dist = req != null ? req.getMinUpdateDistanceMeters() : 0f;
                            registerSub(param, p, listener, exec, (String) param.args[0], interval, dist);
                        }
                    });
        }

        // 5. Legacy single-shot requestSingleUpdate (Android 8–11 apps)
        XC_MethodHook singleUpdate = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Location p = current();
                if (p == null) return;
                String provider = LocationManager.GPS_PROVIDER;
                if (param.args[0] instanceof String) {
                    if (!supportedProvider(param.args[0])) return;
                    provider = (String) param.args[0];
                }
                LocationListener listener = (LocationListener) param.args[1];
                Executor exec = looperExecutor((Looper) param.args[2]);
                if (listener == null || exec == null) return;
                Location out = copyFor(p, provider);
                param.setResult(null);
                exec.execute(() -> { if (current() != null) listener.onLocationChanged(new Location(out)); });
            }
        };
        safeHook(LocationManager.class, "requestSingleUpdate", String.class,
                LocationListener.class, Looper.class, singleUpdate);
        safeHook(LocationManager.class, "requestSingleUpdate", Criteria.class,
                LocationListener.class, Looper.class, singleUpdate);

        // 6. Unsubscribe
        safeHook(LocationManager.class, "removeUpdates", LocationListener.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                synchronized (subscriptions) {
                    Subscription s = subscriptions.remove(param.args[0]);
                    if (s != null) { s.active = false; param.setResult(null); }
                }
            }
        });
    }

    private static void registerSub(XC_MethodHook.MethodHookParam param, Location fix,
                                    LocationListener listener, Executor exec,
                                    String provider, long interval, float distance) {
        if (listener == null || exec == null) return;
        Subscription s = new Subscription(listener, exec, provider, interval, distance);
        synchronized (subscriptions) {
            Subscription old = subscriptions.put(listener, s);
            if (old != null) old.active = false;
        }
        param.setResult(null);
        s.deliver(fix);
    }
}
