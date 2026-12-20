package dev.hop.gps;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONObject;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.FeatureCollection;
import org.maplibre.geojson.Point;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Fetches and disk-caches OpenStreetMap metro stations (with line colors) and
 * subway entrances (with exit numbers) for the visible viewport.
 * Runs fully in the background with multi-mirror failover and never blocks or
 * flags errors on the base vector map.
 */
final class MetroOverlay {
    interface Callback {
        void onData(FeatureCollection stations, FeatureCollection exits);
    }

    static final double MIN_ZOOM = 11.5;
    private static final double CELL_LAT = 0.04;
    private static final double CELL_LON = 0.06;
    private static final int MAX_CELLS_PER_VIEW = 6;
    private static final long DISK_TTL_MS = 7L * 24L * 3600L * 1000L;
    private static final long RETRY_COOLDOWN_MS = 30_000L;

    private static final String[] ENDPOINTS = {
            "https://overpass.openstreetmap.fr/api/interpreter",
            "https://overpass-api.de/api/interpreter",
            "https://lz4.overpass-api.de/api/interpreter"
    };

    private static final Map<String, String> NAMED_COLORS = new HashMap<>();
    static {
        NAMED_COLORS.put("red", "#e53935");
        NAMED_COLORS.put("crimson", "#d32f2f");
        NAMED_COLORS.put("maroon", "#8e2430");
        NAMED_COLORS.put("blue", "#1e88e5");
        NAMED_COLORS.put("darkblue", "#1565c0");
        NAMED_COLORS.put("navy", "#1a237e");
        NAMED_COLORS.put("lightblue", "#00acc1");
        NAMED_COLORS.put("skyblue", "#29b6f6");
        NAMED_COLORS.put("cyan", "#00acc1");
        NAMED_COLORS.put("turquoise", "#00897b");
        NAMED_COLORS.put("teal", "#00897b");
        NAMED_COLORS.put("green", "#2e7d32");
        NAMED_COLORS.put("darkgreen", "#1b5e20");
        NAMED_COLORS.put("lightgreen", "#7cb342");
        NAMED_COLORS.put("lime", "#7cb342");
        NAMED_COLORS.put("olive", "#827717");
        NAMED_COLORS.put("yellow", "#f9a825");
        NAMED_COLORS.put("gold", "#f9a825");
        NAMED_COLORS.put("amber", "#fb8c00");
        NAMED_COLORS.put("orange", "#f4511e");
        NAMED_COLORS.put("brown", "#6d4c41");
        NAMED_COLORS.put("violet", "#8e24aa");
        NAMED_COLORS.put("purple", "#7b1fa2");
        NAMED_COLORS.put("indigo", "#3949ab");
        NAMED_COLORS.put("magenta", "#c2185b");
        NAMED_COLORS.put("pink", "#d81b60");
        NAMED_COLORS.put("gray", "#607d8b");
        NAMED_COLORS.put("grey", "#607d8b");
        NAMED_COLORS.put("darkgray", "#455a64");
        NAMED_COLORS.put("darkgrey", "#455a64");
        NAMED_COLORS.put("silver", "#78909c");
        NAMED_COLORS.put("black", "#263238");
        NAMED_COLORS.put("coral", "#ff5252");
        NAMED_COLORS.put("salmon", "#ef5350");
        NAMED_COLORS.put("beige", "#a1887f");
    }

    static final class Item {
        final double lat, lon;
        final boolean exit;
        final String label;
        final String color;

        Item(double lat, double lon, boolean exit, String label, String color) {
            this.lat = lat;
            this.lon = lon;
            this.exit = exit;
            this.label = label;
            this.color = color;
        }
    }

    private final File cacheDir;
    private final OkHttpClient http;
    private final String agent;
    private final Callback callback;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newFixedThreadPool(2);
    private final ConcurrentHashMap<String, List<Item>> memory = new ConcurrentHashMap<>();
    private final Set<String> inflight = ConcurrentHashMap.newKeySet();
    private final ConcurrentHashMap<String, Long> failedUntil = new ConcurrentHashMap<>();

    private volatile boolean closed;
    private double lastSouth, lastWest, lastNorth, lastEast;
    private double lastZoom;
    private String lastDefaultColor = "#6729c9";
    private boolean hasViewport;
    private final Runnable scheduledFetch = this::dispatchFetch;

    MetroOverlay(Context context, Callback callback) {
        this.callback = callback;
        Context app = context.getApplicationContext();
        this.cacheDir = new File(app.getCacheDir(), "metro-cache");
        this.agent = "HopGPS/" + BuildConfig.VERSION_NAME + " (" + app.getPackageName() + "; Android)";
        this.http = new OkHttpClient.Builder()
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .callTimeout(12, TimeUnit.SECONDS)
                .build();
    }

