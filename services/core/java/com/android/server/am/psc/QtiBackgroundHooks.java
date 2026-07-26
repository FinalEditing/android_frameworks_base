/*
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.server.am.psc;

import android.os.Handler;
import android.os.Message;

import java.util.ArrayList;

/**
 * Ponte entre o OomAdjuster (services.core.psc) e o QtiBackgroundManager (services.core),
 * que no QPR2 ficam em libraries diferentes.
 */
public final class QtiBackgroundHooks {
    public interface Impl {
        boolean handleProcessGroupMessage(Message msg);
        boolean useAppKeepaliveManager();
        ArrayList<Integer> getProcsKeepaliveWeight(ArrayList<ProcessRecordInternal> procs);
        int getProcKeepaliveWeight(ProcessRecordInternal state);
        void handleSchedGroupTransition(ProcessRecordInternal state, int oldSchedGroup,
                int curSchedGroup, Handler handler);
    }

    private static final Impl NOOP = new Impl() {
        @Override public boolean handleProcessGroupMessage(Message msg) { return false; }
        @Override public boolean useAppKeepaliveManager() { return false; }
        @Override public ArrayList<Integer> getProcsKeepaliveWeight(
                ArrayList<ProcessRecordInternal> procs) { return new ArrayList<>(); }
        @Override public int getProcKeepaliveWeight(ProcessRecordInternal state) { return 0; }
        @Override public void handleSchedGroupTransition(ProcessRecordInternal state,
                int oldSchedGroup, int curSchedGroup, Handler handler) {}
    };

    private static volatile Impl sImpl;

    private QtiBackgroundHooks() {}

    public static void set(Impl impl) {
        sImpl = impl;
    }

    public static Impl get() {
        final Impl impl = sImpl;
        return impl != null ? impl : NOOP;
    }
}
