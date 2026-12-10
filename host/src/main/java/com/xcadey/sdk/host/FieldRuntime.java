package com.xcadey.sdk.host;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Binder;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Size;
import android.widget.RemoteViews;

import com.xcadey.sdk.GraphicFieldConfig;
import com.xcadey.sdk.NumericFieldConfig;
import com.xcadey.sdk.internal.IExtensionProbe;
import com.xcadey.sdk.internal.IFieldResult;
import com.xcadey.sdk.internal.IXcadeyExtension;
import com.xcadey.sdk.internal.Wire;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

final class FieldRuntime {
    enum Purpose { RIDE_VIEW, PREVIEW, SHARED_STREAM }

    private static final int MAX_VISIBLE_FIELDS = 16;
    private static final long RESPONSE_TIMEOUT_MS = 650;
    private final Context context;
    private final Handler main;
    private final ExtensionCatalog catalog;
    private final Predicate<ExtensionCatalog.Entry> enabled;
    private final boolean preview;
    private final boolean rideView;
    private final Map<String, Connection> connections = new HashMap<>();
    private final Map<String, RemoteViews> graphics = new HashMap<>();
    private final Map<String, Size> sizes = new HashMap<>();
    private final Map<String, Size> grids = new HashMap<>();
    private final Map<String, GraphicFieldConfig> graphicDisplays = new HashMap<>();
    private final Map<String, NumericFieldConfig> numericDisplays = new HashMap<>();
    private final Map<String, Set<Consumer<RemoteViews>>> observers = new HashMap<>();
    private Map<String, String> visible = Collections.emptyMap();
    private Batch active;

    FieldRuntime(Context context, Handler main, ExtensionCatalog catalog,
            Predicate<ExtensionCatalog.Entry> enabled, Purpose purpose) {
        this.context = context;
        this.main = main;
        this.catalog = catalog;
        this.enabled = enabled;
        preview = purpose == Purpose.PREVIEW;
        rideView = purpose == Purpose.RIDE_VIEW;
    }

    List<Map<String, Object>> describe() {
        List<Map<String, Object>> result = new ArrayList<>();
        for (ExtensionCatalog.Entry entry : catalog.installed()) {
            if (!enabled.test(entry)) continue;
            for (FieldSpec field : entry.fields.values()) {
                Map<String, Object> description = field.describe();
                if (description.containsKey("rideLayout")) description.put("layoutProvider", entry.label);
                result.add(description);
            }
        }
        return result;
    }

    void measure(Map<String, String> placements, Bundle metrics, Consumer<Map<String, Object>> finished) {
        if (active != null) active.finish();

        Batch batch = new Batch(metrics, finished);
        active = batch;
        Map<String, String> selected = new HashMap<>();
        Set<String> packages = new HashSet<>();
        for (Map.Entry<String, String> placement : placements.entrySet()) {
            if (selected.size() == MAX_VISIBLE_FIELDS) break;
            String slot = placement.getKey();
            String key = placement.getValue();
            int separator = key.indexOf('/');
            if (slot.length() > 256 || separator < 1 || key.length() > 384) continue;
            selected.put(slot, key);
            String packageName = key.substring(0, separator);
            Connection connection = connections.get(packageName);
            if (connection != null && !enabled.test(connection.entry)) {
                connection.close();
                connections.remove(packageName);
                connection = null;
            }
            if (connection == null) {
                ExtensionCatalog.Entry entry = catalog.find(packageName);
                if (entry != null && entry.fields.containsKey(key) && enabled.test(entry)) {
                    connection = new Connection(entry);
                    connections.put(packageName, connection);
                    connection.open();
                }
            }
            FieldSpec field = connection == null ? null : connection.entry.fields.get(key);
            boolean sameField = key.equals(visible.get(slot));
            if (!sameField || field == null || !field.graphical) {
                graphicDisplays.remove(slot);
                if (graphics.containsKey(slot)) updateGraphic(slot, null);
            }
            if (!sameField || field == null || field.graphical) numericDisplays.remove(slot);
            if (field == null) {
                batch.values.put(slot, "unavailable");
                continue;
            }
            packages.add(packageName);
            batch.values.put(slot, "searching");
            if (connection.service != null) {
                batch.request(connection, slot, field);
            } else if (!connection.bound) {
                batch.values.put(slot, "unavailable");
            } else if (rideView) {
                batch.waitForConnection(connection, slot, field);
            }
        }
        visible = selected;
        graphicDisplays.keySet().retainAll(visible.keySet());
        numericDisplays.keySet().retainAll(visible.keySet());
        for (String packageName : new ArrayList<>(connections.keySet())) {
            if (!packages.contains(packageName)) connections.remove(packageName).close();
        }
        for (String key : new ArrayList<>(graphics.keySet())) {
            if (!visible.containsKey(key) || "unavailable".equals(batch.values.get(key))) {
                updateGraphic(key, null);
            }
        }
        batch.finishIfReady();
    }

