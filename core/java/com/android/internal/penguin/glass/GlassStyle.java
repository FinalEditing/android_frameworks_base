/*
 * Copyright (C) 2026 The PenguinOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.internal.penguin.glass;

import android.annotation.ColorInt;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.provider.Settings;

/**
 * PenguinOS Liquid Glass appearance for floating bottom tab bars.
 * Reads the Penguin Laboratory appearance sliders from Settings.Secure.
 *
 * @hide
 */
final class GlassStyle {
    public static final String KEY_BLUR = "penguin_liquid_glass_blur";
    public static final String KEY_TINT = "penguin_liquid_glass_tint";
    public static final String KEY_FROST = "penguin_liquid_glass_frost";
    public static final String KEY_HIGHLIGHT = "penguin_liquid_glass_highlight";
    public static final String KEY_REFRACTION = "penguin_liquid_glass_refraction";

    public static final int DEFAULT_BLUR = 100;
    public static final int DEFAULT_TINT = 0;
    public static final int DEFAULT_FROST = 100;
    public static final int DEFAULT_HIGHLIGHT = 100;
    public static final int DEFAULT_REFRACTION = 60;

    final float blur;
    final float tint;
    final float frost;
    final float highlight;
    final float refraction;
    private final Context mContext;
    private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mRim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mTmp = new RectF();

    private GlassStyle(Context context) {
        mContext = context;
        blur = percent(context, KEY_BLUR, DEFAULT_BLUR, 0, 200);
        tint = percent(context, KEY_TINT, DEFAULT_TINT, -100, 100);
        frost = percent(context, KEY_FROST, DEFAULT_FROST, 0, 200);
        highlight = percent(context, KEY_HIGHLIGHT, DEFAULT_HIGHLIGHT, 0, 200);
        refraction = percent(context, KEY_REFRACTION, DEFAULT_REFRACTION, 0, 100) / 0.6f;
        mRim.setStyle(Paint.Style.STROKE);
    }

    static GlassStyle read(Context context) {
        return new GlassStyle(context);
    }

    private static float percent(Context context, String key, int def, int min, int max) {
        int value;
        try {
            value = Settings.Secure.getInt(context.getContentResolver(), key, def);
        } catch (RuntimeException e) {
            value = def;
        }
        return Math.max(min, Math.min(max, value)) / 100f;
    }

    /** Chosen tab and navigator tint: follows the wallpaper accent with safe fallback. */
    @ColorInt
    int accent(boolean dark) {
        try {
            return mContext.getColor(dark ? android.R.color.system_accent1_200
                    : android.R.color.system_accent1_600);
        } catch (RuntimeException e) {
            return dark ? 0xFF0091FF : 0xFF0088FF;
        }
    }

    @ColorInt
    int label(boolean dark) {
        try {
            return mContext.getColor(dark ? android.R.color.system_neutral2_200
                    : android.R.color.system_neutral2_700);
        } catch (RuntimeException e) {
            return dark ? 0xFFF2F2F7 : 0xFF1C1C1E;
        }
    }

    private static int withAlpha(int color, float alpha) {
        int a = Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f);
        return (a << 24) | (color & 0xFFFFFF);
    }

    /** Milky wash mixed into the capsule glass, lightened or darkened by tint. */
    @ColorInt
    int wash(boolean dark) {
        int base = dark ? 0x2E2E31 : 0xFFFFFF;
        float alpha = (dark ? 0.55f : 0.42f) * frost;
        float mix = Math.abs(tint) * 0.6f;
        int target = tint >= 0f ? 0xFF : 0x00;
        int r = Math.round(((base >> 16) & 0xFF) * (1 - mix) + target * mix);
        int g = Math.round(((base >> 8) & 0xFF) * (1 - mix) + target * mix);
        int b = Math.round((base & 0xFF) * (1 - mix) + target * mix);
        return withAlpha((r << 16) | (g << 8) | b, Math.min(0.95f, alpha + 0.25f * Math.abs(tint)));
    }

    float rim(boolean dark) {
        return (dark ? 0.35f : 0.5f) * highlight;
    }

    float blurRadius(float density) {
        return 10f * density * blur;
    }

    float lensDepth(float density) {
        return Math.max(0.5f, 14f * density * refraction);
    }

    /** Lit capsule rim: brightest along the top edge. */
    void drawRim(Canvas canvas, RectF capsule, boolean dark, float density) {
        float width = 1.15f * density;
        mRim.setStrokeWidth(width);
        mRim.setShader(new LinearGradient(0f, capsule.top, 0f, capsule.bottom,
                new int[] {
                    withAlpha(0xFFFFFF, (dark ? 0.42f : 0.92f) * highlight),
                    withAlpha(0xFFFFFF, (dark ? 0.08f : 0.24f) * highlight),
                    withAlpha(0xFFFFFF, (dark ? 0.20f : 0.58f) * highlight),
                },
                new float[] {0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        float half = width / 2f;
        mTmp.set(capsule);
        mTmp.inset(half, half);
        float r = mTmp.height() / 2f;
        canvas.drawRoundRect(mTmp, r, r, mRim);
    }

    /** Frosted droplet navigator under the active tab. [swell] (0..1) lifts the glass. */
    void drawNavigator(Canvas canvas, RectF lens, float swell, boolean dark, float density) {
        float s = Math.max(0f, Math.min(1f, swell));
        float r = lens.height() / 2f;
        if (s > 0.01f) {
            mFill.setShadowLayer(10f * density * s, 0f, 2f * density * s,
                    withAlpha(0, 0.28f * s));
        } else {
            mFill.clearShadowLayer();
        }
        mFill.setShader(null);
        mFill.setColor(withAlpha(dark ? 0x3A3A3C : 0xFFFFFF,
                ((dark ? 0.50f : 0.55f) * (1f - s) + 0.22f * s) * frost));
        canvas.drawRoundRect(lens, r, r, mFill);
        mFill.clearShadowLayer();
        mFill.setColor(withAlpha(accent(dark), 0.12f * (1f - s)));
        canvas.drawRoundRect(lens, r, r, mFill);
        if (tint != 0f) {
            mFill.setColor(tint > 0f ? withAlpha(0xFFFFFF, 0.35f * tint)
                    : withAlpha(0, 0.45f * -tint));
            canvas.drawRoundRect(lens, r, r, mFill);
        }
        float width = (0.95f + 0.55f * s) * density;
        mRim.setStrokeWidth(width);
        mRim.setShader(new LinearGradient(0f, lens.top, 0f, lens.bottom,
                new int[] {
                    withAlpha(0xFFFFFF, (dark ? 0.50f : 0.92f) * highlight),
                    withAlpha(0xFFFFFF, (0.15f + 0.20f * s) * highlight),
                    withAlpha(0xFFFFFF, (dark ? 0.28f : 0.58f) * highlight),
                },
                new float[] {0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        float half = width / 2f;
        mTmp.set(lens);
        mTmp.inset(half, half);
        canvas.drawRoundRect(mTmp, Math.max(0f, r - half), Math.max(0f, r - half), mRim);
    }
}
