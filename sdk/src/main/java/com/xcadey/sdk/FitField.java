package com.xcadey.sdk;

import android.os.Bundle;
import com.xcadey.sdk.internal.Wire;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Describes a scalar FIT developer field. Numbers are local to the extension. */
public final class FitField {
    public enum Type {
        SINT8(-128, 126), UINT8(0, 254), SINT16(-32768, 32766), UINT16(0, 65534),
        SINT32(-2147483648d, 2147483646d), UINT32(0, 4294967294d),
        FLOAT32(-Float.MAX_VALUE, Float.MAX_VALUE), FLOAT64(-Double.MAX_VALUE, Double.MAX_VALUE),
        STRING(0, 0),
        ENUM(0, 254), UINT8Z(1, 255), UINT16Z(1, 65535), UINT32Z(1, 4294967295d);

        final double min;
        final double max;

        Type(double min, double max) { this.min = min; this.max = max; }

        private boolean accepts(double number) {
            return this != STRING && Double.isFinite(number) && number >= min && number <= max
                    && (this == FLOAT32 || this == FLOAT64 || number == Math.rint(number));
        }

        private int requiredHostMinor() {
            switch (this) {
                case ENUM:
                case UINT8Z:
                case UINT16Z:
                case UINT32Z:
                    return Wire.FIT_DEVELOPER_INTEGER_TYPES_MINOR;
                default:
                    return Wire.FIT_MINOR;
            }
        }
    }

    /** Equivalent standard fields that can be referenced by a developer Record field. */
    public enum NativeRecordField {
        HEART_RATE(3, Type.UINT8, "bpm"),
        CADENCE(4, Type.UINT8, "rpm"),
        POWER(7, Type.UINT16, "watts"),
        ABSOLUTE_PRESSURE(91, Type.UINT32, "Pa");

        final int number;
        final Type type;
        final String units;

        NativeRecordField(int number, Type type, String units) {
            this.number = number;
            this.type = type;
            this.units = units;
        }
    }

    private final int number;
    private final Type type;
    private final String name;
    private final String units;
    private final NativeRecordField nativeRecordField;

    public FitField(int number, Type type, String name, String units) {
        this(number, type, name, units, null);
    }

    /** Uses the standard units and type for a developer value with the same meaning. */
    public FitField(int number, String name, NativeRecordField nativeRecordField) {
        this(number, Objects.requireNonNull(nativeRecordField).type, name, nativeRecordField.units, nativeRecordField);
    }

    private FitField(int number, Type type, String name, String units, NativeRecordField nativeRecordField) {
        if (number < 0 || number > 254 || name == null || name.trim().isEmpty()
                || !validText(name, 47) || units == null || !validText(units, 23)) {
            throw new IllegalArgumentException("Invalid FIT developer field");
        }
        this.number = number;
        this.type = Objects.requireNonNull(type);
        this.name = name;
        this.units = units;
        this.nativeRecordField = nativeRecordField;
    }

    public Value value(double number) {
        if (!type.accepts(number)) throw new IllegalArgumentException("Value outside FIT field range");
        return new Value(this, number);
    }

    public Value value(String text) {
        if (type != Type.STRING || text == null || text.isEmpty() || !validText(text, 47)) {
            throw new IllegalArgumentException("Invalid FIT string value");
        }
        return new Value(this, text);
    }

    private static boolean validText(String value, int bytes) {
        return value.getBytes(StandardCharsets.UTF_8).length <= bytes
                && value.chars().noneMatch(Character::isISOControl);
    }

    static WritePacket encodeValues(List<Value> values) {
        if (values == null || values.isEmpty() || values.size() > Wire.MAX_FIT_PACKET_FIELDS) return null;
        ArrayList<Bundle> fields = new ArrayList<>(values.size());
        boolean mapped = false;
        int requiredHostMinor = Wire.FIT_MINOR;
        for (Value value : values) {
            fields.add(Objects.requireNonNull(value).encode());
            mapped |= value.hasNativeRecordMapping();
            requiredHostMinor = Math.max(requiredHostMinor, value.field.type.requiredHostMinor());
        }
        if (mapped) requiredHostMinor = Math.max(requiredHostMinor, Wire.FIT_NATIVE_RECORD_MAPPING_MINOR);
        return new WritePacket(fields, mapped, requiredHostMinor);
    }

    static final class WritePacket {
        final ArrayList<Bundle> fields;
        final boolean mapped;
        final int requiredHostMinor;

        WritePacket(ArrayList<Bundle> fields, boolean mapped, int requiredHostMinor) {
            this.fields = fields;
            this.mapped = mapped;
            this.requiredHostMinor = requiredHostMinor;
        }
    }

    public static final class Value {
        private final FitField field;
        private final Object value;

        private Value(FitField field, Object value) { this.field = field; this.value = value; }

        boolean hasNativeRecordMapping() { return field.nativeRecordField != null; }

        Bundle encode() {
            Bundle data = new Bundle();
            data.putInt("number", field.number);
            data.putString("type", field.type.name());
            data.putString("name", field.name);
            data.putString("units", field.units);
            if (field.nativeRecordField != null) data.putInt("nativeRecordField", field.nativeRecordField.number);
            if (value instanceof String) data.putString("text", (String) value);
            else data.putDouble("value", (double) value);
            return data;
        }
    }
}