    void clear() {
        visible = Collections.emptyMap();
        graphicDisplays.clear();
        numericDisplays.clear();
        if (active != null) active.finish();
        for (Connection connection : connections.values()) connection.close();
        connections.clear();
        for (String key : new ArrayList<>(graphics.keySet())) updateGraphic(key, null);
    }

    void revoke(String packageName) {
        Connection connection = connections.remove(packageName);
        if (connection != null) connection.close();
        graphicDisplays.keySet().removeIf(slot -> visible.getOrDefault(slot, "").startsWith(packageName + "/"));
        numericDisplays.keySet().removeIf(slot -> visible.getOrDefault(slot, "").startsWith(packageName + "/"));
        for (String key : new ArrayList<>(graphics.keySet())) {
            String fieldKey = visible.get(key);
            if (fieldKey != null && fieldKey.startsWith(packageName + "/")) updateGraphic(key, null);
        }
    }

    void resize(String key, int width, int height, int columns, int rows) {
        if (width > 0 && height > 0) sizes.put(key, new Size(width, height));
        if (columns > 0 && columns <= 60 && rows > 0 && rows <= 60) {
            grids.put(key, new Size(columns, rows));
        } else {
            grids.remove(key);
        }
    }

    Runnable observe(String key, Consumer<RemoteViews> observer) {
        observers.computeIfAbsent(key, ignored -> new HashSet<>()).add(observer);
        observer.accept(graphics.get(key));
        return () -> {
            Set<Consumer<RemoteViews>> group = observers.get(key);
            if (group == null) return;
            group.remove(observer);
            if (group.isEmpty()) {
                observers.remove(key);
                sizes.remove(key);
                grids.remove(key);
            }
        };
    }

    private void updateGraphic(String key, RemoteViews views) {
        if (views == null) graphics.remove(key);
        else graphics.put(key, views);
        Set<Consumer<RemoteViews>> group = observers.get(key);
        if (group != null) {
            for (Consumer<RemoteViews> observer : new ArrayList<>(group)) observer.accept(views);
        }
    }

    private final class Batch {
        final Map<String, Object> values = new LinkedHashMap<>();
        final Map<String, Runnable> awaiting = new HashMap<>();
        final Map<Connection, Map<String, FieldSpec>> waitingForService = new HashMap<>();
        final Bundle metrics;
        final Consumer<Map<String, Object>> callback;
        boolean complete;

        Batch(Bundle metrics, Consumer<Map<String, Object>> callback) {
            this.metrics = metrics;
            this.callback = callback;
        }

        void waitForConnection(Connection connection, String slot, FieldSpec field) {
            waitingForService.computeIfAbsent(connection, ignored -> new LinkedHashMap<>()).put(slot, field);
        }

        void serviceReady(Connection connection) {
            Map<String, FieldSpec> pending = waitingForService.remove(connection);
            if (pending == null) return;
            pending.forEach((slot, field) -> request(connection, slot, field));
            finishIfReady();
        }

