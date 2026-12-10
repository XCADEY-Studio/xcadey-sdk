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
public final class ExtensionWorkoutRpeTest {
    @Test
    public void pedalingAverageRequiresAnActiveRideAndSessionFieldNumbers() {
        int operation = Wire.WRITE_FIT_AVERAGE_PEDALING_METRIC;
        assertEquals(Wire.PERMISSION_FIT, ExtensionOperations.permission(operation));
        assertFalse(ExtensionOperations.rideAllows(operation, RideState.IDLE));
        assertTrue(ExtensionOperations.rideAllows(operation, RideState.RECORDING));
        assertTrue(ExtensionOperations.rideAllows(operation, RideState.PAUSED_MANUALLY));

        Bundle payload = new Bundle();
        payload.putInt("sessionField", 103);
        payload.putInt("rawValue", 200);
        assertTrue(ExtensionOperations.validFitPedalingMetric(operation, payload));
        payload.putInt("rawValue", 201);
        assertFalse(ExtensionOperations.validFitPedalingMetric(operation, payload));
        payload.putInt("rawValue", 130);
        payload.putInt("sessionField", 45);
        assertFalse(ExtensionOperations.validFitPedalingMetric(operation, payload));
    }

    @Test
    public void sessionRpeUsesFitGrantAndOnlyAcceptsRawTenthsInRange() {
        int action = Wire.WRITE_FIT_WORKOUT_RPE;
        assertEquals(Wire.PERMISSION_FIT, ExtensionOperations.permission(action));
        assertFalse(ExtensionOperations.rideAllows(action, RideState.IDLE));
        assertTrue(ExtensionOperations.rideAllows(action, RideState.RECORDING));
        assertTrue(ExtensionOperations.rideAllows(action, RideState.PAUSED_MANUALLY));

        Bundle payload = new Bundle();
        assertFalse(ExtensionOperations.validWorkoutRating(action, payload));
        for (int value : new int[] {-1, 0, 74, 100, 101, 255}) {
            payload.putInt("workoutRpe", value);
            assertEquals(value >= 0 && value <= 100, ExtensionOperations.validWorkoutRating(action, payload));
        }
    }

    @Test
    public void workoutFeelRequiresTheFitGrantAndItsOwnPayloadKey() {
        int action = Wire.WRITE_FIT_WORKOUT_FEEL;
        assertEquals(Wire.PERMISSION_FIT, ExtensionOperations.permission(action));
        assertFalse(ExtensionOperations.rideAllows(action, RideState.IDLE));
        assertTrue(ExtensionOperations.rideAllows(action, RideState.PAUSED_MANUALLY));
        assertTrue(ExtensionOperations.rideAllows(action, RideState.RECORDING));
        Bundle payload = new Bundle();
        payload.putInt("workoutRpe", 74);
        assertFalse(ExtensionOperations.validWorkoutRating(action, payload));
        for (int value : new int[] {-1, 0, 75, 100, 101, 255}) {
            payload.putInt("workoutFeel", value);
            assertEquals(value >= 0 && value <= 100, ExtensionOperations.validWorkoutRating(action, payload));
        }
    }
}
