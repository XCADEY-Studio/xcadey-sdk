package com.xcadey.sdk;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Selected saved course or rider-chosen destination, independent of GPS progress. */
public final class RideRoute {
    public enum Kind { SAVED_ROUTE, DESTINATION }

    private final JSONObject values;

    RideRoute(JSONObject values) { this.values = values; }

    public Kind kind() {
        return "destination".equals(values.optString("kind")) ? Kind.DESTINATION : Kind.SAVED_ROUTE;
    }

    public boolean inPreparation() { return values.optBoolean("inPreparation"); }
    public String name() { return values.optString("name"); }
    public Double distanceMeters() { return finite(values.optDouble("distanceMeters")); }

    /** The chosen destination, or the final waypoint of a saved route. */
    public MapCoordinate destination() {
        RoutePoint point = RoutePoint.decode(values.optJSONArray("destination"));
        return point == null ? null : point.coordinate();
    }

    /** Route segments preserve discontinuities such as breaks between GPX track segments. */
    public List<List<RoutePoint>> segments() { return segments("segments"); }

    public boolean geometrySimplified() { return values.optBoolean("geometrySimplified"); }

    /** Current guidance course when different from the saved route and location access is granted. */
    public List<List<RoutePoint>> guidanceSegments() { return segments("guidanceSegments"); }

    public Double guidanceDistanceMeters() { return finite(values.optDouble("guidanceDistanceMeters")); }

    /** Whether course elevation has been analyzed, including cases with no usable elevation. */
    public boolean climbAnalysisComplete() { return values.optBoolean("climbAnalysisComplete"); }

    public boolean hasUsableElevation() { return values.optBoolean("hasUsableElevation"); }

    /** Route POIs in order of first encounter. Repeated encounters share one POI ID. */
    public List<RoutePoi> pois() {
        JSONArray array = values.optJSONArray("pois");
        if (array == null) return Collections.emptyList();
        List<RoutePoi> result = new ArrayList<>();
        for (int index = 0; index < array.length(); index++) {
            JSONObject point = array.optJSONObject(index);
            if (point == null) continue;
            try {
                result.add(new RoutePoi(point));
            } catch (JSONException | IllegalArgumentException invalidPoint) {
                // Preserve the other POIs if the host supplied an invalid row.
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** Whether the host bounded the number of POIs or passes in this snapshot. */
    public boolean poisTruncated() { return values.optBoolean("poisTruncated"); }

    public List<Climb> climbs() {
        JSONArray array = values.optJSONArray("climbs");
        if (array == null) return Collections.emptyList();
        List<Climb> climbs = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject climb = array.optJSONObject(i);
            if (climb != null) climbs.add(new Climb(climb));
        }
        return Collections.unmodifiableList(climbs);
    }

    private List<List<RoutePoint>> segments(String key) {
        JSONArray array = values.optJSONArray(key);
        if (array == null) return Collections.emptyList();
        List<List<RoutePoint>> result = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONArray segment = array.optJSONArray(i);
            if (segment == null) continue;
            List<RoutePoint> points = new ArrayList<>();
            for (int j = 0; j < segment.length(); j++) {
                RoutePoint point = RoutePoint.decode(segment.optJSONArray(j));
                if (point != null) points.add(point);
            }
            if (!points.isEmpty()) result.add(Collections.unmodifiableList(points));
        }
        return Collections.unmodifiableList(result);
    }

    private static Double finite(double value) { return Double.isFinite(value) ? value : null; }

    public static final class RoutePoint {
        private final MapCoordinate coordinate;
        private final Double elevationMeters;

        private RoutePoint(MapCoordinate coordinate, Double elevationMeters) {
            this.coordinate = coordinate;
            this.elevationMeters = elevationMeters;
        }

        private static RoutePoint decode(JSONArray values) {
            if (values == null) return null;
            double latitude = values.optDouble(0);
            double longitude = values.optDouble(1);
            if (!Double.isFinite(latitude) || !Double.isFinite(longitude)
                    || Math.abs(latitude) > 90 || Math.abs(longitude) > 180) return null;
            return new RoutePoint(new MapCoordinate(latitude, longitude), finite(values.optDouble(2)));
        }

        public MapCoordinate coordinate() { return coordinate; }
        public Double elevationMeters() { return elevationMeters; }
    }

    public static final class Climb {
        private final JSONObject values;

        private Climb(JSONObject values) { this.values = values; }

        public Double startDistanceMeters() { return finite(values.optDouble("startDistanceMeters")); }
        public Double lengthMeters() { return finite(values.optDouble("lengthMeters")); }
        public Double averageGradePercent() { return finite(values.optDouble("averageGradePercent")); }
        public Double ascentMeters() { return finite(values.optDouble("ascentMeters")); }
    }
}
