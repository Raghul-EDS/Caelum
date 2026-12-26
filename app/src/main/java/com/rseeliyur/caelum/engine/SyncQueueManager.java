package com.rseeliyur.caelum.engine;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.rseeliyur.caelum.db.AppDatabase;
import com.rseeliyur.caelum.db.DraftDao;
import com.rseeliyur.caelum.db.DraftEntity;
import com.rseeliyur.caelum.model.Document;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import androidx.annotation.NonNull;

/**
 * Offline-first batched background sync queue backed by Room (AppDatabase / DraftEntity).
 * Lets cashiers complete Sales & Purchase orders instantly in ~2ms without waiting for
 * network calls, then automatically flushes pending entries to Firebase after a short
 * idle delay (or immediately on tap / screen pause).
 */
public class SyncQueueManager {

    private static final String TAG = "SyncQueueManager";
    private static final String TYPE_QUEUE_SALE = "QUEUE_SALE";
    private static final String TYPE_QUEUE_PURCHASE = "QUEUE_PURCHASE";
    private static final long IDLE_DEBOUNCE_MS = 3500L;

    private static volatile SyncQueueManager INSTANCE;

    private final DraftDao draftDao;
    private final PostingEngine postingEngine;
    private final Context appContext;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final MutableLiveData<Integer> pendingCount = new MutableLiveData<>(-1);
    private final MutableLiveData<Boolean> isSyncing = new MutableLiveData<>(false);
    private final MutableLiveData<String> lastSyncMessage = new MutableLiveData<>();

    private volatile boolean flushing = false;
    private volatile String lastFailureReason;
    private volatile String lastOrgId;
    private volatile String lastBranchId;
    private volatile String lastUserId;

    private final Runnable autoFlushRunnable = () -> {
        if (lastOrgId != null && lastBranchId != null) {
            flushNow(lastOrgId, lastBranchId, lastUserId != null ? lastUserId : "anonymous");
        }
    };

    private SyncQueueManager(Context context) {
        appContext = context.getApplicationContext();
        this.draftDao = AppDatabase.getDatabase(appContext).draftDao();
        this.postingEngine = new PostingEngine();
        refreshCountAsync();
    }

    public static synchronized SyncQueueManager getInstance(Context context) {
        if (INSTANCE == null) {
            INSTANCE = new SyncQueueManager(context);
        }
        return INSTANCE;
    }

    public LiveData<Integer> getPendingCount() { return pendingCount; }
    public LiveData<Boolean> getIsSyncing() { return isSyncing; }
    public LiveData<String> getLastSyncMessage() { return lastSyncMessage; }

    public interface EnqueueCallback {
        void onSavedLocally();
        void onError(@NonNull String message);
    }

    public void enqueueDocument(Document doc, String orgId, String branchId, String userId,
                                EnqueueCallback callback) {
        if (doc == null || doc.docId == null || doc.docId.isEmpty()) {
            if (callback != null) {
                mainHandler.post(() -> callback.onError("Transaction details are incomplete."));
            }
            return;
        }
        this.lastOrgId = orgId;
        this.lastBranchId = branchId;
        this.lastUserId = userId;

        String queueType = "PURCHASE".equals(doc.type) ? TYPE_QUEUE_PURCHASE : TYPE_QUEUE_SALE;
        String json = serializeDoc(doc, orgId, branchId, userId);

        ioExecutor.execute(() -> {
            try {
                draftDao.insertDraft(new DraftEntity(doc.docId, queueType, json, System.currentTimeMillis()));
            } catch (RuntimeException e) {
                String message = e.getMessage() != null ? e.getMessage() : "Could not save this transaction on the device.";
                mainHandler.post(() -> {
                    lastSyncMessage.setValue("Local save failed: " + message);
                    if (callback != null) callback.onError(message);
                });
                return;
            }
            try {
                updatePendingCount();
            } catch (RuntimeException e) {
                lastSyncMessage.postValue("Saved locally; pending count could not refresh.");
            }
            mainHandler.post(() -> {
                if (callback != null) callback.onSavedLocally();
                mainHandler.removeCallbacks(autoFlushRunnable);
                mainHandler.postDelayed(autoFlushRunnable, IDLE_DEBOUNCE_MS);
            });
        });
    }

