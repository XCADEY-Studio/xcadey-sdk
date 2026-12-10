package com.xcadey.sdk.sample;

import android.os.Handler;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.util.TypedValue;
import android.widget.RemoteViews;

import com.xcadey.sdk.ExtensionSensors;
import com.xcadey.sdk.FieldValue;
import com.xcadey.sdk.FieldValues;
import com.xcadey.sdk.FieldViewConfig;
import com.xcadey.sdk.FitField;
import com.xcadey.sdk.FitRideWriter;
import com.xcadey.sdk.GraphicFieldConfig;
import com.xcadey.sdk.MapCoordinate;
import com.xcadey.sdk.MapOverlayChange;
import com.xcadey.sdk.NumericFieldConfig;
import com.xcadey.sdk.RideMetrics;
import com.xcadey.sdk.XcadeyExtension;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class SampleExtension extends XcadeyExtension {
    private static final String NUMERIC_ELAPSED = "numeric-elapsed";
    private static final String NUMERIC_SPEED = "numeric-speed";
    static final String SHORTCUT_PREFS = "sample_shortcuts";
    static final String FUEL_POI = "sample-fuel-stop";
    static final String FUEL_POI_ACTION = "open-poi-settings";
    static boolean simulateDrop;
    static boolean simulateDualDrop;
    static boolean simulateLowBattery;
    private static int dualSequence;
    private static int mapLayerSequence;
    private final Set<String> reportedTimerConfigs = ConcurrentHashMap.newKeySet();

    @Override protected Runnable startFit(FitRideWriter writer) {
        if (!BuildConfig.DEBUG) return super.startFit(writer);
        Handler worker = new Handler(Looper.getMainLooper());
        long session = SystemClock.elapsedRealtime();
        FitField record = new FitField(30, FitField.Type.UINT16, "fit_service_record", "score");
        FitField summary = new FitField(31, FitField.Type.UINT16, "fit_service_session", "score");
        FitField marker = new FitField(32, FitField.Type.STRING, "fit_service_event", "");
        FitField sessionMode = new FitField(33, FitField.Type.ENUM, "fit_service_mode", "");
        Runnable write = () -> {
            writer.writeRecord(Collections.singletonList(record.value(42)),
                    result -> Log.i("XcadeySdkSample", "fitWriter=RECORD:" + session + ":" + result.status()));
            writer.writeSession(Collections.singletonList(summary.value(76)),
                    result -> Log.i("XcadeySdkSample", "fitWriter=SESSION:" + session + ":" + result.status()));
            writer.writeSession(Collections.singletonList(sessionMode.value(1)),
                    result -> Log.i("XcadeySdkSample", "fitWriter=MODE:" + session + ":" + result.status()));
            writer.writeEvent(Collections.singletonList(marker.value("fit service started")),
                    result -> Log.i("XcadeySdkSample", "fitWriter=EVENT:" + session + ":" + result.status()));
        };
        Log.i("XcadeySdkSample", "fitWriter=START:" + session);
        worker.postDelayed(write, 2400);
        return () -> {
            worker.removeCallbacks(write);
            Log.i("XcadeySdkSample", "fitWriter=CLEANUP:" + session);
            writer.writeEvent(Collections.singletonList(marker.value("closed writer")),
                    result -> Log.i("XcadeySdkSample", "fitWriter=CLOSED_WRITE:" + session + ":" + result.status()));
        };
    }

    @Override protected Runnable startFieldValues(String streamId, FieldValues.Emitter emitter) {
        if (!"paired-sample".equals(streamId)) return super.startFieldValues(streamId, emitter);
        Handler worker = new Handler(Looper.getMainLooper());
        long session = SystemClock.elapsedRealtime();
        Runnable measure = new Runnable() {
            int tick;

            @Override public void run() {
                tick++;
                Map<String, Double> values = new LinkedHashMap<>();
                values.put("sample-seconds", (double) tick);
                values.put("sample-power", 100.0 + 5 * tick);
                emitter.publish(values);
                if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "namedProducer=SAMPLE:" + session + ":" + tick);
                worker.postDelayed(this, 1000);
            }
        };
        if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "namedProducer=START:" + session);
        worker.post(measure);
        return () -> {
            worker.removeCallbacks(measure);
            if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "namedProducer=STOP:" + session);
        };
    }

    @Override protected void onBonusAction(String actionId) {
        if ("record-fuel".equals(actionId)) {
            SharedPreferences prefs = getSharedPreferences(SHORTCUT_PREFS, MODE_PRIVATE);
            int count = prefs.getInt("fuelCount", 0) + 1;
            prefs.edit().putInt("fuelCount", count).putLong("lastFuelMillis", System.currentTimeMillis()).apply();
            if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "shortcut=record-fuel count=" + count);
        } else if ("open-settings".equals(actionId)) {
            startActivity(new Intent(this, SampleSettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "shortcut=open-settings");
        }
    }
    @Override protected void onMapPoiAction(String poiId, String actionId) {
        if (!FUEL_POI.equals(poiId) || !FUEL_POI_ACTION.equals(actionId)) return;
        startActivity(new Intent(this, SampleSettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "poiAction=" + poiId + "/" + actionId);
    }

    @Override protected Runnable startMap(MapOverlayChange.Emitter emitter) {
        if (!BuildConfig.DEBUG) return super.startMap(emitter);
        int sequence = ++mapLayerSequence;
        double latitude = sequence % 2 == 0 ? 23.1295 : 23.1305;
        emitter.publish(Arrays.asList(
                MapOverlayChange.symbol("shared-dot", new MapCoordinate(latitude, 113.2660), 0xff00e5ef),
                MapOverlayChange.polyline("sample-layer-line", Arrays.asList(
                        new MapCoordinate(23.1274, 113.2618), new MapCoordinate(23.1274, 113.2659)),
                        0xff5e14ff, 8)));
        Log.i("XcadeySdkSample", "mapLayer=OPEN:" + sequence);
        return () -> Log.i("XcadeySdkSample", "mapLayer=CLEANUP:" + sequence);
    }

    @Override
    protected Runnable startScan(ExtensionSensors.Discovery discovery) {
        if (BuildConfig.DEBUG) {
            discovery.found("simulated-hr", "SDK simulated heart rate", ExtensionSensors.Role.HEART_RATE);
            discovery.found("simulated-speed", "SDK simulated speed", ExtensionSensors.Role.SPEED);
            discovery.found("simulated-cadence", "SDK simulated cadence", ExtensionSensors.Role.CADENCE);
            discovery.found("simulated-power", "SDK simulated power", ExtensionSensors.Role.POWER);
            discovery.found("simulated-dual", "SDK simulated dual", java.util.EnumSet.of(
                    ExtensionSensors.Role.CADENCE, ExtensionSensors.Role.POWER));
        }
        return () -> {};
    }

    @Override
    protected Runnable connectDevice(String id, ExtensionSensors.Connection connection) {
        if (!BuildConfig.DEBUG) return super.connectDevice(id, connection);
        Runnable report;
        switch (id) {
            case "simulated-hr": report = () -> connection.heartRate(118); break;
            case "simulated-speed": report = () -> connection.speed(7.5); break;
            case "simulated-cadence": report = () -> connection.cadence(86); break;
            case "simulated-power": report = () -> connection.power(215); break;
            case "simulated-dual": report = () -> {
                connection.power(247);
                connection.cadence(93);
            }; break;
            default: return super.connectDevice(id, connection);
        }
        Handler main = new Handler(Looper.getMainLooper());
        boolean dual = "simulated-dual".equals(id);
        int sequence = dual ? ++dualSequence : 0;
        if (dual) Log.i("XcadeySdkSample", "dualSensor=OPEN:" + sequence);
        connection.state(ExtensionSensors.State.CONNECTED);
        if (dual) {
            connection.battery(ExtensionSensors.BatteryStatus.GOOD, 76);
            connection.manufacturer("XCADEY SDK", "Dual Test Sensor", "SDK-DUAL-001");
        } else {
            connection.battery(76);
            connection.manufacturer("XCADEY SDK", "Sample");
        }
        Runnable measure = new Runnable() {
            @Override public void run() {
                if (dual && simulateDualDrop) {
                    simulateDualDrop = false;
                    Log.i("XcadeySdkSample", "dualSensor=DROP:" + sequence);
                    connection.state(ExtensionSensors.State.DISCONNECTED);
                    return;
                }
                if (dual && simulateLowBattery) {
                    simulateLowBattery = false;
                    connection.battery(ExtensionSensors.BatteryStatus.LOW, null);
                }
                if (simulateDrop && "simulated-hr".equals(id)) {
                    simulateDrop = false;
                    connection.state(ExtensionSensors.State.DISCONNECTED);
                    return;
                }
                report.run();
                main.postDelayed(this, 1000);
            }
        };
        main.post(measure);
        return () -> {
            main.removeCallbacks(measure);
            if (dual) Log.i("XcadeySdkSample", "dualSensor=CLEANUP:" + sequence);
        };
    }

    @Override
    protected String extensionId() {
        return "ride-state-sample";
    }

    @Override
    protected FieldValue evaluateField(String fieldId, RideMetrics metrics) {
        if ("power-per-heartbeat".equals(fieldId)) {
            Double watts = metrics.get(RideMetrics.Metric.POWER_WATTS);
            Double heartRate = metrics.get(RideMetrics.Metric.HEART_RATE_BPM);
            return watts != null && heartRate != null && heartRate > 0
                    ? FieldValue.number(watts / heartRate) : null;
        }
        Double elapsed = metrics.get(RideMetrics.Metric.ELAPSED_SECONDS);
        if (elapsed == null) return null;
        if (NUMERIC_ELAPSED.equals(fieldId)) return FieldValue.number(elapsed);
        if (NUMERIC_SPEED.equals(fieldId)) return FieldValue.number(7.5);
        if ("ride-seconds".equals(fieldId)) return FieldValue.number(elapsed);
        if (!"ride-timer-card".equals(fieldId)) return null;
        return timer(elapsed.intValue(), false, 0);
    }

    @Override
    protected FieldValue evaluateField(String fieldId, RideMetrics metrics, FieldViewConfig config) {
        if (config.supportsNumericDisplayUpdates()) {
            Double elapsed = metrics.get(RideMetrics.Metric.ELAPSED_SECONDS);
            if (elapsed != null && NUMERIC_ELAPSED.equals(fieldId)) return numericElapsed(elapsed, config);
            if (elapsed != null && NUMERIC_SPEED.equals(fieldId)) {
                return FieldValue.number(7.5, new NumericFieldConfig(GraphicFieldConfig.Format.SPEED, null, null));
            }
        }
        if (!"ride-timer-card".equals(fieldId)) return super.evaluateField(fieldId, metrics, config);
        Double elapsed = metrics.get(RideMetrics.Metric.ELAPSED_SECONDS);
        boolean compact = config.heightPx() > 0 && config.heightPx() < 80;
        int textSize = config.textSizeSp();
        if (BuildConfig.DEBUG && config.hasDisplayOptions() && config.widthPx() > 0 && config.heightPx() > 0
                && reportedTimerConfigs.size() < 24) {
            String display = (config.isPreview() ? "preview" : "ride") + ":"
                    + config.widthPx() + "x" + config.heightPx() + " text=" + textSize
                    + " alignment=" + config.alignment() + " header=" + config.showHeader()
                    + " border=" + config.showBorder() + " grid=" + config.gridColumns() + "x" + config.gridRows()
                    + " format=" + config.format().id();
            if (reportedTimerConfigs.add(display)) Log.i("XcadeySdkSample", "fieldDisplay=" + display);
        }
        if (compact && textSize > 0) textSize = Math.min(textSize, 18);
        boolean hideOwnTitle = compact || config.showHeader();
        if (config.isPreview()) return timer(42, hideOwnTitle, textSize);
        if (elapsed == null) return null;
        int seconds = elapsed.intValue();
        if (BuildConfig.DEBUG && config.supportsGraphicDisplayUpdates() && config.gridColumns() == 60) {
            return timerDisplayDemo(seconds, hideOwnTitle, textSize, config);
        }
        return timer(seconds, hideOwnTitle, textSize);
    }

    private FieldValue numericElapsed(double elapsed, FieldViewConfig config) {
        if (elapsed >= 20 && elapsed < 34) {
            String message = config.numericStatusMessage() == null ? "Waiting for sample" : null;
            Integer color = message == null ? null : 0xffad5500;
            return FieldValue.number(null, new NumericFieldConfig(null, message, color));
        }
        if (elapsed >= 10 && elapsed < 20 && config.format() != GraphicFieldConfig.Format.DURATION) {
            return FieldValue.number(elapsed, new NumericFieldConfig(GraphicFieldConfig.Format.DURATION, null, null));
        }
        if (config.numericStatusMessage() != null) {
            return FieldValue.number(elapsed, new NumericFieldConfig(null, "", null));
        }
        return FieldValue.number(elapsed);
    }

    private FieldValue timerDisplayDemo(int seconds, boolean hideOwnTitle, int textSize, FieldViewConfig config) {
        GraphicFieldConfig.Format format = GraphicFieldConfig.Format.NONE;
        if (seconds >= 12 && seconds < 28) format = GraphicFieldConfig.Format.DURATION;
        if (seconds >= 28 && seconds < 46) format = GraphicFieldConfig.Format.DECIMAL;
        if (format == GraphicFieldConfig.Format.NONE) {
            return FieldValue.graphic(timerView(seconds, hideOwnTitle, textSize), null,
                    new GraphicFieldConfig(true, format));
        }
        RemoteViews transparent = timerView(seconds, true, textSize);
        transparent.setInt(R.id.timer_card, "setBackgroundColor", Color.TRANSPARENT);
        transparent.setViewVisibility(R.id.elapsed, android.view.View.GONE);
        Boolean showHeader = config.showHeader() ? Boolean.FALSE : null;
        return FieldValue.graphic(transparent, (double) seconds, new GraphicFieldConfig(showHeader, format));
    }

    private FieldValue timer(int seconds, boolean hideTitle, int textSize) {
        return FieldValue.graphic(timerView(seconds, hideTitle, textSize));
    }

    private RemoteViews timerView(int seconds, boolean hideTitle, int textSize) {
        RemoteViews timer = new RemoteViews(getPackageName(), R.layout.extension_timer);
        timer.setInt(R.id.timer_card, "setBackgroundColor", 0xff17385b);
        timer.setViewVisibility(R.id.timer_title, hideTitle ? android.view.View.GONE : android.view.View.VISIBLE);
        timer.setViewVisibility(R.id.elapsed, android.view.View.VISIBLE);
        if (textSize > 0) timer.setTextViewTextSize(R.id.elapsed, TypedValue.COMPLEX_UNIT_SP, textSize);
        timer.setTextViewText(R.id.elapsed, String.format(Locale.ROOT, "%02d:%02d",
                seconds / 60, seconds % 60));
        return timer;
    }
}
