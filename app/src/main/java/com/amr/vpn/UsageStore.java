package com.amr.vpn;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Persists per-device monthly WireGuard counters across normal app updates. */
public final class UsageStore {
    private static final String PREFS = "amr_monthly_usage_v1";
    private static final String MONTH = "month";
    private static final String TOTAL_RX = "total_rx";
    private static final String TOTAL_TX = "total_tx";
    private static final String LAST_RX = "last_rx";
    private static final String LAST_TX = "last_tx";
    private static final String BASELINE_NEEDED = "baseline_needed";

    private static final long GIB = 1024L * 1024L * 1024L;
    private static final double ASSUMED_FREE_GIB = 1.0;
    private static final double ASSUMED_UAE_EGRESS_USD_PER_GIB = 0.15;

    private final SharedPreferences preferences;

    public UsageStore(Context context) {
        preferences = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Records deltas from WireGuard's live counters. Counter resets are handled safely. */
    public synchronized Snapshot record(long rawRxBytes, long rawTxBytes) {
        String currentMonth = currentMonth();
        String savedMonth = preferences.getString(MONTH, null);
        long totalRx = preferences.getLong(TOTAL_RX, 0L);
        long totalTx = preferences.getLong(TOTAL_TX, 0L);
        long lastRx = preferences.getLong(LAST_RX, 0L);
        long lastTx = preferences.getLong(LAST_TX, 0L);
        boolean baselineNeeded = preferences.getBoolean(BASELINE_NEEDED, true);

        if (!currentMonth.equals(savedMonth)) {
            totalRx = 0L;
            totalTx = 0L;
            lastRx = rawRxBytes;
            lastTx = rawTxBytes;
            baselineNeeded = false;
        } else if (baselineNeeded) {
            // Do not count bytes accumulated before this month's first observed sample.
            lastRx = rawRxBytes;
            lastTx = rawTxBytes;
            baselineNeeded = false;
        } else {
            totalRx = safeAdd(totalRx, delta(rawRxBytes, lastRx));
            totalTx = safeAdd(totalTx, delta(rawTxBytes, lastTx));
            lastRx = rawRxBytes;
            lastTx = rawTxBytes;
        }

        preferences.edit()
                .putString(MONTH, currentMonth)
                .putLong(TOTAL_RX, totalRx)
                .putLong(TOTAL_TX, totalTx)
                .putLong(LAST_RX, lastRx)
                .putLong(LAST_TX, lastTx)
                .putBoolean(BASELINE_NEEDED, baselineNeeded)
                .apply();
        return new Snapshot(currentMonth, totalRx, totalTx);
    }

    public synchronized Snapshot snapshot() {
        String currentMonth = currentMonth();
        String savedMonth = preferences.getString(MONTH, null);
        if (!currentMonth.equals(savedMonth)) {
            preferences.edit()
                    .putString(MONTH, currentMonth)
                    .putLong(TOTAL_RX, 0L)
                    .putLong(TOTAL_TX, 0L)
                    .putLong(LAST_RX, 0L)
                    .putLong(LAST_TX, 0L)
                    .putBoolean(BASELINE_NEEDED, true)
                    .apply();
        }
        return new Snapshot(
                currentMonth,
                preferences.getLong(TOTAL_RX, 0L),
                preferences.getLong(TOTAL_TX, 0L));
    }

    private static long delta(long current, long previous) {
        if (current < 0L) return 0L;
        return current >= previous ? current - previous : current;
    }

    private static long safeAdd(long a, long b) {
        if (Long.MAX_VALUE - a < b) return Long.MAX_VALUE;
        return a + b;
    }

    private static String currentMonth() {
        return new SimpleDateFormat("yyyy-MM", Locale.US).format(new Date());
    }

    public static final class Snapshot {
        public final String month;
        public final long downloadBytes;
        public final long uploadBytes;

        Snapshot(String month, long downloadBytes, long uploadBytes) {
            this.month = month;
            this.downloadBytes = downloadBytes;
            this.uploadBytes = uploadBytes;
        }

        public long totalBytes() {
            return safeAdd(downloadBytes, uploadBytes);
        }

        /** Indicative egress-only estimate; this is not a live Google Cloud billing API result. */
        public double estimatedUaeEgressUsd() {
            double totalGiB = totalBytes() / (double) GIB;
            return Math.max(0.0, totalGiB - ASSUMED_FREE_GIB)
                    * ASSUMED_UAE_EGRESS_USD_PER_GIB;
        }

        public double estimatedUaeBillableGiB() {
            double totalGiB = totalBytes() / (double) GIB;
            return Math.max(0.0, totalGiB - ASSUMED_FREE_GIB);
        }
    }
}
