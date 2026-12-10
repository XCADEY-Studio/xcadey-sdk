package com.xcadey.sdk;

import android.os.Bundle;

import com.xcadey.sdk.internal.Wire;

/** Dimensions and display options for one field instance. */
public final class FieldViewConfig {
    public enum Alignment { LEFT, CENTER, RIGHT }

    private final Bundle values;

    FieldViewConfig(Bundle values) {
        this.values = values == null ? Bundle.EMPTY : values;
    }

    /** Zero means the host has not laid out the slot yet. */
    public int widthPx() { return values.getInt("widthPx"); }
    public int heightPx() { return values.getInt("heightPx"); }

    /** Number of logical columns occupied out of 60, or zero if unavailable. */
    public int gridColumns() { return values.getInt(Wire.FIELD_GRID_COLUMNS); }

    /** Number of logical rows occupied out of 60, or zero if unavailable. */
    public int gridRows() { return values.getInt(Wire.FIELD_GRID_ROWS); }

    /** Whether the host applies in-ride graphic updates returned by this field. */
    public boolean supportsGraphicDisplayUpdates() { return values.getBoolean(Wire.FIELD_GRAPHIC_DISPLAY); }

    /** Whether the host applies in-ride display updates returned by this numeric field. */
    public boolean supportsNumericDisplayUpdates() { return values.getBoolean(Wire.FIELD_NUMERIC_DISPLAY); }

    /** Whether a runtime format is supported for this active field instance. */
    public boolean supportsFormat(GraphicFieldConfig.Format format) {
        return format != null && (supportsGraphicDisplayUpdates() || supportsNumericDisplayUpdates())
                && (!format.extended || values.getBoolean(Wire.FIELD_EXTENDED_FORMATS));
    }

    /** Active custom status for a numeric field, or null if the host is showing its value. */
    public String numericStatusMessage() { return values.getString(Wire.FIELD_STATUS_MESSAGE); }

    /** The host formatter currently in use for this field. */
    public GraphicFieldConfig.Format format() {
        GraphicFieldConfig.Format format = GraphicFieldConfig.Format.fromId(values.getString(Wire.FIELD_FORMAT));
        return format == null ? GraphicFieldConfig.Format.NONE : format;
    }

    /** Editor previews receive no live data and should use representative values. */
    public boolean isPreview() { return values.getBoolean("preview"); }

    /** Whether the host provides the protocol 1.19 display options. */
    public boolean hasDisplayOptions() { return values.containsKey("textSizeSp"); }

    /** The requested value size in sp, or zero on an older host. */
    public int textSizeSp() { return values.getInt("textSizeSp"); }

    public Alignment alignment() {
        String name = values.getString("alignment", "center");
        if ("left".equals(name)) return Alignment.LEFT;
        if ("right".equals(name)) return Alignment.RIGHT;
        return Alignment.CENTER;
    }

    /** Whether the host displays the field's title above its content. */
    public boolean showHeader() { return values.getBoolean(Wire.FIELD_HEADER); }

    /** Whether the host draws a border around the field. */
    public boolean showBorder() { return values.getBoolean("showBorder"); }
}
