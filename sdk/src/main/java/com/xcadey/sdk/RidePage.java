package com.xcadey.sdk;

import android.os.Bundle;

import org.json.JSONException;
import org.json.JSONObject;

/** Visible page in the active profile. The page ID comes from the riding layout. */
public final class RidePage {
    private final Bundle values;

    RidePage(Bundle values) {
        this.values = values;
    }

    public String id() { return values.getString("id", ""); }
    public String profileName() { return values.getString("profileName", ""); }
    public String cyclingType() { return values.getString("cyclingType", ""); }
    public int index() { return values.getInt("index"); }
    public int count() { return values.getInt("count"); }

    /** Layout and ordered field slots, or null on older hosts and dedicated training or climb pages. */
    public ActiveRideProfile.Page layoutDetails() {
        String details = values.getString("layoutDetails");
        if (details == null) return null;
        try {
            return new ActiveRideProfile.Page(new JSONObject(details));
        } catch (JSONException invalidLayout) {
            return null;
        }
    }
}