        void serviceClosed(Connection connection) {
            Map<String, FieldSpec> pending = waitingForService.remove(connection);
            if (pending == null) return;
            for (String slot : pending.keySet()) values.put(slot, "unavailable");
            finishIfReady();
        }

        void request(Connection connection, String slot, FieldSpec field) {
            try {
                IFieldResult callback = new IFieldResult.Stub() {
                    private boolean submitted;

                    @Override
                    public synchronized void onResult(Bundle reply) {
                        if (submitted || Binder.getCallingUid() != connection.entry.uid) return;
                        submitted = true;
                        Bundle bounded = boundedResult(reply);
                        main.post(() -> accept(connection, slot, field, bounded));
                    }
                };
                Bundle inputs = preview ? Bundle.EMPTY : field.selectMetrics(metrics);
                if (connection.minor >= Wire.FIELD_VIEW_CONFIG_MINOR) {
                    Bundle config = new Bundle();
                    Size size = sizes.get(slot);
                    if (size != null) {
                        config.putInt("widthPx", size.getWidth());
                        config.putInt("heightPx", size.getHeight());
                    }
                    config.putBoolean("preview", preview);
                    if (connection.minor >= Wire.FIELD_DISPLAY_MINOR) field.configureDisplay(config);
                    if (field.graphical && connection.minor >= Wire.GRAPHIC_DISPLAY_MINOR) {
                        Size grid = grids.get(slot);
                        if (grid != null) {
                            config.putInt(Wire.FIELD_GRID_COLUMNS, grid.getWidth());
                            config.putInt(Wire.FIELD_GRID_ROWS, grid.getHeight());
                        }
                        config.putBoolean(Wire.FIELD_GRAPHIC_DISPLAY, !preview);
                        GraphicFieldConfig display = graphicDisplays.get(slot);
                        if (display != null) {
                            if (display.showHeader() != null) config.putBoolean(Wire.FIELD_HEADER, display.showHeader());
                            if (display.format() != null) config.putString(Wire.FIELD_FORMAT, display.format().id());
                        }
                    }
                    if (!field.graphical && rideView && connection.minor >= Wire.NUMERIC_DISPLAY_MINOR) {
                        config.putBoolean(Wire.FIELD_NUMERIC_DISPLAY, true);
                        NumericFieldConfig display = numericDisplays.get(slot);
                        if (display != null) {
                            if (display.format() != null) config.putString(Wire.FIELD_FORMAT, display.format().id());
                            if (display.statusMessage() != null) config.putString(Wire.FIELD_STATUS_MESSAGE, display.statusMessage());
                        }
                    }
                    if (connection.minor >= Wire.EXTENDED_FIELD_FORMATS_MINOR
                            && (config.getBoolean(Wire.FIELD_GRAPHIC_DISPLAY)
                                || config.getBoolean(Wire.FIELD_NUMERIC_DISPLAY))) {
                        config.putBoolean(Wire.FIELD_EXTENDED_FORMATS, true);
                    }
                    connection.service.evaluateConfiguredField(field.id, inputs, config, callback);
                } else if (!preview) {
                    connection.service.evaluateField(field.id, inputs, callback);
                } else {
                    values.put(slot, "unavailable");
                    return;
                }
                Runnable timeout = () -> accept(connection, slot, field, null);
                awaiting.put(slot, timeout);
                main.postDelayed(timeout, RESPONSE_TIMEOUT_MS);
            } catch (RemoteException | RuntimeException invalid) {
                values.put(slot, "unavailable");
            }
        }

