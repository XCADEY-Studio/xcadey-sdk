package com.xcadey.sdk.host;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.os.Looper;

import com.xcadey.sdk.ConfigurationListener.Scope;
import com.xcadey.sdk.internal.Wire;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 27, manifest = Config.NONE)
public final class ExtensionSensorHostCapabilityTest {
    @Test
    public void disabledHostIgnoresSavedInputAndRetainsTheReadGrants() {
        Context app = RuntimeEnvironment.getApplication();
        Resources base = app.getResources();
        Resources capabilities = new Resources(base.getAssets(), base.getDisplayMetrics(),
                base.getConfiguration()) {
            @Override public boolean getBoolean(int id) {
                if (id == R.bool.xcadey_host_extension_sensors_enabled) return false;
                return super.getBoolean(id);
            }
        };
        Context host = new ContextWrapper(app) {
            @Override public Context getApplicationContext() { return this; }
            @Override public Resources getResources() { return capabilities; }
        };
        ExtensionCatalog.Entry entry = new ExtensionCatalog.Entry(
                new ComponentName("test.sensor", "test.sensor.Device"), 20001, "sensor",
                "Sensor", "installed", Collections.emptyMap());
        String owner = entry.packageName();
        String grant = entry.grantKey();
        String inputKey = owner + "/" + Wire.PERMISSION_EXTENSION_SENSORS;
        app.getSharedPreferences("xcadey_extension_grants_v1", Context.MODE_PRIVATE)
                .edit().putString(owner, grant).apply();
        SharedPreferences operations = app.getSharedPreferences(
                "xcadey_extension_operation_grants_v1", Context.MODE_PRIVATE);
        operations.edit().putString(inputKey, grant).apply();
        SharedPreferences selection = app.getSharedPreferences("xcadey_extension_device_v1",
                Context.MODE_PRIVATE);
        selection.edit().putString("owner", owner).putString("grant", grant)
                .putString("id", "heart").putString("name", "Saved heart-rate input").apply();

        ExtensionRuntime runtime = ExtensionRuntime.get(host);
        assertFalse(runtime.supportsExtensionSensors());
        assertFalse(ExtensionManagement.Permission.EXTENSION_SENSORS.appliesTo(runtime, entry));
        assertFalse(runtime.hasOperationAccess(entry, Wire.PERMISSION_EXTENSION_SENSORS));

        List<Map<String, Object>> events = new ArrayList<>();
        List<List<Map<String, Object>>> scanResults = new ArrayList<>();
        runtime.observeExtensionDevices(events::add);
        runtime.resumeExtensionDevices();
        runtime.scanExtensionDevices(scanResults::add);
        assertFalse(runtime.connectExtensionDevice(owner + "/heart", "heartRate"));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(Collections.singletonList(Collections.emptyList()), scanResults);
        assertTrue(events.isEmpty());
        assertEquals(owner, selection.getString("owner", null));

        operations.edit().remove(inputKey).apply();
        runtime.setOperationAccess(entry, Wire.PERMISSION_EXTENSION_SENSORS, true);
        assertFalse(operations.contains(inputKey));
        runtime.setLiveRideEnabled(entry, true);
        runtime.setConfigurationAccess(entry, Scope.SAVED_SENSORS, true);
        assertTrue(runtime.isLiveRideEnabled(entry));
        assertTrue(runtime.hasConfigurationAccess(entry, Scope.SAVED_SENSORS));
    }
}
