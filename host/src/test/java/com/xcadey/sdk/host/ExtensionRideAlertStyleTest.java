package com.xcadey.sdk.host;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.os.Bundle;

import com.xcadey.sdk.RideState;
import com.xcadey.sdk.internal.Wire;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 27, manifest = Config.NONE)
public final class ExtensionRideAlertStyleTest {
    @Test
    public void usesExistingRemindersGrantAndRequiresARide() {
        int alert = Wire.SHOW_STYLED_RIDE_ALERT;
        assertEquals(Wire.PERMISSION_REMINDERS, ExtensionOperations.permission(alert));
        assertTrue(ExtensionOperations.rideAllows(alert, RideState.RECORDING));
        assertFalse(ExtensionOperations.rideAllows(alert, RideState.IDLE));
    }

    @Test
    public void validatesOpaqueColorsAndBoundedPng() {
        Bundle alert = new Bundle();
        alert.putString("id", "nutrition");
        alert.putString("title", "Nutrition reminder");
        alert.putInt("durationMillis", 5000);
        alert.putInt("backgroundColor", 0xffffedb3);
        alert.putInt("textColor", 0xff16324f);
        assertTrue(ExtensionOperations.validStyledAlert(alert));
        alert.putInt("textColor", 0x0016324f);
        assertFalse(ExtensionOperations.validStyledAlert(alert));
        alert.remove("textColor");
        alert.putByteArray("iconPng", new byte[Wire.MAX_RIDE_ALERT_ICON_BYTES + 1]);
        assertFalse(ExtensionOperations.validStyledAlert(alert));
    }

    @Test
    public void persistentReminderUsesTheSameStyleLimitsWithoutATimer() {
        Bundle alert = new Bundle();
        alert.putString("id", "nutrition");
        alert.putString("title", "Nutrition reminder");
        alert.putInt("backgroundColor", 0xffffedb3);
        assertTrue(ExtensionOperations.validPersistentAlert(alert));
        assertFalse(ExtensionOperations.validStyledAlert(alert));
        alert.putInt("durationMillis", 0);
        assertFalse(ExtensionOperations.validPersistentAlert(alert));
        alert.remove("durationMillis");
        alert.putInt("textColor", 0x0016324f);
        assertFalse(ExtensionOperations.validPersistentAlert(alert));
    }

    @Test
    public void persistentReminderAndClearRequireRemindersGrantAndAnActiveRide() {
        for (int operation : new int[] {Wire.SHOW_PERSISTENT_RIDE_ALERT, Wire.CLEAR_RIDE_ALERT}) {
            assertEquals(Wire.PERMISSION_REMINDERS, ExtensionOperations.permission(operation));
            assertTrue(ExtensionOperations.rideAllows(operation, RideState.RECORDING));
            assertTrue(ExtensionOperations.rideAllows(operation, RideState.PAUSED_MANUALLY));
            assertFalse(ExtensionOperations.rideAllows(operation, RideState.IDLE));
        }
    }
}
