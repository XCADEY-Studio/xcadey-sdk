package com.xcadey.sdk.fieldtest;

import android.widget.Toast;
import com.xcadey.sdk.XcadeyExtension;

public final class FieldTestExtension extends XcadeyExtension {
    @Override protected String extensionId() {
        return "guangdong-field-test";
    }

    @Override protected void onBonusAction(String id) {
        FieldTestActions.Action action;
        switch (id) {
            case "install": action = FieldTestActions.Action.INSTALL; break;
            case "replace": action = FieldTestActions.Action.REPLACE; break;
            case "remove": action = FieldTestActions.Action.REMOVE; break;
            default: return;
        }
        FieldTestActions.run(this, action, null, null,
                result -> Toast.makeText(this, result, Toast.LENGTH_SHORT).show());
    }
}
