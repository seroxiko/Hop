package dev.hop.gps;

import android.content.Context;
import android.content.res.AssetManager;
import android.os.SystemClock;

import org.maplibre.android.module.http.HttpRequestUtil;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import okhttp3.Cache;
import okhttp3.Dispatcher;
import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Configures MapLibre's OkHttp stack with:
 * - OSM-compliant User-Agent
 * - Zero-latency local APK asset serving for bundled Latin/Cyrillic SDF glyphs
 * - Automatic failover between vector.openstreetmap.org and tiles.versatiles.org (same Shortbread v1 schema)
 */
final class MapNet {
    interface Listener {
        void onTileResult(boolean ok);
    }

    private static final String OSM_PREFIX = "https://vector.openstreetmap.org/shortbread_v1/";
    private static final String VT_PREFIX = "https://tiles.versatiles.org/tiles/osm/";
    private static final String GLYPH_PREFIX = "https://tiles.versatiles.org/assets/glyphs/";
    private static final MediaType PBF = MediaType.get("application/x-protobuf");

    private static volatile boolean installed;
    private static volatile long primaryBlockedUntil;
    private static volatile Listener listener;

    private MapNet() {}

    static void setListener(Listener next) {
        listener = next;
    }

    static void clearListener(Listener expected) {
        if (listener == expected) listener = null;
    }

    static void resetFailover() {
        primaryBlockedUntil = 0;
    }

    static synchronized void install(Context context) {
        if (installed) return;
        Context app = context.getApplicationContext();
        String agent = "HopGPS/" + BuildConfig.VERSION_NAME + " (" + app.getPackageName() + "; Android)";
        AssetManager assets = app.getAssets();

        Dispatcher dispatcher = new Dispatcher();
        dispatcher.setMaxRequests(32);
        dispatcher.setMaxRequestsPerHost(6);

        OkHttpClient client = new OkHttpClient.Builder()
                .dispatcher(dispatcher)
                .cache(new Cache(new File(app.getCacheDir(), "map-http"), 64L * 1024 * 1024))
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .callTimeout(15, TimeUnit.SECONDS)
                .addInterceptor(new SmartMapInterceptor(assets, agent))
                .build();

        HttpRequestUtil.setOkHttpClient(client);
        installed = true;
    }

    private static final class SmartMapInterceptor implements Interceptor {
        private final AssetManager assets;
        private final String agent;

        SmartMapInterceptor(AssetManager assets, String agent) {
            this.assets = assets;
            this.agent = agent;
        }

        @Override public Response intercept(Chain chain) throws IOException {
            Request original = chain.request();
            String url = original.url().toString();

            // 1. Serve bundled Latin/Cyrillic/Punctuation SDF glyphs directly from APK assets in 0ms.
            if (url.startsWith(GLYPH_PREFIX)) {
                Response local = tryAssetGlyph(original, url.substring(GLYPH_PREFIX.length()));
                if (local != null) return local;
            }

            Request tagged = original.newBuilder()
                    .header("User-Agent", agent)
                    .build();

            // 2. Shortbread vector tile request with seamless failover between OSM and VersaTiles.
            if (url.startsWith(OSM_PREFIX) && url.endsWith(".mvt")) {
                String tilePath = url.substring(OSM_PREFIX.length(), url.length() - 4);
                String fallbackUrl = VT_PREFIX + tilePath;
                return fetchWithFailover(chain, tagged, fallbackUrl);
            }

            return chain.proceed(tagged);
        }

        private Response fetchWithFailover(Chain chain, Request primary, String fallbackUrl) throws IOException {
            if (isCanceled(chain)) throw new IOException("Canceled");
            Request secondary = primary.newBuilder().url(fallbackUrl).build();
            boolean primaryBlocked = SystemClock.uptimeMillis() < primaryBlockedUntil;

            Request first = primaryBlocked ? secondary : primary;
            Request second = primaryBlocked ? primary : secondary;

            IOException firstError = null;
            Response firstResponse = null;
            try {
                firstResponse = chain.proceed(first);
                int code = firstResponse.code();
                if (firstResponse.isSuccessful() || code == 204 || code == 304 || code == 404) {
                    notifyListener(true);
                    return firstResponse;
                }
                if (!primaryBlocked && (code == 429 || code == 403 || code == 503)) {
                    primaryBlockedUntil = SystemClock.uptimeMillis() + 60_000L;
                }
                firstResponse.close();
                firstResponse = null;
            } catch (IOException ex) {
                if (isCanceled(chain)) throw ex;
                firstError = ex;
                if (!primaryBlocked) {
                    primaryBlockedUntil = SystemClock.uptimeMillis() + 15_000L;
                }
            }

            if (isCanceled(chain)) throw firstError != null ? firstError : new IOException("Canceled");

            try {
                Response secondResponse = chain.proceed(second);
                int code = secondResponse.code();
                if (secondResponse.isSuccessful() || code == 204 || code == 304 || code == 404) {
                    notifyListener(true);
                    return secondResponse;
                }
                if (!isCanceled(chain)) notifyListener(false);
                return secondResponse;
            } catch (IOException secondError) {
                if (!isCanceled(chain)) notifyListener(false);
                if (firstError != null) throw firstError;
                throw secondError;
            }
        }

        private static boolean isCanceled(Chain chain) {
            return chain.call().isCanceled() || Thread.currentThread().isInterrupted();
        }

        private void notifyListener(boolean ok) {
            Listener l = listener;
            if (l != null) l.onTileResult(ok);
        }

        private Response tryAssetGlyph(Request request, String encodedSuffix) {
            try {
                String rel = URLDecoder.decode(encodedSuffix, StandardCharsets.UTF_8.name());
                if (rel.contains("..") || rel.startsWith("/") || !rel.endsWith(".pbf")) return null;
                byte[] bytes;
                try (InputStream in = assets.open("glyphs/" + rel)) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream(65536);
                    byte[] buf = new byte[8192];
                    for (int n; (n = in.read(buf)) != -1; ) out.write(buf, 0, n);
                    bytes = out.toByteArray();
                }
                return new Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_2)
                        .code(200)
                        .message("OK")
                        .header("Cache-Control", "public, max-age=31536000")
                        .body(ResponseBody.create(bytes, PBF))
                        .build();
            } catch (IOException ignored) {
                return null;
            }
        }
    }
}
