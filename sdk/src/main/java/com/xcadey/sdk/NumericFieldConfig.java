package com.xcadey.sdk;

import com.xcadey.sdk.internal.Wire;

/** A partial update to the host's rendering of a numeric field on the active ride page. */
public final class NumericFieldConfig {
    private final GraphicFieldConfig.Format format;
    private final String statusMessage;
    private final Integer statusColor;

    /**
     * A null format preserves the current format. Format.NONE restores the XML display.
     * A null message preserves the current status. An empty message clears it.
     * A nonempty message replaces the display value and may specify an opaque ARGB color.
     * A null color for a new message uses the host's default text color.
     */
    public NumericFieldConfig(GraphicFieldConfig.Format format, String statusMessage, Integer statusColor) {
        if (statusMessage != null && (statusMessage.length() > Wire.MAX_FIELD_STATUS_LENGTH
                || statusMessage.chars().anyMatch(Character::isISOControl)
                || (!statusMessage.isEmpty() && statusMessage.trim().isEmpty()))) {
            throw new IllegalArgumentException("Invalid field status message");
        }
        if (statusColor != null && (statusMessage == null || statusMessage.isEmpty() || (statusColor >>> 24) != 255)) {
            throw new IllegalArgumentException("A field status color requires a nonempty message and opaque ARGB");
        }
        this.format = format;
        this.statusMessage = statusMessage;
        this.statusColor = statusColor;
    }

    public GraphicFieldConfig.Format format() { return format; }
    public String statusMessage() { return statusMessage; }
    public Integer statusColor() { return statusColor; }
}
