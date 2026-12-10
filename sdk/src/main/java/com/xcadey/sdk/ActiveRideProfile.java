package com.xcadey.sdk;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A read-only snapshot of the activity mode, including its configured ride pages and alerts. */
public final class ActiveRideProfile {
    private final JSONObject values;

    ActiveRideProfile(JSONObject values) { this.values = values; }

    /** Stable local identity, or null when supplied by a host before protocol 1.37. */
    public String id() { return stringOrNull(values, "id"); }

    /** Zero-based position in the host list, or -1 if the active mode is no longer in the list. */
    public int index() { return values.optInt("index", -1); }
    public String name() { return values.optString("name"); }
    public String cyclingType() { return values.optString("cyclingType"); }

    /** Whether the mode is configured for an indoor ride, or null on older hosts. */
    public Boolean indoor() { return values.isNull("indoor") ? null : values.optBoolean("indoor"); }

    /** Stable default activity code, or null on older hosts. */
    public String defaultActivityType() { return stringOrNull(values, "defaultActivityType"); }

    /** Default BRouter profile for a new pin destination, or null when unavailable. */
    public String routingPreference() { return stringOrNull(values, "routingPreference"); }
    public String iconPath() { return values.optString("iconPath"); }
    public String slogan() { return values.optString("slogan"); }
    public boolean isCustom() { return values.optBoolean("custom"); }
    public boolean isRideActive() { return values.optBoolean("rideActive"); }
    public boolean autoPause() { return values.optBoolean("autoPause"); }
    public boolean autoDisableWifi() { return values.optBoolean("autoDisableWifi"); }
    public boolean virtualPowerEnabled() { return values.optBoolean("virtualPowerEnabled"); }
    public boolean automaticSensorPagesEnabled() { return values.optBoolean("automaticSensorPagesEnabled"); }
    public String touchscreenMode() { return values.optString("touchscreenMode"); }
    public String climbMode() { return values.optString("climbMode"); }

    public AutoLap autoLap() { return new AutoLap(object(values, "autoLap")); }
    public Alerts alerts() { return new Alerts(object(values, "alerts")); }

    /** Configured pages in the rider's order. */
    public List<Page> dataPages() {
        JSONArray array = values.optJSONArray("dataPages");
        if (array == null) return Collections.emptyList();
        List<Page> pages = new ArrayList<>(array.length());
        for (int i = 0; i < array.length(); i++) pages.add(new Page(object(array, i)));
        return Collections.unmodifiableList(pages);
    }

    /** Pages keyed by sensor role, including the effective default layouts. */
    public Map<String, Page> automaticSensorPages() {
        JSONObject entries = object(values, "automaticSensorPages");
        Map<String, Page> pages = new LinkedHashMap<>();
        entries.keys().forEachRemaining(role -> pages.put(role, new Page(object(entries, role))));
        return Collections.unmodifiableMap(pages);
    }

    public List<String> climbFields() {
        JSONArray array = values.optJSONArray("climbFields");
        if (array == null) return Collections.emptyList();
        List<String> fields = new ArrayList<>(array.length());
        for (int i = 0; i < array.length(); i++) fields.add(array.optString(i));
        return Collections.unmodifiableList(fields);
    }

    public static final class Page {
        private final JSONObject values;

        Page(JSONObject values) { this.values = values; }

        public String id() { return values.optString("id"); }
        public String layout() { return values.optString("layout"); }
        public boolean isMapPage() { return values.optBoolean("mapPage"); }

        /** Slots in display order, including extension references. */
        public List<Slot> slots() {
            JSONArray array = values.optJSONArray("slots");
            if (array == null) return Collections.emptyList();
            List<Slot> slots = new ArrayList<>(array.length());
            for (int i = 0; i < array.length(); i++) slots.add(new Slot(object(array, i)));
            return Collections.unmodifiableList(slots);
        }
    }

    public static final class Slot {
        private final JSONObject values;

        private Slot(JSONObject values) { this.values = values; }
        public String builtInFieldId() { return stringOrNull(values, "builtInFieldId"); }
        public String extensionFieldId() { return stringOrNull(values, "extensionFieldId"); }
        public String label() { return stringOrNull(values, "label"); }
        public String unit() { return stringOrNull(values, "unit"); }
        public boolean graphical() { return values.optBoolean("graphical"); }
        public int decimals() { return values.optInt("decimals"); }

        /** Column span on the host's logical 60 by 60 grid, or null if unavailable. */
        public Integer gridColumns() { return gridSpan("gridColumns"); }

        /** Row span on the host's logical 60 by 60 grid, or null if unavailable. */
        public Integer gridRows() { return gridSpan("gridRows"); }

        private Integer gridSpan(String key) {
            int span = values.optInt(key, 0);
            return span > 0 && span <= 60 ? span : null;
        }
    }

    public static final class AutoLap {
        private final JSONObject values;

        private AutoLap(JSONObject values) { this.values = values; }
        /** The current mode is none, distance or time. */
        public String mode() { return values.optString("mode", "none"); }
        public double distanceMeters() { return values.optDouble("distanceMeters"); }
        public int timeSeconds() { return values.optInt("timeSeconds"); }
    }

    public static final class Alerts {
        private final JSONObject values;

        private Alerts(JSONObject values) { this.values = values; }
        public AlertRange speedMetersPerSecond() { return range("speed"); }
        public AlertRange cadenceRpm() { return range("cadence"); }
        public AlertRange heartRateBpm() { return range("heartRate"); }
        public AlertRange powerWatts() { return range("power"); }
        public boolean supplyReminderEnabled() { return values.optBoolean("supplyEnabled"); }
        public double supplyIntervalSeconds() { return values.optDouble("supplyIntervalSeconds"); }

        private AlertRange range(String key) { return new AlertRange(object(values, key)); }
    }

    public static final class AlertRange {
        private final JSONObject values;

        private AlertRange(JSONObject values) { this.values = values; }
        public boolean enabled() { return values.optBoolean("enabled"); }
        public double minimum() { return values.optDouble("minimum"); }
        public double maximum() { return values.optDouble("maximum"); }
    }

    private static String stringOrNull(JSONObject values, String key) {
        return values.isNull(key) ? null : values.optString(key);
    }

    private static JSONObject object(JSONObject values, String key) {
        JSONObject child = values.optJSONObject(key);
        return child == null ? new JSONObject() : child;
    }

    private static JSONObject object(JSONArray values, int index) {
        JSONObject child = values.optJSONObject(index);
        if (child == null) throw new IllegalArgumentException("Invalid activity mode snapshot");
        return child;
    }
}
