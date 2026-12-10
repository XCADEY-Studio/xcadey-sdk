package com.xcadey.sdk.host;

import android.os.IBinder;
import android.os.RemoteCallbackList;
import android.os.RemoteException;

import com.xcadey.sdk.ConfigurationListener.Scope;
import com.xcadey.sdk.internal.IConfigurationListener;
import com.xcadey.sdk.internal.Wire;

import java.util.EnumMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.ToIntFunction;

/** The latest configuration per scope and its authorized subscribers, on the host dispatcher. */
final class ConfigurationEvents {
    private static final int MAX_SUBSCRIBERS = 32;
    private static final int MAX_PER_UID = 4;

    private final EnumMap<Scope, String> snapshots = new EnumMap<>(Scope.class);
    private final RemoteCallbackList<IConfigurationListener> subscribers = new RemoteCallbackList<>();
    private final ToIntFunction<ExtensionCatalog.Entry> grantedScopes;
    private String routeWithLocation;

    ConfigurationEvents(ToIntFunction<ExtensionCatalog.Entry> grantedScopes) {
        this.grantedScopes = grantedScopes;
        snapshots.put(Scope.RIDE_ROUTE, "{}");
        snapshots.put(Scope.RIDE_WORKOUT, "{}");
    }

    void subscribe(ExtensionCatalog.Entry identity, int requested, IConfigurationListener callback) {
        int scopes = requested & Wire.CONFIGURATION_MASK;
        if (scopes == 0) return;
        IBinder binder = callback.asBinder();
        int count = subscribers.beginBroadcast();
        int forUid = 0;
        IConfigurationListener previous = null;
        try {
            for (int index = 0; index < count; index++) {
                IConfigurationListener registered = subscribers.getBroadcastItem(index);
                Session session = (Session) subscribers.getBroadcastCookie(index);
                if (binder.equals(registered.asBinder())) {
                    if (session.identity.uid != identity.uid) return;
                    previous = registered;
                } else if (session.identity.uid == identity.uid) {
                    forUid++;
                }
            }
        } finally {
            subscribers.finishBroadcast();
        }
        if ((previous == null && count >= MAX_SUBSCRIBERS) || forUid >= MAX_PER_UID) {
            deny(callback, scopes);
            return;
        }
        if (previous != null) subscribers.unregister(previous);
        Session session = new Session(identity, scopes);
        if (subscribers.register(callback, session)) {
            deliver(callback, session, session.scopes, null);
        }
    }

    void unsubscribe(int uid, IConfigurationListener callback) {
        int count = subscribers.beginBroadcast();
        IConfigurationListener matching = null;
        try {
            for (int index = 0; index < count; index++) {
                Session session = (Session) subscribers.getBroadcastCookie(index);
                IConfigurationListener registered = subscribers.getBroadcastItem(index);
                if (session.identity.uid == uid && registered.asBinder().equals(callback.asBinder())) {
                    matching = registered;
                    break;
                }
            }
        } finally {
            subscribers.finishBroadcast();
        }
        if (matching != null) subscribers.unregister(matching);
    }

    void publish(Scope scope, String json) {
        if (Objects.equals(snapshots.put(scope, json), json)) return;
        broadcast(null, scope);
    }

    void clear(Scope scope) {
        snapshots.remove(scope);
    }

    void publishRoute(String basic, String withLocation) {
        String previous = snapshots.put(Scope.RIDE_ROUTE, basic);
        String previousWithLocation = routeWithLocation;
        routeWithLocation = withLocation;
        if (!Objects.equals(previous, basic) || !Objects.equals(previousWithLocation, withLocation)) {
            broadcast(null, Scope.RIDE_ROUTE);
        }
    }

    void onGrantChanged(String packageName) {
        broadcast(packageName, null);
    }

    void removePackage(String packageName) {
        List<IConfigurationListener> removed = new ArrayList<>();
        int count = subscribers.beginBroadcast();
        try {
            for (int index = 0; index < count; index++) {
                Session session = (Session) subscribers.getBroadcastCookie(index);
                if (session.identity.packageName().equals(packageName)) {
                    IConfigurationListener callback = subscribers.getBroadcastItem(index);
                    deny(callback, session.scopes);
                    removed.add(callback);
                }
            }
        } finally {
            subscribers.finishBroadcast();
        }
        for (IConfigurationListener callback : removed) subscribers.unregister(callback);
    }

    private void broadcast(String packageName, Scope changed) {
        int count = subscribers.beginBroadcast();
        try {
            for (int index = 0; index < count; index++) {
                Session session = (Session) subscribers.getBroadcastCookie(index);
                if (packageName == null || session.identity.packageName().equals(packageName)) {
                    deliver(subscribers.getBroadcastItem(index), session, 0, changed);
                }
            }
        } finally {
            subscribers.finishBroadcast();
        }
    }

    private void deliver(IConfigurationListener callback, Session session, int initial, Scope changed) {
        int grants = grantedScopes.applyAsInt(session.identity);
        int allowed = grants & session.scopes;
        int updated = session.allowed ^ allowed;
        session.allowed = allowed;
        boolean locationAllowed = (grants & Wire.RIDING_LOCATION) != 0;
        boolean locationChanged = locationAllowed != session.locationAllowed;
        session.locationAllowed = locationAllowed;
        try {
            for (Scope scope : Scope.values()) {
                int bit = scope.wireValue();
                boolean granted = (allowed & bit) != 0;
                boolean accessChanged = ((initial | updated) & bit) != 0;
                if (accessChanged) callback.onAccess(bit, granted);
                boolean scopedRoute = scope == Scope.RIDE_ROUTE && routeWithLocation != null;
                String snapshot = scopedRoute && locationAllowed ? routeWithLocation : snapshots.get(scope);
                boolean changedRouteView = scopedRoute && locationChanged;
                if (granted && snapshot != null && (accessChanged || changed == scope || changedRouteView)) {
                    callback.onSnapshot(bit, snapshot);
                }
            }
        } catch (RemoteException gone) {
            subscribers.unregister(callback);
        }
    }

    static void deny(IConfigurationListener callback, int scopes) {
        try {
            for (Scope scope : Scope.values()) {
                if ((scopes & scope.wireValue()) != 0) callback.onAccess(scope.wireValue(), false);
            }
        } catch (RemoteException gone) {
            // No receiver remains.
        }
    }

    private static final class Session {
        final ExtensionCatalog.Entry identity;
        final int scopes;
        int allowed;
        boolean locationAllowed;

        Session(ExtensionCatalog.Entry identity, int scopes) {
            this.identity = identity;
            this.scopes = scopes;
        }
    }
}
