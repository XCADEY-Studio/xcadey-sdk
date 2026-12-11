package com.xcadey.sdk;

import android.os.Bundle;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Completion of a host action or network request. HTTP status is separate from transport status. */
public final class OperationResult {
    public enum HttpTransport { WIFI, PHONE, UNKNOWN }
    public enum Status {
        OK(0), DENIED(1), INVALID_STATE(2), INVALID_REQUEST(3), BUSY(4),
        CANCELLED(5), OFFLINE(6), FAILED(7), TOO_LARGE(8), UNAVAILABLE(9), TIMEOUT(10),
        CONFLICT(11);

        private final int wire;

        Status(int wire) { this.wire = wire; }

        public int wireValue() { return wire; }

        static Status fromWire(int wire) {
            for (Status status : values()) if (status.wire == wire) return status;
            return FAILED;
        }
    }

    private final Status status;
    private final Bundle payload;

    OperationResult(Status status, Bundle payload) {
        this.status = status;
        this.payload = payload == null ? Bundle.EMPTY : payload;
    }

    public Status status() { return status; }
    public int httpStatusCode() { return payload.getInt("httpStatusCode"); }

    public HttpTransport httpTransport() {
        switch (payload.getString("httpTransport", "")) {
            case "wifi": return HttpTransport.WIFI;
            case "phone": return HttpTransport.PHONE;
            default: return HttpTransport.UNKNOWN;
        }
    }

    public Map<String, String> httpHeaders() {
        Bundle values = payload.getBundle("headers");
        if (values == null) return Collections.emptyMap();
        Map<String, String> headers = new LinkedHashMap<>();
        for (String key : values.keySet()) headers.put(key, values.getString(key));
        return Collections.unmodifiableMap(headers);
    }

    /** Overlays reported by {@code listMapOverlayFiles}; empty for other operations. */
    public List<MapOverlayFile> mapOverlayFiles() { return MapOverlayFile.decode(payload); }

    public byte[] httpBody() {
        byte[] body = payload.getByteArray("body");
        return body == null ? new byte[0] : body.clone();
    }
}
