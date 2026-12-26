package com.rseeliyur.caelum.util;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Tracks shift-bound login sessions for team users who sign in with a
 * 60-second One-Time Pass / Admin QR code. Auto-expires the session at shift end.
 */
public class ShiftSessionStore {

    private static final String PREF = "caelum_shift_session";
    private static final String KEY_IS_SHIFT = "is_shift_login";
    private static final String KEY_EXPIRES_AT = "shift_expires_at";
    private static final String KEY_UID = "shift_uid";

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static void startShiftSession(Context ctx, String uid, int shiftHours) {
        long durationMs = Math.max(1, shiftHours) * 3_600_000L;
        long expiresAt = System.currentTimeMillis() + durationMs;
        prefs(ctx).edit()
                .putBoolean(KEY_IS_SHIFT, true)
                .putLong(KEY_EXPIRES_AT, expiresAt)
                .putString(KEY_UID, uid)
                .apply();
    }

    public static boolean isShiftLogin(Context ctx) {
        return prefs(ctx).getBoolean(KEY_IS_SHIFT, false);
    }

    public static long getShiftExpiresAt(Context ctx) {
        return prefs(ctx).getLong(KEY_EXPIRES_AT, 0L);
    }

    public static boolean isShiftExpired(Context ctx) {
        if (!isShiftLogin(ctx)) return false;
        long exp = getShiftExpiresAt(ctx);
        return exp > 0 && System.currentTimeMillis() >= exp;
    }

    public static String remainingShiftLabel(Context ctx) {
        if (!isShiftLogin(ctx)) return null;
        long remMs = getShiftExpiresAt(ctx) - System.currentTimeMillis();
        if (remMs <= 0) return "Shift expired";
        long mins = remMs / 60_000L;
        long hours = mins / 60L;
        long remMins = mins % 60L;
        return hours > 0 ? (hours + "h " + remMins + "m left") : (remMins + "m left");
    }

    public static void clear(Context ctx) {
        prefs(ctx).edit().clear().apply();
    }
}
