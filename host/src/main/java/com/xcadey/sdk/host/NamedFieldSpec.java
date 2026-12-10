package com.xcadey.sdk.host;

import android.os.Bundle;

import com.xcadey.sdk.internal.Wire;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.IOException;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/** A consented name-to-unit contract for one publisher. */
final class NamedFieldSpec {
    final String id;
    final Map<String, String> members;
    final Bundle units;

    NamedFieldSpec(String id, Map<String, String> members) {
        this.id = id;
        this.members = Collections.unmodifiableMap(new TreeMap<>(members));
        units = new Bundle();
        this.members.forEach(units::putString);
    }

    static NamedFieldSpec read(XmlPullParser xml) throws IOException, XmlPullParserException {
        String id = xml.getAttributeValue(null, "id");
        boolean valid = id != null && id.matches(ExtensionCatalog.ID_PATTERN);
        Map<String, String> members = new TreeMap<>();
        int level = xml.getDepth();
        for (int token = xml.next(); token != XmlPullParser.END_DOCUMENT; token = xml.next()) {
            if (token == XmlPullParser.END_TAG && xml.getDepth() == level) break;
            if (token != XmlPullParser.START_TAG) continue;
            String name = xml.getAttributeValue(null, "name");
            String unit = xml.getAttributeValue(null, "unit");
            if (xml.getDepth() != level + 1 || !"value".equals(xml.getName())
                    || name == null || !name.matches(Wire.NAMED_FIELD_PATTERN)
                    || unit == null || !unit.matches(Wire.NAMED_UNIT_PATTERN)
                    || members.size() >= Wire.MAX_NAMED_FIELD_VALUES || members.putIfAbsent(name, unit) != null) {
                valid = false;
            }
        }
        return valid && !members.isEmpty() ? new NamedFieldSpec(id, members) : null;
    }

    Bundle validate(Bundle frame) {
        if (!members.keySet().equals(frame.keySet())) return null;
        Bundle result = new Bundle();
        for (String name : members.keySet()) {
            double value = frame.getDouble(name, Double.NaN);
            if (!Double.isFinite(value)) return null;
            result.putDouble(name, value);
        }
        return result;
    }
}
