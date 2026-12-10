package com.xcadey.sdk;

import android.app.Service;
import android.content.Intent;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Handler;
import android.os.Looper;
import android.os.RemoteException;
import android.os.SystemClock;

import com.xcadey.sdk.internal.IExtensionProbe;
import com.xcadey.sdk.internal.IFieldResult;
import com.xcadey.sdk.internal.IFieldValuesSink;
import com.xcadey.sdk.internal.IFitWriterSink;
import com.xcadey.sdk.internal.IMapLayerSink;
import com.xcadey.sdk.internal.IExtensionSensorEvents;
import com.xcadey.sdk.internal.IOperationResult;
import com.xcadey.sdk.internal.IXcadeyExtension;
import com.xcadey.sdk.internal.Wire;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

/** Base service registered in an extension APK. The manifest must require the host's permission. */
public abstract class XcadeyExtension extends Service {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<IBinder, SensorSession> sensorSessions = new HashMap<>();
    private final Map<IBinder, ValuesSession> valuesSessions = new HashMap<>();
    private final Map<IBinder, MapSession> mapSessions = new HashMap<>();
    private final Map<IBinder, FitSession> fitSessions = new HashMap<>();

    /** Must match the id in the APK's extension metadata. */
    protected abstract String extensionId();

    /** Handles a rider-selected action declared as a bonus-action in the extension metadata. */
    protected void onBonusAction(String actionId) {}

    /** Handles an explicit button press in a map POI owned by this extension. */
    protected void onMapPoiAction(String poiId, String actionId) {}

    /** Computes a selected field on a Binder thread. Return null when inputs are unavailable. */
    protected FieldValue evaluateField(String fieldId, RideMetrics metrics) {
        return null;
    }

    /** Computes a field for one layout slot. Return a representative value for previews. */
    protected FieldValue evaluateField(String fieldId, RideMetrics metrics, FieldViewConfig config) {
        return config.isPreview() ? null : evaluateField(fieldId, metrics);
    }

    /** Begins discovery on the main thread. The returned cleanup runs when discovery stops. */
    protected Runnable startScan(ExtensionSensors.Discovery discovery) { return () -> {}; }

    /** Starts one asynchronous device connection. The cleanup runs when its last selected role releases it. */
    protected Runnable connectDevice(String id, ExtensionSensors.Connection connection) {
        connection.state(ExtensionSensors.State.FAILED);
        return () -> {};
    }

    /** Opens a shared stream on the main thread. Return a main-thread cleanup for its resources. */
    protected Runnable startFieldValues(String streamId, FieldValues.Emitter emitter) {
        emitter.unavailable();
        return () -> {};
    }

    /**
     * Starts a layer for the foreground ride map. Declare mapLayer="true" in extension metadata.
     * The host calls this on the main thread and runs the returned cleanup when the layer closes.
     */
    protected Runnable startMap(MapOverlayChange.Emitter emitter) { return () -> {}; }

    /**
     * Opens a FIT writer on the main thread for an active ride. Declare fitFile="true" in metadata.
     * The writer spans pause and resume. Return the cleanup to run when the writer closes.
     */
    protected Runnable startFit(FitRideWriter writer) { return () -> {}; }