        @SuppressWarnings("deprecation")
        void accept(Connection connection, String slot, FieldSpec field, Bundle reply) {
            Runnable timeout = awaiting.remove(slot);
            if (timeout == null) return;
            main.removeCallbacks(timeout);
            if (field.key.equals(visible.get(slot)) && enabled.test(connection.entry)
                    && connections.get(connection.entry.packageName()) == connection) {
                Object result = "unavailable";
                RemoteViews views = null;
                try {
                    if (reply != null && field.graphical) {
                        RemoteViews incoming = reply.getParcelable(Wire.FIELD_VIEWS);
                        if (incoming != null && connection.entry.packageName().equals(incoming.getPackage())) {
                            views = incoming;
                            result = !preview && connection.minor >= Wire.GRAPHIC_DISPLAY_MINOR
                                    ? readGraphicDisplay(slot, reply) : "graphic";
                        }
                    } else if (reply != null) {
                        double number = reply.getDouble(Wire.FIELD_NUMBER, Double.NaN);
                        if (Double.isFinite(number) && Math.abs(number) <= 1e12) result = number;
                        if (rideView && connection.minor >= Wire.NUMERIC_DISPLAY_MINOR) {
                            NumericFieldConfig display = mergeNumericDisplay(numericDisplays.get(slot), reply);
                            if (display == null) numericDisplays.remove(slot);
                            else {
                                numericDisplays.put(slot, display);
                                result = describeNumeric(display, result);
                            }
                        }
                    }
                } catch (RuntimeException invalid) {
                    // Ignore malformed Parcels from the extension process.
                }
                if (field.graphical) updateGraphic(slot, views);
                values.put(slot, result);
            } else {
                values.put(slot, "unavailable");
            }
            finishIfReady();
        }

        void finishIfReady() {
            if (awaiting.isEmpty() && waitingForService.isEmpty()) finish();
        }

        void finish() {
            if (complete) return;
            complete = true;
            if (active == this) active = null;
            awaiting.forEach((slot, timeout) -> {
                main.removeCallbacks(timeout);
                values.put(slot, "unavailable");
            });
            awaiting.clear();
            waitingForService.clear();
            for (Map.Entry<String, Object> value : values.entrySet()) {
                String slot = value.getKey();
                if (!"graphic".equals(value.getValue()) && !(value.getValue() instanceof Map)) {
                    if (graphics.containsKey(slot)) updateGraphic(slot, null);
                    GraphicFieldConfig display = graphicDisplays.get(slot);
                    if (display != null) value.setValue(describeGraphic(display, Double.NaN));
                    NumericFieldConfig numericDisplay = numericDisplays.get(slot);
                    if (numericDisplay != null) value.setValue(describeNumeric(numericDisplay, value.getValue()));
                }
            }
            callback.accept(values);
        }
    }

    static NumericFieldConfig mergeNumericDisplay(NumericFieldConfig previous, Bundle reply) {
        GraphicFieldConfig.Format format = previous == null ? null : previous.format();
        String message = previous == null ? null : previous.statusMessage();
        Integer color = previous == null ? null : previous.statusColor();
        GraphicFieldConfig.Format update = GraphicFieldConfig.Format.fromId(reply.getString(Wire.FIELD_FORMAT));
        if (update != null) format = update == GraphicFieldConfig.Format.NONE ? null : update;

        if (reply.get(Wire.FIELD_STATUS_MESSAGE) instanceof String) {
            String status = reply.getString(Wire.FIELD_STATUS_MESSAGE);
            Object candidate = reply.get(Wire.FIELD_STATUS_COLOR);
            Integer opaque = candidate instanceof Integer && (((Integer) candidate) >>> 24) == 255
                    && !status.isEmpty() ? (Integer) candidate : null;
            try {
                NumericFieldConfig validated = new NumericFieldConfig(format, status, opaque);
                message = status.isEmpty() ? null : validated.statusMessage();
                color = validated.statusColor();
            } catch (IllegalArgumentException ignored) {
                // Keep the current status if the extension sent invalid text.
            }
        }
        return format == null && message == null ? null : new NumericFieldConfig(format, message, color);
    }

