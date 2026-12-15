package com.xcadey.sdk.sample;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.util.Log;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.xcadey.sdk.BikeConfiguration;
import com.xcadey.sdk.ConfigurationListener;
import com.xcadey.sdk.ActiveRideProfile;
import com.xcadey.sdk.AudioAlertSettings;
import com.xcadey.sdk.DeviceInfo;
import com.xcadey.sdk.ExtensionPermissionStates;
import com.xcadey.sdk.ExtensionRadio;
import com.xcadey.sdk.ExtensionNotification;
import com.xcadey.sdk.ExtensionRideAlert;
import com.xcadey.sdk.FitAlertEvent;
import com.xcadey.sdk.FitEbikeMetric;
import com.xcadey.sdk.FitField;
import com.xcadey.sdk.FitPedalingMetric;
import com.xcadey.sdk.RideWorkout;
import com.xcadey.sdk.MapCoordinate;
import com.xcadey.sdk.MapOverlayChange;
import com.xcadey.sdk.MapOverlayFile;
import com.xcadey.sdk.MapPoi;
import com.xcadey.sdk.OperationResult;
import com.xcadey.sdk.PoiCategory;
import com.xcadey.sdk.RideAction;
import com.xcadey.sdk.RideState;
import com.xcadey.sdk.LiveRideListener;
import com.xcadey.sdk.RideLap;
import com.xcadey.sdk.RideMetrics;
import com.xcadey.sdk.RideMetricUpdate;
import com.xcadey.sdk.RideNavigation;
import com.xcadey.sdk.RidePage;
import com.xcadey.sdk.RideRoute;
import com.xcadey.sdk.RoutePoi;
import com.xcadey.sdk.RiderProfile;
import com.xcadey.sdk.RidingLocation;
import com.xcadey.sdk.SavedSensor;
import com.xcadey.sdk.SavedPoi;
import com.xcadey.sdk.XcadeySystem;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.EnumSet;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.HashMap;
import java.util.function.Consumer;

