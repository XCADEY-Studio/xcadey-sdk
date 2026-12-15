package com.xcadey.sdk.host;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.content.pm.Signature;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import android.os.Build;

import com.xcadey.sdk.host.ExtensionManagement.Permission;
import com.xcadey.sdk.internal.Wire;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

final class ExtensionCatalog {
    static final String ID_PATTERN = "[a-z][a-z0-9_-]{0,63}";
    private static final int MAX_FIELDS = 24;
    private static final String ACTIVITY_PATTERN = "\\.?[a-zA-Z_$][a-zA-Z0-9_$]*(\\.[a-zA-Z_$][a-zA-Z0-9_$]*)*";
    private final PackageManager packages;
    private final String permission;

    ExtensionCatalog(Context context) {
        packages = context.getPackageManager();
        permission = context.getPackageName() + Wire.EXTENSION_PERMISSION_SUFFIX;
    }

    List<Entry> installed() {
        List<Entry> entries = new ArrayList<>();
        Map<String, List<ServiceInfo>> services = new HashMap<>();
        for (ResolveInfo result : packages.queryIntentServices(
                new Intent(Wire.EXTENSION_ACTION), PackageManager.GET_META_DATA)) {
            ServiceInfo service = result.serviceInfo;
            if (service != null) {
                services.computeIfAbsent(service.packageName, ignored -> new ArrayList<>())
                        .add(service);
            }
        }
        for (List<ServiceInfo> matches : services.values()) {
            Entry entry = singleEntry(matches);
            if (entry != null) entries.add(entry);
        }
        entries.sort((first, second) -> {
            int byLabel = first.label.compareToIgnoreCase(second.label);
            return byLabel != 0 ? byLabel : first.component.compareTo(second.component);
        });
        return entries;
    }

    Entry find(String packageName) {
        List<ServiceInfo> matches = new ArrayList<>();
        Intent discovery = new Intent(Wire.EXTENSION_ACTION).setPackage(packageName);
        for (ResolveInfo result : packages.queryIntentServices(discovery, PackageManager.GET_META_DATA)) {
            if (result.serviceInfo != null) matches.add(result.serviceInfo);
        }
        return singleEntry(matches);
    }

    private Entry singleEntry(List<ServiceInfo> matches) {
        if (matches.size() != 1) return null;
        ServiceInfo service = matches.get(0);
        if (!service.exported || !permission.equals(service.permission)) return null;
        int uid = service.applicationInfo.uid;
        String[] owners = packages.getPackagesForUid(uid);
        if (owners == null || owners.length != 1 || !service.packageName.equals(owners[0])) return null;

        String installation = installationIdentity(service.packageName);
        return installation == null ? null : readEntry(service, uid, installation);
    }

