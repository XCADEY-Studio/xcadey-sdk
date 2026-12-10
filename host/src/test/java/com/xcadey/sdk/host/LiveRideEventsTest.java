package com.xcadey.sdk.host;

import static org.junit.Assert.assertEquals;

import android.content.ComponentName;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import com.xcadey.sdk.internal.ILiveRideListener;
import com.xcadey.sdk.internal.Wire;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 27, manifest = Config.NONE)
public final class LiveRideEventsTest {
    private final ExtensionCatalog.Entry extension = new ExtensionCatalog.Entry(
            new ComponentName("com.example.extension", "ExampleService"),
            10024, "example", "Example", "certificate", Collections.emptyMap());
    private final AtomicBoolean granted = new AtomicBoolean();
    private final LiveRideEvents events = new LiveRideEvents(
            new Handler(Looper.getMainLooper()), ignored -> granted.get());
    private final Recording listener = new Recording();

    @Test
    public void metricsCoalesceAndAnotherUidCannotAcknowledgeThem() {
        granted.set(true);
        events.subscribe(extension, Wire.RIDE_METRICS, listener);
        assertEquals(Arrays.asList(0.0), listener.metrics);

        events.publish(Wire.RIDE_METRICS, metrics(10));
        events.publish(Wire.RIDE_METRICS, metrics(11));
        events.acknowledge(extension.uid + 1, listener.lastSequence, listener);
        assertEquals(1, listener.metrics.size());

        events.acknowledge(extension.uid, listener.lastSequence, listener);
        assertEquals(Arrays.asList(0.0, 11.0), listener.metrics);

        events.idle();
        events.acknowledge(extension.uid, listener.lastSequence, listener);
        assertEquals(Arrays.asList(0.0, 11.0, 0.0), listener.metrics);
    }

    @Test
    public void grantsAreLiveAndLapsAreNotReplayed() {
        events.subscribe(extension, Wire.RIDE_LAP | Wire.RIDE_PAGE, listener);
        events.publish(Wire.RIDE_LAP, new Bundle());
        assertEquals(0, listener.laps);
        assertEquals(Arrays.asList(false), listener.access);

        granted.set(true);
        events.onGrantChanged(extension.packageName());
        assertEquals(Arrays.asList(false, true), listener.access);
        assertEquals(0, listener.laps);
        assertEquals(1, listener.pages);

        events.publish(Wire.RIDE_LAP, new Bundle());
        assertEquals(1, listener.laps);
        granted.set(false);
        events.onGrantChanged(extension.packageName());
        events.publish(Wire.RIDE_LAP, new Bundle());
        assertEquals(1, listener.laps);
        assertEquals(Arrays.asList(false, true, false), listener.access);
    }

    @Test
    public void removingPackageStopsDeliveryAndCancelsTheClientGrant() {
        granted.set(true);
        events.subscribe(extension, Wire.RIDE_LAP, listener);
        events.removePackage(extension.packageName());
        events.publish(Wire.RIDE_LAP, new Bundle());
        assertEquals(0, listener.laps);
        assertEquals(Arrays.asList(true, false), listener.access);
    }

    @Test
    public void nativeMetricSubscriptionSendsOnlyItsMetricAndRetainsGrantAndBackpressure() {
        granted.set(true);
        events.subscribeMetric(extension, "elapsedSeconds", listener);
        assertEquals(Bundle.EMPTY.keySet(), listener.lastPayload.keySet());
        Bundle sample = metrics(10);
        sample.putBoolean("active", true);
        sample.putLong("sampledAtMillis", 1234);
        sample.putString("source_elapsedSeconds", "rideEngine");
        sample.putDouble("heartRateBpm", 120);
        sample.putString("source_heartRateBpm", "sensor");
        events.publish(Wire.RIDE_METRICS, sample);
        assertEquals(1, listener.metrics.size());
        events.acknowledge(extension.uid, listener.lastSequence, listener);
        assertEquals(Set.of("active", "sampledAtMillis", "elapsedSeconds", "source_elapsedSeconds"),
                listener.lastPayload.keySet());
        assertEquals(10.0, listener.lastPayload.getDouble("elapsedSeconds"), 0);
        granted.set(false);
        events.onGrantChanged(extension.packageName());
        events.acknowledge(extension.uid, listener.lastSequence, listener);
        events.publish(Wire.RIDE_METRICS, sample);
        assertEquals(Arrays.asList(true, false), listener.access);
        assertEquals(2, listener.metrics.size());
    }

    private static Bundle metrics(double seconds) {
        Bundle values = new Bundle();
        values.putDouble("elapsedSeconds", seconds);
        return values;
    }

    private static final class Recording extends ILiveRideListener.Stub {
        final List<Boolean> access = new ArrayList<>();
        final List<Double> metrics = new ArrayList<>();
        Bundle lastPayload;
        long lastSequence;
        int laps;
        int pages;

        @Override
        public void onAccess(boolean allowed) {
            access.add(allowed);
        }

        @Override
        public void onEvent(int kind, long sequence, Bundle payload) {
            if (kind == Wire.RIDE_METRICS) {
                metrics.add(payload.getDouble("elapsedSeconds"));
                lastPayload = payload;
                lastSequence = sequence;
            } else if (kind == Wire.RIDE_LAP) {
                laps++;
            } else if (kind == Wire.RIDE_PAGE) {
                pages++;
            }
        }
    }
}