public final class SampleActivity extends Activity implements XcadeySystem.Listener, LiveRideListener,
        ConfigurationListener {
    private static final FitField FIT_RECORD = new FitField(0, FitField.Type.FLOAT32, "xc_record_quality", "score");
    private static final FitField FIT_SESSION = new FitField(1, FitField.Type.UINT16, "xc_session_score", "score");
    private static final FitField FIT_EVENT = new FitField(2, FitField.Type.STRING, "xc_marker_note", "");
    private static final MapCoordinate NORTH_ICON_POINT = new MapCoordinate(23.1305, 113.2624);
    private static final MapCoordinate EAST_ICON_POINT = new MapCoordinate(23.1305, 113.2660);
    private static final List<MapCoordinate> THIN_MAP_LINE = Arrays.asList(
            new MapCoordinate(23.1284, 113.2618), new MapCoordinate(23.1284, 113.2659));
    private static final List<MapCoordinate> WIDE_MAP_LINE = Arrays.asList(
            new MapCoordinate(23.1274, 113.2618), new MapCoordinate(23.1274, 113.2659));
    private static final List<String> MAP_STYLE_IDS =
            Arrays.asList("north-icon", "east-icon", "thin-line", "wide-line", "legacy-dot");
    private static final boolean ALPHA800 = "com.xcadey.bike_computer".equals(BuildConfig.HOST_PACKAGE);
    private static final String SAMPLE_OVERLAY_ID = "guangdong-ab-demo";
    private boolean fitCheckEnabled;
    private boolean fitCheckWriting;
    private boolean fitCheckEventWritten;
    private Integer workoutFeelTest;
    private RideState fitCheckRide = RideState.IDLE;
    private Integer workoutRpeTestTenths;
    private XcadeySystem system;
    private TextView statusText;
    private XcadeySystem.Operation permissionQuery;
    private TextView rideText;
    private TextView metricsText;
    private TextView lapText;
    private TextView pageText;
    private TextView profileText;
    private TextView bikesText;
    private TextView sensorsText;
    private TextView deviceText;
    private TextView serialText;
    private TextView activeProfileText;
    private TextView audioAlertText;
    private TextView workoutText;
    private TextView navigationText;
    private TextView routeText;
    private TextView locationText;
    private TextView actionText;
    private XcadeySystem.Operation request;
    private XcadeySystem.Operation fieldStream;
    private String fieldStreamKey;
    private static final String FIELD_VALUES_KEY = "com.xcadey.sdk.sample.FIELD_VALUES_KEY";
    private static final String FIELD_VALUES_COMMAND = "com.xcadey.sdk.sample.FIELD_VALUES_COMMAND";
    private final Map<String, XcadeySystem.Operation> pairedSubscriptions = new HashMap<>();
    private String pairedStreamKey;
    private static final String NOTIFICATION_COMMAND = "com.xcadey.sdk.sample.NOTIFICATION_COMMAND";
    private static final String MAP_BATCH_COMMAND = "com.xcadey.sdk.sample.MAP_BATCH_COMMAND";
    private static final String SHOW_MAP_COMMAND = "com.xcadey.sdk.sample.SHOW_MAP_COMMAND";
    private static final String METRIC_STREAM_QA = "com.xcadey.sdk.sample.METRIC_STREAM_QA";
    private static final String LOCAL_CLOCK_QA = "com.xcadey.sdk.sample.LOCAL_CLOCK_QA";
    private static final String SOLAR_METRICS_QA = "com.xcadey.sdk.sample.SOLAR_METRICS_QA";
    private static final String HEART_RATE_RESERVE_QA = "com.xcadey.sdk.sample.HEART_RATE_RESERVE_QA";
    private static final String METRIC_STREAM_CANCEL = "com.xcadey.sdk.sample.METRIC_STREAM_CANCEL";
    private static final String CLASSIFIED_PIN_QA = "com.xcadey.sdk.sample.CLASSIFIED_PIN_QA";
    private static final String PIN_QA_NAME = "SDK Coffee QA 147";
    private static final String SENSOR_TEST_COMMAND = "com.xcadey.sdk.sample.SENSOR_TEST_COMMAND";
    private static final String ALERT_TEST_COMMAND = "com.xcadey.sdk.sample.ALERT_TEST_COMMAND";
    private static final String SAMPLE_RIDE_ALERT_ID = "shared-alert";
    private static final String SAMPLE_NOTIFICATION_ID = "sample-styled";
    private String pendingNotificationCommand;
    private String pendingMapBatchCommand;
    private String pendingShowMapCommand;
    private boolean metricStreamQa;
    private boolean localClockQa;
    private final EnumSet<RideMetrics.Metric> extendedMetrics = EnumSet.noneOf(RideMetrics.Metric.class);
    private boolean extendedMetricsSubscribed;
    private XcadeySystem.Operation elapsedMetric;
    private XcadeySystem.Operation ebikeMetric;
    private XcadeySystem.Operation clockMetric;
    private boolean pendingClassifiedPin;
    private String pendingRideAlertCommand;
    private Long pendingAbsolutePressure;
    private Double pendingCoreTemperature;
    private Double pendingRespirationRate;
    private FitPedalingMetric pendingPedalingMetric;
    private double pendingPedalingPercent;
    private boolean pendingPedalingAverage;
    private FitEbikeMetric pendingEbikeMetric;
    private int pendingEbikeValue;
    private boolean pendingFitMapping;
    private String pendingFitIntegerTypes;
    private String pendingFitAlertEvent;
    private boolean ready;
    private final Handler displayTest = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (BuildConfig.DEBUG) fieldStreamKey = getIntent().getStringExtra("com.xcadey.sdk.sample.FIELD_STREAM_KEY");
        if (BuildConfig.DEBUG) pairedStreamKey = getIntent().getStringExtra(FIELD_VALUES_KEY);
        if (BuildConfig.DEBUG) pendingNotificationCommand = getIntent().getStringExtra(NOTIFICATION_COMMAND);
        if (BuildConfig.DEBUG) pendingMapBatchCommand = getIntent().getStringExtra(MAP_BATCH_COMMAND);
        if (BuildConfig.DEBUG) pendingShowMapCommand = getIntent().getStringExtra(SHOW_MAP_COMMAND);
        metricStreamQa = BuildConfig.DEBUG && getIntent().getBooleanExtra(METRIC_STREAM_QA, false);
        localClockQa = BuildConfig.DEBUG && getIntent().getBooleanExtra(LOCAL_CLOCK_QA, false);
        if (BuildConfig.DEBUG && getIntent().getBooleanExtra(SOLAR_METRICS_QA, false)) {
            extendedMetrics.addAll(EnumSet.of(
                    RideMetrics.Metric.SUNRISE_LOCAL_SECONDS, RideMetrics.Metric.SUNSET_LOCAL_SECONDS,
                    RideMetrics.Metric.SECONDS_TO_SUNRISE, RideMetrics.Metric.SECONDS_TO_SUNSET));
        } else if (BuildConfig.DEBUG && getIntent().getBooleanExtra(HEART_RATE_RESERVE_QA, false)) {
            extendedMetrics.addAll(EnumSet.of(
                    RideMetrics.Metric.HEART_RATE_RESERVE_PERCENT,
                    RideMetrics.Metric.AVERAGE_HEART_RATE_RESERVE_PERCENT,
                    RideMetrics.Metric.LAP_HEART_RATE_RESERVE_PERCENT));
        }
        pendingClassifiedPin = BuildConfig.DEBUG && getIntent().getBooleanExtra(CLASSIFIED_PIN_QA, false);
        if (BuildConfig.DEBUG) pendingRideAlertCommand = getIntent().getStringExtra(ALERT_TEST_COMMAND);
        if (BuildConfig.DEBUG) runSensorTestCommand(getIntent().getStringExtra(SENSOR_TEST_COMMAND));
        fitCheckEnabled = BuildConfig.DEBUG && getIntent().getBooleanExtra("com.xcadey.sdk.sample.FIT_CHECK", false);
        String rpeExtra = "com.xcadey.sdk.sample.FIT_RPE_TENTHS";
        if (BuildConfig.DEBUG && getIntent().hasExtra(rpeExtra)) {
            workoutRpeTestTenths = getIntent().getIntExtra(rpeExtra, -1);
        }
        String feelExtra = "com.xcadey.sdk.sample.FIT_WORKOUT_FEEL";
        if (BuildConfig.DEBUG && getIntent().hasExtra(feelExtra)) {
            workoutFeelTest = getIntent().getIntExtra(feelExtra, -1);
        }
        String pressureExtra = "com.xcadey.sdk.sample.FIT_ABSOLUTE_PRESSURE_PA";
        if (BuildConfig.DEBUG && getIntent().hasExtra(pressureExtra)) {
            pendingAbsolutePressure = getIntent().getLongExtra(pressureExtra, -1);
        }
        String coreTemperatureExtra = "com.xcadey.sdk.sample.FIT_CORE_TEMPERATURE";
        if (BuildConfig.DEBUG && getIntent().hasExtra(coreTemperatureExtra)) {
            pendingCoreTemperature = (double) getIntent().getFloatExtra(coreTemperatureExtra, Float.NaN);
        }
        String respirationExtra = "com.xcadey.sdk.sample.FIT_RESPIRATION_RATE";
        if (BuildConfig.DEBUG && getIntent().hasExtra(respirationExtra)) {
            pendingRespirationRate = (double) getIntent().getFloatExtra(respirationExtra, Float.NaN);
        }
        if (BuildConfig.DEBUG) {
            String metricName = getIntent().getStringExtra("com.xcadey.sdk.sample.FIT_PEDALING_METRIC");
            for (FitPedalingMetric metric : FitPedalingMetric.values()) {
                if (metric.name().equals(metricName)) pendingPedalingMetric = metric;
            }
            pendingPedalingPercent = getIntent().getFloatExtra(
                    "com.xcadey.sdk.sample.FIT_PEDALING_PERCENT", Float.NaN);
            pendingPedalingAverage = getIntent().getBooleanExtra(
                    "com.xcadey.sdk.sample.FIT_PEDALING_AVERAGE", false);
            String ebikeMetricName = getIntent().getStringExtra("com.xcadey.sdk.sample.FIT_EBIKE_METRIC");
            for (FitEbikeMetric metric : FitEbikeMetric.values()) {
                if (metric.name().equals(ebikeMetricName)) pendingEbikeMetric = metric;
            }
            pendingEbikeValue = getIntent().getIntExtra("com.xcadey.sdk.sample.FIT_EBIKE_VALUE", -1);
        }
        pendingFitMapping = BuildConfig.DEBUG
                && getIntent().getBooleanExtra("com.xcadey.sdk.sample.FIT_NATIVE_MAPPING", false);
        if (BuildConfig.DEBUG) {
            pendingFitAlertEvent = getIntent().getStringExtra("com.xcadey.sdk.sample.FIT_ALERT_EVENT");
            pendingFitIntegerTypes = getIntent().getStringExtra("com.xcadey.sdk.sample.FIT_INTEGER_TYPES");
        }
        system = new XcadeySystem(this, new ComponentName(BuildConfig.HOST_PACKAGE,
                "com.xcadey.sdk.host.XcadeyHostService"));
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(12 * getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding, padding, padding);

        statusText = new TextView(this);
        rideText = new TextView(this);
        metricsText = new TextView(this);
        lapText = new TextView(this);
        pageText = new TextView(this);
        profileText = new TextView(this);
        bikesText = new TextView(this);
        sensorsText = new TextView(this);
        deviceText = new TextView(this);
        serialText = new TextView(this);
        activeProfileText = new TextView(this);
        audioAlertText = new TextView(this);
        workoutText = new TextView(this);
        navigationText = new TextView(this);
        routeText = new TextView(this);
        locationText = new TextView(this);
        actionText = new TextView(this);
        Button connect = new Button(this);
        connect.setText("Connect");
        connect.setOnClickListener(view -> connect());
        Button disconnect = new Button(this);
        disconnect.setText("Disconnect");
        disconnect.setOnClickListener(view -> system.disconnect());
        LinearLayout permissionButtons = new LinearLayout(this);
        addAction(permissionButtons, "Read permissions", this::showPermissions);
        addAction(permissionButtons, "Open permissions", this::openPermissions);
        content.addView(permissionButtons);
        content.addView(statusText);
        content.addView(rideText);
        content.addView(metricsText);
        content.addView(lapText);
        content.addView(pageText);
        content.addView(profileText);
        content.addView(bikesText);
        content.addView(sensorsText);
        content.addView(deviceText);
        content.addView(serialText);
        content.addView(activeProfileText);
        content.addView(audioAlertText);
        content.addView(workoutText);
        content.addView(routeText);
        if (BuildConfig.DEBUG) {
            LinearLayout appearance = new LinearLayout(this);
            addAction(appearance, "Wallpaper test", () -> testWallpaper(false));
            addAction(appearance, "Clear wallpaper", () -> testWallpaper(true));
            content.addView(appearance);
            LinearLayout pages = new LinearLayout(this);
            addAction(pages, "Prev page", () -> testRideUi(RideAction.PREVIOUS_PAGE));
            addAction(pages, "Next page", () -> testRideUi(RideAction.NEXT_PAGE));
            content.addView(pages);
            LinearLayout panels = new LinearLayout(this);
            addAction(panels, "Quick settings", () -> testRideUi(RideAction.OPEN_QUICK_SETTINGS));
            addAction(panels, "Ride shortcuts", () -> testRideUi(RideAction.OPEN_RIDE_SHORTCUTS));
            content.addView(panels);
            LinearLayout panelKeys = new LinearLayout(this);
            addAction(panelKeys, "Panel back", () -> testRideUi(RideAction.BACK_IN_RIDE_PANEL));
            addAction(panelKeys, "Panel confirm", () -> testRideUi(RideAction.CONFIRM_IN_RIDE_PANEL));
            content.addView(panelKeys);
            LinearLayout mapStyles = new LinearLayout(this);
            addAction(mapStyles, "Map styles", () -> displayTest.postDelayed(this::checkMapStyles, 4_000));
            addAction(mapStyles, "Update styles", () -> displayTest.postDelayed(this::updateMapStyles, 4_000));
            addAction(mapStyles, "Clear styles", () -> displayTest.postDelayed(() -> clearMapStyles(0), 4_000));
            content.addView(mapStyles);
        }
        content.addView(connect);
        content.addView(disconnect);
        content.addView(actionText);
        if (ALPHA800) addFileExamples(content);
        LinearLayout rideControls = new LinearLayout(this);
        addAction(rideControls, "Lap", () -> system.perform(RideAction.MARK_LAP, this::operationFinished));
        addAction(rideControls, "Pause", () -> system.perform(RideAction.PAUSE, this::operationFinished));
        addAction(rideControls, "Resume", () -> system.perform(RideAction.RESUME, this::operationFinished));
        content.addView(rideControls);
        LinearLayout reminders = new LinearLayout(this);
        addAction(reminders, "Alert", () -> system.showRideAlert(
                "sample", "Extension reminder", "Sample ride alert", 10_000, this::operationFinished));
        addAction(reminders, "Beep", () -> system.playBeepPattern(
                new int[] { 650, 0, 850 }, new int[] { 100, 60, 100 }, this::operationFinished));
        addAction(reminders, "Notify", () -> showNotification(false, false));
        addAction(reminders, "Clear", () -> system.clearNotification(SAMPLE_NOTIFICATION_ID, this::operationFinished));
        content.addView(reminders);
        LinearLayout styledReminder = new LinearLayout(this);
        addAction(styledReminder, "Styled ride alert", () -> system.showRideAlert(new ExtensionRideAlert(
                "sample", "Fuel reminder", "Take a drink", 12_000, mapArrow(Color.WHITE),
                0xff16324f, 0xffffedb3), this::operationFinished));
        content.addView(styledReminder);
        LinearLayout persistentReminder = new LinearLayout(this);
        addAction(persistentReminder, "Persistent alert", () -> displayTest.postDelayed(
                () -> showPersistentRideAlert("Fuel reminder", this::operationFinished), 2_800));
        addAction(persistentReminder, "Clear ride alert", () -> system.clearRideAlert(
                SAMPLE_RIDE_ALERT_ID, this::operationFinished));
        content.addView(persistentReminder);
        EditText url = new EditText(this);
        url.setSingleLine(true);
        url.setHint("HTTP test URL");
        url.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        url.setImeOptions(EditorInfo.IME_ACTION_DONE);
        url.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(url.getWindowToken(), 0);
            url.clearFocus();
            return true;
        });
        if (BuildConfig.DEBUG) {
            String testUrl = getIntent().getStringExtra("com.xcadey.sdk.sample.HTTP_URL");
            if (testUrl != null) url.setText(testUrl);
        }
        content.addView(url);
        LinearLayout network = new LinearLayout(this);
        addAction(network, "GET", () -> {
            if (request != null) request.cancel();
            request = system.makeHttpRequest("GET", url.getText().toString(),
                    Collections.emptyMap(), null, true, this::operationFinished);
        });
        addAction(network, "Cancel", () -> {
            if (request != null) request.cancel();
            request = null;
        });
        content.addView(network);
        if (BuildConfig.DEBUG) {
            LinearLayout display = new LinearLayout(this);
            addAction(display, "Display check", () -> {
                displayTest.removeCallbacksAndMessages(null);
                actionText.setText("Return to the ride. Screen off in 4 s, on in 10 s.");
                displayTest.postDelayed(() -> performDisplay(RideAction.TURN_SCREEN_OFF), 4_000);
                displayTest.postDelayed(() -> performDisplay(RideAction.TURN_SCREEN_ON), 10_000);
            });
            content.addView(display);
            LinearLayout map = new LinearLayout(this);
            addAction(map, "Map check", () -> displayTest.postDelayed(this::checkMap, 4_000));
            addAction(map, "POI test", () -> displayTest.postDelayed(this::checkPoi, 4_000));
            content.addView(map);
            LinearLayout radios = new LinearLayout(this);
            addAction(radios, "Radio check", this::checkRadios);
            addAction(radios, "Drop test sensor", () -> SampleExtension.simulateDrop = true);
            content.addView(radios);
            LinearLayout dualSensor = new LinearLayout(this);
            addAction(dualSensor, "Drop dual sensor", () -> SampleExtension.simulateDualDrop = true);
            content.addView(dualSensor);
            LinearLayout radioLifetime = new LinearLayout(this);
            addAction(radioLifetime, "Hold radios", () -> {
                system.requestRadio(ExtensionRadio.BLUETOOTH, "lifetime", result -> logRadio("holdBluetooth", result));
                system.requestRadio(ExtensionRadio.ANT, "lifetime", result -> logRadio("holdAnt", result));
            });
            content.addView(radioLifetime);
            LinearLayout places = new LinearLayout(this);
            addAction(places, "Pin check", () -> system.launchPinDrop(new MapCoordinate(23.1291, 113.2644),
                    "SDK POI QA", result -> {
                        Log.i("XcadeySdkSample", "launchPinDrop=" + result.status());
                        operationFinished(result);
                    }));
            if (!ALPHA800) {
                addAction(places, "Course check", this::importSampleCourse);
                addAction(places, "Overlay list", this::listSampleOverlays);
            }
            content.addView(places);
            content.addView(navigationText);
            content.addView(locationText);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        setContentView(scroll);
        content.setFocusableInTouchMode(true);
        content.requestFocus();
        connect();
    }

    private void addFileExamples(LinearLayout content) {
        LinearLayout install = new LinearLayout(this);
        addAction(install, "Install overlay A", () -> setSampleOverlay("cyan.xml", "Guangdong demo A"));
        addAction(install, "Replace with B", () -> setSampleOverlay("magenta.xml", "Guangdong demo B"));
        content.addView(install);

        LinearLayout manage = new LinearLayout(this);
        addAction(manage, "Overlay list", this::listSampleOverlays);
        addAction(manage, "Remove overlay", () -> system.removeMapOverlayFile(SAMPLE_OVERLAY_ID,
                result -> showFileResult("Remove overlay: " + result.status())));
        content.addView(manage);

        LinearLayout course = new LinearLayout(this);
        addAction(course, "Course check", this::importSampleCourse);
        content.addView(course);
    }

    private void setSampleOverlay(String themeAsset, String label) {
        File map = null;
        File theme = null;
        try {
            // These three fixtures total less than 24 KiB. Prepare larger files off the UI thread.
            map = copyOverlayAsset("guangdong-field-test.map");
            theme = copyOverlayAsset(themeAsset);
            try (ParcelFileDescriptor mapFd = ParcelFileDescriptor.open(map, ParcelFileDescriptor.MODE_READ_ONLY);
                 ParcelFileDescriptor themeFd = ParcelFileDescriptor.open(theme, ParcelFileDescriptor.MODE_READ_ONLY)) {
                // The two buttons use the same ID so theme B replaces A.
                system.setMapOverlayFile(SAMPLE_OVERLAY_ID, label, mapFd, themeFd,
                        result -> showFileResult(label + ": " + result.status()));
            }
        } catch (IOException failure) {
            Log.w("XcadeySdkSample", "Unable to prepare sample overlay", failure);
            showFileResult("Unable to open sample overlay files");
        } finally {
            // The SDK has handed the descriptors to Android before returning.
            if (map != null) map.delete();
            if (theme != null) theme.delete();
        }
    }

    private File copyOverlayAsset(String asset) throws IOException {
        try (InputStream input = getAssets().open("offline-overlay/" + asset)) {
            File file = File.createTempFile("sdk-overlay-", ".tmp", getCacheDir());
            try {
                Files.copy(input, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
                return file;
            } catch (IOException failure) {
                file.delete();
                throw failure;
            }
        }
    }

    private void listSampleOverlays() {
        system.listMapOverlayFiles(result -> {
            StringBuilder message = new StringBuilder("Overlay list: ").append(result.status());
            if (result.status() == OperationResult.Status.OK) {
                List<MapOverlayFile> files = result.mapOverlayFiles();
                message.append(" · ").append(files.size());
                for (MapOverlayFile file : files) {
                    message.append("\n").append(file.id()).append(" · ").append(file.label());
                }
            }
            showFileResult(message.toString());
        });
    }

    private void showFileResult(String message) {
        actionText.setText(message);
        Log.i("XcadeySdkSample", message);
    }

    private void checkRadios() {
        system.requestRadio(ExtensionRadio.BLUETOOTH, "first", first -> {
            logRadio("bluetoothFirst", first);
            if (first.status() != OperationResult.Status.OK) return;
            system.requestRadio(ExtensionRadio.BLUETOOTH, "second", second -> {
                logRadio("bluetoothSecond", second);
                system.releaseRadio(ExtensionRadio.BLUETOOTH, "first", released -> {
                    logRadio("bluetoothPartialRelease", released);
                    system.releaseRadio(ExtensionRadio.BLUETOOTH, "second", last -> logRadio("bluetoothFinalRelease", last));
                });
            });
        });
        system.requestRadio(ExtensionRadio.ANT, "serial", ant -> {
            logRadio("antAcquire", ant);
            if (ant.status() == OperationResult.Status.OK) {
                system.releaseRadio(ExtensionRadio.ANT, "serial", released -> logRadio("antRelease", released));
            }
        });
    }

    /** Writes a short GPX loop to the cache and offers it to the rider as a course. */
    private void importSampleCourse() {
        StringBuilder gpx = new StringBuilder("<gpx xmlns=\"http://www.topografix.com/GPX/1/1\" version=\"1.1\">"
                + "<trk><name>SDK course QA</name><trkseg>");
        for (int index = 0; index <= 36; index++) {
            double angle = Math.toRadians(index * 10);
            gpx.append(String.format(Locale.US, "<trkpt lat=\"%.6f\" lon=\"%.6f\"><ele>%.1f</ele></trkpt>",
                    23.1291 + 0.01 * Math.sin(angle), 113.2644 + 0.01 * Math.cos(angle), 20 + 15 * Math.sin(angle)));
        }
        gpx.append("</trkseg></trk></gpx>");
        File course = new File(getCacheDir(), "sdk-course-qa.gpx");
        try (FileOutputStream output = new FileOutputStream(course)) {
            output.write(gpx.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException failed) {
            Log.w("XcadeySdkSample", "importCourse", failed);
            return;
        }
        try (ParcelFileDescriptor file = ParcelFileDescriptor.open(course, ParcelFileDescriptor.MODE_READ_ONLY)) {
            system.importCourse(null, file, result -> {
                showFileResult("importCourse=" + result.status());
            });
        } catch (IOException failed) {
            Log.w("XcadeySdkSample", "importCourse", failed);
        }
    }

    private void logRadio(String action, OperationResult result) {
        Log.i("XcadeySdkSample", action + "=" + result.status());
        operationFinished(result);
    }

    private void checkMap() {
        system.showMapPage(result -> {
            Log.i("XcadeySdkSample", "mapShow=" + result.status());
            if (result.status() != OperationResult.Status.OK) return;
            displayTest.postDelayed(() -> {
                system.zoomMap(true, zoom -> Log.i("XcadeySdkSample", "mapZoom=" + zoom.status()));
                double latitude = getIntent().getFloatExtra("com.xcadey.sdk.sample.MAP_LATITUDE", 0);
                double longitude = getIntent().getFloatExtra("com.xcadey.sdk.sample.MAP_LONGITUDE", 0);
                MapCoordinate point = new MapCoordinate(latitude, longitude);
                MapCoordinate next = new MapCoordinate(latitude + 0.0004, longitude + 0.0004);
                system.setMapSymbol("map-test-symbol", point, 0xffe00075, symbol -> {
                    Log.i("XcadeySdkSample", "mapSymbol=" + symbol.status());
                    system.setMapPolyline("map-test-line", Arrays.asList(point, next), 0xffe00075,
                            line -> Log.i("XcadeySdkSample", "mapLine=" + line.status()));
                });
            }, 3_000);
            displayTest.postDelayed(() -> {
                system.removeMapOverlay("map-test-symbol",
                        symbol -> Log.i("XcadeySdkSample", "mapRemoveSymbol=" + symbol.status()));
                system.removeMapOverlay("map-test-line",
                        line -> Log.i("XcadeySdkSample", "mapRemoveLine=" + line.status()));
            }, 10_000);
        });
    }

    private void testRideUi(RideAction action) {
        displayTest.postDelayed(() -> system.perform(action, result -> {
            Log.i("XcadeySdkSample", "rideUi=" + action.name() + ":" + result.status());
            operationFinished(result);
        }), 3_000);
    }

    private void checkMapStyles() {
        system.showMapPage(result -> {
            logMapStyle("show", result);
            if (result.status() == OperationResult.Status.OK) {
                displayTest.postDelayed(this::drawMapStyles, 2_000);
            }
        });
    }

    private void drawMapStyles() {
        system.setMapIcon("north-icon", NORTH_ICON_POINT, mapArrow(0xffe600a5), 0, north -> {
            logMapStyle("north", north);
            system.setMapIcon("east-icon", EAST_ICON_POINT, mapArrow(0xff00e5ef), 90, east -> {
                logMapStyle("east", east);
                system.setMapPolyline("thin-line", THIN_MAP_LINE, 0xffff6218, 2, thin -> {
                    logMapStyle("line2dp", thin);
                    system.setMapPolyline("wide-line", WIDE_MAP_LINE, 0xff5e14ff, 12, wide -> {
                        logMapStyle("line12dp", wide);
                        system.setMapSymbol("legacy-dot", new MapCoordinate(23.1297, 113.2624),
                                0xfffdc700, dot -> logMapStyle("legacyDot", dot));
                    });
                });
            });
        });
    }

    private void updateMapStyles() {
        system.setMapIcon("north-icon", NORTH_ICON_POINT, mapArrow(0xffe600a5), 180, south -> {
            logMapStyle("south", south);
            system.setMapPolyline("thin-line", THIN_MAP_LINE, 0xffff6218, 8, wider -> {
                logMapStyle("line8dp", wider);
                system.setMapIcon("north-icon", NORTH_ICON_POINT, new byte[] {1, 2, 3}, 0,
                        invalid -> logMapStyle("invalidPng", invalid));
            });
        });
    }

    private void clearMapStyles(int index) {
        if (index >= MAP_STYLE_IDS.size()) return;
        String id = MAP_STYLE_IDS.get(index);
        system.removeMapOverlay(id, result -> {
            logMapStyle("remove-" + id, result);
            clearMapStyles(index + 1);
        });
    }

    private void logMapStyle(String action, OperationResult result) {
        Log.i("XcadeySdkSample", "mapStyle=" + action + ":" + result.status());
        operationFinished(result);
    }

    private byte[] mapArrow(int color) {
        Bitmap bitmap = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Path arrow = new Path();
        arrow.moveTo(24, 3);
        arrow.lineTo(44, 22);
        arrow.lineTo(31, 22);
        arrow.lineTo(31, 45);
        arrow.lineTo(17, 45);
        arrow.lineTo(17, 22);
        arrow.lineTo(4, 22);
        arrow.close();
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.BLACK);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3);
        canvas.drawPath(arrow, paint);
        paint.setColor(color);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawPath(arrow, paint);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, bytes);
        bitmap.recycle();
        return bytes.toByteArray();
    }

    private void checkPoi() {
        system.showMapPage(result -> {
            Log.i("XcadeySdkSample", "poiShowMap=" + result.status());
            if (result.status() != OperationResult.Status.OK) return;
            displayTest.postDelayed(() -> system.setMapPoi(new MapPoi(
                    SampleExtension.FUEL_POI, new MapCoordinate(23.1301, 113.2634), 0xffff33aa,
                    "SDK 补给点", "离线样例补给说明", "查看补给详情", SampleExtension.FUEL_POI_ACTION),
                    response -> Log.i("XcadeySdkSample", "mapPoi=" + response.status())), 2_000);
        });
    }

    private void connect() {
        if (metricStreamQa || localClockQa || !extendedMetrics.isEmpty()) {
            system.connect(this);
            return;
        }
        if (BuildConfig.DEBUG && getIntent().hasExtra(CLASSIFIED_PIN_QA)) {
            system.connectConfiguration(this, this, EnumSet.of(Scope.SAVED_POIS));
            return;
        }
        if (observesOnlyMapZoom()) {
            system.connectConfiguration(this, this, EnumSet.of(Scope.MAP_ZOOM));
            return;
        }
        if (BuildConfig.DEBUG && getIntent().getBooleanExtra("com.xcadey.sdk.sample.WORKOUT_ONLY", false)) {
            system.connectConfiguration(this, this, EnumSet.of(Scope.RIDE_WORKOUT));
            return;
        }
        system.connect(this, this, EnumSet.allOf(LiveRideListener.Event.class),
                this, EnumSet.allOf(ConfigurationListener.Scope.class));
    }

    private boolean observesOnlyMapZoom() {
        return BuildConfig.DEBUG && getIntent().getBooleanExtra("com.xcadey.sdk.sample.MAP_ZOOM_ONLY", false);
    }
    private void showPermissions() {
        if (permissionQuery != null) permissionQuery.cancel();
        permissionQuery = system.getPermissionStates(snapshot -> {
            if (isFinishing() || isDestroyed()) return;
            StringBuilder message = new StringBuilder(snapshot.status().name());
            if (snapshot.status() == ExtensionPermissionStates.Status.OK) {
                message.append("\nExtension enabled: ").append(snapshot.isExtensionEnabled());
                snapshot.states().forEach((id, state) ->
                        message.append("\n").append(id).append(" · ").append(state));
            }
            new AlertDialog.Builder(this)
                    .setTitle("Permission states")
                    .setMessage(message.toString())
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
        });
    }

    private void openPermissions() {
        try {
            startActivity(system.createPermissionSettingsIntent());
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            Toast.makeText(this, "Open Extensions → Ride extensions on the host", Toast.LENGTH_LONG).show();
        }
    }

    private void addAction(LinearLayout row, String label, Runnable action) {
        Button button = new Button(this);
        button.setText(label);
        button.setOnClickListener(view -> action.run());
        row.addView(button, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1));
    }

    private void operationFinished(OperationResult result) {
        StringBuilder message = new StringBuilder("Operation: ").append(result.status());
        if (result.httpStatusCode() != 0) {
            message.append(" · HTTP ").append(result.httpStatusCode())
                    .append(" · ").append(result.httpBody().length).append(" bytes")
                    .append(" · ").append(result.httpTransport());
        }
        actionText.setText(message);
        if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", message.toString());
    }

    private void performDisplay(RideAction action) {
        system.perform(action, result -> {
            operationFinished(result);
            Log.i("XcadeySdkSample", "display=" + action + " " + result.status());
        });
    }

    private void testWallpaper(boolean clear) {
        byte[] image = null;
        if (!clear) {
            Bitmap bitmap = Bitmap.createBitmap(120, 200, Bitmap.Config.ARGB_8888);
            try {
                bitmap.eraseColor(Color.rgb(228, 40, 147));
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, bytes);
                image = bytes.toByteArray();
            } finally {
                bitmap.recycle();
            }
        }
        system.applyLauncherBackground(image, result -> {
            if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "wallpaper=" + (clear ? "clear " : "apply ") + result.status());
            operationFinished(result);
        });
    }

    @Override
    public void onStatus(XcadeySystem.Status status) {
        ready = status == XcadeySystem.Status.READY;
        statusText.setText("Connection: " + status);
        if (status != XcadeySystem.Status.READY) {
            elapsedMetric = null;
            ebikeMetric = null;
            clockMetric = null;
            extendedMetricsSubscribed = false;
            rideText.setText("Ride: —");
            profileText.setText("");
            bikesText.setText("");
            sensorsText.setText("");
            deviceText.setText("");
            serialText.setText("");
            activeProfileText.setText("");
            audioAlertText.setText("");
            workoutText.setText("");
            routeText.setText("");
            fieldStream = null;
            pairedSubscriptions.clear();
        } else if (fieldStreamKey != null && fieldStream == null) {
            fieldStream = system.subscribeFieldStream(fieldStreamKey, update -> {
                String sample = update.state() + ":" + update.value() + ":" + update.sampledAtMillis();
                actionText.setText("Shared field: " + sample);
                Log.i("XcadeySdkSample", "fieldStream=" + sample);
            });
        }
        if (ready && pairedStreamKey != null) {
            startPaired("A");
            startPaired("B");
        }
        if (ready && extendedMetrics.isEmpty() && metricStreamQa && ebikeMetric == null) {
            elapsedMetric = system.subscribeRideMetric(RideMetrics.Metric.ELAPSED_SECONDS, this::logMetric);
            ebikeMetric = system.subscribeRideMetric(RideMetrics.Metric.EBIKE_CAPACITY_WH, this::logMetric);
        }
        if (ready && extendedMetrics.isEmpty() && localClockQa && clockMetric == null) {
            clockMetric = system.subscribeRideMetric(RideMetrics.Metric.LOCAL_CLOCK_SECONDS, this::logMetric);
        }
        if (ready && !extendedMetrics.isEmpty() && !extendedMetricsSubscribed) {
            extendedMetricsSubscribed = true;
            for (RideMetrics.Metric metric : extendedMetrics) {
                system.subscribeRideMetric(metric, this::logMetric);
            }
        }
        if (ready && pendingNotificationCommand != null) {
            String command = pendingNotificationCommand;
            pendingNotificationCommand = null;
            runNotificationCommand(command);
        }
        if (ready && pendingMapBatchCommand != null) {
            runMapBatchCommand(pendingMapBatchCommand);
            pendingMapBatchCommand = null;
        }
        if (ready && pendingShowMapCommand != null) {
            runShowMapCommand(pendingShowMapCommand);
            pendingShowMapCommand = null;
        }
        if (ready && pendingClassifiedPin) {
            pendingClassifiedPin = false;
            displayTest.postDelayed(() -> system.launchPinDrop(new MapCoordinate(23.1291, 113.2644),
                    PIN_QA_NAME, PoiCategory.COFFEE, result -> {
                        Log.i("XcadeySdkSample", "classifiedPin=" + result.status());
                        operationFinished(result);
                    }), 2_800);
        }
        if (ready && pendingRideAlertCommand != null) {
            runRideAlertTest(pendingRideAlertCommand);
            pendingRideAlertCommand = null;
        }
        if (ready && pendingAbsolutePressure != null) {
            long pressure = pendingAbsolutePressure;
            pendingAbsolutePressure = null;
            system.writeFitAbsolutePressure(pressure, result -> {
                Log.i("XcadeySdkSample", "fitAbsolutePressure=" + pressure + ":" + result.status());
                operationFinished(result);
            });
        }
        if (ready && pendingCoreTemperature != null) {
            double celsius = pendingCoreTemperature;
            pendingCoreTemperature = null;
            system.writeFitCoreTemperature(celsius, result -> {
                Log.i("XcadeySdkSample", "fitCoreTemperature=" + celsius + ":" + result.status());
                operationFinished(result);
            });
        }
        if (ready && pendingRespirationRate != null) {
            double rate = pendingRespirationRate;
            pendingRespirationRate = null;
            system.writeFitEnhancedRespirationRate(rate, result -> {
                Log.i("XcadeySdkSample", "fitRespirationRate=" + rate + ":" + result.status());
                operationFinished(result);
            });
        }
        if (ready && pendingFitMapping) {
            pendingFitMapping = false;
            FitField pressure = new FitField(20, "secondary_pressure", FitField.NativeRecordField.ABSOLUTE_PRESSURE);
            FitField diagnostic = new FitField(21, FitField.Type.UINT16, "diagnostic_value", "");
            system.writeFitRecord(java.util.Arrays.asList(pressure.value(100900), diagnostic.value(17)), result -> {
                Log.i("XcadeySdkSample", "fitRecordMapping=" + result.status());
                operationFinished(result);
            });
        }
        if (ready && pendingPedalingMetric != null) {
            FitPedalingMetric metric = pendingPedalingMetric;
            pendingPedalingMetric = null;
            boolean average = pendingPedalingAverage;
            Consumer<OperationResult> report = result -> {
                String tag = average ? "fitPedalingAverage=" : "fitPedaling=";
                Log.i("XcadeySdkSample", tag + metric + ":" + result.status());
                operationFinished(result);
            };
            if (average) {
                system.writeFitAveragePedalingMetric(metric, pendingPedalingPercent, report);
            } else {
                system.writeFitPedalingMetric(metric, pendingPedalingPercent, report);
            }
        }
        if (ready && pendingEbikeMetric != null) {
            FitEbikeMetric metric = pendingEbikeMetric;
            pendingEbikeMetric = null;
            system.writeFitEbikeMetric(metric, pendingEbikeValue, result -> {
                Log.i("XcadeySdkSample", "fitEbike=" + metric + ":" + result.status());
                operationFinished(result);
            });
        }
        if (ready && pendingFitAlertEvent != null) {
            String command = pendingFitAlertEvent;
            pendingFitAlertEvent = null;
            writeSampleFitAlert(command);
        }
        if (ready && pendingFitIntegerTypes != null) {
            String message = pendingFitIntegerTypes;
            pendingFitIntegerTypes = null;
            writeSampleFitIntegerTypes(message);
        }
        if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "status=" + status);
    }

    private void writeSampleFitIntegerTypes(String message) {
        int first;
        switch (message) {
            case "record": first = 40; break;
            case "session": first = 44; break;
            case "event": first = 48; break;
            default: return;
        }
        java.util.List<FitField.Value> values = java.util.Arrays.asList(
                new FitField(first, FitField.Type.ENUM, message + "_mode", "").value(0),
                new FitField(first + 1, FitField.Type.UINT8Z, message + "_byte_id", "").value(255),
                new FitField(first + 2, FitField.Type.UINT16Z, message + "_short_id", "").value(65281),
                new FitField(first + 3, FitField.Type.UINT32Z, message + "_long_id", "").value(4294967295d));
        Consumer<OperationResult> report = result -> {
            Log.i("XcadeySdkSample", "fitIntegerTypes=" + message + ":" + result.status());
            operationFinished(result);
        };
        switch (message) {
            case "record": system.writeFitRecord(values, report); break;
            case "session": system.writeFitSession(values, report); break;
            case "event": system.writeFitEvent(values, report); break;
        }
    }

    private void writeSampleFitAlert(String command) {
        FitField note = new FitField(22, FitField.Type.STRING, "alert_note", "");
        FitField rank = new FitField(23, FitField.Type.UINT8, "alert_rank", "");
        java.util.List<FitField.Value> values = java.util.Arrays.asList(
                note.value(command), rank.value("power".equals(command) ? 1 : 2));
        java.util.function.Consumer<OperationResult> report = result -> {
            Log.i("XcadeySdkSample", "fitAlertEvent=" + command + ":" + result.status());
            operationFinished(result);
        };
        switch (command) {
            case "power":
                system.writeFitEvent(FitAlertEvent.POWER_HIGH_ALERT, 250, values, report);
                break;
            case "time":
                system.writeFitEvent(FitAlertEvent.TIME_DURATION_ALERT, 12.345, values, report);
                break;
            case "legacy":
                system.writeFitEvent(values, report);
                break;
        }
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (!BuildConfig.DEBUG) return;
        if (metricStreamQa && elapsedMetric != null && intent.getBooleanExtra(METRIC_STREAM_CANCEL, false)) {
            elapsedMetric.cancel();
            elapsedMetric = null;
            Log.i("XcadeySdkSample", "metricQaCancelled=ELAPSED_SECONDS");
        }
        runSensorTestCommand(intent.getStringExtra(SENSOR_TEST_COMMAND));
        if (!ready) return;
        runNotificationCommand(intent.getStringExtra(NOTIFICATION_COMMAND));
        runMapBatchCommand(intent.getStringExtra(MAP_BATCH_COMMAND));
        runShowMapCommand(intent.getStringExtra(SHOW_MAP_COMMAND));
        runRideAlertTest(intent.getStringExtra(ALERT_TEST_COMMAND));
        if (pairedStreamKey == null) return;
        String command = intent.getStringExtra(FIELD_VALUES_COMMAND);
        if ("start-a".equals(command)) startPaired("A");
        if ("start-b".equals(command)) startPaired("B");
        if ("cancel-a".equals(command)) cancelPaired("A");
        if ("cancel-b".equals(command)) cancelPaired("B");
    }

    private void runNotificationCommand(String command) {
        if ("post".equals(command)) showNotification(false, false);
        if ("post-error".equals(command)) showNotification(false, true);
        if ("update".equals(command)) showNotification(true, false);
    }

    private void runSensorTestCommand(String command) {
        if ("low".equals(command)) SampleExtension.simulateLowBattery = true;
        if ("disconnect".equals(command)) SampleExtension.simulateDualDrop = true;
    }

    private void showPersistentRideAlert(String title, Consumer<OperationResult> result) {
        system.showRideAlert(ExtensionRideAlert.untilDismissed(
                SAMPLE_RIDE_ALERT_ID, title, "Take a drink", mapArrow(Color.WHITE),
                0xff16324f, 0xffffedb3), result);
    }

    private void runRideAlertTest(String command) {
        if (command == null) return;
        displayTest.postDelayed(() -> {
            Consumer<OperationResult> result = response -> {
                Log.i("XcadeySdkSample", "rideAlertTest=" + command + ":" + response.status());
                operationFinished(response);
            };
            switch (command) {
                case "timed":
                    system.showRideAlert(SAMPLE_RIDE_ALERT_ID, "Timed reminder QA", null, 12_000, result);
                    break;
                case "persistent":
                    showPersistentRideAlert("Persistent reminder QA", result);
                    break;
                case "update":
                    showPersistentRideAlert("Updated reminder QA", result);
                    break;
                case "other":
                    system.clearRideAlert("missing-alert", result);
                    break;
                case "clear":
                    system.clearRideAlert(SAMPLE_RIDE_ALERT_ID, result);
                    break;
            }
        }, 2_800);
    }

    private void logMetric(RideMetricUpdate update) {
        Log.i("XcadeySdkSample", "metricQa=" + update.metric() + ":" + update.state() + ":"
                + update.value() + ":" + update.source() + ":" + update.sampledAtMillis());
    }

    private void runShowMapCommand(String command) {
        if (!"focus".equals(command) && !"toggle".equals(command)) return;
        displayTest.postDelayed(() -> system.showMapPage("toggle".equals(command), response -> {
            Log.i("XcadeySdkSample", "showMapTest=" + command + ":" + response.status());
            operationFinished(response);
        }), 2_800);
    }

    private void runMapBatchCommand(String command) {
        if (command == null) return;
        displayTest.postDelayed(() -> {
            Consumer<OperationResult> report = result -> reportMapBatch(command, result);
            switch (command) {
                case "show":
                    system.showMapPage(report);
                    break;
                case "zoom":
                    system.zoomMap(true, report);
                    break;
                case "add-a":
                    system.updateMapOverlays(Arrays.asList(
                            MapOverlayChange.symbol("shared-dot", NORTH_ICON_POINT, 0xffe600a5),
                            MapOverlayChange.poi(new MapPoi("shared-poi",
                                    new MapCoordinate(23.1284, 113.2636), 0xffff6218, "Batch water",
                                    null, null, null, PoiCategory.WATER, Collections.emptyList()))),
                            report);
                    break;
                case "add-b":
                    system.updateMapOverlays(Arrays.asList(
                            MapOverlayChange.icon("shared-dot", EAST_ICON_POINT, mapArrow(0xff00e5ef), 90),
                            MapOverlayChange.symbol("shared-poi",
                                    new MapCoordinate(23.1274, 113.2645), 0xff5e14ff)), report);
                    break;
                case "update-a":
                    system.updateMapOverlays(Arrays.asList(
                            MapOverlayChange.symbol("shared-dot",
                                    new MapCoordinate(23.1295, 113.2624), 0xffe600a5),
                            MapOverlayChange.symbol("shared-poi",
                                    new MapCoordinate(23.1284, 113.2636), 0xffffc700)), report);
                    break;
                case "invalid":
                    system.updateMapOverlays(Arrays.asList(
                            MapOverlayChange.symbol("shared-dot", NORTH_ICON_POINT, 0xffe600a5),
                            MapOverlayChange.remove("shared-poi"),
                            MapOverlayChange.icon("invalid-icon", EAST_ICON_POINT, new byte[] {1, 2, 3}, 0)),
                            report);
                    break;
                case "duplicate":
                    system.updateMapOverlays(Arrays.asList(
                            MapOverlayChange.remove("shared-dot"), MapOverlayChange.remove("shared-dot")),
                            report);
                    break;
                case "remove":
                    system.updateMapOverlays(Arrays.asList(
                            MapOverlayChange.remove("shared-dot"), MapOverlayChange.remove("shared-poi")),
                            report);
                    break;
            }
        }, 2800);
    }

    private void reportMapBatch(String command, OperationResult result) {
        Log.i("XcadeySdkSample", "mapBatch=" + command + ":" + result.status());
        operationFinished(result);
    }

    private void showNotification(boolean update, boolean error) {
        CharSequence label = getApplicationInfo().loadLabel(getPackageManager());
        ExtensionNotification.Style style = update ? ExtensionNotification.Style.UPDATE
                : error ? ExtensionNotification.Style.ERROR : ExtensionNotification.Style.EVENT;
        ExtensionNotification.Action action = update
                ? new ExtensionNotification.Action("notice-updated", "Open revised page")
                : new ExtensionNotification.Action("notice-detail", "Open notice page");
        system.postNotification(new ExtensionNotification(SAMPLE_NOTIFICATION_ID,
                label + (update ? " notice v2" : " notice v1"),
                update ? "The page was updated." : "Open the page from the notification.",
                "SDK sample", style, action), result -> {
                    if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "styledNotice=" + style + ":" + result.status());
                    operationFinished(result);
                });
    }

    private void startPaired(String id) {
        if (pairedSubscriptions.containsKey(id)) return;
        pairedSubscriptions.put(id, system.subscribeFieldValues(pairedStreamKey, update -> {
            String frame = id + ":" + update.state() + ":" + update.sampledAtMillis()
                    + ":" + update.values() + ":" + update.units();
            actionText.setText(frame);
            Log.i("XcadeySdkSample", "namedReader=" + frame);
        }));
    }

    private void cancelPaired(String id) {
        XcadeySystem.Operation operation = pairedSubscriptions.remove(id);
        if (operation != null) {
            operation.cancel();
            Log.i("XcadeySdkSample", "namedReader=CANCEL:" + id);
        }
    }

    @Override
    public void onRideState(RideState state) {
        fitCheckRide = state;
        if (state == RideState.IDLE) fitCheckEventWritten = false;
        rideText.setText("Ride: " + state);
        if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "ride=" + state);
        if (state != RideState.IDLE && workoutFeelTest != null) {
            int rating = workoutFeelTest;
            workoutFeelTest = null;
            system.writeFitWorkoutFeel(rating, result -> {
                Log.i("XcadeySdkSample", "fitWorkoutFeel=" + rating + ":" + result.status());
                operationFinished(result);
            });
        }
        if (state != RideState.IDLE && workoutRpeTestTenths != null) {
            int tenths = workoutRpeTestTenths;
            workoutRpeTestTenths = null;
            system.writeFitWorkoutRpe(tenths / 10.0, result -> {
                Log.i("XcadeySdkSample", "fitWorkoutRpe=" + tenths + ":" + result.status());
                operationFinished(result);
            });
        }
    }

    @Override
    public void onAccess(boolean granted) {
        metricsText.setText(granted ? "Live data enabled" : "Live data needs permission");
        if (!granted) {
            lapText.setText("");
            pageText.setText("");
        }
        if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "liveAccess=" + granted);
    }

    @Override
    public void onMetrics(RideMetrics metrics) {
        if (fitCheckEnabled && fitCheckRide == RideState.RECORDING && metrics.isRideActive()) writeFitCheck(metrics);
        if (!metrics.isRideActive()) {
            metricsText.setText("Live data: —");
            return;
        }

        StringBuilder display = new StringBuilder();
        StringBuilder debug = new StringBuilder("sampledAtMs=").append(metrics.sampledAtMillis());
        appendMetric(metrics, RideMetrics.Metric.ELAPSED_SECONDS, "Elapsed", "s", display, debug);
        appendMetric(metrics, RideMetrics.Metric.SPEED_METERS_PER_SECOND, "Speed", "m/s", display, debug);
        appendMetric(metrics, RideMetrics.Metric.DISTANCE_METERS, "Distance", "m", display, debug);
        appendMetric(metrics, RideMetrics.Metric.POWER_WATTS, "Power", "W", display, debug);
        appendMetric(metrics, RideMetrics.Metric.HEART_RATE_BPM, "Heart rate", "bpm", display, debug);
        appendMetric(metrics, RideMetrics.Metric.CADENCE_RPM, "Cadence", "rpm", display, debug);
        appendMetric(metrics, RideMetrics.Metric.TOTAL_ELAPSED_SECONDS, "Total time", "s", display, debug);
        appendMetric(metrics, RideMetrics.Metric.PAUSED_SECONDS, "Paused time", "s", display, debug);
        appendMetric(metrics, RideMetrics.Metric.LAP_SECONDS, "Lap time", "s", display, debug);
        appendMetric(metrics, RideMetrics.Metric.COMPLETED_LAPS, "Completed laps", "", display, debug);
        appendMetric(metrics, RideMetrics.Metric.LAST_LAP_SECONDS, "Last lap", "s", display, debug);
        appendMetric(metrics, RideMetrics.Metric.DEVICE_BATTERY_PERCENT, "Device battery", "%", display, debug);
        appendMetric(metrics, RideMetrics.Metric.ELEVATION_METERS, "Elevation", "m", display, debug);
        appendMetric(metrics, RideMetrics.Metric.LEFT_POWER_BALANCE_PERCENT, "Left balance", "%", display, debug);
        appendMetric(metrics, RideMetrics.Metric.RIGHT_POWER_BALANCE_PERCENT, "Right balance", "%", display, debug);
        metricsText.setText(display);
        if (BuildConfig.DEBUG) {
            debug.append(" averageSpeedMps=")
                    .append(metrics.get(RideMetrics.Metric.AVERAGE_SPEED_METERS_PER_SECOND));
            Log.i("XcadeySdkSample", debug.toString());
        }
    }

    private void writeFitCheck(RideMetrics metrics) {
        Double elapsed = metrics.get(RideMetrics.Metric.ELAPSED_SECONDS);
        if (elapsed == null || elapsed < 2 || fitCheckWriting) return;
        fitCheckWriting = true;
        system.writeFitRecord(Collections.singletonList(FIT_RECORD.value(12.5)), record -> {
            Log.i("XcadeySdkSample", "fitRecord=" + record.status());
            if (record.status() != OperationResult.Status.OK || fitCheckEventWritten) {
                fitCheckWriting = false;
                return;
            }
            system.writeFitSession(Collections.singletonList(FIT_SESSION.value(4096)), session -> {
                Log.i("XcadeySdkSample", "fitSession=" + session.status());
                system.writeFitEvent(Collections.singletonList(FIT_EVENT.value("xcadey_fit_marker")), event -> {
                    Log.i("XcadeySdkSample", "fitEvent=" + event.status());
                    fitCheckEventWritten = session.status() == OperationResult.Status.OK
                            && event.status() == OperationResult.Status.OK;
                    fitCheckWriting = false;
                });
            });
        });
    }

    private void appendMetric(
            RideMetrics metrics, RideMetrics.Metric metric, String label, String unit,
            StringBuilder display, StringBuilder debug) {
        Double value = metrics.get(metric);
        if (display.length() > 0) display.append('\n');
        display.append(label).append(": ");
        if (value == null) {
            display.append("—");
        } else {
            display.append(String.format(Locale.getDefault(), "%.1f %s", value, unit));
        }
        if (BuildConfig.DEBUG) {
            debug.append(' ').append(metric.id()).append('=').append(value)
                    .append('/').append(metrics.source(metric));
        }
    }

    @Override
    public void onLap(RideLap lap) {
        lapText.setText("Lap " + lap.number() + " · " + lap.trigger());
        if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "lap=" + lap.number() + " " + lap.trigger());
    }

    @Override
    public void onPage(RidePage page) {
        if (page == null) {
            pageText.setText("");
            if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "ridePage cleared");
            return;
        }
        ActiveRideProfile.Page layout = page.layoutDetails();
        String summary = "Page " + (page.index() + 1) + " / " + page.count();
        if (layout != null) summary += " · " + layout.layout() + " · " + layout.slots().size() + " fields";
        pageText.setText(summary);
        if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "ridePage=" + page.id() + " " + summary
                + (layout == null ? " layout unavailable" : " " + describePageLayout(layout)));
    }

    private static String describePageLayout(ActiveRideProfile.Page page) {
        StringBuilder details = new StringBuilder(page.id()).append(" map=").append(page.isMapPage());
        for (ActiveRideProfile.Slot slot : page.slots()) {
            String fieldId = slot.extensionFieldId() != null ? slot.extensionFieldId() : slot.builtInFieldId();
            details.append(' ').append(fieldId).append(':').append(slot.gridColumns()).append('x').append(slot.gridRows());
        }
        return details.toString();
    }

    @Override
    public void onAccess(Scope scope, Access access) {
        switch (scope) {
            case RIDING_LOCATION: locationText.setText("Location: " + access); break;
            case RIDE_NAVIGATION: navigationText.setText("Navigation: " + access); break;
            case MAP_ZOOM:
                if (observesOnlyMapZoom()) navigationText.setText("Map zoom: " + access);
                break;
            case RIDE_ROUTE: routeText.setText("Route: " + access); break;
            case RIDER_PROFILE: profileText.setText("Rider profile: " + access); break;
            case BIKES: bikesText.setText("Bikes: " + access); break;
            case SAVED_SENSORS: sensorsText.setText("Saved sensors: " + access); break;
            case DEVICE_INFO: deviceText.setText("Device info: " + access); break;
            case DEVICE_SERIAL: serialText.setText("Hardware serial: " + access); break;
            case ACTIVE_RIDE_PROFILE: activeProfileText.setText("Activity mode: " + access); break;
            case AUDIO_ALERT_SETTINGS: audioAlertText.setText("Audio alerts: " + access); break;
            case RIDE_WORKOUT: workoutText.setText("Workout: " + access); break;
            default:
        }
        if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "configuration=" + scope + " " + access);
    }

    @Override
    public void onDeviceInfo(DeviceInfo info) {
        String summary = info.model() + " · " + info.firmwareBuild() + " · Host " + info.hostVersionName()
                + " (" + info.hostVersionCode() + ") · API " + info.androidApiLevel();
        deviceText.setText(summary);
        if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "deviceInfo=" + summary);
    }

    @Override
    public void onAudioAlertSettings(AudioAlertSettings settings) {
        audioAlertText.setText("Audio alerts: " + (settings.enabled() ? "on" : "off")
                + " · Bluetooth audio: " + (settings.headsetConnected() ? "connected" : "disconnected"));
        if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "audioAlerts=" + settings.enabled()
                + " headset=" + settings.headsetConnected());
    }

    @Override
    public void onDeviceSerial(String serial) {
        serialText.setText(serial == null ? "Hardware serial unavailable" : "Hardware serial available");
        if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "deviceSerialAvailable=" + (serial != null));
    }

    @Override
    public void onActiveRideProfile(ActiveRideProfile profile) {
        if (profile == null) {
            activeProfileText.setText("Activity mode unavailable");
            return;
        }
        String summary = profile.name() + " · " + profile.dataPages().size() + " pages"
                + " · " + profile.autoLap().mode() + (profile.isRideActive() ? " · Riding" : " · Selected");
        activeProfileText.setText(summary);
        if (BuildConfig.DEBUG) {
            Log.i("XcadeySdkSample", "activeRideProfile=" + summary);
            Log.i("XcadeySdkSample", "profileIdentity=" + profile.id() + " index=" + profile.index()
                    + " indoor=" + profile.indoor() + " activity=" + profile.defaultActivityType()
                    + " routing=" + profile.routingPreference() + " active=" + profile.isRideActive()
                    + " name=" + profile.name());
            for (ActiveRideProfile.Page page : profile.dataPages()) {
                Log.i("XcadeySdkSample", "profilePage=" + describePageLayout(page));
            }
        }
    }

    @Override
    public void onRidingLocation(RidingLocation location) {
        locationText.setText(location == null ? "Location: No fresh fix" : "Location: Fresh fix");
        if (BuildConfig.DEBUG && location != null) {
            Log.i("XcadeySdkSample", "gps heading=" + location.headingDegrees()
                    + " speedMps=" + location.gpsSpeedMetersPerSecond()
                    + " ellipsoidAltitudeM=" + location.ellipsoidAltitudeMeters()
                    + " verticalAccuracyM=" + location.verticalAccuracyMeters()
                    + " fixTimeMs=" + location.timestampMillis());
        }
    }

    @Override
    public void onMapZoomLevel(int zoomLevel) {
        if (observesOnlyMapZoom()) navigationText.setText("Map zoom: " + zoomLevel);
        if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "mapZoomLevel=" + zoomLevel);
    }

    @Override
    public void onRideWorkout(RideWorkout workout) {
        String summary = workout == null ? "none" : workout.state() + " " + workout.name();
        RideWorkout.Step step = workout == null ? null : workout.step();
        if (step != null) {
            RideWorkout.Target target = step.target();
            summary += " step=" + step.number() + "/" + workout.stepCount()
                    + " duration=" + step.durationType() + " remaining=" + step.remaining()
                    + " target=" + target.type() + " minimum=" + target.minimum()
                    + " maximum=" + target.maximum() + " unit=" + target.unit();
        }
        workoutText.setText("Workout: " + summary);
        if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "rideWorkout=" + summary);
    }

    @Override
    public void onRideNavigation(RideNavigation navigation) {
        String summary = navigation.phase() + " · Map: " + navigation.mapVisible() + " · Zoom: " + navigation.zoomLevel();
        navigationText.setText(summary);
        if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "navigation=" + summary
                + " courseRemaining=" + navigation.remainingCourseDistanceMeters()
                + " ascentRemainingM=" + navigation.remainingAscentMeters()
                + " destinationSeconds=" + navigation.estimatedTimeToDestinationSeconds()
                + " arrivalLocalSeconds=" + navigation.estimatedArrivalLocalSeconds()
                + " arrived=" + navigation.arrived()
                + " nextTurn=" + navigation.distanceToNextTurnMeters()
                + " climb=" + (navigation.climbProgress() != null));
    }

    @Override
    public void onRideRoute(RideRoute route) {
        if (route == null) {
            routeText.setText("Route: None");
            if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "route=none");
            return;
        }
        List<List<RideRoute.RoutePoint>> segments = route.segments();
        int points = 0;
        int elevations = 0;
        for (List<RideRoute.RoutePoint> segment : segments) {
            points += segment.size();
            for (RideRoute.RoutePoint point : segment) {
                if (point.elevationMeters() != null) elevations++;
            }
        }
        StringBuilder summary = new StringBuilder("Route: ").append(route.name())
                .append(" · ").append(points).append(" points");
        for (RoutePoi poi : route.pois()) {
            summary.append('\n').append(poi.name() == null ? poi.id() : poi.name())
                    .append(" · ").append(poi.category()).append(" · ")
                    .append(poi.distancesAlongRouteMeters()).append(" m");
            if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "routePoi=" + poi.id() + " name=" + poi.name()
                    + " category=" + poi.category() + " metres=" + poi.distancesAlongRouteMeters());
        }
        if (route.poisTruncated()) summary.append("\nMore route POIs or passes omitted");
        routeText.setText(summary);
        if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "route=" + route.kind()
                + " preview=" + route.inPreparation() + " destination=" + (route.destination() != null)
                + " distance=" + route.distanceMeters() + " segments=" + segments.size()
                + " points=" + points + " elevations=" + elevations
                + " analysis=" + route.climbAnalysisComplete() + " climbs=" + route.climbs().size());
    }

    @Override
    public void onSavedPois(List<SavedPoi> points) {
        if (BuildConfig.DEBUG) {
            boolean testPin = points.stream().anyMatch(point -> "SDK POI QA".equals(point.name()));
            Log.i("XcadeySdkSample", "savedPois=" + points.size() + " testPin=" + testPin);
            for (SavedPoi point : points) {
                if (PIN_QA_NAME.equals(point.name())) {
                    Log.i("XcadeySdkSample", "classifiedFavorite=" + point.id() + ":" + point.category()
                            + ":" + point.coordinate().latitude() + ":" + point.coordinate().longitude());
                }
            }
        }
    }

    @Override
    public void onRiderProfile(RiderProfile profile) {
        profileText.setText("Rider profile: " + profile.heartRateZones().size() + " heart-rate zones, "
                + profile.powerZones().size() + " power zones");
    }

    @Override
    public void onBikes(List<BikeConfiguration> bikes) {
        StringBuilder display = new StringBuilder("Bikes: ").append(bikes.size());
        for (BikeConfiguration bike : bikes) {
            Double distance = bike.odometerMeters();
            if (distance != null) {
                display.append('\n').append(bike.name()).append(": ")
                        .append(String.format(Locale.getDefault(), "%.1f m", distance));
            }
        }
        bikesText.setText(display);
    }

    @Override
    public void onSavedSensors(List<SavedSensor> sensors) {
        int details = 0;
        int components = 0;
        int drivetrains = 0;
        int demoDevices = 0;
        for (SavedSensor sensor : sensors) {
            if (sensor.details() != null) details++;
            components += sensor.components().size();
            if (sensor.gearInfo() != null) drivetrains++;
            if (BuildConfig.DEBUG && sensor.connectionType() == SavedSensor.ConnectionType.EXTENSION
                    && "SDK simulated dual".equals(sensor.name()) && sensor.id().endsWith("/simulated-dual")) {
                demoDevices++;
                SavedSensor.DeviceDetail detail = sensor.details();
                if (detail != null) {
                    Log.i("XcadeySdkSample", "extensionSensorDetails=" + sensor.supportedRoles()
                            + " manufacturer=" + detail.manufacturer()
                            + " model=" + detail.model() + " serial=" + detail.serialNumber()
                            + " battery=" + detail.extensionBatteryStatus() + ":" + detail.batteryPercent()
                            + " updatedAt=" + detail.batteryUpdatedAtMillis());
                }
            }
        }
        if (BuildConfig.DEBUG) Log.i("XcadeySdkSample", "demoSavedSensors=" + demoDevices);
        sensorsText.setText("Saved sensors: " + sensors.size() + " · Details: " + details
                + " · Components: " + components + " · Drivetrains: " + drivetrains);
    }

    @Override
    protected void onDestroy() {
        if (permissionQuery != null) permissionQuery.cancel();
        displayTest.removeCallbacksAndMessages(null);
        system.disconnect();
        super.onDestroy();
    }
}