    public void flushNow(String orgId, String branchId, String userId) {
        this.lastOrgId = orgId;
        this.lastBranchId = branchId;
        this.lastUserId = userId;
        mainHandler.removeCallbacks(autoFlushRunnable);

        if (flushing) return;
        flushing = true;
        lastFailureReason = null;
        lastSyncMessage.postValue(null);
        isSyncing.postValue(true);

        ioExecutor.execute(() -> {
            try {
                List<DraftEntity> all = new ArrayList<>();
                List<DraftEntity> sales = draftDao.getDraftsByTypeSync(TYPE_QUEUE_SALE);
                List<DraftEntity> purchases = draftDao.getDraftsByTypeSync(TYPE_QUEUE_PURCHASE);
                if (sales != null) all.addAll(sales);
                if (purchases != null) all.addAll(purchases);

                if (all.isEmpty()) {
                    flushing = false;
                    isSyncing.postValue(false);
                    pendingCount.postValue(0);
                    lastSyncMessage.postValue("Nothing pending to sync.");
                    return;
                }
                if (!hasValidatedInternet()) {
                    flushing = false;
                    isSyncing.postValue(false);
                    pendingCount.postValue(all.size());
                    lastSyncMessage.postValue("Not synced: no verified internet connection. Tap to retry when online.");
                    return;
                }
                flushSequential(all, 0, 0, 0);
            } catch (RuntimeException e) {
                flushing = false;
                isSyncing.postValue(false);
                lastFailureReason = e.getMessage();
                lastSyncMessage.postValue("Sync failed before upload: " + safeFailureMessage(e.getMessage()));
            }
        });
    }

    private void flushSequential(List<DraftEntity> queue, int index, int okCount, int failCount) {
        if (index >= queue.size()) {
            flushing = false;
            isSyncing.postValue(false);
            try {
                updatePendingCount();
            } catch (RuntimeException e) {
                Log.e(TAG, "Could not refresh pending transaction count", e);
                lastFailureReason = "Transactions synced, but the local pending count could not refresh.";
            }
            if (okCount > 0) {
                lastSyncMessage.postValue(failCount == 0
                        ? "Synced " + okCount + (okCount == 1 ? " transaction." : " transactions.")
                        : "Sync incomplete: " + failCount + " not synced. "
                        + safeFailureMessage(lastFailureReason) + " Tap the sync status to retry.");
            } else if (failCount > 0) {
                lastSyncMessage.postValue(failCount + " not synced. "
                        + safeFailureMessage(lastFailureReason) + " Tap the sync status to retry.");
            }
            return;
        }

        DraftEntity entry = queue.get(index);
        try {
            JSONObject obj = new JSONObject(entry.jsonContent);
            Document doc = deserializeDoc(obj);
            String orgId = obj.optString("_orgId", lastOrgId);
            String branchId = obj.optString("_branchId", lastBranchId);
            String userId = obj.optString("_userId", lastUserId != null ? lastUserId : "anonymous");

            if (orgId == null || branchId == null) {
                lastFailureReason = "Workspace or branch is missing.";
                flushSequential(queue, index + 1, okCount, failCount + 1);
                return;
            }

            mainHandler.post(() -> postingEngine.postDocument(orgId, branchId, doc, userId, new PostingEngine.PostingCallback() {
                @Override
                public void onSuccess(String postingId) {
                    removePostedEntryAndContinue(entry, queue, index, okCount, failCount);
                }

                @Override
                public void onError(String message) {
                    // Duplicate posting means it already synced — remove cleanly
                    if (message != null && message.toLowerCase().contains("duplicate")) {
                        removePostedEntryAndContinue(entry, queue, index, okCount, failCount);
                    } else {
                        lastFailureReason = message;
                        ioExecutor.execute(() ->
                                flushSequential(queue, index + 1, okCount, failCount + 1));
                    }
                }
            }));
        } catch (Exception e) {
            lastFailureReason = e.getMessage();
            Log.e(TAG, "Could not process queued transaction " + entry.draftId, e);
            flushSequential(queue, index + 1, okCount, failCount + 1);
        }
    }

