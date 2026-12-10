package com.xcadey.sdk.host;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Binder;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.RemoteException;

import com.xcadey.sdk.OperationResult.Status;
import com.xcadey.sdk.internal.IExtensionProbe;
import com.xcadey.sdk.internal.IFitWriterSink;
import com.xcadey.sdk.internal.IOperationResult;
import com.xcadey.sdk.internal.IXcadeyExtension;
import com.xcadey.sdk.internal.Wire;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

/** Owns the bound FIT writers for the current ride on the host main thread. */
final class ExtensionFitWriters {
    private final Context context;
    private final Handler main;
    private final ExtensionCatalog catalog;
    private final Predicate<ExtensionCatalog.Entry> authorized;
    private final LongSupplier activeRide;
    private final ExtensionOperations operations;
    private final Map<String, Connection> connections = new HashMap<>();

    ExtensionFitWriters(Context context, Handler main, ExtensionCatalog catalog,
            Predicate<ExtensionCatalog.Entry> authorized, LongSupplier activeRide,
            ExtensionOperations operations) {
        this.context = context;
        this.main = main;
        this.catalog = catalog;
        this.authorized = authorized;
        this.activeRide = activeRide;
        this.operations = operations;
    }

    void refresh() {
        long ride = activeRide.getAsLong();
        if (ride == 0) {
            close();
            return;
        }
        Map<String, ExtensionCatalog.Entry> wanted = new HashMap<>();
        for (ExtensionCatalog.Entry entry : catalog.installed()) {
            if (entry.fitFile && authorized.test(entry)) wanted.put(entry.packageName(), entry);
        }
        for (Connection connection : new ArrayList<>(connections.values())) {
            ExtensionCatalog.Entry next = wanted.get(connection.entry.packageName());
            if (connection.ride != ride || next == null || next.uid != connection.entry.uid
                    || !next.grantKey().equals(connection.entry.grantKey())) remove(connection.entry.packageName());
        }
        for (ExtensionCatalog.Entry entry : wanted.values()) {
            if (connections.containsKey(entry.packageName())) continue;
            Connection connection = new Connection(entry, ride);
            connections.put(entry.packageName(), connection);
            connection.open();
        }
    }

    void close() {
        for (String owner : new ArrayList<>(connections.keySet())) remove(owner);
    }

    void remove(String owner) {
        Connection connection = connections.remove(owner);
        if (connection != null) connection.close();
    }

    private final class Connection implements ServiceConnection {
        final ExtensionCatalog.Entry entry;
        final long ride;
        boolean bound;
        IXcadeyExtension service;
        IFitWriterSink sink;

        Connection(ExtensionCatalog.Entry entry, long ride) {
            this.entry = entry;
            this.ride = ride;
        }

        void open() {
            Intent intent = new Intent(Wire.EXTENSION_ACTION).setComponent(entry.component);
            try {
                bound = context.bindService(intent, this, Context.BIND_AUTO_CREATE);
            } catch (SecurityException denied) {
                bound = false;
            }
            if (!bound) remove(entry.packageName());
        }

        boolean current() {
            return connections.get(entry.packageName()) == this && activeRide.getAsLong() == ride;
        }

        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            if (!current()) return;
            IXcadeyExtension candidate = IXcadeyExtension.Stub.asInterface(binder);
            service = candidate;
            try {
                candidate.describe(new IExtensionProbe.Stub() {
                    @Override public void onDescriptor(String id, int major, int minor) {
                        int uid = Binder.getCallingUid();
                        main.post(() -> start(candidate, uid, id, major, minor));
                    }
                });
            } catch (RemoteException gone) {
                remove(entry.packageName());
            }
        }

        private void start(IXcadeyExtension candidate, int uid, String id, int major, int minor) {
            if (!current() || service != candidate || sink != null) return;
            if (uid != entry.uid || !entry.id.equals(id) || major != Wire.PROTOCOL_MAJOR
                    || minor < Wire.FIT_WRITER_MINOR || !authorized.test(entry)) {
                remove(entry.packageName());
                return;
            }
            sink = new IFitWriterSink.Stub() {
                @Override public void write(int operation, Bundle payload, IOperationResult result) {
                    if (result == null || Binder.getCallingUid() != entry.uid) return;
                    main.post(() -> {
                        if (!current() || sink != this) {
                            ExtensionOperations.respond(result, Status.CANCELLED, null);
                        } else if (operation < Wire.WRITE_FIT_RECORD || operation > Wire.WRITE_FIT_EVENT
                                || payload == null) {
                            ExtensionOperations.respond(result, Status.INVALID_REQUEST, null);
                        } else {
                            operations.perform(entry, operation, payload, result);
                        }
                    });
                }
            };
            try {
                if (minor >= Wire.FIT_DEVELOPER_INTEGER_TYPES_MINOR) {
                    candidate.startFitWriterWithProtocol(sink, Wire.PROTOCOL_MINOR);
                } else {
                    candidate.startFitWriter(sink);
                }
            } catch (RemoteException gone) {
                remove(entry.packageName());
            }
        }

        @Override public void onServiceDisconnected(ComponentName name) {
            service = null;
            sink = null;
        }

        @Override public void onBindingDied(ComponentName name) {
            if (current()) {
                remove(entry.packageName());
                refresh();
            }
        }

        @Override public void onNullBinding(ComponentName name) {
            if (current()) remove(entry.packageName());
        }

        void close() {
            if (service != null && sink != null) {
                try {
                    service.stopFitWriter(sink);
                } catch (RemoteException gone) {
                    // The process has already released its writer.
                }
            }
            sink = null;
            service = null;
            if (bound) {
                bound = false;
                context.unbindService(this);
            }
        }
    }
}
