package com.xcadey.sdk.host;

import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import android.graphics.Color;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Geometry and presentation metadata from an installed APK. */
final class RideLayoutSpec {
    final String key;
    private final String label;
    private final String rows;
    private final String defaults;
    private final Resources resources;
    private final int previewId;
    private final List<Map<String, Object>> cellStyles;

    private RideLayoutSpec(String key, String label, String rows, String defaults,
            Resources resources, int previewId, List<Map<String, Object>> cellStyles) {
        this.key = key;
        this.label = label;
        this.rows = rows;
        this.defaults = defaults;
        this.resources = resources;
        this.previewId = previewId;
        this.cellStyles = cellStyles;
    }

    static RideLayoutSpec read(XmlResourceParser xml, Resources resources, String prefix)
            throws IOException, XmlPullParserException {
        String id = xml.getAttributeValue(null, "id");
        String label = xml.getAttributeValue(null, "label");
        String rows = xml.getAttributeValue(null, "rows");
        String defaults = xml.getAttributeValue(null, "defaults");
        int labelId = xml.getAttributeResourceValue(null, "label", 0);
        int previewId = xml.getAttributeResourceValue(null, "preview", 0);
        if (labelId != 0) label = resources.getString(labelId);
        if (id == null || !id.matches(ExtensionCatalog.ID_PATTERN) || previewId == 0
                || label == null || label.trim().isEmpty() || label.length() > 64
                || rows == null || rows.length() > 80 || (defaults != null && defaults.length() > 320)) return null;
        int slots = 0;
        for (String row : rows.split(";", -1)) {
            if (!row.matches("([1-9]|1[0-2]):([1-9]|1[0-2])(,([1-9]|1[0-2])){0,2}")) return null;
            slots += row.substring(row.indexOf(':') + 1).split(",", -1).length;
        }
        if (slots > 10 || rows.split(";", -1).length > 6) return null;
        if (defaults != null && (!defaults.matches("[A-Za-z][A-Za-z0-9]*(,[A-Za-z][A-Za-z0-9]*)*")
                || defaults.split(",", -1).length != slots)) return null;
        int layoutDepth = xml.getDepth();
        Map<Integer, Map<String, Object>> styles = new LinkedHashMap<>();
        int token;
        while ((token = xml.next()) != XmlPullParser.END_DOCUMENT) {
            if (xml.getDepth() == layoutDepth && token == XmlPullParser.END_TAG) break;
            if (xml.getDepth() != layoutDepth + 1 || token != XmlPullParser.START_TAG
                    || !"cell".equals(xml.getName())) continue;
            int index = xml.getAttributeIntValue(null, "index", -1);
            if (index < 0 || index >= slots || styles.containsKey(index)) continue;
            Map<String, Object> style = readStyle(xml);
            if (!style.isEmpty()) {
                style.put("index", index);
                styles.put(index, style);
            }
        }
        return new RideLayoutSpec(prefix + id, label.trim(), rows, defaults, resources, previewId,
                new ArrayList<>(styles.values()));
    }

    private static Map<String, Object> readStyle(XmlResourceParser xml) {
        Map<String, Object> style = new LinkedHashMap<>();
        for (String attribute : new String[] {"backgroundColor", "borderColor", "labelColor", "valueColor", "shadowColor"}) {
            String value = xml.getAttributeValue(null, attribute);
            if (value == null || !value.startsWith("#")) continue;
            int compiledColor = xml.getAttributeIntValue(null, attribute, 0);
            if (compiledColor != 0 || xml.getAttributeIntValue(null, attribute, -1) == 0) {
                style.put(attribute, Integer.toUnsignedLong(compiledColor));
            } else if (value.matches("#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})")) {
                style.put(attribute, Integer.toUnsignedLong(Color.parseColor(value)));
            }
        }
        readSize(xml, style, "borderWidth", 0, 6);
        readSize(xml, style, "cornerRadius", 0, 32);
        readSize(xml, style, "shadowBlur", 0, 16);
        readSize(xml, style, "labelSizeSp", 8, 32);
        readSize(xml, style, "valueSizeSp", 12, 144);
        String border = xml.getAttributeValue(null, "showBorder");
        if ("true".equals(border) || "false".equals(border)) style.put("showBorder", Boolean.valueOf(border));
        readAlignment(xml, style, "alignment");
        readAlignment(xml, style, "labelAlignment");
        return style;
    }

    private static void readAlignment(XmlResourceParser xml, Map<String, Object> style, String key) {
        String alignment = xml.getAttributeValue(null, key);
        if ("left".equals(alignment) || "center".equals(alignment) || "right".equals(alignment)) {
            style.put(key, alignment);
        }
    }

    private static void readSize(XmlResourceParser xml, Map<String, Object> style, String key,
            double minimum, double maximum) {
        String raw = xml.getAttributeValue(null, key);
        if (raw == null || raw.length() > 12) return;
        try {
            double size = Double.parseDouble(raw);
            if (size >= minimum && size <= maximum) style.put(key, size);
        } catch (NumberFormatException ignored) {
            // Invalid optional properties inherit the host's style.
        }
    }

    Map<String, Object> describe(String provider) {
        byte[] thumbnail = FieldSpec.readRideLayoutPreview(resources, previewId);
        if (thumbnail == null) return null;
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", key);
        result.put("label", label);
        result.put("provider", provider);
        result.put("rows", rows);
        if (defaults != null) result.put("defaults", defaults);
        if (!cellStyles.isEmpty()) result.put("cellStyles", cellStyles);
        result.put("layoutThumbnail", thumbnail);
        return result;
    }
}
