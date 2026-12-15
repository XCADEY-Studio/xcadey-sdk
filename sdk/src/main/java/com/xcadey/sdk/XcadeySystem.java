package com.xcadey.sdk;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.RemoteException;

import com.xcadey.sdk.internal.IRideStateListener;
import com.xcadey.sdk.internal.IConfigurationListener;
import com.xcadey.sdk.internal.IFieldStreamListener;
import com.xcadey.sdk.internal.IFieldValuesListener;
import com.xcadey.sdk.internal.IOperationResult;
import com.xcadey.sdk.internal.ILiveRideListener;
import com.xcadey.sdk.internal.IXcadeyHost;
import com.xcadey.sdk.internal.Wire;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/** Connects an installed extension to the host and subscribes to the current ride state. */
public final class XcadeySystem {
    public enum Status {
        CONNECTING, READY, NOT_ENABLED, INCOMPATIBLE, BUSY, UNAVAILABLE, DISCONNECTED
    }

    public interface Listener {
        /** Called on the main thread. */
        void onStatus(Status status);

        /** Called on the main thread with the initial state and then each state change. */
        void onRideState(RideState state);
    }

    /** Cancels an in-flight request or subscription. Invoke on the main thread. */
    public interface Operation {
        void cancel();
    }

    private final Context context;
    private final ComponentName hostComponent;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Binding binding;

    public XcadeySystem(Context context) {
        this(context, new ComponentName(Wire.HOST_PACKAGE, Wire.HOST_SERVICE));
    }

    /** Selects another host for local SDK development. */
    public XcadeySystem(Context context, ComponentName hostComponent) {
        this.context = context.getApplicationContext();
        this.hostComponent = Objects.requireNonNull(hostComponent);
    }

    /** Builds an intent for opening this app's Ride extensions details from the foreground. */
    public static Intent createPermissionSettingsIntent(Context context) {
        return permissionSettingsIntent(context.getPackageName(), Wire.HOST_PACKAGE);
    }

    /** Same as the default helper, targeting the host selected for this system. */
    public Intent createPermissionSettingsIntent() {
        return permissionSettingsIntent(context.getPackageName(), hostComponent.getPackageName());
    }

    private static Intent permissionSettingsIntent(String extensionPackage, String hostPackage) {
        return new Intent(Wire.PERMISSION_SETTINGS_ACTION)
                .setComponent(new ComponentName(hostPackage, Wire.PERMISSION_SETTINGS_ACTIVITY))
                .putExtra(Wire.EXTENSION_PACKAGE_EXTRA, extensionPackage);
    }

    /**
     * Reads the caller's permission switches, including when the extension has been disabled.
     * Call on the main thread. This one-shot request does not affect ride subscriptions.
     */
    public Operation getPermissionStates(Consumer<ExtensionPermissionStates> callback) {
        requireMainThread();
        PermissionQuery query = new PermissionQuery(Objects.requireNonNull(callback));
        query.start();
        return query::cancel;
    }

    private final class PermissionQuery implements ServiceConnection {
        private final Consumer<ExtensionPermissionStates> result;
        private final Runnable timeout = () -> complete(ExtensionPermissionStates.Status.UNAVAILABLE, null);
        private boolean registered;
        private boolean finished;

        PermissionQuery(Consumer<ExtensionPermissionStates> result) {
            this.result = result;
        }

        void start() {
            Intent intent = new Intent(Wire.HOST_ACTION).setComponent(hostComponent);
            try {
                boolean connected = context.bindService(intent, this, Context.BIND_AUTO_CREATE);
                registered = true;
                if (connected) main.postDelayed(timeout, 5_000);
                else timeout.run();
            } catch (SecurityException unavailable) {
                timeout.run();
            }
        }

        @Override public void onServiceConnected(ComponentName name, IBinder service) {
            if (finished) return;
            IXcadeyHost host = IXcadeyHost.Stub.asInterface(service);
            try {
                // A negative minor elicits the host version without registering a ride listener.
                host.subscribeRideState(context.getPackageName(), Wire.PROTOCOL_MAJOR, -1,
                        new IRideStateListener.Stub() {
                            @Override public void onStatus(int status, int major, int minor) {
                                main.post(() -> query(host, major, minor));
                            }

                            @Override public void onRideState(int ignored) {}
                        });
            } catch (RemoteException unavailable) {
                timeout.run();
            }
        }

        private void query(IXcadeyHost host, int major, int minor) {
            if (finished) return;
            if (major != Wire.PROTOCOL_MAJOR || minor < Wire.PERMISSION_STATES_MINOR) {
                complete(ExtensionPermissionStates.Status.UNSUPPORTED, null);
                return;
            }
            try {
                host.performOperation(context.getPackageName(), Wire.GET_PERMISSION_STATES, Bundle.EMPTY,
                        new IOperationResult.Stub() {
                            @Override public void onComplete(int status, Bundle payload) {
                                main.post(() -> {
                                    OperationResult.Status reply = OperationResult.Status.fromWire(status);
                                    if (reply == OperationResult.Status.OK && payload != null) {
                                        complete(ExtensionPermissionStates.Status.OK, payload);
                                    } else if (reply == OperationResult.Status.DENIED) {
                                        complete(ExtensionPermissionStates.Status.DENIED, null);
                                    } else {
                                        timeout.run();
                                    }
                                });
                            }
                        });
            } catch (RemoteException unavailable) {
                timeout.run();
            }
        }

        @Override public void onServiceDisconnected(ComponentName name) { timeout.run(); }
        @Override public void onBindingDied(ComponentName name) { timeout.run(); }
        @Override public void onNullBinding(ComponentName name) { timeout.run(); }

        private void complete(ExtensionPermissionStates.Status status, Bundle payload) {
            if (finished) return;
            cancel();
            result.accept(new ExtensionPermissionStates(status, payload));
        }

        void cancel() {
            requireMainThread();
            if (finished) return;
            finished = true;
            main.removeCallbacks(timeout);
            if (registered) context.unbindService(this);
        }
    }

    /** Replaces any active subscription. Call from the main thread. */
    public void connect(Listener listener) {
        start(listener, null, 0, null, 0);
    }

    /**
     * Observes a shared numeric field identified by {@code package/extension-id/field-id}.
     * Call after {@link Status#READY} on the main thread. Updates arrive on the main thread
     * until cancellation or disconnect. Resubscribe when a connection becomes ready again.
     */
    public Operation subscribeFieldStream(String fieldKey, Consumer<FieldStreamUpdate> callback) {
        requireMainThread();
        Objects.requireNonNull(fieldKey);
        Objects.requireNonNull(callback);
        if (fieldKey.isEmpty() || fieldKey.length() > 256) throw new IllegalArgumentException("Invalid field key");
        Binding current = binding;
        if (current == null || !current.ready || current.hostMinor < Wire.FIELD_STREAM_MINOR) {
            callback.accept(new FieldStreamUpdate(FieldStreamUpdate.State.UNAVAILABLE, null, 0));
            return () -> {};
        }
        return current.subscribeFieldStream(fieldKey, callback);
    }

    /**
     * Observes a named stream identified by {@code package/extension-id/stream-id}.
     * Call after {@link Status#READY} on the main thread. Callbacks deliver complete frames
     * on the main thread until cancellation or disconnect.
     */
    public Operation subscribeFieldValues(String streamKey, Consumer<FieldValuesUpdate> callback) {
        requireMainThread();
        Objects.requireNonNull(streamKey);
        Objects.requireNonNull(callback);
        if (streamKey.isEmpty() || streamKey.length() > 256) throw new IllegalArgumentException("Invalid stream key");
        Binding current = binding;
        if (current == null || !current.ready || current.hostMinor < Wire.NAMED_FIELD_STREAM_MINOR) {
            callback.accept(FieldValuesUpdate.status(FieldStreamUpdate.State.UNAVAILABLE));
            return () -> {};
        }
        return current.subscribeFieldValues(streamKey, callback);
    }

