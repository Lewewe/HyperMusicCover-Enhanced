package com.android.provision.renderengine;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Shader;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Stands in for the Provision class of the same name (MIX Flip, OS4.0.2), whose rebind calls
 * BitmapShader.setBitmap: a hidden API Provision may use and this app may not. Rebinding here
 * puts a fresh shader into the painter that holds this one instead; GlowPainter.draw reads that
 * field again before handing the shader to its post shader. ProvisionGlow registers the painters.
 */
public class ReusableBitmapShader extends BitmapShader {
    public static final Set<Object> PAINTERS = Collections.newSetFromMap(new WeakHashMap<>());

    public ReusableBitmapShader(Bitmap bitmap) {
        super(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    }

    public void rebind(Bitmap bitmap) {
        for (Object painter : PAINTERS) {
            try {
                Field field = painter.getClass().getDeclaredField("mMeshBitmapShader");
                field.setAccessible(true);
                if (field.get(painter) == this) {
                    field.set(painter, new ReusableBitmapShader(bitmap));
                    return;
                }
            } catch (ReflectiveOperationException ignored) {
            }
        }
    }

    public void release() {}
}