    private void removePostedEntryAndContinue(DraftEntity entry, List<DraftEntity> queue, int index,
                                              int okCount, int failCount) {
        ioExecutor.execute(() -> {
            try {
                draftDao.deleteDraft(entry);
            } catch (RuntimeException e) {
                lastFailureReason = "Transaction reached the server but could not be removed from the local queue.";
                Log.e(TAG, "Could not remove synced transaction from local queue", e);
                flushSequential(queue, index + 1, okCount, failCount + 1);
                return;
            }
            try {
                updatePendingCount();
            } catch (RuntimeException e) {
                Log.e(TAG, "Could not refresh pending transaction count", e);
            }
            flushSequential(queue, index + 1, okCount + 1, failCount);
        });
    }

    private void refreshCountAsync() {
        ioExecutor.execute(this::updatePendingCount);
    }

    private void updatePendingCount() {
        int s = draftDao.countByType(TYPE_QUEUE_SALE);
        int p = draftDao.countByType(TYPE_QUEUE_PURCHASE);
        pendingCount.postValue(s + p);
    }

    private String safeFailureMessage(String message) {
        return message != null && !message.trim().isEmpty() ? message : "Check your connection and permissions.";
    }

    private boolean hasValidatedInternet() {
        ConnectivityManager manager =
                (ConnectivityManager) appContext.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (manager == null) return false;
        Network activeNetwork = manager.getActiveNetwork();
        if (activeNetwork == null) return false;
        NetworkCapabilities capabilities = manager.getNetworkCapabilities(activeNetwork);
        return capabilities != null
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    public static String serializeDoc(Document doc, String orgId, String branchId, String userId) {
        try {
            JSONObject o = new JSONObject();
            o.put("docId", doc.docId);
            o.put("type", doc.type);
            o.put("date", doc.date);
            o.put("partnerId", doc.partnerId);
            o.put("status", doc.status);
            o.put("postingId", doc.postingId);
            o.put("totalAmount", doc.totalAmount);
            o.put("_orgId", orgId != null ? orgId : "");
            o.put("_branchId", branchId != null ? branchId : "");
            o.put("_userId", userId != null ? userId : "anonymous");

            JSONArray arr = new JSONArray();
            if (doc.lines != null) {
                for (Document.DocumentLine l : doc.lines) {
                    JSONObject lo = new JSONObject();
                    lo.put("itemId", l.itemId);
                    lo.put("itemName", l.itemName);
                    lo.put("quantity", l.quantity);
                    lo.put("unitPrice", l.unitPrice);
                    lo.put("taxRate", l.taxRate);
                    lo.put("lineTotal", l.lineTotal);
                    arr.put(lo);
                }
            }
            o.put("lines", arr);
            return o.toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    public static Document deserializeDoc(JSONObject o) {
        Document doc = new Document();
        doc.docId = o.optString("docId");
        doc.type = o.optString("type", "SALE");
        doc.date = o.optLong("date", System.currentTimeMillis());
        doc.partnerId = o.optString("partnerId", "Walk-in");
        doc.status = o.optString("status", "DRAFT");
        doc.postingId = o.optString("postingId");
        doc.totalAmount = o.optDouble("totalAmount", 0.0);
        doc.lines = new ArrayList<>();

        JSONArray arr = o.optJSONArray("lines");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject lo = arr.optJSONObject(i);
                if (lo == null) continue;
                Document.DocumentLine l = new Document.DocumentLine();
                l.itemId = lo.optString("itemId");
                l.itemName = lo.optString("itemName");
                l.quantity = lo.optDouble("quantity", 1.0);
                l.unitPrice = lo.optDouble("unitPrice", 0.0);
                l.taxRate = lo.optDouble("taxRate", 0.0);
                l.lineTotal = lo.optDouble("lineTotal", l.quantity * l.unitPrice);
                doc.lines.add(l);
            }
        }
        return doc;
    }
}
