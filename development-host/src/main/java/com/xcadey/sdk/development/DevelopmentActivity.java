package com.xcadey.sdk.development;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.xcadey.sdk.ConfigurationListener.Scope;
import com.xcadey.sdk.RideState;
import com.xcadey.sdk.host.ExtensionRuntime;
import com.xcadey.sdk.internal.Wire;

public final class DevelopmentActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ExtensionRuntime runtime = ExtensionRuntime.get(this);
        ScrollView scroll = new ScrollView(this);
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(12 * getResources().getDisplayMetrics().density);
        controls.setPadding(padding, padding, padding, padding);
        addButton(controls, "Manage extensions",
                () -> startActivity(ExtensionRuntime.managementIntent(this)));
        for (RideState rideState : RideState.values()) {
            addButton(controls, rideState.name(), () -> runtime.publishRideState(rideState));
        }
        addButton(controls, "Record in 5 seconds", () ->
                new Handler(Looper.getMainLooper()).postDelayed(
                        () -> runtime.publishRideState(RideState.RECORDING), 5_000));
        addButton(controls, "Publish sample data and lap", () -> publishDemo(runtime));
        addButton(controls, "Preview sample graphic", () -> previewDemo(runtime));
        scroll.addView(controls);
        setContentView(scroll);
    }

    private void publishDemo(ExtensionRuntime runtime) {
        Bundle metrics = new Bundle();
        metrics.putBoolean("active", true);
        metrics.putLong("sampledAtMillis", System.currentTimeMillis());
        metrics.putDouble("elapsedSeconds", 42);
        metrics.putString("source_elapsedSeconds", "rideEngine");
        runtime.publishLiveRideEvent(Wire.RIDE_METRICS, metrics);
        Bundle lap = new Bundle();
        lap.putInt("number", 1);
        lap.putString("trigger", "manual");
        lap.putLong("durationMillis", 42_000);
        runtime.publishLiveRideEvent(Wire.RIDE_LAP, lap);
        Bundle page = new Bundle();
        page.putString("id", "test-page");
        page.putString("profileName", "Development ride");
        page.putInt("index", 0);
        page.putInt("count", 1);
        runtime.publishLiveRideEvent(Wire.RIDE_PAGE, page);
        runtime.publishConfiguration(Scope.ACTIVE_RIDE_PROFILE, "{\"index\":0,"
                + "\"name\":\"Development ride\",\"rideActive\":true,\"dataPages\":[{"
                + "\"id\":\"test-page\",\"layout\":\"l2\",\"slots\":["
                + "{\"builtInFieldId\":\"speed\"},{\"builtInFieldId\":\"distance\"}]}],"
                + "\"autoLap\":{\"mode\":\"time\",\"distanceMeters\":5000,\"timeSeconds\":600}}");
    }

    private void previewDemo(ExtensionRuntime runtime) {
        FrameLayout frame = new FrameLayout(this);
        TextView placeholder = new TextView(this);
        placeholder.setText("Authorize the development sample to preview its timer");
        frame.addView(placeholder);
        int height = Math.round(120 * getResources().getDisplayMetrics().density);
        frame.setMinimumHeight(height);
        ExtensionRuntime.GraphicPreview preview = runtime.previewField(
                "com.xcadey.sdk.sample.development/ride-state-sample/ride-timer-card",
                views -> {
                    frame.removeAllViews();
                    frame.addView(views == null ? placeholder : views.apply(this, frame),
                            new FrameLayout.LayoutParams(-1, height));
                });
        frame.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left > 0 && right - left != oldRight - oldLeft) {
                preview.resize(right - left, height);
            }
        });
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Field preview")
                .setView(frame)
                .setPositiveButton(android.R.string.ok, null)
                .create();
        dialog.setOnDismissListener(ignored -> preview.dispose());
        dialog.show();
    }

    private void addButton(LinearLayout controls, String label, Runnable onClick) {
        Button button = new Button(this);
        button.setText(label);
        button.setOnClickListener(view -> onClick.run());
        controls.addView(button);
    }
}
