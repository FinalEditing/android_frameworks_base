/*
 * Copyright (C) 2026 The PenguinOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.internal.penguin.glass;

import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderNode;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;
import android.widget.Checkable;
import android.widget.ImageView;
import android.widget.TextView;

import com.android.internal.dynamicanimation.animation.FloatValueHolder;
import com.android.internal.dynamicanimation.animation.SpringAnimation;
import com.android.internal.dynamicanimation.animation.SpringForce;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.WeakHashMap;

final class LiquidTabBar implements ViewTreeObserver.OnPreDrawListener,
        View.OnLayoutChangeListener {

    private static final float SIDE_MARGIN_DP = 16f;
    private static final float SIDE_MARGIN_COMPACT_DP = 12f;
    private static final float INNER_PADDING_DP = 4f;
    private static final float HEIGHT_DP = 64f;
    private static final float MIN_TAB_WIDTH_DP = 44f;
    private static final float PRESSED_SCALE = 78f / 56f;

    final ViewGroup mBar;
    private final GlassStyle mStyle;
    private final float mDensity;
    private final LiquidGlass mGlass = new LiquidGlass();
    private final Pill mPill = new Pill();
    private Drawable mOriginalBackground;
    private final float mOriginalElevation;
    private final android.view.ViewOutlineProvider mOriginalOutline;
    private final Drawable mOriginalForeground;

    private final List<ViewGroup> mWrappers = new ArrayList<>();
    private final List<Drawable> mWrapperBackgrounds = new ArrayList<>();
    private final List<Drawable> mWrapperForegrounds = new ArrayList<>();
    private final List<Float> mWrapperElevations = new ArrayList<>();
    private final HashMap<View, Float> mHiddenDividers = new HashMap<>();

    private final LiquidMotion mMotion = new LiquidMotion(PRESSED_SCALE, this::onMotion);
    private final Lens mLens = new Lens();

    private final FloatValueHolder mOffset = new FloatValueHolder();
    private final SpringAnimation mOffsetSpring = new SpringAnimation(mOffset);
    private final float mTouchSlop;
    private boolean mDragging;
    private boolean mMoved;
    private float mDownX;
    private float mLastX;

    private final RectF mCapsule = new RectF();
    private final RectF mSpan = new RectF();
    private final Rect mTmp = new Rect();
    private final int[] mWindowLocation = new int[2];

    private ViewGroup mItems;
    // Visually sorted left-to-right tabs and their measured bounds in mBar coordinates.
    private final List<View> mSortedTabs = new ArrayList<>();
    private final List<RectF> mTabRects = new ArrayList<>();
    private int mSelected = -1;
    private int mItemCount;
    private boolean mDark;
    private boolean mSpanFound;
    private int mAddedPadding;
    private int mLastGlassKey;
    private float mSideMarginDp = SIDE_MARGIN_DP;

    private final List<View[]> mTabParts = new ArrayList<>();
    private final WeakHashMap<ImageView, ColorStateList> mOrigTint = new WeakHashMap<>();
    private final WeakHashMap<TextView, ColorStateList> mOrigText = new WeakHashMap<>();

    private ViewGroup mInsetItems;
    private int mItemsMarginStart;
    private int mItemsMarginEnd;

    LiquidTabBar(ViewGroup bar) {
        mBar = bar;
        mDensity = bar.getResources().getDisplayMetrics().density;
        mStyle = GlassStyle.read(bar.getContext());
        mOriginalBackground = bar.getBackground();
        mOriginalElevation = bar.getElevation();
        mOriginalOutline = bar.getOutlineProvider();
        mOriginalForeground = bar.getForeground();
        mTouchSlop = ViewConfiguration.get(bar.getContext()).getScaledTouchSlop();
        mOffsetSpring.setSpring(new SpringForce().setDampingRatio(1f).setStiffness(300f));
        mOffsetSpring.setMinimumVisibleChange(0.5f);
        mOffsetSpring.addUpdateListener((anim, value, velocity) -> onMotion());

        bar.setBackground(mPill);
        bar.setForeground(mLens);
        bar.setElevation(0f);
        bar.setOutlineProvider(null);
        bar.addOnLayoutChangeListener(this);
        bar.getViewTreeObserver().addOnPreDrawListener(this);
        restyleMaterialItems();
        clearWrappers();
        relayout();
    }

    private void clearWrappers() {
        ViewParent p = mBar.getParent();
        while (p instanceof ViewGroup parent && mWrappers.size() < 3
                && parent.getParent() instanceof ViewGroup
                && parent.getHeight() > 0
                && parent.getHeight() <= mBar.getHeight() + dp(28f)) {
            mWrappers.add(parent);
            mWrapperBackgrounds.add(parent.getBackground());
            mWrapperForegrounds.add(parent.getForeground());
            mWrapperElevations.add(parent.getElevation());
            parent.setBackground(null);
            if (isBorderOrFlatDrawable(parent.getForeground())) {
                parent.setForeground(null);
            }
            parent.setElevation(0f);
            p = parent.getParent();
        }
    }

    private static boolean isBorderOrFlatDrawable(Drawable d) {
        return d instanceof ColorDrawable
                || d instanceof GradientDrawable
                || d instanceof LayerDrawable;
    }

    private void restoreWrappers() {
        for (int i = 0; i < mWrappers.size(); i++) {
            mWrappers.get(i).setBackground(mWrapperBackgrounds.get(i));
            mWrappers.get(i).setForeground(mWrapperForegrounds.get(i));
            mWrappers.get(i).setElevation(mWrapperElevations.get(i));
        }
        mWrappers.clear();
        mWrapperBackgrounds.clear();
        mWrapperForegrounds.clear();
        mWrapperElevations.clear();
    }

    private void hideHairlineDividers() {
        int bw = mBar.getWidth();
        if (bw <= 0) return;
        float maxH = (float) Math.ceil(3f * mDensity);
        float edgeTol = dp(6f);

        hideDividerChildren(mBar, bw, maxH, edgeTol, 0);
        for (int i = 0; i < mWrappers.size(); i++) {
            hideDividerChildren(mWrappers.get(i), bw, maxH, edgeTol, 0);
        }
    }

    private void hideDividerChildren(ViewGroup group, int bw, float maxH, float edgeTol, int depth) {
        if (depth > 2) return;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            int ch = child.getHeight();
            if (ch > 0 && ch <= maxH && child.getWidth() >= bw * 0.85f) {
                mTmp.set(0, 0, child.getWidth(), ch);
                try {
                    group.offsetDescendantRectToMyCoords(child, mTmp);
                } catch (IllegalArgumentException e) {
                    continue;
                }
                if (mTmp.top <= edgeTol || Math.abs(group.getHeight() - mTmp.bottom) <= edgeTol) {
                    if (!mHiddenDividers.containsKey(child)) {
                        mHiddenDividers.put(child, child.getAlpha());
                    }
                    if (child.getAlpha() != 0f) child.setAlpha(0f);
                }
            } else if (child instanceof ViewGroup g && ch > maxH && g.getWidth() >= bw * 0.85f) {
                hideDividerChildren(g, bw, maxH, edgeTol, depth + 1);
            }
        }
    }

    private void restoreDividers() {
        for (HashMap.Entry<View, Float> e : mHiddenDividers.entrySet()) {
            e.getKey().setAlpha(e.getValue());
        }
        mHiddenDividers.clear();
    }

    void remove() {
        mMotion.cancel();
        mOffsetSpring.cancel();
        mBar.setScaleX(1f);
        mBar.setScaleY(1f);
        mBar.setTranslationX(0f);
        mBar.setForeground(mOriginalForeground);
        mBar.removeOnLayoutChangeListener(this);
        mBar.getViewTreeObserver().removeOnPreDrawListener(this);
        LiquidGlass.removeFrom(mBar);
        restoreColors();
        restoreDividers();
        setAddedPadding(0);
        restoreItemsInset();
        restoreWrappers();
        mBar.setBackground(mOriginalBackground);
        mBar.setElevation(mOriginalElevation);
        mBar.setOutlineProvider(mOriginalOutline);
    }

    private float dp(float v) {
        return v * mDensity;
    }

    private void setAddedPadding(int added) {
        if (added == mAddedPadding) return;
        int delta = added - mAddedPadding;
        mAddedPadding = added;
        mBar.setPaddingRelative(mBar.getPaddingStart() + delta, mBar.getPaddingTop(),
                mBar.getPaddingEnd() + delta, mBar.getPaddingBottom());
    }

    @Override
    public void onLayoutChange(View v, int left, int top, int right, int bottom, int oldLeft,
            int oldTop, int oldRight, int oldBottom) {
        relayout();
    }

    private void relayout() {
        int w = mBar.getWidth();
        int h = mBar.getHeight();
        if (w == 0 || h == 0) return;

        mItems = findItems(mBar);
        int tabCount = countVisibleTabs(mItems);
        // Use tighter side margin on 5-6 tab bars (e.g. Facebook) so icons keep breathing room.
        mSideMarginDp = tabCount >= 5 ? SIDE_MARGIN_COMPACT_DP : SIDE_MARGIN_DP;

        float contentTop = mBar.getPaddingTop();
        float contentBottom = h - mBar.getPaddingBottom();
        contentBottom = Math.min(contentBottom, h - navigationOverlap(h));
        if (contentBottom - contentTop < dp(40f)) {
            contentTop = mBar.getPaddingTop();
            contentBottom = h - mBar.getPaddingBottom();
        }
        float height = Math.min(dp(HEIGHT_DP), Math.max(dp(44f), contentBottom - contentTop));
        float cy = (contentTop + contentBottom) / 2f;
        if (mItems != null && tabContentSpan(mItems, mSpan)) {
            cy = Math.max(contentTop + height / 2f,
                    Math.min(contentBottom - height / 2f, mSpan.centerY()));
        }
        float side = dp(mSideMarginDp);
        mCapsule.set(side, cy - height / 2f, w - side, cy + height / 2f);

        mDark = isDark();
        int key = ((int) mCapsule.left * 31 + (int) mCapsule.top * 17
                + (int) mCapsule.right * 7 + (int) mCapsule.bottom) * 2 + (mDark ? 1 : 0);
        if (key != mLastGlassKey) {
            mLastGlassKey = key;
            mGlass.setShape(mCapsule.left, mCapsule.top, mCapsule.right, mCapsule.bottom,
                            height / 2f)
                    .setLens(mStyle.lensDepth(mDensity), mStyle.lensDepth(mDensity), 0f)
                    .setLook(mStyle.blurRadius(mDensity), 1.2f, mStyle.rim(mDark),
                            mStyle.wash(mDark))
                    .applyTo(mBar);
        }

        // Clamp horizontal inset so dense 5-6 tab bars (Facebook etc.) never crush their icons.
        int desiredInset = Math.round(dp(mSideMarginDp + INNER_PADDING_DP));
        if (tabCount >= 2) {
            int maxSafeInset = Math.max(0, Math.round((w - tabCount * dp(MIN_TAB_WIDTH_DP)) / 2f));
            desiredInset = Math.min(desiredInset, maxSafeInset);
        }
        if (mItems == mBar) {
            if (mBar.getPaddingStart() < desiredInset) mAddedPadding = 0;
            setAddedPadding(desiredInset);
        } else {
            insetItems(desiredInset);
        }

        rebuildSortedTabs();
        collectTabParts();
        hideHairlineDividers();
        updateSelection(mSelected >= 0);
        recolorTabs();
        mPill.invalidateSelf();
        mLens.invalidateSelf();
    }

    /** How far the bar reaches into the navigation bar or gesture area at the bottom. */
    private int navigationOverlap(int height) {
        WindowInsets insets = mBar.getRootWindowInsets();
        View root = mBar.getRootView();
        if (insets == null || root == null || root.getHeight() == 0) return 0;
        int bottom = insets.getInsets(WindowInsets.Type.navigationBars()
                | WindowInsets.Type.mandatorySystemGestures()).bottom;
        if (bottom <= 0) return 0;
        mBar.getLocationInWindow(mWindowLocation);
        int overlap = mWindowLocation[1] + height - (root.getHeight() - bottom);
        return Math.max(0, Math.min(overlap, height));
    }

    /** Vertical span of visible icons and labels in the tabs, in bar coordinates. */
    private boolean tabContentSpan(ViewGroup items, RectF out) {
        out.setEmpty();
        mSpanFound = false;
        for (int i = 0; i < items.getChildCount(); i++) {
            View child = items.getChildAt(i);
            if (child.getVisibility() == View.VISIBLE) addContent(child, out, 0);
        }
        return mSpanFound;
    }

    private void addContent(View v, RectF out, int depth) {
        if (v.getVisibility() != View.VISIBLE || v.getWidth() == 0 || v.getHeight() == 0) return;
        boolean leaf = v instanceof ImageView
                || (v instanceof TextView t && t.getText() != null && t.length() > 0);
        if (leaf) {
            mTmp.set(0, 0, v.getWidth(), v.getHeight());
            try {
                mBar.offsetDescendantRectToMyCoords(v, mTmp);
            } catch (IllegalArgumentException e) {
                return;
            }
            if (!mSpanFound) {
                mSpanFound = true;
                out.set(mTmp);
            } else {
                out.union(mTmp.left, mTmp.top, mTmp.right, mTmp.bottom);
            }
            return;
        }
        if (depth < 6 && v instanceof ViewGroup g) {
            for (int i = 0; i < g.getChildCount(); i++) addContent(g.getChildAt(i), out, depth + 1);
        }
    }

    private static int countVisibleTabs(ViewGroup items) {
        if (items == null) return 0;
        int n = 0;
        for (int i = 0; i < items.getChildCount(); i++) {
            View c = items.getChildAt(i);
            if (c.getVisibility() == View.VISIBLE && c.getWidth() > 0) n++;
        }
        return n;
    }

    /** Collects visible tabs sorted visually left-to-right so LTR and Arabic RTL both align exactly. */
    private void rebuildSortedTabs() {
        mSortedTabs.clear();
        mTabRects.clear();
        if (mItems == null) return;
        List<View> raw = new ArrayList<>();
        List<RectF> rects = new ArrayList<>();
        for (int i = 0; i < mItems.getChildCount(); i++) {
            View child = mItems.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE || child.getWidth() == 0) continue;
            mTmp.set(0, 0, child.getWidth(), child.getHeight());
            try {
                mBar.offsetDescendantRectToMyCoords(child, mTmp);
            } catch (IllegalArgumentException e) {
                continue;
            }
            raw.add(child);
            rects.add(new RectF(mTmp));
        }
        Integer[] order = new Integer[raw.size()];
        for (int i = 0; i < order.length; i++) order[i] = i;
        java.util.Arrays.sort(order, Comparator.comparingDouble(i -> rects.get(i).left));
        for (int idx : order) {
            mSortedTabs.add(raw.get(idx));
            mTabRects.add(rects.get(idx));
        }
    }

    private void collectTabParts() {
        mTabParts.clear();
        for (int i = 0; i < mSortedTabs.size(); i++) {
            View child = mSortedTabs.get(i);
            View[] parts = new View[6];
            parts[5] = child;
            collect(child, parts);
            mTabParts.add(parts);
        }
    }

    private void collect(View v, View[] parts) {
        String name = entryName(v);
        if (name != null) {
            if (name.endsWith("active_indicator_view")) parts[0] = v;
            else if (name.endsWith("item_icon_view") && v instanceof ImageView) parts[1] = v;
            else if (name.endsWith("large_label_view") && v instanceof TextView) parts[2] = v;
            else if (name.endsWith("small_label_view") && v instanceof TextView) parts[3] = v;
            else if (name.endsWith("item_icon_container")) parts[4] = v;
        }
        if (v instanceof ViewGroup g) {
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), parts);
        }
    }

    private static String entryName(View v) {
        int id = v.getId();
        if (id == View.NO_ID || (id >>> 24) == 0) return null;
        try {
            return v.getResources().getResourceEntryName(id);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private void recolorTabs() {
        boolean dark = isDark();
        int accent = mStyle.accent(dark);
        int label = mStyle.label(dark);
        for (int i = 0; i < mTabParts.size(); i++) {
            View[] parts = mTabParts.get(i);
            int color = i == mSelected ? accent : label;
            if (parts[0] != null && parts[0].getBackground() != null) parts[0].setBackground(null);
            for (int j = 4; j < 6; j++) {
                if (parts[j] != null && parts[j].getBackground() instanceof RippleDrawable) {
                    parts[j].setBackground(null);
                }
            }
            // Only tint icons that originally carried a tint list (preserves avatars & multi-color icons).
            if (parts[1] instanceof ImageView icon) {
                if (!mOrigTint.containsKey(icon)) mOrigTint.put(icon, icon.getImageTintList());
                if (mOrigTint.get(icon) != null) {
                    ColorStateList tint = icon.getImageTintList();
                    if (tint == null || tint.getDefaultColor() != color || tint.isStateful()) {
                        icon.setImageTintList(ColorStateList.valueOf(color));
                    }
                }
            }
            for (int j = 2; j < 4; j++) {
                if (parts[j] instanceof TextView text) {
                    if (!mOrigText.containsKey(text)) mOrigText.put(text, text.getTextColors());
                    if (text.getCurrentTextColor() != color) text.setTextColor(color);
                }
            }
        }
    }

    private void restoreColors() {
        for (int i = 0; i < mTabParts.size(); i++) {
            View[] parts = mTabParts.get(i);
            if (parts[1] instanceof ImageView icon && mOrigTint.containsKey(icon)) {
                icon.setImageTintList(mOrigTint.get(icon));
            }
            for (int j = 2; j < 4; j++) {
                if (parts[j] instanceof TextView text) {
                    ColorStateList orig = mOrigText.get(text);
                    if (orig != null) text.setTextColor(orig);
                }
            }
        }
    }

    private void insetItems(int inset) {
        if (mItems == null || mItems == mBar || mItems == mInsetItems) return;
        if (!(mItems.getLayoutParams() instanceof ViewGroup.MarginLayoutParams lp)) return;
        restoreItemsInset();
        mInsetItems = mItems;
        mItemsMarginStart = lp.getMarginStart();
        mItemsMarginEnd = lp.getMarginEnd();
        lp.setMarginStart(mItemsMarginStart + inset);
        lp.setMarginEnd(mItemsMarginEnd + inset);
        mItems.setLayoutParams(lp);
    }

    private void restoreItemsInset() {
        if (mInsetItems != null
                && mInsetItems.getLayoutParams() instanceof ViewGroup.MarginLayoutParams lp) {
            lp.setMarginStart(mItemsMarginStart);
            lp.setMarginEnd(mItemsMarginEnd);
            mInsetItems.setLayoutParams(lp);
        }
        mInsetItems = null;
    }

    /** Detects a horizontal tab row in both LTR and Arabic RTL layouts. */
    private ViewGroup findItems(ViewGroup group) {
        List<Rect> rects = new ArrayList<>();
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE || child.getWidth() == 0
                    || child.getHeight() == 0) continue;
            rects.add(new Rect(child.getLeft(), child.getTop(), child.getRight(), child.getBottom()));
        }
        if (rects.size() >= 2 && rects.size() <= 6) {
            rects.sort(Comparator.comparingInt(r -> r.left));
            boolean row = true;
            int tol = Math.round(dp(4f));
            for (int i = 1; i < rects.size(); i++) {
                Rect prev = rects.get(i - 1);
                Rect cur = rects.get(i);
                int minH = Math.min(prev.height(), cur.height());
                int overlapY = Math.min(prev.bottom, cur.bottom) - Math.max(prev.top, cur.top);
                if (cur.left < prev.right - tol || overlapY < minH / 2) {
                    row = false;
                    break;
                }
            }
            if (row) return group;
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            if (group.getChildAt(i) instanceof ViewGroup child) {
                ViewGroup found = findItems(child);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean isSelected(View v, int depth) {
        if (v.isSelected() || v.isActivated()) return true;
        if (v instanceof Checkable c && c.isChecked()) return true;
        for (int state : v.getDrawableState()) {
            if (state == android.R.attr.state_checked || state == android.R.attr.state_selected) {
                return true;
            }
        }
        if (depth > 0 && v instanceof ViewGroup g) {
            for (int i = 0; i < g.getChildCount(); i++) {
                if (isSelected(g.getChildAt(i), depth - 1)) return true;
            }
        }
        return false;
    }

    private void updateSelection(boolean animate) {
        if (mItems == null) {
            mSelected = -1;
            return;
        }
        if (mSortedTabs.size() != countVisibleTabs(mItems)) {
            rebuildSortedTabs();
            collectTabParts();
        }
        int count = mSortedTabs.size();
        int selected = -1;
        for (int i = 0; i < count; i++) {
            if (selected < 0 && isSelected(mSortedTabs.get(i), 2)) {
                selected = i;
                break;
            }
        }
        mItemCount = count;
        mMotion.setMax(Math.max(count - 1, 0));
        if (selected < 0 || selected == mSelected) return;
        if (mSelected < 0 || !animate || Float.isNaN(mMotion.value())) {
            mMotion.snapTo(selected);
        } else if (!mDragging) {
            mMotion.animateToValue(selected);
        }
        mSelected = selected;
        mPill.invalidateSelf();
    }

    @Override
    public boolean onPreDraw() {
        if (mBar.getBackground() != mPill) {
            mOriginalBackground = mBar.getBackground();
            mBar.setBackground(mPill);
            mLastGlassKey = 0;
            relayout();
        }
        if (mBar.getElevation() != 0f) mBar.setElevation(0f);
        if (!mHiddenDividers.isEmpty()) {
            for (View div : mHiddenDividers.keySet()) {
                if (div.getAlpha() != 0f) div.setAlpha(0f);
            }
        }
        if (mItems != null && !mDragging) updateSelection(true);
        recolorTabs();
        return true;
    }

    void onObserveTouch(MotionEvent ev) {
        float x = ev.getX();
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (!mCapsule.contains(x, ev.getY()) || mSelected < 0 || mItemCount < 2) return;
                mDragging = true;
                mMoved = false;
                mDownX = x;
                mLastX = x;
                mOffsetSpring.cancel();
                mOffset.setValue(0f);
                mMotion.pressDown();
                mMotion.updateValue(indexAt(x));
                break;
            case MotionEvent.ACTION_MOVE:
                if (!mDragging) return;
                float dx = x - mLastX;
                mLastX = x;
                if (Math.abs(x - mDownX) > mTouchSlop) mMoved = true;
                if (dx != 0f && mMoved) {
                    float step = Math.max(tabWidth(), 1f);
                    // mSortedTabs is already ordered left-to-right, so +dx always moves +index.
                    mMotion.updateValue(mMotion.target() + dx / step);
                    mOffset.setValue(mOffset.getValue() + dx);
                    onMotion();
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (!mDragging) return;
                mDragging = false;
                int target = Math.max(0, Math.min(mItemCount - 1, Math.round(mMotion.target())));
                boolean up = ev.getActionMasked() == MotionEvent.ACTION_UP;
                if (up && mMoved && target != mSelected) {
                    View tab = tabAt(target);
                    if (tab != null) tab.performClick();
                } else if (!up || mMoved) {
                    target = mSelected;
                }
                mMotion.updateValue(target);
                mMotion.release();
                mOffsetSpring.animateToFinalPosition(0f);
                mBar.postOnAnimation(() -> updateSelection(true));
                break;
        }
    }

    private float tabWidth() {
        int count = Math.max(mItemCount, 1);
        return (mCapsule.width() - 2f * dp(INNER_PADDING_DP)) / count;
    }

    private float indexAt(float x) {
        if (!mTabRects.isEmpty()) {
            int best = 0;
            float bestDist = Float.MAX_VALUE;
            for (int i = 0; i < mTabRects.size(); i++) {
                RectF r = mTabRects.get(i);
                if (x >= r.left && x <= r.right) return i;
                float d = Math.abs(x - r.centerX());
                if (d < bestDist) {
                    bestDist = d;
                    best = i;
                }
            }
            return best;
        }
        float inner = dp(INNER_PADDING_DP);
        float index = (float) Math.floor((x - mCapsule.left - inner) / Math.max(tabWidth(), 1f));
        return Math.max(0, Math.min(mItemCount - 1, index));
    }

    private View tabAt(int index) {
        if (index < 0 || index >= mSortedTabs.size()) return null;
        return mSortedTabs.get(index);
    }

    private void onMotion() {
        // Capsule stays steady; only the frosted droplet navigator animates.
        mPill.invalidateSelf();
        mLens.invalidateSelf();
    }

    private boolean pillRect(RectF out) {
        float v = mMotion.value();
        if (mSelected < 0 || Float.isNaN(v) || mCapsule.isEmpty() || mItemCount == 0) return false;
        float inner = dp(INNER_PADDING_DP);
        float cx;
        float baseW;
        if (mTabRects.size() == mItemCount && mItemCount > 0) {
            float clamped = Math.max(0f, Math.min(mItemCount - 1, v));
            int i0 = (int) Math.floor(clamped);
            int i1 = Math.min(mItemCount - 1, i0 + 1);
            float t = clamped - i0;
            RectF r0 = mTabRects.get(i0);
            RectF r1 = mTabRects.get(i1);
            cx = r0.centerX() + (r1.centerX() - r0.centerX()) * t;
            baseW = r0.width() + (r1.width() - r0.width()) * t;
        } else {
            baseW = tabWidth();
            cx = mCapsule.left + inner + (v + 0.5f) * baseW;
        }
        float speed = mMotion.velocity() / 10f;
        float w = baseW * mMotion.scaleX() / (1f - Math.max(-0.2f, Math.min(0.2f, speed * 0.75f)));
        float h = (mCapsule.height() - 2f * inner) * mMotion.scaleY()
                * (1f - Math.max(-0.2f, Math.min(0.2f, speed * 0.25f)));
        float minLeft = mCapsule.left + inner;
        float maxRight = mCapsule.right - inner;
        w = Math.min(w, Math.max(dp(24f), maxRight - minLeft));
        float left = Math.max(minLeft, Math.min(maxRight - w, cx - w / 2f));
        float cy = mCapsule.centerY();
        out.set(left, cy - h / 2f, left + w, cy + h / 2f);
        return true;
    }

    private void restyleMaterialItems() {
        boolean dark = isDark();
        int accent = mStyle.accent(dark);
        int label = mStyle.label(dark);
        ColorStateList colors = new ColorStateList(
                new int[][] {{android.R.attr.state_checked}, {android.R.attr.state_selected}, {}},
                new int[] {accent, accent, label});
        invoke("setItemActiveIndicatorEnabled", boolean.class, false);
        invoke("setItemIconTintList", ColorStateList.class, colors);
        invoke("setItemTextColor", ColorStateList.class, colors);
        invoke("setItemRippleColor", ColorStateList.class, null);
    }

    private boolean isDark() {
        int night = mBar.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        if (night == Configuration.UI_MODE_NIGHT_YES) return true;
        if (night == Configuration.UI_MODE_NIGHT_NO) {
            if (mOriginalBackground instanceof ColorDrawable cd
                    && android.graphics.Color.alpha(cd.getColor()) > 200) {
                return android.graphics.Color.luminance(cd.getColor()) < 0.4f;
            }
            return false;
        }
        TextView label = findLabel(mBar);
        if (label != null) {
            return android.graphics.Color.luminance(label.getCurrentTextColor()) > 0.25f;
        }
        return false;
    }

    private static TextView findLabel(View v) {
        if (v instanceof TextView text && text.getVisibility() == View.VISIBLE
                && text.length() > 0) {
            return text;
        }
        if (v instanceof ViewGroup g) {
            for (int i = 0; i < g.getChildCount(); i++) {
                TextView found = findLabel(g.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private void invoke(String name, Class<?> type, Object arg) {
        try {
            mBar.getClass().getMethod(name, type).invoke(mBar, arg);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
    }

    private final class Pill extends Drawable {
        private final Paint mShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mRect = new RectF();
        private android.graphics.Bitmap mShadowBitmap;
        private float mShadowW;
        private float mShadowH;
        private boolean mShadowDark;

        private void drawShadow(Canvas canvas) {
            float pad = dp(10f) * 2f;
            if (mShadowBitmap == null || mShadowW != mCapsule.width()
                    || mShadowH != mCapsule.height() || mShadowDark != mDark) {
                mShadowW = mCapsule.width();
                mShadowH = mCapsule.height();
                mShadowDark = mDark;
                int bw = Math.max(1, Math.round(mShadowW + 2 * pad));
                int bh = Math.max(1, Math.round(mShadowH + 2 * pad));
                mShadowBitmap = android.graphics.Bitmap.createBitmap(bw, bh,
                        android.graphics.Bitmap.Config.ALPHA_8);
                Canvas c = new Canvas(mShadowBitmap);
                mShadow.setMaskFilter(new BlurMaskFilter(dp(10f), BlurMaskFilter.Blur.OUTER));
                mShadow.setColor(0xFF000000);
                float r = mShadowH / 2f;
                c.drawRoundRect(pad, pad, pad + mShadowW, pad + mShadowH, r, r, mShadow);
                mShadow.setMaskFilter(null);
            }
            mShadow.setColor(mDark ? 0x33000000 : 0x1A000000);
            canvas.drawBitmap(mShadowBitmap, mCapsule.left - pad, mCapsule.top - pad, mShadow);
        }

        @Override
        public void draw(Canvas canvas) {
            if (mCapsule.isEmpty()) return;
            drawShadow(canvas);
            if (!pillRect(mRect)) return;
            mStyle.drawNavigator(canvas, mRect, mMotion.press(), mDark, mDensity);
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

    private final class Lens extends Drawable {
        private final RenderNode mNode = new RenderNode("LiquidTabBarLens");
        private final LiquidGlass mGlass = new LiquidGlass();
        private final Paint mFill = new Paint();
        private final RectF mRect = new RectF();

        @Override
        public void draw(Canvas canvas) {
            if (!mCapsule.isEmpty()) mStyle.drawRim(canvas, mCapsule, mDark, mDensity);
            float press = mMotion.press();
            if (press < 0.01f || !canvas.isHardwareAccelerated() || !pillRect(mRect)) return;
            int w = Math.max(1, Math.round(mRect.width()));
            int h = Math.max(1, Math.round(mRect.height()));
            int left = Math.round(mRect.left);
            int top = Math.round(mRect.top);
            mNode.setPosition(left, top, left + w, top + h);
            mGlass.setShape(0f, 0f, w, h, h / 2f)
                    .setLens(dp(10f) * press, dp(14f) * press, dp(1.5f) * press)
                    .setLook(0f, 1f, press, 0)
                    .setInnerShadow(dp(8f), 0.15f * press);
            mNode.setBackdropRenderEffect(mGlass.build());
            Canvas c = mNode.beginRecording(w, h);
            mFill.setColor(0x01000000);
            c.drawRect(0f, 0f, 1f, 1f, mFill);
            mNode.endRecording();
            canvas.drawRenderNode(mNode);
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