    private final IXcadeyExtension.Stub binder = new IXcadeyExtension.Stub() {
        @Override
        public void describe(IExtensionProbe probe) throws RemoteException {
            if (probe != null) {
                probe.onDescriptor(extensionId(), Wire.PROTOCOL_MAJOR, Wire.PROTOCOL_MINOR);
            }
        }

        @Override
        public void evaluateField(String fieldId, Bundle metrics, IFieldResult callback)
                throws RemoteException {
            if (callback == null) return;
            FieldValue value = XcadeyExtension.this.evaluateField(fieldId, new RideMetrics(metrics));
            callback.onResult(value == null ? Bundle.EMPTY : value.encode());
        }

        @Override
        public void evaluateConfiguredField(String fieldId, Bundle metrics, Bundle config,
                IFieldResult callback) throws RemoteException {
            if (callback == null) return;
            FieldValue value = XcadeyExtension.this.evaluateField(fieldId,
                    new RideMetrics(metrics), new FieldViewConfig(config));
            callback.onResult(value == null ? Bundle.EMPTY : value.encode());
        }

        @Override
        public void startDeviceScan(IExtensionSensorEvents events) {
            startSensorSession(events, session -> startScan(new ExtensionSensors.Discovery() {
                @Override public void found(String id, String name, ExtensionSensors.Role role) {
                    session.emit("found", values -> {
                        values.putString("id", id);
                        values.putString("name", name);
                        values.putString("role", role.name());
                    });
                }

                @Override public void found(String id, String name, Set<ExtensionSensors.Role> roles) {
                    if (roles == null || roles.isEmpty()) throw new IllegalArgumentException("Missing device roles");
                    if (roles.size() == 1) {
                        found(id, name, roles.iterator().next());
                        return;
                    }
                    ArrayList<String> names = new ArrayList<>(roles.size());
                    for (ExtensionSensors.Role role : roles) names.add(role.name());
                    session.emit("found", values -> {
                        values.putString("id", id);
                        values.putString("name", name);
                        values.putStringArrayList("roles", names);
                    });
                }
            }));
        }

        @Override
        public void connectDevice(String id, IExtensionSensorEvents events) {
            startSensorSession(events, session -> XcadeyExtension.this.connectDevice(id,
                    new ExtensionSensors.Connection() {
                @Override public void state(ExtensionSensors.State state) {
                    session.emit("state", values -> values.putString("state", state.name()));
                }

                @Override public void heartRate(int beatsPerMinute) {
                    session.emit("heartRate", values -> values.putInt("bpm", beatsPerMinute));
                }

                @Override public void speed(double metersPerSecond) {
                    session.emit("speed", values -> values.putDouble("value", metersPerSecond));
                }

                @Override public void cadence(int revolutionsPerMinute) {
                    session.emit("cadence", values -> values.putInt("value", revolutionsPerMinute));
                }

                @Override public void power(int watts) {
                    session.emit("power", values -> values.putInt("value", watts));
                }

                @Override public void battery(int percent) {
                    session.emit("battery", values -> values.putInt("percent", percent));
                }

                @Override public void battery(ExtensionSensors.BatteryStatus status, Integer percent) {
                    Objects.requireNonNull(status);
                    session.emit("battery", values -> {
                        values.putString("status", status.name());
                        if (percent != null) values.putInt("percent", percent);
                    });
                }

                @Override public void manufacturer(String name, String model) {
                    manufacturer(name, model, null);
                }

                @Override public void manufacturer(String name, String model, String serialNumber) {
                    session.emit("manufacturer", values -> {
                        values.putString("name", name == null ? "" : name);
                        values.putString("model", model == null ? "" : model);
                        if (serialNumber != null) values.putString("serialNumber", serialNumber);
                    });
                }
            }));
        }

        @Override
        public void stopDeviceSession(IExtensionSensorEvents events) {
            if (events != null) main.post(() -> stopSensorSession(events.asBinder()));
        }

        @Override public void runBonusAction(String actionId, IOperationResult result) {
            if (actionId != null) replyToRiderAction(result, () -> onBonusAction(actionId));
        }

        @Override public void runMapPoiAction(String poiId, String actionId, IOperationResult result) {
            if (poiId != null && actionId != null) replyToRiderAction(result, () -> onMapPoiAction(poiId, actionId));
        }

        @Override public void startFieldValues(String streamId, IFieldValuesSink sink) {
            if (streamId == null || sink == null) return;
            main.post(() -> {
                IBinder key = sink.asBinder();
                if (valuesSessions.containsKey(key)) return;
                ValuesSession session = new ValuesSession(sink);
                try {
                    key.linkToDeath(session, 0);
                } catch (RemoteException gone) {
                    return;
                }
                valuesSessions.put(key, session);
                try {
                    session.cleanup = XcadeyExtension.this.startFieldValues(streamId, session);
                } catch (RuntimeException failed) {
                    session.unavailable();
                    stopValuesSession(key);
                }
            });
        }

        @Override public void stopFieldValues(IFieldValuesSink sink) {
            if (sink != null) main.post(() -> stopValuesSession(sink.asBinder()));
        }

        @Override public void startMapLayer(IMapLayerSink sink) {
            if (sink == null) return;
            main.post(() -> {
                IBinder key = sink.asBinder();
                if (mapSessions.containsKey(key)) return;
                MapSession session = new MapSession(sink);
                try {
                    key.linkToDeath(session, 0);
                } catch (RemoteException gone) {
                    return;
                }
                mapSessions.put(key, session);
                try {
                    session.cleanup = XcadeyExtension.this.startMap(session);
                } catch (RuntimeException failed) {
                    stopMapSession(key);
                }
            });
        }

        @Override public void stopMapLayer(IMapLayerSink sink) {
            if (sink != null) main.post(() -> stopMapSession(sink.asBinder()));
        }

        @Override public void startFitWriter(IFitWriterSink sink) {
            startFitWriterWithProtocol(sink, Wire.FIT_WRITER_MINOR);
        }

        @Override public void startFitWriterWithProtocol(IFitWriterSink sink, int hostMinor) {
            if (sink == null) return;
            main.post(() -> {
                IBinder key = sink.asBinder();
                if (fitSessions.containsKey(key)) return;
                FitSession session = new FitSession(sink, hostMinor);
                try {
                    key.linkToDeath(session, 0);
                } catch (RemoteException gone) {
                    return;
                }
                fitSessions.put(key, session);
                try {
                    session.cleanup = XcadeyExtension.this.startFit(session);
                } catch (RuntimeException failed) {
                    stopFitSession(key);
                }
            });
        }

        @Override public void stopFitWriter(IFitWriterSink sink) {
            if (sink != null) main.post(() -> stopFitSession(sink.asBinder()));
        }
    };

