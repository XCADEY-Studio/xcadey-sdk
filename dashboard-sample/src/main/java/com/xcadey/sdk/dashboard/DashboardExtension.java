package com.xcadey.sdk.dashboard;

import com.xcadey.sdk.XcadeyExtension;

/** The host reads layout geometry from metadata. The sample service requests no ride data. */
public final class DashboardExtension extends XcadeyExtension {
    @Override protected String extensionId() {
        return "ride-dashboard";
    }
}
