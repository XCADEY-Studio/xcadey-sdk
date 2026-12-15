package com.xcadey.sdk.host;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.xcadey.sdk.RideState;
import com.xcadey.sdk.internal.Wire;

import org.junit.Test;

public final class ExtensionOperationStateTest {
    @Test
    public void fitAlertMarkersUseTheFitGrantAndOnlyAcceptAlertCodes() {
        assertEquals(Wire.PERMISSION_FIT, ExtensionOperations.permission(Wire.WRITE_FIT_ALERT_EVENT));
        assertFalse(ExtensionOperations.rideAllows(Wire.WRITE_FIT_ALERT_EVENT, RideState.IDLE));
        assertTrue(ExtensionOperations.rideAllows(Wire.WRITE_FIT_ALERT_EVENT, RideState.RECORDING));
        assertTrue(ExtensionOperations.rideAllows(Wire.WRITE_FIT_ALERT_EVENT, RideState.PAUSED_MANUALLY));
        assertTrue(Wire.validFitAlertEvent(19, 250));
        assertTrue(Wire.validFitAlertEvent(23, 12345));
        assertFalse(Wire.validFitAlertEvent(19, 0xffff));
        assertFalse(Wire.validFitAlertEvent(23, 0xffffffffL));
        assertFalse(Wire.validFitAlertEvent(0, 0));
        assertFalse(Wire.validFitAlertEvent(9, 0));
    }

    @Test
    public void onlyARecordingRideCanPauseOrMarkALap() {
        for (RideState state : RideState.values()) {
            if (state == RideState.RECORDING) {
                assertTrue(ExtensionOperations.rideAllows(Wire.PAUSE_RIDE, state));
                assertTrue(ExtensionOperations.rideAllows(Wire.MARK_LAP, state));
            } else {
                assertFalse(ExtensionOperations.rideAllows(Wire.PAUSE_RIDE, state));
                assertFalse(ExtensionOperations.rideAllows(Wire.MARK_LAP, state));
            }
        }
    }

    @Test
    public void onlyManualPauseCanResumeAndOtherEffectsRespectTheirContexts() {
        assertTrue(ExtensionOperations.rideAllows(Wire.RESUME_RIDE, RideState.PAUSED_MANUALLY));
        assertFalse(ExtensionOperations.rideAllows(Wire.RESUME_RIDE, RideState.PAUSED_AUTOMATICALLY));
        assertFalse(ExtensionOperations.rideAllows(Wire.RIDE_ALERT, RideState.IDLE));
        assertFalse(ExtensionOperations.rideAllows(Wire.SCREEN_OFF, RideState.IDLE));
        assertTrue(ExtensionOperations.rideAllows(Wire.SYSTEM_NOTIFICATION, RideState.IDLE));
        assertTrue(ExtensionOperations.rideAllows(Wire.HTTP_REQUEST, RideState.IDLE));
    }

    @Test
    public void launcherBackgroundHasItsOwnGrantAndRequiresAnIdleRide() {
        assertEquals(Wire.PERMISSION_WALLPAPER,
                ExtensionOperations.permission(Wire.APPLY_LAUNCHER_BACKGROUND));
        assertTrue(ExtensionOperations.rideAllows(Wire.APPLY_LAUNCHER_BACKGROUND, RideState.IDLE));
        assertFalse(ExtensionOperations.rideAllows(Wire.APPLY_LAUNCHER_BACKGROUND, RideState.RECORDING));
        assertFalse(ExtensionOperations.rideAllows(Wire.APPLY_LAUNCHER_BACKGROUND, RideState.PAUSED_MANUALLY));
    }

    @Test
    public void mapPoiUsesTheMapGrantAndRequiresAnActiveRide() {
        assertEquals(Wire.PERMISSION_MAP, ExtensionOperations.permission(Wire.SET_MAP_POI));
        assertFalse(ExtensionOperations.rideAllows(Wire.SET_MAP_POI, RideState.IDLE));
        assertTrue(ExtensionOperations.rideAllows(Wire.SET_MAP_POI, RideState.RECORDING));
        assertTrue(ExtensionOperations.rideAllows(Wire.SET_MAP_POI, RideState.PAUSED_MANUALLY));
    }

    @Test
    public void rideUiActionsRequireTheirOwnGrantAndARecordingRide() {
        for (int action : new int[] {Wire.PREVIOUS_RIDE_PAGE, Wire.NEXT_RIDE_PAGE,
                Wire.OPEN_QUICK_SETTINGS, Wire.OPEN_RIDE_SHORTCUTS, Wire.BACK_IN_RIDE_PANEL,
                Wire.CONFIRM_IN_RIDE_PANEL}) {
            assertEquals(Wire.PERMISSION_RIDE_UI, ExtensionOperations.permission(action));
            for (RideState state : RideState.values()) {
                assertEquals(state == RideState.RECORDING, ExtensionOperations.rideAllows(action, state));
            }
        }
    }

    @Test
    public void fileOperationsUseSeparateGrantsAndCourseImportWaitsForAnIdleRide() {
        for (int operation = Wire.SET_MAP_OVERLAY_FILE; operation <= Wire.IMPORT_COURSE; operation++) {
            int expected = operation == Wire.IMPORT_COURSE
                    ? Wire.PERMISSION_IMPORT_COURSE : Wire.PERMISSION_OFFLINE_OVERLAYS;
            assertEquals(expected, ExtensionOperations.permission(operation));
            assertTrue(Wire.isMapFileAction(operation));
        }
        assertTrue(ExtensionOperations.rideAllows(Wire.SET_MAP_OVERLAY_FILE, RideState.RECORDING));
        assertTrue(ExtensionOperations.rideAllows(Wire.LIST_MAP_OVERLAY_FILES, RideState.PAUSED_MANUALLY));
        assertTrue(ExtensionOperations.rideAllows(Wire.IMPORT_COURSE, RideState.IDLE));
        assertFalse(ExtensionOperations.rideAllows(Wire.IMPORT_COURSE, RideState.RECORDING));
        assertFalse(Wire.validMapOverlayId(".hidden"));
        assertFalse(Wire.validMapOverlayId("a/b"));
        assertTrue(Wire.validMapOverlayId("trailforks-spain_v2.1"));
    }
}
