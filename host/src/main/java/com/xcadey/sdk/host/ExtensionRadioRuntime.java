package com.xcadey.sdk.host;

import android.os.IBinder;

import com.xcadey.sdk.OperationResult.Status;
import com.xcadey.sdk.internal.IOperationResult;
import com.xcadey.sdk.internal.Wire;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Main-thread broker. A resource ID belongs to one live Binder session and one radio. */
final class ExtensionRadioRuntime {
    private final Slot bluetooth = new Slot(Wire.RADIO_BLUETOOTH);
    private final Slot ant = new Slot(Wire.RADIO_ANT);
    private ExtensionRadioPlatform platform;

    void attach(ExtensionRadioPlatform platform) { this.platform = platform; }

    void detach(ExtensionRadioPlatform platform) {
        if (this.platform != platform) return;
        this.platform = null;
        bluetooth.removeIf(lease -> true, Status.UNAVAILABLE);
        ant.removeIf(lease -> true, Status.UNAVAILABLE);
    }

    void change(ExtensionCatalog.Entry owner, IBinder session, int radio, String id,
            boolean acquire, IOperationResult result) {
        Slot slot = radio == Wire.RADIO_BLUETOOTH ? bluetooth : radio == Wire.RADIO_ANT ? ant : null;
        if (slot == null || id == null || !id.matches("[A-Za-z0-9_.-]{1,64}")) {
            respond(result, Status.INVALID_REQUEST);
        } else if (acquire) {
            slot.acquire(owner, session, id, result);
        } else {
            slot.release(session, id, result);
        }
    }

    void endSession(IBinder session) {
        bluetooth.removeIf(lease -> lease.session.equals(session), Status.CANCELLED);
        ant.removeIf(lease -> lease.session.equals(session), Status.CANCELLED);
    }

    void revoke(String packageName) {
        bluetooth.removeIf(lease -> lease.owner.packageName().equals(packageName), Status.DENIED);
        ant.removeIf(lease -> lease.owner.packageName().equals(packageName), Status.DENIED);
    }

    void cancel(int uid, IOperationResult result) {
        bluetooth.cancel(uid, result);
        ant.cancel(uid, result);
    }

    private static void respond(IOperationResult result, Status status) {
        ExtensionOperations.respond(result, status, null);
    }

    private final class Slot {
        final int radio;
        final Map<IBinder, Map<String, Lease>> owners = new LinkedHashMap<>();
        final List<IOperationResult> finalReleases = new ArrayList<>();
        ExtensionRadioPlatform activePlatform;
        boolean changing;

        Slot(int radio) { this.radio = radio; }

        void acquire(ExtensionCatalog.Entry owner, IBinder session, String id, IOperationResult result) {
            if (platform == null) {
                respond(result, Status.UNAVAILABLE);
                return;
            }
            Map<String, Lease> resources = owners.get(session);
            Lease lease = resources == null ? null : resources.get(id);
            if (lease == null) {
                int forOwner = owners.values().stream().flatMap(map -> map.values().stream())
                        .filter(candidate -> candidate.owner.uid == owner.uid).mapToInt(ignored -> 1).sum();
                if (forOwner >= 8 || owners.size() >= 32) {
                    respond(result, Status.BUSY);
                    return;
                }
                lease = new Lease(owner, session, id);
                owners.computeIfAbsent(session, ignored -> new LinkedHashMap<>()).put(id, lease);
            }
            if (lease.waiters.size() >= 4) {
                respond(result, Status.BUSY);
                return;
            }
            lease.waiters.add(result);
            reconcile();
        }

        void release(IBinder session, String id, IOperationResult result) {
            Map<String, Lease> resources = owners.get(session);
            Lease removed = resources == null ? null : resources.get(id);
            if (removed == null) {
                respond(result, Status.OK);
                return;
            }
            discard(removed, Status.CANCELLED);
            if (owners.isEmpty()) finalReleases.add(result);
            else respond(result, Status.OK);
            reconcile();
        }

        void discard(Lease lease, Status status) {
            Map<String, Lease> resources = owners.get(lease.session);
            resources.remove(lease.id);
            if (resources.isEmpty()) owners.remove(lease.session);
            lease.finish(status);
        }

        void removeIf(Predicate<Lease> matches, Status status) {
            for (Lease lease : leases()) if (matches.test(lease)) discard(lease, status);
            reconcile();
        }

        void cancel(int uid, IOperationResult result) {
            for (Lease lease : leases()) {
                if (lease.owner.uid != uid) continue;
                if (lease.waiters.removeIf(waiter -> waiter.asBinder().equals(result.asBinder()))
                        && lease.waiters.isEmpty() && !lease.acquired) {
                    discard(lease, Status.CANCELLED);
                }
            }
            reconcile();
        }

        List<Lease> leases() {
            List<Lease> snapshot = new ArrayList<>();
            for (Map<String, Lease> resources : owners.values()) snapshot.addAll(resources.values());
            return snapshot;
        }

        void reconcile() {
            if (changing) return;
            boolean required = !owners.isEmpty();
            if (required == (activePlatform != null)) {
                for (Lease lease : leases()) lease.finish(Status.OK);
                finishReleases(Status.OK);
                return;
            }
            ExtensionRadioPlatform target = required ? platform : activePlatform;
            if (target == null) return;
            changing = true;
            target.setRequested(radio, required, status -> {
                changing = false;
                if (required) {
                    if (status == Status.OK) activePlatform = target;
                    else for (Lease lease : leases()) discard(lease, status);
                } else {
                    activePlatform = null;
                    finishReleases(status);
                }
                reconcile();
            });
        }

        void finishReleases(Status status) {
            for (IOperationResult result : finalReleases) respond(result, status);
            finalReleases.clear();
        }
    }

    private static final class Lease {
        final ExtensionCatalog.Entry owner;
        final IBinder session;
        final String id;
        final List<IOperationResult> waiters = new ArrayList<>();
        boolean acquired;

        Lease(ExtensionCatalog.Entry owner, IBinder session, String id) {
            this.owner = owner;
            this.session = session;
            this.id = id;
        }

        void finish(Status status) {
            if (status == Status.OK) acquired = true;
            for (IOperationResult result : waiters) respond(result, status);
            waiters.clear();
        }
    }
}
