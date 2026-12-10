package com.xcadey.sdk.host;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Binder;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.SystemClock;

import com.xcadey.sdk.internal.IExtensionProbe;
import com.xcadey.sdk.internal.IFieldValuesListener;
import com.xcadey.sdk.internal.IFieldValuesSink;
import com.xcadey.sdk.internal.IXcadeyExtension;
import com.xcadey.sdk.internal.Wire;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/** Owns the subscriptions and exactly one live producer per eligible stream address. */
final class NamedFieldStreams {
    private static final int MAX_SUBSCRIPTIONS = 12;
    private static final int MAX_PER_CONSUMER = 4;
    private static final int RETRY_MS = 2000;
    private static final int PROBE_TIMEOUT_MS = 3500;
    private final Context context;
    private final Handler main;
    private final ExtensionCatalog catalog;
    private final Predicate<ExtensionCatalog.Entry> canRead;
    private final Predicate<ExtensionCatalog.Entry> canPublish;
    private final BooleanSupplier activeRide;
    private final Map<IBinder, Subscription> subscriptions = new LinkedHashMap<>();
    private final Map<String, Source> sources = new HashMap<>();
    private final Map<String, Long> retryAfter = new HashMap<>();
    private final Runnable retry = this::changed;
    private long sequence;

    NamedFieldStreams(Context context, Handler main, ExtensionCatalog catalog,
            Predicate<ExtensionCatalog.Entry> canRead, Predicate<ExtensionCatalog.Entry> canPublish,
            BooleanSupplier activeRide) {
        this.context = context;
        this.main = main;
        this.catalog = catalog;
        this.canRead = canRead;
        this.canPublish = canPublish;
        this.activeRide = activeRide;
    }

    void subscribe(ExtensionCatalog.Entry reader, IBinder session, String key, IFieldValuesListener listener) {
        if (!session.isBinderAlive()) return;
        String producer = FieldStreams.sourcePackage(key);
        if (producer == null) {
            report(listener, Wire.FIELD_STREAM_SOURCE_UNAVAILABLE);
            return;
        }
        IBinder token = listener.asBinder();
        if (subscriptions.containsKey(token)) return;
        if (subscriptions.size() >= MAX_SUBSCRIPTIONS || subscriptions.values().stream()
                .filter(sub -> sub.reader.uid == reader.uid).count() >= MAX_PER_CONSUMER) {
            report(listener, Wire.FIELD_STREAM_BUSY);
            return;
        }
        Subscription sub = new Subscription(reader, session, producer, key, listener);
        try {
            token.linkToDeath(sub.death, 0);
        } catch (RemoteException gone) {
            return;
        }
        subscriptions.put(token, sub);
        changed();
    }

    void unsubscribe(int uid, IFieldValuesListener listener) {
        Subscription sub = subscriptions.get(listener.asBinder());
        if (sub != null && uid == sub.reader.uid) {
            drop(sub);
            changed();
        }
    }

    void endSession(IBinder session) {
        boolean removed = false;
        for (Subscription sub : new ArrayList<>(subscriptions.values())) {
            if (!session.equals(sub.session)) continue;
            drop(sub);
            removed = true;
        }
        if (removed) changed();
    }

    void acknowledge(int uid, IFieldValuesListener listener, long acknowledged) {
        Subscription sub = subscriptions.get(listener.asBinder());
        if (sub != null && uid == sub.reader.uid && sub.inFlight == acknowledged) sub.inFlight = 0;
    }

