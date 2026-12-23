/*
 * Copyright (C) 2023-2024 The risingOS Android Project
 * Copyright (C) 2026 MistOS
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.systemui.util;

import static com.android.systemui.statusbar.StatusBarState.KEYGUARD;

import android.app.WallpaperManager;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.Point;
import android.graphics.Rect;
import android.net.Uri;
import java.util.List;
import android.os.AsyncTask;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.RemoteException;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.MathUtils;
import android.util.Log;
import android.view.Display;
import android.view.IWallpaperZoomListener;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.view.WindowManagerGlobal;
import android.widget.FrameLayout;

import androidx.constraintlayout.widget.ConstraintLayout;

import com.android.systemui.Dependency;
import com.android.systemui.media.MediaViewController;
import com.android.systemui.res.R;
import com.android.systemui.scene.shared.flag.SceneContainerFlag;
import com.android.systemui.statusbar.phone.ScrimController;
import com.android.systemui.statusbar.phone.ScrimState;
import com.android.systemui.tuner.TunerService;

import java.io.File;

import org.lunaris.clockmaker.spatial.SpatialWallpaperScene;

public class WallpaperDepthUtils {

    private static final String WALLPAPER_DEPTH_KEY = "system:depth_wallpaper_subject_image_uri";
    private static final String WALLPAPER_DEPTH_ENABLED_KEY = "system:depth_wallpaper_enabled";
    private static final String WALLPAPER_DEPTH_OPACITY_KEY = "system:depth_wallpaper_opacity";
    private static final String WALLPAPER_DEPTH_OFFSET_X_KEY = "system:depth_wallpaper_offset_x";
    private static final String WALLPAPER_DEPTH_OFFSET_Y_KEY = "system:depth_wallpaper_offset_y";
    private static final String WALLPAPER_DEPTH_BOTTOM_FADE_KEY = "system:depth_wallpaper_bottom_fade";
    private static final String WALLPAPER_DEPTH_FADE_CURVE_KEY = "system:depth_wallpaper_fade_curve";
    private static final String WALLPAPER_DEPTH_BOTTOM_INSET_KEY = "system:depth_wallpaper_bottom_inset";
    private static final String WALLPAPER_DEPTH_SPATIAL_KEY = "system:depth_wallpaper_spatial_effect";

    private static final int DEFAULT_FADE_CURVE_PERCENT = 50;
    private static final int DEFAULT_BOTTOM_FADE_DP = 100;
    private static final int DEFAULT_BOTTOM_INSET_DP = 180;

    public static final float DEPTH_SUBJECT_Z = 10f;
    public static final float ABOVE_DEPTH_SUBJECT_Z = DEPTH_SUBJECT_Z + 1f;

    private static WallpaperDepthUtils instance;
    private FrameLayout mLockScreenBackground;
    private FrameLayout mLockScreenSubject;
    private FrameLayout mDepthLayer;

    private final Context mContext;
    private final ScrimController mScrimController;
    private final TunerService mTunerService;
    private final SpatialEffectController mSpatialEffectController;
    private boolean mTunableRegistered;
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());
    private IWallpaperZoomListener mWallpaperZoomListener;
    private int mWallpaperZoomDisplayId;
    private boolean mHasWallpaperZoom;
    private float mWallpaperZoomScale = 1f;
    private float mWallpaperZoomPivotX;
    private float mWallpaperZoomPivotY;
    private final int[] mParentLocation = new int[2];

    private boolean mDWallpaperEnabled;
    private boolean mSpatialEffectEnabled;
    private int mDWallOpacity = 255;
    private String mWallpaperSubjectPath;
    private boolean mDozing;
    private boolean mBouncerShowing;
    private boolean mGlanceableHubShowing;
    private boolean mDynamicBarExpanded;
    private boolean mWallpaperLoaded = false;
    private String mPreviousWallpaperPath;
    private Bitmap mWallpaperBitmap;
    private Bitmap mBackgroundBitmap;
    private Rect mLoadedBounds;
    private String mLoadedSubjectPath;
    private LoadWallpaperTask mLoadWallpaperTask;
    private int mOffsetX;
    private int mOffsetY;
    private boolean mUnlocking;
    private boolean mSceneLockscreenIdle;

    private int mBottomFadeDp = DEFAULT_BOTTOM_FADE_DP;
    private int mFadeCurvePercent = DEFAULT_FADE_CURVE_PERCENT;
    private int mBottomInsetDp = DEFAULT_BOTTOM_INSET_DP;

    private WallpaperDepthUtils(Context context, ScrimController scrimController) {
        mContext = context.getApplicationContext();
        mScrimController = scrimController;
        mTunerService = Dependency.get(TunerService.class);
        mSpatialEffectController = new SpatialEffectController(mContext);
        mLockScreenBackground = new FrameLayout(mContext) {
            @Override
            protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
                super.onLayout(changed, left, top, right, bottom);
                applyWallpaperZoom();
            }

            @Override
            public boolean dispatchTouchEvent(MotionEvent ev) {
                return false;
            }

            @Override
            public boolean onInterceptTouchEvent(MotionEvent ev) {
                return false;
            }

            @Override
            public boolean onTouchEvent(MotionEvent ev) {
                return false;
            }
        };
        FrameLayout.LayoutParams bgLp = new FrameLayout.LayoutParams(-1, -1);
        mLockScreenBackground.setLayoutParams(bgLp);
        mLockScreenBackground.setClickable(false);
        mLockScreenBackground.setLongClickable(false);
        mLockScreenBackground.setFocusable(false);
        mLockScreenBackground.setFocusableInTouchMode(false);
        mLockScreenBackground.setImportantForAccessibility(
                View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        mLockScreenBackground.setVisibility(View.GONE);

        mLockScreenSubject = new FrameLayout(mContext) {
            @Override
            public boolean dispatchTouchEvent(MotionEvent ev) {
                return false;
            }

            @Override
            public boolean onInterceptTouchEvent(MotionEvent ev) {
                return false;
            }

            @Override
            public boolean onTouchEvent(MotionEvent ev) {
                return false;
            }

            @Override
            protected void onAttachedToWindow() {
                super.onAttachedToWindow();
                mSpatialEffectController.attachBackgroundView(mLockScreenBackground);
                mSpatialEffectController.attachSubjectView(mLockScreenSubject);
                registerTunable();
                updateWallpaperZoomListener();
                if (SceneContainerFlag.isEnabled()) {
                    // The display may have changed while the lockscreen scene was gone.
                    reloadIfDisplayBoundsChanged();
                }
            }

            @Override
            protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
                super.onLayout(changed, left, top, right, bottom);
                applyWallpaperZoom();
                attachBackgroundView();
            }

            @Override
            protected void onConfigurationChanged(Configuration configuration) {
                super.onConfigurationChanged(configuration);
                reloadIfDisplayBoundsChanged();
            }

            @Override
            protected void onDetachedFromWindow() {
                super.onDetachedFromWindow();
                if (SceneContainerFlag.isEnabled()) {
                    // Only the lockscreen scene left; it hosts this view again when it returns, so
                    // keep the loaded images and the listeners.
                    return;
                }
                unregisterWallpaperZoomListener();
                if (mLockScreenBackground.getParent() != null) {
                    ((ViewGroup) mLockScreenBackground.getParent())
                            .removeView(mLockScreenBackground);
                }
                WallpaperDepthUtils.this.onDetachedFromWindow();
            }
        };

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -1);
        mLockScreenSubject.setLayoutParams(lp);
        mLockScreenSubject.setClickable(false);
        mLockScreenSubject.setLongClickable(false);
        mLockScreenSubject.setFocusable(false);
        mLockScreenSubject.setFocusableInTouchMode(false);
        mLockScreenSubject.setImportantForAccessibility(
                View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        mLockScreenSubject.setVisibility(View.GONE);

        mDepthLayer = new FrameLayout(mContext) {
            private final ViewTreeObserver.OnPreDrawListener mCounterScale = () -> {
                counterDepthLayerParentScale();
                return true;
            };

            @Override
            protected void onAttachedToWindow() {
                super.onAttachedToWindow();
                getViewTreeObserver().addOnPreDrawListener(mCounterScale);
                counterDepthLayerParentScale();
            }

            @Override
            protected void onDetachedFromWindow() {
                getViewTreeObserver().removeOnPreDrawListener(mCounterScale);
                super.onDetachedFromWindow();
            }
        };
        mDepthLayer.setId(R.id.keyguard_depth_wallpaper_layer);
        ConstraintLayout.LayoutParams layerLp = new ConstraintLayout.LayoutParams(0, 0);
        layerLp.startToStart = ConstraintLayout.LayoutParams.PARENT_ID;
        layerLp.endToEnd = ConstraintLayout.LayoutParams.PARENT_ID;
        layerLp.topToTop = ConstraintLayout.LayoutParams.PARENT_ID;
        layerLp.bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID;
        mDepthLayer.setLayoutParams(layerLp);
        mDepthLayer.setClipChildren(false);
        mDepthLayer.setClipToPadding(false);
        mDepthLayer.setClickable(false);
        mDepthLayer.setFocusable(false);
        mDepthLayer.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        mDepthLayer.setOutlineProvider(null);
        mDepthLayer.setElevation(DEPTH_SUBJECT_Z);
        mDepthLayer.addView(mLockScreenSubject);
        registerTunable();

        mLockScreenSubject.addOnLayoutChangeListener((v, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> {
            int width = right - left;
            int height = bottom - top;
            int oldWidth = oldRight - oldLeft;
            int oldHeight = oldBottom - oldTop;
            if (width != oldWidth || height != oldHeight) {
                updateDepthWallpaperVisibility();
            }
        });
    }

    private void reloadIfDisplayBoundsChanged() {
        mMainHandler.post(() -> {
            if (!mTunableRegistered) return;
            Rect bounds = getDepthWallpaperBounds();
            if (mWallpaperLoaded && mLoadedBounds != null && !bounds.equals(mLoadedBounds)) {
                updateDepthWallpaper(true);
            } else if (mLoadWallpaperTask != null
                    && !bounds.equals(mLoadWallpaperTask.mDisplayBounds)) {
                updateDepthWallpaper(true);
            } else {
                updateDepthWallpaperVisibility();
            }
        });
    }

    private void counterDepthLayerParentScale() {
        if (!(mDepthLayer.getParent() instanceof View)) return;
        View parent = (View) mDepthLayer.getParent();
        float scaleX = parent.getScaleX() != 0f ? 1f / parent.getScaleX() : 1f;
        float scaleY = parent.getScaleY() != 0f ? 1f / parent.getScaleY() : 1f;
        float pivotX = parent.getPivotX();
        float pivotY = parent.getPivotY();
        if (mDepthLayer.getScaleX() == scaleX && mDepthLayer.getScaleY() == scaleY
                && mDepthLayer.getPivotX() == pivotX && mDepthLayer.getPivotY() == pivotY) {
            return;
        }
        mDepthLayer.setPivotX(pivotX);
        mDepthLayer.setPivotY(pivotY);
        mDepthLayer.setScaleX(scaleX);
        mDepthLayer.setScaleY(scaleY);
        mSpatialEffectController.onLayersChanged();
    }

    private void attachBackgroundView() {
        if (mLockScreenBackground.getParent() != null
                || !mLockScreenSubject.isAttachedToWindow()) {
            return;
        }
        View root = mLockScreenSubject.getRootView();
        if (root instanceof ViewGroup && root != mDepthLayer) {
            ((ViewGroup) root).addView(mLockScreenBackground, 0);
        }
    }

    private void registerTunable() {
        if (mTunableRegistered || mTunerService == null) return;
        mTunerService.addTunable(mTunable, WALLPAPER_DEPTH_KEY,
                WALLPAPER_DEPTH_ENABLED_KEY, WALLPAPER_DEPTH_OPACITY_KEY,
                WALLPAPER_DEPTH_OFFSET_X_KEY, WALLPAPER_DEPTH_OFFSET_Y_KEY,
                WALLPAPER_DEPTH_BOTTOM_FADE_KEY, WALLPAPER_DEPTH_FADE_CURVE_KEY,
                WALLPAPER_DEPTH_BOTTOM_INSET_KEY, WALLPAPER_DEPTH_SPATIAL_KEY);
        mTunableRegistered = true;
    }

    public static WallpaperDepthUtils getInstance(
            Context context, ScrimController scrimController) {
        if (instance == null) {
            instance = new WallpaperDepthUtils(context, scrimController);
        }
        return instance;
    }

    public static WallpaperDepthUtils get() {
        return instance;
    }

    public void onUnlockStarted() {
        mUnlocking = true;
        hideDepthWallpaperImmediate();
        updateSpatialEffectActive();
    }

    public void onUnlockCancelled() {
        mUnlocking = false;
        updateDepthWallpaperVisibility();
        updateSpatialEffectActive();
    }

    public void onUnlockCompleted() {
        mUnlocking = false;
        updateSpatialEffectActive();
    }

    public void onDozingChanged(boolean dozing) {
        if (mDozing == dozing) {
            return;
        }
        mDozing = dozing;
        if (mDozing) {
            hideDepthWallpaper();
        } else {
            updateDepthWallpaperVisibility();
        }
        updateSpatialEffectActive();
    }

    public void onBouncerShowingChanged(boolean showing) {
        if (mBouncerShowing == showing) {
            return;
        }
        mBouncerShowing = showing;
        if (mBouncerShowing) {
            hideDepthWallpaper();
        } else {
            updateDepthWallpaperVisibility();
        }
        updateSpatialEffectActive();
    }

    public void setDynamicBarExpanded(boolean expanded) {
        if (mDynamicBarExpanded == expanded) {
            return;
        }
        mDynamicBarExpanded = expanded;
        if (expanded) {
            hideDepthWallpaper();
        } else {
            updateDepthWallpaperVisibility();
        }
        updateSpatialEffectActive();
    }

    public void onGlanceableHubShowingChanged(boolean showing) {
        if (mGlanceableHubShowing == showing) {
            return;
        }
        mGlanceableHubShowing = showing;
        if (mGlanceableHubShowing) {
            hideDepthWallpaper();
        } else {
            updateDepthWallpaperVisibility();
        }
        updateSpatialEffectActive();
    }

    private final TunerService.Tunable mTunable = new TunerService.Tunable() {
        @Override
        public void onTuningChanged(String key, String newValue) {
            switch (key) {
                case WALLPAPER_DEPTH_ENABLED_KEY:
                    mDWallpaperEnabled = TunerService.parseIntegerSwitch(newValue, false);
                    updateWallpaperZoomListener();
                    updateDepthWallpaper(true);
                    updateSpatialEffectActive();
                    break;

                case WALLPAPER_DEPTH_KEY:
                    mPreviousWallpaperPath = mWallpaperSubjectPath;
                    mWallpaperSubjectPath = newValue;
                    updateWallpaperZoomListener();
                    updateDepthWallpaper(true);
                    break;

                case WALLPAPER_DEPTH_OPACITY_KEY:
                    int opacity = TunerService.parseInteger(newValue, 100);
                    mDWallOpacity = Math.round(opacity * 2.55f);
                    updateDepthWallpaper(true);
                    break;

                case WALLPAPER_DEPTH_OFFSET_X_KEY:
                    mOffsetX = TunerService.parseInteger(newValue, 0);
                    updateDepthWallpaper(true);
                    break;

                case WALLPAPER_DEPTH_OFFSET_Y_KEY:
                    mOffsetY = TunerService.parseInteger(newValue, 0);
                    updateDepthWallpaper(true);
                    break;

                case WALLPAPER_DEPTH_BOTTOM_FADE_KEY:
                    mBottomFadeDp = TunerService.parseInteger(
                            newValue, DEFAULT_BOTTOM_FADE_DP);
                    applyBottomFade();
                    break;

                case WALLPAPER_DEPTH_FADE_CURVE_KEY:
                    mFadeCurvePercent = TunerService.parseInteger(
                            newValue, DEFAULT_FADE_CURVE_PERCENT);
                    applyFadeCurve();
                    break;

                case WALLPAPER_DEPTH_BOTTOM_INSET_KEY:
                    mBottomInsetDp = TunerService.parseInteger(
                            newValue, DEFAULT_BOTTOM_INSET_DP);
                    applyBottomInset();
                    break;

                case WALLPAPER_DEPTH_SPATIAL_KEY:
                    mSpatialEffectEnabled =
                            TunerService.parseIntegerSwitch(newValue, false);
                    updateDepthWallpaper(true);
                    break;

                default:
                    break;
            }
        }
    };

    /**
     * Scene container only: whether the lockscreen scene is idle with no overlay (shade, quick
     * settings or bouncer) on top. Stands in for the legacy KEYGUARD scrim state.
     */
    public void setSceneLockscreenIdle(boolean idle) {
        if (mSceneLockscreenIdle == idle) {
            return;
        }
        mSceneLockscreenIdle = idle;
        updateDepthWallpaperVisibility();
    }

    private boolean isKeyguardState() {
        if (mScrimController == null) {
            return mSceneLockscreenIdle;
        }
        return mScrimController.getState() == ScrimState.KEYGUARD;
    }

    public void setSubjectAlpha(float subjectAlpha) {
        if (mLockScreenSubject == null) {
            return;
        }
        mLockScreenSubject.post(() -> mLockScreenSubject.setAlpha(subjectAlpha));
    }

    private void applyBottomFade() {
        if (mLockScreenSubject == null) {
            return;
        }
        Drawable background = mLockScreenSubject.getBackground();
        if (background instanceof org.lunaris.clockmaker.spatial.FadeBottomDrawable) {
            ((org.lunaris.clockmaker.spatial.FadeBottomDrawable) background)
                    .setFadeHeightPx(dpToPx(mBottomFadeDp));
        }
    }

    private void applyBottomInset() {
        if (mLockScreenSubject == null) {
            return;
        }
        Drawable background = mLockScreenSubject.getBackground();
        if (background instanceof org.lunaris.clockmaker.spatial.FadeBottomDrawable) {
            ((org.lunaris.clockmaker.spatial.FadeBottomDrawable) background)
                    .setBottomInsetPx(dpToPx(mBottomInsetDp));
        }
    }

    private void applyFadeCurve() {
        if (mLockScreenSubject == null) {
            return;
        }
        Drawable background = mLockScreenSubject.getBackground();
        if (background instanceof org.lunaris.clockmaker.spatial.FadeBottomDrawable) {
            ((org.lunaris.clockmaker.spatial.FadeBottomDrawable) background)
                    .setFadeCurveExponent(computeFadeCurveExponent());
        }
    }

    private float computeFadeCurveExponent() {
        float percent = MathUtils.constrain(mFadeCurvePercent, 0, 100) / 100f;
        return 0.2f + percent * 0.8f;
    }

    private int dpToPx(int dp) {
        DisplayMetrics displayMetrics =
                mContext.getResources().getDisplayMetrics();
        return Math.round(dp * displayMetrics.density);
    }

    public void updateDepthWallpaper() {
        updateDepthWallpaper(false);
    }

    public FrameLayout getDepthWallpaperView() {
        return mLockScreenSubject;
    }

    private void updateWallpaperZoomListener() {
        if (!isDWallpaperEnabled() || !mLockScreenSubject.isAttachedToWindow()) {
            unregisterWallpaperZoomListener();
            updateDepthWallpaperVisibility();
            return;
        }
        if (mWallpaperZoomListener != null) return;
        mWallpaperZoomDisplayId = mLockScreenSubject.getDisplay().getDisplayId();
        mWallpaperZoomListener = new IWallpaperZoomListener.Stub() {
            @Override
            public void onWallpaperZoomChanged(float scale, float pivotX, float pivotY) {
                mMainHandler.post(() -> {
                    if (mWallpaperZoomListener != this) return;
                    boolean firstUpdate = !mHasWallpaperZoom;
                    mWallpaperZoomScale = scale;
                    mWallpaperZoomPivotX = pivotX;
                    mWallpaperZoomPivotY = pivotY;
                    mHasWallpaperZoom = true;
                    applyWallpaperZoom();
                    if (firstUpdate) {
                        updateDepthWallpaperVisibility();
                    }
                });
            }
        };
        try {
            WindowManagerGlobal.getWindowManagerService().registerWallpaperZoomListener(
                    mWallpaperZoomListener, mWallpaperZoomDisplayId);
        } catch (RemoteException | IllegalArgumentException e) {
            Log.w("WallpaperDepthUtils", "Unable to listen for wallpaper zoom", e);
            mWallpaperZoomListener = null;
        }
    }

    private void unregisterWallpaperZoomListener() {
        if (mWallpaperZoomListener == null) return;
        IWallpaperZoomListener listener = mWallpaperZoomListener;
        mWallpaperZoomListener = null;
        mHasWallpaperZoom = false;
        try {
            WindowManagerGlobal.getWindowManagerService().unregisterWallpaperZoomListener(
                    listener, mWallpaperZoomDisplayId);
        } catch (RemoteException e) {
            Log.w("WallpaperDepthUtils", "Unable to remove wallpaper zoom listener", e);
        }
    }

    private void applyWallpaperZoom() {
        if (!mHasWallpaperZoom) return;
        if (mLockScreenSubject.getParent() instanceof View) {
            View parent = (View) mLockScreenSubject.getParent();
            parent.getLocationOnScreen(mParentLocation);
            mLockScreenSubject.setPivotX(
                    mWallpaperZoomPivotX - mParentLocation[0] - mLockScreenSubject.getLeft());
            mLockScreenSubject.setPivotY(
                    mWallpaperZoomPivotY - mParentLocation[1] - mLockScreenSubject.getTop());
            mLockScreenSubject.setScaleX(mWallpaperZoomScale);
            mLockScreenSubject.setScaleY(mWallpaperZoomScale);
        }
        mSpatialEffectController.setWallpaperZoom(
                mWallpaperZoomScale, mWallpaperZoomPivotX, mWallpaperZoomPivotY);
    }

    public FrameLayout getDepthWallpaperLayer() {
        return mDepthLayer;
    }

    public FrameLayout getBackgroundView() {
        return mLockScreenBackground;
    }

    private boolean isDWallpaperEnabled() {
        return mDWallpaperEnabled
                && mWallpaperSubjectPath != null
                && !mWallpaperSubjectPath.isEmpty();
    }

    private boolean isLandscape() {
        try {
            WindowManager wm = mContext.getSystemService(WindowManager.class);
            if (wm != null) {
                Rect bounds = wm.getCurrentWindowMetrics().getBounds();
                if (bounds != null && bounds.width() > bounds.height()) {
                    return true;
                }
            }
        } catch (Exception ignored) {
        }

        try {
            Display display = mContext.getDisplay();
            if (display != null) {
                int rotation = display.getRotation();
                if (rotation == Surface.ROTATION_90
                        || rotation == Surface.ROTATION_270) {
                    return true;
                }
            }
        } catch (Exception ignored) {
        }

        if (mLockScreenSubject != null && mLockScreenSubject.isAttachedToWindow()) {
            int w = mLockScreenSubject.getWidth();
            int h = mLockScreenSubject.getHeight();
            if (w > 0 && h > 0 && w > h) {
                return true;
            }
        }

        return mContext.getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
    }

    private boolean canShowDepthWallpaper() {
        // Only show on KEYGUARD state when bouncer is NOT showing
        return mLockScreenSubject != null
                && isDWallpaperEnabled()
                && mHasWallpaperZoom
                && !mDozing
                && !mBouncerShowing
                && !mGlanceableHubShowing
                && !mDynamicBarExpanded
                && !mUnlocking
                && isKeyguardState()
                && !isLandscape()
                && !MediaViewController.get(mContext).albumArtVisible();
    }

    public void updateDepthWallpaperVisibility() {
        if (mLockScreenSubject == null) {
            return;
        }

        mLockScreenSubject.post(() -> {
            attachBackgroundView();
            int subjectVisibility = canShowDepthWallpaper() ? View.VISIBLE : View.GONE;
            if (mLockScreenSubject.getVisibility() == subjectVisibility
                    && (mLockScreenBackground == null
                    || mLockScreenBackground.getVisibility() == subjectVisibility)) {
                return;
            }
            mLockScreenSubject.setVisibility(subjectVisibility);

            if (mLockScreenBackground != null) {
                mLockScreenBackground.setVisibility(subjectVisibility);
            }

            if (subjectVisibility == View.VISIBLE) {
                mLockScreenSubject.invalidate();

                if (mLockScreenBackground != null) {
                    mLockScreenBackground.invalidate();
                }
            }
        });

        updateSpatialEffectActive();
    }

    public void hideDepthWallpaper() {
        if (mLockScreenSubject == null
                || mLockScreenSubject.getVisibility() == View.GONE) {
            return;
        }

        mLockScreenSubject.post(() -> {
            mLockScreenSubject.setVisibility(View.GONE);

            if (mLockScreenBackground != null) {
                mLockScreenBackground.setVisibility(View.GONE);
            }
        });

        updateSpatialEffectActive();
    }

    public void hideDepthWallpaperImmediate() {
        if (mLockScreenSubject == null) {
            return;
        }

        mLockScreenSubject.post(() -> {
            mLockScreenSubject.animate().cancel();

            if (mLockScreenBackground != null) {
                mLockScreenBackground.animate().cancel();
            }

            mLockScreenSubject.animate()
                    .alpha(0f)
                    .setDuration(120)
                    .withEndAction(() -> {
                        mLockScreenSubject.setVisibility(View.GONE);
                        mLockScreenSubject.setAlpha(1f);

                        if (mLockScreenBackground != null) {
                            mLockScreenBackground.setVisibility(View.GONE);
                            mLockScreenBackground.setAlpha(1f);
                        }
                    })
                    .start();

            if (mLockScreenBackground != null) {
                mLockScreenBackground.animate()
                        .alpha(0f)
                        .setDuration(120)
                        .start();
            }
        });

        updateSpatialEffectActive();
    }

    private void updateSpatialEffectActive() {
        if (mSpatialEffectController == null) {
            return;
        }

        boolean active = mSpatialEffectEnabled && canShowDepthWallpaper();
        boolean animate = !mDozing && !mBouncerShowing && !mGlanceableHubShowing
                && !mDynamicBarExpanded && isKeyguardState()
                && mContext.getResources().getConfiguration().orientation
                        != Configuration.ORIENTATION_LANDSCAPE;
        mSpatialEffectController.setActive(active, animate);
    }

    public Bitmap getResizedBitmap(
            Bitmap wallpaperBitmap, float xOffsetDp, float yOffsetDp) {
        Rect displayBounds = mContext
                .getSystemService(WindowManager.class)
                .getCurrentWindowMetrics()
                .getBounds();

        DisplayMetrics displayMetrics =
                mContext.getResources().getDisplayMetrics();

        int targetWidth = Math.min(displayBounds.width(), displayBounds.height());
        int targetHeight = Math.max(displayBounds.width(), displayBounds.height());

        float xOffsetPx = xOffsetDp * displayMetrics.density;
        float yOffsetPx = yOffsetDp * displayMetrics.density;

        float ratioW = targetWidth
                / (float) wallpaperBitmap.getWidth();
        float ratioH = targetHeight
                / (float) wallpaperBitmap.getHeight();

        int desiredHeight = Math.round(
                Math.max(ratioH, ratioW) * wallpaperBitmap.getHeight());
        int desiredWidth = Math.round(
                Math.max(ratioH, ratioW) * wallpaperBitmap.getWidth());

        desiredHeight = Math.max(desiredHeight, 0);
        desiredWidth = Math.max(desiredWidth, 0);

        Bitmap scaledWallpaperBitmap = Bitmap.createScaledBitmap(
                wallpaperBitmap, desiredWidth, desiredHeight, true);

        int xPixelShift = Math.max(
                (desiredWidth - targetWidth) / 2, 0)
                - Math.round(xOffsetPx);

        int yPixelShift = Math.max(
                (desiredHeight - targetHeight) / 2, 0)
                - Math.round(yOffsetPx);

        int cropWidth = Math.min(
                targetWidth,
                scaledWallpaperBitmap.getWidth() - xPixelShift);

        int cropHeight = Math.min(
                targetHeight,
                scaledWallpaperBitmap.getHeight() - yPixelShift);

        scaledWallpaperBitmap = Bitmap.createBitmap(
                scaledWallpaperBitmap,
                Math.max(xPixelShift, 0),
                Math.max(yPixelShift, 0),
                cropWidth,
                cropHeight);

        return scaledWallpaperBitmap;
    }

    private Bitmap cropToDisplay(Bitmap bitmap) {
        if (bitmap == null || bitmap.getWidth() <= 0 || bitmap.getHeight() <= 0) {
            return bitmap;
        }
        Rect displayBounds = mContext
                .getSystemService(WindowManager.class)
                .getCurrentWindowMetrics()
                .getBounds();
        int targetWidth = Math.min(displayBounds.width(), displayBounds.height());
        int targetHeight = Math.max(displayBounds.width(), displayBounds.height());
        if (targetWidth <= 0 || targetHeight <= 0) {
            return bitmap;
        }

        WallpaperManager wm = WallpaperManager.getInstance(mContext);
        if (wm == null) {
            return bitmap;
        }

        int which = (wm.getWallpaperFile(WallpaperManager.FLAG_LOCK) != null)
                ? WallpaperManager.FLAG_LOCK
                : WallpaperManager.FLAG_SYSTEM;

        try {
            List<Rect> crops = wm.getBitmapCrops(
                    List.of(new Point(targetWidth, targetHeight)), which, false);
            if (crops != null && !crops.isEmpty() && crops.get(0) != null) {
                Rect wallpaperFrame = crops.get(0);
                if (wallpaperFrame.width() > 0 && wallpaperFrame.height() > 0) {
                    float screenRatio = targetWidth / (float) targetHeight;
                    float frameRatio = wallpaperFrame.width() / (float) wallpaperFrame.height();
                    boolean isRtl = mContext.getResources().getConfiguration().getLayoutDirection()
                            == View.LAYOUT_DIRECTION_RTL;
                    Rect visibleCrop;
                    if (frameRatio >= screenRatio) {
                        int visibleW = Math.round(wallpaperFrame.height() * screenRatio);
                        int visibleLeft = isRtl ? (wallpaperFrame.right - visibleW) : wallpaperFrame.left;
                        visibleCrop = new Rect(
                                visibleLeft,
                                wallpaperFrame.top,
                                visibleLeft + visibleW,
                                wallpaperFrame.bottom);
                    } else {
                        int visibleH = Math.round(wallpaperFrame.width() / screenRatio);
                        int topOffset = (wallpaperFrame.height() - visibleH) / 2;
                        visibleCrop = new Rect(
                                wallpaperFrame.left,
                                wallpaperFrame.top + topOffset,
                                wallpaperFrame.right,
                                wallpaperFrame.top + topOffset + visibleH);
                    }

                    Log.i("WallpaperDepthUtils", "=== DEPTH WALLPAPER DIAGNOSTIC LOG (BACKGROUND CROP) ===");
                    Log.i("WallpaperDepthUtils", "bg bitmap: width=" + bitmap.getWidth() + ", height=" + bitmap.getHeight());
                    Log.i("WallpaperDepthUtils", "display: width=" + targetWidth + ", height=" + targetHeight + ", screenRatio=" + screenRatio + ", frameRatio=" + frameRatio + ", isRtl=" + isRtl);
                    Log.i("WallpaperDepthUtils", "wallpaperFrame: left=" + wallpaperFrame.left + ", top=" + wallpaperFrame.top + ", right=" + wallpaperFrame.right + ", bottom=" + wallpaperFrame.bottom);
                    Log.i("WallpaperDepthUtils", "visibleCrop: left=" + visibleCrop.left + ", top=" + visibleCrop.top + ", right=" + visibleCrop.right + ", bottom=" + visibleCrop.bottom);
                    Log.i("WallpaperDepthUtils", "==========================================================");

                    int cl = Math.max(0, Math.min(visibleCrop.left, bitmap.getWidth() - 1));
                    int ct = Math.max(0, Math.min(visibleCrop.top, bitmap.getHeight() - 1));
                    int cw = Math.min(visibleCrop.width(), bitmap.getWidth() - cl);
                    int ch = Math.min(visibleCrop.height(), bitmap.getHeight() - ct);
                    if (cw > 0 && ch > 0 && (cl > 0 || ct > 0
                            || cw < bitmap.getWidth() || ch < bitmap.getHeight())) {
                        Bitmap cropped = Bitmap.createBitmap(bitmap, cl, ct, cw, ch);
                        if (cropped != bitmap) {
                            bitmap.recycle();
                            return cropped;
                        }
                    }
                }
            }
        } catch (Exception e) {
            Log.w("WallpaperDepthUtils", "Failed to crop background bitmap to display", e);
        }
        return bitmap;
    }

    public void updateDepthWallpaper(boolean forced) {
        if (mLockScreenSubject != null && mLockScreenSubject.isAttachedToWindow()) {
            updateWallpaperZoomListener();
        }
        if (mLockScreenSubject == null || !isDWallpaperEnabled()) {
            return;
        }

        boolean pathChanged = mPreviousWallpaperPath != null
                && !mPreviousWallpaperPath.equals(mWallpaperSubjectPath);

        if (!mWallpaperLoaded || pathChanged || forced) {
            Log.d(
                    "WallpaperDepthUtils",
                    "updateDepthWallpaper: "
                            + (mWallpaperLoaded || forced
                            ? "update required"
                            : "first load"));

            if (mLoadWallpaperTask != null) mLoadWallpaperTask.cancelLoading();
            boolean keepLayers = mWallpaperLoaded && mLoadedBounds != null
                    && mLoadedBounds.equals(getDepthWallpaperBounds())
                    && java.util.Objects.equals(mLoadedSubjectPath, mWallpaperSubjectPath);
            if (!keepLayers) clearDepthWallpaper();
            mLoadWallpaperTask = new LoadWallpaperTask();
            mLoadWallpaperTask.execute();
            mPreviousWallpaperPath = mWallpaperSubjectPath;
        }

        updateDepthWallpaperVisibility();
    }

    private void clearDepthWallpaper() {
        if (mLoadWallpaperTask != null) {
            mLoadWallpaperTask.cancelLoading();
            mLoadWallpaperTask = null;
        }
        mWallpaperLoaded = false;
        mLoadedBounds = null;
        mLoadedSubjectPath = null;
        mLockScreenSubject.animate().cancel();
        mLockScreenSubject.setVisibility(View.GONE);
        mLockScreenSubject.setAlpha(1f);
        mLockScreenSubject.setBackground(null);
        mLockScreenBackground.animate().cancel();
        mLockScreenBackground.setVisibility(View.GONE);
        mLockScreenBackground.setAlpha(1f);
        mLockScreenBackground.setBackground(null);
        mWallpaperBitmap = null;
        mBackgroundBitmap = null;
        updateSpatialEffectActive();
    }

    private Rect getDepthWallpaperBounds() {
        WindowManager wm = mContext.getSystemService(WindowManager.class);
        if (wm != null) return new Rect(wm.getCurrentWindowMetrics().getBounds());
        DisplayMetrics metrics = mContext.getResources().getDisplayMetrics();
        return new Rect(0, 0, metrics.widthPixels, metrics.heightPixels);
    }

    private Bitmap loadSystemWallpaperBitmap() {
        WallpaperManager wm = WallpaperManager.getInstance(mContext);

        if (wm == null) {
            return null;
        }

        try {
            ParcelFileDescriptor pfd =
                    wm.getWallpaperFile(WallpaperManager.FLAG_LOCK);

            if (pfd != null) {
                Bitmap bmp = BitmapFactory.decodeFileDescriptor(
                        pfd.getFileDescriptor());
                pfd.close();

                if (bmp != null) {
                    return bmp;
                }
            }
        } catch (Exception ignored) {
        }

        try {
            ParcelFileDescriptor pfd =
                    wm.getWallpaperFile(WallpaperManager.FLAG_SYSTEM);

            if (pfd != null) {
                Bitmap bmp = BitmapFactory.decodeFileDescriptor(
                        pfd.getFileDescriptor());
                pfd.close();

                if (bmp != null) {
                    return bmp;
                }
            }
        } catch (Exception ignored) {
        }

        try {
            Drawable drawable = wm.getDrawable();

            if (drawable instanceof BitmapDrawable
                    && ((BitmapDrawable) drawable).getBitmap() != null) {
                return ((BitmapDrawable) drawable)
                        .getBitmap()
                        .copy(Bitmap.Config.ARGB_8888, false);
            }
        } catch (Exception ignored) {
        }

        try {
            File deFile = new File(
                    mContext.createDeviceProtectedStorageContext()
                            .getFilesDir(),
                    "wallpaper.jpg");

            if (deFile.exists()) {
                return BitmapFactory.decodeFile(
                        deFile.getAbsolutePath());
            }
        } catch (Exception ignored) {
        }

        return null;
    }

    private static final class WallpaperLayers {
        final Drawable background;
        final Drawable subject;

        WallpaperLayers(Drawable bg, Drawable fg) {
            this.background = bg;
            this.subject = fg;
        }
    }

    private class AmbientSubjectDrawable extends SpatialWallpaperDrawable {
        AmbientSubjectDrawable(Bitmap bitmap) {
            this(bitmap, null, 0, 0);
        }

        AmbientSubjectDrawable(Bitmap bitmap, float[] depth, int width, int height) {
            super(bitmap, depth, width, height);
        }

        @Override
        public void draw(Canvas canvas) {
            super.draw(canvas);
        }
    }

    private class LoadWallpaperTask
            extends AsyncTask<Void, Void, WallpaperLayers> {

        private final String mSubjectPath = mWallpaperSubjectPath;
        private final int mSubjectOffsetX = mOffsetX;
        private final int mSubjectOffsetY = mOffsetY;
        private final Rect mDisplayBounds;
        private final float mDensity;
        private final boolean mSpatial;
        private final int mWallpaperId;
        private volatile ParcelFileDescriptor mSpatialDescriptor;
        private volatile boolean mPreviewPublished;

        LoadWallpaperTask() {
            mDisplayBounds = getDepthWallpaperBounds();
            mDensity = mContext.getResources().getDisplayMetrics().density;
            mSpatial = mSpatialEffectEnabled;
            WallpaperManager manager = WallpaperManager.getInstance(mContext);
            mWallpaperId = manager != null ? manager.getWallpaperId(WallpaperManager.FLAG_LOCK) : 0;
        }

        void cancelLoading() {
            cancel(false);
            ParcelFileDescriptor descriptor = mSpatialDescriptor;
            if (descriptor != null) {
                try {
                    descriptor.closeWithError("Spatial request superseded");
                } catch (java.io.IOException ignored) { }
            }
        }

        private SpatialWallpaperScene loadSpatialScene() {
            if (!mSpatial || isCancelled()) return null;
            try {
                mSpatialDescriptor = mContext.getContentResolver().openFileDescriptor(
                        SpatialWallpaperScene.request(mSubjectPath, mWallpaperId,
                                mDisplayBounds.width(), mDisplayBounds.height(), mDensity,
                                mSubjectOffsetX, mSubjectOffsetY), "r");
                if (mSpatialDescriptor == null) return null;
                if (isCancelled()) {
                    mSpatialDescriptor.closeWithError("Spatial request superseded");
                    return null;
                }
                return SpatialWallpaperScene.read(mSpatialDescriptor);
            } catch (Exception e) {
                if (!isCancelled()) Log.w("WallpaperDepthUtils", "Spatial scene unavailable; using still layers", e);
                return null;
            } finally {
                ParcelFileDescriptor descriptor = mSpatialDescriptor;
                mSpatialDescriptor = null;
                if (descriptor != null) {
                    try {
                        descriptor.close();
                    } catch (java.io.IOException ignored) { }
                }
            }
        }

        private void publishStillPreview(Bitmap bitmap) {
            if (!mSpatial) return;
            mMainHandler.post(() -> {
                if (mLoadWallpaperTask != this || isCancelled() || mWallpaperLoaded) return;
                mPreviewPublished = true;
                mLockScreenSubject.setBackground(new AmbientSubjectDrawable(bitmap));
                mLockScreenSubject.getBackground().setAlpha(mDWallOpacity);
                mLockScreenBackground.setBackground(null);
                applyBottomFade();
                applyFadeCurve();
                applyBottomInset();
                mWallpaperLoaded = true;
                mLoadedBounds = new Rect(mDisplayBounds);
                mLoadedSubjectPath = mSubjectPath;
                updateDepthWallpaperVisibility();
            });
        }
        @Override
        protected WallpaperLayers doInBackground(Void... voids) {
            try {
                Log.d(
                        "LoadWallpaperTask",
                        "Wallpaper path: " + mSubjectPath);

                Bitmap bitmap =
                        BitmapFactory.decodeFile(mSubjectPath);

                if (bitmap == null) {
                    Log.d(
                            "LoadWallpaperTask",
                            "Failed to decode bitmap from file");
                    return null;
                }

                Bitmap resizedBitmap =
                        getResizedBitmap(bitmap, mSubjectOffsetX, mSubjectOffsetY);

                Log.i("WallpaperDepthUtils", "=== LOAD SUBJECT DIAGNOSTIC ===");
                Log.i("WallpaperDepthUtils", "subject raw file: width=" + bitmap.getWidth() + ", height=" + bitmap.getHeight());
                Log.i("WallpaperDepthUtils", "subject resized: width=" + (resizedBitmap != null ? resizedBitmap.getWidth() : 0)
                        + ", height=" + (resizedBitmap != null ? resizedBitmap.getHeight() : 0)
                        + ", mOffsetX=" + mSubjectOffsetX + ", mOffsetY=" + mSubjectOffsetY);
                Log.i("WallpaperDepthUtils", "===============================");
                if (bitmap != resizedBitmap) bitmap.recycle();

                if (resizedBitmap == null) {
                    Log.d(
                            "LoadWallpaperTask",
                            "Failed to decode resized bitmap from file");
                    return null;
                }

                if (mWallpaperBitmap != null) {
                    mWallpaperBitmap = null;
                }

                mWallpaperBitmap = resizedBitmap;
                publishStillPreview(resizedBitmap);
                SpatialWallpaperScene scene = loadSpatialScene();
                if (isCancelled()) {
                    if (!mPreviewPublished) resizedBitmap.recycle();
                    if (scene != null) scene.background.recycle();
                    return null;
                }
                if (scene != null) {
                    SpatialWallpaperDrawable background = new SpatialWallpaperDrawable(
                            scene.background, scene.backgroundDepth, scene.depthWidth,
                            scene.depthHeight);
                    background.setSubjectUnderlay(resizedBitmap, scene.subjectDepth,
                            scene.depthWidth, scene.depthHeight);
                    return new WallpaperLayers(background, new AmbientSubjectDrawable(
                            resizedBitmap, scene.subjectDepth, scene.depthWidth, scene.depthHeight));
                }

                Drawable bitmapDrawable = new AmbientSubjectDrawable(resizedBitmap);

                Drawable backgroundDrawable = null;
                Bitmap bgRaw = loadSystemWallpaperBitmap();

                if (bgRaw != null) {
                    bgRaw = cropToDisplay(bgRaw);
                    Bitmap resizedBg =
                            getResizedBitmap(
                                    bgRaw,
                                    mSubjectOffsetX,
                                    mSubjectOffsetY);

                    if (resizedBg != null) {
                        if (mBackgroundBitmap != null) {
                            mBackgroundBitmap = null;
                        }

                        mBackgroundBitmap = resizedBg;

                        backgroundDrawable =
                                new BitmapDrawable(
                                        mContext.getResources(),
                                        mBackgroundBitmap);

                        backgroundDrawable.setAlpha(255);
                    }
                }

                return new WallpaperLayers(
                        backgroundDrawable,
                        bitmapDrawable);

            } catch (OutOfMemoryError e) {
                Log.e(
                        "LoadWallpaperTask",
                        "Out of memory error",
                        e);
                return null;

            } catch (Exception e) {
                Log.e(
                        "LoadWallpaperTask",
                        "Error loading wallpaper",
                        e);
                return null;
            }
        }

        @Override
        protected void onPostExecute(WallpaperLayers layers) {
            if (layers == null
                    || layers.subject == null
                    || mLoadWallpaperTask != this) {
                Log.d(
                        "LoadWallpaperTask",
                        "decodeFile returned nothing, skipping "
                                + "application of subject as background");
                if (mLoadWallpaperTask == this) {
                    mLoadWallpaperTask = null;
                    if (!mPreviewPublished) mWallpaperLoaded = false;
                }
                return;
            }

            mLoadWallpaperTask = null;
            mLockScreenBackground.setBackground(layers.background);
            mLockScreenSubject.setBackground(layers.subject);
            layers.subject.setAlpha(mDWallOpacity);
            applyBottomFade();
            applyFadeCurve();
            applyBottomInset();
            mWallpaperLoaded = true;
            mLoadedBounds = new Rect(mDisplayBounds);
            mLoadedSubjectPath = mSubjectPath;
            updateDepthWallpaperVisibility();
            updateSpatialEffectActive();
            mSpatialEffectController.onLayersChanged();
        }

        @Override
        protected void onCancelled() {
            super.onCancelled();
            if (mLoadWallpaperTask == this) {
                mLoadWallpaperTask = null;
                if (!mPreviewPublished) mWallpaperLoaded = false;
            }
        }
    }

    public void onDetachedFromWindow() {
        unregisterWallpaperZoomListener();
        if (mTunableRegistered && mTunerService != null) {
            mTunerService.removeTunable(mTunable);
            mTunableRegistered = false;
        }
        mSpatialEffectController.destroy();
        mWallpaperBitmap = null;
        mBackgroundBitmap = null;
    }
}
