package com.xcadey.sdk.fieldtest;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;

import com.xcadey.sdk.OperationResult;
import com.xcadey.sdk.RideState;
import com.xcadey.sdk.XcadeySystem;
import com.xcadey.sdk.internal.Wire;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

final class FieldTestActions {
    static final String OVERLAY_ID = "guangdong-field-test";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Executor FILES = Executors.newSingleThreadExecutor();
    private static boolean busy;

    enum Action {
        INSTALL("安装 A"), REPLACE("替换为 B"), REMOVE("移除"), LIST("查询"), IMPORT("GPX 导入");

        final String label;

        Action(String label) {
            this.label = label;
        }
    }

    private FieldTestActions() {}

    static void run(Context context, Action action, String course, Uri uri, Consumer<String> onResult) {
        if (busy) {
            onResult.accept("上一项操作尚未结束");
            return;
        }
        busy = true;
        Context app = context.getApplicationContext();
        FILES.execute(() -> {
            File first = null;
            File second = null;
            try {
                if (action == Action.INSTALL || action == Action.REPLACE) {
                    first = stage(app, "offline-overlay/guangdong-field-test.map", null,
                            Wire.MAX_MAP_OVERLAY_FILE_BYTES);
                    String theme = action == Action.INSTALL ? "cyan.xml" : "magenta.xml";
                    second = stage(app, "offline-overlay/" + theme, null, Wire.MAX_MAP_THEME_BYTES);
                } else if (action == Action.IMPORT) {
                    first = stage(app, course, uri, Wire.MAX_COURSE_BYTES);
                }
                File input = first;
                File theme = second;
                MAIN.post(() -> new Request(app, action, input, theme, onResult).start());
            } catch (Exception failure) {
                delete(first);
                delete(second);
                MAIN.post(() -> {
                    busy = false;
                    onResult.accept("无法读取测试文件：" + failure.getMessage());
                });
            }
        });
    }

    private static File stage(Context context, String asset, Uri uri, long limit) throws IOException {
        File copy = File.createTempFile("field-test-", ".qa", context.getCacheDir());
        boolean complete = false;
        try (InputStream input = uri == null ? context.getAssets().open(asset)
                : context.getContentResolver().openInputStream(uri);
             FileOutputStream output = new FileOutputStream(copy)) {
            if (input == null) throw new IOException("文件不可用");
            byte[] buffer = new byte[8192];
            long size = 0;
            for (int read; (read = input.read(buffer)) != -1; ) {
                size += read;
                if (size > limit) throw new IOException("文件超过大小上限");
                output.write(buffer, 0, read);
            }
            complete = true;
            return copy;
        } finally {
            if (!complete) delete(copy);
        }
    }

    private static void delete(File file) {
        if (file != null) file.delete();
    }

    private static final class Request implements XcadeySystem.Listener {
        private final XcadeySystem sdk;
        private final Action action;
        private final File file;
        private final File theme;
        private final Consumer<String> result;
        private final Runnable timeout = () -> finish("等待码表响应超时");
        private XcadeySystem.Operation operation;
        private boolean sent;
        private boolean ended;

        Request(Context context, Action action, File file, File theme, Consumer<String> result) {
            sdk = new XcadeySystem(context);
            this.action = action;
            this.file = file;
            this.theme = theme;
            this.result = result;
        }

        void start() {
            MAIN.postDelayed(timeout, 8000);
            sdk.connect(this);
        }

        @Override public void onStatus(XcadeySystem.Status status) {
            if (ended) return;
            if (status == XcadeySystem.Status.READY && !sent) {
                sent = true;
                MAIN.removeCallbacks(timeout);
                MAIN.postDelayed(timeout, action == Action.IMPORT ? 125_000 : 36_000);
                try {
                    dispatch();
                } catch (IOException failure) {
                    finish("无法打开路测文件");
                }
            } else if (status != XcadeySystem.Status.CONNECTING && status != XcadeySystem.Status.READY) {
                finish(status == XcadeySystem.Status.NOT_ENABLED
                        ? "请先在码表「扩展 → 骑行扩展」启用广东路测工具"
                        : "码表连接：" + status);
            }
        }

        private void dispatch() throws IOException {
            switch (action) {
                case INSTALL:
                case REPLACE:
                    try (ParcelFileDescriptor map = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
                         ParcelFileDescriptor style = ParcelFileDescriptor.open(theme, ParcelFileDescriptor.MODE_READ_ONLY)) {
                        operation = sdk.setMapOverlayFile(OVERLAY_ID,
                                action == Action.INSTALL ? "广东路测 A · 青色" : "广东路测 B · 紫色",
                                map, style, this::receive);
                    }
                    break;
                case REMOVE:
                    operation = sdk.removeMapOverlayFile(OVERLAY_ID, this::receive);
                    break;
                case LIST:
                    operation = sdk.listMapOverlayFiles(this::receive);
                    break;
                case IMPORT:
                    try (ParcelFileDescriptor gpx = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)) {
                        operation = sdk.importCourse(null, gpx, this::receive);
                    }
                    break;
            }
        }

        private void receive(OperationResult outcome) {
            if (outcome.status() != OperationResult.Status.OK) {
                String detail;
                switch (outcome.status()) {
                    case DENIED:
                        detail = "未授权，请检查对应的离线图层和 GPX 权限";
                        break;
                    case CANCELLED:
                        detail = "已取消";
                        break;
                    case INVALID_STATE:
                        detail = "当前状态不支持此操作，GPX 需在骑行前导入";
                        break;
                    default:
                        detail = outcome.status().name();
                        break;
                }
                finish(action.label + "：" + detail);
                return;
            }
            if (action == Action.LIST) {
                finish(outcome.mapOverlayFiles().isEmpty()
                        ? "没有安装路测图层"
                        : "已安装：" + outcome.mapOverlayFiles().get(0).label());
            } else {
                finish(action.label + "成功");
            }
        }

        private void finish(String message) {
            if (ended) return;
            ended = true;
            MAIN.removeCallbacks(timeout);
            if (operation != null) operation.cancel();
            sdk.disconnect();
            delete(file);
            delete(theme);
            busy = false;
            result.accept(message);
        }

        @Override public void onRideState(RideState state) {}
    }
}