    private static Map<String, Object> describeNumeric(NumericFieldConfig display, Object sample) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (sample instanceof Number) result.put(Wire.FIELD_NUMBER, sample);
        else if ("searching".equals(sample)) result.put("searching", true);
        if (display.format() != null) result.put(Wire.FIELD_FORMAT, display.format().id());
        if (display.statusMessage() != null) result.put(Wire.FIELD_STATUS_MESSAGE, display.statusMessage());
        if (display.statusColor() != null) result.put(Wire.FIELD_STATUS_COLOR, display.statusColor());
        return result;
    }

    private Map<String, Object> readGraphicDisplay(String slot, Bundle reply) {
        GraphicFieldConfig previous = graphicDisplays.get(slot);
        Boolean showHeader = previous == null ? null : previous.showHeader();
        GraphicFieldConfig.Format format = previous == null ? null : previous.format();
        if (reply.get(Wire.FIELD_HEADER) instanceof Boolean) showHeader = reply.getBoolean(Wire.FIELD_HEADER);
        GraphicFieldConfig.Format update = GraphicFieldConfig.Format.fromId(reply.getString(Wire.FIELD_FORMAT));
        if (update != null) format = update;
        GraphicFieldConfig current = new GraphicFieldConfig(showHeader, format);
        if (showHeader != null || format != null) graphicDisplays.put(slot, current);
        return describeGraphic(current, reply.getDouble(Wire.FIELD_NUMBER, Double.NaN));
    }

    private static Map<String, Object> describeGraphic(GraphicFieldConfig display, double number) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (display.showHeader() != null) result.put(Wire.FIELD_HEADER, display.showHeader());
        if (display.format() != null && display.format() != GraphicFieldConfig.Format.NONE) {
            result.put(Wire.FIELD_FORMAT, display.format().id());
            if (Double.isFinite(number) && Math.abs(number) <= 1e12) result.put(Wire.FIELD_NUMBER, number);
        }
        return result;
    }

    private static Bundle boundedResult(Bundle reply) {
        if (reply == null) return null;
        Parcel parcel = Parcel.obtain();
        try {
            reply.writeToParcel(parcel, 0);
            return parcel.dataSize() <= Wire.MAX_FIELD_BYTES ? reply : null;
        } catch (RuntimeException invalid) {
            return null;
        } finally {
            parcel.recycle();
        }
    }

    private final class Connection implements ServiceConnection {
        final ExtensionCatalog.Entry entry;
        boolean bound;
        IXcadeyExtension service;
        int minor;
        private final Runnable handshakeTimeout = this::close;

        Connection(ExtensionCatalog.Entry entry) {
            this.entry = entry;
        }

        void open() {
            Intent intent = new Intent(Wire.EXTENSION_ACTION).setComponent(entry.component);
            try {
                bound = context.bindService(intent, this, Context.BIND_AUTO_CREATE);
                if (bound) main.postDelayed(handshakeTimeout, 3_000);
                else context.unbindService(this);
            } catch (SecurityException denied) {
                bound = false;
            }
        }

        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            if (!bound) return;
            IXcadeyExtension candidate = IXcadeyExtension.Stub.asInterface(binder);
            try {
                candidate.describe(new IExtensionProbe.Stub() {
                    @Override
                    public void onDescriptor(String id, int major, int versionMinor) {
                        int uid = Binder.getCallingUid();
                        main.post(() -> {
                            if (!bound || connections.get(entry.packageName()) != Connection.this
                                    || uid != entry.uid || !enabled.test(entry)) return;
                            if (!entry.id.equals(id) || major != Wire.PROTOCOL_MAJOR || versionMinor < 1) {
                                close();
                                return;
                            }
                            main.removeCallbacks(handshakeTimeout);
                            minor = versionMinor;
                            service = candidate;
                            if (active != null) active.serviceReady(Connection.this);
                        });
                    }
                });
            } catch (RemoteException gone) {
                close();
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            service = null;
            main.removeCallbacks(handshakeTimeout);
            if (bound) main.postDelayed(handshakeTimeout, 3_000);
        }

        @Override
        public void onBindingDied(ComponentName name) {
            if (connections.remove(entry.packageName(), this)) close();
        }

        @Override
        public void onNullBinding(ComponentName name) {
            close();
        }

        void close() {
            main.removeCallbacks(handshakeTimeout);
            if (bound) context.unbindService(this);
            bound = false;
            service = null;
            if (active != null) active.serviceClosed(this);
        }
    }
}
