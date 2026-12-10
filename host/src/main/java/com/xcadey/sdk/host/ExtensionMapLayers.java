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

import com.xcadey.sdk.internal.IExtensionProbe;
import com.xcadey.sdk.internal.IMapLayerSink;
import com.xcadey.sdk.internal.IXcadeyExtension;
import com.xcadey.sdk.internal.Wire;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Main-thread owner of the producers attached to the currently visible ride map. */
final class ExtensionMapLayers {
    private final Context context;
    private final Handler main;
    private final ExtensionCatalog catalog;
    private final Predicate<ExtensionCatalog.Entry> authorized;
    private final Supplier<ExtensionOperationUi> currentUi;
    private final Map<String, Connection> connections = new HashMap<>();
    private boolean visible;

    ExtensionMapLayers(Context context, Handler main, ExtensionCatalog catalog,
            Predicate<ExtensionCatalog.Entry> authorized, Supplier<ExtensionOperationUi> currentUi) {
        this.context = context;
        this.main = main;
        this.catalog = catalog;
        this.authorized = authorized;
        this.currentUi = currentUi;
    }

    void setVisible(boolean next) {
        if (visible == next) return;
        visible = next;
        if (visible) {
            refresh();
        } else {
            for (String owner : new ArrayList<>(connections.keySet())) remove(owner);
        }
    }

    void refresh() {
        if (!visible || currentUi.get() == null) return;
        Map<String, ExtensionCatalog.Entry> wanted = new HashMap<>();
        for (ExtensionCatalog.Entry entry : catalog.installed()) {
            if (entry.mapLayer && authorized.test(entry)) wanted.put(entry.packageName(), entry);
        }
        for (String owner : new ArrayList<>(connections.keySet())) {
            ExtensionCatalog.Entry entry = wanted.get(owner);
            ExtensionCatalog.Entry old = connections.get(owner).entry;
            if (entry == null || entry.uid != old.uid || !entry.grantKey().equals(old.grantKey())) {
                remove(owner);
            }
        }
        for (ExtensionCatalog.Entry entry : wanted.values()) {
            if (connections.containsKey(entry.packageName())) continue;
            Connection connection = new Connection(entry);
            connections.put(entry.packageName(), connection);
            connection.open();
        }
    }

    void remove(String owner) {
        Connection connection = connections.remove(owner);
        if (connection != null) connection.close();
    }

    private final class Connection implements ServiceConnection {
        final ExtensionCatalog.Entry entry;
        boolean bound;
        IXcadeyExtension service;
        IMapLayerSink sink;

        Connection(ExtensionCatalog.Entry entry) { this.entry = entry; }

        void open() {
            Intent intent = new Intent(Wire.EXTENSION_ACTION).setComponent(entry.component);
            try {
                bound = context.bindService(intent, this, Context.BIND_AUTO_CREATE);
            } catch (SecurityException denied) {
                bound = false;
            }
            if (!bound) remove(entry.packageName());
        }

        boolean current() { return connections.get(entry.packageName()) == this; }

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
                    || minor < Wire.MAP_LAYER_MINOR || !authorized.test(entry)) {
                remove(entry.packageName());
                return;
            }
            sink = new IMapLayerSink.Stub() {
                @Override public void onChanges(Bundle changes) {
                    if (Binder.getCallingUid() != entry.uid || changes == null) return;
                    main.post(() -> {
                        ExtensionOperationUi ui = currentUi.get();
                        if (!current() || sink != this || ui == null || !authorized.test(entry)) return;
                        try {
                            if (ExtensionOperations.validMapPayload(Wire.UPDATE_MAP_OVERLAYS, changes)) {
                                ui.perform(Wire.PUBLISH_MAP_LAYER, entry.packageName(), entry.label,
                                        changes, ignored -> {});
                            }
                        } catch (RuntimeException invalid) {
                            // Ignore malformed batches without changing the current layers.
                        }
                    });
                }
            };
            try {
                candidate.startMapLayer(sink);
            } catch (RemoteException gone) {
                remove(entry.packageName());
            }
        }

        private void clearLayer() {
            if (sink == null) return;
            sink = null;
            ExtensionOperationUi ui = currentUi.get();
            if (ui != null) ui.clearMapLayer(entry.packageName());
        }

        @Override public void onServiceDisconnected(ComponentName name) {
            service = null;
            clearLayer();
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
                    service.stopMapLayer(sink);
                } catch (RemoteException gone) {
                    // The extension's process already released its resources.
                }
            }
            clearLayer();
            service = null;
            if (bound) {
                bound = false;
                context.unbindService(this);
            }
        }
    }
}