    void changed() {
        main.removeCallbacks(retry);
        Map<String, Target> wanted = new LinkedHashMap<>();
        Map<String, ExtensionCatalog.Entry> publishers = new HashMap<>();
        boolean riding = activeRide.getAsBoolean();
        for (Subscription sub : new ArrayList<>(subscriptions.values())) {
            sub.eligible = false;
            if (!canRead.test(sub.reader)) {
                status(sub, Wire.FIELD_STREAM_DENIED);
                continue;
            }
            if (!publishers.containsKey(sub.producer)) {
                ExtensionCatalog.Entry candidate = catalog.find(sub.producer);
                publishers.put(sub.producer, candidate != null && canPublish.test(candidate) ? candidate : null);
            }
            ExtensionCatalog.Entry publisher = publishers.get(sub.producer);
            NamedFieldSpec spec = publisher == null ? null : publisher.namedStreams.get(sub.key);
            if (spec == null) {
                status(sub, Wire.FIELD_STREAM_SOURCE_UNAVAILABLE);
            } else if (!riding) {
                status(sub, Wire.FIELD_STREAM_IDLE);
            } else {
                sub.eligible = true;
                wanted.putIfAbsent(sub.key, new Target(publisher, spec));
            }
        }
        for (Source source : new ArrayList<>(sources.values())) {
            if (!source.target.matches(wanted.get(source.key))) {
                sources.remove(source.key);
                source.close();
            }
        }
        retryAfter.keySet().retainAll(wanted.keySet());
        long now = SystemClock.elapsedRealtime();
        long nextRetry = Long.MAX_VALUE;
        for (Map.Entry<String, Target> request : wanted.entrySet()) {
            String key = request.getKey();
            if (sources.containsKey(key)) continue;
            Long after = retryAfter.get(key);
            if (after != null && now < after) {
                nextRetry = Math.min(nextRetry, after);
                continue;
            }
            retryAfter.remove(key);
            Source source = new Source(key, request.getValue());
            sources.put(key, source);
            source.open();
        }
        for (Subscription sub : new ArrayList<>(subscriptions.values())) {
            if (!sub.eligible || sub.state == Wire.FIELD_STREAM_VALUE || sub.state == Wire.FIELD_STREAM_NO_VALUE) continue;
            status(sub, sources.containsKey(sub.key) ? Wire.FIELD_STREAM_SEARCHING : Wire.FIELD_STREAM_SOURCE_UNAVAILABLE);
        }
        if (nextRetry != Long.MAX_VALUE) main.postDelayed(retry, Math.max(1, nextRetry - now));
    }

    private void accept(Source source, Bundle packet, long time) {
        if (sources.get(source.key) != source) return;
        changed();
        if (sources.get(source.key) != source) return;
        Bundle frame;
        boolean empty;
        try {
            empty = packet != null && packet.isEmpty();
            frame = packet == null || empty ? null : source.target.spec.validate(packet);
        } catch (RuntimeException malformed) {
            return;
        }
        if (frame == null && !empty) return;
        long seq = frame == null ? 0 : ++sequence;
        for (Subscription sub : new ArrayList<>(subscriptions.values())) {
            if (!sub.eligible || !sub.key.equals(source.key)) continue;
            if (frame == null) {
                status(sub, Wire.FIELD_STREAM_NO_VALUE);
            } else if (sub.inFlight == 0) {
                sub.inFlight = seq;
                send(sub, Wire.FIELD_STREAM_VALUE, seq, time, frame, source.target.spec.units);
            }
        }
    }

    private void status(Subscription sub, int state) {
        if (sub.state != state) send(sub, state, 0, 0, Bundle.EMPTY, Bundle.EMPTY);
    }

    private void send(Subscription sub, int state, long seq, long time, Bundle frame, Bundle units) {
        try {
            sub.listener.onUpdate(state, seq, time, frame, units);
            sub.state = state;
        } catch (RemoteException gone) {
            drop(sub);
            main.post(this::changed);
        }
    }

    static void report(IFieldValuesListener listener, int state) {
        try {
            listener.onUpdate(state, 0, 0, Bundle.EMPTY, Bundle.EMPTY);
        } catch (RemoteException gone) {
            // The caller has already gone away.
        }
    }

    private void drop(Subscription sub) {
        if (subscriptions.remove(sub.listener.asBinder(), sub)) sub.listener.asBinder().unlinkToDeath(sub.death, 0);
    }

    private final class Subscription {
        final ExtensionCatalog.Entry reader;
        final IBinder session;
        final String producer;
        final String key;
        final IFieldValuesListener listener;
        final IBinder.DeathRecipient death = () -> main.post(() -> { drop(this); changed(); });
        boolean eligible;
        long inFlight;
        int state = -1;

        Subscription(ExtensionCatalog.Entry reader, IBinder session, String producer, String key, IFieldValuesListener listener) {
            this.reader = reader;
            this.session = session;
            this.producer = producer;
            this.key = key;
            this.listener = listener;
        }
    }

