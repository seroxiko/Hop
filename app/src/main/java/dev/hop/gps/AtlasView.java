package dev.hop.gps;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.os.Build;
import android.os.Bundle;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.maplibre.android.MapLibre;
import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.geometry.LatLngBounds;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapLibreMapOptions;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.Style;
import org.maplibre.android.maps.UiSettings;
import org.maplibre.android.style.expressions.Expression;
import org.maplibre.android.style.layers.CircleLayer;
import org.maplibre.android.style.layers.LineLayer;
import org.maplibre.android.style.layers.Property;
import org.maplibre.android.style.layers.PropertyFactory;
import org.maplibre.android.style.layers.SymbolLayer;
import org.maplibre.android.style.sources.GeoJsonSource;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.FeatureCollection;
import org.maplibre.geojson.LineString;
import org.maplibre.geojson.Point;

import java.util.ArrayList;
import java.util.List;

import static dev.hop.gps.Ui.*;

/**
 * Interactive map surface. Uses MapLibre Native GPU vector rendering on Android devices
 * (60/120fps, crisp native-DPI typography and buildings, smooth gestures and fling) with
 * automatic fallback to the software OsmLayer for JVM/Robolectric tests.
 */
final class AtlasView extends FrameLayout {
    interface Tap { void select(Motion.Point p); }

    private static final String SRC_METRO_STATIONS = "hop-metro-stations-src";
    private static final String SRC_METRO_EXITS = "hop-metro-exits-src";
    private static final String SRC_ROUTE = "hop-route-src";
    private static final String SRC_WAYPOINTS = "hop-waypoints-src";
    private static final String SRC_MARKER = "hop-marker-src";
    private static final String LAYER_METRO_STATION_BG = "hop-metro-stations-bg";
    private static final String LAYER_METRO_STATION_M = "hop-metro-stations-m";
    private static final String LAYER_METRO_EXIT_BG = "hop-metro-exits-bg";
    private static final String LAYER_METRO_EXIT_REF = "hop-metro-exits-ref";
    private static final String LAYER_ROUTE_CASE = "hop-route-casing";
    private static final String LAYER_ROUTE_LINE = "hop-route-line";
    private static final String LAYER_WAYPOINTS = "hop-waypoints";
    private static final String LAYER_MARKER = "hop-marker";
    private static final String ICON_PIN = "hop-pin-icon";
    private static final String ICON_ARROW = "hop-arrow-icon";
    private static final String ICON_METRO = "hop-metro-icon";
    private static final String[] BASE_MAP_PROBE_LAYERS = {
            "water-ocean", "water-polygons", "land-residential", "land-park",
            "buildings-fill", "road-minor-fill", "road-primary-fill", "road-motorway-fill"
    };

    private static final double MIN_ZOOM = 2.0;
    private static final double MAX_ZOOM = 19.0;

    private final Tap onTap;
    private final float scale;
    final MapCamera camera;
    private MapCamera displayed, pressedCamera;
    MapCamera displayedCamera() { return displayed; }

    private MapStyle style = MapStyle.read(State.prefs);
    MapStyle style() { return style; }

    private boolean follow = true;
    private int bottomPadding, topPadding;
    private double target;

    // Native GPU MapLibre engine fields
    private final boolean nativeEngine;
    private MapView mapView;
    private MapLibreMap glMap;
    private Style glStyle;
    private GeoJsonSource metroStationsSource, metroExitsSource;
    private GeoJsonSource routeSource, waypointsSource, markerSource;
    private MetroOverlay metroOverlay;
    private TextView statusPill;
    private final MapNet.Listener tileListener = ok -> post(() -> handleTileResult(ok));
    private boolean hadTileSuccess;
    private int consecutiveTileErrors;
    private boolean styleReady;
    private boolean nativeCanRetry;
    private String nativeMessage;
    private final Runnable showErrorPill = this::maybeShowErrorPill;

    private void maybeShowErrorPill() {
        if (!nativeEngine || hadTileSuccess || consecutiveTileErrors == 0) return;
        if (hasRenderedMapFeatures()) {
            hadTileSuccess = true;
            consecutiveTileErrors = 0;
            clearErrorPill();
            return;
        }
        nativeCanRetry = true;
        nativeMessage = getContext().getString(R.string.map_unavailable_retry);
        refreshPill();
    }
    private int appliedPadTop = -1, appliedPadBottom = -1;
    private long overlayStamp = Long.MIN_VALUE;
    private double lastCameraLat = Double.NaN, lastCameraLon = Double.NaN;
    private double pendingZoomTarget = Double.NaN;
    private long pendingZoomUntil;

