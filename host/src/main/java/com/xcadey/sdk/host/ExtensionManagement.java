package com.xcadey.sdk.host;

import android.content.Context;
import android.os.Bundle;
import android.content.res.Configuration;
import android.content.res.Resources;

import com.xcadey.sdk.ConfigurationListener.Scope;
import com.xcadey.sdk.internal.Wire;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/** Host-only adapter for presenting installed extensions and editing their grants. */
public final class ExtensionManagement {
    private final Context context;
    private final ExtensionRuntime runtime;

    public ExtensionManagement(Context context) {
        this.context = context.getApplicationContext();
        runtime = ExtensionRuntime.get(this.context);
    }

    public List<Map<String, Object>> list() {
        List<Map<String, Object>> extensions = new ArrayList<>();
        for (ExtensionCatalog.Entry entry : runtime.installed()) {
            extensions.add(summary(entry));
        }
        return extensions;
    }

    public Map<String, Object> details(String packageName, String language) {
        ExtensionCatalog.Entry entry = runtime.findInstalled(packageName);
        if (entry == null) return null;

        Configuration configuration = new Configuration(context.getResources().getConfiguration());
        configuration.setLocale(Locale.forLanguageTag(language.replace('_', '-')));
        Resources strings = context.createConfigurationContext(configuration).getResources();
        Map<String, Object> details = summary(entry);
        details.put("identity", entry.grantKey());
        details.put("enableDescription", strings.getString(entry.fields.isEmpty()
                ? R.string.xcadey_host_enable : R.string.xcadey_host_enable_fields));
        details.put("enableFailed", strings.getString(R.string.xcadey_host_enable_failed));
        List<Map<String, Object>> permissions = new ArrayList<>();
        for (Permission permission : Permission.values()) {
            if (!permission.appliesTo(runtime, entry)) continue;
            Map<String, Object> grant = new LinkedHashMap<>();
            grant.put("id", permission.name());
            grant.put("group", permission.group);
            grant.put("label", strings.getString(permission.label));
            grant.put("granted", permission.isGranted(runtime, entry));
            permissions.add(grant);
        }
        details.put("permissions", permissions);
        details.put("declaresPermissions", entry.declaresPermissions());
        return details;
    }

    public void setEnabled(String packageName, String identity, boolean enabled,
            Consumer<Boolean> result) {
        ExtensionCatalog.Entry entry = matchingEntry(packageName, identity);
        if (entry == null) {
            result.accept(false);
        } else if (runtime.isEnabled(entry) == enabled) {
            result.accept(true);
        } else if (enabled) {
            runtime.requestEnable(entry, result);
        } else {
            runtime.revoke(packageName);
            result.accept(true);
        }
    }

    public boolean setPermission(String packageName, String identity, String id, boolean granted) {
        ExtensionCatalog.Entry entry = matchingEntry(packageName, identity);
        if (entry == null || !runtime.isEnabled(entry)) return false;
        Permission permission = Permission.find(id);
        if (permission == null || !permission.appliesTo(runtime, entry)) return false;
        permission.setGranted(runtime, entry, granted);
        return true;
    }

    public boolean allowAll(String packageName, String identity, List<String> expected) {
        ExtensionCatalog.Entry entry = matchingEntry(packageName, identity);
        if (entry == null || !entry.declaresPermissions() || !runtime.isEnabled(entry)) return false;
        List<Permission> permissions = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        for (Permission permission : Permission.values()) {
            if (!permission.appliesTo(runtime, entry)) continue;
            permissions.add(permission);
            ids.add(permission.name());
        }
        if (permissions.isEmpty() || expected.size() != ids.size()
                || !new HashSet<>(expected).equals(new HashSet<>(ids))) return false;
        for (Permission permission : permissions) {
            if (!permission.isGranted(runtime, entry)) permission.setGranted(runtime, entry, true);
        }
        return true;
    }

    public boolean isInstalledExtension(String packageName) {
        return runtime.findInstalled(packageName) != null;
    }

    static Bundle permissionStates(ExtensionRuntime runtime, ExtensionCatalog.Entry entry) {
        Bundle states = new Bundle();
        for (Permission permission : Permission.values()) {
            int state = !entry.requests(permission) ? Wire.PERMISSION_NOT_DECLARED
                    : !permission.available(runtime, entry) ? Wire.PERMISSION_UNSUPPORTED
                    : permission.isGranted(runtime, entry) ? Wire.PERMISSION_GRANTED : Wire.PERMISSION_DENIED;
            states.putInt(permission.name(), state);
        }
        Bundle result = new Bundle();
        result.putBoolean("enabled", runtime.isEnabled(entry));
        result.putBundle("states", states);
        return result;
    }

    private ExtensionCatalog.Entry matchingEntry(String packageName, String identity) {
        ExtensionCatalog.Entry entry = runtime.findInstalled(packageName);
        return entry != null && entry.grantKey().equals(identity) ? entry : null;
    }

