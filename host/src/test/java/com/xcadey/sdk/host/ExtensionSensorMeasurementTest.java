package com.xcadey.sdk.host;

import android.os.Bundle;

import com.xcadey.sdk.ExtensionSensors.Role;
import com.xcadey.sdk.internal.Wire;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Map;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 27)
public class ExtensionSensorMeasurementTest {
    @Test public void validatesSensorDetailsAndKeepsPercentOnlyCompatibility() {
        Bundle data = new Bundle();
        data.putInt("percent", 0);
        assertEquals(0, ExtensionDeviceRuntime.batteryObservation(data, Wire.MAP_OVERLAY_BATCH_MINOR)
                .get("percent"));
        data.putString("status", "LOW");
        assertEquals("LOW", ExtensionDeviceRuntime.batteryObservation(data, Wire.SENSOR_DETAILS_MINOR)
                .get("status"));
        data.remove("percent");
        assertEquals(1, ExtensionDeviceRuntime.batteryObservation(data, Wire.SENSOR_DETAILS_MINOR).size());
        assertNull(ExtensionDeviceRuntime.batteryObservation(data, Wire.MAP_OVERLAY_BATCH_MINOR));
        data.putInt("percent", 101);
        assertNull(ExtensionDeviceRuntime.batteryObservation(data, Wire.SENSOR_DETAILS_MINOR));
        data.remove("percent");
        data.putString("status", "BAD_STATUS");
        assertNull(ExtensionDeviceRuntime.batteryObservation(data, Wire.SENSOR_DETAILS_MINOR));

        Bundle hardware = new Bundle();
        hardware.putString("name", "  Vendor  ");
        hardware.putString("model", "Model");
        hardware.putString("serialNumber", "SN1");
        assertEquals(Map.of("name", "Vendor", "model", "Model", "serialNumber", "SN1"),
                ExtensionDeviceRuntime.manufacturerInformation(hardware, Wire.SENSOR_DETAILS_MINOR));
        assertNull(ExtensionDeviceRuntime.manufacturerInformation(hardware, Wire.MAP_OVERLAY_BATCH_MINOR)
                .get("serialNumber"));
        hardware.putString("serialNumber", "bad\nserial");
        assertNull(ExtensionDeviceRuntime.manufacturerInformation(hardware, Wire.SENSOR_DETAILS_MINOR));
    }

    @Test public void aSharedDeviceDeclaresUniqueRolesAndRequiresProtocol129() {
        Bundle device = new Bundle();
        device.putStringArrayList("roles", new ArrayList<>(Arrays.asList("POWER", "CADENCE")));
        assertEquals(EnumSet.of(Role.POWER, Role.CADENCE),
                ExtensionDeviceRuntime.advertisedRoles(device, Wire.MULTI_ROLE_DEVICE_MINOR));
        assertTrue(ExtensionDeviceRuntime.advertisedRoles(device, Wire.RIDE_PANEL_MINOR).isEmpty());
        device.putStringArrayList("roles", new ArrayList<>(Arrays.asList("POWER", "POWER")));
        assertTrue(ExtensionDeviceRuntime.advertisedRoles(device, Wire.MULTI_ROLE_DEVICE_MINOR).isEmpty());
        device.remove("roles");
        device.putString("role", "POWER");
        assertEquals(EnumSet.of(Role.POWER),
                ExtensionDeviceRuntime.advertisedRoles(device, Wire.EXTENSION_CYCLING_SENSOR_MINOR));
        assertTrue(ExtensionDeviceRuntime.advertisedRoles(device, Wire.EXTENSION_DEVICE_MINOR).isEmpty());
    }

    @Test public void distinguishesMeasuredZeroFromMissingOrInvalidData() {
        for (Role role : Role.values()) {
            assertNull(ExtensionDeviceRuntime.measurement(role, new Bundle()));
        }

        Bundle measurement = new Bundle();
        measurement.putDouble("value", 0.0);
        assertEquals(0.0, ExtensionDeviceRuntime.measurement(Role.SPEED, measurement));
        measurement.putDouble("value", Double.POSITIVE_INFINITY);
        assertNull(ExtensionDeviceRuntime.measurement(Role.SPEED, measurement));

        measurement.putInt("value", 0);
        assertEquals(0, ExtensionDeviceRuntime.measurement(Role.CADENCE, measurement));
        assertEquals(0, ExtensionDeviceRuntime.measurement(Role.POWER, measurement));
        measurement.putInt("value", 255);
        assertNull(ExtensionDeviceRuntime.measurement(Role.CADENCE, measurement));
        measurement.putInt("value", 65535);
        assertNull(ExtensionDeviceRuntime.measurement(Role.POWER, measurement));

        measurement.putInt("bpm", 118);
        assertEquals(118, ExtensionDeviceRuntime.measurement(Role.HEART_RATE, measurement));
    }
}
