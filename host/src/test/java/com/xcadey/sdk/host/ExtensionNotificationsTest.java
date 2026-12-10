package com.xcadey.sdk.host;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Bundle;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 27, manifest = Config.NONE)
public final class ExtensionNotificationsTest {
    private static final String CHANNEL = "test-channel";
    private static final String ID = "same";

    @Test public void staleAndRevokedActionsCannotLaunchAndOtherOwnersSurvive() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        Context context = activity.getApplicationContext();
        ExtensionCatalog.Entry alpha = owner(context, "example.alpha", 10010);
        ExtensionCatalog.Entry beta = owner(context, "example.beta", 10011);
        Map<String, ExtensionCatalog.Entry> owners = Map.of(alpha.packageName(), alpha, beta.packageName(), beta);
        AtomicBoolean allowAlpha = new AtomicBoolean(true);
        ExtensionNotifications notices = new ExtensionNotifications(context, owners::get,
                owner -> owner == beta || allowAlpha.get());
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Test", NotificationManager.IMPORTANCE_LOW));

        seed(context, manager, alpha, "current-alpha");
        PendingIntent other = seed(context, manager, beta, "current-beta");
        assertEquals(2, notices.cards().size());
        assertFalse(notices.openCard(activity, alpha.packageName(), ID, "replaced-alpha", true));
        assertNull(shadowOf(activity).getNextStartedActivity());

        allowAlpha.set(false);
        assertEquals(1, notices.cards().size());
        assertFalse(notices.openCard(activity, alpha.packageName(), ID, "current-alpha", true));
        assertNull(shadowOf(activity).getNextStartedActivity());
        notices.clearAll(alpha.packageName());
        assertEquals(1, manager.getActiveNotifications().length);
        assertEquals(ExtensionNotifications.tag(beta.packageName(), ID), manager.getActiveNotifications()[0].getTag());
        assertTrue(!shadowOf(other).isCanceled());

        notices.open(activity, click(beta, "current-beta"));
        assertEquals(beta.notificationActions.get("details"), shadowOf(activity).getNextStartedActivity().getComponent());
        assertEquals(0, manager.getActiveNotifications().length);
        assertTrue(shadowOf(other).isCanceled());
    }

    private static Uri click(ExtensionCatalog.Entry owner, String token) {
        return new Uri.Builder().scheme("xcadey-notification").authority("open")
                .appendPath(owner.packageName()).appendPath(ID).appendPath("button").appendPath(token).build();
    }

    private static PendingIntent seed(Context context, NotificationManager manager,
            ExtensionCatalog.Entry owner, String token) {
        PendingIntent click = PendingIntent.getActivity(context, 0,
                new Intent(context, ExtensionNotificationActionActivity.class).setData(click(owner, token)),
                PendingIntent.FLAG_IMMUTABLE);
        Bundle extras = new Bundle();
        extras.putString("xcadey.notification.token", token);
        extras.putString("xcadey.notification.owner", owner.grantKey());
        extras.putString("xcadey.notification.action", "details");
        extras.putString("xcadey.notification.target", owner.notificationActions.get("details").flattenToString());
        Notification notice = new Notification.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_notify_more).addExtras(extras)
                .addAction(new Notification.Action.Builder(null, "Details", click).build()).build();
        manager.notify(ExtensionNotifications.tag(owner.packageName(), ID), 0, notice);
        return click;
    }

    private static ExtensionCatalog.Entry owner(Context context, String pkg, int uid) {
        ApplicationInfo app = new ApplicationInfo();
        app.packageName = pkg;
        app.enabled = true;
        app.uid = uid;
        ActivityInfo details = new ActivityInfo();
        details.name = pkg + ".Details";
        details.packageName = pkg;
        details.exported = true;
        details.enabled = true;
        details.applicationInfo = app;
        PackageInfo installed = new PackageInfo();
        installed.packageName = pkg;
        installed.applicationInfo = app;
        installed.activities = new ActivityInfo[] { details };
        shadowOf(context.getPackageManager()).installPackage(installed);
        return new ExtensionCatalog.Entry(new ComponentName(pkg, pkg + ".Extension"), uid,
                "demo", pkg, "install", Map.of(), Map.of(), Map.of(),
                Map.of("details", new ComponentName(pkg, details.name)));
    }
}
