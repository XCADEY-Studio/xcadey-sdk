package com.xcadey.sdk.host;

import android.content.Intent;
import android.os.Bundle;
import android.os.Looper;
import android.os.RemoteException;

import com.xcadey.sdk.FitField;
import com.xcadey.sdk.FitRideWriter;
import com.xcadey.sdk.OperationResult.Status;
import com.xcadey.sdk.XcadeyExtension;
import com.xcadey.sdk.internal.IFitWriterSink;
import com.xcadey.sdk.internal.IOperationResult;
import com.xcadey.sdk.internal.IXcadeyExtension;
import com.xcadey.sdk.internal.Wire;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 27, manifest = Config.NONE)
public final class ExtensionFitWriterTest {
    private static final List<FitField.Value> VALUES = Collections.singletonList(
            new FitField(1, FitField.Type.UINT8, "sample", "").value(42));

    @Test public void closesEachSessionOnceAndRejectsWritesFromItsOldWriter() throws Exception {
        TestExtension extension = Robolectric.buildService(TestExtension.class).create().get();
        IXcadeyExtension binder = IXcadeyExtension.Stub.asInterface(
                extension.onBind(new Intent(Wire.EXTENSION_ACTION)));
        CountingSink first = new CountingSink(true);
        binder.startFitWriter(first);
        binder.startFitWriter(first);
        shadowOf(Looper.getMainLooper()).idle();
        FitRideWriter old = extension.writer;
        List<Status> statuses = new ArrayList<>();
        old.writeRecord(VALUES, result -> statuses.add(result.status()));
        old.writeSession(VALUES, result -> statuses.add(result.status()));
        old.writeEvent(VALUES, result -> statuses.add(result.status()));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(List.of(Wire.WRITE_FIT_RECORD, Wire.WRITE_FIT_SESSION, Wire.WRITE_FIT_EVENT), first.writes);
        assertEquals(List.of(Status.OK, Status.OK, Status.OK), statuses);
        assertEquals(1, extension.starts);

        binder.stopFitWriter(first);
        binder.stopFitWriter(first);
        CountingSink second = new CountingSink(true);
        binder.startFitWriter(second);
        shadowOf(Looper.getMainLooper()).idle();
        old.writeEvent(VALUES, result -> statuses.add(result.status()));
        assertEquals(Status.CANCELLED, statuses.get(3));
        assertEquals(3, first.writes.size());
        assertEquals(0, second.writes.size());
        assertEquals(1, extension.cleanups);
        extension.onDestroy();
        assertEquals(2, extension.cleanups);
    }

    @Test public void cancelsOutstandingWritesAndIgnoresLateReplies() throws Exception {
        TestExtension extension = Robolectric.buildService(TestExtension.class).create().get();
        IXcadeyExtension binder = IXcadeyExtension.Stub.asInterface(
                extension.onBind(new Intent(Wire.EXTENSION_ACTION)));
        CountingSink sink = new CountingSink(false);
        binder.startFitWriter(sink);
        shadowOf(Looper.getMainLooper()).idle();
        List<Status> statuses = new ArrayList<>();
        extension.writer.writeRecord(VALUES, result -> statuses.add(result.status()));
        binder.stopFitWriter(sink);
        shadowOf(Looper.getMainLooper()).idle();
        sink.last.onComplete(Status.OK.wireValue(), Bundle.EMPTY);
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(List.of(Status.CANCELLED), statuses);
        assertEquals(1, extension.cleanups);
    }

    @Test public void extendedIntegerTypesUseTheHostVersionOfTheActiveWriter() throws Exception {
        TestExtension extension = Robolectric.buildService(TestExtension.class).create().get();
        IXcadeyExtension binder = IXcadeyExtension.Stub.asInterface(
                extension.onBind(new Intent(Wire.EXTENSION_ACTION)));
        FitField mode = new FitField(2, FitField.Type.ENUM, "mode", "");
        FitField id8 = new FitField(3, FitField.Type.UINT8Z, "id8", "");
        FitField id16 = new FitField(4, FitField.Type.UINT16Z, "id16", "");
        FitField id32 = new FitField(5, FitField.Type.UINT32Z, "id32", "");
        assertThrows(IllegalArgumentException.class, () -> mode.value(255));
        assertThrows(IllegalArgumentException.class, () -> id8.value(0));
        assertThrows(IllegalArgumentException.class, () -> id16.value(65536));
        assertThrows(IllegalArgumentException.class, () -> id32.value(1.5));
        List<FitField.Value> values = List.of(mode.value(0), id8.value(255), id16.value(65535),
                id32.value(4294967295d));

        CountingSink old = new CountingSink(true);
        binder.startFitWriter(old);
        shadowOf(Looper.getMainLooper()).idle();
        List<Status> statuses = new ArrayList<>();
        extension.writer.writeSession(values, result -> statuses.add(result.status()));
        extension.writer.writeSession(VALUES, result -> statuses.add(result.status()));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(List.of(Status.UNAVAILABLE, Status.OK), statuses);
        assertEquals(List.of(Wire.WRITE_FIT_SESSION), old.writes);
        binder.stopFitWriter(old);

        CountingSink current = new CountingSink(true);
        binder.startFitWriterWithProtocol(current, Wire.PROTOCOL_MINOR);
        shadowOf(Looper.getMainLooper()).idle();
        extension.writer.writeSession(values, result -> statuses.add(result.status()));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(List.of(Status.UNAVAILABLE, Status.OK, Status.OK), statuses);
        assertEquals(List.of(Wire.WRITE_FIT_SESSION), current.writes);
        extension.onDestroy();
    }

    public static final class TestExtension extends XcadeyExtension {
        FitRideWriter writer;
        int starts;
        int cleanups;

        @Override protected String extensionId() { return "fit-test"; }

        @Override protected Runnable startFit(FitRideWriter writer) {
            this.writer = writer;
            starts++;
            return () -> cleanups++;
        }
    }

    private static final class CountingSink extends IFitWriterSink.Stub {
        final List<Integer> writes = new ArrayList<>();
        final boolean reply;
        IOperationResult last;

        CountingSink(boolean reply) { this.reply = reply; }

        @Override public void write(int operation, Bundle payload, IOperationResult result) throws RemoteException {
            writes.add(operation);
            last = result;
            if (reply) result.onComplete(Status.OK.wireValue(), Bundle.EMPTY);
        }
    }
}
