package dev.hop.gps;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Generates crisp, GPU-rendered MapLibre Style v8 JSON for Shortbread v1 vector tiles
 * across all 7 themes (including true Dark OLED Mirage).
 */
final class VectorStyle {
    static final String PRIMARY_TILES = "https://vector.openstreetmap.org/shortbread_v1/{z}/{x}/{y}.mvt";
    static final String FALLBACK_TILES = "https://tiles.versatiles.org/tiles/osm/{z}/{x}/{y}";
    static final String GLYPHS_URL = "https://tiles.versatiles.org/assets/glyphs/{fontstack}/{range}.pbf";
    static final String SOURCE_ID = "osm";

    private static final String FONT_REGULAR = "noto_sans_regular";
    private static final String FONT_BOLD = "noto_sans_bold";

    private static final class Palette {
        final String paper, landRes, landCom, landSite, landPark, landForest, landAgri, landSand;
        final String water, waterLine, bldgFill, bldgLine, pedPoly, pathColor;
        final String roadFill, minorCase, tertCase, secFill, secCase, priFill, priCase, hwyFill, hwyCase;
        final String railColor, railDash, boundary;
        final String inkText, streetText, mutedText, waterText, transitText, halo, waterHalo;

        Palette(String paper, String landRes, String landCom, String landSite,
                String landPark, String landForest, String landAgri, String landSand,
                String water, String waterLine, String bldgFill, String bldgLine,
                String pedPoly, String pathColor,
                String roadFill, String minorCase, String tertCase,
                String secFill, String secCase, String priFill, String priCase, String hwyFill, String hwyCase,
                String railColor, String railDash, String boundary,
                String inkText, String streetText, String mutedText, String waterText,
                String transitText, String halo, String waterHalo) {
            this.paper = paper; this.landRes = landRes; this.landCom = landCom; this.landSite = landSite;
            this.landPark = landPark; this.landForest = landForest; this.landAgri = landAgri; this.landSand = landSand;
            this.water = water; this.waterLine = waterLine; this.bldgFill = bldgFill; this.bldgLine = bldgLine;
            this.pedPoly = pedPoly; this.pathColor = pathColor;
            this.roadFill = roadFill; this.minorCase = minorCase; this.tertCase = tertCase;
            this.secFill = secFill; this.secCase = secCase; this.priFill = priFill; this.priCase = priCase;
            this.hwyFill = hwyFill; this.hwyCase = hwyCase;
            this.railColor = railColor; this.railDash = railDash; this.boundary = boundary;
            this.inkText = inkText; this.streetText = streetText; this.mutedText = mutedText;
            this.waterText = waterText; this.transitText = transitText; this.halo = halo; this.waterHalo = waterHalo;
        }
    }

    private VectorStyle() {}