    private Map<String, Object> summary(ExtensionCatalog.Entry entry) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("packageName", entry.packageName());
        item.put("label", entry.label);
        item.put("enabled", runtime.isEnabled(entry));
        return item;
    }

    enum Permission {
        LIVE_RIDE("ride", R.string.xcadey_host_live_ride, null, 0),
        PUBLISH_FIELD_STREAMS("ride", R.string.xcadey_host_publish_field_streams, Wire.PERMISSION_PUBLISH_FIELD_STREAMS),
        READ_FIELD_STREAMS("ride", R.string.xcadey_host_read_field_streams, Wire.PERMISSION_READ_FIELD_STREAMS),
        PUBLISH_NAMED_FIELDS("ride", R.string.xcadey_host_publish_named_fields, Wire.PERMISSION_PUBLISH_NAMED_FIELDS),
        READ_NAMED_FIELDS("ride", R.string.xcadey_host_read_named_fields, Wire.PERMISSION_READ_NAMED_FIELDS),
        ACTIVE_PROFILE("ride", R.string.xcadey_host_active_profile, Scope.ACTIVE_RIDE_PROFILE),
        RIDE_WORKOUT("ride", R.string.xcadey_host_ride_workout, Scope.RIDE_WORKOUT),
        RIDE_CONTROL("ride", R.string.xcadey_host_control, Wire.PERMISSION_RIDE_CONTROL),
        RIDE_UI("ride", R.string.xcadey_host_ride_ui, Wire.PERMISSION_RIDE_UI),
        BONUS_ACTIONS("ride", R.string.xcadey_host_bonus_actions, Wire.PERMISSION_BONUS_ACTIONS),
        FIT("ride", R.string.xcadey_host_fit, Wire.PERMISSION_FIT),
        RIDER_PROFILE("profile", R.string.xcadey_host_rider_profile, Scope.RIDER_PROFILE),
        BIKES("profile", R.string.xcadey_host_bikes, Scope.BIKES),
        SAVED_SENSORS("profile", R.string.xcadey_host_saved_sensors, Scope.SAVED_SENSORS),
        LOCATION("map", R.string.xcadey_host_location, Scope.RIDING_LOCATION),
        NAVIGATION("map", R.string.xcadey_host_navigation, Scope.RIDE_NAVIGATION),
        MAP_ZOOM("map", R.string.xcadey_host_map_zoom, Scope.MAP_ZOOM),
        MAP("map", R.string.xcadey_host_map, Wire.PERMISSION_MAP),
        OFFLINE_OVERLAYS("map", R.string.xcadey_host_offline_overlays, Wire.PERMISSION_OFFLINE_OVERLAYS),
        IMPORT_COURSE("map", R.string.xcadey_host_import_course, Wire.PERMISSION_IMPORT_COURSE),
        SAVED_POIS("map", R.string.xcadey_host_pois, Scope.SAVED_POIS),
        EXTENSION_SENSORS("device", R.string.xcadey_host_extension_sensors, Wire.PERMISSION_EXTENSION_SENSORS),
        RADIOS("device", R.string.xcadey_host_radios, Wire.PERMISSION_RADIOS),
        DEVICE_INFO("device", R.string.xcadey_host_device_info, Scope.DEVICE_INFO),
        DEVICE_SERIAL("device", R.string.xcadey_host_device_serial, Scope.DEVICE_SERIAL),
        NETWORK("device", R.string.xcadey_host_network, Wire.PERMISSION_NETWORK),
        REMINDERS("system", R.string.xcadey_host_reminders, Wire.PERMISSION_REMINDERS),
        WALLPAPER("system", R.string.xcadey_host_wallpaper, Wire.PERMISSION_WALLPAPER),
        AUDIO_SETTINGS("system", R.string.xcadey_host_audio_settings, Scope.AUDIO_ALERT_SETTINGS);

        final String group;
        final int label;
        final Scope scope;
        final int operation;

        static Permission find(String id) {
            for (Permission permission : values()) {
                if (permission.name().equals(id)) return permission;
            }
            return null;
        }

        static Permission forScope(Scope scope) {
            Scope lookup = scope == Scope.RIDE_ROUTE ? Scope.RIDE_NAVIGATION : scope;
            for (Permission permission : values()) {
                if (permission.scope == lookup) return permission;
            }
            return null;
        }

        static Permission forOperation(int operation) {
            if (operation == 0) return null;
            for (Permission permission : values()) {
                if (permission.operation == operation) return permission;
            }
            return null;
        }

        boolean appliesTo(ExtensionRuntime runtime, ExtensionCatalog.Entry entry) {
            return entry.requests(this) && available(runtime, entry);
        }

        private boolean available(ExtensionRuntime runtime, ExtensionCatalog.Entry entry) {
            if (!runtime.supportsOperationPermission(operation)) return false;
            if (this == BONUS_ACTIONS) return !entry.actions.isEmpty();
            if (this == PUBLISH_FIELD_STREAMS) return !entry.sharedFields.isEmpty();
            if (this == PUBLISH_NAMED_FIELDS) return !entry.namedStreams.isEmpty();
            return true;
        }

        Permission(String group, int label, Scope scope) {
            this(group, label, scope, 0);
        }

        Permission(String group, int label, int operation) {
            this(group, label, null, operation);
        }

        Permission(String group, int label, Scope scope, int operation) {
            this.group = group;
            this.label = label;
            this.scope = scope;
            this.operation = operation;
        }

        boolean isGranted(ExtensionRuntime runtime, ExtensionCatalog.Entry entry) {
            if (this == LIVE_RIDE) return runtime.isLiveRideEnabled(entry);
            if (scope != null) return runtime.hasConfigurationAccess(entry, scope);
            return runtime.hasOperationAccess(entry, operation);
        }

        void setGranted(ExtensionRuntime runtime, ExtensionCatalog.Entry entry, boolean granted) {
            if (this == LIVE_RIDE) runtime.setLiveRideEnabled(entry, granted);
            else if (scope != null) runtime.setConfigurationAccess(entry, scope, granted);
            else runtime.setOperationAccess(entry, operation, granted);
        }
    }
}
