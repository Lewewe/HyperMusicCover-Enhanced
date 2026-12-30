// SPDX-License-Identifier: AGPL-3.0-only
package com.os4.musiccover;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageView;

import java.util.List;

/** The module's own row on the front page of the system Settings app, which opens the app. */
final class SettingsEntry {
    private SettingsEntry() {}

    static final String PKG = "com.android.settings";
    private static final String APP = "top.yzc26623.HMCEnhanced";
    /** Told apart from the OEM's rows, whose ids are resource ids (0x7f......). */
    private static final long ID = 0x484D4345L;

    /** The switch as the list on screen was last built with. */
    private static boolean built;

    static void install(ClassLoader cl) {
        try {
            Class<?> settings = Xp.findClass("com.android.settings.MiuiSettings", cl);
            Class<?> header = Xp.findClass(
                    "com.android.settingslib.miuisettings.preference.PreferenceActivity$Header", cl);
            Xp.hookAll(settings, "updateHeaderList", chain -> {
                Object result = chain.proceed();
                try {
                    add((Context) chain.getThisObject(), header, chain.getArgs().get(0));
                } catch (Throwable t) {
                    Xp.w("[MCSettings] row not added: " + t);
                }
                return result;
            });
            // Settings keeps its list while it lives, so a switch flipped since is picked up here.
            Xp.hookAll(settings, "onResume", chain -> {
                Object result = chain.proceed();
                Activity activity = (Activity) chain.getThisObject();
                boolean now = shown(activity);
                if (now != built) {
                    built = now; // first, so a build that keeps the old list cannot loop
                    activity.recreate();
                }
                return result;
            });
            // The adapter only draws icons out of Settings' own resources, so ours is set after it.
            Xp.hookAll(Xp.findClass("com.android.settings.MiuiSettings$HeaderAdapter", cl), "setIcon", chain -> {
                Object result = chain.proceed();
                try {
                    Object row = chain.getArgs().get(1);
                    if ((Long) Xp.getObjectField(row, "id") == ID) {
                        ImageView icon = (ImageView) Xp.getObjectField(chain.getArgs().get(0), "icon");
                        // At the size the adapter gives its own icons: the launcher icon is far larger.
                        Resources res = icon.getResources();
                        int size = res.getDimensionPixelSize(res.getIdentifier("header_icon_size", "dimen", PKG));
                        Drawable app = icon.getContext().getPackageManager().getApplicationIcon(APP);
                        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                        app.setBounds(0, 0, size, size);
                        app.draw(new Canvas(bitmap));
                        icon.setImageBitmap(bitmap);
                        icon.setVisibility(View.VISIBLE);
                    }
                } catch (Throwable t) {
                    Xp.w("[MCSettings] icon not set: " + t);
                }
                return result;
            });
        } catch (Throwable t) {
            Xp.w("[MCSettings] not hooked: " + t);
        }
    }

    /** The switch in the app, off by default: see SettingsEntryToggle. */
    private static boolean shown(Context context) {
        return context.getPackageManager().getComponentEnabledSetting(
                new ComponentName(APP, "com.os4.musiccover.SystemSettingsEntry"))
                == PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
    }

    @SuppressWarnings("unchecked")
    private static void add(Context context, Class<?> header, Object list)
            throws ReflectiveOperationException, PackageManager.NameNotFoundException {
        List<Object> rows = (List<Object>) list;
        built = shown(context);
        // In the top card, under "My device"; at the end on a build without that row.
        int after = context.getResources().getIdentifier("my_device", "id", PKG);
        int at = rows.size();
        for (int i = 0; i < rows.size(); i++) {
            long id = (Long) Xp.getObjectField(rows.get(i), "id");
            if (id == ID) {
                if (!shown(context)) rows.remove(i);
                return;
            }
            if (id == after) at = i + 1;
        }
        if (!shown(context)) return;
        PackageManager pm = context.getPackageManager();
        Object row = header.getDeclaredConstructor().newInstance();
        Xp.setObjectField(row, "id", ID);
        Xp.setObjectField(row, "title", pm.getApplicationLabel(pm.getApplicationInfo(APP, 0)));
        Xp.setObjectField(row, "intent", new Intent(Intent.ACTION_MAIN)
                .setComponent(new ComponentName(APP, "com.os4.musiccover.MainActivity")));
        // The same group as the row above, so it sits in that row's card.
        if (at > 0) Xp.setObjectField(row, "groupId", Xp.getObjectField(rows.get(at - 1), "groupId"));
        rows.add(at, row);
    }
}
