package com.xcadey.sdk;

/** A partial update to the host's rendering of a graphic field on the active ride page. */
public final class GraphicFieldConfig {
    public enum Format {
        NONE("none"), DECIMAL("decimal"), DURATION("duration"), SPEED("speed"), DISTANCE("distance"),
        POWER("power"), HEART_RATE("heartRate"), CADENCE("cadence"), PERCENT("percent"),
        ELEVATION("elevation", true), TEMPERATURE("temperature", true),
        GRADE("grade", true), WEIGHT("weight", true);

        private final String id;
        final boolean extended;

        Format(String id) { this(id, false); }

        Format(String id, boolean extended) {
            this.id = id;
            this.extended = extended;
        }

        public String id() { return id; }

        /** Returns null for an unknown ID. */
        public static Format fromId(String id) {
            for (Format candidate : values()) {
                if (candidate.id.equals(id)) return candidate;
            }
            return null;
        }
    }

    private final Boolean showHeader;
    private final Format format;

    /** Null leaves the corresponding setting in place. Format.NONE removes host number rendering. */
    public GraphicFieldConfig(Boolean showHeader, Format format) {
        this.showHeader = showHeader;
        this.format = format;
    }

    public Boolean showHeader() { return showHeader; }
    public Format format() { return format; }
}