    /**
     * Observes one built-in metric with the live-data grant, without subscribing to full snapshots.
     * Call after {@link Status#READY}. Updates arrive on the main thread until cancellation or disconnect.
     */
    public Operation subscribeRideMetric(RideMetrics.Metric metric, Consumer<RideMetricUpdate> callback) {
        requireMainThread();
        Objects.requireNonNull(metric);
        Objects.requireNonNull(callback);
        Binding current = binding;
        int required;
        switch (metric) {
            case LOCAL_CLOCK_SECONDS:
                required = Wire.LOCAL_CLOCK_MINOR;
                break;
            case SUNRISE_LOCAL_SECONDS:
            case SUNSET_LOCAL_SECONDS:
            case SECONDS_TO_SUNRISE:
            case SECONDS_TO_SUNSET:
                required = Wire.SOLAR_RIDE_METRICS_MINOR;
                break;
            case HEART_RATE_RESERVE_PERCENT:
            case AVERAGE_HEART_RATE_RESERVE_PERCENT:
            case LAP_HEART_RATE_RESERVE_PERCENT:
                required = Wire.HEART_RATE_RESERVE_METRICS_MINOR;
                break;
            default:
                required = Wire.RIDE_METRIC_STREAM_MINOR;
        }
        if (current == null || !current.ready || current.hostMinor < required) {
            callback.accept(new RideMetricUpdate(metric, RideMetricUpdate.State.UNAVAILABLE));
            return () -> {};
        }
        return current.subscribeRideMetric(metric, callback);
    }

    /** Dispatches an authorized ride or display action and reports its outcome on the main thread. */
    public Operation perform(RideAction action, Consumer<OperationResult> callback) {
        return operate(Objects.requireNonNull(action).id, Bundle.EMPTY, callback);
    }

    /** Plays a short bounded pattern in which frequency 0 represents silence. */
    public Operation playBeepPattern(int[] frequenciesHz, int[] durationMillis,
            Consumer<OperationResult> callback) {
        Bundle payload = new Bundle();
        payload.putIntArray("frequenciesHz", frequenciesHz.clone());
        payload.putIntArray("durationMillis", durationMillis.clone());
        return operate(Wire.PLAY_BEEP, payload, callback);
    }

    /** Applies a bounded JPEG or PNG as the launcher background. Null clears this extension's image. */
    public Operation applyLauncherBackground(byte[] image, Consumer<OperationResult> callback) {
        requireMainThread();
        Objects.requireNonNull(callback);
        if (image != null && image.length > Wire.MAX_WALLPAPER_BYTES) {
            callback.accept(new OperationResult(OperationResult.Status.TOO_LARGE, null));
            return () -> {};
        }
        Bundle payload = new Bundle();
        payload.putBoolean("clear", image == null);
        if (image != null) payload.putByteArray("image", image.clone());
        return operate(Wire.APPLY_LAUNCHER_BACKGROUND, payload, callback);
    }

    /** Shows an in-ride reminder. Reusing an ID updates the extension's reminder. */
    public Operation showRideAlert(String id, String title, String detail, int durationMillis,
            Consumer<OperationResult> callback) {
        Bundle payload = message(id, title, detail);
        payload.putInt("durationMillis", durationMillis);
        return operate(Wire.RIDE_ALERT, payload, callback);
    }

    /** Shows or replaces a styled reminder. Timed alerts require protocol 1.32 and persistent alerts 1.43. */
    public Operation showRideAlert(ExtensionRideAlert alert, Consumer<OperationResult> callback) {
        Objects.requireNonNull(alert);
        int operation = alert.isPersistent() ? Wire.SHOW_PERSISTENT_RIDE_ALERT : Wire.SHOW_STYLED_RIDE_ALERT;
        return operate(operation, alert.encode(), callback);
    }

    /** Clears the visible alert if both the ID and the sending extension match. Safe to repeat. */
    public Operation clearRideAlert(String id, Consumer<OperationResult> callback) {
        Bundle payload = new Bundle();
        payload.putString("id", id);
        return operate(Wire.CLEAR_RIDE_ALERT, payload, callback);
    }

    /** Posts or updates a system notification owned by this extension. */
    public Operation postNotification(String id, String title, String detail,
            Consumer<OperationResult> callback) {
        return operate(Wire.SYSTEM_NOTIFICATION, message(id, title, detail), callback);
    }

    /** Posts or updates a styled notification with an optional rider-triggered button. */
    public Operation postNotification(ExtensionNotification notification, Consumer<OperationResult> callback) {
        return operate(Wire.POST_STYLED_NOTIFICATION, Objects.requireNonNull(notification).encode(), callback);
    }

    public Operation clearNotification(String id, Consumer<OperationResult> callback) {
        Bundle payload = new Bundle();
        payload.putString("id", id);
        return operate(Wire.CLEAR_NOTIFICATION, payload, callback);
    }

    /** Performs a bounded HTTP request through the host network. */
    public Operation makeHttpRequest(String method, String url, Map<String, String> headers,
            byte[] body, boolean waitForConnection, Consumer<OperationResult> callback) {
        requireMainThread();
        Objects.requireNonNull(callback);
        if (body != null && body.length > Wire.MAX_HTTP_BYTES) {
            callback.accept(new OperationResult(OperationResult.Status.TOO_LARGE, null));
            return () -> {};
        }
        Bundle payload = new Bundle();
        payload.putString("method", method);
        payload.putString("url", url);
        payload.putBoolean("waitForConnection", waitForConnection);
        if (body != null) payload.putByteArray("body", body.clone());
        if (headers != null) {
            Bundle values = new Bundle();
            for (Map.Entry<String, String> header : headers.entrySet()) {
                values.putString(header.getKey(), header.getValue());
            }
            payload.putBundle("headers", values);
        }
        return operate(Wire.HTTP_REQUEST, payload, callback);
    }

    /** Focuses an existing map data page during an active ride. */
    public Operation showMapPage(Consumer<OperationResult> callback) {
        return operate(Wire.SHOW_MAP_PAGE, Bundle.EMPTY, callback);
    }

    /** Focuses the map page and, when it is already visible, optionally toggles its zoom. */
    public Operation showMapPage(boolean zoom, Consumer<OperationResult> callback) {
        if (!zoom) return showMapPage(callback);
        return operate(Wire.SHOW_MAP_PAGE_WITH_ZOOM, Bundle.EMPTY, callback);
    }

    /** Zooms the visible ride map by one level. Positive values zoom in. */
    public Operation zoomMap(boolean zoomIn, Consumer<OperationResult> callback) {
        Bundle payload = new Bundle();
        payload.putBoolean("zoomIn", zoomIn);
        return operate(Wire.ZOOM_MAP, payload, callback);
    }

    /** Adds or updates a colored symbol using an ID scoped to this extension. */
    public Operation setMapSymbol(String id, MapCoordinate point, int argb,
            Consumer<OperationResult> callback) {
        return setMapGeometry(Wire.SET_MAP_SYMBOL, id, Collections.singletonList(point), argb, null, callback);
    }

