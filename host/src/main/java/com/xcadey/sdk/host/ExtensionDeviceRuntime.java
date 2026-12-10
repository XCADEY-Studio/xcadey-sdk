package com.xcadey.sdk.host;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.os.Binder;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.RemoteException;
import android.os.SystemClock;

import com.xcadey.sdk.ExtensionSensors.Role;
import com.xcadey.sdk.ExtensionSensors.BatteryStatus;
import com.xcadey.sdk.internal.IExtensionProbe;
import com.xcadey.sdk.internal.IExtensionSensorEvents;
import com.xcadey.sdk.internal.IXcadeyExtension;
import com.xcadey.sdk.internal.Wire;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Main-thread owner of discovery, per-role source selection and shared device bindings. */
final class ExtensionDeviceRuntime {
    private final Context context;
    private final Handler main;
    private final ExtensionCatalog catalog;
    private final Predicate<ExtensionCatalog.Entry> allowed;
    private final Map<Role, Selection> selections = new EnumMap<>(Role.class);
    private final Map<String, Candidate> discovered = new LinkedHashMap<>();
    private final Map<String, Session> scans = new HashMap<>();
    private final Map<String, DeviceLink> links = new HashMap<>();
    private Consumer<List<Map<String, Object>>> scanResult;
    private final Runnable scanDone = this::finishScan;
    private Consumer<Map<String, Object>> listener;

    ExtensionDeviceRuntime(Context context, Handler main, ExtensionCatalog catalog,
            Predicate<ExtensionCatalog.Entry> allowed) {
        this.context = context;
        this.main = main;
        this.catalog = catalog;
        this.allowed = allowed;
        for (Role role : Role.values()) selections.put(role, new Selection(role));
    }

    void listen(Consumer<Map<String, Object>> listener) { this.listener = listener; }

    void resume() {
        for (Selection selection : selections.values()) selection.resume();
    }

    void detach() {
        listener = null;
        finishScan();
        for (Selection selection : selections.values()) selection.release();
    }

    void scan(Consumer<List<Map<String, Object>>> result) {
        finishScan();
        discovered.clear();
        scanResult = result;
        for (ExtensionCatalog.Entry entry : catalog.installed()) {
            if (!allowed.test(entry)) continue;
            Session session = new Session(entry, null);
            scans.put(entry.packageName(), session);
            session.open();
            if (scans.size() == 8) break;
        }
        if (scans.isEmpty()) finishScan();
        else main.postDelayed(scanDone, 3_000);
    }

    void finishScan() {
        main.removeCallbacks(scanDone);
        for (Session session : scans.values()) session.close();
        scans.clear();
        Consumer<List<Map<String, Object>>> result = scanResult;
        scanResult = null;
        if (result != null) {
            List<Map<String, Object>> visible = new ArrayList<>();
            for (Candidate candidate : discovered.values()) {
                for (Role role : candidate.roles) visible.add(candidate.describe(role));
            }
            result.accept(visible);
        }
    }

    boolean connect(String id, String requestedRole) {
        Role role = measurementRole(requestedRole);
        if (requestedRole != null && role == null) return false;
        Candidate device = discovered.get(id);
        if (device != null) {
            if (role == null && device.roles.size() == 1) role = device.roles.iterator().next();
            return role != null && device.roles.contains(role) && selections.get(role).select(device);
        }
        for (Selection selection : selections.values()) {
            if ((role == null || role == selection.role) && selection.device != null
                    && selection.device.key().equals(id)) {
                return selection.select(selection.device);
            }
        }
        return false;
    }

    void forget(String id, String requestedRole) {
        Role role = measurementRole(requestedRole);
        if (requestedRole != null && role == null) return;
        for (Selection selection : selections.values()) {
            if ((role == null || role == selection.role) && selection.device != null
                    && (id == null || id.equals(selection.device.key()))) {
                selection.forget();
            }
        }
    }

    void revoke(String owner) {
        Session scan = scans.remove(owner);
        if (scan != null) scan.close();
        discovered.values().removeIf(device -> device.owner.packageName().equals(owner));
        for (Selection selection : selections.values()) {
            if (owner.equals(selection.preferences.getString("owner", null))) selection.forget();
        }
    }

    private final class Selection {
        final Role role;
        final SharedPreferences preferences;
        Candidate device;
        DeviceLink link;

        Selection(Role role) {
            this.role = role;
            String suffix = role == Role.HEART_RATE ? "" : "_" + kind(role);
            preferences = context.getSharedPreferences("xcadey_extension_device_v1" + suffix, Context.MODE_PRIVATE);
        }

