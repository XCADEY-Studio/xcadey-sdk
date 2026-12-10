package com.xcadey.sdk.host;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.os.SystemClock;

import com.xcadey.sdk.OperationResult.Status;
import com.xcadey.sdk.internal.Wire;

import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/** Prefers active Wi-Fi, with an optional Connect phone transport. */
final class ExtensionHttp {
    private static final int MAX_HEADER_CHARS = 8192;
    private static final long TIMEOUT_MILLIS = 30_000;
    private static final Set<String> METHODS = new HashSet<>(
            Arrays.asList("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
    private static final Set<String> MANAGED_HEADERS = new HashSet<>(
            Arrays.asList("host", "content-length", "transfer-encoding", "connection", "proxy-authorization"));

    private static final ExecutorService WORKERS = Executors.newFixedThreadPool(4, runnable -> {
        Thread thread = new Thread(runnable, "xcadey-extension-http");
        thread.setDaemon(true);
        return thread;
    });

    private final Supplier<OkHttpClient> networkClient;
    private final Supplier<ExtensionHttpRelay> phone;

    ExtensionHttp(Context context, Supplier<ExtensionHttpRelay> phone) {
        ConnectivityManager connectivity = context.getSystemService(ConnectivityManager.class);
        networkClient = () -> wifiClient(connectivity);
        this.phone = phone;
    }

    ExtensionHttp(Supplier<OkHttpClient> networkClient) {
        this(networkClient, () -> null);
    }

    ExtensionHttp(Supplier<OkHttpClient> networkClient, Supplier<ExtensionHttpRelay> phone) {
        this.networkClient = networkClient;
        this.phone = phone;
    }

    private static OkHttpClient wifiClient(ConnectivityManager connectivity) {
        if (connectivity == null) return null;
        Network active = connectivity.getActiveNetwork();
        if (active == null) return null;
        NetworkCapabilities capabilities = connectivity.getNetworkCapabilities(active);
        if (capabilities == null || !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                || !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return null;
        return new OkHttpClient.Builder()
                .socketFactory(active.getSocketFactory())
                .dns(name -> Arrays.asList(active.getAllByName(name)))
                .followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(false)
                .build();
    }

    Runnable start(Bundle payload, BiConsumer<Status, Bundle> complete) {
        byte[] body = payload.getByteArray("body");
        if (body != null && body.length > Wire.MAX_HTTP_BYTES) {
            complete.accept(Status.TOO_LARGE, null);
            return () -> {};
        }
        Request request;
        try {
            request = request(payload, body);
        } catch (IllegalArgumentException invalid) {
            complete.accept(Status.INVALID_REQUEST, null);
            return () -> {};
        }
        if (request == null) {
            complete.accept(Status.INVALID_REQUEST, null);
            return () -> {};
        }
        long deadline = SystemClock.elapsedRealtime() + TIMEOUT_MILLIS;
        AtomicBoolean cancelled = new AtomicBoolean();
        AtomicReference<Call> current = new AtomicReference<>();
        AtomicReference<Runnable> cancelRelay = new AtomicReference<>();
        Future<?> work = WORKERS.submit(() -> {
            try {
                OkHttpClient client = networkClient.get();
                ExtensionHttpRelay relay = client == null ? readyRelay() : null;
                boolean wait = payload.getBoolean("waitForConnection");
                while (client == null && relay == null && wait && !cancelled.get()
                        && SystemClock.elapsedRealtime() < deadline) {
                    Thread.sleep(250);
                    client = networkClient.get();
                    if (client == null) relay = readyRelay();
                }
                if (cancelled.get()) return;
                long remaining = deadline - SystemClock.elapsedRealtime();
                if (relay != null && remaining > 0) {
                    Runnable abort = relay.start(payload, remaining, (status, value) -> {
                        if (!cancelled.get()) {
                            if (status == Status.OK && value != null) value.putString("httpTransport", "phone");
                            complete.accept(status, value);
                        }
                    });
                    cancelRelay.set(abort);
                    if (cancelled.get()) abort.run();
                    return;
                }
                if (client == null) {
                    complete.accept(wait && remaining <= 0 ? Status.TIMEOUT : Status.OFFLINE, null);
                    return;
                }
                if (remaining <= 0) {
                    complete.accept(Status.TIMEOUT, null);
                    return;
                }
                Call call = client.newCall(request);
                call.timeout().timeout(remaining, TimeUnit.MILLISECONDS);
                current.set(call);
                if (cancelled.get()) {
                    call.cancel();
                    return;
                }
                try (Response response = call.execute()) {
                    Bundle result = collect(response);
                    if (result != null) result.putString("httpTransport", "wifi");
                    if (!cancelled.get()) complete.accept(
                            result == null ? Status.TOO_LARGE : Status.OK, result);
                }
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
                if (!cancelled.get()) complete.accept(Status.CANCELLED, null);
            } catch (InterruptedIOException timedOut) {
                if (!cancelled.get()) complete.accept(Status.TIMEOUT, null);
            } catch (IOException | RuntimeException failed) {
                if (!cancelled.get()) complete.accept(Status.FAILED, null);
            }
        });
        return () -> {
            cancelled.set(true);
            Call call = current.get();
            if (call != null) call.cancel();
            Runnable abort = cancelRelay.get();
            if (abort != null) abort.run();
            work.cancel(true);
        };
    }

    private ExtensionHttpRelay readyRelay() {
        ExtensionHttpRelay relay = phone.get();
        return relay != null && relay.isReady() ? relay : null;
    }

    private static Request request(Bundle payload, byte[] body) {
        String method = payload.getString("method");
        String url = payload.getString("url");
        if (method == null || !METHODS.contains(method) || url == null || url.length() > 2048) return null;
        HttpUrl parsed = HttpUrl.parse(url);
        if (parsed == null || !parsed.username().isEmpty() || !parsed.password().isEmpty()) return null;
        if (body != null && ("GET".equals(method) || "HEAD".equals(method))) return null;
        RequestBody data = body == null
                ? (("POST".equals(method) || "PUT".equals(method) || "PATCH".equals(method))
                        ? RequestBody.create(new byte[0], null) : null)
                : RequestBody.create(body, null);
        Request.Builder builder = new Request.Builder().url(parsed).method(method, data);
        Bundle headers = payload.getBundle("headers");
        if (headers != null) {
            int size = 0;
            for (String name : headers.keySet()) {
                String value = headers.getString(name);
                if (value == null || MANAGED_HEADERS.contains(name.toLowerCase(Locale.ROOT))) return null;
                size += name.length() + value.length();
                if (size > MAX_HEADER_CHARS) return null;
                builder.header(name, value);
            }
        }
        return builder.build();
    }

    private static Bundle collect(Response response) throws IOException {
        Bundle headers = new Bundle();
        int size = 0;
        for (String name : response.headers().names()) {
            String value = String.join(", ", response.headers().values(name));
            size += name.length() + value.length();
            if (size > MAX_HEADER_CHARS) return null;
            headers.putString(name, value);
        }
        ResponseBody body = response.body();
        ByteArrayOutputStream content = new ByteArrayOutputStream();
        if (body != null) {
            if (body.contentLength() > Wire.MAX_HTTP_BYTES) return null;
            try (InputStream bytes = body.byteStream()) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = bytes.read(buffer)) != -1) {
                    if (content.size() + count > Wire.MAX_HTTP_BYTES) return null;
                    content.write(buffer, 0, count);
                }
            }
        }
        Bundle result = new Bundle();
        result.putInt("httpStatusCode", response.code());
        result.putBundle("headers", headers);
        result.putByteArray("body", content.toByteArray());
        return result;
    }
}