    private void replyToRiderAction(IOperationResult result, Runnable action) {
        if (result == null) return;
        main.post(() -> {
            OperationResult.Status status = OperationResult.Status.OK;
            try {
                action.run();
            } catch (RuntimeException failed) {
                status = OperationResult.Status.FAILED;
            }
            try {
                result.onComplete(status.wireValue(), Bundle.EMPTY);
            } catch (RemoteException hostGone) {
                // The initiating host is no longer waiting for completion.
            }
        });
    }

    private void startSensorSession(IExtensionSensorEvents events, Function<SensorSession, Runnable> open) {
        if (events == null) return;
        main.post(() -> {
            IBinder key = events.asBinder();
            if (sensorSessions.containsKey(key)) return;
            SensorSession session = new SensorSession(events);
            try {
                key.linkToDeath(session, 0);
            } catch (RemoteException disconnected) {
                return;
            }
            sensorSessions.put(key, session);
            try {
                session.cleanup = open.apply(session);
            } catch (RuntimeException failed) {
                session.emit("state", values -> values.putString("state", "FAILED"));
                stopSensorSession(key);
            }
        });
    }

    private void stopSensorSession(IBinder key) {
        SensorSession session = sensorSessions.remove(key);
        if (session == null) return;
        session.closed = true;
        key.unlinkToDeath(session, 0);
        if (session.cleanup != null) session.cleanup.run();
    }

    @Override
    public void onDestroy() {
        for (IBinder key : new ArrayList<>(fitSessions.keySet())) stopFitSession(key);
        for (IBinder key : new ArrayList<>(mapSessions.keySet())) stopMapSession(key);
        for (IBinder key : new ArrayList<>(valuesSessions.keySet())) stopValuesSession(key);
        for (IBinder key : new ArrayList<>(sensorSessions.keySet())) stopSensorSession(key);
        super.onDestroy();
    }

    private void stopFitSession(IBinder key) {
        FitSession session = fitSessions.remove(key);
        if (session == null) return;
        session.closed = true;
        key.unlinkToDeath(session, 0);
        List<Consumer<OperationResult>> callbacks = new ArrayList<>(session.pending.values());
        session.pending.clear();
        try {
            if (session.cleanup != null) session.cleanup.run();
        } finally {
            for (Consumer<OperationResult> callback : callbacks) {
                callback.accept(new OperationResult(OperationResult.Status.CANCELLED, null));
            }
        }
    }

    private final class FitSession implements FitRideWriter, IBinder.DeathRecipient {
        final IFitWriterSink sink;
        final int hostMinor;
        final Map<IOperationResult, Consumer<OperationResult>> pending = new HashMap<>();
        boolean closed;
        Runnable cleanup;

        FitSession(IFitWriterSink sink, int hostMinor) {
            this.sink = sink;
            this.hostMinor = hostMinor;
        }

        @Override public void writeRecord(List<FitField.Value> values, Consumer<OperationResult> callback) {
            write(Wire.WRITE_FIT_RECORD, values, callback);
        }

        @Override public void writeSession(List<FitField.Value> values, Consumer<OperationResult> callback) {
            write(Wire.WRITE_FIT_SESSION, values, callback);
        }

        @Override public void writeEvent(List<FitField.Value> values, Consumer<OperationResult> callback) {
            write(Wire.WRITE_FIT_EVENT, values, callback);
        }

