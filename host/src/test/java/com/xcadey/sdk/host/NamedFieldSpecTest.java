package com.xcadey.sdk.host;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;

import android.content.ComponentName;
import android.os.Bundle;
import android.util.Xml;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.xmlpull.v1.XmlPullParser;

import java.io.StringReader;
import java.util.Map;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 27, manifest = Config.NONE)
public final class NamedFieldSpecTest {
    @Test public void schemaRequiresCompleteFiniteFrames() throws Exception {
        NamedFieldSpec spec = read("<value name='speed' unit='m/s'/><value name='cadence' unit='rpm'/>");
        assertEquals("m/s", spec.units.getString("speed"));
        assertEquals("rpm", spec.units.getString("cadence"));
        Bundle values = new Bundle();
        values.putDouble("speed", 7.5);
        assertNull(spec.validate(values));
        values.putDouble("cadence", 81);
        assertEquals(81, spec.validate(values).getDouble("cadence"), 0);
        values.putDouble("cadence", Double.NaN);
        assertNull(spec.validate(values));
        assertNull(read("<value name='speed' unit='m/s'/><value name='speed' unit='mph'/>"));
        assertNull(read("<value name='speed'/>"));
    }

    @Test public void changingTheSchemaInvalidatesOnlyNamedPublishingConsent() throws Exception {
        ExtensionCatalog.Entry before = entry(read("<value name='speed' unit='m/s'/>"));
        ExtensionCatalog.Entry after = entry(read("<value name='speed' unit='mph'/>"));
        assertEquals(before.grantKey(), after.grantKey());
        assertNotEquals(before.namedFieldsGrantKey(), after.namedFieldsGrantKey());
    }

    private static ExtensionCatalog.Entry entry(NamedFieldSpec spec) {
        return new ExtensionCatalog.Entry(new ComponentName("example.app", "Extension"), 41, "demo", "Demo",
                "install", Map.of(), Map.of(), Map.of("example.app/demo/pair", spec));
    }

    private static NamedFieldSpec read(String members) throws Exception {
        XmlPullParser parser = Xml.newPullParser();
        parser.setInput(new StringReader("<field-stream id='pair'>" + members + "</field-stream>"));
        parser.nextTag();
        return NamedFieldSpec.read(parser);
    }
}
