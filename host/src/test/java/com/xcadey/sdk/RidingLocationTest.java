package com.xcadey.sdk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(manifest = Config.NONE, sdk = 27)
public class RidingLocationTest {
    @Test public void headingIsOptionalAndAcceptsTrueNorth() throws Exception {
        JSONObject fix = new JSONObject().put("latitude", 23).put("longitude", 113);
        assertNull(new RidingLocation(fix).headingDegrees());
        assertEquals(Double.valueOf(0), new RidingLocation(fix.put("headingDegrees", 0)).headingDegrees());
        assertEquals(Double.valueOf(315.5), new RidingLocation(fix.put("headingDegrees", 315.5)).headingDegrees());
        assertNull(new RidingLocation(fix.put("headingDegrees", 360)).headingDegrees());
        assertNull(new RidingLocation(fix.put("headingDegrees", -1)).headingDegrees());
    }

    @Test public void speedAndEllipsoidHeightAreOptionalAndPreserveValidZeroes() throws Exception {
        JSONObject fix = new JSONObject().put("latitude", 23).put("longitude", 113);
        RidingLocation older = new RidingLocation(fix);
        assertNull(older.gpsSpeedMetersPerSecond());
        assertNull(older.ellipsoidAltitudeMeters());
        assertNull(older.verticalAccuracyMeters());

        RidingLocation stationary = new RidingLocation(fix.put("gpsSpeedMetersPerSecond", 0)
                .put("ellipsoidAltitudeMeters", -7.5).put("verticalAccuracyMeters", 4.25));
        assertEquals(Double.valueOf(0), stationary.gpsSpeedMetersPerSecond());
        assertEquals(Double.valueOf(-7.5), stationary.ellipsoidAltitudeMeters());
        assertEquals(Double.valueOf(4.25), stationary.verticalAccuracyMeters());

        RidingLocation missingSpeed = new RidingLocation(fix.put("gpsSpeedMetersPerSecond", -1)
                .put("ellipsoidAltitudeMeters", 0).put("verticalAccuracyMeters", 0));
        assertNull(missingSpeed.gpsSpeedMetersPerSecond());
        assertEquals(Double.valueOf(0), missingSpeed.ellipsoidAltitudeMeters());
        assertNull(missingSpeed.verticalAccuracyMeters());
    }
}
