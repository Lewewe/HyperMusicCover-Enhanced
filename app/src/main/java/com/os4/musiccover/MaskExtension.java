// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;

import com.os4.musiccover.maskapi.MaskEngine;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;

import dalvik.system.DexClassLoader;

/** Loads the optional HyperMask extension APK into this process, as AliveExtension does HyperStanza. */
public final class MaskExtension {
    private static final String PACKAGE = "com.yzc26623.HyperMask";
    private static final String ENGINE_CLASS = "com.yzc26623.HyperMask.CardStack";

    private static MaskEngine sEngine;
    private static String sKey;
    private static MaskEngine sConfigured;
    private static String sCfg;

    private MaskExtension() {
    }

    /** {@link #load}, with the user's values handed to it; for the process that draws. */
    static synchronized MaskEngine engine(Context context) {
        MaskEngine engine = load(context);
        String cfg = Main.sMaskCfg;
        if (engine != null && (engine != sConfigured || !cfg.equals(sCfg))) {
            sConfigured = engine;
            sCfg = cfg;
            try {
                engine.configure(values(cfg));
            } catch (Throwable t) {
                Xp.w("HyperMask refused its settings: " + t);
            }
        }
        return engine;
    }

    /** The stored settings as the bundle the schema's keys are read from. */
    public static Bundle values(String json) {
        Bundle out = new Bundle();
        try {
            JSONObject o = new JSONObject(json);
            for (java.util.Iterator<String> it = o.keys(); it.hasNext(); ) {
                String key = it.next();
                Object v = o.get(key);
                if (v instanceof Boolean) out.putBoolean(key, (Boolean) v);
                else if (v instanceof Number) out.putInt(key, ((Number) v).intValue());
                else if (v instanceof String) out.putString(key, (String) v);
                else if (v instanceof JSONArray) {
                    ArrayList<String> list = new ArrayList<>();
                    for (int n = 0; n < ((JSONArray) v).length(); n++) list.add(((JSONArray) v).getString(n));
                    out.putStringArrayList(key, list);
                }
            }
        } catch (JSONException e) {
            // Nothing stored that can be read: the extension's own defaults stand.
        }
        return out;
    }

    /** Null when it is not installed, not signed like this app, or fails to load. */
    public static synchronized MaskEngine load(Context context) {
        try {
            PackageManager pm = context.getPackageManager();
            PackageInfo info = pm.getPackageInfo(PACKAGE, 0);
            String key = info.applicationInfo.sourceDir + ":" + info.lastUpdateTime;
            if (key.equals(sKey)) return sEngine;
            sKey = key;
            sEngine = null;
            // Its code runs inside SystemUI, so the package name alone is not enough.
            if (pm.checkSignatures(BuildConfig.APPLICATION_ID, PACKAGE) != PackageManager.SIGNATURE_MATCH) {
                Xp.w("HyperMask rejected: not signed like this app");
                return null;
            }
            sEngine = (MaskEngine) new DexClassLoader(info.applicationInfo.sourceDir, null, null,
                    MaskExtension.class.getClassLoader()).loadClass(ENGINE_CLASS).getDeclaredConstructor().newInstance();
        } catch (PackageManager.NameNotFoundException e) {
            sEngine = null;
            sKey = null;
        } catch (Throwable t) {
            Xp.w("HyperMask failed to load: " + t);
        }
        return sEngine;
    }
}