    private Entry readEntry(ServiceInfo service, int uid, String installation) {
        try (XmlResourceParser xml = service.loadXmlMetaData(packages, Wire.EXTENSION_METADATA)) {
            if (xml == null) return null;
            int token;
            do {
                token = xml.next();
            } while (token != XmlPullParser.START_TAG && token != XmlPullParser.END_DOCUMENT);
            if (token != XmlPullParser.START_TAG || !"xcadey-extension".equals(xml.getName())) {
                return null;
            }
            String id = xml.getAttributeValue(null, "id");
            if (id == null || !id.matches(ID_PATTERN)) return null;
            boolean mapLayer = xml.getAttributeBooleanValue(null, "mapLayer", false);
            boolean fitFile = xml.getAttributeBooleanValue(null, "fitFile", false);
            Resources resources = packages.getResourcesForApplication(service.applicationInfo);
            String prefix = service.packageName + "/" + id + "/";
            Map<String, FieldSpec> fields = new LinkedHashMap<>();
            Map<String, RideLayoutSpec> rideLayouts = new LinkedHashMap<>();
            Map<String, String> actions = new LinkedHashMap<>();
            Map<String, NamedFieldSpec> namedStreams = new TreeMap<>();
            Map<String, ComponentName> notificationActions = new LinkedHashMap<>();
            Set<Permission> permissions = null;
            while ((token = xml.next()) != XmlPullParser.END_DOCUMENT) {
                if (token != XmlPullParser.START_TAG || xml.getDepth() != 2) continue;
                if ("permissions".equals(xml.getName())) {
                    if (permissions != null) return null;
                    permissions = readPermissions(xml);
                } else if ("data-field".equals(xml.getName()) && fields.size() < MAX_FIELDS) {
                    FieldSpec field = FieldSpec.read(xml, resources, prefix);
                    if (field != null && fields.putIfAbsent(field.key, field) != null) return null;
                } else if ("ride-layout".equals(xml.getName()) && rideLayouts.size() < 12) {
                    RideLayoutSpec layout = RideLayoutSpec.read(xml, resources, prefix);
                    if (layout != null && rideLayouts.putIfAbsent(layout.key, layout) != null) return null;
                } else if ("field-stream".equals(xml.getName())) {
                    NamedFieldSpec stream = NamedFieldSpec.read(xml);
                    if (stream == null || namedStreams.size() >= 8
                            || namedStreams.putIfAbsent(prefix + stream.id, stream) != null) return null;
                } else if ("notification-action".equals(xml.getName())) {
                    String action = xml.getAttributeValue(null, "id");
                    String activity = xml.getAttributeValue(null, "activity");
                    if (action == null || !action.matches(ID_PATTERN) || activity == null
                            || activity.length() > 256 || !activity.matches(ACTIVITY_PATTERN)
                            || notificationActions.size() >= 12) return null;
                    ComponentName target = ComponentName.createRelative(service.packageName, activity);
                    if (notificationActions.putIfAbsent(action, target) != null) return null;
                } else if ("bonus-action".equals(xml.getName()) && actions.size() < 12) {
                    String action = xml.getAttributeValue(null, "id");
                    String label = xml.getAttributeValue(null, "label");
                    int resource = xml.getAttributeResourceValue(null, "label", 0);
                    if (resource != 0) label = resources.getString(resource);
                    if (action == null || !action.matches(ID_PATTERN) || label == null) continue;
                    label = label.trim();
                    if (!label.isEmpty() && label.length() <= 80 && actions.putIfAbsent(action, label) != null) {
                        return null;
                    }
                }
            }
            if (!Collections.disjoint(fields.keySet(), namedStreams.keySet())) return null;
            return new Entry(new ComponentName(service.packageName, service.name), uid, id,
                    service.loadLabel(packages).toString(), installation, fields, actions,
                    namedStreams, notificationActions, mapLayer, fitFile, rideLayouts, permissions);
        } catch (IOException | XmlPullParserException | PackageManager.NameNotFoundException
                | RuntimeException invalidMetadata) {
            return null;
        }
    }

    static Set<Permission> readPermissions(XmlPullParser xml)
            throws IOException, XmlPullParserException {
        Set<Permission> permissions = EnumSet.noneOf(Permission.class);
        int depth = xml.getDepth();
        int token;
        while ((token = xml.next()) != XmlPullParser.END_DOCUMENT) {
            if (token == XmlPullParser.END_TAG && xml.getDepth() == depth) break;
            if (token != XmlPullParser.START_TAG || xml.getDepth() != depth + 1
                    || !"permission".equals(xml.getName())) continue;
            Permission permission = Permission.find(xml.getAttributeValue(null, "id"));
            if (permission != null) permissions.add(permission);
        }
        return permissions;
    }

    @SuppressWarnings("deprecation")
    private String installationIdentity(String packageName) {
        try {
            boolean modern = Build.VERSION.SDK_INT >= 28;
            PackageInfo info = packages.getPackageInfo(packageName, modern
                    ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES);
            Signature[] signers = modern
                    ? (info.signingInfo == null ? null : info.signingInfo.getApkContentsSigners())
                    : info.signatures;
            if (signers == null || signers.length == 0) return null;
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            List<String> fingerprints = new ArrayList<>(signers.length);
            for (Signature signer : signers) {
                StringBuilder hex = new StringBuilder(64);
                for (byte b : digest.digest(signer.toByteArray())) {
                    hex.append(Character.forDigit((b & 0xff) >>> 4, 16));
                    hex.append(Character.forDigit(b & 0xf, 16));
                }
                fingerprints.add(hex.toString());
            }
            Collections.sort(fingerprints);
            return info.firstInstallTime + ":" + String.join(",", fingerprints);
        } catch (PackageManager.NameNotFoundException removed) {
            return null;
        } catch (NoSuchAlgorithmException missingSha256) {
            throw new IllegalStateException(missingSha256);
        }
    }