    private static Palette palette(MapStyle theme) {
        switch (theme) {
            case ANCHOR:
                return new Palette(
                        "#f7f2e8", "#f1ebe0", "#ebe2d2", "#e7decd",
                        "#d8e9c4", "#c2dbb0", "#eaf0d7", "#f4ebd0",
                        "#a3d5da", "#8bc4cb", "#e5ddd0", "#c7bda8",
                        "#efe8da", "#c8bda8",
                        "#ffffff", "#d6ccb8", "#cabfa9",
                        "#fff3cc", "#d6c38d", "#ffe3b0", "#d4b06e", "#ffd085", "#cc974a",
                        "#b3a794", "#ffffff", "#b6a690",
                        "#30251f", "#362a23", "#6f6054", "#2b6770", "#b84314", "#faf6ee", "#e3f3f5"
                );
            case STROKE:
                return new Palette(
                        "#f8f7f4", "#f2f1ed", "#eceae4", "#e8e6df",
                        "#dce6d8", "#cad9c5", "#eaefe4", "#f3efe2",
                        "#c7d6e2", "#adc2d4", "#eceae3", "#c8c4b8",
                        "#f0eee8", "#c2beb2",
                        "#ffffff", "#d5d2c8", "#c8c4b8",
                        "#fce7df", "#dfbab0", "#fad2c5", "#d9a292", "#f6bfb0", "#cc8c7a",
                        "#aba79c", "#ffffff", "#b0aca1",
                        "#141414", "#1f1f1f", "#5e5d58", "#355570", "#2455ff", "#fbfaf7", "#e6eef5"
                );
            case MIRAGE:
                return new Palette(
                        "#0d1117", "#111720", "#141c26", "#16202c",
                        "#132622", "#10211d", "#14221d", "#222019",
                        "#0f2742", "#16385e", "#18212d", "#2c3d52",
                        "#161f2b", "#394b61",
                        "#1f2b3a", "#090d12", "#090d12",
                        "#2b3544", "#0c1118", "#463822", "#261e11", "#574426", "#2e2312",
                        "#3e5166", "#18212d", "#3a4d66",
                        "#eaf1f8", "#d4dfec", "#8a9cb0", "#76b9f0", "#00e5b0", "#0d1117", "#0f2742"
                );
            case SHIFT:
                return new Palette(
                        "#f1f2f4", "#ebedf0", "#e4e7ec", "#e0e3e9",
                        "#d9e5d4", "#c6d8be", "#e6eee0", "#f0ecd9",
                        "#bdd2e4", "#a3bed6", "#e0e3e8", "#c1c6cf",
                        "#e9ebef", "#bcc1cb",
                        "#ffffff", "#cfd3dc", "#c2c7d1",
                        "#fdf0d5", "#d9c499", "#fce3b6", "#d6b479", "#f8d294", "#c99f5c",
                        "#a8aeb9", "#ffffff", "#adb3be",
                        "#22252a", "#2b2f36", "#646a75", "#3c5f7d", "#e04614", "#f5f6f8", "#e1edf7"
                );
            case MOSS:
                return new Palette(
                        "#f5f6f0", "#eff1e9", "#e8ebe1", "#e4e8dc",
                        "#cbe2bd", "#b7d4a6", "#e6eed8", "#f2edd6",
                        "#b5d6de", "#99c3ce", "#e4e8de", "#c2cbb8",
                        "#edf0e6", "#bcc6b3",
                        "#ffffff", "#d1d8c8", "#c3ccb9",
                        "#faf0d2", "#d8c99a", "#f7e7bc", "#d4be82", "#f2d898", "#c7ab65",
                        "#a9b39f", "#ffffff", "#adb8a4",
                        "#1b4332", "#223b2e", "#5a6e62", "#2c6470", "#1b4332", "#f8f9f4", "#dff0f4"
                );
            case FLIP:
                return new Palette(
                        "#f7f9fc", "#f1f4fa", "#eaeff8", "#e6ecf7",
                        "#ccf0de", "#b3e5cc", "#e4f5ec", "#f5f1dc",
                        "#9ed0ff", "#7ebcf7", "#e6ecf7", "#c5d1e8",
                        "#eff3fb", "#becae0",
                        "#ffffff", "#d4def0", "#c4d1e8",
                        "#f0ebff", "#cec1f5", "#e5dcff", "#bfaef5", "#d6c8ff", "#a994f0",
                        "#a9b5cc", "#ffffff", "#b0bdd6",
                        "#1e2438", "#272f47", "#606a85", "#2664a6", "#6b4eff", "#fafcff", "#def0ff"
                );
            case HOP:
            default:
                return new Palette(
                        "#fbf5fc", "#f5eef8", "#efe4f4", "#ebe0f2",
                        "#d6efbc", "#bce1a8", "#ebf4dc", "#f7f0d8",
                        "#a7a4eb", "#9693e2", "#e6d7f0", "#c5b2d4",
                        "#f2eaf7", "#cbbad8",
                        "#ffffff", "#d5c5e2", "#cab6da",
                        "#fff8d6", "#d8c694", "#ffefab", "#d5bb6e", "#ffe078", "#c9a347",
                        "#b2a1c2", "#ffffff", "#b59bcb",
                        "#21182c", "#2e223b", "#675778", "#464394", "#522596", "#fcf7fd", "#e7e6fb"
                );
        }
    }

