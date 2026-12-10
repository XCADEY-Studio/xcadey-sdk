package com.xcadey.sdk.host;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import android.os.Bundle;

import com.xcadey.sdk.RideMetrics;
import com.xcadey.sdk.GraphicFieldConfig;
import com.xcadey.sdk.NumericFieldConfig;
import com.xcadey.sdk.internal.Wire;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 27, manifest = Config.NONE)
public final class ExtendedMetricFieldsTest {
    @Test
    public void numericStatusAndFormatMergeAndClearIndependently() {
        Bundle status = new Bundle();
        status.putString(Wire.FIELD_STATUS_MESSAGE, "Waiting");
        status.putInt(Wire.FIELD_STATUS_COLOR, 0xffad5500);
        NumericFieldConfig waiting = FieldRuntime.mergeNumericDisplay(null, status);
        assertEquals("Waiting", waiting.statusMessage());
        assertEquals(Integer.valueOf(0xffad5500), waiting.statusColor());

        Bundle format = new Bundle();
        format.putString(Wire.FIELD_FORMAT, "duration");
        NumericFieldConfig formatted = FieldRuntime.mergeNumericDisplay(waiting, format);
        assertEquals(GraphicFieldConfig.Format.DURATION, formatted.format());
        assertEquals("Waiting", formatted.statusMessage());

        status.putString(Wire.FIELD_STATUS_MESSAGE, "invalid\nstatus");
        assertEquals("Waiting", FieldRuntime.mergeNumericDisplay(formatted, status).statusMessage());

        Bundle clear = new Bundle();
        clear.putString(Wire.FIELD_STATUS_MESSAGE, "");
        NumericFieldConfig restored = FieldRuntime.mergeNumericDisplay(formatted, clear);
        assertNull(restored.statusMessage());
        assertNull(restored.statusColor());
        assertEquals(GraphicFieldConfig.Format.DURATION, restored.format());

        format.putString(Wire.FIELD_FORMAT, "none");
        assertNull(FieldRuntime.mergeNumericDisplay(restored, format));
    }

    @Test
    public void fieldCanDeclareNewMetricsAndOnlyReceivesItsInputs() {
        Map<String, String> attributes = new HashMap<>();
        attributes.put("id", "elapsed");
        attributes.put("label", "Total time");
        attributes.put("inputs", "totalElapsedSeconds, elevationMeters");
        FieldSpec field = read(attributes);
        Bundle available = new Bundle();
        available.putDouble("totalElapsedSeconds", 0);
        available.putDouble("elevationMeters", -15);
        available.putString("source_elevationMeters", "barometer");
        available.putDouble("deviceBatteryPercent", 98);
        Bundle selected = field.selectMetrics(available);

        assertTrue(selected.containsKey("totalElapsedSeconds"));
        assertEquals(0, selected.getDouble("totalElapsedSeconds"), 0);
        assertEquals(-15, selected.getDouble("elevationMeters"), 0);
        assertEquals("barometer", selected.getString("source_elevationMeters"));
        assertFalse(selected.containsKey("deviceBatteryPercent"));
    }

    @Test
    public void displayOptionsMatchTheCatalogAndKeepLegacyDefaults() {
        FieldSpec legacy = read(Map.of("id", "elapsed", "label", "Total time"));
        assertEquals(35, legacy.describe().get("textSizeSp"));
        assertEquals("center", legacy.describe().get("alignment"));
        assertEquals(true, legacy.describe().get("showHeader"));
        assertEquals(true, legacy.describe().get("showBorder"));

        FieldSpec configured = read(Map.of("id", "timer", "label", "Timer", "graphical", "true",
                "description", "Elapsed time", "textSizeSp", "24", "alignment", "right",
                "showHeader", "true", "showBorder", "false"));
        Map<String, Object> catalog = configured.describe();
        Bundle config = new Bundle();
        configured.configureDisplay(config);
        assertEquals("Elapsed time", catalog.get("description"));
        assertEquals(catalog.get("textSizeSp"), config.getInt("textSizeSp"));
        assertEquals(catalog.get("alignment"), config.getString("alignment"));
        assertEquals(catalog.get("showHeader"), config.getBoolean("showHeader"));
        assertEquals(catalog.get("showBorder"), config.getBoolean("showBorder"));
    }

    @Test
    public void onlyExplicitlySharedNumericFieldsCanBeStreamed() {
        assertFalse(read(Map.of("id", "timer", "label", "Timer")).shareable);
        assertTrue(read(Map.of("id", "timer", "label", "Timer", "shareable", "true")).shareable);
        assertFalse(read(Map.of("id", "chart", "label", "Chart", "shareable", "true", "graphical", "true")).shareable);
        assertEquals("example.source", FieldStreams.sourcePackage("example.source/my-extension/timer"));
        assertNull(FieldStreams.sourcePackage("example.source/my-extension/"));
        assertNull(FieldStreams.sourcePackage("example.source/my-extension/timer/extra"));
    }

    private static FieldSpec read(Map<String, String> attributes) {
        XmlResourceParser xml = (XmlResourceParser) Proxy.newProxyInstance(
                XmlResourceParser.class.getClassLoader(), new Class<?>[] {XmlResourceParser.class},
                (proxy, method, args) -> {
                    String value = attributes.get((String) args[1]);
                    switch (method.getName()) {
                        case "getAttributeValue": return value;
                        case "getAttributeIntValue": return value == null ? args[2] : Integer.valueOf(value);
                        case "getAttributeBooleanValue": return value == null ? args[2] : Boolean.valueOf(value);
                        case "getAttributeResourceValue": return args[2];
                        default: throw new AssertionError(method.getName());
                    }
                });
        return FieldSpec.read(xml, Resources.getSystem(), "example/");
    }

    @Test
    public void wireIdsAreUniqueAndEveryMetricDefinesAUnit() {
        Set<String> ids = new HashSet<>();
        for (RideMetrics.Metric metric : RideMetrics.Metric.values()) {
            assertTrue(metric.id(), ids.add(metric.id()));
            assertFalse(metric.id(), metric.unit().isEmpty());
        }
        assertEquals("m/s", RideMetrics.Metric.SPEED_METERS_PER_SECOND.unit());
        assertEquals("%", RideMetrics.Metric.RIGHT_POWER_BALANCE_PERCENT.unit());
    }
}
