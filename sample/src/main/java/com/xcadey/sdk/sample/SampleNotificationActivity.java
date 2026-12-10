package com.xcadey.sdk.sample;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

/** A destination selected by an extension notification button. */
public class SampleNotificationActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        CharSequence name = getApplicationInfo().loadLabel(getPackageManager());
        TextView page = new TextView(this);
        int padding = Math.round(16 * getResources().getDisplayMetrics().density);
        page.setPadding(padding, padding, padding, padding);
        page.setTextSize(22);
        page.setText(name + "\n" + pageName());
        setContentView(page);
    }

    protected String pageName() { return "Notification details"; }
}
