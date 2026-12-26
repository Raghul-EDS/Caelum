package com.rseeliyur.caelum.util;

import android.os.Build;
import android.util.Log;

import com.google.firebase.database.DatabaseReference;
import com.rseeliyur.caelum.BuildConfig;
import com.rseeliyur.caelum.model.AppLog;
import com.rseeliyur.caelum.model.User;

import java.io.PrintWriter;
import java.io.StringWriter;

public class Logger {

    public static void i(String tag, String message) {
        log("INFO", tag, message, null);
    }

    public static void w(String tag, String message) {
        log("WARN", tag, message, null);
    }

    public static void e(String tag, String message) {
        log("ERROR", tag, message, null);
    }

    public static void e(String tag, String message, Throwable throwable) {
        log("ERROR", tag, message, throwable);
    }

    public static void crash(String tag, Throwable throwable) {
        log("CRASH", tag, throwable != null ? throwable.getMessage() : "Unknown Crash", throwable);
    }

    private static void log(String level, String tag, String message, Throwable throwable) {
        int priority = getPriority(level);
        Log.println(priority, tag, message != null ? message : "No message");

        String stackTrace = null;
        if (throwable != null) {
            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            throwable.printStackTrace(pw);
            stackTrace = sw.toString();
            Log.e(tag, stackTrace);
        }

        SessionManager sm = SessionManager.getInstance();
        User user = sm.getCurrentUser();
        String orgId = sm.getOrgId();
        String branchId = sm.getBranchId();

        try {
            DatabaseReference dbRef = FirebaseUtil.getDatabase().getReference();
            String logId = dbRef.push().getKey();
            if (logId == null) return;

            AppLog appLog = new AppLog(
                    logId,
                    System.currentTimeMillis(),
                    level,
                    tag,
                    message,
                    stackTrace,
                    user != null ? user.uid : "unauthenticated",
                    user != null ? user.name : "Unknown",
                    Build.MODEL,
                    Build.VERSION.RELEASE,
                    BuildConfig.VERSION_NAME,
                    orgId != null ? orgId : "platform",
                    branchId != null ? branchId : "none"
            );

            // Store in platform logs for super admin
            dbRef.child(FirebasePaths.PLATFORM_LOGS).child(logId).setValue(appLog);

            // Also store in org logs if applicable for org admins
            if (orgId != null && !orgId.equals("platform")) {
                dbRef.child(FirebasePaths.getOrgLogsPath(orgId)).child(logId).setValue(appLog);
            }
        } catch (Exception e) {
            Log.e("Logger", "Failed to sync log to Firebase", e);
        }
    }

    private static int getPriority(String level) {
        switch (level) {
            case "INFO": return Log.INFO;
            case "WARN": return Log.WARN;
            case "ERROR":
            case "CRASH": return Log.ERROR;
            default: return Log.DEBUG;
        }
    }
}
