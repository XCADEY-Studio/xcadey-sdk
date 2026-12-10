package com.xcadey.sdk.host;

import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Bundle;

import com.xcadey.sdk.RideMetrics;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class FieldSpec {
    final String id;
    final String key;
    final String label;
    final String unit;
    final boolean graphical;
    final boolean shareable;
    final int decimals;
    final Double preview;
    final List<String> inputs;
    private final String description;
    private final int textSizeSp;
    private final String alignment;
    private final boolean showHeader;
    private final boolean showBorder;
    private final Resources resources;
    private final int iconId;
    private final int rideLayoutPreviewId;

    private FieldSpec(String id, String key, String label, String unit, boolean graphical,
            int decimals, Double preview, List<String> inputs, String description, int textSizeSp,
            String alignment, boolean showHeader, boolean showBorder, Resources resources, int iconId,
            boolean shareable, int rideLayoutPreviewId) {
        this.id = id;
        this.key = key;
        this.label = label;
        this.unit = unit;
        this.graphical = graphical;
        this.shareable = shareable;
        this.decimals = decimals;
        this.preview = preview;
        this.inputs = inputs;
        this.description = description;
        this.textSizeSp = textSizeSp;
        this.alignment = alignment;
        this.showHeader = showHeader;
        this.showBorder = showBorder;
        this.resources = resources;
        this.iconId = iconId;
        this.rideLayoutPreviewId = rideLayoutPreviewId;
    }

    static FieldSpec read(XmlResourceParser xml, Resources resources, String prefix) {
        String id = xml.getAttributeValue(null, "id");
        String label = attribute(xml, resources, "label");
        String unit = attribute(xml, resources, "unit");
        int decimals = xml.getAttributeIntValue(null, "decimals", 0);
        boolean graphical = xml.getAttributeBooleanValue(null, "graphical", false);
        if (id == null || !id.matches(ExtensionCatalog.ID_PATTERN) || label.isEmpty()
                || label.length() > 64 || unit.length() > 16 || decimals < 0 || decimals > 3) return null;

        Double preview = null;
        String previewText = xml.getAttributeValue(null, "preview");
        if (previewText != null) {
            preview = Double.parseDouble(previewText);
            if (!Double.isFinite(preview) || Math.abs(preview) > 1e12) return null;
        }

        List<String> inputs = new ArrayList<>();
        String inputText = xml.getAttributeValue(null, "inputs");
        if (inputText != null && !inputText.trim().isEmpty()) {
            for (String input : inputText.split(",", -1)) {
                String metricId = input.trim();
                boolean known = false;
                for (RideMetrics.Metric metric : RideMetrics.Metric.values()) {
                    if (metric.id().equals(metricId)) {
                        known = true;
                        break;
                    }
                }
                if (!known || inputs.contains(metricId)) return null;
                inputs.add(metricId);
            }
            Collections.sort(inputs);
        }
        String description = optionalDescription(xml, resources);
        int textSizeSp = xml.getAttributeIntValue(null, "textSizeSp", 35);
        if (textSizeSp < 12 || textSizeSp > 60) textSizeSp = 35;
        String alignment = xml.getAttributeValue(null, "alignment");
        if (!"left".equals(alignment) && !"right".equals(alignment)) alignment = "center";
        return new FieldSpec(id, prefix + id, label, unit, graphical, decimals, preview, inputs,
                description, textSizeSp, alignment,
                xml.getAttributeBooleanValue(null, "showHeader", !graphical),
                xml.getAttributeBooleanValue(null, "showBorder", !graphical),
                resources, xml.getAttributeResourceValue(null, "icon", 0),
                !graphical && xml.getAttributeBooleanValue(null, "shareable", false),
                graphical ? xml.getAttributeResourceValue(null, "rideLayoutPreview", 0) : 0);
    }

    private static String optionalDescription(XmlResourceParser xml, Resources resources) {
        try {
            String text = attribute(xml, resources, "description");
            return text.length() <= 160 && text.chars().noneMatch(Character::isISOControl) ? text : "";
        } catch (Resources.NotFoundException invalid) {
            return "";
        }
    }

    private static String attribute(XmlResourceParser xml, Resources resources, String name) {
        int id = xml.getAttributeResourceValue(null, name, 0);
        String value = id == 0 ? xml.getAttributeValue(null, name) : resources.getString(id);
        return value == null ? "" : value.trim();
    }

    String authorizedInputs() {
        return id + ":" + String.join(",", inputs);
    }

    Bundle selectMetrics(Bundle available) {
        Bundle selected = new Bundle();
        selected.putBoolean("active", available.getBoolean("active"));
        selected.putLong("sampledAtMillis", available.getLong("sampledAtMillis"));
        for (String input : inputs) {
            double value = available.getDouble(input, Double.NaN);
            if (Double.isFinite(value)) {
                selected.putDouble(input, value);
                String source = available.getString("source_" + input);
                if (source != null) selected.putString("source_" + input, source);
            }
        }
        return selected;
    }

    Map<String, Object> describe() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", key);
        result.put("label", label);
        result.put("unit", unit);
        result.put("graphical", graphical);
        result.put("decimals", decimals);
        if (preview != null) result.put("preview", preview);
        if (!description.isEmpty()) result.put("description", description);
        byte[] icon = renderIcon();
        if (icon != null) result.put("iconPng", icon);
        byte[] layoutPreview = readRideLayoutPreview(resources, rideLayoutPreviewId);
        if (layoutPreview != null) {
            result.put("rideLayout", true);
            result.put("layoutThumbnail", layoutPreview);
        }
        result.put("textSizeSp", textSizeSp);
        result.put("alignment", alignment);
        result.put("showHeader", showHeader);
        result.put("showBorder", showBorder);
        return result;
    }

    static byte[] readRideLayoutPreview(Resources resources, int rideLayoutPreviewId) {
        if (rideLayoutPreviewId == 0) return null;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream source = resources.openRawResource(rideLayoutPreviewId)) {
            BitmapFactory.decodeStream(source, null, options);
        } catch (IOException | RuntimeException invalid) {
            return null;
        }
        if (options.outWidth <= 0 || options.outHeight <= 0
                || options.outWidth > 2048 || options.outHeight > 2048) return null;

        options.inJustDecodeBounds = false;
        options.inSampleSize = 1;
        while (options.outWidth / options.inSampleSize > 256
                || options.outHeight / options.inSampleSize > 416) options.inSampleSize *= 2;
        try (InputStream source = resources.openRawResource(rideLayoutPreviewId)) {
            Bitmap image = BitmapFactory.decodeStream(source, null, options);
            if (image == null) return null;
            double scale = Math.min(1.0, Math.min(128.0 / image.getWidth(), 208.0 / image.getHeight()));
            Bitmap thumbnail = Bitmap.createScaledBitmap(image,
                    Math.max(1, (int) Math.round(image.getWidth() * scale)),
                    Math.max(1, (int) Math.round(image.getHeight() * scale)), true);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            return thumbnail.compress(Bitmap.CompressFormat.JPEG, 88, output) && output.size() <= 24_576
                    ? output.toByteArray() : null;
        } catch (IOException | RuntimeException invalid) {
            return null;
        }
    }

    void configureDisplay(Bundle result) {
        result.putInt("textSizeSp", textSizeSp);
        result.putString("alignment", alignment);
        result.putBoolean("showHeader", showHeader);
        result.putBoolean("showBorder", showBorder);
    }

    private byte[] renderIcon() {
        if (iconId == 0) return null;
        try {
            Drawable drawable = resources.getDrawable(iconId, null).mutate();
            int edge = 40;
            int width = Math.max(1, drawable.getIntrinsicWidth());
            int height = Math.max(1, drawable.getIntrinsicHeight());
            double scale = edge / (double) Math.max(width, height);
            int scaledWidth = Math.max(1, (int) Math.round(width * scale));
            int scaledHeight = Math.max(1, (int) Math.round(height * scale));
            int left = (edge - scaledWidth) / 2;
            int top = (edge - scaledHeight) / 2;
            Bitmap thumbnail = Bitmap.createBitmap(edge, edge, Bitmap.Config.ARGB_8888);
            drawable.setBounds(left, top, left + scaledWidth, top + scaledHeight);
            drawable.draw(new Canvas(thumbnail));
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            return thumbnail.compress(Bitmap.CompressFormat.PNG, 100, output) ? output.toByteArray() : null;
        } catch (RuntimeException invalid) {
            return null;
        }
    }
}
