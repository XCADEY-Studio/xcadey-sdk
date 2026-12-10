package com.xcadey.sdk.host;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.RemoteException;

import com.xcadey.sdk.internal.IFieldStreamListener;
import com.xcadey.sdk.internal.Wire;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;

/** Host-main-thread subscriptions for shared numeric fields, independent of page layout. */
final class FieldStreams {
    private static final int MAX_STREAMS = 12;
    private static final int MAX_PER_CONSUMER = 4;
    private final Handler main;
    private final ExtensionCatalog catalog;
    private final BiPredicate<ExtensionCatalog.Entry, Integer> authorized;
    private final BooleanSupplier activeRide;
    private final FieldRuntime fields;
    private final Map<IBinder, Subscription> subscriptions = new LinkedHashMap<>();
    private long generation;
    private long sequence;

    FieldStreams(Context context, Handler main, ExtensionCatalog catalog,
            BiPredicate<ExtensionCatalog.Entry, Integer> authorized, BooleanSupplier activeRide) {
        this.main = main;
        this.catalog = catalog;
        this.authorized = authorized;
        this.activeRide = activeRide;
        fields = new FieldRuntime(context, main, catalog,
                entry -> authorized.test(entry, Wire.PERMISSION_PUBLISH_FIELD_STREAMS), FieldRuntime.Purpose.SHARED_STREAM);
    }

    void subscribe(ExtensionCatalog.Entry consumer, IBinder session, String fieldKey, IFieldStreamListener listener) {
        if (!session.isBinderAlive()) return;
        String source = sourcePackage(fieldKey);
        if (source == null) {
            report(listener, Wire.FIELD_STREAM_SOURCE_UNAVAILABLE);
            return;
        }
        if (subscriptions.containsKey(listener.asBinder())) return;
        if (subscriptions.size() >= MAX_STREAMS || subscriptions.values().stream()
                .filter(sub -> sub.consumer.uid == consumer.uid).count() >= MAX_PER_CONSUMER) {
            report(listener, Wire.FIELD_STREAM_BUSY);
            return;
        }
        Subscription sub = new Subscription(consumer, session, source, fieldKey, listener);
        try {
            listener.asBinder().linkToDeath(sub.death, 0);
        } catch (RemoteException gone) {
            return;
        }
        subscriptions.put(listener.asBinder(), sub);
        eligible(sub);
    }

    static String sourcePackage(String fieldKey) {
        if (fieldKey == null || fieldKey.length() > 256) return null;
        String[] parts = fieldKey.split("/", -1);
        return parts.length == 3 && parts[0].matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")
                && parts[1].matches(ExtensionCatalog.ID_PATTERN)
                && parts[2].matches(ExtensionCatalog.ID_PATTERN) ? parts[0] : null;
    }

    void acknowledge(int uid, IFieldStreamListener listener, long acknowledged) {
        Subscription sub = subscriptions.get(listener.asBinder());
        if (sub != null && sub.consumer.uid == uid && sub.inFlight == acknowledged) sub.inFlight = 0;
    }

    void unsubscribe(int uid, IFieldStreamListener listener) {
        Subscription sub = subscriptions.get(listener.asBinder());
        if (sub != null && sub.consumer.uid == uid) remove(sub);
    }

    void endSession(IBinder session) {
        for (Subscription sub : new ArrayList<>(subscriptions.values())) {
            if (sub.session.equals(session)) remove(sub);
        }
    }

    void changed(String revokedSource) {
        generation++;
        if (revokedSource != null) fields.revoke(revokedSource);
        boolean hasActiveStream = false;
        for (Subscription sub : new ArrayList<>(subscriptions.values())) {
            if (eligible(sub)) hasActiveStream = true;
        }
        if (!hasActiveStream) fields.clear();
    }

    void sample(Bundle metrics) {
        if (subscriptions.isEmpty()) return;
        long sampledAt = metrics.getLong("sampledAtMillis");
        if (!metrics.getBoolean("active") || sampledAt <= 0) return;
        Map<String, String> selected = new LinkedHashMap<>();
        for (Subscription sub : new ArrayList<>(subscriptions.values())) {
            if (eligible(sub)) selected.put(sub.fieldKey, sub.fieldKey);
        }
        if (selected.isEmpty()) {
            fields.clear();
            return;
        }
        long requested = generation;
        fields.measure(selected, metrics, values -> {
            if (requested != generation) return;
            for (Subscription sub : new ArrayList<>(subscriptions.values())) {
                if (!selected.containsKey(sub.fieldKey) || !eligible(sub)) continue;
                Object value = values.get(sub.fieldKey);
                if (value instanceof Number) {
                    if (sub.inFlight == 0) {
                        sub.inFlight = ++sequence;
                        send(sub, Wire.FIELD_STREAM_VALUE, sub.inFlight,
                                ((Number) value).doubleValue(), sampledAt);
                    }
                } else {
                    state(sub, "searching".equals(value)
                            ? Wire.FIELD_STREAM_SEARCHING : Wire.FIELD_STREAM_NO_VALUE);
                }
            }
        });
    }

    private boolean eligible(Subscription sub) {
        if (!authorized.test(sub.consumer, Wire.PERMISSION_READ_FIELD_STREAMS)) {
            state(sub, Wire.FIELD_STREAM_DENIED);
            return false;
        }
        ExtensionCatalog.Entry source = catalog.find(sub.source);
        FieldSpec field = source == null ? null : source.fields.get(sub.fieldKey);
        if (field == null || !field.shareable
                || !authorized.test(source, Wire.PERMISSION_PUBLISH_FIELD_STREAMS)) {
            state(sub, Wire.FIELD_STREAM_SOURCE_UNAVAILABLE);
            return false;
        }
        if (!activeRide.getAsBoolean()) {
            state(sub, Wire.FIELD_STREAM_IDLE);
            return false;
        }
        if (sub.state != Wire.FIELD_STREAM_VALUE && sub.state != Wire.FIELD_STREAM_NO_VALUE) {
            state(sub, Wire.FIELD_STREAM_SEARCHING);
        }
        return subscriptions.get(sub.listener.asBinder()) == sub;
    }

    private void state(Subscription sub, int status) {
        if (sub.state != status) send(sub, status, 0, 0, 0);
    }

    private void send(Subscription sub, int state, long sequence, double value, long sampledAt) {
        try {
            sub.listener.onUpdate(state, sequence, value, sampledAt);
            sub.state = state;
        } catch (RemoteException gone) {
            remove(sub);
        }
    }

    static void report(IFieldStreamListener listener, int state) {
        try {
            listener.onUpdate(state, 0, 0, 0);
        } catch (RemoteException gone) {
            // The caller has already gone away.
        }
    }

    private void remove(Subscription sub) {
        if (!subscriptions.remove(sub.listener.asBinder(), sub)) return;
        sub.listener.asBinder().unlinkToDeath(sub.death, 0);
        if (subscriptions.isEmpty()) {
            generation++;
            fields.clear();
        }
    }

    private final class Subscription {
        final ExtensionCatalog.Entry consumer;
        final IBinder session;
        final String source;
        final String fieldKey;
        final IFieldStreamListener listener;
        final IBinder.DeathRecipient death = () -> main.post(() -> remove(this));
        long inFlight;
        int state = -1;

        Subscription(ExtensionCatalog.Entry consumer, IBinder session, String source, String fieldKey,
                IFieldStreamListener listener) {
            this.consumer = consumer;
            this.session = session;
            this.source = source;
            this.fieldKey = fieldKey;
            this.listener = listener;
        }
    }
}
