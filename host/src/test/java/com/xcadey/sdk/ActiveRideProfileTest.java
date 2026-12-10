package com.xcadey.sdk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 27, manifest = Config.NONE)
public final class ActiveRideProfileTest {
    @Test
    public void decodesSlotsAutomaticPagesAndCanonicalSettings() throws Exception {
        JSONObject values = new JSONObject("{\"index\":2,\"rideActive\":true,"
                + "\"dataPages\":[{\"id\":\"main\",\"layout\":\"l2\",\"slots\":["
                + "{\"builtInFieldId\":\"speed\"},{\"extensionFieldId\":\"extension:timer\","
                + "\"label\":\"Timer\",\"graphical\":true}]}],"
                + "\"automaticSensorPages\":{\"power\":{\"id\":\"sensor_power\",\"slots\":[]}},"
                + "\"autoLap\":{\"mode\":\"distance\",\"distanceMeters\":5000,\"timeSeconds\":600},"
                + "\"alerts\":{\"speed\":{\"enabled\":true,\"minimum\":3.5,\"maximum\":5}}}");
        ActiveRideProfile profile = new ActiveRideProfile(values);
        assertEquals(2, profile.index());
        assertTrue(profile.isRideActive());
        assertEquals("main", profile.dataPages().get(0).id());
        assertEquals("speed", profile.dataPages().get(0).slots().get(0).builtInFieldId());
        ActiveRideProfile.Slot extension = profile.dataPages().get(0).slots().get(1);
        assertNull(extension.builtInFieldId());
        assertEquals("extension:timer", extension.extensionFieldId());
        assertTrue(extension.graphical());
        assertEquals("sensor_power", profile.automaticSensorPages().get("power").id());
        assertEquals(5000, profile.autoLap().distanceMeters(), 0);
        assertTrue(profile.alerts().speedMetersPerSecond().enabled());
        assertEquals(3.5, profile.alerts().speedMetersPerSecond().minimum(), 0);
    }
}
