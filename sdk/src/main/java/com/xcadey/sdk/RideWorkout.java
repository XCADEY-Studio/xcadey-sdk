package com.xcadey.sdk;

import org.json.JSONObject;

/** The host's current execution of a structured workout. */
public final class RideWorkout {
    public enum State { RUNNING, PAUSED, FINISHED }

    private final JSONObject values;

    RideWorkout(JSONObject values) { this.values = values; }

    public String name() { return values.optString("name"); }
    public State state() { return State.valueOf(values.optString("state")); }
    public int stepCount() { return values.optInt("stepCount"); }

    /** The current interval, or null after the workout ends. */
    public Step step() {
        JSONObject step = values.optJSONObject("step");
        return step == null ? null : new Step(step);
    }

    public static final class Step {
        public enum DurationType { TIME, DISTANCE, OPEN }

        private final JSONObject values;

        private Step(JSONObject values) { this.values = values; }

        /** One-based interval number after expanding repeats. */
        public int number() { return values.optInt("number"); }
        public DurationType durationType() { return DurationType.valueOf(values.optString("durationType")); }

        /** Remaining whole seconds or metres, rounded up. Null for an open interval. */
        public Integer remaining() {
            return values.has("remaining") ? values.optInt("remaining") : null;
        }

        public Target target() { return new Target(values.optJSONObject("target")); }
    }

    public static final class Target {
        public enum Type { FREE, POWER, HEART_RATE, CADENCE }

        private final JSONObject values;

        private Target(JSONObject values) { this.values = values; }

        public Type type() { return Type.valueOf(values.optString("type")); }
        public String unit() { return values.optString("unit"); }

        /** Absolute lower bound, or null when free or the host lacks the reference value. */
        public Double minimum() { return values.has("minimum") ? values.optDouble("minimum") : null; }

        /** Absolute upper bound, or null for an open, free or unresolved target. */
        public Double maximum() { return values.has("maximum") ? values.optDouble("maximum") : null; }
    }
}
