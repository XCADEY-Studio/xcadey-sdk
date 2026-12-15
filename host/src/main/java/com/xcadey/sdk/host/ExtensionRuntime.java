package com.xcadey.sdk.host;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.Process;
import android.os.RemoteCallbackList;
import android.os.RemoteException;
import android.widget.RemoteViews;

import com.xcadey.sdk.RideState;
import com.xcadey.sdk.ConfigurationListener.Scope;
import com.xcadey.sdk.OperationResult.Status;
import com.xcadey.sdk.host.ExtensionManagement.Permission;
import com.xcadey.sdk.internal.IConfigurationListener;
import com.xcadey.sdk.internal.IOperationResult;
import com.xcadey.sdk.internal.IExtensionProbe;
import com.xcadey.sdk.internal.ILiveRideListener;
import com.xcadey.sdk.internal.IFieldStreamListener;
import com.xcadey.sdk.internal.IFieldValuesListener;
import com.xcadey.sdk.internal.IRideStateListener;
import com.xcadey.sdk.internal.IXcadeyExtension;
import com.xcadey.sdk.internal.Wire;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/** The host application owns the catalog, grants and current ride state in its own process. */
public final class ExtensionRuntime {
    private static final int MAX_SUBSCRIPTIONS = 32;
    private static final int MAX_SUBSCRIPTIONS_PER_EXTENSION = 4;
    private static ExtensionRuntime instance;

    public static synchronized ExtensionRuntime get(Context context) {
        if (instance == null) instance = new ExtensionRuntime(context.getApplicationContext());
        return instance;
    }

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Handler dispatch;
    private final ExtensionCatalog catalog;
    private final FieldRuntime fields;
    private final FieldStreams fieldStreams;
    private final NamedFieldStreams namedFieldStreams;
    private final SharedPreferences grants;
    private final SharedPreferences dataGrants;
    private final LiveRideEvents liveRide;
    private final SharedPreferences configurationGrants;
    private final ConfigurationEvents configuration;
    private boolean serialPublished;
    private final SharedPreferences operationGrants;
    private final ExtensionOperations operations;
    private final ExtensionMapLayers mapLayers;
    private final ExtensionFitWriters fitWriters;
    private final ExtensionNotifications notifications;
    private Boolean audioAlertsEnabled;
    private boolean audioHeadsetConnected;
    private final ExtensionDeviceRuntime extensionDevices;
    private final BonusActions bonusActions;
    private final ExtensionRadioRuntime radios = new ExtensionRadioRuntime();
    private ExtensionOperationUi operationUi;
    private volatile ExtensionHttpRelay httpRelay;
    private final RemoteCallbackList<IRideStateListener> subscribers = new RemoteCallbackList<IRideStateListener>() {
        @Override public void onCallbackDied(IRideStateListener callback, Object identity) {
            dispatch.post(() -> endClientSession(callback));
        }
    };
    private volatile RideState rideState = RideState.IDLE;
    private volatile long activeFitRide;
    private long lastFitRide;

