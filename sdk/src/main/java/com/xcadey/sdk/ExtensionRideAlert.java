package com.xcadey.sdk;

import android.os.Bundle;

import com.xcadey.sdk.internal.Wire;

import java.util.Objects;

/** A ride reminder with an optional PNG alpha mask and opaque ARGB colors. */
public final class ExtensionRideAlert {
    private final String id;
    private final String title;
    private final String detail;
    private final Integer durationMillis;
    private final byte[] iconPng;
    private final Integer textColor;
    private final Integer backgroundColor;

    public ExtensionRideAlert(String id, String title, String detail, int durationMillis,
            byte[] iconPng, Integer textColor, Integer backgroundColor) {
        this(id, title, detail, Integer.valueOf(durationMillis), iconPng, textColor, backgroundColor);
    }

    /** Creates an alert with no automatic dismissal timer. Requires host protocol 1.43. */
    public static ExtensionRideAlert untilDismissed(String id, String title, String detail,
            byte[] iconPng, Integer textColor, Integer backgroundColor) {
        return new ExtensionRideAlert(id, title, detail, null, iconPng, textColor, backgroundColor);
    }

    private ExtensionRideAlert(String id, String title, String detail, Integer durationMillis,
            byte[] iconPng, Integer textColor, Integer backgroundColor) {
        this.id = Objects.requireNonNull(id);
        this.title = Objects.requireNonNull(title);
        this.detail = detail;
        this.durationMillis = durationMillis;
        if (iconPng != null && (iconPng.length == 0 || iconPng.length > Wire.MAX_RIDE_ALERT_ICON_BYTES)) {
            throw new IllegalArgumentException("A ride alert icon must be 1–65536 bytes");
        }
        this.iconPng = iconPng == null ? null : iconPng.clone();
        this.textColor = opaque(textColor);
        this.backgroundColor = opaque(backgroundColor);
    }

    boolean isPersistent() { return durationMillis == null; }

    private static Integer opaque(Integer color) {
        if (color != null && (color >>> 24) != 255) {
            throw new IllegalArgumentException("Ride alert colors must be opaque ARGB");
        }
        return color;
    }

    Bundle encode() {
        Bundle payload = new Bundle();
        payload.putString("id", id);
        payload.putString("title", title);
        payload.putString("detail", detail);
        if (durationMillis != null) payload.putInt("durationMillis", durationMillis);
        if (iconPng != null) payload.putByteArray("iconPng", iconPng.clone());
        if (textColor != null) payload.putInt("textColor", textColor);
        if (backgroundColor != null) payload.putInt("backgroundColor", backgroundColor);
        return payload;
    }
}