    static String build(MapStyle theme) {
        Palette c = palette(theme);
        try {
            JSONObject root = new JSONObject();
            root.put("version", 8);
            root.put("name", theme.label);
            root.put("glyphs", GLYPHS_URL);

            JSONObject osmSource = new JSONObject();
            osmSource.put("type", "vector");
            osmSource.put("tiles", arr(PRIMARY_TILES));
            osmSource.put("minzoom", 0);
            osmSource.put("maxzoom", 14);
            osmSource.put("attribution", "© OpenStreetMap");

            JSONObject sources = new JSONObject();
            sources.put(SOURCE_ID, osmSource);
            root.put("sources", sources);

            JSONArray layers = new JSONArray();

            // 1. Background
            layers.put(bgLayer("background", c.paper));

            // 2. Low-zoom landcover (used when VersaTiles failover is active at z0-6)
            layers.put(fill("lc-forest", "landcover", 0, 8, in("kind", "forest"), c.landForest, null, 0.7));
            layers.put(fill("lc-grass", "landcover", 0, 8, in("kind", "grassland", "farmland"), c.landAgri, null, 0.65));

            // 3. Landuse & natural areas
            layers.put(fill("land-residential", "land", 9, 24, in("kind", "residential", "garages"), c.landRes, null, 1.0));
            layers.put(fill("land-commercial", "land", 9, 24, in("kind", "commercial", "retail", "industrial", "railway", "quarry", "landfill"), c.landCom, null, 1.0));
            layers.put(fill("land-agriculture", "land", 9, 24, in("kind", "farmland", "farmyard", "orchard", "vineyard", "greenhouse_horticulture", "plant_nursery"), c.landAgri, null, 1.0));
            layers.put(fill("land-sand", "land", 10, 24, in("kind", "beach", "sand"), c.landSand, null, 1.0));
            layers.put(fill("land-grass", "land", 10, 24, in("kind", "grass", "grassland", "meadow", "wet_meadow", "heath", "scrub", "cemetery", "grave_yard"), c.landPark, null, 0.82));
            layers.put(fill("land-park", "land", 10, 24, in("kind", "park", "village_green", "recreation_ground", "garden", "allotments", "playground", "golf_course", "miniature_golf"), c.landPark, null, 1.0));
            layers.put(fill("land-forest", "land", 7, 24, in("kind", "forest", "wood"), c.landForest, null, 0.92));

            // 4. Sites (campuses, hospitals, parking, sports)
            layers.put(fill("sites-general", "sites", 13, 24, in("kind", "university", "college", "school", "hospital", "parking", "bicycle_parking", "construction", "prison", "danger_area"), c.landSite, null, 0.85));
            layers.put(fill("sites-sport", "sites", 13, 24, eq("kind", "sports_centre"), c.landPark, null, 0.85));

            // 5. Water (ocean, lakes, rivers, canals, streams)
            layers.put(fill("water-ocean", "ocean", 0, 24, null, c.water, null, 1.0));
            layers.put(fill("water-polygons", "water_polygons", 4, 24, neq("kind", "glacier"), c.water, c.waterLine, 1.0));
            layers.put(line("water-river", "water_lines", 8, 24, in("kind", "river", "canal"), c.waterLine,
                    interp(1.5, 8, 0.8, 12, 2.2, 16, 6.0, 19, 12.0), "round", "round", null, 1.0));
            layers.put(line("water-stream", "water_lines", 12, 24, in("kind", "stream", "ditch"), c.waterLine,
                    interp(1.5, 12, 0.7, 16, 1.8, 19, 3.5), "round", "round", null, 0.85));
            layers.put(fill("water-pier-poly", "pier_polygons", 12, 24, null, c.paper, c.bldgLine, 1.0));
            layers.put(line("water-pier-line", "pier_lines", 12, 24, null, c.bldgLine,
                    interp(1.4, 12, 1.0, 16, 3.0), "butt", "miter", null, 1.0));

            // 6. Aeroway & pedestrian plazas
            layers.put(fill("aeroway-poly", "street_polygons", 11, 24, in("kind", "runway", "taxiway"), c.landSite, c.bldgLine, 1.0));
            layers.put(fill("pedestrian-poly", "street_polygons", 13, 24,
                    all(eq("kind", "pedestrian"), neq("bridge", true), neq("tunnel", true)),
                    c.pedPoly, c.minorCase, 1.0));
            layers.put(line("aeroway-runway", "streets", 11, 24, eq("kind", "runway"), c.roadFill,
                    interp(1.5, 11, 2.0, 15, 12.0), "butt", "miter", null, 0.9));

            // 7. Tunnels
            layers.put(line("tunnel-roads", "streets", 11, 24,
                    all(eq("tunnel", true), in("kind", "motorway", "trunk", "primary", "secondary", "tertiary", "residential", "unclassified", "service")),
                    c.roadFill, interp(1.5, 11, 1.2, 15, 4.5, 18, 9.0), "butt", "round", arr(2.5, 1.8), 0.55));

            // 8. Buildings with crisp architectural edges
            JSONObject bldg = new JSONObject();
            bldg.put("id", "buildings-fill");
            bldg.put("type", "fill");
            bldg.put("source", SOURCE_ID);
            bldg.put("source-layer", "buildings");
            bldg.put("minzoom", 13);
            bldg.put("filter", neq("part", true));
            bldg.put("paint", new JSONObject()
                    .put("fill-color", c.bldgFill)
                    .put("fill-opacity", interp(1.0, 13, 0.0, 14, 0.88, 15, 0.96)));
            layers.put(bldg);

            JSONObject bldgStroke = new JSONObject();
            bldgStroke.put("id", "buildings-outline");
            bldgStroke.put("type", "line");
            bldgStroke.put("source", SOURCE_ID);
            bldgStroke.put("source-layer", "buildings");
            bldgStroke.put("minzoom", 14);
            bldgStroke.put("filter", neq("part", true));
            bldgStroke.put("paint", new JSONObject()
                    .put("line-color", c.bldgLine)
                    .put("line-width", interp(1.0, 14, 0.55, 17, 1.05, 19, 1.4))
                    .put("line-opacity", interp(1.0, 14, 0.5, 15, 0.95)));
            layers.put(bldgStroke);

            // 9. Footpaths, steps, cycleways, tracks
            layers.put(line("way-foot-path", "streets", 14, 24,
                    all(neq("bridge", true), neq("tunnel", true), in("kind", "footway", "path", "track", "cycleway")),
                    c.pathColor, interp(1.4, 14, 0.85, 16, 1.5, 19, 2.6), "round", "round", arr(2.2, 1.8), 0.9));
            layers.put(line("way-steps", "streets", 15, 24,
                    all(neq("bridge", true), neq("tunnel", true), eq("kind", "steps")),
                    c.pathColor, interp(1.4, 15, 2.2, 18, 3.8), "butt", "miter", arr(0.7, 0.7), 0.9));

            // 10. Ground roads — CASINGS first
            layers.put(line("road-service-case", "streets", 14, 24,
                    all(neq("bridge", true), neq("tunnel", true), in("kind", "service", "pedestrian", "living_street")),
                    c.minorCase, interp(1.55, 14, 2.2, 16, 5.2, 18, 10.5, 20, 18.0), "round", "round", null, 0.95));
            layers.put(line("road-minor-case", "streets", 12, 24,
                    all(neq("bridge", true), neq("tunnel", true), in("kind", "residential", "unclassified", "busway", "bus_guideway")),
                    c.minorCase, interp(1.55, 12, 1.6, 14, 3.8, 16, 8.2, 18, 16.0, 20, 26.0), "round", "round", null, 1.0));
            layers.put(line("road-tertiary-case", "streets", 10, 24,
                    all(neq("bridge", true), neq("tunnel", true), eq("kind", "tertiary")),
                    c.tertCase, interp(1.55, 10, 1.4, 13, 3.4, 16, 10.5, 18, 20.0, 20, 32.0), "round", "round", null, 1.0));
            layers.put(line("road-secondary-case", "streets", 9, 24,
                    all(neq("bridge", true), neq("tunnel", true), eq("kind", "secondary")),
                    c.secCase, interp(1.55, 9, 1.5, 13, 4.4, 16, 12.5, 18, 23.0, 20, 36.0), "round", "round", null, 1.0));
            layers.put(line("road-primary-case", "streets", 7, 24,
                    all(neq("bridge", true), neq("tunnel", true), eq("kind", "primary")),
                    c.priCase, interp(1.55, 7, 1.3, 12, 4.0, 16, 14.5, 18, 26.0, 20, 40.0), "round", "round", null, 1.0));
            layers.put(line("road-trunk-case", "streets", 5, 24,
                    all(neq("bridge", true), neq("tunnel", true), in("kind", "trunk", "motorway")),
                    c.hwyCase, interp(1.55, 5, 1.2, 11, 3.8, 16, 16.0, 18, 28.0, 20, 44.0), "round", "round", null, 1.0));

            // 11. Ground roads — FILLS
            layers.put(line("road-service-fill", "streets", 14, 24,
                    all(neq("bridge", true), neq("tunnel", true), in("kind", "service", "pedestrian", "living_street")),
                    c.roadFill, interp(1.55, 14, 1.1, 16, 3.4, 18, 7.8, 20, 14.5), "round", "round", null, 1.0));
            layers.put(line("road-minor-fill", "streets", 12, 24,
                    all(neq("bridge", true), neq("tunnel", true), in("kind", "residential", "unclassified", "busway", "bus_guideway")),
                    c.roadFill, interp(1.55, 12, 0.8, 14, 2.4, 16, 6.2, 18, 13.2, 20, 22.5), "round", "round", null, 1.0));
            layers.put(line("road-tertiary-fill", "streets", 10, 24,
                    all(neq("bridge", true), neq("tunnel", true), eq("kind", "tertiary")),
                    c.roadFill, interp(1.55, 10, 0.8, 13, 2.2, 16, 8.2, 18, 17.0, 20, 28.0), "round", "round", null, 1.0));
            layers.put(line("road-secondary-fill", "streets", 9, 24,
                    all(neq("bridge", true), neq("tunnel", true), eq("kind", "secondary")),
                    c.secFill, interp(1.55, 9, 0.9, 13, 3.0, 16, 10.0, 18, 19.5, 20, 31.5), "round", "round", null, 1.0));
            layers.put(line("road-primary-fill", "streets", 7, 24,
                    all(neq("bridge", true), neq("tunnel", true), eq("kind", "primary")),
                    c.priFill, interp(1.55, 7, 0.9, 12, 2.8, 16, 11.8, 18, 22.5, 20, 35.5), "round", "round", null, 1.0));
            layers.put(line("road-trunk-fill", "streets", 5, 24,
                    all(neq("bridge", true), neq("tunnel", true), eq("kind", "trunk")),
                    c.priFill, interp(1.55, 5, 0.9, 11, 2.8, 16, 13.0, 18, 24.0, 20, 38.0), "round", "round", null, 1.0));
            layers.put(line("road-motorway-fill", "streets", 5, 24,
                    all(neq("bridge", true), neq("tunnel", true), eq("kind", "motorway")),
                    c.hwyFill, interp(1.55, 5, 1.0, 11, 3.2, 16, 13.5, 18, 25.0, 20, 39.0), "round", "round", null, 1.0));

            // 12. Railways & trams
            layers.put(line("rail-base", "streets", 11, 24,
                    all(neq("bridge", true), neq("tunnel", true), in("kind", "rail", "light_rail", "tram", "narrow_gauge")),
                    c.railColor, interp(1.4, 11, 0.9, 15, 2.2, 18, 3.4), "butt", "round", null, 0.85));
            layers.put(line("rail-dash", "streets", 12, 24,
                    all(neq("bridge", true), neq("tunnel", true), in("kind", "rail", "light_rail")),
                    c.railDash, interp(1.4, 12, 0.6, 15, 1.2, 18, 2.0), "butt", "round", arr(3.0, 3.0), 0.9));

            // 13. Bridges
            layers.put(fill("bridge-poly", "bridges", 12, 24, null, c.landSite, c.bldgLine, 0.95));
            layers.put(line("bridge-minor-case", "streets", 12, 24,
                    all(eq("bridge", true), in("kind", "residential", "unclassified", "service", "pedestrian", "living_street", "footway", "cycleway", "path")),
                    c.bldgLine, interp(1.55, 12, 1.8, 16, 8.2, 18, 15.0), "butt", "round", null, 1.0));
            layers.put(line("bridge-major-case", "streets", 8, 24,
                    all(eq("bridge", true), in("kind", "motorway", "trunk", "primary", "secondary", "tertiary")),
                    c.priCase, interp(1.55, 8, 1.6, 13, 4.8, 16, 14.5, 18, 26.0), "butt", "round", null, 1.0));
            layers.put(line("bridge-minor-fill", "streets", 12, 24,
                    all(eq("bridge", true), in("kind", "residential", "unclassified", "service", "pedestrian", "living_street", "footway", "cycleway", "path")),
                    c.roadFill, interp(1.55, 12, 1.0, 16, 5.8, 18, 12.0), "butt", "round", null, 1.0));
            layers.put(line("bridge-major-fill", "streets", 8, 24,
                    all(eq("bridge", true), in("kind", "motorway", "trunk", "primary", "secondary", "tertiary")),
                    c.priFill, interp(1.55, 8, 1.0, 13, 3.2, 16, 11.8, 18, 22.5), "butt", "round", null, 1.0));

            // 14. Ferries & Admin boundaries
            layers.put(line("ferries", "ferries", 10, 24, null, c.waterText, 1.2, "butt", "round", arr(3.0, 3.0), 0.55));
            layers.put(line("boundary-state", "boundaries", 5, 24,
                    all(eq("admin_level", 4), neq("maritime", true)),
                    c.boundary, interp(1.3, 5, 0.7, 10, 1.4), "round", "round", arr(4.0, 2.5), 0.65));
            layers.put(line("boundary-country", "boundaries", 1, 24,
                    all(eq("admin_level", 2), neq("maritime", true)),
                    c.boundary, interp(1.3, 2, 0.9, 6, 1.8, 12, 2.8), "round", "round", null, 0.85));

            // 15. Labels — ordered lowest to highest collision priority
            layers.put(pointLabel("label-housenumber", "addresses", 16, 24,
                    has("housenumber"), get("housenumber"), FONT_REGULAR,
                    interp(1.0, 16, 9.5, 18, 11.5), c.mutedText, c.halo, 1.4, 0, 2));
            layers.put(pointLabel("label-pois", "pois", 15, 24,
                    has("name"), get("name"), FONT_REGULAR,
                    interp(1.0, 15, 10.5, 17, 12.0), c.mutedText, c.halo, 1.6, 0, 8));
            layers.put(pointLabel("label-transit-stop", "public_transport", 16, 24,
                    all(has("name"), in("kind", "tram_stop", "bus_stop")),
                    get("name"), FONT_REGULAR,
                    interp(1.0, 16, 10.0, 18, 11.5), c.transitText, c.halo, 1.5, 0, 6));

            layers.put(lineLabel("label-water-river", "water_lines_labels", 12, 24,
                    has("name"), get("name"), FONT_REGULAR,
                    interp(1.0, 12, 10.5, 16, 13.0), c.waterText, c.waterHalo, 1.5, 320));
            layers.put(pointLabel("label-water-area", "water_polygons_labels", 8, 24,
                    all(has("name"), neq("kind", "glacier")), get("name"), FONT_REGULAR,
                    interp(1.0, 8, 10.5, 14, 13.0), c.waterText, c.waterHalo, 1.6, 0, 6));

            layers.put(pointLabel("label-pedestrian-area", "streets_polygons_labels", 14, 24,
                    has("name"), get("name"), FONT_REGULAR,
                    interp(1.0, 14, 11.0, 17, 13.0), c.streetText, c.halo, 1.6, 0, 6));
            layers.put(lineLabel("label-street-minor", "street_labels", 14, 24,
                    all(has("name"), in("kind", "residential", "unclassified", "living_street", "pedestrian", "service", "track")),
                    get("name"), FONT_REGULAR,
                    interp(1.0, 14, 10.5, 16, 12.2, 18, 13.8), c.streetText, c.halo, 1.6, 260));
            layers.put(lineLabel("label-street-major", "street_labels", 11, 24,
                    all(has("name"), in("kind", "motorway", "trunk", "primary", "secondary", "tertiary")),
                    get("name"), FONT_BOLD,
                    interp(1.0, 11, 10.5, 14, 12.2, 17, 14.0), c.streetText, c.halo, 1.8, 280));

            layers.put(pointLabel("label-transit-station", "public_transport", 12, 24,
                    all(has("name"), in("kind", "station", "halt", "aerodrome")),
                    get("name"), FONT_BOLD,
                    interp(1.0, 12, 10.5, 16, 12.8), c.transitText, c.halo, 1.8, 1.15, 6));

            layers.put(pointLabel("label-place-local", "place_labels", 12, 18,
                    all(has("name"), in("kind", "neighbourhood", "quarter", "hamlet")),
                    get("name"), FONT_REGULAR,
                    interp(1.0, 12, 11.0, 15, 13.0), c.mutedText, c.halo, 1.8, 0, 8));
            layers.put(pointLabel("label-place-suburb", "place_labels", 10, 16,
                    all(has("name"), in("kind", "suburb", "village")),
                    get("name"), FONT_BOLD,
                    interp(1.0, 10, 11.0, 14, 13.5), c.inkText, c.halo, 1.8, 0, 8));
            layers.put(pointLabel("label-place-town", "place_labels", 7, 15,
                    all(has("name"), eq("kind", "town")),
                    get("name"), FONT_BOLD,
                    interp(1.0, 7, 11.0, 12, 14.5), c.inkText, c.halo, 2.0, 0, 8));
            layers.put(pointLabel("label-place-city", "place_labels", 4, 14,
                    all(has("name"), in("kind", "city", "state_capital", "capital")),
                    get("name"), FONT_BOLD,
                    interp(1.0, 4, 12.0, 8, 15.5, 12, 19.0), c.inkText, c.halo, 2.2, 0, 10));

            layers.put(pointLabel("label-boundary-state", "boundary_labels", 3, 9,
                    all(has("name"), in("admin_level", 4, "4")),
                    get("name"), FONT_REGULAR,
                    interp(1.0, 4, 10.5, 8, 13.0), c.mutedText, c.halo, 1.8, 0, 8));
            layers.put(pointLabel("label-boundary-country", "boundary_labels", 1, 8,
                    all(has("name"), in("admin_level", 2, "2")),
                    get("name"), FONT_BOLD,
                    interp(1.0, 2, 11.0, 5, 15.0, 7, 17.5), c.inkText, c.halo, 2.0, 0, 10));

            root.put("layers", layers);
            return root.toString();
        } catch (JSONException e) {
            throw new IllegalStateException("Invalid vector style", e);
        }
    }

