package com.rseeliyur.caelum.util;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DatabaseReference;
import com.google.gson.Gson;

import com.rseeliyur.caelum.BuildConfig;
import com.rseeliyur.caelum.db.AppDatabase;
import com.rseeliyur.caelum.db.LocalLogEntity;
import com.rseeliyur.caelum.model.AppLog;
import com.rseeliyur.caelum.model.User;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

public class Logger {
    private static final String TAG = "CaelumLogger";
    private static final String DEVICE_PREFS = "caelum_diagnostics";
    private static final String DEVICE_ID_KEY = "device_id";
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final ExecutorService CRASH_EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Set<String> uploadsInFlight = ConcurrentHashMap.newKeySet();
    private static final Set<String> failedUploads = ConcurrentHashMap.newKeySet();
    private static final ConcurrentHashMap<String, Consumer<ReportSaveResult>> reportCallbacks =
            new ConcurrentHashMap<>();
    private static final Gson GSON = new Gson();
    private static volatile Context appContext;

    public enum ReportSaveResult {
        SAVED_LOCALLY,
        SENT_TO_DATABASE,
        QUEUED_FOR_RETRY,
        FAILED
    }

    private Logger() {}

    public static void initialize(Context context) {
        appContext = context.getApplicationContext();
    }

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
        log("CRASH", tag, throwable != null ? throwable.getMessage() : "Unknown crash", throwable);
    }

    public static void reportCase(String tag, String description) {
        reportCase(tag, description, null);
    }

    public static void reportCase(String tag, String description, Consumer<ReportSaveResult> callback) {
        AppLog report = createLog("CASE", tag, description, null);
        if (callback != null) reportCallbacks.put(report.logId, callback);
        EXECUTOR.execute(() -> {
            if (!persistLocally(report)) {
                completeReport(report.logId, ReportSaveResult.FAILED);
                return;
            }

            notifyReport(report.logId, ReportSaveResult.SAVED_LOCALLY);
            if (FirebaseAuth.getInstance().getCurrentUser() == null) {
                completeReport(report.logId, ReportSaveResult.QUEUED_FOR_RETRY);
                return;
            }
            syncPendingLogsInternal();
        });
    }

    public static void syncPendingLogs() {
        EXECUTOR.execute(() -> {
            failedUploads.clear();
            syncPendingLogsInternal();
        });
    }

    public static void getLocalLogs(Consumer<List<AppLog>> callback) {
        Context context = appContext;
        if (context == null) {
            callback.accept(new ArrayList<>());
            return;
        }
        EXECUTOR.execute(() -> {
            List<AppLog> logs = new ArrayList<>();
            try {
                for (LocalLogEntity entity : AppDatabase.getDatabase(context).localLogDao().getRecent()) {
                    AppLog log = GSON.fromJson(entity.jsonPayload, AppLog.class);
                    if (log != null) logs.add(log);
                }
            } catch (Exception e) {
                Log.e(TAG, "Failed to read local logs", e);
            }
            new Handler(Looper.getMainLooper()).post(() -> callback.accept(logs));
        });
    }

    private static void log(String level, String tag, String message, Throwable throwable) {
        log(level, tag, message, throwable, null);
    }

    private static void log(String level, String tag, String message, Throwable throwable,
                            Consumer<Boolean> persistedCallback) {
        AppLog appLog = createLog(level, tag, message, throwable);
        if ("CRASH".equals(level)) {
            Future<Boolean> persistFuture = CRASH_EXECUTOR.submit(() -> {
                boolean saved = persistLocally(appLog);
                if (saved) syncPendingLogs();
                return saved;
            });
            try {
                if (!persistFuture.get(3, TimeUnit.SECONDS)) {
                    Log.e(TAG, "Fatal crash could not be saved locally");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                Log.e(TAG, "Interrupted while saving fatal crash", e);
            } catch (ExecutionException | TimeoutException e) {
                Log.e(TAG, "Timed out or failed while saving fatal crash", e);
            }
        } else {
            EXECUTOR.execute(() -> {
                boolean saved = persistLocally(appLog);
                if (saved) syncPendingLogsInternal();
                if (persistedCallback != null) {
                    new Handler(Looper.getMainLooper()).post(() -> persistedCallback.accept(saved));
                }
            });
        }
    }

    private static AppLog createLog(String level, String tag, String message, Throwable throwable) {
        String safeMessage = message != null ? message : "No message";
        Log.println(getPriority(level), tag, safeMessage);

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
        return new AppLog(
                newLogId(),
                System.currentTimeMillis(),
                level,
                tag,
                safeMessage,
                stackTrace,
                user != null ? user.uid : "unauthenticated",
                user != null && user.name != null ? user.name : "Unknown",
                Build.MODEL != null ? Build.MODEL : "Unknown device",
                getDeviceId(),
                Build.VERSION.RELEASE != null ? Build.VERSION.RELEASE : "Unknown",
                BuildConfig.VERSION_NAME,
                sm.getOrgId() != null ? sm.getOrgId() : "platform",
                sm.getBranchId() != null ? sm.getBranchId() : "none"
        );
    }

    private static boolean persistLocally(AppLog log) {
        Context context = appContext;
        if (context == null) {
            Log.e(TAG, "Logger was not initialized; diagnostic could not be saved locally");
            return false;
        }
        try {
            AppDatabase database = AppDatabase.getDatabase(context);
            database.localLogDao().insert(new LocalLogEntity(
                    log.logId, log.timestamp, GSON.toJson(log), false));
            database.localLogDao().trim();
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Failed to save diagnostic locally", e);
            return false;
        }
    }

    private static void syncPendingLogsInternal() {
        Context context = appContext;
        if (context == null || FirebaseAuth.getInstance().getCurrentUser() == null) {
            for (String reportId : reportCallbacks.keySet()) {
                completeReport(reportId, ReportSaveResult.QUEUED_FOR_RETRY);
            }
            return;
        }

        final List<LocalLogEntity> pending;
        try {
            pending = AppDatabase.getDatabase(context).localLogDao().getPending(new ArrayList<>(failedUploads));
        } catch (Exception e) {
            Log.e(TAG, "Failed to load pending diagnostics", e);
            for (String reportId : reportCallbacks.keySet()) {
                completeReport(reportId, ReportSaveResult.QUEUED_FOR_RETRY);
            }
            return;
        }

        for (LocalLogEntity entity : pending) {
            if (uploadsInFlight.add(entity.logId)) {
                AppLog log = GSON.fromJson(entity.jsonPayload, AppLog.class);
                if (log == null) {
                    uploadsInFlight.remove(entity.logId);
                    completeReport(entity.logId, ReportSaveResult.QUEUED_FOR_RETRY);
                    continue;
                }
                upload(log);
            }
        }
    }

    private static void upload(AppLog log) {
        try {
            DatabaseReference root = FirebaseUtil.getDatabase().getReference();
            List<DatabaseReference> destinations = new ArrayList<>();
            destinations.add(root.child(FirebasePaths.PLATFORM_LOGS).child(log.logId));

            String activeOrgId = SessionManager.getInstance().getOrgId();
            if (log.orgId != null && !"platform".equals(log.orgId) && log.orgId.equals(activeOrgId)) {
                destinations.add(root.child(FirebasePaths.getOrgLogsPath(log.orgId)).child(log.logId));
            }

            AtomicInteger remaining = new AtomicInteger(destinations.size());
            AtomicBoolean succeeded = new AtomicBoolean(true);
            for (DatabaseReference destination : destinations) {
                destination.setValue(log, (error, reference) -> {
                    if (error != null) {
                        succeeded.set(false);
                        failedUploads.add(log.logId);
                        Log.w(TAG, "Failed to upload diagnostic " + log.logId + ": " + error.getMessage());
                    }
                    if (remaining.decrementAndGet() == 0) {
                        EXECUTOR.execute(() -> {
                            try {
                                if (succeeded.get() && appContext != null) {
                                    AppDatabase.getDatabase(appContext).localLogDao().markUploaded(log.logId);
                                } else if (succeeded.get()) {
                                    failedUploads.add(log.logId);
                                }
                            } catch (Exception e) {
                                failedUploads.add(log.logId);
                                Log.e(TAG, "Failed to mark diagnostic as uploaded", e);
                            } finally {
                                uploadsInFlight.remove(log.logId);
                            }
                            completeReport(log.logId, succeeded.get()
                                    ? ReportSaveResult.SENT_TO_DATABASE
                                    : ReportSaveResult.QUEUED_FOR_RETRY);
                            syncPendingLogsInternal();
                        });
                    }
                });
            }
        } catch (Exception e) {
            uploadsInFlight.remove(log.logId);
            failedUploads.add(log.logId);
            Log.e(TAG, "Failed to start diagnostic upload", e);
            completeReport(log.logId, ReportSaveResult.QUEUED_FOR_RETRY);
        }
    }

    private static void notifyReport(String logId, ReportSaveResult result) {
        Consumer<ReportSaveResult> callback = reportCallbacks.get(logId);
        if (callback == null) return;
        new Handler(Looper.getMainLooper()).post(() -> callback.accept(result));
    }

    private static void completeReport(String logId, ReportSaveResult result) {
        Consumer<ReportSaveResult> callback = reportCallbacks.remove(logId);
        if (callback == null) return;
        new Handler(Looper.getMainLooper()).post(() -> callback.accept(result));
    }

    private static String getDeviceId() {
        Context context = appContext;
        if (context == null) return "unknown";
        SharedPreferences prefs = context.getSharedPreferences(DEVICE_PREFS, Context.MODE_PRIVATE);
        String deviceId = prefs.getString(DEVICE_ID_KEY, null);
        if (deviceId == null) {
            deviceId = UUID.randomUUID().toString();
            prefs.edit().putString(DEVICE_ID_KEY, deviceId).apply();
        }
        return deviceId;
    }

    private static String newLogId() {
        try {
            String logId = FirebaseUtil.getDatabase().getReference().push().getKey();
            if (logId != null) return logId;
        } catch (Exception e) {
            Log.w(TAG, "Could not create a Firebase log key; using a local identifier", e);
        }
        return UUID.randomUUID().toString();
    }

    private static int getPriority(String level) {
        switch (level) {
            case "INFO": return Log.INFO;
            case "WARN": return Log.WARN;
            case "ERROR":
            case "CRASH":
            case "CASE": return Log.ERROR;
            default: return Log.DEBUG;
        }
    }
}