    private ExtensionRuntime(Context context) {
        this.context = context;
        catalog = new ExtensionCatalog(context);
        grants = context.getSharedPreferences("xcadey_extension_grants_v1", Context.MODE_PRIVATE);
        dataGrants = context.getSharedPreferences("xcadey_extension_data_grants_v1", Context.MODE_PRIVATE);
        configurationGrants = context.getSharedPreferences(
                "xcadey_extension_configuration_grants_v1", Context.MODE_PRIVATE);
        operationGrants = context.getSharedPreferences(
                "xcadey_extension_operation_grants_v1", Context.MODE_PRIVATE);
        fields = new FieldRuntime(context, main, catalog, this::isEnabled, FieldRuntime.Purpose.RIDE_VIEW);
        fieldStreams = new FieldStreams(context, main, catalog, this::operationAuthorized,
                () -> rideState != RideState.IDLE);
        namedFieldStreams = new NamedFieldStreams(context, main, catalog,
                entry -> operationAuthorized(entry, Wire.PERMISSION_READ_NAMED_FIELDS),
                entry -> hasOperationAccess(entry, Wire.PERMISSION_PUBLISH_NAMED_FIELDS),
                () -> rideState != RideState.IDLE);
        HandlerThread dispatcher = new HandlerThread("xcadey-extensions", Process.THREAD_PRIORITY_BACKGROUND);
        dispatcher.start();
        dispatch = new Handler(dispatcher.getLooper());
        liveRide = new LiveRideEvents(dispatch, this::isLiveRideEnabled);
        configuration = new ConfigurationEvents(this::configurationScopes);
        dispatch.post(this::clearRideMapState);
        dispatch.post(this::publishDeviceInfo);
        notifications = new ExtensionNotifications(context, catalog::find,
                entry -> hasOperationAccess(entry, Wire.PERMISSION_REMINDERS));
        operations = new ExtensionOperations(context, main, this::operationAuthorized,
                () -> operationUi, () -> rideState, () -> httpRelay, notifications);
        mapLayers = new ExtensionMapLayers(context, main, catalog,
                entry -> operationAuthorized(entry, Wire.PERMISSION_MAP), () -> operationUi);
        fitWriters = new ExtensionFitWriters(context, main, catalog,
                entry -> operationAuthorized(entry, Wire.PERMISSION_FIT),
                () -> operationUi == null ? 0 : activeFitRide, operations);
        extensionDevices = context.getResources().getBoolean(R.bool.xcadey_host_extension_sensors_enabled)
                ? new ExtensionDeviceRuntime(context, main, catalog,
                        entry -> operationAuthorized(entry, Wire.PERMISSION_EXTENSION_SENSORS))
                : null;
        bonusActions = new BonusActions(context, main, catalog,
                entry -> hasOperationAccess(entry, Wire.PERMISSION_BONUS_ACTIONS),
                () -> rideState != RideState.IDLE);
        BroadcastReceiver cleanup = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ignored, Intent intent) {
                if (intent.getData() == null) return;
                String packageName = intent.getData().getSchemeSpecificPart();
                if (Intent.ACTION_PACKAGE_REPLACED.equals(intent.getAction())) {
                    findInstalled(packageName);
                } else if (!intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) {
                    revoke(packageName);
                }
            }
        };
        IntentFilter filter = new IntentFilter(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
        filter.addDataScheme("package");
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(cleanup, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            context.registerReceiver(cleanup, filter);
        }
        if (!grants.getAll().isEmpty()) main.post(this::installed);
    }

    /** Routes extension device updates to the sensor UI on the host main thread. */
    public void observeExtensionDevices(Consumer<Map<String, Object>> listener) {
        if (extensionDevices == null) return;
        if (listener == null) extensionDevices.detach();
        else extensionDevices.listen(listener);
    }

    public boolean supportsExtensionSensors() { return extensionDevices != null; }

    public void resumeExtensionDevices() {
        if (extensionDevices != null) extensionDevices.resume();
    }

    public void scanExtensionDevices(Consumer<List<Map<String, Object>>> callback) {
        if (extensionDevices == null) callback.accept(Collections.emptyList());
        else extensionDevices.scan(callback);
    }

    public void stopExtensionDeviceScan() {
        if (extensionDevices != null) extensionDevices.finishScan();
    }

    public boolean connectExtensionDevice(String id) { return connectExtensionDevice(id, null); }

    public boolean connectExtensionDevice(String id, String role) {
        return extensionDevices != null && extensionDevices.connect(id, role);
    }

    public void disconnectExtensionDevice() { disconnectExtensionDevice(null); }

    public void disconnectExtensionDevice(String id) { disconnectExtensionDevice(id, null); }

    public void disconnectExtensionDevice(String id, String role) {
        if (extensionDevices != null) extensionDevices.forget(id, role);
    }

    public void observeBonusActions(Runnable changed) { bonusActions.changed = changed; }

    public List<Map<String, Object>> describeBonusActions(String packageName, boolean selectedOnly) {
        return bonusActions.describe(packageName, selectedOnly);
    }

    public boolean selectBonusAction(String key, boolean selected) { return bonusActions.select(key, selected); }

    public void runBonusAction(String key, Consumer<Status> result) { bonusActions.run(key, result); }

    /** Called after the rider presses the action button of a still-present extension marker. */
    public void runMapPoiAction(String packageName, String poiId, String actionId, Consumer<Status> result) {
        if (poiId == null || !poiId.matches("[A-Za-z0-9_.-]{1,64}")
                || actionId == null || !actionId.matches("[A-Za-z0-9_.-]{1,64}")) {
            result.accept(Status.INVALID_REQUEST);
            return;
        }
        ExtensionCatalog.Entry entry = catalog.find(packageName);
        if (entry == null || !hasOperationAccess(entry, Wire.PERMISSION_MAP)) {
            result.accept(Status.DENIED);
            return;
        }
        bonusActions.runMapPoi(entry, poiId, actionId,
                current -> hasOperationAccess(current, Wire.PERMISSION_MAP), result);
    }

    public void registerRadioPlatform(ExtensionRadioPlatform platform) { radios.attach(platform); }

    public void unregisterRadioPlatform(ExtensionRadioPlatform platform) { radios.detach(platform); }

    /** Routes callers to the host's own extension management screen. */
    public static Intent managementIntent(Context context) {
        return new Intent(context, ExtensionManagerActivity.class);
    }

    void openNotification(Activity activity, Uri data) {
        notifications.open(activity, data);
    }

    public List<Map<String, Object>> extensionNotificationCards() { return notifications.cards(); }

    public boolean openExtensionNotification(Activity activity, String packageName, String id,
            String token, boolean button) {
        return notifications.openCard(activity, packageName, id, token, button);
    }

    public void observeExtensionNotifications(Runnable observer) { notifications.observe(observer); }

    /** Lists currently authorized fields. Call from the host main thread. */
    public List<Map<String, Object>> describeFields() {
        return fields.describe();
    }

    /** Lists static page geometry without binding to an extension or granting it ride data. */
    public List<Map<String, Object>> describeRideLayouts() {
        List<Map<String, Object>> layouts = new ArrayList<>();
        for (ExtensionCatalog.Entry entry : catalog.installed()) {
            for (RideLayoutSpec layout : entry.rideLayouts.values()) {
                Map<String, Object> description = layout.describe(entry.label);
                if (description != null) layouts.add(description);
            }
        }
        return layouts;
    }

    /** Samples the visible fields. Call from the host main thread. */
    public void measureFields(Map<String, String> placements, Bundle metrics,
            Consumer<Map<String, Object>> done) {
        fields.measure(placements, metrics, done);
    }

    public void clearFields() {
        fields.clear();
    }

    public Runnable observeFieldGraphic(String id, Consumer<RemoteViews> observer) {
        return fields.observe(id, observer);
    }

    public void resizeFieldGraphic(String id, int width, int height) {
        resizeFieldGraphic(id, width, height, 0, 0);
    }

    public void resizeFieldGraphic(String id, int width, int height, int columns, int rows) {
        fields.resize(id, width, height, columns, rows);
    }

    public GraphicPreview previewField(String id, Consumer<RemoteViews> observer) {
        return new GraphicPreview(id, observer);
    }

    /** An editor-only graphic session. The extension receives an empty metric snapshot. */
    public final class GraphicPreview {
        private final String id;
        private final FieldRuntime preview = new FieldRuntime(context, main, catalog,
                ExtensionRuntime.this::isEnabled, FieldRuntime.Purpose.PREVIEW);
        private final Runnable stop;
        private Runnable retry;
        private int generation;

        private GraphicPreview(String id, Consumer<RemoteViews> observer) {
            this.id = id;
            stop = preview.observe(id, observer);
        }

        public void resize(int width, int height) {
            resize(width, height, 0, 0);
        }

        public void resize(int width, int height, int columns, int rows) {
            if (retry != null) main.removeCallbacks(retry);
            preview.resize(id, width, height, columns, rows);
            measure(++generation, 12);
        }

        private void measure(int requested, int attempts) {
            preview.measure(Collections.singletonMap(id, id), Bundle.EMPTY, values -> {
                if (requested != generation || attempts == 0 || !"searching".equals(values.get(id))) return;
                retry = () -> measure(requested, attempts - 1);
                main.postDelayed(retry, 250);
            });
        }

        public void dispose() {
            generation++;
            if (retry != null) main.removeCallbacks(retry);
            stop.run();
            preview.clear();
        }
    }

    /** Reports a state change from the ride engine. Repeated values are coalesced. */
    public void publishRideState(RideState next) {
        Objects.requireNonNull(next);
        dispatch.post(() -> {
            if (rideState == next) return;
            boolean wasIdle = rideState == RideState.IDLE;
            rideState = next;
            if (wasIdle || next == RideState.IDLE) {
                activeFitRide = next == RideState.IDLE ? 0 : ++lastFitRide;
                main.post(() -> {
                    fieldStreams.changed(null);
                    namedFieldStreams.changed();
                    if (next == RideState.IDLE) mapLayers.setVisible(false);
                    else operations.cancelCourseImports();
                    fitWriters.refresh();
                });
            }
            if (next == RideState.IDLE) {
                liveRide.idle();
                clearRideMapState();
            }
            List<IRideStateListener> revoked = new ArrayList<>();
            int count = subscribers.beginBroadcast();
            try {
                for (int index = 0; index < count; index++) {
                    IRideStateListener callback = subscribers.getBroadcastItem(index);
                    ExtensionCatalog.Entry identity =
                            (ExtensionCatalog.Entry) subscribers.getBroadcastCookie(index);
                    ExtensionCatalog.Entry present = catalog.find(identity.packageName());
                    if (present == null || present.uid != identity.uid
                            || !present.grantKey().equals(identity.grantKey()) || !isEnabled(present)) {
                        revoked.add(callback);
                        respond(callback, Wire.NOT_ENABLED);
                        continue;
                    }
                    try {
                        callback.onRideState(next.wireValue());
                    } catch (RemoteException gone) {
                        revoked.add(callback);
                    }
                }
            } finally {
                subscribers.finishBroadcast();
            }
            for (IRideStateListener callback : revoked) {
                subscribers.unregister(callback);
                endClientSession(callback);
            }
        });
    }

    private void clearRideMapState() {
        configuration.clear(Scope.MAP_ZOOM);
        configuration.publish(Scope.RIDING_LOCATION, "{}");
        configuration.publish(Scope.RIDE_NAVIGATION, "{}");
        configuration.publishRoute("{}", null);
    }

    ExtensionCatalog.Entry findInstalled(String packageName) {
        ExtensionCatalog.Entry entry = catalog.find(packageName);
        if (entry != null) clearUndeclaredGrants(entry);
        return entry;
    }

    List<ExtensionCatalog.Entry> installed() {
        List<ExtensionCatalog.Entry> entries = catalog.installed();
        entries.forEach(this::clearUndeclaredGrants);
        return entries;
    }

    void clearUndeclaredGrants(ExtensionCatalog.Entry entry) {
        if (!entry.declaresPermissions()) return;
        String packageName = entry.packageName();
        // Clear the stored grants as well as denying access. Re-declaring a removed
        // permission must go through rider consent again.
        for (Permission permission : Permission.values()) {
            if (entry.requests(permission)) continue;
            boolean stored;
            if (permission == Permission.LIVE_RIDE) {
                stored = dataGrants.contains(packageName);
            } else if (permission.scope != null) {
                stored = configurationGrants.contains(configurationKey(packageName, permission.scope));
            } else {
                stored = operationGrants.contains(operationKey(packageName, permission.operation));
            }
            if (stored) permission.setGranted(this, entry, false);
        }
    }

    boolean isEnabled(ExtensionCatalog.Entry entry) {
        return entry.grantKey().equals(grants.getString(entry.packageName(), null));
    }

    boolean isLiveRideEnabled(ExtensionCatalog.Entry entry) {
        return entry.requests(Permission.LIVE_RIDE) && isEnabled(entry)
                && entry.grantKey().equals(dataGrants.getString(entry.packageName(), null));
    }

    void setLiveRideEnabled(ExtensionCatalog.Entry entry, boolean enabled) {
        if (enabled && (!isEnabled(entry) || !entry.requests(Permission.LIVE_RIDE))) return;
        SharedPreferences.Editor editor = dataGrants.edit();
        if (enabled) editor.putString(entry.packageName(), entry.grantKey());
        else editor.remove(entry.packageName());
        editor.apply();
        dispatch.post(() -> liveRide.onGrantChanged(entry.packageName()));
    }

    /** Reports an app-owned snapshot or lap. Stale values are cleared when a ride ends. */
    public void publishLiveRideEvent(int kind, Bundle payload) {
        Bundle snapshot = new Bundle(payload);
        dispatch.post(() -> {
            if (rideState == RideState.IDLE) return;
            liveRide.publish(kind, snapshot);
            if (kind == Wire.RIDE_METRICS) main.post(() -> fieldStreams.sample(snapshot));
        });
    }

    void subscribeFieldStream(int uid, String packageName, IRideStateListener session, String fieldKey,
            IFieldStreamListener listener) {
        if (listener == null) return;
        if (session == null || !ownsEnabledPackage(uid, packageName)) {
            FieldStreams.report(listener, Wire.FIELD_STREAM_DENIED);
            return;
        }
        dispatch.post(() -> {
            ExtensionCatalog.Entry identity = subscriber(uid, session);
            if (identity == null || !packageName.equals(identity.packageName())) {
                FieldStreams.report(listener, Wire.FIELD_STREAM_DENIED);
                return;
            }
            main.post(() -> fieldStreams.subscribe(identity, session.asBinder(), fieldKey, listener));
        });
    }

    void unsubscribeFieldStream(int uid, IFieldStreamListener listener) {
        if (listener != null) dispatch.post(() -> main.post(() -> fieldStreams.unsubscribe(uid, listener)));
    }

    void acknowledgeFieldStream(int uid, long sequence, IFieldStreamListener listener) {
        if (listener != null && sequence > 0) {
            dispatch.post(() -> main.post(() -> fieldStreams.acknowledge(uid, listener, sequence)));
        }
    }

    void subscribeFieldValues(int uid, String packageName, IRideStateListener session, String streamKey,
            IFieldValuesListener listener) {
        if (listener == null) return;
        if (session == null || !ownsEnabledPackage(uid, packageName)) {
            NamedFieldStreams.report(listener, Wire.FIELD_STREAM_DENIED);
            return;
        }
        dispatch.post(() -> {
            ExtensionCatalog.Entry identity = subscriber(uid, session);
            if (identity == null || !packageName.equals(identity.packageName())) {
                NamedFieldStreams.report(listener, Wire.FIELD_STREAM_DENIED);
                return;
            }
            main.post(() -> namedFieldStreams.subscribe(identity, session.asBinder(), streamKey, listener));
        });
    }

    void unsubscribeFieldValues(int uid, IFieldValuesListener listener) {
        if (listener != null) dispatch.post(() -> main.post(() -> namedFieldStreams.unsubscribe(uid, listener)));
    }

    void acknowledgeFieldValues(int uid, long sequence, IFieldValuesListener listener) {
        if (listener != null && sequence > 0) {
            dispatch.post(() -> main.post(() -> namedFieldStreams.acknowledge(uid, listener, sequence)));
        }
    }

    void subscribeLiveRide(int uid, String packageName, int events, ILiveRideListener listener) {
        subscribeLiveRide(uid, packageName, events, null, listener);
    }

    void subscribeRideMetric(int uid, String packageName, String metricId, ILiveRideListener listener) {
        if (listener == null) return;
        if (metricId == null) {
            LiveRideEvents.metricUnavailable(listener);
            return;
        }
        subscribeLiveRide(uid, packageName, Wire.RIDE_METRICS, metricId, listener);
    }

    private void subscribeLiveRide(int uid, String packageName, int events, String metricId,
            ILiveRideListener listener) {
        if (listener == null) return;
        if (!ownsEnabledPackage(uid, packageName)) {
            LiveRideEvents.deny(listener);
            return;
        }
        dispatch.post(() -> {
            ExtensionCatalog.Entry entry = catalog.find(packageName);
            if (entry == null || entry.uid != uid || !isEnabled(entry)) LiveRideEvents.deny(listener);
            else if (metricId == null) liveRide.subscribe(entry, events, listener);
            else liveRide.subscribeMetric(entry, metricId, listener);
        });
    }

    void unsubscribeLiveRide(int uid, ILiveRideListener listener) {
        if (listener != null) dispatch.post(() -> liveRide.unsubscribe(uid, listener));
    }

    void acknowledgeMetrics(int uid, long sequence, ILiveRideListener listener) {
        if (sequence > 0 && listener != null) dispatch.post(() -> liveRide.acknowledge(uid, sequence, listener));
    }

    private String configurationKey(String packageName, Scope scope) {
        return packageName + "/" + (scope == Scope.RIDE_ROUTE ? Scope.RIDE_NAVIGATION : scope).wireValue();
    }

    boolean hasConfigurationAccess(ExtensionCatalog.Entry entry, Scope scope) {
        return entry.requests(Permission.forScope(scope)) && isEnabled(entry)
                && entry.grantKey().equals(configurationGrants.getString(
                        configurationKey(entry.packageName(), scope), null));
    }

    private int configurationScopes(ExtensionCatalog.Entry identity) {
        ExtensionCatalog.Entry current = catalog.find(identity.packageName());
        if (current == null || current.uid != identity.uid
                || !current.grantKey().equals(identity.grantKey())) return 0;
        int scopes = 0;
        for (Scope scope : Scope.values()) {
            if (hasConfigurationAccess(current, scope)) scopes |= scope.wireValue();
        }
        return scopes;
    }

    void setConfigurationAccess(ExtensionCatalog.Entry entry, Scope scope, boolean enabled) {
        if (enabled && (!isEnabled(entry) || !entry.requests(Permission.forScope(scope)))) return;
        String key = configurationKey(entry.packageName(), scope);
        SharedPreferences.Editor editor = configurationGrants.edit();
        if (enabled) editor.putString(key, entry.grantKey());
        else editor.remove(key);
        editor.apply();
        dispatch.post(() -> {
            if (enabled && scope == Scope.DEVICE_SERIAL && hasConfigurationAccess(entry, scope)) {
                publishDeviceSerial();
            }
            configuration.onGrantChanged(entry.packageName());
        });
    }

    private void publishDeviceInfo() {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("model", Build.MODEL);
        values.put("product", Build.PRODUCT);
        values.put("manufacturer", Build.MANUFACTURER);
        values.put("firmwareBuild", Build.DISPLAY);
        values.put("androidVersion", Build.VERSION.RELEASE);
        values.put("androidApiLevel", Build.VERSION.SDK_INT);
        try {
            PackageInfo app = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            values.put("hostVersionName", app.versionName);
            values.put("hostVersionCode", Build.VERSION.SDK_INT >= 28 ? app.getLongVersionCode() : app.versionCode);
        } catch (PackageManager.NameNotFoundException unused) {
            // A host package that cannot be resolved still has Android model information.
        }
        configuration.publish(Scope.DEVICE_INFO, new JSONObject(values).toString());
    }

    private void publishDeviceSerial() {
        if (serialPublished) return;
        serialPublished = true;
        Object result = JSONObject.NULL;
        try {
            String serial = Build.getSerial();
            if (serial != null && !serial.trim().isEmpty() && !Build.UNKNOWN.equalsIgnoreCase(serial)) {
                result = serial;
            }
        } catch (SecurityException unavailable) {
            // Some Android devices restrict the hardware serial even to the host.
        }
        configuration.publish(Scope.DEVICE_SERIAL, new JSONObject(
                Collections.singletonMap("serial", result)).toString());
    }

    /** Publishes a host-owned read-only snapshot, including when no ride is active. */
    public void publishConfiguration(Scope scope, String json) {
        if (json == null) return;
        if (json.length() > 32_000 && scope != Scope.ACTIVE_RIDE_PROFILE) return;
        String snapshot = json.length() > 32_000 ? "{}" : json;
        dispatch.post(() -> configuration.publish(scope, snapshot));
    }

    public void publishMapZoom(Integer zoom) {
        dispatch.post(() -> {
            if (zoom == null || rideState == RideState.IDLE) {
                configuration.clear(Scope.MAP_ZOOM);
            } else if (zoom >= 0 && zoom <= 30) {
                configuration.publish(Scope.MAP_ZOOM, new JSONObject(
                        Collections.singletonMap("zoomLevel", zoom)).toString());
            }
        });
    }

    /** Reports a route and a separate view that can include paths derived from the rider's location. */
    public void publishRideRoute(String basic, String withLocation) {
        boolean valid = basic != null && basic.length() <= 32_000;
        String route = valid ? basic : "{}";
        String detailed = valid && withLocation != null && withLocation.length() <= 32_000 ? withLocation : null;
        dispatch.post(() -> configuration.publishRoute(route, detailed));
    }

    void subscribeConfiguration(int uid, String packageName, int scopes, IConfigurationListener listener) {
        if (listener == null) return;
        if (!ownsEnabledPackage(uid, packageName)) {
            ConfigurationEvents.deny(listener, scopes);
            return;
        }
        dispatch.post(() -> {
            ExtensionCatalog.Entry entry = catalog.find(packageName);
            if (entry == null || entry.uid != uid || !isEnabled(entry)) {
                ConfigurationEvents.deny(listener, scopes);
            } else {
                if ((scopes & Wire.DEVICE_SERIAL) != 0 && hasConfigurationAccess(entry, Scope.DEVICE_SERIAL)) {
                    publishDeviceSerial();
                }
                configuration.subscribe(entry, scopes, listener);
            }
        });
    }

    void unsubscribeConfiguration(int uid, IConfigurationListener listener) {
        if (listener != null) dispatch.post(() -> configuration.unsubscribe(uid, listener));
    }

    public void registerOperationUi(ExtensionOperationUi ui) {
        if (operationUi != ui) {
            mapLayers.setVisible(false);
            fitWriters.close();
        }
        operationUi = ui;
        fitWriters.refresh();
    }

    public void unregisterOperationUi(ExtensionOperationUi ui) {
        if (operationUi != ui) return;
        mapLayers.setVisible(false);
        fitWriters.close();
        publishMapZoom(null);
        operations.cancelCourseImports();
        operationUi = null;
    }

    public void setRideMapLayerVisible(ExtensionOperationUi ui, boolean visible) {
        dispatch.post(() -> main.post(() -> {
            if (operationUi == ui) mapLayers.setVisible(visible && rideState != RideState.IDLE);
        }));
    }

    /** Call on the host UI thread after loading the rider's audio preference. */
    public void updateAudioAlertPreference(boolean enabled) {
        audioAlertsEnabled = enabled;
        publishAudioAlertSettings();
    }

    /** Call on the host UI thread when Bluetooth audio changes. */
    public void updateAudioHeadset(boolean connected) {
        audioHeadsetConnected = connected;
        publishAudioAlertSettings();
    }

    private void publishAudioAlertSettings() {
        if (audioAlertsEnabled == null) return;
        operations.setBeepAllowed(audioAlertsEnabled && !audioHeadsetConnected);
        Map<String, Boolean> settings = new LinkedHashMap<>();
        settings.put("enabled", audioAlertsEnabled);
        settings.put("headsetConnected", audioHeadsetConnected);
        publishConfiguration(Scope.AUDIO_ALERT_SETTINGS, new JSONObject(settings).toString());
    }

    /** The extension wallpaper path can be read only by the host UI. Call on its main thread. */
    public String launcherBackgroundPath() {
        String owner = operations.background.owner();
        if (owner == null) return null;
        ExtensionCatalog.Entry installed = catalog.find(owner);
        if (installed == null || !installed.grantKey().equals(operations.background.identity())
                || !hasOperationAccess(installed, Wire.PERMISSION_WALLPAPER)) {
            operations.background.clear(owner);
            return null;
        }
        return operations.background.path();
    }

    /**
     * Overlay files installed by extensions that still hold the offline overlay grant, for the ride and course maps. Each
     * item has owner, id, label, mapPath (Mapsforge map), themePath (its render theme) and updatedMillis. Draw
     * each above the base map in its own transparent layer. Call from the host main thread.
     */
    public List<Map<String, Object>> mapOverlayFiles() {
        return operations.mapFiles.describe(owner -> {
            ExtensionCatalog.Entry entry = catalog.find(owner);
            return entry != null && hasOperationAccess(entry, Wire.PERMISSION_OFFLINE_OVERLAYS);
        });
    }

    /** Runs on the main thread whenever an extension adds, replaces or removes an overlay file. */
    public void observeMapOverlayFiles(Runnable observer) { operations.mapFiles.observe(observer); }

    public void removeMapOverlayFilesObserver(Runnable observer) { operations.mapFiles.unobserve(observer); }

    public void observeLauncherBackground(Consumer<String> observer) {
        operations.background.register(observer);
    }

    public void removeLauncherBackgroundObserver(Consumer<String> observer) {
        operations.background.unregister(observer);
    }

    /** Lets the rider's wallpaper choice take precedence over the extension image. */
    public boolean clearLauncherBackground() {
        return operations.clearWallpaperForRider();
    }

    public void registerHttpRelay(ExtensionHttpRelay relay) {
        httpRelay = relay;
    }

    public void unregisterHttpRelay(ExtensionHttpRelay relay) {
        if (httpRelay == relay) httpRelay = null;
    }

    private String operationKey(String packageName, int permission) {
        return packageName + "/" + permission;
    }

    boolean supportsOperationPermission(int permission) {
        ExtensionOperationUi bridge = operationUi;
        if (permission == Wire.PERMISSION_OFFLINE_OVERLAYS) return bridge != null && bridge.supportsOfflineOverlays();
        if (permission == Wire.PERMISSION_IMPORT_COURSE) return bridge != null && bridge.supportsCourseImport();
        return permission != Wire.PERMISSION_EXTENSION_SENSORS || supportsExtensionSensors();
    }

    boolean hasOperationAccess(ExtensionCatalog.Entry entry, int permission) {
        return entry.requests(Permission.forOperation(permission))
                && supportsOperationPermission(permission) && isEnabled(entry)
                && operationGrantValue(entry, permission).equals(operationGrants.getString(
                operationKey(entry.packageName(), permission), null));
    }

    private String operationGrantValue(ExtensionCatalog.Entry entry, int permission) {
        if (permission == Wire.PERMISSION_PUBLISH_FIELD_STREAMS) {
            return entry.grantKey() + "|" + String.join(",", entry.sharedFields);
        }
        if (permission == Wire.PERMISSION_PUBLISH_NAMED_FIELDS) return entry.namedFieldsGrantKey();
        return entry.grantKey();
    }

    private boolean operationAuthorized(ExtensionCatalog.Entry identity, int permission) {
        ExtensionCatalog.Entry current = catalog.find(identity.packageName());
        return current != null && current.uid == identity.uid
                && current.grantKey().equals(identity.grantKey()) && hasOperationAccess(current, permission);
    }

    void setOperationAccess(ExtensionCatalog.Entry entry, int permission, boolean enabled) {
        if (enabled && (!supportsOperationPermission(permission) || !isEnabled(entry)
                || !entry.requests(Permission.forOperation(permission)))) return;
        String key = operationKey(entry.packageName(), permission);
        SharedPreferences.Editor editor = operationGrants.edit();
        if (enabled) editor.putString(key, operationGrantValue(entry, permission));
        else editor.remove(key);
        editor.apply();
        main.post(() -> {
            operations.onGrantChanged(entry.packageName(), !enabled && permission == Wire.PERMISSION_REMINDERS);
            if (permission == Wire.PERMISSION_BONUS_ACTIONS) bonusActions.grantChanged(entry.packageName(), false);
            if (permission == Wire.PERMISSION_MAP) {
                if (enabled) mapLayers.refresh();
                else mapLayers.remove(entry.packageName());
            }
            if (permission == Wire.PERMISSION_FIT) {
                if (enabled) fitWriters.refresh();
                else fitWriters.remove(entry.packageName());
            }
            if (!enabled && permission == Wire.PERMISSION_MAP && operationUi != null) {
                operationUi.clearMapOverlays(entry.packageName());
            }
            if (!enabled && permission == Wire.PERMISSION_MAP) {
                bonusActions.cancelRevoked(entry.packageName());
            }
            if (!enabled && permission == Wire.PERMISSION_OFFLINE_OVERLAYS) {
                operations.mapFiles.clear(entry.packageName());
            }
            if (!enabled && permission == Wire.PERMISSION_EXTENSION_SENSORS && extensionDevices != null) {
                extensionDevices.revoke(entry.packageName());
            }
            if (!enabled && permission == Wire.PERMISSION_RADIOS) radios.revoke(entry.packageName());
            if (!enabled && permission == Wire.PERMISSION_WALLPAPER) {
                operations.background.clear(entry.packageName());
            }
            if (permission == Wire.PERMISSION_PUBLISH_FIELD_STREAMS
                    || permission == Wire.PERMISSION_READ_FIELD_STREAMS) {
                fieldStreams.changed(!enabled && permission == Wire.PERMISSION_PUBLISH_FIELD_STREAMS
                        ? entry.packageName() : null);
            }
            if (permission == Wire.PERMISSION_PUBLISH_NAMED_FIELDS || permission == Wire.PERMISSION_READ_NAMED_FIELDS) {
                namedFieldStreams.changed();
            }
        });
    }

    private void queryPermissionStates(int uid, String packageName, IOperationResult result) {
        if (!ownsPackage(uid, packageName)) {
            ExtensionOperations.respond(result, Status.DENIED, null);
            return;
        }
        main.post(() -> {
            ExtensionCatalog.Entry entry = findInstalled(packageName);
            if (entry == null || entry.uid != uid) {
                ExtensionOperations.respond(result, Status.DENIED, null);
            } else {
                ExtensionOperations.respond(result, Status.OK, ExtensionManagement.permissionStates(this, entry));
            }
        });
    }

    void performOperation(int uid, String packageName, int operation, Bundle payload, IOperationResult result) {
        if (result == null) {
            ExtensionMapFiles.closeUnclaimed(operation, payload);
            return;
        }
        if (operation == Wire.GET_PERMISSION_STATES) {
            queryPermissionStates(uid, packageName, result);
            return;
        }
        if (!ownsEnabledPackage(uid, packageName)) {
            ExtensionOperations.respond(result, Status.DENIED, null);
            ExtensionMapFiles.closeUnclaimed(operation, payload);
            return;
        }
        main.post(() -> {
            ExtensionCatalog.Entry entry = catalog.find(packageName);
            try {
                if (entry == null || entry.uid != uid || !isEnabled(entry)) {
                    ExtensionOperations.respond(result, Status.DENIED, null);
                } else if (Wire.isMapFileAction(operation)
                        && !supportsOperationPermission(ExtensionOperations.permission(operation))) {
                    ExtensionOperations.respond(result, Status.UNAVAILABLE, null);
                } else {
                    operations.perform(entry, operation, payload == null ? Bundle.EMPTY : payload, result);
                }
            } finally {
                ExtensionMapFiles.closeUnclaimed(operation, payload);
            }
        });
    }

    void cancelOperation(int uid, IOperationResult result) {
        if (result == null) return;
        main.post(() -> operations.cancel(uid, result));
        dispatch.post(() -> main.post(() -> radios.cancel(uid, result)));
    }

    void changeRadio(int uid, String packageName, IRideStateListener session, int radio,
            String id, boolean acquire, IOperationResult result) {
        if (result == null) return;
        if (session == null || !ownsEnabledPackage(uid, packageName)) {
            ExtensionOperations.respond(result, Status.DENIED, null);
            return;
        }
        dispatch.post(() -> {
            ExtensionCatalog.Entry identity = subscriber(uid, session);
            main.post(() -> {
                if (identity == null || !packageName.equals(identity.packageName())
                        || !session.asBinder().isBinderAlive()
                        || !operationAuthorized(identity, Wire.PERMISSION_RADIOS)) {
                    ExtensionOperations.respond(result, Status.DENIED, null);
                    return;
                }
                radios.change(identity, session.asBinder(), radio, id, acquire, result);
            });
        });
    }

    void requestEnable(ExtensionCatalog.Entry entry, Consumer<Boolean> result) {
        new Probe(entry, result).start();
    }

    void revoke(String packageName) {
        grants.edit().remove(packageName).apply();
        dataGrants.edit().remove(packageName).apply();
        SharedPreferences.Editor editor = configurationGrants.edit();
        for (Scope scope : Scope.values()) editor.remove(configurationKey(packageName, scope));
        editor.apply();
        operationGrants.edit()
                .remove(operationKey(packageName, Wire.PERMISSION_RIDE_CONTROL))
                .remove(operationKey(packageName, Wire.PERMISSION_REMINDERS))
                .remove(operationKey(packageName, Wire.PERMISSION_NETWORK))
                .remove(operationKey(packageName, Wire.PERMISSION_MAP))
                .remove(operationKey(packageName, Wire.PERMISSION_OFFLINE_OVERLAYS))
                .remove(operationKey(packageName, Wire.PERMISSION_IMPORT_COURSE))
                .remove(operationKey(packageName, Wire.PERMISSION_EXTENSION_SENSORS))
                .remove(operationKey(packageName, Wire.PERMISSION_RADIOS))
                .remove(operationKey(packageName, Wire.PERMISSION_FIT))
                .remove(operationKey(packageName, Wire.PERMISSION_WALLPAPER))
                .remove(operationKey(packageName, Wire.PERMISSION_BONUS_ACTIONS))
                .remove(operationKey(packageName, Wire.PERMISSION_PUBLISH_FIELD_STREAMS))
                .remove(operationKey(packageName, Wire.PERMISSION_READ_FIELD_STREAMS))
                .remove(operationKey(packageName, Wire.PERMISSION_PUBLISH_NAMED_FIELDS))
                .remove(operationKey(packageName, Wire.PERMISSION_READ_NAMED_FIELDS))
                .remove(operationKey(packageName, Wire.PERMISSION_RIDE_UI)).apply();
        main.post(() -> {
            operations.onGrantChanged(packageName, true);
            mapLayers.remove(packageName);
            fitWriters.remove(packageName);
            bonusActions.grantChanged(packageName, true);
            if (operationUi != null) operationUi.clearMapOverlays(packageName);
            operations.background.clear(packageName);
            operations.mapFiles.clear(packageName);
            if (extensionDevices != null) extensionDevices.revoke(packageName);
            radios.revoke(packageName);
            fields.revoke(packageName);
            fieldStreams.changed(packageName);
            namedFieldStreams.changed();
        });
        dispatch.post(() -> {
            liveRide.removePackage(packageName);
            configuration.removePackage(packageName);
            endSubscriptions(packageName);
        });
    }

    private void endSubscriptions(String packageName) {
        List<IRideStateListener> revoked = new ArrayList<>();
        int count = subscribers.beginBroadcast();
        try {
            for (int index = 0; index < count; index++) {
                ExtensionCatalog.Entry identity =
                        (ExtensionCatalog.Entry) subscribers.getBroadcastCookie(index);
                if (identity.packageName().equals(packageName)) {
                    revoked.add(subscribers.getBroadcastItem(index));
                }
            }
        } finally {
            subscribers.finishBroadcast();
        }
        for (IRideStateListener callback : revoked) {
            subscribers.unregister(callback);
            endClientSession(callback);
            respond(callback, Wire.NOT_ENABLED);
        }
    }

    void subscribe(int uid, String packageName, int major, int minor, IRideStateListener listener) {
        if (listener == null) return;
        if (!ownsEnabledPackage(uid, packageName)) {
            respond(listener, Wire.NOT_ENABLED);
            return;
        }
        dispatch.post(() -> {
            ExtensionCatalog.Entry entry = catalog.find(packageName);
            if (entry == null || entry.uid != uid || !isEnabled(entry)) {
                respond(listener, Wire.NOT_ENABLED);
                return;
            }
            if (major != Wire.PROTOCOL_MAJOR || minor < 0) {
                respond(listener, Wire.INCOMPATIBLE);
                return;
            }
            int matches = 0;
            int count = subscribers.beginBroadcast();
            try {
                for (int index = 0; index < count; index++) {
                    ExtensionCatalog.Entry active =
                            (ExtensionCatalog.Entry) subscribers.getBroadcastCookie(index);
                    if (subscribers.getBroadcastItem(index).asBinder().equals(listener.asBinder())) {
                        if (active.uid == uid) sendInitial(listener);
                        return;
                    }
                    if (active.uid == uid) matches++;
                }
            } finally {
                subscribers.finishBroadcast();
            }
            if (count >= MAX_SUBSCRIPTIONS || matches >= MAX_SUBSCRIPTIONS_PER_EXTENSION) {
                respond(listener, Wire.BUSY);
            } else if (subscribers.register(listener, entry)) {
                sendInitial(listener);
            }
        });
    }

    private boolean ownsEnabledPackage(int uid, String packageName) {
        return packageName != null && grants.contains(packageName) && ownsPackage(uid, packageName);
    }

    private boolean ownsPackage(int uid, String packageName) {
        if (packageName == null) return false;
        String[] owners = context.getPackageManager().getPackagesForUid(uid);
        return owners != null && owners.length == 1 && packageName.equals(owners[0]);
    }

    private void sendInitial(IRideStateListener listener) {
        try {
            listener.onStatus(Wire.READY, Wire.PROTOCOL_MAJOR, Wire.PROTOCOL_MINOR);
            listener.onRideState(rideState.wireValue());
        } catch (RemoteException gone) {
            subscribers.unregister(listener);
            endClientSession(listener);
        }
    }

    void unsubscribe(int uid, IRideStateListener listener) {
        if (listener == null) return;
        dispatch.post(() -> {
            if (subscriber(uid, listener) != null) {
                subscribers.unregister(listener);
                endClientSession(listener);
            }
        });
    }

    private ExtensionCatalog.Entry subscriber(int uid, IRideStateListener listener) {
        int count = subscribers.beginBroadcast();
        try {
            for (int index = 0; index < count; index++) {
                ExtensionCatalog.Entry entry = (ExtensionCatalog.Entry) subscribers.getBroadcastCookie(index);
                if (entry.uid == uid && subscribers.getBroadcastItem(index).asBinder().equals(listener.asBinder())) {
                    return entry;
                }
            }
            return null;
        } finally {
            subscribers.finishBroadcast();
        }
    }

    private void endClientSession(IRideStateListener listener) {
        main.post(() -> {
            radios.endSession(listener.asBinder());
            fieldStreams.endSession(listener.asBinder());
            namedFieldStreams.endSession(listener.asBinder());
        });
    }

    private static void respond(IRideStateListener listener, int status) {
        try {
            listener.onStatus(status, Wire.PROTOCOL_MAJOR, Wire.PROTOCOL_MINOR);
        } catch (RemoteException gone) {
            // The callback process has exited.
        }
    }

    private final class Probe implements ServiceConnection {
        private final ExtensionCatalog.Entry expected;
        private final Consumer<Boolean> result;
        private final Runnable timeout = () -> finish(false);
        private boolean bound;
        private boolean finished;

        Probe(ExtensionCatalog.Entry expected, Consumer<Boolean> result) {
            this.expected = expected;
            this.result = result;
        }

        void start() {
            Intent intent = new Intent(Wire.EXTENSION_ACTION).setComponent(expected.component);
            try {
                bound = context.bindService(intent, this, Context.BIND_AUTO_CREATE);
            } catch (SecurityException denied) {
                finish(false);
                return;
            }
            if (bound) {
                main.postDelayed(timeout, 3_000);
            } else {
                context.unbindService(this);
                finish(false);
            }
        }

        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            if (finished) return;
            try {
                IXcadeyExtension.Stub.asInterface(binder).describe(new IExtensionProbe.Stub() {
                    @Override
                    public void onDescriptor(String id, int major, int minor) {
                        int uid = Binder.getCallingUid();
                        main.post(() -> finish(uid == expected.uid && expected.id.equals(id)
                                && major == Wire.PROTOCOL_MAJOR
                                && minor >= (expected.fields.isEmpty() ? 0 : 1)));
                    }
                });
            } catch (RemoteException unavailable) {
                finish(false);
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            finish(false);
        }

        @Override
        public void onBindingDied(ComponentName name) {
            finish(false);
        }

        @Override
        public void onNullBinding(ComponentName name) {
            finish(false);
        }

        private void finish(boolean compatible) {
            if (finished) return;
            finished = true;
            main.removeCallbacks(timeout);
            if (bound) context.unbindService(this);
            ExtensionCatalog.Entry present = compatible ? catalog.find(expected.packageName()) : null;
            boolean enabled = present != null && present.uid == expected.uid
                    && present.grantKey().equals(expected.grantKey());
            if (enabled) grants.edit().putString(present.packageName(), present.grantKey()).apply();
            result.accept(enabled);
        }
    }
}
