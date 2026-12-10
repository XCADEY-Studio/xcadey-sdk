package com.xcadey.sdk;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.os.Bundle;

import com.xcadey.sdk.internal.Wire;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 27, manifest = Config.NONE)
public final class ExtendedFieldFormatsTest {
    @Test
    public void newFormatsRequireAnActiveViewAndAdvertisedCapability() {
        Bundle config = new Bundle();
        config.putBoolean(Wire.FIELD_NUMERIC_DISPLAY, true);
        assertTrue(new FieldViewConfig(config).supportsFormat(GraphicFieldConfig.Format.SPEED));
        assertFalse(new FieldViewConfig(config).supportsFormat(GraphicFieldConfig.Format.ELEVATION));

        config.putBoolean(Wire.FIELD_EXTENDED_FORMATS, true);
        assertTrue(new FieldViewConfig(config).supportsFormat(GraphicFieldConfig.Format.ELEVATION));

        config.remove(Wire.FIELD_NUMERIC_DISPLAY);
        assertFalse(new FieldViewConfig(config).supportsFormat(GraphicFieldConfig.Format.TEMPERATURE));
        config.putBoolean(Wire.FIELD_GRAPHIC_DISPLAY, true);
        assertTrue(new FieldViewConfig(config).supportsFormat(GraphicFieldConfig.Format.TEMPERATURE));
    }
}