    private static final class Target {
        final ExtensionCatalog.Entry entry;
        final NamedFieldSpec spec;

        Target(ExtensionCatalog.Entry entry, NamedFieldSpec spec) {
            this.entry = entry;
            this.spec = spec;
        }

        boolean matches(Target current) {
            return current != null && current.entry.uid == entry.uid
                    && current.entry.grantKey().equals(entry.grantKey()) && current.spec.members.equals(spec.members);
        }
    }

    private final class Source implements ServiceConnection {
        final String key;
        final Target target;
        final Runnable timeout = this::failed;
        private final IFieldValuesSink sink = new IFieldValuesSink.Stub() {
            private long nextAccept;
            private boolean pending;

            @Override public synchronized void onValues(Bundle values) {
                long now = SystemClock.elapsedRealtime();
                if (closed || Binder.getCallingUid() != target.entry.uid || pending || now < nextAccept) return;
                nextAccept = now + Wire.NAMED_FIELD_INTERVAL_MS;
                if (!bounded(values)) return;
                pending = true;
                long time = System.currentTimeMillis();
                main.post(() -> {
                    synchronized (this) { pending = false; }
                    accept(Source.this, values, time);
                });
            }
        };
        private IXcadeyExtension service;
        private boolean bound;
        private volatile boolean closed;

        Source(String key, Target target) {
            this.key = key;
            this.target = target;
        }

        void open() {
            Intent bind = new Intent(Wire.EXTENSION_ACTION).setComponent(target.entry.component);
            try {
                bound = context.bindService(bind, this, Context.BIND_AUTO_CREATE);
            } catch (SecurityException denied) {
                main.post(this::failed);
                return;
            }
            if (bound) main.postDelayed(timeout, PROBE_TIMEOUT_MS);
            else main.post(this::failed);
        }

        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            if (sources.get(key) != this) return;
            IXcadeyExtension candidate = IXcadeyExtension.Stub.asInterface(binder);
            try {
                candidate.describe(new IExtensionProbe.Stub() {
                    @Override public void onDescriptor(String id, int major, int minor) {
                        if (Binder.getCallingUid() != target.entry.uid) return;
                        main.post(() -> start(candidate, id, major, minor));
                    }
                });
            } catch (RemoteException gone) {
                failed();
            }
        }

        private void start(IXcadeyExtension candidate, String id, int major, int minor) {
            changed();
            if (sources.get(key) != this || service != null) return;
            if (!target.entry.id.equals(id) || major != Wire.PROTOCOL_MAJOR || minor < Wire.NAMED_FIELD_STREAM_MINOR) {
                failed();
                return;
            }
            main.removeCallbacks(timeout);
            service = candidate;
            try {
                service.startFieldValues(target.spec.id, sink);
            } catch (RemoteException gone) {
                failed();
            }
        }

        @Override public void onServiceDisconnected(ComponentName name) { failed(); }
        @Override public void onBindingDied(ComponentName name) { failed(); }
        @Override public void onNullBinding(ComponentName name) { failed(); }

        private void failed() {
            if (!sources.remove(key, this)) return;
            close();
            retryAfter.put(key, SystemClock.elapsedRealtime() + RETRY_MS);
            for (Subscription sub : new ArrayList<>(subscriptions.values())) {
                if (sub.eligible && sub.key.equals(key)) status(sub, Wire.FIELD_STREAM_SOURCE_UNAVAILABLE);
            }
            changed();
        }

        void close() {
            closed = true;
            main.removeCallbacks(timeout);
            if (service != null) {
                try {
                    service.stopFieldValues(sink);
                } catch (RemoteException gone) {
                    // Android has already released the producer process.
                }
                service = null;
            }
            if (bound) {
                context.unbindService(this);
                bound = false;
            }
        }
    }

    private static boolean bounded(Bundle bundle) {
        if (bundle == null) return false;
        Parcel parcel = Parcel.obtain();
        try {
            bundle.writeToParcel(parcel, 0);
            return parcel.dataSize() <= 4096;
        } catch (RuntimeException malformed) {
            return false;
        } finally {
            parcel.recycle();
        }
    }
}