        void resume() {
            if (link != null) return;
            if (device == null) {
                String owner = preferences.getString("owner", null);
                if (owner == null) return;
                ExtensionCatalog.Entry entry = catalog.find(owner);
                String id = preferences.getString("id", "");
                String name = preferences.getString("name", "");
                if (entry == null || !entry.grantKey().equals(preferences.getString("grant", null))
                        || !allowed.test(entry) || !validDeviceId(id) || name.isEmpty() || name.length() > 80) {
                    forget();
                    return;
                }
                device = new Candidate(entry, id, name, EnumSet.of(role),
                        preferences.getBoolean("shared", false));
            }
            if (allowed.test(device.owner)) attach();
            else forget();
        }

        boolean select(Candidate next) {
            if (!allowed.test(next.owner)) return false;
            if (link != null && link.device.linkKey(role).equals(next.linkKey(role))) return true;
            if (!preferences.edit().putString("owner", next.owner.packageName())
                    .putString("grant", next.owner.grantKey()).putString("id", next.id)
                    .putString("name", next.name).putBoolean("shared", next.shared).commit()) return false;
            Candidate previous = device;
            release();
            if (previous != null) {
                send(previous, role, "state", "state", "DISCONNECTED");
            }
            device = next;
            attach();
            return true;
        }

        void attach() {
            if (listener == null) return;
            String key = device.linkKey(role);
            link = links.computeIfAbsent(key, unused -> new DeviceLink(key, device));
            link.attach(role);
        }

        void release() {
            DeviceLink previous = link;
            link = null;
            if (previous != null) previous.release(role);
        }

        void forget() {
            Candidate previous = device;
            release();
            device = null;
            preferences.edit().clear().apply();
            if (previous != null) send(previous, role, "state", "state", "DISCONNECTED");
        }
    }

    private final class DeviceLink {
        final String key;
        final Candidate device;
        final EnumSet<Role> selectedRoles = EnumSet.noneOf(Role.class);
        final Runnable retry = this::open;
        Session connection;
        String state = "CONNECTING";
        Map<String, Object> battery;
        Map<String, String> hardware;
        int retryCount;

        DeviceLink(String key, Candidate device) {
            this.key = key;
            this.device = device;
        }

        void attach(Role role) {
            selectedRoles.add(role);
            if (selectedRoles.size() == 1) {
                open();
            } else {
                send(device, role, "state", "state", state);
                if (battery != null) send(device, role, "battery", "battery", battery);
                if (hardware != null) send(device, role, "manufacturer", "hardware", hardware);
            }
        }

        void release(Role role) {
            selectedRoles.remove(role);
            if (!selectedRoles.isEmpty()) return;
            links.remove(key, this);
            main.removeCallbacks(retry);
            Session previous = connection;
            connection = null;
            if (previous != null) previous.close();
        }

        void open() {
            if (selectedRoles.isEmpty() || connection != null || listener == null || !allowed.test(device.owner)) return;
            connection = new Session(device.owner, this);
            publishState("CONNECTING");
            connection.open();
        }

        void publish(String eventKind, String field, Object value) {
            for (Role role : selectedRoles) send(device, role, eventKind, field, value);
        }

        void publishState(String next) {
            state = next;
            publish("state", "state", next);
        }

        void ended(Session session, String state) {
            if (connection != session) return;
            connection = null;
            battery = null;
            hardware = null;
            if (!selectedRoles.isEmpty() && listener != null && allowed.test(session.owner)) {
                publishState("RECONNECTING");
                long delay = Math.min(60_000, 2_000L << retryCount);
                retryCount = Math.min(5, retryCount + 1);
                main.postDelayed(retry, delay);
            } else {
                publishState(state);
            }
        }
    }

    private static String kind(Role role) {
        switch (role) {
            case HEART_RATE: return "heartRate";
            case SPEED: return "speed";
            case CADENCE: return "cadence";
            case POWER: return "power";
        }
        throw new IllegalArgumentException("Unknown sensor role");
    }

