package com.xcadey.template;

import com.xcadey.sdk.FieldValue;
import com.xcadey.sdk.FieldViewConfig;
import com.xcadey.sdk.RideMetrics;
import com.xcadey.sdk.XcadeyExtension;

public final class RideExtension extends XcadeyExtension {
    @Override
    protected String extensionId() {
        return "starter-ride-extension";
    }

    @Override
    protected FieldValue evaluateField(String fieldId, RideMetrics metrics, FieldViewConfig config) {
        if (!"ride-seconds".equals(fieldId)) return null;
        if (config.isPreview()) return FieldValue.number(42);
        Double seconds = metrics.get(RideMetrics.Metric.ELAPSED_SECONDS);
        return seconds == null ? null : FieldValue.number(seconds);
    }
}
