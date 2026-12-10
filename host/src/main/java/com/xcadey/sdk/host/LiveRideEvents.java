package com.xcadey.sdk.host;

import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.RemoteException;

import com.xcadey.sdk.RideMetrics;
import com.xcadey.sdk.internal.ILiveRideListener;
import com.xcadey.sdk.internal.Wire;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

/** Runs on the host dispatch thread. Each subscriber can have one metric payload in flight. */
final class LiveRideEvents {
    private final Handler dispatch;
    private final Predicate<ExtensionCatalog.Entry> granted;
    private final Map<IBinder, Session> listeners = new HashMap<>();
    private Bundle metrics = Bundle.EMPTY;
    private Bundle page = Bundle.EMPTY;
    private long metricsRevision;
    private long sequence;

    LiveRideEvents(Handler dispatch, Predicate<ExtensionCatalog.Entry> granted) {
        this.dispatch = dispatch;
        this.granted = granted;
    }

    void subscribe(ExtensionCatalog.Entry entry, int requested, ILiveRideListener listener) {
        subscribe(entry, requested, null, listener);
    }

    void subscribeMetric(ExtensionCatalog.Entry entry, String metricId, ILiveRideListener listener) {
        for (RideMetrics.Metric metric : RideMetrics.Metric.values()) {
            if (metric.id().equals(metricId)) {
                subscribe(entry, Wire.RIDE_METRICS, metricId, listener);
                return;
            }
        }
        metricUnavailable(listener);
    }

    private void subscribe(ExtensionCatalog.Entry entry, int requested, String metricId,
            ILiveRideListener listener) {
        int events = requested & Wire.LIVE_RIDE_MASK;
        IBinder key = listener.asBinder();
        Session previous = listeners.get(key);
        if (previous != null && previous.entry.uid != entry.uid) return;

        int perPackage = 0;
        for (Session session : listeners.values()) {
            if (session.entry.uid == entry.uid) perPackage++;
        }
        if (events == 0 || (previous == null && (listeners.size() >= 32 || perPackage >= 4))) {
            if (metricId == null) deny(listener);
            else metricUnavailable(listener);
            return;
        }
        if (previous != null) remove(previous);
        Session session = new Session(entry, events, metricId, listener);
        try {
            key.linkToDeath(session, 0);
            listeners.put(key, session);
            updateAccess(session, true);
        } catch (RemoteException gone) {
            remove(session);
        }
    }

    void unsubscribe(int uid, ILiveRideListener listener) {
        Session session = listeners.get(listener.asBinder());
        if (session != null && session.entry.uid == uid) remove(session);
    }

    void acknowledge(int uid, long delivered, ILiveRideListener listener) {
        Session session = listeners.get(listener.asBinder());
        if (session == null || session.entry.uid != uid || session.outstanding != delivered) return;
        session.outstanding = 0;
        if (updateAccess(session, false)) sendMetrics(session);
    }

    void onGrantChanged(String packageName) {
        for (Session session : new ArrayList<>(listeners.values())) {
            if (packageName.equals(session.entry.packageName())) updateAccess(session, false);
        }
    }

    void removePackage(String packageName) {
        for (Session session : new ArrayList<>(listeners.values())) {
            if (packageName.equals(session.entry.packageName())) {
                deny(session.listener);
                remove(session);
            }
        }
    }

    void publish(int kind, Bundle payload) {
        switch (kind) {
            case Wire.RIDE_METRICS:
                metrics = payload;
                metricsRevision++;
                break;
            case Wire.RIDE_PAGE:
                page = payload;
                break;
            case Wire.RIDE_LAP:
                break;
            default:
                return;
        }
        for (Session session : new ArrayList<>(listeners.values())) {
            if ((session.events & kind) == 0) continue;
            boolean hadAccess = session.allowed;
            if (!updateAccess(session, false)) continue;
            if (kind == Wire.RIDE_METRICS) sendMetrics(session);
            else if (hadAccess || kind == Wire.RIDE_LAP) send(session, kind, 0, payload);
        }
    }

    void idle() {
        publish(Wire.RIDE_METRICS, Bundle.EMPTY);
        publish(Wire.RIDE_PAGE, Bundle.EMPTY);
    }

    private boolean updateAccess(Session session, boolean initial) {
        boolean allowed = granted.test(session.entry);
        if (!initial && allowed == session.allowed) return allowed;
        session.allowed = allowed;
        try {
            session.listener.onAccess(allowed);
            if (allowed) {
                session.lastMetrics = -1;
                sendMetrics(session);
                if ((session.events & Wire.RIDE_PAGE) != 0) {
                    send(session, Wire.RIDE_PAGE, 0, page);
                }
            }
            return allowed;
        } catch (RemoteException gone) {
            remove(session);
            return false;
        }
    }

    private void sendMetrics(Session session) {
        if ((session.events & Wire.RIDE_METRICS) == 0 || session.outstanding != 0
                || session.lastMetrics == metricsRevision) return;
        session.lastMetrics = metricsRevision;
        session.outstanding = ++sequence;
        Bundle payload = session.metricId == null ? metrics : selectMetric(session.metricId);
        send(session, Wire.RIDE_METRICS, session.outstanding, payload);
    }

    private Bundle selectMetric(String metricId) {
        if (!metrics.getBoolean("active")) return Bundle.EMPTY;
        Bundle payload = new Bundle();
        payload.putBoolean("active", true);
        double value = metrics.getDouble(metricId, Double.NaN);
        if (Double.isFinite(value)) {
            payload.putDouble(metricId, value);
            payload.putLong("sampledAtMillis", metrics.getLong("sampledAtMillis"));
            String source = metrics.getString("source_" + metricId);
            if (source != null) payload.putString("source_" + metricId, source);
        }
        return payload;
    }

    private void send(Session session, int kind, long delivered, Bundle payload) {
        try {
            session.listener.onEvent(kind, delivered, payload);
        } catch (RemoteException gone) {
            remove(session);
        }
    }

    private void remove(Session session) {
        IBinder key = session.listener.asBinder();
        if (listeners.remove(key, session)) key.unlinkToDeath(session, 0);
    }

    static void deny(ILiveRideListener listener) {
        try {
            listener.onAccess(false);
        } catch (RemoteException gone) {
            // No receiver remains.
        }
    }

    static void metricUnavailable(ILiveRideListener listener) {
        try {
            listener.onEvent(Wire.RIDE_METRIC_UNAVAILABLE, 0, Bundle.EMPTY);
        } catch (RemoteException gone) {
            // No receiver remains.
        }
    }

    private final class Session implements IBinder.DeathRecipient {
        final ExtensionCatalog.Entry entry;
        final int events;
        final String metricId;
        final ILiveRideListener listener;
        boolean allowed;
        long outstanding;
        long lastMetrics = -1;

        Session(ExtensionCatalog.Entry entry, int events, String metricId, ILiveRideListener listener) {
            this.entry = entry;
            this.events = events;
            this.metricId = metricId;
            this.listener = listener;
        }

        @Override
        public void binderDied() {
            dispatch.post(() -> remove(this));
        }
    }
}
