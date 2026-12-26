/*
 * Copyright (C) 2023 The Pixel Experience Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.internal.util.android;

import android.content.res.Resources;
import android.os.SystemProperties;
import android.provider.Settings;
import android.util.Log;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import com.android.internal.util.ArrayUtils;

/**
 * @hide
 */
public final class DeviceConfigUtils {

    private static final String TAG = DeviceConfigUtils.class.getSimpleName();
    private static final boolean DEBUG = false;

    private static Boolean sEnableDeviceConfigUtils =
            SystemProperties.getBoolean("persist.sys.dchooks.enable", true);

    private static final ThreadLocal<Boolean> sApplyingDefaults =
            ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static volatile Map<String, Map<String, String>> sCachedOverrides;

    private static String[] getDeviceConfigsOverride() {
        String[] globalDeviceConfigs =
            Resources.getSystem().getStringArray(com.android.internal.R.array.global_device_configs_override);
        String[] deviceConfigs =
            Resources.getSystem().getStringArray(com.android.internal.R.array.device_configs_override);
        String[] allDeviceConfigs = Arrays.copyOf(globalDeviceConfigs, globalDeviceConfigs.length + deviceConfigs.length);
        System.arraycopy(deviceConfigs, 0, allDeviceConfigs, globalDeviceConfigs.length, deviceConfigs.length);
        return allDeviceConfigs;
    }

    private static Map<String, Map<String, String>> getParsedOverrides() {
        Map<String, Map<String, String>> cached = sCachedOverrides;
        if (cached != null) {
            return cached;
        }
        Map<String, Map<String, String>> parsed = new HashMap<>();
        for (String p : getDeviceConfigsOverride()) {
            if (p == null) continue;
            String[] kv = p.split("=", 2);
            String[] nsKey = kv[0].split("/", 2);
            if (nsKey.length < 2) continue;
            String namespace = nsKey[0];
            String key = nsKey[1];
            String value = kv.length > 1 ? kv[1] : "";
            parsed.computeIfAbsent(namespace, k -> new HashMap<>()).put(key, value);
        }
        if (!parsed.isEmpty()) {
            sCachedOverrides = parsed;
        }
        return parsed;
    }

    public static boolean shouldDenyDeviceConfigControl(String namespace, String property) {
        if (!sEnableDeviceConfigUtils || Boolean.TRUE.equals(sApplyingDefaults.get())) {
            return false;
        }
        if (namespace == null || property == null) {
            return false;
        }

        if (DEBUG) Log.d(TAG, "shouldDenyDeviceConfigControl, namespace=" + namespace + ", property=" + property);
        Map<String, String> nsMap = getParsedOverrides().get(namespace);
        if (nsMap != null && nsMap.containsKey(property)) {
            logd("shouldDenyDeviceConfigControl, deny, namespace=" + namespace + ", property=" + property);
            return true;
        }
        logd("shouldDenyDeviceConfigControl, allow, namespace=" + namespace + ", property=" + property);
        return false;
    }

    public static void setDefaultProperties(String filterNamespace, String filterProperty) {
        if (!sEnableDeviceConfigUtils) return;

        logd("setDefaultProperties");
        Map<String, Map<String, String>> overrides = getParsedOverrides();
        sApplyingDefaults.set(Boolean.TRUE);
        try {
            for (Map.Entry<String, Map<String, String>> nsEntry : overrides.entrySet()) {
                String namespace = nsEntry.getKey();
                if (filterNamespace != null && !filterNamespace.equals(namespace)) {
                    continue;
                }
                for (Map.Entry<String, String> kvEntry : nsEntry.getValue().entrySet()) {
                    String key = kvEntry.getKey();
                    if (filterProperty != null && !filterProperty.equals(key)) {
                        continue;
                    }
                    Settings.Config.putString(namespace, key, kvEntry.getValue(), false);
                }
            }
        } finally {
            sApplyingDefaults.set(Boolean.FALSE);
        }
    }

    private static void logd(String msg) {
        if (DEBUG) Log.d(TAG, msg);
    }
}
