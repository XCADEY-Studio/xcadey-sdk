package com.xcadey.sdk;

import android.os.Bundle;
import android.os.Parcel;
import android.widget.RemoteViews;

import com.xcadey.sdk.internal.Wire;

import java.util.Objects;

/** A renderable value matching the numeric or graphical field declared in XML. */
public final class FieldValue {
    private final Double number;
    private final RemoteViews views;
    private final GraphicFieldConfig graphicConfig;
    private final NumericFieldConfig numericConfig;

    private FieldValue(Double number, RemoteViews views, GraphicFieldConfig graphicConfig,
            NumericFieldConfig numericConfig) {
        this.number = number;
        this.views = views;
        this.graphicConfig = graphicConfig;
        this.numericConfig = numericConfig;
    }

    public static FieldValue number(double value) {
        return number(value, null);
    }

    /** Provides a numeric sample and optional display changes. A null sample represents missing data. */
    public static FieldValue number(Double value, NumericFieldConfig config) {
        if (value != null && !Double.isFinite(value)) throw new IllegalArgumentException("Field value must be finite");
        return new FieldValue(value, null, null, config);
    }

    public static FieldValue graphic(RemoteViews views) {
        return graphic(views, null, null);
    }

    /** Provides a graphic with an optional numeric value for the host to draw behind it. */
    public static FieldValue graphic(RemoteViews views, Double number, GraphicFieldConfig config) {
        if (number != null && !Double.isFinite(number)) throw new IllegalArgumentException("Field value must be finite");
        return new FieldValue(number, Objects.requireNonNull(views), config, null);
    }

    Bundle encode() {
        Bundle result = new Bundle();
        if (views != null) result.putParcelable(Wire.FIELD_VIEWS, views);
        if (number != null) result.putDouble(Wire.FIELD_NUMBER, number);
        if (graphicConfig != null) {
            if (graphicConfig.showHeader() != null) result.putBoolean(Wire.FIELD_HEADER, graphicConfig.showHeader());
            if (graphicConfig.format() != null) result.putString(Wire.FIELD_FORMAT, graphicConfig.format().id());
        }
        if (numericConfig != null) {
            if (numericConfig.format() != null) result.putString(Wire.FIELD_FORMAT, numericConfig.format().id());
            if (numericConfig.statusMessage() != null) result.putString(Wire.FIELD_STATUS_MESSAGE, numericConfig.statusMessage());
            if (numericConfig.statusColor() != null) result.putInt(Wire.FIELD_STATUS_COLOR, numericConfig.statusColor());
        }
        Parcel parcel = Parcel.obtain();
        try {
            result.writeToParcel(parcel, 0);
            return parcel.dataSize() <= Wire.MAX_FIELD_BYTES ? result : Bundle.EMPTY;
        } finally {
            parcel.recycle();
        }
    }
}
