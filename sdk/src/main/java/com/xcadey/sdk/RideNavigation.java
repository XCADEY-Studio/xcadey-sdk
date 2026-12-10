package com.xcadey.sdk;

import org.json.JSONObject;

/** The selected ride route and its current navigation and map context. */
public final class RideNavigation {
    public enum Phase { IDLE, GUIDING_TO_START, FOLLOWING_ROUTE }
    public enum TurnType { SLIGHT_LEFT, LEFT, SHARP_LEFT, SLIGHT_RIGHT, RIGHT, SHARP_RIGHT, U_TURN, STRAIGHT }

    private final JSONObject values;

    RideNavigation(JSONObject values) { this.values = values; }

    public Phase phase() {
        switch (values.optString("phase")) {
            case "guidingToStart": return Phase.GUIDING_TO_START;
            case "followingRoute": return Phase.FOLLOWING_ROUTE;
            default: return Phase.IDLE;
        }
    }

    public String routeName() { return values.isNull("routeName") ? null : values.optString("routeName"); }
    public boolean mapVisible() { return values.optBoolean("mapVisible"); }
    public Double zoomLevel() { return finite("zoomLevel"); }
    public Double remainingDistanceMeters() { return finite("remainingDistanceMeters"); }
    public boolean offRoute() { return values.optBoolean("offRoute"); }
    public boolean rerouting() { return values.optBoolean("rerouting"); }

    /** A fresh fix confirmed arrival at the destination of the selected route. */
    public boolean arrived() { return values.optBoolean("arrived"); }

    /** Along-route distance to the destination when the rider is matched to the course. */
    public Double remainingCourseDistanceMeters() { return finite("remainingCourseDistanceMeters"); }

    /** Estimated remaining positive elevation gain in metres, when route elevations are available. */
    public Double remainingAscentMeters() { return finite("remainingAscentMeters"); }

    /** Estimated travel time along the matched route in seconds, using ride average speed. */
    public Double estimatedTimeToDestinationSeconds() { return finite("estimatedTimeToDestinationSeconds"); }

    /** Estimated arrival as seconds after local midnight on the device, from 0 (inclusive) to 86400. */
    public Double estimatedArrivalLocalSeconds() { return finite("estimatedArrivalLocalSeconds"); }

    public Double distanceToNextTurnMeters() { return finite("distanceToNextTurnMeters"); }

    /** The type of the current turn alert, or null when unavailable. */
    public TurnType nextTurnType() {
        switch (values.optString("nextTurnType")) {
            case "slightLeft": return TurnType.SLIGHT_LEFT;
            case "left": return TurnType.LEFT;
            case "sharpLeft": return TurnType.SHARP_LEFT;
            case "slightRight": return TurnType.SLIGHT_RIGHT;
            case "right": return TurnType.RIGHT;
            case "sharpRight": return TurnType.SHARP_RIGHT;
            case "uTurn": return TurnType.U_TURN;
            case "straight": return TurnType.STRAIGHT;
            default: return null;
        }
    }

    /** Current or upcoming climb progress, if available from the ride's climb planner. */
    public ClimbProgress climbProgress() {
        JSONObject progress = values.optJSONObject("climbProgress");
        return progress == null ? null : new ClimbProgress(progress);
    }

    public static final class ClimbProgress {
        private final JSONObject values;

        ClimbProgress(JSONObject values) { this.values = values; }

        public int number() { return values.optInt("number"); }
        public int total() { return values.optInt("total"); }
        public boolean onClimb() { return values.optBoolean("onClimb"); }
        public boolean estimated() { return values.optBoolean("estimated"); }
        public Double distanceToStartMeters() { return finite(values, "distanceToStartMeters"); }
        public Double distanceToTopMeters() { return finite(values, "distanceToTopMeters"); }
        public Double ascentToTopMeters() { return finite(values, "ascentToTopMeters"); }
    }

    private Double finite(String key) {
        return finite(values, key);
    }

    private static Double finite(JSONObject values, String key) {
        double value = values.optDouble(key);
        return Double.isFinite(value) ? value : null;
    }
}