    // Software fallback fields (used under Robolectric JVM tests)
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path path = new Path();
    private OsmLayer map;
    private final int slop;
    private boolean dragged, multi, held;
    private int fingers;
    private final Runnable openMenu = () -> {
        if (fingers == 1 && !multi && !dragged && isAttachedToWindow()) {
            held = true;
            performLongClick();
        }
    };
    private Motion.Point downPoint;
    private float downX, downY, priorX, priorY, priorSpan;
    private ValueAnimator animator;
    private final RectF errorButton = new RectF(), messageRect = new RectF();

    private static boolean canUseMapLibre(Context c) {
        if ("robolectric".equalsIgnoreCase(Build.FINGERPRINT)) return false;
        try {
            MapLibre.getInstance(c.getApplicationContext());
            MapNet.install(c);
            return true;
        } catch (Throwable failure) {
            android.util.Log.e("HopMap", "MapLibre init failed", failure);
            return false;
        }
    }

    public AtlasView(Context c) { this(c, point -> {}); }

    AtlasView(Context c, Tap tap) {
        super(c);
        onTap = tap;
        scale = c.getResources().getDisplayMetrics().density;
        camera = new MapCamera(scale);
        camera.center(State.m.pos);
        displayed = camera;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setContentDescription(c.getString(R.string.map_cd));
        setClickable(true);

        boolean ok = canUseMapLibre(c);
        if (ok) {
            try {
                MapLibreMapOptions opts = MapLibreMapOptions.createFromAttributes(c)
                        .localIdeographFontFamily("sans-serif")
                        .compassEnabled(false)
                        .logoEnabled(false)
                        .attributionEnabled(false)
                        .rotateGesturesEnabled(false)
                        .tiltGesturesEnabled(false)
                        .foregroundLoadColor(style.paper);
                mapView = new MapView(c, opts);
                mapView.setBackgroundColor(style.paper);
                mapView.setOnContextClickListener(v -> performContextClick());
                addView(mapView, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

                statusPill = label(c, "", 12, TEXT, true);
                statusPill.setGravity(Gravity.CENTER);
                statusPill.setPadding(dp(c, 14), dp(c, 8), dp(c, 14), dp(c, 8));
                statusPill.setVisibility(GONE);
                statusPill.setOnClickListener(v -> retryNative());
                LayoutParams lp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER);
                lp.topMargin = dp(c, 88);
                addView(statusPill, lp);
                updatePillStyle();

                setWillNotDraw(true);
            } catch (Throwable failure) {
                android.util.Log.e("HopMap", "MapView init failed", failure);
                removeAllViews();
                mapView = null;
                statusPill = null;
                ok = false;
            }
        }
        nativeEngine = ok;
        if (!nativeEngine) {
            setWillNotDraw(false);
        }
    }

    void onCreate(Bundle savedInstanceState) {
        if (!nativeEngine || mapView == null) return;
        mapView.onCreate(savedInstanceState);
        metroOverlay = new MetroOverlay(getContext(), this::applyMetroData);
        mapView.addOnDidFinishRenderingMapListener(fully -> {
            if (fully) post(this::checkMapRendered);
        });
        MapNet.setListener(tileListener);
        mapView.getMapAsync(this::onMapReady);
    }

    void onStart() { if (mapView != null) mapView.onStart(); }

    void onResume() {
        if (mapView != null) {
            MapNet.setListener(tileListener);
            mapView.onResume();
            syncOverlays();
        }
    }

    void onPause() { if (mapView != null) mapView.onPause(); }

    void onStop() { if (mapView != null) mapView.onStop(); }

    void onLowMemory() { if (mapView != null) mapView.onLowMemory(); }

    void onSaveInstanceState(Bundle outState) {
        if (mapView != null) mapView.onSaveInstanceState(outState);
    }

    void onDestroy() {
        removeCallbacks(showErrorPill);
        if (metroOverlay != null) {
            metroOverlay.close();
            metroOverlay = null;
        }
        if (mapView != null) {
            MapNet.clearListener(tileListener);
            mapView.onDestroy();
            mapView = null;
            glMap = null;
            glStyle = null;
        }
    }

    private void onMapReady(MapLibreMap mapLibre) {
        glMap = mapLibre;
        UiSettings ui = mapLibre.getUiSettings();
        ui.setCompassEnabled(false);
        ui.setLogoEnabled(false);
        ui.setAttributionEnabled(false);
        ui.setRotateGesturesEnabled(false);
        ui.setTiltGesturesEnabled(false);
        ui.setScrollGesturesEnabled(true);
        ui.setZoomGesturesEnabled(true);
        ui.setDoubleTapGesturesEnabled(true);
        ui.setQuickZoomGesturesEnabled(true);
        ui.setFlingVelocityAnimationEnabled(true);
        ui.setScaleVelocityAnimationEnabled(true);

        mapLibre.setMinZoomPreference(MIN_ZOOM - 1.0);
        mapLibre.setMaxZoomPreference(MAX_ZOOM - 1.0);

        applyInitialCamera(mapLibre);

        mapLibre.addOnCameraMoveStartedListener(reason -> {
            if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                follow = false;
                pendingZoomTarget = Double.NaN;
            }
        });
        mapLibre.addOnCameraMoveListener(this::syncCameraFromMap);
        mapLibre.addOnCameraIdleListener(() -> {
            syncCameraFromMap();
            requestMetroUpdate();
        });

