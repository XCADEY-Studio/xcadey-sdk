package com.xcadey.sdk.host;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.ComponentName;
import android.content.Context;

import com.xcadey.sdk.OperationResult.Status;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.File;
import java.util.Collections;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 27, manifest = Config.NONE)
public final class LauncherBackgroundTest {
    @Test
    public void persistsTheOwnerAndOnlyRemovesTheOwnersManagedFile() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        LauncherBackground background = new LauncherBackground(context);
        ExtensionCatalog.Entry owner = new ExtensionCatalog.Entry(
                new ComponentName("example.wallpaper", "Extension"), 10024,
                "wallpaper", "Wallpaper", "certificate", Collections.emptyMap());
        File image = File.createTempFile("extension-wallpaper-", ".jpg", context.getFilesDir());
        File personal = File.createTempFile("personal-background-", ".jpg", context.getFilesDir());
        assertEquals(Status.OK, background.apply(owner, image));
        LauncherBackground restored = new LauncherBackground(context);
        assertEquals(image.getAbsolutePath(), restored.path());
        assertEquals(owner.grantKey(), restored.identity());
        assertEquals(Status.INVALID_STATE, restored.clear("example.other"));
        assertTrue(image.exists());
        assertEquals(Status.OK, restored.clear(owner.packageName()));
        assertNull(restored.path());
        assertFalse(image.exists());
        assertTrue(personal.exists());
    }
}
