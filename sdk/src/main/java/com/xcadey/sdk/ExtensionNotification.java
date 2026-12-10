package com.xcadey.sdk;

import android.os.Bundle;

import java.util.Objects;

/** A styled system notification owned by the extension that posts it. */
public final class ExtensionNotification {
    public enum Style { EVENT, ERROR, UPDATE, EDUCATION, SETUP }

    private final String id;
    private final String title;
    private final String detail;
    private final String header;
    private final Style style;
    private final Action action;

    public ExtensionNotification(String id, String title, String detail, String header, Style style, Action action) {
        this.id = Objects.requireNonNull(id);
        this.title = Objects.requireNonNull(title);
        this.detail = detail;
        this.header = header;
        this.style = Objects.requireNonNull(style);
        this.action = action;
    }

    /** A visible button targeting an ID declared as a {@code notification-action} in extension metadata. */
    public static final class Action {
        private final String id;
        private final String label;

        public Action(String id, String label) {
            this.id = Objects.requireNonNull(id);
            this.label = Objects.requireNonNull(label);
        }
    }

    Bundle encode() {
        Bundle payload = new Bundle();
        payload.putString("id", id);
        payload.putString("title", title);
        payload.putString("detail", detail);
        payload.putString("header", header);
        payload.putString("style", style.name());
        if (action != null) {
            payload.putString("actionId", action.id);
            payload.putString("actionLabel", action.label);
        }
        return payload;
    }
}