    private static Role parseRole(String value) {
        if (value == null) return null;
        try {
            return Role.valueOf(value);
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }

    private static Role measurementRole(String value) {
        if (value == null) return null;
        switch (value) {
            case "heartRate": return Role.HEART_RATE;
            case "speed": return Role.SPEED;
            case "cadence": return Role.CADENCE;
            case "power": return Role.POWER;
            default: return null;
        }
    }

    static EnumSet<Role> advertisedRoles(Bundle values, int minor) {
        EnumSet<Role> roles = EnumSet.noneOf(Role.class);
        if (values.containsKey("roles")) {
            if (minor < Wire.MULTI_ROLE_DEVICE_MINOR) return roles;
            ArrayList<String> advertised = values.getStringArrayList("roles");
            if (advertised == null || advertised.size() < 2 || advertised.size() > Role.values().length) return roles;
            for (Object name : advertised) {
                Role role = name instanceof String ? parseRole((String) name) : null;
                if (role == null || !roles.add(role)) return EnumSet.noneOf(Role.class);
            }
        } else {
            Role role = parseRole(values.getString("role"));
            if (role != null && (role == Role.HEART_RATE || minor >= Wire.EXTENSION_CYCLING_SENSOR_MINOR)) {
                roles.add(role);
            }
        }
        return roles;
    }

    private static boolean validDeviceId(String id) { return id.matches("[A-Za-z0-9_.-]{1,64}"); }

    private void send(Candidate device, Role role, String kind, String key, Object value) {
        Consumer<Map<String, Object>> active = listener;
        if (active == null) return;
        Map<String, Object> event = device.describe(role);
        event.put("kind", kind);
        event.put(key, value);
        active.accept(event);
    }

    private void event(Session session, Bundle values) {
        if (!allowed.test(session.owner)) return;
        String kind = values.getString("kind", "");
        if (session.link == null) {
            if (scans.get(session.owner.packageName()) != session || !"found".equals(kind)) return;
            String id = values.getString("id", "");
            String name = values.getString("name", "").trim();
            EnumSet<Role> roles = advertisedRoles(values, session.minor);
            if (!validDeviceId(id) || name.isEmpty() || name.length() > 80 || roles.isEmpty()) return;
            Candidate target = new Candidate(session.owner, id, name, roles, roles.size() > 1);
            Candidate existing = discovered.get(target.key());
            if (existing != null ? existing.roles.equals(roles) : discovered.size() < 32) {
                discovered.put(target.key(), target);
            }
            return;
        }
        DeviceLink link = session.link;
        if (link.connection != session) return;
        switch (kind) {
            case "state":
                String state = values.getString("state", "");
                if ("CONNECTED".equals(state) && !session.connected) {
                    session.connected = true;
                    link.retryCount = 0;
                    main.removeCallbacks(session.timeout);
                    link.publishState(state);
                } else if ("FAILED".equals(state) || "DISCONNECTED".equals(state)) {
                    session.end(state);
                }
                return;
            case "heartRate":
            case "speed":
            case "cadence":
            case "power":
                Role role = measurementRole(kind);
                if (!session.connected || !link.selectedRoles.contains(role)) return;
                Number measurement = measurement(role, values);
                if (measurement != null) {
                    send(link.device, role, kind, kind.equals("heartRate") ? "bpm" : "value", measurement);
                }
                return;
            case "battery":
                Map<String, Object> observation = batteryObservation(values, session.minor);
                if (observation != null && (link.battery == null
                        || !Objects.equals(observation.get("percent"), link.battery.get("percent"))
                        || !Objects.equals(observation.get("status"), link.battery.get("status")))) {
                    observation.put("updatedAtMillis", System.currentTimeMillis());
                    link.battery = observation;
                    link.publish(kind, "battery", observation);
                }
                return;
            case "manufacturer":
                Map<String, String> hardware = manufacturerInformation(values, session.minor);
                if (hardware != null && !hardware.equals(link.hardware)) {
                    link.hardware = hardware;
                    link.publish(kind, "hardware", hardware);
                }
                return;
            default:
        }
    }

    static Map<String, Object> batteryObservation(Bundle values, int minor) {
        Map<String, Object> observation = new HashMap<>();
        if (values.containsKey("percent")) {
            int percent = values.getInt("percent", -1);
            if (percent < 0 || percent > 100) return null;
            observation.put("percent", percent);
        }
        if (minor >= Wire.SENSOR_DETAILS_MINOR && values.containsKey("status")) {
            String status = values.getString("status");
            if (status == null) return null;
            try {
                observation.put("status", BatteryStatus.valueOf(status).name());
            } catch (IllegalArgumentException unknown) {
                return null;
            }
        }
        return observation.isEmpty() ? null : observation;
    }

    static Map<String, String> manufacturerInformation(Bundle values, int minor) {
        Map<String, String> hardware = new HashMap<>();
        for (String key : new String[] {"name", "model", "serialNumber"}) {
            if ("serialNumber".equals(key) && minor < Wire.SENSOR_DETAILS_MINOR) continue;
            String text = values.getString(key);
            if (text == null) continue;
            if (text.length() > 80 || text.chars().anyMatch(Character::isISOControl)) return null;
            String trimmed = text.trim();
            if (!trimmed.isEmpty()) hardware.put(key, trimmed);
        }
        return hardware;
    }

    static Number measurement(Role role, Bundle values) {
        switch (role) {
            case HEART_RATE:
                int bpm = values.getInt("bpm", -1);
                return bpm >= 20 && bpm <= 255 ? bpm : null;
            case SPEED:
                double speed = values.getDouble("value", Double.NaN);
                return speed >= 0 && speed <= 60 ? speed : null;
            case CADENCE:
                int cadence = values.getInt("value", -1);
                return cadence >= 0 && cadence <= 254 ? cadence : null;
            case POWER:
                int power = values.getInt("value", -1);
                return power >= 0 && power <= 65534 ? power : null;
        }
        return null;
    }

    private final class Session implements ServiceConnection {
        final ExtensionCatalog.Entry owner;
        final DeviceLink link;
        final Runnable timeout = () -> end("FAILED");
        boolean bound;
        boolean connected;
        int minor;
        IXcadeyExtension service;
        final IExtensionSensorEvents events = new IExtensionSensorEvents.Stub() {
            final Map<Role, Long> lastMeasurement = new EnumMap<>(Role.class);

            @Override public synchronized void onEvent(Bundle values) {
                if (Binder.getCallingUid() != owner.uid || values == null) return;
                Role role = link == null ? null : measurementRole(values.getString("kind"));
                if (role != null) {
                    long now = SystemClock.elapsedRealtime();
                    Long previous = lastMeasurement.get(role);
                    if (previous != null && now - previous < 200) return;
                    lastMeasurement.put(role, now);
                }
                main.post(() -> event(Session.this, values));
            }
        };

        Session(ExtensionCatalog.Entry owner, DeviceLink link) {
            this.owner = owner;
            this.link = link;
        }

        void open() {
            try {
                Intent intent = new Intent(Wire.EXTENSION_ACTION).setComponent(owner.component);
                bound = context.bindService(intent, this, Context.BIND_AUTO_CREATE);
                if (!bound) {
                    end("FAILED");
                } else if (link != null) {
                    main.postDelayed(timeout, 10_000);
                }
            } catch (SecurityException denied) {
                end("FAILED");
            }
        }

        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            if (!bound) return;
            IXcadeyExtension candidate = IXcadeyExtension.Stub.asInterface(binder);
            try {
                candidate.describe(new IExtensionProbe.Stub() {
                    @Override public void onDescriptor(String id, int major, int minor) {
                        int uid = Binder.getCallingUid();
                        main.post(() -> handshake(candidate, uid, id, major, minor));
                    }
                });
            } catch (RemoteException gone) {
                end("FAILED");
            }
        }

        private void handshake(IXcadeyExtension candidate, int uid, String id, int major, int minor) {
            if (!bound || service != null) return;
            if (uid != owner.uid || !allowed.test(owner) || !owner.id.equals(id)
                    || major != Wire.PROTOCOL_MAJOR || minor < Wire.EXTENSION_DEVICE_MINOR
                    || (link != null && minor < link.device.minimumMinor())) {
                end("FAILED");
                return;
            }
            this.minor = minor;
            service = candidate;
            try {
                if (link == null) service.startDeviceScan(events);
                else service.connectDevice(link.device.id, events);
            } catch (RemoteException gone) {
                end("FAILED");
            }
        }

        @Override public void onServiceDisconnected(ComponentName name) { end("DISCONNECTED"); }
        @Override public void onBindingDied(ComponentName name) { end("DISCONNECTED"); }
        @Override public void onNullBinding(ComponentName name) { end("FAILED"); }

        void end(String state) {
            if (link == null) scans.remove(owner.packageName(), this);
            else link.ended(this, state);
            close();
        }

        void close() {
            main.removeCallbacks(timeout);
            if (service != null) {
                try { service.stopDeviceSession(events); }
                catch (RemoteException gone) { /* The previous binding is already gone. */ }
                service = null;
            }
            if (bound) {
                bound = false;
                context.unbindService(this);
            }
        }
    }

    private static final class Candidate {
        final ExtensionCatalog.Entry owner;
        final String id;
        final String name;
        final EnumSet<Role> roles;
        final boolean shared;

        Candidate(ExtensionCatalog.Entry owner, String id, String name, EnumSet<Role> roles, boolean shared) {
            this.owner = owner;
            this.id = id;
            this.name = name;
            this.roles = roles;
            this.shared = shared;
        }

        String key() { return owner.packageName() + '/' + id; }

        String linkKey(Role role) {
            return key() + '/' + (shared ? "shared" : role.name()) + '/' + owner.grantKey();
        }

        int minimumMinor() {
            if (shared) return Wire.MULTI_ROLE_DEVICE_MINOR;
            return roles.contains(Role.HEART_RATE) ? Wire.EXTENSION_DEVICE_MINOR : Wire.EXTENSION_CYCLING_SENSOR_MINOR;
        }

        Map<String, Object> describe(Role role) {
            Map<String, Object> device = new HashMap<>();
            device.put("deviceId", key());
            device.put("deviceName", name);
            device.put("extensionName", owner.label);
            device.put("role", kind(role));
            device.put("shared", shared);
            return device;
        }
    }
}
