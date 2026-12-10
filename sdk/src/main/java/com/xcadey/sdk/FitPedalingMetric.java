package com.xcadey.sdk;

import com.xcadey.sdk.internal.Wire;

/** A cycling dynamics metric with standard FIT Record and Session fields. */
public enum FitPedalingMetric {
    LEFT_TORQUE_EFFECTIVENESS(Wire.FIT_LEFT_TORQUE_EFFECTIVENESS_FIELD, Wire.FIT_AVG_LEFT_TORQUE_EFFECTIVENESS_FIELD),
    RIGHT_TORQUE_EFFECTIVENESS(Wire.FIT_RIGHT_TORQUE_EFFECTIVENESS_FIELD,
            Wire.FIT_AVG_RIGHT_TORQUE_EFFECTIVENESS_FIELD),
    LEFT_PEDAL_SMOOTHNESS(Wire.FIT_LEFT_PEDAL_SMOOTHNESS_FIELD, Wire.FIT_AVG_LEFT_PEDAL_SMOOTHNESS_FIELD),
    RIGHT_PEDAL_SMOOTHNESS(Wire.FIT_RIGHT_PEDAL_SMOOTHNESS_FIELD, Wire.FIT_AVG_RIGHT_PEDAL_SMOOTHNESS_FIELD);

    private final int recordField;
    private final int sessionField;

    FitPedalingMetric(int recordField, int sessionField) {
        this.recordField = recordField;
        this.sessionField = sessionField;
    }

    int recordField() { return recordField; }
    int sessionField() { return sessionField; }
}