    /**
     * Adds or updates a PNG icon centered at a coordinate. Its longest edge is rendered at 32 dp.
     * Draw the source facing up. The bearing is clockwise from map north.
     * The PNG may be up to 96 by 96 pixels and 64 KiB.
     */
    public Operation setMapIcon(String id, MapCoordinate point, byte[] png, double bearingDegrees,
            Consumer<OperationResult> callback) {
        requireMainThread();
        Objects.requireNonNull(callback);
        Objects.requireNonNull(point);
        if (!MapOverlayChange.validIcon(png, bearingDegrees)) return invalidRequest(callback);
        return operate(Wire.SET_MAP_ICON, MapOverlayChange.iconPayload(id, point, png, bearingDegrees),
                callback);
    }

    /** Adds or updates an extension-owned point of interest on the visible ride map. */
    public Operation setMapPoi(MapPoi point, Consumer<OperationResult> callback) {
        Objects.requireNonNull(point);
        return operate(point.isClassified() ? Wire.SET_CLASSIFIED_MAP_POI : Wire.SET_MAP_POI,
                point.encode(), callback);
    }

    /** Adds or updates a polyline of 2–256 points in the order supplied. */
    public Operation setMapPolyline(String id, List<MapCoordinate> points, int argb,
            Consumer<OperationResult> callback) {
        return setMapGeometry(Wire.SET_MAP_POLYLINE, id, points, argb, null, callback);
    }

    /** Adds or updates a polyline of 2–256 points at a width of 1–24 dp. */
    public Operation setMapPolyline(String id, List<MapCoordinate> points, int argb, float widthDp,
            Consumer<OperationResult> callback) {
        requireMainThread();
        Objects.requireNonNull(callback);
        if (!Float.isFinite(widthDp) || widthDp < 1 || widthDp > Wire.MAX_MAP_LINE_WIDTH_DP) {
            return invalidRequest(callback);
        }
        return setMapGeometry(Wire.SET_STYLED_MAP_POLYLINE, id, points, argb, widthDp, callback);
    }

    public Operation removeMapOverlay(String id, Consumer<OperationResult> callback) {
        Bundle payload = new Bundle();
        payload.putString("id", id);
        return operate(Wire.REMOVE_MAP_OVERLAY, payload, callback);
    }

    /**
     * Applies 1–16 map changes together on the visible ride map. Use each ID at most once.
     * PNG data in a batch may total up to 128 KiB. A rejected batch leaves all existing overlays intact.
     * Requires the map permission and a host with SDK 1.38 or newer.
     */
    public Operation updateMapOverlays(List<MapOverlayChange> changes,
            Consumer<OperationResult> callback) {
        requireMainThread();
        Objects.requireNonNull(callback);
        Bundle payload = MapOverlayChange.encodeBatch(changes);
        if (payload == null) return invalidRequest(callback);
        return operate(Wire.UPDATE_MAP_OVERLAYS, payload, callback);
    }

    /**
     * Installs or replaces an offline Mapsforge overlay (map file v3-v5 plus its render theme) drawn above the
     * base map. The host copies both files, so the overlay stays available offline and while this extension is
     * not running. Reusing an ID replaces that overlay. Requires the offline overlay grant and protocol 1.59. The
     * descriptors are only read during the call; this method closes neither.
     */
    public Operation setMapOverlayFile(String id, String label, ParcelFileDescriptor mapFile,
            ParcelFileDescriptor renderTheme, Consumer<OperationResult> callback) {
        requireMainThread();
        Objects.requireNonNull(callback);
        if (!Wire.validMapOverlayId(id) || mapFile == null || renderTheme == null) return invalidRequest(callback);
        if (mapFile.getStatSize() > Wire.MAX_MAP_OVERLAY_FILE_BYTES
                || renderTheme.getStatSize() > Wire.MAX_MAP_THEME_BYTES) {
            callback.accept(new OperationResult(OperationResult.Status.TOO_LARGE, null));
            return () -> {};
        }
        Bundle payload = new Bundle();
        payload.putString("id", id);
        payload.putString("label", label);
        payload.putParcelable("map", mapFile);
        payload.putParcelable("theme", renderTheme);
        return operate(Wire.SET_MAP_OVERLAY_FILE, payload, callback);
    }

    /** Removes one of this extension's overlay files. Safe to repeat. */
    public Operation removeMapOverlayFile(String id, Consumer<OperationResult> callback) {
        requireMainThread();
        Objects.requireNonNull(callback);
        if (!Wire.validMapOverlayId(id)) return invalidRequest(callback);
        Bundle payload = new Bundle();
        payload.putString("id", id);
        return operate(Wire.REMOVE_MAP_OVERLAY_FILE, payload, callback);
    }

    /** Lists this extension's overlay files in {@link OperationResult#mapOverlayFiles()}. */
    public Operation listMapOverlayFiles(Consumer<OperationResult> callback) {
        return operate(Wire.LIST_MAP_OVERLAY_FILES, new Bundle(), callback);
    }

    /**
     * Offers a GPX course to the rider. The host shows its name, distance and climb; the result is OK when the
     * rider saves it to Courses and CANCELLED when they decline. Only while no ride is active. Requires the course import
     * grant and protocol 1.59. The descriptor is only read during the call; this method doesn't close it.
     */
    public Operation importCourse(String suggestedName, ParcelFileDescriptor gpxCourse,
            Consumer<OperationResult> callback) {
        requireMainThread();
        Objects.requireNonNull(callback);
        if (gpxCourse == null) return invalidRequest(callback);
        if (gpxCourse.getStatSize() > Wire.MAX_COURSE_BYTES) {
            callback.accept(new OperationResult(OperationResult.Status.TOO_LARGE, null));
            return () -> {};
        }
        Bundle payload = new Bundle();
        payload.putString("name", suggestedName);
        payload.putParcelable("course", gpxCourse);
        return operate(Wire.IMPORT_COURSE, payload, callback);
    }

    /** Opens a host map pin for the rider to preview, save, or use as a destination. */
    public Operation launchPinDrop(MapCoordinate point, String suggestedName,
            Consumer<OperationResult> callback) {
        return launchPinDrop(point, suggestedName, null, Wire.LAUNCH_PIN_DROP, callback);
    }

    /** Opens a classified map pin. If the rider saves it, its category is kept with the place. */
    public Operation launchPinDrop(MapCoordinate point, String suggestedName, PoiCategory category,
            Consumer<OperationResult> callback) {
        return launchPinDrop(point, suggestedName, Objects.requireNonNull(category),
                Wire.LAUNCH_CLASSIFIED_PIN_DROP, callback);
    }

    private Operation launchPinDrop(MapCoordinate point, String suggestedName, PoiCategory category,
            int operation, Consumer<OperationResult> callback) {
        Objects.requireNonNull(point);
        Bundle payload = new Bundle();
        payload.putString("title", suggestedName);
        payload.putDoubleArray("coordinates", new double[] {point.latitude(), point.longitude()});
        if (category != null) payload.putString("poiCategory", category.name());
        return operate(operation, payload, callback);
    }

    private Operation setMapGeometry(int operation, String id, List<MapCoordinate> points, int argb,
            Float widthDp, Consumer<OperationResult> callback) {
        requireMainThread();
        Objects.requireNonNull(callback);
        int count = points == null ? 0 : points.size();
        int minimum = operation == Wire.SET_MAP_SYMBOL ? 1 : 2;
        if (count < minimum || count > Wire.MAX_MAP_POINTS) return invalidRequest(callback);
        double[] coordinates = new double[count * 2];
        for (int index = 0; index < count; index++) {
            MapCoordinate point = Objects.requireNonNull(points.get(index));
            coordinates[index * 2] = point.latitude();
            coordinates[index * 2 + 1] = point.longitude();
        }
        Bundle payload = new Bundle();
        payload.putString("id", id);
        payload.putInt("color", argb);
        payload.putDoubleArray("coordinates", coordinates);
        if (widthDp != null) payload.putDouble("widthDp", widthDp);
        return operate(operation, payload, callback);
    }

