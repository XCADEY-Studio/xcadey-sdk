package com.xcadey.sdk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 27, manifest = Config.NONE)
public final class SavedSensorDetailsTest {
    @Test
    public void decodesComponentsAndRatiosWithoutInventingMissingTeeth() throws Exception {
        SavedSensor sensor = new SavedSensor(new JSONObject(
                "{\"details\":{\"manufacturer\":\"Example\"},"
                + "\"components\":{\"rearDerailleur\":{\"batteryPercent\":80,"
                + "\"batteryUpdatedAtMillis\":101}},\"gearInfo\":{\"frontCount\":2,"
                + "\"rearCount\":3,\"frontTeeth\":[34,50],\"rearTeeth\":[11,null,32]}}"));

        assertEquals("Example", sensor.details().manufacturer());
        SavedSensor.DeviceDetail derailleur = sensor.components().get("rearDerailleur");
        assertEquals(Integer.valueOf(80), derailleur.batteryPercent());
        assertEquals(Long.valueOf(101), derailleur.batteryUpdatedAtMillis());
        assertNull(derailleur.serialNumber());
        assertEquals(2, sensor.gearInfo().maxFrontGears());
        assertEquals(3, sensor.gearInfo().maxRearGears());
        assertEquals(Arrays.asList(11, null, 32), sensor.gearInfo().rearTeeth());
        assertEquals(34.0 / 32, sensor.gearInfo().ratio(1, 3), 0.000001);
        assertNull(sensor.gearInfo().ratio(1, 2));
        assertNull(sensor.gearInfo().ratio(1, 4));
    }

    @Test
    public void olderSnapshotsRemainReadable() throws Exception {
        SavedSensor sensor = new SavedSensor(new JSONObject("{\"name\":\"Older sensor\"}"));
        assertEquals("Older sensor", sensor.name());
        assertNull(sensor.details());
        assertNull(sensor.gearInfo());
        assertTrue(sensor.components().isEmpty());
        assertNull(new BikeConfiguration(new JSONObject("{\"id\":\"one\"}")).odometerMeters());
        assertEquals(42.5, new BikeConfiguration(
                new JSONObject("{\"odometerMeters\":42.5}")).odometerMeters(), 0);
    }
}