        mapLibre.addOnMapClickListener(point -> {
            follow = false;
            onTap.select(safePoint(point.getLatitude(), point.getLongitude()));
            return true;
        });
        mapLibre.addOnMapLongClickListener(point -> {
            performLongClick();
            return true;
        });

        loadNativeStyle();
    }

    static Motion.Point safePoint(double lat, double lon) {
        double cLat = Double.isFinite(lat) ? Math.max(-MapCamera.MAX_LAT, Math.min(MapCamera.MAX_LAT, lat)) : 0;
        double cLon = wrapLon(lon);
        return new Motion.Point(cLat, cLon);
    }

    static double wrapLon(double lon) {
        if (!Double.isFinite(lon)) return 0;
        double w = ((lon + 180.0) % 360.0 + 360.0) % 360.0 - 180.0;
        return (w == -180.0 && lon > 0) ? 180.0 : w;
    }

    private void applyInitialCamera(MapLibreMap mapLibre) {
        Motion.Point center = safePoint(MapCamera.lat(camera.y), MapCamera.wrap(camera.x) * 360.0 - 180.0);
        double[] pad = computePadding();
        CameraPosition pos = new CameraPosition.Builder()
                .target(new LatLng(center.lat, center.lon))
                .zoom(clampMlZoom(camera.zoom - 1.0))
                .bearing(0)
                .tilt(0)
                .padding(pad)
                .build();
        mapLibre.moveCamera(CameraUpdateFactory.newCameraPosition(pos));
        lastCameraLat = center.lat;
        lastCameraLon = center.lon;
    }

    private double[] computePadding() {
        int h = getHeight();
        if (h > 0 && h - bottomPadding - h * 0.5 < 50f * scale) {
            appliedPadTop = topPadding;
            appliedPadBottom = bottomPadding;
            return new double[]{0, topPadding, 0, bottomPadding};
        }
        appliedPadTop = 0;
        appliedPadBottom = 0;
        return new double[]{0, 0, 0, 0};
    }

    private void applyPaddingIfNeeded() {
        if (glMap == null || getHeight() <= 0) return;
        int wantTop = 0, wantBottom = 0;
        if (getHeight() - bottomPadding - getHeight() * 0.5 < 50f * scale) {
            wantTop = topPadding;
            wantBottom = bottomPadding;
        }
        if (wantTop == appliedPadTop && wantBottom == appliedPadBottom) return;
        appliedPadTop = wantTop;
        appliedPadBottom = wantBottom;
        CameraPosition cur = glMap.getCameraPosition();
        CameraPosition updated = new CameraPosition.Builder(cur)
                .padding(0, wantTop, 0, wantBottom)
                .build();
        glMap.moveCamera(CameraUpdateFactory.newCameraPosition(updated));
    }

    private static double clampMlZoom(double z) {
        return Math.max(MIN_ZOOM - 1.0, Math.min(MAX_ZOOM - 1.0, z));
    }

    private void syncCameraFromMap() {
        if (glMap == null) return;
        CameraPosition pos = glMap.getCameraPosition();
        if (pos.target != null) {
            camera.x = MapCamera.wrap(MapCamera.mx(pos.target.getLongitude()));
            camera.y = MapCamera.my(pos.target.getLatitude());
            lastCameraLat = pos.target.getLatitude();
            lastCameraLon = pos.target.getLongitude();
        }
        camera.zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, pos.zoom + 1.0));
        displayed = camera;
    }

    private void loadNativeStyle() {
        if (glMap == null) return;
        styleReady = false;
        glStyle = null;
        metroStationsSource = null;
        metroExitsSource = null;
        routeSource = null;
        waypointsSource = null;
        markerSource = null;
        overlayStamp = Long.MIN_VALUE;
        if (mapView != null) mapView.setBackgroundColor(style.paper);
        updatePillStyle();
        glMap.setStyle(new Style.Builder().fromJson(VectorStyle.build(style)), this::onStyleLoaded);
    }

    private void onStyleLoaded(Style loaded) {
        if (glMap == null || loaded != glMap.getStyle()) return;
        glStyle = loaded;
        styleReady = true;
        if (BuildConfig.DEBUG) android.util.Log.d("HopMap", "MapLibre GPU vector style ready: " + style.label);

        loaded.addImage(ICON_PIN, MapIcons.pin(style));
        loaded.addImage(ICON_ARROW, MapIcons.routeArrow(style));
        loaded.addImage(ICON_METRO, MapIcons.metroGlyph());

        metroStationsSource = new GeoJsonSource(SRC_METRO_STATIONS);
        metroExitsSource = new GeoJsonSource(SRC_METRO_EXITS);
        routeSource = new GeoJsonSource(SRC_ROUTE);
        waypointsSource = new GeoJsonSource(SRC_WAYPOINTS);
        markerSource = new GeoJsonSource(SRC_MARKER);
        loaded.addSource(metroStationsSource);
        loaded.addSource(metroExitsSource);
        loaded.addSource(routeSource);
        loaded.addSource(waypointsSource);
        loaded.addSource(markerSource);

        int badgeStroke = style.dark ? 0xff0d1117 : 0xffffffff;
        CircleLayer metroStationBg = new CircleLayer(LAYER_METRO_STATION_BG, SRC_METRO_STATIONS).withProperties(
                PropertyFactory.circleColor(Expression.toColor(Expression.get("color"))),
                PropertyFactory.circleRadius(Expression.interpolate(Expression.linear(), Expression.zoom(),
                        Expression.stop(11.5, 6.2f), Expression.stop(15.0, 8.8f), Expression.stop(18.0, 10.2f))),
                PropertyFactory.circleStrokeColor(badgeStroke),
                PropertyFactory.circleStrokeWidth(1.8f)
        );
        metroStationBg.setMinZoom(11.5f);

        SymbolLayer metroStationIcon = new SymbolLayer(LAYER_METRO_STATION_M, SRC_METRO_STATIONS).withProperties(
                PropertyFactory.iconImage(ICON_METRO),
                PropertyFactory.iconSize(Expression.interpolate(Expression.linear(), Expression.zoom(),
                        Expression.stop(11.5, 0.56f), Expression.stop(15.0, 0.78f), Expression.stop(18.0, 0.90f))),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true)
        );
        metroStationIcon.setMinZoom(11.5f);

        CircleLayer metroExitBg = new CircleLayer(LAYER_METRO_EXIT_BG, SRC_METRO_EXITS).withProperties(
                PropertyFactory.circleColor(Expression.toColor(Expression.get("color"))),
                PropertyFactory.circleRadius(Expression.switchCase(
                        Expression.get("hasRef"),
                        Expression.interpolate(Expression.linear(), Expression.zoom(),
                                Expression.stop(14.5, 6.8f), Expression.stop(16.5, 8.6f), Expression.stop(18.5, 9.8f)),
                        Expression.interpolate(Expression.linear(), Expression.zoom(),
                                Expression.stop(14.5, 3.4f), Expression.stop(17.0, 4.6f))
                )),
                PropertyFactory.circleStrokeColor(badgeStroke),
                PropertyFactory.circleStrokeWidth(1.5f)
        );
        metroExitBg.setMinZoom(14.5f);

        SymbolLayer metroExitRef = new SymbolLayer(LAYER_METRO_EXIT_REF, SRC_METRO_EXITS).withProperties(
                PropertyFactory.textField(Expression.get("ref")),
                PropertyFactory.textFont(new String[]{"noto_sans_bold"}),
                PropertyFactory.textSize(Expression.interpolate(Expression.linear(), Expression.zoom(),
                        Expression.stop(14.5, 8.5f), Expression.stop(16.5, 10.5f), Expression.stop(18.5, 11.8f))),
                PropertyFactory.textColor(0xffffffff),
                PropertyFactory.textAllowOverlap(true),
                PropertyFactory.textIgnorePlacement(true)
        );
        metroExitRef.setFilter(Expression.eq(Expression.get("hasRef"), Expression.literal(true)));
        metroExitRef.setMinZoom(14.5f);

        LineLayer routeCasing = new LineLayer(LAYER_ROUTE_CASE, SRC_ROUTE).withProperties(
                PropertyFactory.lineColor(style.dark ? 0xff0d1117 : 0xffffffff),
                PropertyFactory.lineWidth(7f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
        );
        LineLayer routeLine = new LineLayer(LAYER_ROUTE_LINE, SRC_ROUTE).withProperties(
                PropertyFactory.lineColor(style.route),
                PropertyFactory.lineWidth(4f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
        );
        CircleLayer waypoints = new CircleLayer(LAYER_WAYPOINTS, SRC_WAYPOINTS).withProperties(
                PropertyFactory.circleColor(style.accent),
                PropertyFactory.circleStrokeColor(style.dark ? 0xff071a15 : style.ink),
                PropertyFactory.circleRadius(Expression.switchCase(
                        Expression.get("big"), Expression.literal(4.0f), Expression.literal(1.75f))),
                PropertyFactory.circleStrokeWidth(Expression.switchCase(
                        Expression.get("big"), Expression.literal(2.0f), Expression.literal(1.25f)))
        );
        SymbolLayer marker = new SymbolLayer(LAYER_MARKER, SRC_MARKER).withProperties(
                PropertyFactory.iconImage(Expression.get("icon")),
                PropertyFactory.iconRotate(Expression.get("bearing")),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
                PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_VIEWPORT),
                PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP)
        );

        loaded.addLayer(metroStationBg);
        loaded.addLayer(metroStationIcon);
        loaded.addLayer(metroExitBg);
        loaded.addLayer(metroExitRef);
        loaded.addLayer(routeCasing);
        loaded.addLayer(routeLine);
        loaded.addLayer(waypoints);
        loaded.addLayer(marker);

        overlayStamp = Long.MIN_VALUE;
        syncOverlays();
        requestMetroUpdate();
    }

    private void applyMetroData(FeatureCollection stations, FeatureCollection exits) {
        if (!nativeEngine || glStyle == null || !glStyle.isFullyLoaded()) return;
        if (metroStationsSource != null) metroStationsSource.setGeoJson(stations);
        if (metroExitsSource != null) metroExitsSource.setGeoJson(exits);
    }

    private void requestMetroUpdate() {
        if (!nativeEngine || metroOverlay == null || glMap == null || getWidth() <= 0 || getHeight() <= 0) return;
        double zoom = glMap.getCameraPosition().zoom + 1.0;
        if (zoom < MetroOverlay.MIN_ZOOM) return;
        try {
            LatLngBounds bounds = glMap.getProjection().getVisibleRegion().latLngBounds;
            if (bounds != null) {
                metroOverlay.updateViewport(bounds.getLatSouth(), bounds.getLonWest(),
                        bounds.getLatNorth(), bounds.getLonEast(), zoom, style);
            }
        } catch (Throwable ignored) {
        }
    }

    private boolean hasRenderedMapFeatures() {
        if (glMap == null || glStyle == null || !glStyle.isFullyLoaded() || getWidth() <= 0 || getHeight() <= 0) return false;
        try {
            RectF box = new RectF(0, 0, getWidth(), getHeight());
            return !glMap.queryRenderedFeatures(box, BASE_MAP_PROBE_LAYERS).isEmpty();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void checkMapRendered() {
        if (hasRenderedMapFeatures()) {
            hadTileSuccess = true;
            consecutiveTileErrors = 0;
            removeCallbacks(showErrorPill);
            clearErrorPill();
        }
    }

    private void clearErrorPill() {
        if (nativeMessage != null || nativeCanRetry) {
            nativeCanRetry = false;
            nativeMessage = null;
            refreshPill();
        }
    }

    private void handleTileResult(boolean ok) {
        if (ok) {
            hadTileSuccess = true;
            consecutiveTileErrors = 0;
            removeCallbacks(showErrorPill);
            clearErrorPill();
        } else if (!hadTileSuccess && !nativeCanRetry) {
            consecutiveTileErrors++;
            removeCallbacks(showErrorPill);
            postDelayed(showErrorPill, 1600L);
        }
    }

    private void retryNative() {
        MapNet.resetFailover();
        hadTileSuccess = false;
        consecutiveTileErrors = 0;
        removeCallbacks(showErrorPill);
        nativeCanRetry = false;
        nativeMessage = getContext().getString(R.string.map_loading);
        refreshPill();
        loadNativeStyle();
    }

    private void updatePillStyle() {
        if (statusPill == null) return;
        if (style.dark) {
            android.graphics.drawable.GradientDrawable g = bg(getContext(), style.surface, 17);
            g.setStroke(Math.max(1, dp(getContext(), 1.2f)), style.surfaceBorder);
            statusPill.setBackground(g);
            statusPill.setTextColor(style.ink);
        } else {
            statusPill.setBackground(bg(getContext(), style.ink, 17));
            statusPill.setTextColor(TEXT);
        }
    }

    private void refreshPill() {
        if (statusPill == null) return;
        if (nativeMessage == null) {
            statusPill.setVisibility(GONE);
        } else {
            statusPill.setText(nativeMessage);
            statusPill.setClickable(nativeCanRetry);
            statusPill.setVisibility(VISIBLE);
        }
    }

    private void syncOverlays() {
        if (!nativeEngine || glStyle == null || !glStyle.isFullyLoaded()) return;
        Motion m = State.m;
        if (follow && glMap != null) {
            if (Double.isNaN(lastCameraLat)
                    || Math.abs(m.pos.lat - lastCameraLat) > 1e-7
                    || Math.abs(m.pos.lon - lastCameraLon) > 1e-7) {
                camera.center(m.pos);
                lastCameraLat = m.pos.lat;
                lastCameraLon = m.pos.lon;
                glMap.moveCamera(CameraUpdateFactory.newLatLng(new LatLng(m.pos.lat, m.pos.lon)));
            }
        }

        long stamp = computeOverlayStamp(m);
        if (stamp == overlayStamp) return;
        overlayStamp = stamp;

        if (m.routeMode) {
            int n = m.route.size();
            if (n >= 2) {
                List<Point> coords = new ArrayList<>(n + (m.loop ? 1 : 0));
                for (int i = 0; i < n; i++) {
                    Motion.Point pt = m.route.get(i);
                    coords.add(Point.fromLngLat(pt.lon, pt.lat));
                }
                if (m.loop) {
                    Motion.Point first = m.route.get(0);
                    coords.add(Point.fromLngLat(first.lon, first.lat));
                }
                routeSource.setGeoJson(LineString.fromLngLats(coords));
            } else {
                routeSource.setGeoJson(FeatureCollection.fromFeatures(new Feature[0]));
            }

            List<Feature> wp = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                Motion.Point pt = m.route.get(i);
                Feature f = Feature.fromGeometry(Point.fromLngLat(pt.lon, pt.lat));
                f.addBooleanProperty("big", i == 0 || i == n - 1 || i == m.next);
                wp.add(f);
            }
            waypointsSource.setGeoJson(FeatureCollection.fromFeatures(wp));

            Feature arrow = Feature.fromGeometry(Point.fromLngLat(m.pos.lon, m.pos.lat));
            arrow.addStringProperty("icon", ICON_ARROW);
            arrow.addNumberProperty("bearing", (float) m.bearing);
            markerSource.setGeoJson(arrow);
        } else {
            routeSource.setGeoJson(FeatureCollection.fromFeatures(new Feature[0]));
            waypointsSource.setGeoJson(FeatureCollection.fromFeatures(new Feature[0]));

            Feature pin = Feature.fromGeometry(Point.fromLngLat(m.pos.lon, m.pos.lat));
            pin.addStringProperty("icon", ICON_PIN);
            pin.addNumberProperty("bearing", 0f);
            markerSource.setGeoJson(pin);
        }
    }

    private long computeOverlayStamp(Motion m) {
        long h = 17L;
        h = 31L * h + Double.doubleToLongBits(m.pos.lat);
        h = 31L * h + Double.doubleToLongBits(m.pos.lon);
        h = 31L * h + (m.routeMode ? 1L : 0L);
        h = 31L * h + (m.loop ? 1L : 0L);
        h = 31L * h + m.next;
        h = 31L * h + Double.doubleToLongBits(m.bearing);
        h = 31L * h + style.ordinal();
        int n = m.route.size();
        h = 31L * h + n;
        for (int i = 0; i < n; i++) {
            Motion.Point pt = m.route.get(i);
            h = 31L * h + Double.doubleToLongBits(pt.lat);
            h = 31L * h + Double.doubleToLongBits(pt.lon);
        }
        return h;
    }

    void setStyle(MapStyle next) {
        if (style == next) return;
        style = next;
        if (nativeEngine) {
            loadNativeStyle();
        } else {
            if (map != null) map.setStyle(next);
            super.invalidate();
        }
    }

    private void updateCenter() { if (follow && fingers == 0) camera.center(State.m.pos); }

    void center() {
        follow = true;
        camera.center(State.m.pos);
        if (nativeEngine && glMap != null) {
            lastCameraLat = State.m.pos.lat;
            lastCameraLon = State.m.pos.lon;
            glMap.animateCamera(CameraUpdateFactory.newLatLng(new LatLng(State.m.pos.lat, State.m.pos.lon)), 220);
            syncOverlays();
        } else {
            super.invalidate();
        }
    }

    void focus(Motion.Point point) {
        follow = false;
        camera.center(point);
        if (nativeEngine && glMap != null) {
            lastCameraLat = point.lat;
            lastCameraLon = point.lon;
            glMap.animateCamera(CameraUpdateFactory.newLatLng(new LatLng(point.lat, point.lon)), 240);
            syncOverlays();
        } else {
            super.invalidate();
        }
    }

    private float px(Motion.Point point) { return displayed.px(point); }
    private float py(Motion.Point point) { return displayed.py(point); }

    void paddingForControls(int top, int bottom) {
        if (top != topPadding || bottom != bottomPadding) {
            topPadding = top;
            bottomPadding = bottom;
            camera.coveredTop = top;
            camera.coveredBottom = bottom;
            if (nativeEngine) {
                applyPaddingIfNeeded();
            } else {
                super.invalidate();
            }
        }
    }

    void zoomBy(int steps) {
        if (nativeEngine) {
            if (glMap == null) {
                camera.zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, camera.zoom + steps));
                return;
            }
            long now = android.os.SystemClock.uptimeMillis();
            double base = (!Double.isNaN(pendingZoomTarget) && now < pendingZoomUntil)
                    ? pendingZoomTarget
                    : (glMap.getCameraPosition().zoom + 1.0);
            double next = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, base + steps));
            pendingZoomTarget = next;
            pendingZoomUntil = now + 260L;
            camera.zoom = next;
            glMap.animateCamera(CameraUpdateFactory.zoomTo(clampMlZoom(next - 1.0)), 190);
            return;
        }
        double start = camera.zoom;
        target = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, (animator != null && animator.isRunning() ? target : start) + steps));
        if (animator != null) animator.cancel();
        animator = ValueAnimator.ofFloat((float) start, (float) target);
        animator.setDuration(190);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(a -> { camera.zoom = (Float) a.getAnimatedValue(); postInvalidateOnAnimation(); });
        animator.start();
    }

    void restore(Bundle b) {
        camera.zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, State.prefs.getFloat("mapZoom", 16f)));
        if (b != null && b.containsKey("mapX")) {
            follow = b.getBoolean("mapFollow");
            camera.zoom = b.getDouble("mapZoom");
            camera.x = b.getDouble("mapX");
            camera.y = b.getDouble("mapY");
        }
        updateCenter();
    }

    void save(Bundle b) {
        if (nativeEngine) syncCameraFromMap();
        b.putBoolean("mapFollow", follow);
        b.putDouble("mapX", camera.x);
        b.putDouble("mapY", camera.y);
        b.putDouble("mapZoom", camera.zoom);
    }

    @Override public void invalidate() {
        if (nativeEngine) {
            syncOverlays();
        } else {
            super.invalidate();
        }
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        camera.width = w;
        camera.height = h;
        displayed = camera;
        if (nativeEngine) {
            applyPaddingIfNeeded();
            if (oldW == 0 && w > 0) post(this::requestMetroUpdate);
        }
    }

    @Override public boolean onGenericMotionEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_SCROLL) {
            float d = event.getAxisValue(MotionEvent.AXIS_VSCROLL);
            if (d != 0) { zoomBy(d > 0 ? 1 : -1); return true; }
        }
        return super.onGenericMotionEvent(event);
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) {
            if (nativeEngine) {
                if (nativeCanRetry) retryNative();
            } else if (map != null) {
                map.resume();
            }
        }
    }

    boolean ready() {
        if (nativeEngine) return styleReady;
        return map != null && map.ready();
    }

    String message() {
        if (nativeEngine) return nativeMessage;
        return map == null ? "" : map.status();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!nativeEngine) {
            map = new OsmLayer(this);
            map.setStyle(style);
        }
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(openMenu);
        if (animator != null) animator.cancel();
        if (map != null) map.close();
        map = null;
        super.onDetachedFromWindow();
    }

    @Override public boolean performClick() {
        super.performClick();
        if (nativeEngine) {
            syncCameraFromMap();
            Motion.Point pt = safePoint(MapCamera.lat(camera.y), MapCamera.wrap(camera.x) * 360.0 - 180.0);
            follow = false;
            onTap.select(pt);
            return true;
        }
        float x = getWidth() / 2f, y = (float) camera.cy();
        selectAt(x, y, displayed.geo(x, y), displayed);
        return true;
    }

    // ---- Software fallback touch & draw implementation (used in Robolectric JVM tests) ----

    private void pointers(MotionEvent e, int omit, boolean move) {
        int count = e.getPointerCount() - (omit < 0 ? 0 : 1);
        if (count == 0) return;
        int a = omit == 0 ? 1 : 0;
        int b = omit == 0 || omit == 1 ? 2 : 1;
        float x = e.getX(a), y = e.getY(a), span = 0;
        if (count >= 2) {
            float bx = e.getX(b), by = e.getY(b);
            span = (float) Math.hypot(x - bx, y - by);
            x = (x + bx) / 2;
            y = (y + by) / 2;
        }
        if (move && fingers == count) {
            if (!dragged && Math.hypot(x - downX, y - downY) > slop) dragged = true;
            if (!dragged && !multi) return;
            removeCallbacks(openMenu);
            double factor = span > 1 && priorSpan > 1 ? span / priorSpan : 1;
            follow = false;
            camera.move(priorX, priorY, x, y, factor);
            postInvalidateOnAnimation();
        }
        priorX = x; priorY = y; priorSpan = span; fingers = count;
    }

    private void selectAt(float x, float y, Motion.Point point, MapCamera visible) {
        if (errorButton.contains(x, y) && map != null) { map.retry(); return; }
        if (visible != camera) {
            camera.x = visible.x; camera.y = visible.y; camera.zoom = visible.zoom;
            displayed = camera; super.invalidate();
        }
        follow = false;
        onTap.select(point);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (nativeEngine) return super.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (animator != null) animator.cancel();
                multi = false; dragged = false; held = false;
                removeCallbacks(openMenu);
                postDelayed(openMenu, ViewConfiguration.getLongPressTimeout());
                downX = e.getX(); downY = e.getY();
                pressedCamera = displayed;
                downPoint = pressedCamera.geo(downX, downY);
                pointers(e, -1, false);
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                removeCallbacks(openMenu); multi = true; pointers(e, -1, false); break;
            case MotionEvent.ACTION_MOVE:
                if (!held) pointers(e, -1, true); break;
            case MotionEvent.ACTION_POINTER_UP:
                multi = true; pointers(e, e.getActionIndex(), false); break;
            case MotionEvent.ACTION_UP:
                removeCallbacks(openMenu);
                if (!held && !multi && !dragged && Math.hypot(e.getX() - downX, e.getY() - downY) <= slop
                        && e.getEventTime() - e.getDownTime() < ViewConfiguration.getLongPressTimeout()) {
                    super.performClick();
                    selectAt(downX, downY, downPoint, pressedCamera);
                }
                fingers = 0; break;
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(openMenu); multi = true; fingers = 0; break;
        }
        return true;
    }

    private void line(int color, float width) {
        p.setColor(color); p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(scale * width); p.setStrokeCap(Paint.Cap.ROUND);
    }

    private void fill(int color) { p.setColor(color); p.setStyle(Paint.Style.FILL); }

    @Override protected void onDraw(Canvas c) {
        if (nativeEngine) return;
        Motion m = State.m;
        updateCenter();
        displayed = map == null ? camera : map.draw(c, camera);
        float w = getWidth(), h = getHeight(), a = px(m.pos), b = py(m.pos);
        if (m.routeMode) {
            path.reset();
            float lastX = 0;
            for (int i = 0; i < m.route.size(); i++) {
                Motion.Point pt = m.route.get(i); float x = px(pt), y = py(pt);
                if (i == 0 || Math.abs(lastX - x) > displayed.world() / 2) path.moveTo(x, y); else path.lineTo(x, y);
                lastX = x;
            }
            if (m.loop && m.route.size() > 1 && Math.abs(px(m.route.get(0)) - lastX) <= displayed.world() / 2)
                path.lineTo(px(m.route.get(0)), py(m.route.get(0)));
            line(0xffffffff, 7); c.drawPath(path, p); line(style.route, 4); c.drawPath(path, p);
            for (int i = 0; i < m.route.size(); i++) {
                Motion.Point pt = m.route.get(i); float x = px(pt), y = py(pt);
                if (x < 0 || x > w || y < 0 || y > h) continue;
                boolean big = i == 0 || i == m.route.size() - 1 || i == m.next;
                fill(style.ink); c.drawCircle(x, y, (big ? 6 : 3) * scale, p);
                fill(style.accent); c.drawCircle(x, y, (big ? 4 : 1.75f) * scale, p);
            }
            fill((0x39 << 24) | (style.accent & 0xffffff)); c.drawCircle(a, b, 15 * scale, p);
            c.save(); c.translate(a, b); c.rotate((float) m.bearing); c.scale(scale * .72f, scale * .72f);
            path.reset(); path.moveTo(0, -16); path.lineTo(12, 13); path.lineTo(0, 8); path.lineTo(-12, 13); path.close();
            p.setStrokeJoin(Paint.Join.ROUND); p.setStrokeWidth(5); p.setStyle(Paint.Style.STROKE); p.setColor(style.ink);
            c.drawPath(path, p); fill(style.accent); c.drawPath(path, p); c.restore();
        } else if (style == MapStyle.HOP) {
            fill(style.ink); c.drawCircle(a + 2.3f * scale, b + 2.5f * scale, 10.6f * scale, p);
            c.drawCircle(a, b, 10.6f * scale, p);
            fill(style.accent); c.drawCircle(a, b, 8.2f * scale, p);
            fill(style.ink); c.drawCircle(a, b, 4 * scale, p);
        } else {
            fill(0x38ff591d); c.drawCircle(a, b, 16 * scale, p);
            fill(0xffffffff); c.drawCircle(a, b, 9 * scale, p);
            fill(style.accent); c.drawCircle(a, b, 6.6f * scale, p);
            fill(0xffffffff); c.drawCircle(a, b, 2.4f * scale, p);
        }
        float baseline = h - bottomPadding - 9 * scale;
        errorButton.setEmpty();
        if (map != null && message() != null) {
            p.setTextSize(12 * scale); p.setTextAlign(Paint.Align.CENTER);
            float tw = p.measureText(message()) + 25 * scale, mid = (float) camera.cy() + 44 * scale;
            if (mid > baseline - 20 * scale) mid = (float) camera.cy() - 44 * scale;
            mid = Math.max(topPadding + 17 * scale, Math.min(mid, baseline - 17 * scale));
            RectF bubble = messageRect;
            bubble.set((w - tw) / 2, mid - 17 * scale, (w + tw) / 2, mid + 17 * scale);
            fill(style.ink); c.drawRoundRect(bubble, 17 * scale, 17 * scale, p);
            fill(TEXT); c.drawText(message(), w / 2, mid + 4 * scale, p);
            if (message().contains(getContext().getString(R.string.map_retry_keyword))) errorButton.set(bubble);
        }
    }
}