    static final class Entry {
        final ComponentName component;
        final int uid;
        final String id;
        final String label;
        final String installation;
        final Map<String, FieldSpec> fields;
        final Map<String, RideLayoutSpec> rideLayouts;
        final Map<String, String> actions;
        private final String authorization;
        final List<String> sharedFields;
        final Map<String, NamedFieldSpec> namedStreams;
        final Map<String, ComponentName> notificationActions;
        final boolean mapLayer;
        final boolean fitFile;
        private final Set<Permission> permissions;

        Entry(ComponentName component, int uid, String id, String label, String installation,
                Map<String, FieldSpec> fields) {
            this(component, uid, id, label, installation, fields, Collections.emptyMap());
        }

        Entry(ComponentName component, int uid, String id, String label, String installation,
                Map<String, FieldSpec> fields, Map<String, String> actions) {
            this(component, uid, id, label, installation, fields, actions, Collections.emptyMap());
        }

        Entry(ComponentName component, int uid, String id, String label, String installation,
                Map<String, FieldSpec> fields, Map<String, String> actions, Map<String, NamedFieldSpec> namedStreams) {
            this(component, uid, id, label, installation, fields, actions, namedStreams, Collections.emptyMap());
        }

        Entry(ComponentName component, int uid, String id, String label, String installation,
                Map<String, FieldSpec> fields, Map<String, String> actions, Map<String, NamedFieldSpec> namedStreams,
                Map<String, ComponentName> notificationActions) {
            this(component, uid, id, label, installation, fields, actions, namedStreams, notificationActions,
                    false, false);
        }

        Entry(ComponentName component, int uid, String id, String label, String installation,
                Map<String, FieldSpec> fields, Map<String, String> actions, Map<String, NamedFieldSpec> namedStreams,
                Map<String, ComponentName> notificationActions, boolean mapLayer, boolean fitFile) {
            this(component, uid, id, label, installation, fields, actions, namedStreams, notificationActions,
                    mapLayer, fitFile, Collections.emptyMap(), null);
        }

        Entry(ComponentName component, int uid, String id, String label, String installation,
                Map<String, FieldSpec> fields, Map<String, String> actions, Map<String, NamedFieldSpec> namedStreams,
                Map<String, ComponentName> notificationActions, boolean mapLayer, boolean fitFile,
                Map<String, RideLayoutSpec> rideLayouts, Set<Permission> permissions) {
            this.component = component;
            this.uid = uid;
            this.id = id;
            this.label = label;
            this.installation = installation;
            this.fields = Collections.unmodifiableMap(fields);
            this.rideLayouts = Collections.unmodifiableMap(rideLayouts);
            this.actions = Collections.unmodifiableMap(actions);
            this.namedStreams = Collections.unmodifiableMap(new TreeMap<>(namedStreams));
            this.notificationActions = Collections.unmodifiableMap(new LinkedHashMap<>(notificationActions));
            this.mapLayer = mapLayer;
            this.fitFile = fitFile;
            this.permissions = permissions == null ? null
                    : Collections.unmodifiableSet(new HashSet<>(permissions));
            List<String> fieldPermissions = new ArrayList<>();
            List<String> published = new ArrayList<>();
            for (FieldSpec field : fields.values()) {
                fieldPermissions.add(field.authorizedInputs());
                if (field.shareable) published.add(field.id);
            }
            Collections.sort(published);
            sharedFields = Collections.unmodifiableList(published);
            Collections.sort(fieldPermissions);
            authorization = component.flattenToString() + "|" + id + "|" + installation
                    + (fieldPermissions.isEmpty() ? "" : "|" + String.join(";", fieldPermissions));
        }

        boolean declaresPermissions() {
            return permissions != null;
        }

        boolean requests(Permission permission) {
            return permissions == null || permissions.contains(permission);
        }

        String packageName() {
            return component.getPackageName();
        }

        String grantKey() {
            return authorization;
        }

        String namedFieldsGrantKey() {
            StringBuilder key = new StringBuilder(authorization);
            namedStreams.forEach((address, spec) -> {
                key.append('|').append(address);
                spec.members.forEach((name, unit) -> key.append(';').append(name).append('=').append(unit));
            });
            return key.toString();
        }
    }
}
