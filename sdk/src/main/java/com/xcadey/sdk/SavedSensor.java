package com.xcadey.sdk;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A saved sensor's configuration, independent of its current connection. */
public final class SavedSensor {
    public enum ConnectionType { ANT_PLUS, BLE, EXTENSION, UNKNOWN }

    private final JSONObject values;

    SavedSensor(JSONObject values) { this.values = values; }

    /** Opaque host identifier. */
    public String id() { return values.optString("id"); }
    public String name() { return values.optString("name"); }
    public String type() { return values.optString("type"); }
    public boolean autoConnectEnabled() { return values.optBoolean("autoConnectEnabled"); }

    public ConnectionType connectionType() {
        switch (values.optString("connectionType")) {
            case "antPlus": return ConnectionType.ANT_PLUS;
            case "ble": return ConnectionType.BLE;
            case "extension": return ConnectionType.EXTENSION;
            default: return ConnectionType.UNKNOWN;
        }
    }

    /** Stable identifiers of the data roles supported by this device type. */
    public List<String> supportedRoles() {
        JSONArray array = values.optJSONArray("supportedRoles");
        if (array == null) return Collections.emptyList();
        List<String> roles = new ArrayList<>(array.length());
        for (int i = 0; i < array.length(); i++) roles.add(array.optString(i));
        return Collections.unmodifiableList(roles);
    }

    /** Latest recorded device details, or null until the device reports them. */
    public DeviceDetail details() {
        JSONObject detail = values.optJSONObject("details");
        return detail == null ? null : new DeviceDetail(detail);
    }

    /** Last known details for named components such as a rear derailleur or left shifter. */
    public Map<String, DeviceDetail> components() {
        JSONObject components = values.optJSONObject("components");
        if (components == null) return Collections.emptyMap();
        Map<String, DeviceDetail> result = new LinkedHashMap<>();
        Iterator<String> keys = components.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            JSONObject detail = components.optJSONObject(key);
            if (detail != null) result.put(key, new DeviceDetail(detail));
        }
        return Collections.unmodifiableMap(result);
    }

    /** Saved drivetrain setup, or null for sensors without recorded or configured gears. */
    public GearInfo gearInfo() {
        JSONObject gears = values.optJSONObject("gearInfo");
        return gears == null ? null : new GearInfo(gears);
    }

    public static final class DeviceDetail {
        private final JSONObject values;

        private DeviceDetail(JSONObject values) { this.values = values; }

        public Integer batteryPercent() {
            return values.isNull("batteryPercent") ? null : values.optInt("batteryPercent");
        }

        public String batteryStatus() { return values.optString("batteryStatus", null); }

        /** Battery classification reported by an extension device, or null when absent. */
        public ExtensionSensors.BatteryStatus extensionBatteryStatus() {
            String status = batteryStatus();
            if (status == null) return null;
            try {
                return ExtensionSensors.BatteryStatus.valueOf(status);
            } catch (IllegalArgumentException unknown) {
                return null;
            }
        }

        /** UTC epoch time of the last stored battery observation, or null when unknown. */
        public Long batteryUpdatedAtMillis() {
            return values.isNull("batteryUpdatedAtMillis") ? null : values.optLong("batteryUpdatedAtMillis");
        }

        public String manufacturer() { return values.optString("manufacturer", null); }
        public String model() { return values.optString("model", null); }
        public String serialNumber() { return values.optString("serialNumber", null); }
        public String firmwareVersion() { return values.optString("firmwareVersion", null); }
    }

    public static final class GearInfo {
        private final JSONObject values;

        private GearInfo(JSONObject values) { this.values = values; }

        /** Zero means the number of chainrings is not known. */
        public int maxFrontGears() { return values.optInt("frontCount"); }

        /** Zero means the number of cassette cogs is not known. */
        public int maxRearGears() { return values.optInt("rearCount"); }

        /** In device gear order. Null entries are gears whose tooth count is unknown. */
        public List<Integer> frontTeeth() { return teeth("frontTeeth"); }

        /** In device gear order. Null entries are gears whose tooth count is unknown. */
        public List<Integer> rearTeeth() { return teeth("rearTeeth"); }

        /** Ratio for the given one-based gear pair, or null when either size is unknown. */
        public Double ratio(int frontGear, int rearGear) {
            List<Integer> front = frontTeeth();
            List<Integer> rear = rearTeeth();
            if (frontGear <= 0 || rearGear <= 0 || frontGear > front.size() || rearGear > rear.size()) {
                return null;
            }
            Integer numerator = front.get(frontGear - 1);
            Integer denominator = rear.get(rearGear - 1);
            return numerator == null || denominator == null || denominator <= 0
                    ? null : numerator.doubleValue() / denominator;
        }

        private List<Integer> teeth(String key) {
            JSONArray array = values.optJSONArray(key);
            if (array == null) return Collections.emptyList();
            List<Integer> sizes = new ArrayList<>(array.length());
            for (int i = 0; i < array.length(); i++) {
                int count = array.optInt(i);
                sizes.add(count <= 0 ? null : count);
            }
            return Collections.unmodifiableList(sizes);
        }
    }
}
