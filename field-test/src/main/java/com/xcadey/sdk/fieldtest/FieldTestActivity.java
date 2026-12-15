package com.xcadey.sdk.fieldtest;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class FieldTestActivity extends Activity {
    private static final int PICK_GPX = 101;
    private static final int READ_GPX = 102;
    private TextView status;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScrollView scroller = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(12), dp(16), dp(18));
        scroller.addView(content);
        setContentView(scroller);

        TextView title = new TextView(this);
        title.setText("广东路测工具");
        title.setTextSize(24);
        content.addView(title);

        status = new TextView(this);
        status.setTextSize(16);
        status.setGravity(Gravity.CENTER_VERTICAL);
        status.setMinHeight(dp(50));
        status.setText("图层覆盖深圳南山科技园和广州越秀");
        content.addView(status);

        add(content, "安装青色图层 A", () -> run(FieldTestActions.Action.INSTALL, null, null));
        add(content, "替换为紫色图层 B", () -> run(FieldTestActions.Action.REPLACE, null, null));
        add(content, "移除路测图层", () -> run(FieldTestActions.Action.REMOVE, null, null));
        add(content, "查询已安装图层", () -> run(FieldTestActions.Action.LIST, null, null));
        add(content, "导入本机 GPX", this::pickGpx);
        add(content, "导入深圳示例 GPX", () -> run(FieldTestActions.Action.IMPORT, "shenzhen.gpx", null));
        add(content, "导入广州示例 GPX", () -> run(FieldTestActions.Action.IMPORT, "guangzhou.gpx", null));

        TextView note = new TextView(this);
        note.setTextSize(14);
        note.setText("示例 GPX 和网格仅用于验收。实际骑行请选择熟悉的路线。");
        content.addView(note);
    }

    private void add(LinearLayout parent, String label, Runnable pressed) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(label);
        button.setMinHeight(dp(48));
        button.setOnClickListener(view -> pressed.run());
        parent.addView(button, new LinearLayout.LayoutParams(-1, -2));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void pickGpx() {
        Intent document = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*");
        try {
            startActivityForResult(document, PICK_GPX);
        } catch (ActivityNotFoundException unavailable) {
            showDeviceGpx();
        }
    }

    private void showDeviceGpx() {
        if (Build.VERSION.SDK_INT >= 33) {
            status.setText("本机没有文件选择器，可使用内置 GPX");
            return;
        }
        if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.READ_EXTERNAL_STORAGE}, READ_GPX);
            return;
        }
        File root = Environment.getExternalStorageDirectory();
        List<File> files = new ArrayList<>();
        for (String directory : new String[] {Environment.DIRECTORY_DOWNLOADS, "Routes"}) {
            File[] docs = new File(root, directory).listFiles(file ->
                    file.isFile() && file.getName().toLowerCase(Locale.ROOT).endsWith(".gpx"));
            if (docs == null) continue;
            for (File file : docs) files.add(file);
        }
        files.sort(Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        if (files.isEmpty()) {
            status.setText("Download 和 Routes 中没有 GPX，可先试用内置样例");
            return;
        }
        String[] labels = files.stream().map(file ->
                file.getParentFile().getName() + "/" + file.getName()).toArray(String[]::new);
        new AlertDialog.Builder(this)
                .setTitle("选择本机 GPX")
                .setItems(labels, (dialog, index) -> run(FieldTestActions.Action.IMPORT, null, Uri.fromFile(files.get(index))))
                .setNegativeButton("取消", null)
                .show();
    }

    @Override public void onRequestPermissionsResult(int request, String[] names, int[] results) {
        super.onRequestPermissionsResult(request, names, results);
        if (request != READ_GPX) return;
        if (results.length == 1 && results[0] == PackageManager.PERMISSION_GRANTED) {
            showDeviceGpx();
        } else {
            status.setText("未允许读取本机文件，仍可导入内置 GPX");
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == PICK_GPX && result == RESULT_OK && data != null && data.getData() != null) {
            run(FieldTestActions.Action.IMPORT, null, data.getData());
        }
    }

    private void run(FieldTestActions.Action action, String asset, Uri uri) {
        status.setText("正在" + action.label + "…");
        if (action == FieldTestActions.Action.IMPORT) {
            // The rider tapped from this Activity. Bring the host forward for the confirmation.
            Intent host = new Intent(Intent.ACTION_MAIN)
                    .setClassName("com.xcadey.bike_computer", "com.xcadey.bike_computer.MainActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            try {
                startActivity(host);
            } catch (ActivityNotFoundException unavailable) {
                status.setText("找不到码表应用");
                return;
            }
        }
        FieldTestActions.run(this, action, asset, uri, message -> {
            if (!isDestroyed()) status.setText(message);
            if (action == FieldTestActions.Action.IMPORT) {
                Toast.makeText(getApplicationContext(), message, Toast.LENGTH_SHORT).show();
            }
        });
    }
}
