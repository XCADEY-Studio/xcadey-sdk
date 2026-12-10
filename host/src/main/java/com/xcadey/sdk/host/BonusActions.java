package com.xcadey.sdk.host;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.RemoteException;

import com.xcadey.sdk.OperationResult.Status;
import com.xcadey.sdk.internal.IExtensionProbe;
import com.xcadey.sdk.internal.IOperationResult;
import com.xcadey.sdk.internal.IXcadeyExtension;
import com.xcadey.sdk.internal.Wire;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Rider-owned shortcut selection and one-shot service dispatch, on the host main thread. */
final class BonusActions {
    private final Context context;
    private final Handler main;
    private final ExtensionCatalog catalog;
    private final SharedPreferences selected;
    private final Predicate<ExtensionCatalog.Entry> authorized;
    private final BooleanSupplier activeRide;
    private Invocation pending;
    Runnable changed;

    BonusActions(Context context, Handler main, ExtensionCatalog catalog,
            Predicate<ExtensionCatalog.Entry> authorized, BooleanSupplier activeRide) {
        this.context = context;
        this.main = main;
        this.catalog = catalog;
        this.authorized = authorized;
        this.activeRide = activeRide;
        selected = context.getSharedPreferences("xcadey_bonus_actions_v1", Context.MODE_PRIVATE);
    }

    List<Map<String, Object>> describe(String packageName, boolean selectedOnly) {
        List<Map<String, Object>> visible = new ArrayList<>();
        for (ExtensionCatalog.Entry entry : catalog.installed()) {
            if ((packageName != null && !packageName.equals(entry.packageName())) || !authorized.test(entry)) continue;
            for (Map.Entry<String, String> action : entry.actions.entrySet()) {
                String key = entry.packageName() + '/' + action.getKey();
                boolean pinned = isSelected(key, entry);
                if (selectedOnly && !pinned) continue;
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", key);
                item.put("name", action.getValue());
                item.put("extension", entry.label);
                item.put("selected", pinned);
                visible.add(item);
            }
        }
        return visible;
    }

    boolean select(String key, boolean pin) {
        ExtensionCatalog.Entry entry = resolve(key);
        if (entry == null) return false;
        SharedPreferences.Editor edit = selected.edit();
        if (pin) edit.putString(key, entry.grantKey());
        else edit.remove(key);
        edit.apply();
        if (!pin && pending != null && key.equals(pending.key)) pending.finish(Status.DENIED);
        notifyChanged();
        return true;
    }

    void grantChanged(String packageName, boolean forget) {
        cancelRevoked(packageName);
        if (forget) {
            SharedPreferences.Editor edit = selected.edit();
            for (String key : selected.getAll().keySet()) {
                if (key.startsWith(packageName + '/')) edit.remove(key);
            }
            edit.apply();
        }
        notifyChanged();
    }

    void cancelRevoked(String packageName) {
        if (pending != null && pending.owner.packageName().equals(packageName)
                && !pending.allowed.test(pending.owner)) pending.finish(Status.DENIED);
    }

    private void notifyChanged() {
        if (changed != null) changed.run();
    }

    private boolean isSelected(String key, ExtensionCatalog.Entry entry) {
        return entry.grantKey().equals(selected.getString(key, null));
    }

    private ExtensionCatalog.Entry resolve(String key) {
        int slash = key.indexOf('/');
        if (slash <= 0) return null;
        ExtensionCatalog.Entry entry = catalog.find(key.substring(0, slash));
        return entry != null && entry.actions.containsKey(key.substring(slash + 1))
                && authorized.test(entry) ? entry : null;
    }

    void run(String key, Consumer<Status> done) {
        ExtensionCatalog.Entry entry = resolve(key);
        if (entry == null || !isSelected(key, entry)) {
            done.accept(Status.DENIED);
            return;
        }
        String actionId = key.substring(key.indexOf('/') + 1);
        dispatch(entry, key, null, actionId,
                current -> authorized.test(current) && current.actions.containsKey(actionId) && isSelected(key, current), done);
    }

    void runMapPoi(ExtensionCatalog.Entry entry, String poiId, String actionId,
            Predicate<ExtensionCatalog.Entry> allowed, Consumer<Status> done) {
        dispatch(entry, null, poiId, actionId, allowed, done);
    }