    private static Operation invalidRequest(Consumer<OperationResult> callback) {
        callback.accept(new OperationResult(OperationResult.Status.INVALID_REQUEST, null));
        return () -> {};
    }

    private static Bundle message(String id, String title, String detail) {
        Bundle payload = new Bundle();
        payload.putString("id", id);
        payload.putString("title", title);
        payload.putString("detail", detail);
        return payload;
    }

    private Operation operate(int operation, Bundle payload, Consumer<OperationResult> callback) {
        requireMainThread();
        Objects.requireNonNull(callback);
        Binding current = binding;
        int required = Wire.isMapFileAction(operation) ? Wire.MAP_FILE_MINOR
                : operation == Wire.UPDATE_MAP_OVERLAYS
                ? (payload.getBoolean("includesPolyline") ? Wire.MAP_LAYER_MINOR : Wire.MAP_OVERLAY_BATCH_MINOR)
                : operation == Wire.WRITE_FIT_ALERT_EVENT ? Wire.FIT_ALERT_EVENT_MINOR
                : operation == Wire.WRITE_FIT_PHYSIOLOGY ? Wire.FIT_PHYSIOLOGY_MINOR
                : operation == Wire.WRITE_FIT_PEDALING_METRIC ? Wire.FIT_PEDALING_MINOR
                : operation == Wire.WRITE_FIT_AVERAGE_PEDALING_METRIC ? Wire.FIT_AVERAGE_PEDALING_MINOR
                : operation == Wire.WRITE_FIT_EBIKE_METRIC ? Wire.FIT_EBIKE_MINOR
                : operation == Wire.WRITE_FIT_ABSOLUTE_PRESSURE ? Wire.FIT_RECORD_PRESSURE_MINOR
                : operation == Wire.SHOW_MAP_PAGE_WITH_ZOOM ? Wire.SHOW_MAP_ZOOM_MINOR
                : operation == Wire.LAUNCH_CLASSIFIED_PIN_DROP ? Wire.CLASSIFIED_PIN_DROP_MINOR
                : operation == Wire.SHOW_PERSISTENT_RIDE_ALERT || operation == Wire.CLEAR_RIDE_ALERT
                ? Wire.PERSISTENT_RIDE_ALERT_MINOR
                : operation == Wire.SHOW_STYLED_RIDE_ALERT ? Wire.RIDE_ALERT_STYLE_MINOR
                : operation == Wire.WRITE_FIT_WORKOUT_FEEL ? Wire.FIT_WORKOUT_FEEL_MINOR
                : Wire.isRidePanelAction(operation) ? Wire.RIDE_PANEL_MINOR
                : operation == Wire.SET_CLASSIFIED_MAP_POI ? Wire.ROUTE_POI_MINOR
                : operation == Wire.POST_STYLED_NOTIFICATION ? Wire.NOTIFICATION_STYLE_MINOR
                : operation == Wire.WRITE_FIT_WORKOUT_RPE ? Wire.FIT_STANDARD_MINOR
                : operation == Wire.SET_MAP_ICON || operation == Wire.SET_STYLED_MAP_POLYLINE
                ? Wire.MAP_STYLE_MINOR
                : Wire.isRideUiAction(operation) ? Wire.RIDE_UI_MINOR
                : operation == Wire.SET_MAP_POI ? Wire.MAP_POI_ACTION_MINOR
                : operation == Wire.APPLY_LAUNCHER_BACKGROUND ? Wire.APPEARANCE_AUDIO_MINOR
                : operation >= Wire.WRITE_FIT_RECORD ? Wire.FIT_MINOR
                : operation == Wire.LAUNCH_PIN_DROP ? Wire.POI_MINOR
                : operation >= Wire.SHOW_MAP_PAGE ? Wire.MAP_MINOR : Wire.OPERATIONS_MINOR;
        if (current == null || !current.ready || current.hostMinor < required) {
            callback.accept(new OperationResult(OperationResult.Status.UNAVAILABLE, null));
            return () -> {};
        }
        return current.operate(operation, payload, callback);
    }

    /** Adds developer values to the latest native Record while the ride is recording. */
    public Operation writeFitRecord(List<FitField.Value> values, Consumer<OperationResult> callback) {
        return writeFit(Wire.WRITE_FIT_RECORD, values, callback);
    }

    /**
     * Writes Record absolute pressure in Pa to the latest native sample while recording.
     * The first successful extension owns this field for the ride.
     */
    public Operation writeFitAbsolutePressure(long pressurePa, Consumer<OperationResult> callback) {
        requireMainThread();
        Objects.requireNonNull(callback);
        if (pressurePa < 0 || pressurePa > Wire.MAX_FIT_ABSOLUTE_PRESSURE) return invalidRequest(callback);
        Bundle payload = new Bundle();
        payload.putLong("absolutePressure", pressurePa);
        return operate(Wire.WRITE_FIT_ABSOLUTE_PRESSURE, payload, callback);
    }

    /** Writes the latest native Record's core body temperature in degrees Celsius. */
    public Operation writeFitCoreTemperature(double celsius, Consumer<OperationResult> callback) {
        return writeFitPhysiology(Wire.FIT_CORE_TEMPERATURE_FIELD, celsius, callback);
    }

    /** Writes the latest native Record's enhanced respiration rate in breaths per minute. */
    public Operation writeFitEnhancedRespirationRate(double breathsPerMinute,
            Consumer<OperationResult> callback) {
        return writeFitPhysiology(Wire.FIT_RESPIRATION_RATE_FIELD, breathsPerMinute, callback);
    }

    private Operation writeFitPhysiology(int field, double value, Consumer<OperationResult> callback) {
        requireMainThread();
        Objects.requireNonNull(callback);
        if (!Double.isFinite(value) || value < 0 || value > Wire.MAX_FIT_PHYSIOLOGY_RAW / 100.0) {
            return invalidRequest(callback);
        }
        return writeFitStandardValue(Wire.WRITE_FIT_PHYSIOLOGY, field, (int) Math.round(value * 100), callback);
    }

    /**
     * Writes a cycling dynamics percentage to the latest native Record.
     * Accepts 0–100 and rounds to a half percentage point. Each metric has its own writer for a ride.
     */
    public Operation writeFitPedalingMetric(FitPedalingMetric metric, double percent,
            Consumer<OperationResult> callback) {
        return writeFitPedalingPercentage(metric, percent, false, callback);
    }

    /**
     * Sets an extension-computed average for the final FIT Session.
     * Accepts 0–100 and rounds to a half percentage point. Each metric has its own writer for a ride.
     */
    public Operation writeFitAveragePedalingMetric(FitPedalingMetric metric, double percent,
            Consumer<OperationResult> callback) {
        return writeFitPedalingPercentage(metric, percent, true, callback);
    }

    private Operation writeFitPedalingPercentage(FitPedalingMetric metric, double percent,
            boolean average, Consumer<OperationResult> callback) {
        requireMainThread();
        Objects.requireNonNull(callback);
        if (metric == null || !Double.isFinite(percent) || percent < 0 || percent > 100) {
            return invalidRequest(callback);
        }
        return writeFitStandardValue(average ? Wire.WRITE_FIT_AVERAGE_PEDALING_METRIC : Wire.WRITE_FIT_PEDALING_METRIC,
                average ? metric.sessionField() : metric.recordField(),
                (int) Math.round(percent * 2), callback);
    }

