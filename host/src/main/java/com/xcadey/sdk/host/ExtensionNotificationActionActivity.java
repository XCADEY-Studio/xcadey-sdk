package com.xcadey.sdk.host;

import android.app.Activity;
import android.os.Bundle;

/** Receives immutable, host-created click intents from the notification shade. */
public final class ExtensionNotificationActionActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        try {
            ExtensionRuntime.get(this).openNotification(this, getIntent().getData());
        } finally {
            finish();
        }
    }
}
