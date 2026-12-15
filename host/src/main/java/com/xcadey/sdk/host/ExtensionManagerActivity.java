package com.xcadey.sdk.host;

import android.app.Activity;
import android.content.Intent;
import android.os.BadParcelableException;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.xcadey.sdk.internal.Wire;

import java.util.ArrayList;
import java.util.List;

/** User-controlled enable and disable for extensions declaring the host protocol. */
public final class ExtensionManagerActivity extends Activity {
    private ExtensionRuntime runtime;
    private LinearLayout list;
    private String targetPackage;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        runtime = ExtensionRuntime.get(this);
        if (Wire.PERMISSION_SETTINGS_ACTION.equals(getIntent().getAction())) {
            Intent intent = getIntent();
            try {
                targetPackage = intent.getStringExtra(Wire.EXTENSION_PACKAGE_EXTRA);
            } catch (BadParcelableException malformed) {
                finish();
                return;
            }
            if (targetPackage == null || targetPackage.length() > 255) {
                finish();
                return;
            }
        }
        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(12 * getResources().getDisplayMetrics().density);
        list.setPadding(padding, padding, padding, padding);
        scroll.addView(list);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        list.removeAllViews();

        TextView title = new TextView(this);
        title.setText(R.string.xcadey_host_title);
        title.setTextSize(20);
        list.addView(title);

        List<ExtensionCatalog.Entry> entries = runtime.installed();
        if (targetPackage != null) entries.removeIf(entry -> !targetPackage.equals(entry.packageName()));
        if (entries.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.xcadey_host_empty);
            list.addView(empty);
            return;
        }
        for (ExtensionCatalog.Entry entry : entries) {
            TextView description = new TextView(this);
            description.setText(getString(R.string.xcadey_host_extension_identity,
                    entry.label, entry.packageName()));
            list.addView(description);

            boolean enabled = runtime.isEnabled(entry);
            Button action = new Button(this);
            action.setText(enabled
                    ? R.string.xcadey_host_disable
                    : entry.fields.isEmpty()
                            ? R.string.xcadey_host_enable
                            : R.string.xcadey_host_enable_fields);
            list.addView(action, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            action.setOnClickListener(ignored -> {
                if (enabled) {
                    runtime.revoke(entry.packageName());
                    render();
                    return;
                }
                action.setEnabled(false);
                runtime.requestEnable(entry, success -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (!success) {
                        Toast.makeText(this, R.string.xcadey_host_enable_failed, Toast.LENGTH_SHORT).show();
                    }
                    render();
                });
            });
            if (enabled) {
                if (!entry.declaresPermissions()) {
                    TextView legacy = new TextView(this);
                    legacy.setText(R.string.xcadey_host_legacy_permissions);
                    list.addView(legacy);
                }
                List<String> permissionIds = new ArrayList<>();
                boolean canAllowAll = false;
                for (ExtensionManagement.Permission permission : ExtensionManagement.Permission.values()) {
                    if (!permission.appliesTo(runtime, entry)) continue;
                    permissionIds.add(permission.name());
                    canAllowAll |= !permission.isGranted(runtime, entry);
                }
                ExtensionManagement management = new ExtensionManagement(this);
                if (entry.declaresPermissions() && canAllowAll) {
                    Button allowAll = new Button(this);
                    allowAll.setText(R.string.xcadey_host_allow_all);
                    allowAll.setOnClickListener(view -> {
                        if (!management.allowAll(entry.packageName(), entry.grantKey(), permissionIds)) {
                            Toast.makeText(this, R.string.xcadey_host_update_failed, Toast.LENGTH_SHORT).show();
                        }
                        render();
                    });
                    list.addView(allowAll);
                }
                for (ExtensionManagement.Permission permission : ExtensionManagement.Permission.values()) {
                    if (!permission.appliesTo(runtime, entry)) continue;
                    CheckBox grant = new CheckBox(this);
                    grant.setText(permission.label);
                    grant.setChecked(permission.isGranted(runtime, entry));
                    grant.setOnCheckedChangeListener((view, checked) -> {
                        management.setPermission(entry.packageName(), entry.grantKey(), permission.name(), checked);
                        render();
                    });
                    list.addView(grant);
                }
            }
        }
    }
}
