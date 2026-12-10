package com.xcadey.sdk.host;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;

import com.xcadey.sdk.ExtensionNotification.Style;
import com.xcadey.sdk.OperationResult.Status;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/** Stores click capabilities in the active system notification and revalidates them on use. */
final class ExtensionNotifications {
    private static final String CHANNEL = "xcadey_extension_notifications";
    private static final String SCHEME = "xcadey-notification";
    private static final String TOKEN = "xcadey.notification.token";
    private static final String OWNER = "xcadey.notification.owner";
    private static final String ACTION = "xcadey.notification.action";
    private static final String TARGET = "xcadey.notification.target";
    private static final String STYLE = "xcadey.notification.style";
    private static final String TAG_PREFIX = "extension:";
    private static final String BODY = "body";
    private static final String BUTTON = "button";
    private final Context context;
    private final Function<String, ExtensionCatalog.Entry> findOwner;
    private final Predicate<ExtensionCatalog.Entry> canNotify;
    private Runnable observer;

    ExtensionNotifications(Context context, Function<String, ExtensionCatalog.Entry> findOwner,
            Predicate<ExtensionCatalog.Entry> canNotify) {
        this.context = context;
        this.findOwner = findOwner;
        this.canNotify = canNotify;
    }

    Status post(ExtensionCatalog.Entry owner, Bundle payload, boolean styled) {
        String id = payload.getString("id");
        String title = payload.getString("title");
        String detail = payload.getString("detail");
        if (!validId(id) || title == null || title.trim().isEmpty() || title.length() > 100
                || (detail != null && detail.length() > 300)) return Status.INVALID_REQUEST;
        String header = styled ? payload.getString("header") : null;
        if (header != null && !validText(header, 64)) return Status.INVALID_REQUEST;
        Style style;
        try {
            style = styled ? Style.valueOf(payload.getString("style", "")) : Style.EVENT;
        } catch (IllegalArgumentException invalidStyle) {
            return Status.INVALID_REQUEST;
        }
        String action = styled ? payload.getString("actionId") : null;
        String button = styled ? payload.getString("actionLabel") : null;
        if ((action == null) != (button == null)) return Status.INVALID_REQUEST;
        ComponentName target = null;
        if (action != null) {
            if (!validText(button, 48) || !action.matches(ExtensionCatalog.ID_PATTERN)) return Status.INVALID_REQUEST;
            target = resolveAction(owner, action);
            if (target == null) return Status.INVALID_REQUEST;
        }

        NotificationManager manager = manager();
        if (!manager.areNotificationsEnabled()) return Status.DENIED;
        manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                context.getString(R.string.xcadey_host_notifications), NotificationManager.IMPORTANCE_LOW));
        if (manager.getNotificationChannel(CHANNEL).getImportance() == NotificationManager.IMPORTANCE_NONE) {
            return Status.DENIED;
        }
        String tag = tag(owner.packageName(), id);
        Notification previous = active(manager, tag);
        String token = UUID.randomUUID().toString();
        Bundle extras = new Bundle();
        extras.putString(TOKEN, token);
        extras.putString(OWNER, owner.grantKey());
        extras.putString(STYLE, style.name());
        if (target != null) {
            extras.putString(ACTION, action);
            extras.putString(TARGET, target.flattenToString());
        }
        Notification.Builder message = new Notification.Builder(context, CHANNEL)
                .setContentTitle(title)
                .setContentText(detail)
                .setSubText(header == null ? owner.label : header)
                .setAutoCancel(false)
                .setOnlyAlertOnce(true)
                .addExtras(extras);
        applyStyle(message, style);
        if (styled && detail != null && !detail.isEmpty()) {
            message.setStyle(new Notification.BigTextStyle().bigText(detail));
        }
        if (defaultDestination(owner.packageName()) != null) {
            message.setContentIntent(click(owner.packageName(), id, BODY, token));
        }
        if (target != null) {
            Notification.Action item = new Notification.Action.Builder(null, button,
                    click(owner.packageName(), id, BUTTON, token)).build();
            message.addAction(item);
        }
        manager.notify(tag, 0, message.build());
        invalidate(previous);
        changed();
        return Status.OK;
    }

    Status clear(String packageName, String id) {
        if (!validId(id)) return Status.INVALID_REQUEST;
        String tag = tag(packageName, id);
        NotificationManager manager = manager();
        invalidate(active(manager, tag));
        manager.cancel(tag, 0);
        changed();
        return Status.OK;
    }

    void clearAll(String packageName) {
        NotificationManager manager = manager();
        String prefix = tag(packageName, "");
        for (StatusBarNotification notification : manager.getActiveNotifications()) {
            if (notification.getTag() == null || !notification.getTag().startsWith(prefix)) continue;
            invalidate(notification.getNotification());
            manager.cancel(notification.getTag(), notification.getId());
        }
        changed();
    }

    void observe(Runnable observer) { this.observer = observer; }

    private void changed() {
        if (observer != null) observer.run();
    }

    List<Map<String, Object>> cards() {
        StatusBarNotification[] active = manager().getActiveNotifications();
        Arrays.sort(active, Comparator.comparingLong(StatusBarNotification::getPostTime).reversed());
        List<Map<String, Object>> cards = new ArrayList<>();
        for (StatusBarNotification item : active) {
            String tag = item.getTag();
            if (item.getId() != 0 || tag == null || !tag.startsWith(TAG_PREFIX)) continue;
            int separator = tag.indexOf(':', TAG_PREFIX.length());
            if (separator < 0) continue;
            String packageName = tag.substring(TAG_PREFIX.length(), separator);
            Notification notification = item.getNotification();
            Bundle extras = notification.extras;
            String token = extras == null ? null : extras.getString(TOKEN);
            if (token == null) continue;
            ExtensionCatalog.Entry owner = findOwner.apply(packageName);
            if (owner == null || !canNotify.test(owner) || !owner.grantKey().equals(extras.getString(OWNER))) continue;
            Map<String, Object> card = new LinkedHashMap<>();
            card.put("packageName", packageName);
            card.put("id", tag.substring(separator + 1));
            card.put("token", token);
            card.put("owner", owner.label);
            card.put("title", text(extras, Notification.EXTRA_TITLE));
            card.put("detail", text(extras, Notification.EXTRA_TEXT));
            String header = text(extras, Notification.EXTRA_SUB_TEXT);
            if (!owner.label.equals(header)) card.put("header", header);
            card.put("style", extras.getString(STYLE, Style.EVENT.name()));
            card.put("openBody", notification.contentIntent != null);
            if (notification.actions != null && notification.actions.length > 0) {
                card.put("actionLabel", notification.actions[0].title.toString());
            }
            cards.add(card);
        }
        return cards;
    }

    private static String text(Bundle extras, String key) {
        CharSequence value = extras.getCharSequence(key);
        return value == null ? "" : value.toString();
    }

    boolean openCard(Activity caller, String packageName, String id, String token, boolean button) {
        return open(caller, clickUri(packageName, id, button ? BUTTON : BODY, token));
    }

    boolean open(Activity caller, Uri data) {
        if (data == null || !SCHEME.equals(data.getScheme()) || !"open".equals(data.getAuthority())) return false;
        List<String> parts = data.getPathSegments();
        if (parts.size() != 4 || !validId(parts.get(1))) return false;
        String packageName = parts.get(0);
        String id = parts.get(1);
        String kind = parts.get(2);
        String token = parts.get(3);
        Notification notification = active(manager(), tag(packageName, id));
        if (notification == null || notification.extras == null || !token.equals(notification.extras.getString(TOKEN))) return false;
        ExtensionCatalog.Entry owner = findOwner.apply(packageName);
        if (owner == null || !canNotify.test(owner) || !owner.grantKey().equals(notification.extras.getString(OWNER))) return false;

        Intent launch;
        if (BODY.equals(kind)) {
            launch = defaultDestination(packageName);
        } else if (BUTTON.equals(kind)) {
            ComponentName target = resolveAction(owner, notification.extras.getString(ACTION));
            if (target == null || !target.flattenToString().equals(notification.extras.getString(TARGET))) return false;
            launch = new Intent().setComponent(target);
        } else {
            return false;
        }
        if (launch == null) return false;
        try {
            caller.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            clear(packageName, id);
            return true;
        } catch (android.content.ActivityNotFoundException | SecurityException noLongerAvailable) {
            return false;
        }
    }

    private ComponentName resolveAction(ExtensionCatalog.Entry owner, String action) {
        if (action == null) return null;
        ComponentName target = owner.notificationActions.get(action);
        if (target == null || !owner.packageName().equals(target.getPackageName())) return null;
        try {
            ActivityInfo info = context.getPackageManager().getActivityInfo(target, 0);
            return info.exported && info.enabled && info.applicationInfo.enabled && info.applicationInfo.uid == owner.uid
                    && owner.packageName().equals(info.packageName)
                    && (info.permission == null || context.checkSelfPermission(info.permission) == PackageManager.PERMISSION_GRANTED)
                    ? target : null;
        } catch (PackageManager.NameNotFoundException notInstalled) {
            return null;
        }
    }

    private Intent defaultDestination(String packageName) {
        return context.getPackageManager().getLaunchIntentForPackage(packageName);
    }

    private PendingIntent click(String packageName, String id, String kind, String token) {
        Intent intent = new Intent(context, ExtensionNotificationActionActivity.class)
                .setData(clickUri(packageName, id, kind, token));
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE);
    }

    private static Uri clickUri(String packageName, String id, String kind, String token) {
        return new Uri.Builder().scheme(SCHEME).authority("open")
                .appendPath(packageName).appendPath(id).appendPath(kind).appendPath(token).build();
    }

    static String tag(String packageName, String id) { return TAG_PREFIX + packageName + ":" + id; }

    private NotificationManager manager() { return context.getSystemService(NotificationManager.class); }

    private static Notification active(NotificationManager manager, String tag) {
        for (StatusBarNotification item : manager.getActiveNotifications()) {
            if (item.getId() == 0 && tag.equals(item.getTag())) return item.getNotification();
        }
        return null;
    }

    private static void invalidate(Notification previous) {
        if (previous == null) return;
        if (previous.contentIntent != null) previous.contentIntent.cancel();
        if (previous.actions == null) return;
        for (Notification.Action action : previous.actions) {
            if (action.actionIntent != null) action.actionIntent.cancel();
        }
    }

    private static boolean validId(String id) { return id != null && !id.isEmpty() && id.length() <= 64; }

    private static boolean validText(String text, int length) {
        return text != null && !text.trim().isEmpty() && text.length() <= length
                && text.chars().noneMatch(Character::isISOControl);
    }

    private static void applyStyle(Notification.Builder builder, Style style) {
        switch (style) {
            case ERROR:
                builder.setSmallIcon(android.R.drawable.stat_notify_error).setColor(0xffb3261e)
                        .setCategory(Notification.CATEGORY_ERROR);
                break;
            case UPDATE:
                builder.setSmallIcon(android.R.drawable.stat_sys_download_done).setColor(0xff1762a3)
                        .setCategory(Notification.CATEGORY_STATUS);
                break;
            case EDUCATION:
                builder.setSmallIcon(android.R.drawable.ic_menu_info_details).setColor(0xff32713b)
                        .setCategory(Notification.CATEGORY_RECOMMENDATION);
                break;
            case SETUP:
                builder.setSmallIcon(android.R.drawable.ic_menu_preferences).setColor(0xff694098)
                        .setCategory(Notification.CATEGORY_STATUS);
                break;
            case EVENT:
            default:
                builder.setSmallIcon(android.R.drawable.stat_notify_more).setCategory(Notification.CATEGORY_EVENT);
                break;
        }
    }
}
