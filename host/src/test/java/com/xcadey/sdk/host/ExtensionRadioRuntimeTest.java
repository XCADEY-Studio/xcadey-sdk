package com.xcadey.sdk.host;

import static org.junit.Assert.assertEquals;

import android.content.ComponentName;
import android.os.Binder;
import android.os.Bundle;

import com.xcadey.sdk.OperationResult.Status;
import com.xcadey.sdk.internal.IOperationResult;
import com.xcadey.sdk.internal.Wire;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 27, manifest = Config.NONE)
public final class ExtensionRadioRuntimeTest {
    private final ExtensionCatalog.Entry owner = new ExtensionCatalog.Entry(
            new ComponentName("com.example.radio", "Extension"), 10024, "radio",
            "Example", "certificate", Collections.emptyMap());
    private final ExtensionRadioRuntime runtime = new ExtensionRadioRuntime();
    private final List<Boolean> changes = new ArrayList<>();
    private Consumer<Status> finish;
    private final ExtensionRadioPlatform platform = (radio, requested, done) -> {
        changes.add(requested);
        finish = done;
    };

    @Test public void sharedRadioUsesOnePlatformRequestAndReleasesAfterLastSession() {
        runtime.attach(platform);
        Binder first = new Binder();
        Binder second = new Binder();
        Result a = new Result();
        Result b = new Result();
        runtime.change(owner, first, Wire.RADIO_ANT, "same-id", true, a);
        runtime.change(owner, second, Wire.RADIO_ANT, "same-id", true, b);
        assertEquals(Collections.singletonList(true), changes);
        finish.accept(Status.OK);
        assertEquals(Status.OK.wireValue(), a.status);
        assertEquals(Status.OK.wireValue(), b.status);
        runtime.endSession(first);
        assertEquals(Collections.singletonList(true), changes);
        Result released = new Result();
        runtime.change(owner, second, Wire.RADIO_ANT, "same-id", false, released);
        assertEquals(Arrays.asList(true, false), changes);
        assertEquals(-1, released.status);
        finish.accept(Status.OK);
        assertEquals(Status.OK.wireValue(), released.status);
    }

    @Test public void revocationDuringActivationCancelsTheRequestAndReleasesLateSuccess() {
        runtime.attach(platform);
        Result acquired = new Result();
        runtime.change(owner, new Binder(), Wire.RADIO_BLUETOOTH, "revoked", true, acquired);
        runtime.revoke(owner.packageName());
        assertEquals(Status.DENIED.wireValue(), acquired.status);
        finish.accept(Status.OK);
        assertEquals(Arrays.asList(true, false), changes);
        finish.accept(Status.OK);
        assertEquals(Status.DENIED.wireValue(), acquired.status);
    }

    private static final class Result extends IOperationResult.Stub {
        int status = -1;
        @Override public void onComplete(int status, Bundle values) { this.status = status; }
    }
}