    void updateViewport(double south, double west, double north, double east, double zoom, MapStyle style) {
        if (closed) return;
        lastSouth = south;
        lastWest = west;
        lastNorth = north;
        lastEast = east;
        lastZoom = zoom;
        lastDefaultColor = defaultMetroColor(style);
        hasViewport = true;

        if (zoom < MIN_ZOOM) return;
        emitVisible();
        main.removeCallbacks(scheduledFetch);
        main.postDelayed(scheduledFetch, 320);
    }

    void refreshStyle(MapStyle style) {
        lastDefaultColor = defaultMetroColor(style);
        if (hasViewport && lastZoom >= MIN_ZOOM) emitVisible();
    }

    private void dispatchFetch() {
        if (closed || !hasViewport || lastZoom < MIN_ZOOM) return;
        List<int[]> cells = cellsFor(lastSouth, lastWest, lastNorth, lastEast);
        if (cells.size() > MAX_CELLS_PER_VIEW) return;
        long now = SystemClock.uptimeMillis();
        for (int[] cell : cells) {
            String key = cell[0] + "_" + cell[1];
            if (memory.containsKey(key)) continue;
            Long retryAt = failedUntil.get(key);
            if (retryAt != null && now < retryAt) continue;
            if (!inflight.add(key)) continue;
            final int latIdx = cell[0], lonIdx = cell[1];
            io.execute(() -> loadCell(key, latIdx, lonIdx));
        }
    }

    private void loadCell(String key, int latIdx, int lonIdx) {
        try {
            if (closed) return;
            List<Item> fromDisk = readDisk(key);
            if (fromDisk != null) {
                memory.put(key, fromDisk);
                if (!closed) main.post(this::emitVisible);
                return;
            }
            double s = latIdx * CELL_LAT;
            double n = s + CELL_LAT;
            double w = lonIdx * CELL_LON;
            double e = w + CELL_LON;
            String raw = fetchOverpass(s, w, n, e);
            if (raw != null && !closed) {
                List<Item> parsed = parseOverpass(raw);
                writeDisk(key, raw);
                memory.put(key, parsed);
                failedUntil.remove(key);
                main.post(this::emitVisible);
            } else {
                failedUntil.put(key, SystemClock.uptimeMillis() + RETRY_COOLDOWN_MS);
            }
        } catch (Throwable ignored) {
            failedUntil.put(key, SystemClock.uptimeMillis() + RETRY_COOLDOWN_MS);
        } finally {
            inflight.remove(key);
        }
    }