    /** Writes a standard e-bike metric to the latest native Record while recording. */
    public Operation writeFitEbikeMetric(FitEbikeMetric metric, int value,
            Consumer<OperationResult> callback) {
        requireMainThread();
        Objects.requireNonNull(callback);
        if (metric == null || value < 0 || value > Wire.maxFitEbikeRaw(metric.fieldNumber())) {
            return invalidRequest(callback);
        }
        return writeFitStandardValue(Wire.WRITE_FIT_EBIKE_METRIC, metric.fieldNumber(), value, callback);
    }

    private Operation writeFitStandardValue(int operation, int field, int raw,
            Consumer<OperationResult> callback) {
        Bundle payload = new Bundle();
        payload.putInt(operation == Wire.WRITE_FIT_AVERAGE_PEDALING_METRIC ? "sessionField" : "recordField", field);
        payload.putInt("rawValue", raw);
        return operate(operation, payload, callback);
    }

    /** Sets the latest developer values for the current ride's Session summary. */
    public Operation writeFitSession(List<FitField.Value> values, Consumer<OperationResult> callback) {
        return writeFit(Wire.WRITE_FIT_SESSION, values, callback);
    }

    /**
     * Sets the standard FIT Session perceived exertion rating (Borg CR10, 0–10 in tenths).
     * The first successful extension may update the rating for that ride.
     * A different extension receives {@link OperationResult.Status#CONFLICT}.
     */
    public Operation writeFitWorkoutRpe(double rating, Consumer<OperationResult> callback) {
        requireMainThread();
        Objects.requireNonNull(callback);
        if (!Double.isFinite(rating) || rating < 0 || rating > 10) return invalidRequest(callback);
        double scaled = rating * 10;
        int tenths = (int) Math.round(scaled);
        if (Math.abs(scaled - tenths) > 1e-9) return invalidRequest(callback);
        Bundle payload = new Bundle();
        payload.putInt("workoutRpe", tenths);
        return operate(Wire.WRITE_FIT_WORKOUT_RPE, payload, callback);
    }

    /** Sets the standard FIT Session workout feel on a 0–100 scale. Ownership is separate from RPE. */
    public Operation writeFitWorkoutFeel(int rating, Consumer<OperationResult> callback) {
        requireMainThread();
        Objects.requireNonNull(callback);
        if (rating < 0 || rating > 100) return invalidRequest(callback);
        Bundle payload = new Bundle();
        payload.putInt("workoutFeel", rating);
        return operate(Wire.WRITE_FIT_WORKOUT_FEEL, payload, callback);
    }

    /** Appends a timestamped FIT user-marker Event with developer values. */
    public Operation writeFitEvent(List<FitField.Value> values, Consumer<OperationResult> callback) {
        return writeFit(Wire.WRITE_FIT_EVENT, values, callback);
    }

    /** Appends a timestamped alert marker with a threshold in W, s, m, or kcal, as defined by the event. */
    public Operation writeFitEvent(FitAlertEvent event, double threshold, List<FitField.Value> values,
            Consumer<OperationResult> callback) {
        requireMainThread();
        Objects.requireNonNull(event);
        Objects.requireNonNull(callback);
        double scaled = threshold * event.scale;
        long raw = Math.round(scaled);
        if (!Double.isFinite(scaled) || threshold < 0 || Math.abs(scaled - raw) > 1e-6
                || !Wire.validFitAlertEvent(event.code, raw)) return invalidRequest(callback);
        Bundle payload = new Bundle();
        payload.putInt("fitEvent", event.code);
        payload.putLong("fitEventData", raw);
        return writeFit(Wire.WRITE_FIT_ALERT_EVENT, values, payload, callback);
    }

    private Operation writeFit(int operation, List<FitField.Value> values, Consumer<OperationResult> callback) {
        return writeFit(operation, values, new Bundle(), callback);
    }

    private Operation writeFit(int operation, List<FitField.Value> values, Bundle payload,
            Consumer<OperationResult> callback) {
        requireMainThread();
        Objects.requireNonNull(callback);
        FitField.WritePacket packet = FitField.encodeValues(values);
        if (packet == null || (packet.mapped && operation != Wire.WRITE_FIT_RECORD)) {
            return invalidRequest(callback);
        }
        Binding current = binding;
        if (current == null || !current.ready || current.hostMinor < packet.requiredHostMinor) {
            callback.accept(new OperationResult(OperationResult.Status.UNAVAILABLE, null));
            return () -> {};
        }
        payload.putParcelableArrayList("fields", packet.fields);
        return operate(operation, payload, callback);
    }

    /** Acquires the radio for this SDK session. Reusing the same ID is idempotent. */
    public Operation requestRadio(ExtensionRadio radio, String resourceId, Consumer<OperationResult> callback) {
        return changeRadio(radio, resourceId, true, callback);
    }

    /** Releases a given resource ID. Disconnecting releases all resources held by this session. */
    public Operation releaseRadio(ExtensionRadio radio, String resourceId, Consumer<OperationResult> callback) {
        return changeRadio(radio, resourceId, false, callback);
    }

    private Operation changeRadio(ExtensionRadio radio, String resourceId, boolean acquire,
            Consumer<OperationResult> callback) {
        requireMainThread();
        Objects.requireNonNull(radio);
        Objects.requireNonNull(callback);
        Binding current = binding;
        if (current == null || !current.ready || current.hostMinor < Wire.RADIO_MINOR) {
            callback.accept(new OperationResult(OperationResult.Status.UNAVAILABLE, null));
            return () -> {};
        }
        return current.changeRadio(radio, resourceId, acquire, callback);
    }

    /** Connects and requests the selected live events when supported by the host. */
    public void connect(Listener listener, LiveRideListener live, Set<LiveRideListener.Event> events) {
        start(listener, Objects.requireNonNull(live), liveMask(events), null, 0);
    }

    /** Connects and requests the selected configuration snapshots. */
    public void connectConfiguration(Listener listener, ConfigurationListener configuration,
            Set<ConfigurationListener.Scope> scopes) {
        start(listener, null, 0, Objects.requireNonNull(configuration), configurationMask(scopes));
    }

    /** Requests both live ride events and configuration over one host connection. */
    public void connect(Listener listener, LiveRideListener live, Set<LiveRideListener.Event> events,
            ConfigurationListener configuration, Set<ConfigurationListener.Scope> scopes) {
        start(listener, Objects.requireNonNull(live), liveMask(events),
                Objects.requireNonNull(configuration), configurationMask(scopes));
    }

    private static int liveMask(Set<LiveRideListener.Event> events) {
        int mask = 0;
        for (LiveRideListener.Event event : events) mask |= event.id;
        if (mask == 0) throw new IllegalArgumentException("Select at least one live ride event");
        return mask;
    }

    private static int configurationMask(Set<ConfigurationListener.Scope> scopes) {
        int mask = 0;
        for (ConfigurationListener.Scope scope : scopes) mask |= scope.wireValue();
        if (mask == 0) throw new IllegalArgumentException("Select at least one configuration scope");
        return mask;
    }

    private void start(Listener listener, LiveRideListener live, int events,
            ConfigurationListener configuration, int scopes) {
        requireMainThread();
        Objects.requireNonNull(listener);
        closeBinding();
        Binding next = new Binding(listener, live, events, configuration, scopes);
        binding = next;
        listener.onStatus(Status.CONNECTING);
        if (binding == next) next.bind();
    }