        private void write(int operation, List<FitField.Value> values, Consumer<OperationResult> callback) {
            if (Looper.myLooper() != main.getLooper()) throw new IllegalStateException("Use the main thread");
            Objects.requireNonNull(callback);
            if (closed) {
                callback.accept(new OperationResult(OperationResult.Status.CANCELLED, null));
                return;
            }
            FitField.WritePacket packet = FitField.encodeValues(values);
            if (packet == null || (packet.mapped && operation != Wire.WRITE_FIT_RECORD)) {
                callback.accept(new OperationResult(OperationResult.Status.INVALID_REQUEST, null));
                return;
            }
            if (hostMinor < packet.requiredHostMinor) {
                callback.accept(new OperationResult(OperationResult.Status.UNAVAILABLE, null));
                return;
            }
            Bundle payload = new Bundle();
            payload.putParcelableArrayList("fields", packet.fields);
            IOperationResult result = new IOperationResult.Stub() {
                @Override public void onComplete(int status, Bundle data) {
                    main.post(() -> {
                        Consumer<OperationResult> waiting = pending.remove(this);
                        if (waiting != null) {
                            waiting.accept(new OperationResult(OperationResult.Status.fromWire(status), data));
                        }
                    });
                }
            };
            pending.put(result, callback);
            try {
                sink.write(operation, payload, result);
            } catch (RemoteException gone) {
                stopFitSession(sink.asBinder());
            }
        }

        @Override public void binderDied() { main.post(() -> stopFitSession(sink.asBinder())); }
    }

    private void stopMapSession(IBinder key) {
        MapSession session = mapSessions.remove(key);
        if (session == null) return;
        session.closed = true;
        key.unlinkToDeath(session, 0);
        if (session.cleanup != null) session.cleanup.run();
    }

    private final class MapSession implements MapOverlayChange.Emitter, IBinder.DeathRecipient {
        final IMapLayerSink sink;
        volatile boolean closed;
        Runnable cleanup;

        MapSession(IMapLayerSink sink) { this.sink = sink; }

        @Override public void publish(List<MapOverlayChange> changes) {
            if (closed) return;
            Bundle batch = MapOverlayChange.encodeBatch(changes);
            if (batch == null) throw new IllegalArgumentException("Invalid map layer batch");
            try {
                sink.onChanges(batch);
            } catch (RemoteException gone) {
                binderDied();
            }
        }

        @Override public void binderDied() { main.post(() -> stopMapSession(sink.asBinder())); }
    }

    private void stopValuesSession(IBinder key) {
        ValuesSession session = valuesSessions.remove(key);
        if (session == null) return;
        session.closed = true;
        key.unlinkToDeath(session, 0);
        if (session.cleanup != null) session.cleanup.run();
    }

    private final class ValuesSession implements FieldValues.Emitter, IBinder.DeathRecipient {
        final IFieldValuesSink sink;
        volatile boolean closed;
        Runnable cleanup;
        long nextSend;

        ValuesSession(IFieldValuesSink sink) { this.sink = sink; }

        @Override public void publish(Map<String, Double> values) {
            if (closed) return;
            if (values == null || values.isEmpty() || values.size() > Wire.MAX_NAMED_FIELD_VALUES) {
                throw new IllegalArgumentException("Invalid field frame size");
            }
            Bundle frame = new Bundle();
            for (Map.Entry<String, Double> entry : values.entrySet()) {
                String name = entry.getKey();
                Double value = entry.getValue();
                if (name == null || !name.matches(Wire.NAMED_FIELD_PATTERN) || value == null || !Double.isFinite(value)) {
                    throw new IllegalArgumentException("Invalid named value");
                }
                frame.putDouble(name, value);
            }
            send(frame);
        }

        @Override public void unavailable() { send(Bundle.EMPTY); }

        private synchronized void send(Bundle frame) {
            long now = SystemClock.elapsedRealtime();
            if (closed || now < nextSend) return;
            nextSend = now + Wire.NAMED_FIELD_INTERVAL_MS;
            try {
                sink.onValues(frame);
            } catch (RemoteException gone) {
                binderDied();
            }
        }

        @Override public void binderDied() { main.post(() -> stopValuesSession(sink.asBinder())); }
    }

    private final class SensorSession implements IBinder.DeathRecipient {
        final IExtensionSensorEvents events;
        volatile boolean closed;
        Runnable cleanup;

        SensorSession(IExtensionSensorEvents events) { this.events = events; }

        void emit(String kind, Consumer<Bundle> fill) {
            if (closed) return;
            Bundle values = new Bundle();
            values.putString("kind", kind);
            fill.accept(values);
            try {
                events.onEvent(values);
            } catch (RemoteException disconnected) {
                binderDied();
            }
        }

        @Override public void binderDied() { main.post(() -> stopSensorSession(events.asBinder())); }
    }

    @Override
    public final IBinder onBind(Intent intent) {
        return Wire.EXTENSION_ACTION.equals(intent.getAction()) ? binder : null;
    }
}
