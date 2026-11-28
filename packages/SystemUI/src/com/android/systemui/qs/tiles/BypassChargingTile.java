/*
 * Copyright (C) 2026 RisingOS (revived) Android Project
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

package com.android.systemui.qs.tiles;

import android.content.Intent;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.UserHandle;
import android.provider.Settings;
import android.service.quicksettings.Tile;
import android.util.Log;

import androidx.annotation.Nullable;

import com.android.internal.logging.MetricsLogger;
import com.android.systemui.animation.Expandable;
import com.android.systemui.dagger.qualifiers.Background;
import com.android.systemui.dagger.qualifiers.Main;
import com.android.systemui.plugins.ActivityStarter;
import com.android.systemui.plugins.FalsingManager;
import com.android.systemui.plugins.qs.QSTile.BooleanState;
import com.android.systemui.plugins.statusbar.StatusBarStateController;
import com.android.systemui.qs.QSHost;
import com.android.systemui.qs.QsEventLogger;
import com.android.systemui.qs.logging.QSLogger;
import com.android.systemui.qs.tileimpl.QSTileImpl;
import com.android.systemui.res.R;
import com.android.systemui.statusbar.policy.BatteryController;
import com.android.systemui.statusbar.policy.BatteryControllerImpl;

import lineageos.health.HealthInterface;
import lineageos.providers.LineageSettings;

import javax.inject.Inject;

/**
 * Quick Settings tile for toggling hardware Bypass Charging via Lineage {@link HealthInterface}.
 */
public class BypassChargingTile extends QSTileImpl<BooleanState>
        implements BatteryController.BatteryStateChangeCallback {

    public static final String TILE_SPEC = "bypass_charging";

    private static final Intent BATTERY_SETTINGS_INTENT =
            new Intent(Intent.ACTION_POWER_USAGE_SUMMARY);

    private final BatteryController mBatteryController;
    @Nullable private final HealthInterface mHealthInterface;
    @Nullable private Icon mIcon;
    private boolean mObserving;
    private boolean mListening;

    private final ContentObserver mObserver = new ContentObserver(mHandler) {
        @Override
        public void onChange(boolean selfChange, @Nullable Uri uri) {
            refreshState();
        }
    };

    @Inject
    public BypassChargingTile(
            QSHost host,
            QsEventLogger uiEventLogger,
            @Background Looper backgroundLooper,
            @Main Handler mainHandler,
            FalsingManager falsingManager,
            MetricsLogger metricsLogger,
            StatusBarStateController statusBarStateController,
            ActivityStarter activityStarter,
            QSLogger qsLogger,
            BatteryController batteryController
    ) {
        super(host, uiEventLogger, backgroundLooper, mainHandler, falsingManager, metricsLogger,
                statusBarStateController, activityStarter, qsLogger);
        mBatteryController = batteryController;
        HealthInterface healthInterface = null;
        try {
            healthInterface = HealthInterface.getInstance(mContext);
        } catch (RuntimeException e) {
            Log.w(TAG, "Lineage HealthInterface unavailable", e);
        }
        mHealthInterface = healthInterface;
    }

    @Override
    public boolean isAvailable() {
        return mHealthInterface != null && mHealthInterface.isBypassChargingSupported();
    }

    @Override
    public BooleanState newTileState() {
        return new BooleanState();
    }

    @Override
    protected void handleInitialize() {
        if (!isAvailable() || mObserving) {
            return;
        }
        try {
            mContext.getContentResolver().registerContentObserver(
                    LineageSettings.System.getUriFor(
                            LineageSettings.System.CHARGING_CONTROL_BYPASS_ENABLED),
                    false,
                    mObserver,
                    UserHandle.USER_ALL);
            mContext.getContentResolver().registerContentObserver(
                    Settings.Global.getUriFor(BatteryControllerImpl.BYPASS_CHARGING_ACTIVE_SETTING),
                    false,
                    mObserver,
                    UserHandle.USER_ALL);
            mObserving = true;
        } catch (Exception e) {
            Log.w(TAG, "Failed to register bypass charging observer", e);
        }
    }

    @Override
    protected void handleDestroy() {
        super.handleDestroy();
        if (mObserving) {
            mContext.getContentResolver().unregisterContentObserver(mObserver);
            mObserving = false;
        }
        if (mListening) {
            mBatteryController.removeCallback(this);
            mListening = false;
        }
    }

    @Override
    public void handleSetListening(boolean listening) {
        super.handleSetListening(listening);
        if (!isAvailable() || mListening == listening) {
            return;
        }
        mListening = listening;
        if (listening) {
            mBatteryController.addCallback(this);
            refreshState();
        } else {
            mBatteryController.removeCallback(this);
        }
    }

    @Override
    public void onBatteryLevelChanged(int level, boolean pluggedIn, boolean charging) {
        refreshState();
    }

    @Override
    public void onIsBypassChargingChanged(boolean isBypassCharging) {
        refreshState();
    }

    @Override
    protected void handleClick(@Nullable Expandable expandable) {
        if (!isAvailable() || mHealthInterface == null) {
            return;
        }
        final boolean currentlyEnabled = mHealthInterface.getBypassChargingEnabled();
        mHealthInterface.setBypassChargingEnabled(!currentlyEnabled);
        refreshState();
    }

    @Override
    public Intent getLongClickIntent() {
        return BATTERY_SETTINGS_INTENT;
    }

    @Override
    public CharSequence getTileLabel() {
        return mContext.getString(R.string.quick_settings_bypass_charging_label);
    }

    @Override
    protected void handleUpdateState(BooleanState state, Object arg) {
        if (!isAvailable() || mHealthInterface == null) {
            return;
        }
        if (mIcon == null) {
            mIcon = maybeLoadResourceIcon(R.drawable.ic_qs_bypass_charging);
        }
        final boolean enabled = mHealthInterface.getBypassChargingEnabled();
        final boolean active = mBatteryController.isBypassCharging();
        final boolean pluggedIn = mBatteryController.isPluggedIn();

        state.icon = mIcon;
        state.label = mContext.getString(R.string.quick_settings_bypass_charging_label);
        state.value = enabled || active;
        state.state = state.value ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE;

        if (active) {
            state.secondaryLabel =
                    mContext.getString(R.string.quick_settings_bypass_charging_active);
        } else if (enabled) {
            state.secondaryLabel = mContext.getString(pluggedIn
                    ? R.string.quick_settings_bypass_charging_active
                    : R.string.quick_settings_bypass_charging_waiting);
        } else {
            state.secondaryLabel = mContext.getString(R.string.quick_settings_bypass_charging_off);
        }
        state.contentDescription = state.label + ", " + state.secondaryLabel;
    }
}