    /** Stops receiving events. Call from the main thread before releasing the listener. */
    public void disconnect() {
        requireMainThread();
        if (binding == null) return;
        Listener listener = binding.listener;
        closeBinding();
        listener.onStatus(Status.DISCONNECTED);
    }

    private void closeBinding() {
        if (binding == null) return;
        Binding previous = binding;
        binding = null;
        previous.close();
    }

    private void fail(Binding candidate, Status status) {
        if (binding != candidate) return;
        closeBinding();
        candidate.listener.onStatus(status);
    }

    private static void requireMainThread() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            throw new IllegalStateException("XcadeySystem must be called on the main thread");
        }
    }

    private final class Binding implements ServiceConnection {
        final Listener listener;
        final LiveRideListener live;
        final int liveEvents;
        final ConfigurationListener configuration;
        final int scopes;
        final Runnable timeout = () -> fail(this, Status.UNAVAILABLE);
        boolean bound;
        boolean retriedBinding;
        IXcadeyHost host;
        boolean ready;
        int hostMinor;
        final Set<PendingOperation> operations = new HashSet<>();
        final Set<Operation> streamSubscriptions = new HashSet<>();
        IRideStateListener callback;
        ILiveRideListener liveCallback;
        boolean liveGranted;
        IConfigurationListener configurationCallback;
        int configurationGrants;

        Binding(Listener listener, LiveRideListener live, int liveEvents,
                ConfigurationListener configuration, int scopes) {
            this.listener = listener;
            this.live = live;
            this.liveEvents = liveEvents;
            this.configuration = configuration;
            this.scopes = scopes;
        }

        void bind() {
            Intent intent = new Intent(Wire.HOST_ACTION).setComponent(hostComponent);
            try {
                bound = context.bindService(intent, this, Context.BIND_AUTO_CREATE);
            } catch (SecurityException unavailable) {
                fail(this, Status.UNAVAILABLE);
                return;
            }
            if (bound) {
                main.postDelayed(timeout, 5_000);
            } else {
                // A false return still requires releasing the ServiceConnection registration.
                context.unbindService(this);
                fail(this, Status.UNAVAILABLE);
            }
        }

        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            if (binding != this) return;
            host = IXcadeyHost.Stub.asInterface(service);
            IRideStateListener next = new IRideStateListener.Stub() {
                @Override
                public void onStatus(int status, int major, int minor) {
                    main.post(() -> {
                        if (binding == Binding.this && callback == this) {
                            acceptStatus(status, major, minor);
                        }
                    });
                }

                @Override
                public void onRideState(int value) {
                    main.post(() -> {
                        if (binding != Binding.this || callback != this || !ready) return;
                        RideState state = RideState.fromWireValue(value);
                        if (state != null) listener.onRideState(state);
                    });
                }
            };
            callback = next;
            try {
                host.subscribeRideState(context.getPackageName(), Wire.PROTOCOL_MAJOR,
                        Wire.PROTOCOL_MINOR, next);
            } catch (RemoteException unavailable) {
                fail(this, Status.UNAVAILABLE);
            }
        }

        private void acceptStatus(int status, int major, int minor) {
            main.removeCallbacks(timeout);
            switch (status) {
                case Wire.READY:
                    if (major == Wire.PROTOCOL_MAJOR && minor >= 0) {
                        retriedBinding = false;
                        ready = true;
                        hostMinor = minor;
                        listener.onStatus(Status.READY);
                        if (binding == this && live != null && liveCallback == null) {
                            startLiveRide(minor);
                        }
                        if (binding == this && configuration != null && configurationCallback == null) {
                            startConfiguration(minor);
                        }
                        return;
                    }
                    fail(this, Status.INCOMPATIBLE);
                    return;
                case Wire.NOT_ENABLED:
                    fail(this, Status.NOT_ENABLED);
                    return;
                case Wire.BUSY:
                    fail(this, Status.BUSY);
                    return;
                default:
                    fail(this, Status.INCOMPATIBLE);
            }
        }

        private void startLiveRide(int minor) {
            if (minor < Wire.LIVE_RIDE_MINOR) {
                live.onAccess(false);
                return;
            }
            ILiveRideListener next = new ILiveRideListener.Stub() {
                @Override
                public void onAccess(boolean granted) {
                    main.post(() -> {
                        if (binding == Binding.this && liveCallback == this) {
                            liveGranted = granted;
                            live.onAccess(granted);
                        }
                    });
                }

                @Override
                public void onEvent(int kind, long sequence, Bundle payload) {
                    main.post(() -> {
                        if (binding != Binding.this || liveCallback != this) return;
                        try {
                            if (!liveGranted || payload == null || (liveEvents & kind) == 0) return;
                            switch (kind) {
                                case Wire.RIDE_METRICS:
                                    live.onMetrics(new RideMetrics(payload));
                                    break;
                                case Wire.RIDE_LAP:
                                    live.onLap(new RideLap(payload));
                                    break;
                                case Wire.RIDE_PAGE:
                                    live.onPage(payload.isEmpty() ? null : new RidePage(payload));
                                    break;
                                default:
                            }
                        } finally {
                            if (binding == Binding.this && liveCallback == this && sequence != 0) {
                                try {
                                    host.acknowledgeRideMetrics(sequence, this);
                                } catch (RemoteException hostDied) {
                                    // ServiceConnection reports the lost binding.
                                }
                            }
                        }
                    });
                }
            };
            liveCallback = next;
            try {
                host.subscribeLiveRide(context.getPackageName(), liveEvents, next);
            } catch (RemoteException hostDied) {
                liveCallback = null;
                live.onAccess(false);
            }
        }

        private void startConfiguration(int minor) {
            if (minor < Wire.CONFIGURATION_MINOR) {
                configurationUnavailable();
                return;
            }
            int requested = scopes;
            if (minor < Wire.MAP_MINOR) requested &= ~(Wire.RIDING_LOCATION | Wire.RIDE_NAVIGATION);
            if (minor < Wire.POI_MINOR) requested &= ~Wire.SAVED_POIS;
            if (minor < Wire.DEVICE_PROFILE_MINOR) {
                requested &= ~(Wire.DEVICE_INFO | Wire.DEVICE_SERIAL | Wire.ACTIVE_RIDE_PROFILE);
            }
            if (minor < Wire.APPEARANCE_AUDIO_MINOR) requested &= ~Wire.AUDIO_ALERT_SETTINGS;
            if (minor < Wire.RIDE_ROUTE_MINOR) requested &= ~Wire.RIDE_ROUTE;
            if (minor < Wire.MAP_ZOOM_MINOR) requested &= ~Wire.MAP_ZOOM;
            if (minor < Wire.RIDE_WORKOUT_MINOR) requested &= ~Wire.RIDE_WORKOUT;
            for (ConfigurationListener.Scope scope : ConfigurationListener.Scope.values()) {
                if ((scope.wireValue() & (scopes ^ requested)) != 0) {
                    configuration.onAccess(scope, ConfigurationListener.Access.UNAVAILABLE);
                    if (binding != this) return;
                }
            }
            if (requested == 0) return;
            IConfigurationListener next = new IConfigurationListener.Stub() {
                @Override
                public void onAccess(int id, boolean granted) {
                    main.post(() -> {
                        if (binding != Binding.this || configurationCallback != this) return;
                        ConfigurationListener.Scope scope = ConfigurationListener.Scope.fromWire(id);
                        if (scope == null || (scopes & id) == 0) return;
                        if (granted) configurationGrants |= id;
                        else configurationGrants &= ~id;
                        configuration.onAccess(scope, granted ? ConfigurationListener.Access.GRANTED
                                : ConfigurationListener.Access.DENIED);
                    });
                }

                @Override
                public void onSnapshot(int id, String snapshot) {
                    main.post(() -> {
                        if (binding != Binding.this || configurationCallback != this
                                || (configurationGrants & id) == 0 || snapshot == null) return;
                        deliverConfiguration(id, snapshot);
                    });
                }
            };
            configurationCallback = next;
            try {
                host.subscribeConfiguration(context.getPackageName(), requested, next);
            } catch (RemoteException unavailable) {
                configurationCallback = null;
                configurationUnavailable();
            }
        }

        private void deliverConfiguration(int id, String snapshot) {
            try {
                switch (id) {
                    case Wire.RIDER_PROFILE:
                        configuration.onRiderProfile(new RiderProfile(new JSONObject(snapshot)));
                        break;
                    case Wire.BIKES: {
                        JSONArray array = new JSONArray(snapshot);
                        List<BikeConfiguration> bikes = new ArrayList<>(array.length());
                        for (int i = 0; i < array.length(); i++) {
                            bikes.add(new BikeConfiguration(array.getJSONObject(i)));
                        }
                        configuration.onBikes(Collections.unmodifiableList(bikes));
                        break;
                    }
                    case Wire.SAVED_SENSORS: {
                        JSONArray array = new JSONArray(snapshot);
                        List<SavedSensor> sensors = new ArrayList<>(array.length());
                        for (int i = 0; i < array.length(); i++) {
                            sensors.add(new SavedSensor(array.getJSONObject(i)));
                        }
                        configuration.onSavedSensors(Collections.unmodifiableList(sensors));
                        break;
                    }
                    case Wire.RIDING_LOCATION: {
                        JSONObject values = new JSONObject(snapshot);
                        configuration.onRidingLocation(values.has("latitude") ? new RidingLocation(values) : null);
                        break;
                    }
                    case Wire.RIDE_NAVIGATION:
                        configuration.onRideNavigation(new RideNavigation(new JSONObject(snapshot)));
                        break;
                    case Wire.MAP_ZOOM:
                        configuration.onMapZoomLevel(new JSONObject(snapshot).getInt("zoomLevel"));
                        break;
                    case Wire.RIDE_ROUTE: {
                        JSONObject values = new JSONObject(snapshot);
                        configuration.onRideRoute(values.has("kind") ? new RideRoute(values) : null);
                        break;
                    }
                    case Wire.RIDE_WORKOUT: {
                        JSONObject values = new JSONObject(snapshot);
                        configuration.onRideWorkout(values.has("state") ? new RideWorkout(values) : null);
                        break;
                    }
                    case Wire.SAVED_POIS: {
                        JSONArray array = new JSONArray(snapshot);
                        List<SavedPoi> points = new ArrayList<>(array.length());
                        for (int i = 0; i < array.length(); i++) points.add(new SavedPoi(array.getJSONObject(i)));
                        configuration.onSavedPois(Collections.unmodifiableList(points));
                        break;
                    }
                    case Wire.DEVICE_INFO:
                        configuration.onDeviceInfo(new DeviceInfo(new JSONObject(snapshot)));
                        break;
                    case Wire.DEVICE_SERIAL: {
                        JSONObject values = new JSONObject(snapshot);
                        configuration.onDeviceSerial(values.isNull("serial") ? null : values.getString("serial"));
                        break;
                    }
                    case Wire.ACTIVE_RIDE_PROFILE: {
                        JSONObject values = new JSONObject(snapshot);
                        configuration.onActiveRideProfile(values.has("index") ? new ActiveRideProfile(values) : null);
                        break;
                    }
                    case Wire.AUDIO_ALERT_SETTINGS:
                        configuration.onAudioAlertSettings(new AudioAlertSettings(new JSONObject(snapshot)));
                        break;
                    default:
                }
            } catch (JSONException | IllegalArgumentException malformed) {
                configurationGrants &= ~id;
                ConfigurationListener.Scope scope = ConfigurationListener.Scope.fromWire(id);
                if (scope != null) configuration.onAccess(scope, ConfigurationListener.Access.UNAVAILABLE);
            }
        }

        private void configurationUnavailable() {
            if (configuration == null) return;
            configurationGrants = 0;
            for (ConfigurationListener.Scope scope : ConfigurationListener.Scope.values()) {
                if (binding != this) return;
                if ((scopes & scope.wireValue()) != 0) {
                    configuration.onAccess(scope, ConfigurationListener.Access.UNAVAILABLE);
                }
            }
        }

        private Operation operate(int kind, Bundle payload, Consumer<OperationResult> callback) {
            PendingOperation operation = new PendingOperation(callback);
            operations.add(operation);
            try {
                host.performOperation(context.getPackageName(), kind, payload, operation);
            } catch (RemoteException | RuntimeException unavailable) {
                operation.finish(OperationResult.Status.UNAVAILABLE, null);
            }
            return operation;
        }

        private Operation changeRadio(ExtensionRadio radio, String resourceId, boolean acquire,
                Consumer<OperationResult> callback) {
            PendingOperation operation = new PendingOperation(callback);
            operations.add(operation);
            try {
                host.changeRadio(context.getPackageName(), this.callback, radio.id,
                        resourceId, acquire, operation);
            } catch (RemoteException | RuntimeException unavailable) {
                operation.finish(OperationResult.Status.UNAVAILABLE, null);
            }
            return operation;
        }

        private Operation subscribeFieldStream(String fieldKey, Consumer<FieldStreamUpdate> callback) {
            FieldSubscription subscription = new FieldSubscription(callback);
            streamSubscriptions.add(subscription);
            try {
                host.subscribeFieldStream(context.getPackageName(), this.callback, fieldKey, subscription);
            } catch (RemoteException | RuntimeException unavailable) {
                streamSubscriptions.remove(subscription);
                callback.accept(new FieldStreamUpdate(FieldStreamUpdate.State.UNAVAILABLE, null, 0));
            }
            return subscription;
        }

        private Operation subscribeRideMetric(RideMetrics.Metric metric, Consumer<RideMetricUpdate> callback) {
            MetricSubscription subscription = new MetricSubscription(metric, callback);
            streamSubscriptions.add(subscription);
            try {
                host.subscribeRideMetric(context.getPackageName(), metric.id(), subscription);
            } catch (RemoteException | RuntimeException unavailable) {
                streamSubscriptions.remove(subscription);
                callback.accept(new RideMetricUpdate(metric, RideMetricUpdate.State.UNAVAILABLE));
            }
            return subscription;
        }

        private final class MetricSubscription extends ILiveRideListener.Stub implements Operation {
            private final RideMetrics.Metric metric;
            private final Consumer<RideMetricUpdate> receiver;
            private boolean granted;
            private RideMetricUpdate.State lastState;

            MetricSubscription(RideMetrics.Metric metric, Consumer<RideMetricUpdate> receiver) {
                this.metric = metric;
                this.receiver = receiver;
            }

            private boolean active() {
                return binding == Binding.this && streamSubscriptions.contains(this);
            }

            @Override public void onAccess(boolean allowed) {
                main.post(() -> {
                    if (!active()) return;
                    granted = allowed;
                    if (!allowed) publish(new RideMetricUpdate(metric, RideMetricUpdate.State.DENIED));
                });
            }

            @Override public void onEvent(int kind, long sequence, Bundle payload) {
                main.post(() -> {
                    if (!active()) return;
                    if (kind == Wire.RIDE_METRIC_UNAVAILABLE) {
                        streamSubscriptions.remove(this);
                        publish(new RideMetricUpdate(metric, RideMetricUpdate.State.UNAVAILABLE));
                        return;
                    }
                    if (kind != Wire.RIDE_METRICS) return;
                    try {
                        if (!granted) return;
                        RideMetrics snapshot = new RideMetrics(payload);
                        Double value = snapshot.get(metric);
                        if (!snapshot.isRideActive()) {
                            publish(new RideMetricUpdate(metric, RideMetricUpdate.State.IDLE));
                        } else if (value == null) {
                            publish(new RideMetricUpdate(metric, RideMetricUpdate.State.SEARCHING));
                        } else {
                            publish(new RideMetricUpdate(metric, RideMetricUpdate.State.STREAMING, value,
                                    snapshot.sampledAtMillis(), snapshot.source(metric)));
                        }
                    } finally {
                        if (sequence > 0 && active() && host != null) {
                            try {
                                host.acknowledgeRideMetrics(sequence, this);
                            } catch (RemoteException gone) {
                                // The lost Android binding will end this subscription.
                            }
                        }
                    }
                });
            }

            private void publish(RideMetricUpdate update) {
                if (lastState == update.state() && lastState != RideMetricUpdate.State.STREAMING) return;
                lastState = update.state();
                receiver.accept(update);
            }

            @Override public void cancel() {
                requireMainThread();
                if (!streamSubscriptions.remove(this) || host == null) return;
                try {
                    host.unsubscribeLiveRide(this);
                } catch (RemoteException gone) {
                    // A disconnected host has already dropped the subscription.
                }
            }
        }

        private final class FieldSubscription extends IFieldStreamListener.Stub implements Operation {
            private final Consumer<FieldStreamUpdate> callback;

            FieldSubscription(Consumer<FieldStreamUpdate> callback) { this.callback = callback; }

            @Override
            public void onUpdate(int state, long sequence, double value, long sampledAtMillis) {
                main.post(() -> {
                    if (binding != Binding.this || !streamSubscriptions.contains(this)) return;
                    if (state == Wire.FIELD_STREAM_BUSY) streamSubscriptions.remove(this);
                    try {
                        callback.accept(FieldStreamUpdate.fromWire(state, value, sampledAtMillis));
                    } finally {
                        if (sequence > 0 && host != null && streamSubscriptions.contains(this)) acknowledge(sequence);
                    }
                });
            }

            private void acknowledge(long sequence) {
                try {
                    host.acknowledgeFieldStream(sequence, this);
                } catch (RemoteException gone) {
                    // A disconnected host has already dropped the subscription.
                }
            }

            @Override
            public void cancel() {
                requireMainThread();
                if (!streamSubscriptions.remove(this) || host == null) return;
                try {
                    host.unsubscribeFieldStream(this);
                } catch (RemoteException gone) {
                    // A disconnected host has already dropped the subscription.
                }
            }
        }

        private Operation subscribeFieldValues(String streamKey, Consumer<FieldValuesUpdate> callback) {
            ValuesSubscription subscription = new ValuesSubscription(callback);
            streamSubscriptions.add(subscription);
            try {
                host.subscribeFieldValues(context.getPackageName(), this.callback, streamKey, subscription);
            } catch (RemoteException | RuntimeException unavailable) {
                streamSubscriptions.remove(subscription);
                callback.accept(FieldValuesUpdate.status(FieldStreamUpdate.State.UNAVAILABLE));
            }
            return subscription;
        }

        private final class ValuesSubscription extends IFieldValuesListener.Stub implements Operation {
            private final Consumer<FieldValuesUpdate> callback;

            ValuesSubscription(Consumer<FieldValuesUpdate> callback) { this.callback = callback; }

            @Override public void onUpdate(int state, long sequence, long time, Bundle values, Bundle units) {
                main.post(() -> {
                    if (binding != Binding.this || !streamSubscriptions.contains(this)) return;
                    if (state == Wire.FIELD_STREAM_BUSY) streamSubscriptions.remove(this);
                    try {
                        callback.accept(FieldValuesUpdate.fromWire(state, time, values, units));
                    } finally {
                        if (sequence > 0 && host != null && streamSubscriptions.contains(this)) acknowledge(sequence);
                    }
                });
            }

            private void acknowledge(long sequence) {
                try {
                    host.acknowledgeFieldValues(sequence, this);
                } catch (RemoteException gone) {
                    // The host has already dropped the subscription.
                }
            }

            @Override public void cancel() {
                requireMainThread();
                if (!streamSubscriptions.remove(this) || host == null) return;
                try {
                    host.unsubscribeFieldValues(this);
                } catch (RemoteException gone) {
                    // The host has already dropped the subscription.
                }
            }
        }

        private final class PendingOperation extends IOperationResult.Stub implements Operation {
            private final Consumer<OperationResult> callback;

            PendingOperation(Consumer<OperationResult> callback) { this.callback = callback; }

            @Override
            public void onComplete(int status, Bundle payload) {
                main.post(() -> finish(OperationResult.Status.fromWire(status), payload));
            }

            @Override
            public void cancel() {
                requireMainThread();
                if (!operations.contains(this)) return;
                abort();
                finish(OperationResult.Status.CANCELLED, null);
            }

            void abort() {
                if (host == null) return;
                try {
                    host.cancelOperation(this);
                } catch (RemoteException gone) {
                    // Android has already dropped the outstanding work.
                }
            }

            void finish(OperationResult.Status status, Bundle payload) {
                if (operations.remove(this)) callback.accept(new OperationResult(status, payload));
            }
        }

        private void finishOperations(OperationResult.Status status, boolean cancel) {
            for (PendingOperation operation : new ArrayList<>(operations)) {
                if (cancel) operation.abort();
                main.post(() -> operation.finish(status, null));
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            if (binding != this) return;
            host = null;
            streamSubscriptions.clear();
            finishOperations(OperationResult.Status.UNAVAILABLE, false);
            callback = null;
            liveCallback = null;
            configurationCallback = null;
            ready = false;
            liveGranted = false;
            main.removeCallbacks(timeout);
            // An existing Android binding reconnects if the host process returns.
            main.postDelayed(timeout, 5_000);
            listener.onStatus(Status.CONNECTING);
            configurationUnavailable();
        }

        @Override
        public void onBindingDied(ComponentName name) {
            if (binding != this) return;
            if (retriedBinding) {
                fail(this, Status.UNAVAILABLE);
                return;
            }
            retriedBinding = true;
            close();
            listener.onStatus(Status.CONNECTING);
            if (binding == this) bind();
        }

        @Override
        public void onNullBinding(ComponentName name) {
            fail(this, Status.UNAVAILABLE);
        }

        void close() {
            main.removeCallbacks(timeout);
            finishOperations(OperationResult.Status.CANCELLED, true);
            for (Operation subscription : new ArrayList<>(streamSubscriptions)) subscription.cancel();
            if (host != null && callback != null) {
                try {
                    host.unsubscribeRideState(callback);
                } catch (RemoteException hostDied) {
                    // Binder already discarded the remote session.
                }
            }
            if (host != null && liveCallback != null) {
                try {
                    host.unsubscribeLiveRide(liveCallback);
                } catch (RemoteException hostDied) {
                    // Binder already discarded the remote session.
                }
            }
            if (host != null && configurationCallback != null) {
                try {
                    host.unsubscribeConfiguration(configurationCallback);
                } catch (RemoteException hostDied) {
                    // Binder already discarded the remote session.
                }
            }
            if (bound) {
                context.unbindService(this);
                bound = false;
            }
            host = null;
            callback = null;
            liveCallback = null;
            configurationCallback = null;
            configurationGrants = 0;
            ready = false;
            liveGranted = false;
        }
    }
}