    private static JSONObject bgLayer(String id, String color) throws JSONException {
        return new JSONObject()
                .put("id", id)
                .put("type", "background")
                .put("paint", new JSONObject().put("background-color", color));
    }

    private static JSONObject fill(String id, String sourceLayer, double minZoom, double maxZoom,
                                   JSONArray filter, String color, String outline, double opacity) throws JSONException {
        JSONObject paint = new JSONObject().put("fill-color", color);
        if (outline != null) paint.put("fill-outline-color", outline);
        if (opacity < 1.0) paint.put("fill-opacity", opacity);
        JSONObject layer = new JSONObject()
                .put("id", id)
                .put("type", "fill")
                .put("source", SOURCE_ID)
                .put("source-layer", sourceLayer)
                .put("paint", paint);
        if (minZoom > 0) layer.put("minzoom", minZoom);
        if (maxZoom < 24) layer.put("maxzoom", maxZoom);
        if (filter != null) layer.put("filter", filter);
        return layer;
    }

    private static JSONObject line(String id, String sourceLayer, double minZoom, double maxZoom,
                                   JSONArray filter, String color, Object width, String cap, String join,
                                   JSONArray dash, double opacity) throws JSONException {
        JSONObject layout = new JSONObject()
                .put("line-cap", cap)
                .put("line-join", join);
        JSONObject paint = new JSONObject()
                .put("line-color", color)
                .put("line-width", width);
        if (dash != null) paint.put("line-dasharray", dash);
        if (opacity < 1.0) paint.put("line-opacity", opacity);
        JSONObject layer = new JSONObject()
                .put("id", id)
                .put("type", "line")
                .put("source", SOURCE_ID)
                .put("source-layer", sourceLayer)
                .put("layout", layout)
                .put("paint", paint);
        if (minZoom > 0) layer.put("minzoom", minZoom);
        if (maxZoom < 24) layer.put("maxzoom", maxZoom);
        if (filter != null) layer.put("filter", filter);
        return layer;
    }

