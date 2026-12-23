/**
 * Copyright (C) 2019-2026 crDroid Android Project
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

package com.android.systemui.statusbar;

import static com.android.systemui.statusbar.StatusBarIconView.STATE_ICON;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.TextView;

import com.android.systemui.Dependency;
import com.android.systemui.plugins.DarkIconDispatcher;
import com.android.systemui.plugins.DarkIconDispatcher.DarkReceiver;
import com.android.systemui.res.R;

import java.util.ArrayList;

/**
 * Status bar network traffic indicator.
 *
 * @hide
 */
public class NetworkTraffic extends TextView implements DarkReceiver, StatusIconDisplayable,
        NetworkTrafficMonitor.Listener {

    private final NetworkTrafficMonitor mMonitor;

    private String mSlot;
    private boolean mBlocked;
    private boolean mTintManagedExternally;
    private boolean mColorIsStatic;
    private boolean isUsingQs;
    private int mTint = Color.WHITE;

    private boolean mAttached;
    private boolean mListening;
    private int mVisibleState = STATE_ICON;
    private boolean mWantVisible;
    private boolean mShown;
    private boolean mHideArrows;
    private int mCurrentWidth = -1;

    private CharSequence mAppliedText;
    private int mDrawableResId;
    private Drawable mDrawable;

    public NetworkTraffic(Context context) {
        this(context, null);
    }

    public NetworkTraffic(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public NetworkTraffic(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        mMonitor = NetworkTrafficMonitor.get(context);

        // Static styling, applied once instead of on every "enabled" tuning callback.
        setLines(2);
        setMaxLines(2);
        applyBoldTypeface();
        setLineSpacing(0f, 0.95f);
        setLayoutDirection(View.LAYOUT_DIRECTION_LOCALE);
        setTextDirection(View.TEXT_DIRECTION_LOCALE);
        setTextAlignment(View.TEXT_ALIGNMENT_VIEW_END);
        setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        setElegantTextHeight(false);
        setIncludeFontPadding(false);
        super.setTextColor(mTint);

        // Nothing to show until the monitor says otherwise.
        setVisibility(View.GONE);
    }

    public static NetworkTraffic fromContext(Context context, String slot) {
        return fromContext(context, slot, false);
    }

    public static NetworkTraffic fromContext(Context context, String slot, boolean blocked) {
        NetworkTraffic v = new NetworkTraffic(context);
        v.mSlot = slot;
        v.mBlocked = blocked;
        v.mTintManagedExternally = true;
        return v;
    }

    public void setSlot(String slot) {
        mSlot = slot;
    }


    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (mAttached) return;
        mAttached = true;
        if (!mTintManagedExternally) {
            Dependency.get(DarkIconDispatcher.class).addDarkReceiver(this);
        }
        if (!mBlocked) {
            mListening = true;
            mMonitor.addListener(this);
        }
    }
    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (!mAttached) return;
        mAttached = false;
        if (mListening) {
            mListening = false;
            mMonitor.removeListener(this);
        }
        if (!mTintManagedExternally) {
            Dependency.get(DarkIconDispatcher.class).removeDarkReceiver(this);
        }
    }

    @Override
    protected void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // TextPaint.density is only read once in the TextView constructor, so the dip based
        // spans would keep resolving against the old density after a display size change.
        getPaint().density = getResources().getDisplayMetrics().density;
        mAppliedText = null;
        // Font weight adjustment (Bold text) / font changes arrive via configuration.
        applyBoldTypeface();
        mCurrentWidth = -1;
        mDrawableResId = -1;
        if (mListening) {
            onTrafficStateChanged();
        } else {
            updateWidth();
        }
    }

    @Override
    public void onTrafficStateChanged() {
        final NetworkTrafficMonitor m = mMonitor;
        final boolean want = m.isShown();
        if (want) {
            if (m.getText() != mAppliedText) {
                mAppliedText = m.getText();
                setText(m.getText());
            }
            updateDrawable(m.getDrawableRes());
        }
        if (want != mWantVisible || m.areArrowsHidden() != mHideArrows || mCurrentWidth < 0) {
            final boolean wantChanged = want != mWantVisible;
            mWantVisible = want;
            mHideArrows = m.areArrowsHidden();
            updateWidth();
            if (wantChanged) {
                requestLayout();
            }
        }
        updateVisibility();
    }

    @Override
    public boolean canShowTraffic() {
        if (!mAttached || mBlocked || getWindowVisibility() != View.VISIBLE) return false;
        final ViewParent parent = getParent();
        return parent instanceof View && ((View) parent).isShown();
    }

    private void updateVisibility() {
        final int visibility;
        if (!mWantVisible) {
            visibility = View.GONE;
        } else if (mVisibleState == STATE_ICON) {
            visibility = View.VISIBLE;
        } else {
            visibility = View.INVISIBLE;
        }
        mShown = visibility == View.VISIBLE;
        if (getVisibility() != visibility) {
            setVisibility(visibility);
        }
    }

    private void updateWidth() {
        final ViewGroup.LayoutParams lp = getLayoutParams();
        if (lp == null) return;
        int width = 0;
        if (mWantVisible) {
            final float density = getResources().getDisplayMetrics().density;
            width = (int) ((mHideArrows ? 18 : 30) * density);
        }
        if (width == mCurrentWidth && lp.width == width) return;
        mCurrentWidth = width;
        lp.width = width;
        setLayoutParams(lp);
    }

    private void updateDrawable(int resId) {
        if (resId == mDrawableResId) return;
        mDrawableResId = resId;
        Drawable drawable = null;
        if (resId != 0) {
            drawable = getContext().getDrawable(resId);
            if (drawable != null) {
                // mutate(): vector constant state (incl. tint) is shared between instances,
                // e.g. dark status bar vs. white shade header.
                drawable = drawable.mutate();
                drawable.setTint(mTint);
            }
        }
        mDrawable = drawable;
        setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, drawable, null);
    }

    @Override
    public void setTextColor(int color) {
        mTint = color;
        super.setTextColor(color);
        if (mDrawable != null) {
            mDrawable.setTint(color);
        }
    }

    private void applyBoldTypeface() {
        final String txtFont = getResources().getString(
                com.android.internal.R.string.config_bodyFontFamily);
        final Typeface base = Typeface.create(txtFont, Typeface.NORMAL);
        // Request an explicit weight instead of the BOLD style bit so variable/multi-weight
        // families resolve to a real bold instance. TextView#setTypeface() adds the
        // "Bold text" accessibility adjustment on top of this.
        final Typeface bold = Typeface.create(base, 700, false);
        setTypeface(bold);
    }

    public void setIsUsingQs(boolean value) {
        isUsingQs = value;
    }

    @Override
    public void onDarkChanged(ArrayList<Rect> areas, float darkIntensity, int tint) {
        if (mColorIsStatic || isUsingQs) return;
        final int newTint = DarkIconDispatcher.getTint(areas, this, tint);
        if (newTint != mTint) {
            setTextColor(newTint);
        }
    }

    @Override
    public void setStaticDrawableColor(int color) {
        mColorIsStatic = true;
        if (color != mTint) {
            setTextColor(color);
        }
    }

    @Override
    public void setDecorColor(int color) {
    }

    @Override
    public String getSlot() {
        return mSlot;
    }

    @Override
    public boolean isIconVisible() {
        return mWantVisible;
    }

    public boolean isIconBlocked() {
        return mBlocked;
    }

    @Override
    public int getVisibleState() {
        return mVisibleState;
    }

    @Override
    public void setVisibleState(int state, boolean animate) {
        if (state == mVisibleState) return;
        mVisibleState = state;
        updateVisibility();
    }

    @Override
    public String toString() {
        return "NetworkTraffic(slot=" + mSlot + " blocked=" + mBlocked + " want=" + mWantVisible
                + " visibleState=" + mVisibleState + " shown=" + mShown + ")";
    }
}
