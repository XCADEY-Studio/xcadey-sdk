package com.xcadey.sdk.sample;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

/** Sample shortcut destination, scoped to the extension package. */
public final class SampleSettingsActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        int count = getSharedPreferences(SampleExtension.SHORTCUT_PREFS, MODE_PRIVATE).getInt("fuelCount", 0);
        TextView view = new TextView(this);
        int padding = Math.round(16 * getResources().getDisplayMetrics().density);
        view.setPadding(padding, padding, padding, padding);
        view.setTextSize(20);
        view.setText("扩展设置\n补给记录 " + count);
        setContentView(view);
    }
}
