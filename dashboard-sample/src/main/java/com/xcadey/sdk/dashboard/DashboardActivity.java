package com.xcadey.sdk.dashboard;

import android.app.Activity;
import android.os.Bundle;
import android.widget.ImageView;

/** Shows the same layout thumbnail that the host displays in its picker. */
public final class DashboardActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.dashboard_setup);
        findViewById(R.id.preview_dashboard).setOnClickListener(view -> showPreview(false));
        findViewById(R.id.preview_large_speed).setOnClickListener(view -> showPreview(true));
        showPreview(false);
    }

    private void showPreview(boolean largeSpeed) {
        ImageView preview = findViewById(R.id.dashboard_preview);
        preview.setImageResource(largeSpeed ? R.drawable.large_speed_thumbnail : R.drawable.dashboard_thumbnail);
    }
}
