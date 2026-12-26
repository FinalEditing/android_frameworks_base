/*
 * Copyright (C) 2026 The PenguinOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.internal.penguin.glass;

import android.content.res.TypedArray;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeProvider;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class ComposeTabBar {
    private static final float SIDE_MARGIN_DP = 16f;
    private static final float SIDE_MARGIN_COMPACT_DP = 12f;
    private static final float VERTICAL_INSET_DP = 2f;
    private static final float DIVIDER_TRIM_DP = 1.5f;
    private static final int MAX_NODES = 400;
    private static final long HIDE_DELAY_MS = 150;
    private static final long POLL_MS = 300;
    private static final String KEY_SHADER = ""
            + "uniform shader content;\n"
            + "uniform float2 ref;\n"
            + "uniform float3 indicator;\n"
            + "half4 main(float2 p) {\n"
            + "  half4 c = content.eval(p);\n"
            + "  half4 k = content.eval(float2(ref.x, p.y));\n"
            + "  float d = distance(float3(c.rgb), float3(k.rgb));\n"
            + "  if (indicator.z > 0.0 && abs(p.y - indicator.y) < indicator.z) {\n"
            + "    float3 i = float3(content.eval(indicator.xy).rgb);\n"
            + "    float3 b = float3(k.rgb);\n"
            + "    float3 e = i - b;\n"
            + "    float t = clamp(dot(float3(c.rgb) - b, e) / max(dot(e, e), 1e-4), 0.0, 1.0);\n"
            + "    d = min(d, distance(float3(c.rgb), b + e * t));\n"
            + "  }\n"
            + "  return c * half(smoothstep(0.05, 0.16, d));\n"
            + "}\n";

    final View mView;
    private final GlassStyle mStyle;
    private final int mBarId;
    private final float mDensity;
    private final Mask mMask = new Mask();
    private final Rect mBar = new Rect();
    private final ViewGroup mHost;
    // Sorted visually left-to-right to keep LTR and Arabic RTL aligned with actual tab centers.
    private final int[] mTabIds;
    private final Rect[] mTabRects;
    private final boolean mFloat;
    private int mShift;
    private int mOriginalHeight;
    private int mBaseHeight;
    private boolean mOwned;
    private int mSelected = -1;
    private long mHiddenSince;
    private Runnable mPoll;
    private final Runnable mRecheck = this::recheck;
    private final LiquidMotion mMotion = new LiquidMotion(78f / 56f, () -> mMask.invalidateSelf());

    private ComposeTabBar(View view, int barId, Rect bar, int[] tabIds, Rect[] tabRects,
            boolean floatOver) {
        mView = view;
        mBarId = barId;
        mTabIds = tabIds;
        mTabRects = tabRects;
        mDensity = view.getResources().getDisplayMetrics().density;
        mStyle = GlassStyle.read(view.getContext());
        mBar.set(bar);
        mHost = view.getParent() instanceof ViewGroup g ? g : null;
        if (mHost != null) {
            mMask.setBounds(0, 0, mHost.getWidth(), mHost.getHeight());
            mHost.getOverlay().add(mMask);
        }
        mMotion.setMax(Math.max(tabIds.length - 1, 0));
        int shift = mHost != null ? mHost.getHeight() - (view.getTop() + bar.top) : 0;
        // Floating grows the host by the bar height so the app lays the bar below the screen.
        mFloat = floatOver && mHost != null && mHost.getLayoutParams() != null
                && mHost.getParent() instanceof ViewGroup parent
                && mHost.getLayoutParams().height != ViewGroup.LayoutParams.WRAP_CONTENT
                && parent.getLayoutParams() != null
                && parent.getLayoutParams().height != ViewGroup.LayoutParams.WRAP_CONTENT
                && shift > 0 && shift <= bar.height() + 200 * mDensity;
        if (mFloat) {
            mShift = shift;
            mOriginalHeight = mHost.getLayoutParams().height;
            mBaseHeight = mHost.getHeight();
            setHeight(mHost.getHeight() + mShift);
        }
    }

    private void setHeight(int height) {
        if (mHost == null) return;
        ViewGroup.LayoutParams lp = mHost.getLayoutParams();
        if (lp == null || lp.height == height) return;
        lp.height = height;
        mHost.setLayoutParams(lp);
    }

    void setPoll(Runnable poll) {
        mPoll = poll;
    }

    private void recheck() {
        if (mPoll != null) mPoll.run();
        else mView.requestLayout();
    }

    void remove() {
        mMotion.cancel();
        mView.removeCallbacks(mRecheck);
        if (mHost != null) mHost.getOverlay().remove(mMask);
        if (mFloat) setHeight(mOriginalHeight);
    }

    boolean onTouch(MotionEvent ev) {
        if (!mFloat) return false;
        RectF capsule = mMask.mCapsuleInWindow;
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mOwned = !capsule.isEmpty() && capsule.contains(ev.getX(), ev.getY());
                if (mOwned && mSelected >= 0) mMotion.pressDown();
                return mOwned;
            case MotionEvent.ACTION_UP:
                if (!mOwned) return false;
                mOwned = false;
                int count = mTabIds.length;
                if (count > 0 && capsule.contains(ev.getX(), ev.getY())) {
                    int index = hitTabIndex(ev.getX() - capsule.left, capsule.width());
                    AccessibilityNodeProvider provider = mView.getAccessibilityNodeProvider();
                    if (provider != null) {
                        provider.performAction(mTabIds[index],
                                AccessibilityNodeInfo.ACTION_CLICK, null);
                    }
                    if (mSelected >= 0 && index != mSelected) {
                        mSelected = index;
                        mMotion.animateToValue(index);
                    }
                }
                mMotion.release();
                return true;
            case MotionEvent.ACTION_CANCEL:
                boolean owned = mOwned;
                mOwned = false;
                if (owned) mMotion.release();
                return owned;
            default:
                return mOwned;
        }
    }

    private int hitTabIndex(float localX, float capsuleWidth) {
        int count = mTabIds.length;
        float barW = Math.max(mBar.width(), 1);
        float scale = capsuleWidth / barW;
        int best = 0;
        float bestDist = Float.MAX_VALUE;
        for (int i = 0; i < count; i++) {
            float left = (mTabRects[i].left - mBar.left) * scale;
            float right = (mTabRects[i].right - mBar.left) * scale;
            if (localX >= left && localX <= right) return i;
            float d = Math.abs(localX - (left + right) / 2f);
            if (d < bestDist) {
                bestDist = d;
                best = i;
            }
        }
        return best;
    }

    boolean update() {
        if (mHost == null || mView.getParent() != mHost || !mView.isShown()) return false;
        AccessibilityNodeProvider provider = mView.getAccessibilityNodeProvider();
        if (provider == null) return false;
        AccessibilityNodeInfo node = provider.createAccessibilityNodeInfo(mBarId);
        if (node == null || (!mFloat && !node.isVisibleToUser())) return false;
        Rect live = boundsInView(mView, node);
        if (live.height() > 160 * mDensity || live.width() < mView.getWidth() * 0.9f) {
            return false;
        }
        if (mFloat) {
            int base = ((ViewGroup) mHost.getParent()).getHeight() - mHost.getTop();
            View root = mHost.getRootView();
            if (root != null && root.getHeight() > 0) {
                mHost.getLocationInWindow(sLocation);
                base = Math.min(base, root.getHeight() - sLocation[1]);
            }
            if (base > 0 && base <= mBaseHeight + 4 * mShift) {
                mBaseHeight = base;
                setHeight(base + mShift);
            } else if (base > 0) {
                return false;
            }
        }
        boolean hasSelection = updateSelection(provider);
        Rect bar = mFloat ? mBar : live;
        if (!bar.equals(mBar)) {
            mBar.set(bar);
            mMask.invalidateSelf();
        }
        long now = SystemClock.uptimeMillis();
        long next = POLL_MS;
        if (mFloat && !hasSelection) {
            if (mHiddenSince == 0) mHiddenSince = now;
            long left = HIDE_DELAY_MS - (now - mHiddenSince);
            if (left <= 0) return false;
            next = Math.max(left, 16);
        } else {
            mHiddenSince = 0;
        }
        mView.removeCallbacks(mRecheck);
        mView.postDelayed(mRecheck, next);

        if (mMask.getBounds().width() != mHost.getWidth()
                || mMask.getBounds().height() != mHost.getHeight()) {
            mMask.setBounds(0, 0, mHost.getWidth(), mHost.getHeight());
        }
        return true;
    }

    private boolean updateSelection(AccessibilityNodeProvider provider) {
        int selected = -1;
        for (int i = 0; i < mTabIds.length; i++) {
            AccessibilityNodeInfo tab = provider.createAccessibilityNodeInfo(mTabIds[i]);
            if (tab != null && tab.isSelected()) {
                selected = i;
                break;
            }
        }
        if (selected < 0) return false;
        if (selected != mSelected) {
            if (mSelected < 0) mMotion.snapTo(selected);
            else if (!mOwned) mMotion.animateToValue(selected);
            mSelected = selected;
            mMask.invalidateSelf();
        }
        return true;
    }

    static ComposeTabBar find(View view, boolean floatOver) {
        AccessibilityNodeProvider provider = view.getAccessibilityNodeProvider();
        if (provider == null || view.getWidth() == 0) return null;
        AccessibilityNodeInfo root =
                provider.createAccessibilityNodeInfo(AccessibilityNodeProvider.HOST_VIEW_ID);
        if (root == null) return null;
        float density = view.getResources().getDisplayMetrics().density;
        int[] budget = {MAX_NODES};
        int[] found = {AccessibilityNodeProvider.HOST_VIEW_ID};
        Rect bar = new Rect();
        List<Integer> tabs = new ArrayList<>();
        List<Rect> tabRects = new ArrayList<>();
        if (!search(view, provider, root, density, budget, found, bar, tabs, tabRects)) return null;
        // Sort left-to-right so LTR and Arabic RTL map directly to measured screen bounds.
        Integer[] order = new Integer[tabs.size()];
        for (int i = 0; i < order.length; i++) order[i] = i;
        java.util.Arrays.sort(order, Comparator.comparingInt(i -> tabRects.get(i).left));
        int[] sortedIds = new int[order.length];
        Rect[] sortedRects = new Rect[order.length];
        for (int i = 0; i < order.length; i++) {
            sortedIds[i] = tabs.get(order[i]);
            sortedRects[i] = tabRects.get(order[i]);
        }
        return new ComposeTabBar(view, found[0], bar, sortedIds, sortedRects, floatOver);
    }

    private static boolean search(View view, AccessibilityNodeProvider provider,
            AccessibilityNodeInfo node, float density, int[] budget, int[] found, Rect bar,
            List<Integer> tabs, List<Rect> tabRects) {
        for (int i = 0; i < node.getChildCount() && budget[0] > 0; i++) {
            int id = AccessibilityNodeInfo.getVirtualDescendantId(node.getChildId(i));
            AccessibilityNodeInfo child = provider.createAccessibilityNodeInfo(id);
            budget[0]--;
            if (child == null || !child.isVisibleToUser()) continue;
            Rect r = boundsInView(view, child);
            if (r.bottom < view.getHeight() - 56 * density) continue;
            if (isBar(view, provider, child, r, density, tabs, tabRects)) {
                found[0] = id;
                bar.set(r);
                return true;
            }
            if (search(view, provider, child, density, budget, found, bar, tabs, tabRects)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isBar(View view, AccessibilityNodeProvider provider,
            AccessibilityNodeInfo node, Rect r, float density,
            List<Integer> tabs, List<Rect> tabRects) {
        tabs.clear();
        tabRects.clear();
        int w = view.getWidth();
        if (r.width() < w * 0.9f || r.height() < 40 * density || r.height() > 160 * density) {
            return false;
        }
        if (r.bottom < view.getHeight() - 120 * density) return false;
        int selected = 0;
        for (int i = 0; i < node.getChildCount(); i++) {
            int id = AccessibilityNodeInfo.getVirtualDescendantId(node.getChildId(i));
            AccessibilityNodeInfo child = provider.createAccessibilityNodeInfo(id);
            if (child == null || !child.isVisibleToUser()) continue;
            Rect c = boundsInView(view, child);
            if (!(child.isClickable() || child.isSelected()) || c.width() < w * 0.12f
                    || c.height() < r.height() * 0.6f) {
                continue;
            }
            tabs.add(id);
            tabRects.add(c);
            if (child.isSelected()) selected++;
        }
        if (tabs.size() < 2 || tabs.size() > 6 || selected != 1) return false;
        // Verify horizontal non-overlap regardless of LTR or RTL child order.
        List<Rect> sorted = new ArrayList<>(tabRects);
        sorted.sort(Comparator.comparingInt(a -> a.left));
        int tol = Math.round(4f * density);
        for (int i = 1; i < sorted.size(); i++) {
            if (sorted.get(i).left < sorted.get(i - 1).right - tol) return false;
        }
        return true;
    }

    private static final int[] sLocation = new int[2];

    private static Rect boundsInView(View view, AccessibilityNodeInfo node) {
        Rect r = new Rect();
        node.getBoundsInScreen(r);
        view.getLocationOnScreen(sLocation);
        r.offset(-sLocation[0], -sLocation[1]);
        return r;
    }

    private final class Mask extends Drawable {
        private final Paint mPage = new Paint();
        private final Paint mShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mCapsule = new RectF();
        private final Path mPath = new Path();
        private Bitmap mShadowBitmap;
        private float mShadowW;
        private float mShadowH;
        private final RectF mBarF = new RectF();
        private final RenderNode mGlassNode = new RenderNode("ComposeTabBarGlass");
        private final RenderNode mTabsNode = new RenderNode("ComposeTabBarTabs");
        private final LiquidGlass mGlass = new LiquidGlass();
        private final Paint mDot = new Paint();
        private final RectF mSource = new RectF();
        private final RectF mPill = new RectF();
        private RuntimeShader mKey;
        private int mGlassKey;
        final RectF mCapsuleInWindow = new RectF();
        private final int[] mHostLocation = new int[2];
        private int mPageColor;
        private boolean mPageResolved;

        private float dp(float v) {
            return v * mDensity;
        }

        private float sideMargin() {
            return dp(mTabIds.length >= 5 ? SIDE_MARGIN_COMPACT_DP : SIDE_MARGIN_DP);
        }

        @Override
        public void draw(Canvas canvas) {
            if (mBar.isEmpty() || !canvas.isHardwareAccelerated()) return;
            if (mFloat) {
                drawFloating(canvas);
                return;
            }
            float ox = mView.getLeft();
            float oy = mView.getTop();
            mBarF.set(mBar);
            mBarF.offset(ox, oy);
            float side = sideMargin();
            float inset = dp(VERTICAL_INSET_DP);
            mCapsule.set(mBarF.left + side, mBarF.top + inset, mBarF.right - side,
                    mBarF.bottom - inset);
            if (mCapsule.isEmpty()) return;
            float r = mCapsule.height() / 2f;
            int page = pageColor();
            boolean dark = isDark(page);

            mPage.setColor(page);
            canvas.drawRect(mBarF.left, mBarF.top, mBarF.right, oy + mView.getHeight(), mPage);
            mPath.reset();
            mPath.addRoundRect(mCapsule, r, r, Path.Direction.CW);
            canvas.save();
            canvas.clipOutPath(mPath);
            drawShadow(canvas, dark);
            canvas.restore();

            float trimTop = mBarF.height() >= dp(48f) ? dp(DIVIDER_TRIM_DP) : 0f;
            float scale = mCapsule.width() / mBarF.width();
            canvas.save();
            canvas.clipPath(mPath);
            canvas.translate(mCapsule.centerX(), mCapsule.centerY());
            canvas.scale(scale, scale);
            canvas.translate(-mBarF.centerX(), -mBarF.centerY());
            canvas.clipRect(mBarF.left, mBarF.top + trimTop, mBarF.right, mBarF.bottom);
            canvas.drawRenderNode(mView.updateDisplayListIfDirty());
            canvas.restore();

            mStyle.drawRim(canvas, mCapsule, dark, mDensity);
        }

        private void drawFloating(Canvas canvas) {
            float ox = mView.getLeft();
            float oy = mView.getTop();
            float sourceTop = oy + mView.getHeight() - mShift;
            float trimTop = mBar.height() >= dp(48f) ? dp(DIVIDER_TRIM_DP) : 0f;
            mSource.set(mBar.left + ox, sourceTop + trimTop, mBar.right + ox,
                    sourceTop + mBar.height());
            float barTop = sourceTop - mShift;
            mBarF.set(mBar.left + ox, barTop, mBar.right + ox, barTop + mBar.height());
            float side = sideMargin();
            float inset = dp(VERTICAL_INSET_DP);
            mCapsule.set(mBarF.left + side, mBarF.top + inset, mBarF.right - side,
                    mBarF.bottom - inset);
            if (mCapsule.isEmpty() || mSource.isEmpty()) return;
            mHost.getLocationInWindow(mHostLocation);
            mCapsuleInWindow.set(mCapsule);
            mCapsuleInWindow.offset(mHostLocation[0], mHostLocation[1]);
            float r = mCapsule.height() / 2f;
            boolean dark = isDark(pageColor());

            mPath.reset();
            mPath.addRoundRect(mCapsule, r, r, Path.Direction.CW);
            canvas.save();
            canvas.clipOutPath(mPath);
            drawShadow(canvas, dark);
            canvas.restore();

            int left = Math.round(mCapsule.left);
            int top = Math.round(mCapsule.top);
            int w = Math.max(1, Math.round(mCapsule.width()));
            int h = Math.max(1, Math.round(mCapsule.height()));
            int key = (w * 31 + h) * 2 + (dark ? 1 : 0);
            if (key != mGlassKey) {
                mGlassKey = key;
                mGlass.setShape(0f, 0f, w, h, h / 2f)
                        .setLens(mStyle.lensDepth(mDensity), mStyle.lensDepth(mDensity), 0f)
                        .setLook(mStyle.blurRadius(mDensity), 1.2f, mStyle.rim(dark),
                                mStyle.wash(dark));
                mGlassNode.setBackdropRenderEffect(mGlass.build());
            }
            mGlassNode.setPosition(left, top, left + w, top + h);
            Canvas g = mGlassNode.beginRecording(w, h);
            mDot.setColor(0x01000000);
            g.drawRect(0f, 0f, 1f, 1f, mDot);
            mGlassNode.endRecording();
            canvas.drawRenderNode(mGlassNode);

            float scale = mCapsule.width() / mSource.width();
            mTabsNode.setPosition(left, top, left + w, top + h);
            Canvas c = mTabsNode.beginRecording(w, h);
            c.translate(mCapsule.centerX() - left, mCapsule.centerY() - top);
            c.scale(scale, scale);
            c.translate(-mSource.centerX(), -mSource.centerY());
            c.clipRect(mSource);
            c.drawRenderNode(mView.updateDisplayListIfDirty());
            mTabsNode.endRecording();
            if (mKey == null) mKey = new RuntimeShader(KEY_SHADER);
            mKey.setFloatUniform("ref", dp(3f), h / 2f);
            if (mSelected >= 0 && mSelected < mTabRects.length) {
                Rect sel = mTabRects[mSelected];
                float iconX = sel.exactCenterX() + ox;
                float x = (iconX - dp(14f) - mSource.centerX()) * scale + mCapsule.centerX() - left;
                float y = (mSource.top + mSource.height() * 0.35f - mSource.centerY()) * scale
                        + mCapsule.centerY() - top;
                mKey.setFloatUniform("indicator", x, y, dp(24f) * scale);
            } else {
                mKey.setFloatUniform("indicator", 0f, 0f, 0f);
            }
            mTabsNode.setRenderEffect(RenderEffect.createRuntimeShaderEffect(mKey, "content"));
            canvas.save();
            canvas.clipPath(mPath);
            drawPill(canvas, dark);
            canvas.drawRenderNode(mTabsNode);
            canvas.restore();

            mStyle.drawRim(canvas, mCapsule, dark, mDensity);
        }

        private void drawPill(Canvas canvas, boolean dark) {
            float v = mMotion.value();
            if (mSelected < 0 || Float.isNaN(v) || mTabIds.length == 0) return;
            float inner = dp(4f);
            float scale = mCapsule.width() / Math.max(mBarF.width(), 1f);
            float clamped = Math.max(0f, Math.min(mTabIds.length - 1, v));
            int i0 = (int) Math.floor(clamped);
            int i1 = Math.min(mTabIds.length - 1, i0 + 1);
            float t = clamped - i0;
            float cx0 = mCapsule.left + (mTabRects[i0].exactCenterX() - mBar.left) * scale;
            float cx1 = mCapsule.left + (mTabRects[i1].exactCenterX() - mBar.left) * scale;
            float w0 = mTabRects[i0].width() * scale;
            float w1 = mTabRects[i1].width() * scale;
            float cx = cx0 + (cx1 - cx0) * t;
            float baseW = w0 + (w1 - w0) * t;
            float speed = Math.max(-0.2f, Math.min(0.2f, mMotion.velocity() / 10f));
            float w = Math.min(mCapsule.width() - 2f * inner,
                    baseW * mMotion.scaleX() / (1f - speed * 0.75f));
            float h = (mCapsule.height() - 2f * inner) * mMotion.scaleY() * (1f - speed * 0.25f);
            float left = Math.max(mCapsule.left + inner,
                    Math.min(mCapsule.right - inner - w, cx - w / 2f));
            mPill.set(left, mCapsule.centerY() - h / 2f, left + w, mCapsule.centerY() + h / 2f);
            mStyle.drawNavigator(canvas, mPill, mMotion.press(), dark, mDensity);
        }

        private void drawShadow(Canvas canvas, boolean dark) {
            float pad = dp(10f) * 2f;
            if (mShadowBitmap == null || mShadowW != mCapsule.width()
                    || mShadowH != mCapsule.height()) {
                mShadowW = mCapsule.width();
                mShadowH = mCapsule.height();
                int bw = Math.max(1, Math.round(mShadowW + 2 * pad));
                int bh = Math.max(1, Math.round(mShadowH + 2 * pad));
                mShadowBitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ALPHA_8);
                Canvas c = new Canvas(mShadowBitmap);
                mShadow.setMaskFilter(new BlurMaskFilter(dp(10f), BlurMaskFilter.Blur.OUTER));
                mShadow.setColor(0xFF000000);
                float r = mShadowH / 2f;
                c.drawRoundRect(pad, pad, pad + mShadowW, pad + mShadowH, r, r, mShadow);
                mShadow.setMaskFilter(null);
            }
            mShadow.setColor(dark ? 0x40000000 : 0x1F000000);
            canvas.drawBitmap(mShadowBitmap, mCapsule.left - pad, mCapsule.top - pad, mShadow);
        }

        private int pageColor() {
            if (!mPageResolved) {
                mPageResolved = true;
                TypedArray a = mView.getContext().obtainStyledAttributes(
                        new int[] {android.R.attr.colorBackground});
                mPageColor = a.getColor(0, 0xFFFFFFFF) | 0xFF000000;
                a.recycle();
            }
            return mPageColor;
        }

        private boolean isDark(int color) {
            return android.graphics.Color.luminance(color) < 0.4f;
        }

        @Override
        public void setAlpha(int alpha) {}

        @Override
        public void setColorFilter(ColorFilter colorFilter) {}

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
