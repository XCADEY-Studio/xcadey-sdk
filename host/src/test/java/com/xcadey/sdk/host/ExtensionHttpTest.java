package com.xcadey.sdk.host;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.os.Bundle;

import com.xcadey.sdk.OperationResult.Status;
import com.xcadey.sdk.internal.Wire;

import okhttp3.OkHttpClient;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 27, manifest = Config.NONE)
public final class ExtensionHttpTest {
    @Test
    public void returnsStatusHeadersAndBytesAndRejectsOversizeBody() throws Exception {
        byte[] response = "xcadey fixture".getBytes(StandardCharsets.UTF_8);
        try (ServerSocket server = new ServerSocket(0, 2, InetAddress.getByName("127.0.0.1"))) {
            Thread responder = new Thread(() -> {
                try {
                    respond(server, 201, response);
                    respond(server, 200, new byte[Wire.MAX_HTTP_BYTES + 1]);
                } catch (java.io.IOException failed) {
                    // The assertions below report connection or response errors.
                }
            });
            responder.setDaemon(true);
            responder.start();
            String root = "http://127.0.0.1:" + server.getLocalPort();
            ExtensionHttp http = new ExtensionHttp(OkHttpClient::new);
            Outcome result = request(http, params(root + "/test"));
            assertEquals(Status.OK, result.status);
            assertEquals(201, result.payload.getInt("httpStatusCode"));
            assertEquals("fixture", result.payload.getBundle("headers").getString("x-test"));
            assertArrayEquals(response, result.payload.getByteArray("body"));

            Outcome oversized = request(http, params(root + "/large"));
            assertEquals(Status.TOO_LARGE, oversized.status);
            assertNull(oversized.payload);
        }
    }

    private static void respond(ServerSocket server, int status, byte[] response)
            throws java.io.IOException {
        try (Socket socket = server.accept()) {
            socket.setSoTimeout(5000);
            BufferedReader input = new BufferedReader(new InputStreamReader(
                    socket.getInputStream(), StandardCharsets.US_ASCII));
            String line;
            while ((line = input.readLine()) != null && !line.isEmpty()) {}
            socket.getOutputStream().write(("HTTP/1.1 " + status + " Test\r\n"
                    + "x-test: fixture\r\nConnection: close\r\nContent-Length: "
                    + response.length + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            socket.getOutputStream().write(response);
        }
    }

    @Test
    public void reportsOfflineAndRejectsNonHttpAndOversizeUploads() throws Exception {
        ExtensionHttp http = new ExtensionHttp(() -> null);
        assertEquals(Status.OFFLINE, request(http, params("https://example.invalid")).status);
        assertEquals(Status.INVALID_REQUEST, request(http, params("file:///etc/hosts")).status);
        Bundle payload = params("https://example.invalid");
        payload.putString("method", "POST");
        payload.putByteArray("body", new byte[Wire.MAX_HTTP_BYTES + 1]);
        assertEquals(Status.TOO_LARGE, request(http, payload).status);
    }

    private static Bundle params(String url) {
        Bundle payload = new Bundle();
        payload.putString("url", url);
        payload.putString("method", "GET");
        return payload;
    }

    private static Outcome request(ExtensionHttp http, Bundle params) throws Exception {
        Outcome result = new Outcome();
        CountDownLatch complete = new CountDownLatch(1);
        http.start(params, (status, payload) -> {
            result.status = status;
            result.payload = payload;
            complete.countDown();
        });
        assertTrue(complete.await(10, TimeUnit.SECONDS));
        return result;
    }

    private static final class Outcome {
        Status status;
        Bundle payload;
    }
}