    private String fetchOverpass(double s, double w, double n, double e) {
        String query = String.format(Locale.US,
                "[out:json][timeout:8];("
                        + "node[\"railway\"=\"station\"][\"station\"=\"subway\"](%.4f,%.4f,%.4f,%.4f);"
                        + "node[\"railway\"=\"subway_entrance\"](%.4f,%.4f,%.4f,%.4f);"
                        + ");out body;",
                s, w, n, e, s, w, n, e);
        String encoded;
        try {
            encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name());
        } catch (Exception ex) {
            return null;
        }
        for (String endpoint : ENDPOINTS) {
            if (closed) return null;
            Request req = new Request.Builder()
                    .url(endpoint + "?data=" + encoded)
                    .header("User-Agent", agent)
                    .build();
            try (Response resp = http.newCall(req).execute()) {
                if (!resp.isSuccessful()) continue;
                ResponseBody body = resp.body();
                if (body == null) continue;
                String text = body.string();
                if (text.trim().startsWith("{")) return text;
            } catch (IOException ignored) {
                // Try next Overpass mirror
            }
        }
        return null;
    }

    static List<Item> parseOverpass(String rawJson) {
        ArrayList<Item> out = new ArrayList<>();
        try {
            JSONObject root = new JSONObject(rawJson);
            JSONArray elements = root.optJSONArray("elements");
            if (elements == null) return out;
            for (int i = 0; i < elements.length(); i++) {
                JSONObject el = elements.optJSONObject(i);
                if (el == null) continue;
                double lat = el.optDouble("lat", Double.NaN);
                double lon = el.optDouble("lon", Double.NaN);
                if (!Double.isFinite(lat) || !Double.isFinite(lon)) continue;
                JSONObject tags = el.optJSONObject("tags");
                if (tags == null) continue;
                String railway = tags.optString("railway", "");
                String color = normalizeColor(tags.optString("colour", tags.optString("color", "")));
                if ("subway_entrance".equals(railway)) {
                    String ref = normalizeExitRef(tags.optString("ref", ""));
                    out.add(new Item(lat, lon, true, ref, color));
                } else if ("station".equals(railway)) {
                    String name = tags.optString("name", "");
                    out.add(new Item(lat, lon, false, name, color));
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    static String normalizeExitRef(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.isEmpty()) return "";
        // Strip common verbose prefixes ("Exit 3", "Выход 4", "Sortie 2", "Ausgang B")
        String lower = s.toLowerCase(Locale.ROOT);
        for (String prefix : new String[]{"выход №", "выход ", "exit ", "sortie ", "ausgang ", "salida ", "№", "#"}) {
            if (lower.startsWith(prefix)) {
                s = s.substring(prefix.length()).trim();
                break;
            }
        }
        // Take first token if comma/semicolon-separated (e.g. "1;2" -> "1")
        int sep = s.indexOf(';');
        if (sep > 0) s = s.substring(0, sep).trim();
        if (s.length() > 4) s = s.substring(0, 4);
        return s;
    }

    static String normalizeColor(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.isEmpty()) return "";
        int sep = s.indexOf(';');
        if (sep > 0) s = s.substring(0, sep).trim();
        String lower = s.toLowerCase(Locale.ROOT).replace(" ", "").replace("_", "").replace("-", "");
        if (lower.startsWith("#")) {
            if (lower.length() == 7 && lower.substring(1).matches("[0-9a-f]{6}")) return lower;
            if (lower.length() == 4 && lower.substring(1).matches("[0-9a-f]{3}")) {
                char r = lower.charAt(1), g = lower.charAt(2), b = lower.charAt(3);
                return "#" + r + r + g + g + b + b;
            }
            return "";
        }
        String mapped = NAMED_COLORS.get(lower);
        return mapped != null ? mapped : "";
    }

    private static String defaultMetroColor(MapStyle style) {
        switch (style) {
            case MIRAGE: return "#00b894";
            case ANCHOR: return "#d94816";
            case STROKE: return "#2455ff";
            case SHIFT:  return "#e04614";
            case MOSS:   return "#1b6b45";
            case FLIP:   return "#6b4eff";
            case HOP:
            default:     return "#6729c9";
        }
    }

    private void emitVisible() {
        if (closed || !hasViewport) return;
        List<int[]> cells = cellsFor(lastSouth, lastWest, lastNorth, lastEast);
        List<Feature> stations = new ArrayList<>();
        List<Feature> exits = new ArrayList<>();
        String fallbackColor = lastDefaultColor;

        for (int[] cell : cells) {
            List<Item> list = memory.get(cell[0] + "_" + cell[1]);
            if (list == null || list.isEmpty()) continue;
            for (Item it : list) {
                String col = it.color.isEmpty() ? fallbackColor : it.color;
                Feature f = Feature.fromGeometry(Point.fromLngLat(it.lon, it.lat));
                f.addStringProperty("color", col);
                if (it.exit) {
                    f.addStringProperty("ref", it.label);
                    f.addBooleanProperty("hasRef", !it.label.isEmpty());
                    exits.add(f);
                } else {
                    f.addStringProperty("name", it.label);
                    stations.add(f);
                }
            }
        }
        callback.onData(FeatureCollection.fromFeatures(stations), FeatureCollection.fromFeatures(exits));
    }

    private static List<int[]> cellsFor(double south, double west, double north, double east) {
        ArrayList<int[]> out = new ArrayList<>();
        int sIdx = (int) Math.floor(south / CELL_LAT);
        int nIdx = (int) Math.floor(north / CELL_LAT);
        int wIdx = (int) Math.floor(west / CELL_LON);
        int eIdx = (int) Math.floor(east / CELL_LON);
        if (nIdx - sIdx > 3 || eIdx - wIdx > 3) return out;
        for (int la = sIdx; la <= nIdx; la++) {
            for (int lo = wIdx; lo <= eIdx; lo++) {
                out.add(new int[]{la, lo});
            }
        }
        return out;
    }

    private List<Item> readDisk(String key) {
        File f = new File(cacheDir, key + ".json");
        if (!f.isFile() || System.currentTimeMillis() - f.lastModified() > DISK_TTL_MS) return null;
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[(int) Math.min(f.length(), 1024 * 1024)];
            int off = 0;
            for (int n; off < buf.length && (n = in.read(buf, off, buf.length - off)) != -1; ) off += n;
            return parseOverpass(new String(buf, 0, off, StandardCharsets.UTF_8));
        } catch (IOException ignored) {
            return null;
        }
    }

    private void writeDisk(String key, String raw) {
        if (!cacheDir.isDirectory() && !cacheDir.mkdirs()) return;
        File f = new File(cacheDir, key + ".json");
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(raw.getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
        }
    }

    void close() {
        closed = true;
        main.removeCallbacksAndMessages(null);
        io.shutdownNow();
        http.dispatcher().cancelAll();
    }
}
