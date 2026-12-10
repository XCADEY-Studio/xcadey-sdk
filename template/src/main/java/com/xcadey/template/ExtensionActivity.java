package com.xcadey.template;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

import com.xcadey.sdk.FitField;
import com.xcadey.sdk.RideState;
import com.xcadey.sdk.XcadeySystem;

import java.util.Collections;

public final class ExtensionActivity extends Activity implements XcadeySystem.Listener {
    private static final FitField MARKER = new FitField(0, FitField.Type.STRING, "ride_note", "");

    private XcadeySystem system;
    private TextView connectionStatus;
    private TextView rideStatus;
    private TextView markerResult;
    private Button markerButton;
    private boolean ready;
    private RideState state = RideState.IDLE;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.extension_activity);
        system = new XcadeySystem(this);
        connectionStatus = findViewById(R.id.connection_status);
        rideStatus = findViewById(R.id.ride_status);
        markerResult = findViewById(R.id.marker_result);
        markerButton = findViewById(R.id.mark_ride);
        onRideState(RideState.IDLE);
        markerButton.setOnClickListener(view -> system.writeFitEvent(
                Collections.singletonList(MARKER.value("extension_button")),
                result -> markerResult.setText(getString(R.string.marker_result, result.status()))));
    }

    @Override
    protected void onStart() {
        super.onStart();
        system.connect(this);
    }

    @Override
    protected void onStop() {
        system.disconnect();
        onStatus(XcadeySystem.Status.DISCONNECTED);
        onRideState(RideState.IDLE);
        super.onStop();
    }

    @Override
    public void onStatus(XcadeySystem.Status status) {
        ready = status == XcadeySystem.Status.READY;
        connectionStatus.setText(getString(R.string.connection_status, status));
        updateMarkerButton();
    }

    @Override
    public void onRideState(RideState state) {
        this.state = state;
        rideStatus.setText(getString(R.string.ride_status, state));
        updateMarkerButton();
    }

    private void updateMarkerButton() {
        markerButton.setEnabled(ready && state != RideState.IDLE);
    }
}