    private static JSONObject lineLabel(String id, String sourceLayer, double minZoom, double maxZoom,
                                        JSONArray filter, Object textField, String font, Object size,
                                        String color, String halo, double haloWidth, int spacing) throws JSONException {
        JSONObject layout = new JSONObject()
                .put("symbol-placement", "line")
                .put("symbol-spacing", spacing)
                .put("text-field", textField)
                .put("text-font", arr(font))
                .put("text-size", size)
                .put("text-max-angle", 32)
                .put("text-padding", 4);
        JSONObject paint = new JSONObject()
                .put("text-color", color)
                .put("text-halo-color", halo)
                .put("text-halo-width", haloWidth)
                .put("text-halo-blur", 0.5);
        JSONObject layer = new JSONObject()
                .put("id", id)
                .put("type", "symbol")
                .put("source", SOURCE_ID)
                .put("source-layer", sourceLayer)
                .put("layout", layout)
                .put("paint", paint);
        if (minZoom > 0) layer.put("minzoom", minZoom);
        if (maxZoom < 24) layer.put("maxzoom", maxZoom);
        if (filter != null) layer.put("filter", filter);
        return layer;
    }

    private static JSONObject pointLabel(String id, String sourceLayer, double minZoom, double maxZoom,
                                         JSONArray filter, Object textField, String font, Object size,
                                         String color, String halo, double haloWidth, double offsetY, int padding) throws JSONException {
        JSONObject layout = new JSONObject()
                .put("text-field", textField)
                .put("text-font", arr(font))
                .put("text-size", size)
                .put("text-max-width", 9)
                .put("text-padding", padding);
        if (offsetY != 0) layout.put("text-offset", arr(0.0, offsetY));
        JSONObject paint = new JSONObject()
                .put("text-color", color)
                .put("text-halo-color", halo)
                .put("text-halo-width", haloWidth)
                .put("text-halo-blur", 0.5);
        JSONObject layer = new JSONObject()
                .put("id", id)
                .put("type", "symbol")
                .put("source", SOURCE_ID)
                .put("source-layer", sourceLayer)
                .put("layout", layout)
                .put("paint", paint);
        if (minZoom > 0) layer.put("minzoom", minZoom);
        if (maxZoom < 24) layer.put("maxzoom", maxZoom);
        if (filter != null) layer.put("filter", filter);
        return layer;
    }

    private static JSONArray arr(Object... items) {
        JSONArray a = new JSONArray();
        for (Object item : items) a.put(item);
        return a;
    }

    private static JSONArray get(String prop) { return arr("get", prop); }
    private static JSONArray has(String prop) { return arr("has", prop); }
    private static JSONArray eq(String prop, Object val) { return arr("==", get(prop), val); }
    private static JSONArray neq(String prop, Object val) { return arr("!=", get(prop), val); }
    private static JSONArray all(Object... parts) {
        JSONArray a = new JSONArray();
        a.put("all");
        for (Object p : parts) a.put(p);
        return a;
    }
    private static JSONArray in(String prop, Object... vals) {
        JSONArray lit = new JSONArray();
        lit.put("literal");
        lit.put(arr(vals));
        return arr("in", get(prop), lit);
    }
    private static JSONArray interp(double base, double... pairs) throws JSONException {
        JSONArray a = new JSONArray();
        a.put("interpolate");
        a.put(base == 1.0 ? arr("linear") : arr("exponential", base));
        a.put(arr("zoom"));
        for (double v : pairs) a.put(v);
        return a;
    }
}