    private void dispatch(ExtensionCatalog.Entry entry, String key, String poiId, String actionId,
            Predicate<ExtensionCatalog.Entry> allowed, Consumer<Status> done) {
        if (!activeRide.getAsBoolean()) {
            done.accept(Status.INVALID_STATE);
        } else if (pending != null) {
            done.accept(Status.BUSY);
        } else {
            pending = new Invocation(entry, key, poiId, actionId, allowed, done);
            pending.open();
        }
    }

    private final class Invocation implements ServiceConnection {
        final ExtensionCatalog.Entry owner;
        final String key;
        final String poiId;
        final String actionId;
        final Predicate<ExtensionCatalog.Entry> allowed;
        final Consumer<Status> done;
        final Runnable timeout = () -> finish(Status.TIMEOUT);
        boolean bound;
        boolean delivered;

        Invocation(ExtensionCatalog.Entry owner, String key, String poiId, String actionId,
                Predicate<ExtensionCatalog.Entry> allowed, Consumer<Status> done) {
            this.owner = owner;
            this.key = key;
            this.poiId = poiId;
            this.actionId = actionId;
            this.allowed = allowed;
            this.done = done;
        }

        void open() {
            try {
                int flags = Context.BIND_AUTO_CREATE;
                if (Build.VERSION.SDK_INT >= 34) flags |= Context.BIND_ALLOW_ACTIVITY_STARTS;
                bound = context.bindService(new Intent(Wire.EXTENSION_ACTION).setComponent(owner.component), this, flags);
            } catch (SecurityException denied) {
                finish(Status.DENIED);
                return;
            }
            if (bound) main.postDelayed(timeout, 4_000);
            else finish(Status.UNAVAILABLE);
        }

        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            if (pending != this) return;
            IXcadeyExtension extension = IXcadeyExtension.Stub.asInterface(binder);
            try {
                extension.describe(new IExtensionProbe.Stub() {
                    @Override public void onDescriptor(String id, int major, int minor) {
                        int uid = Binder.getCallingUid();
                        main.post(() -> checked(extension, id, uid, major, minor));
                    }
                });
            } catch (RemoteException gone) {
                finish(Status.UNAVAILABLE);
            }
        }

        private void checked(IXcadeyExtension extension, String id, int uid, int major, int minor) {
            if (pending != this || delivered) return;
            ExtensionCatalog.Entry current = catalog.find(owner.packageName());
            if (uid != owner.uid || !owner.id.equals(id) || current == null || current.uid != owner.uid
                    || !current.grantKey().equals(owner.grantKey()) || !allowed.test(current)) {
                finish(Status.DENIED);
                return;
            }
            int minimum = poiId == null ? Wire.BONUS_ACTION_MINOR : Wire.MAP_POI_ACTION_MINOR;
            if (major != Wire.PROTOCOL_MAJOR || minor < minimum) {
                finish(Status.UNAVAILABLE);
                return;
            }
            if (!activeRide.getAsBoolean()) {
                finish(Status.INVALID_STATE);
                return;
            }
            delivered = true;
            try {
                IOperationResult reply = new IOperationResult.Stub() {
                    @Override public void onComplete(int status, Bundle ignored) {
                        if (Binder.getCallingUid() == owner.uid) {
                            main.post(() -> finish(status == Status.OK.wireValue() ? Status.OK : Status.FAILED));
                        }
                    }
                };
                if (poiId == null) extension.runBonusAction(actionId, reply);
                else extension.runMapPoiAction(poiId, actionId, reply);
            } catch (RemoteException gone) {
                finish(Status.UNAVAILABLE);
            }
        }

        @Override public void onServiceDisconnected(ComponentName name) { finish(Status.UNAVAILABLE); }
        @Override public void onBindingDied(ComponentName name) { finish(Status.UNAVAILABLE); }
        @Override public void onNullBinding(ComponentName name) { finish(Status.UNAVAILABLE); }

        void finish(Status status) {
            if (pending != this) return;
            pending = null;
            main.removeCallbacks(timeout);
            if (bound) context.unbindService(this);
            done.accept(status);
        }
    }
}
