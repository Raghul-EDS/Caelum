package com.rseeliyur.caelum.engine;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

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

/**
 * Offline-first batched background sync queue backed by Room (AppDatabase / DraftEntity).
 * Lets cashiers complete Sales & Purchase orders instantly in ~2ms without waiting for
 * network calls, then automatically flushes pending entries to Firebase after a short
 * idle delay (or immediately on tap / screen pause).
 */
public class SyncQueueManager {

    private static final String TYPE_QUEUE_SALE = "QUEUE_SALE";
    private static final String TYPE_QUEUE_PURCHASE = "QUEUE_PURCHASE";
    private static final long IDLE_DEBOUNCE_MS = 3500L;

    private static volatile SyncQueueManager INSTANCE;

    private final DraftDao draftDao;
    private final PostingEngine postingEngine;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final MutableLiveData<Integer> pendingCount = new MutableLiveData<>(0);
    private final MutableLiveData<Boolean> isSyncing = new MutableLiveData<>(false);
    private final MutableLiveData<String> lastSyncMessage = new MutableLiveData<>();

    private boolean flushing = false;
    private String lastOrgId;
    private String lastBranchId;
    private String lastUserId;

    private final Runnable autoFlushRunnable = () -> {
        if (lastOrgId != null && lastBranchId != null) {
            flushNow(lastOrgId, lastBranchId, lastUserId != null ? lastUserId : "anonymous");
        }
    };

    private SyncQueueManager(Context context) {
        this.draftDao = AppDatabase.getDatabase(context.getApplicationContext()).draftDao();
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

    public void enqueueDocument(Document doc, String orgId, String branchId, String userId) {
        if (doc == null || doc.docId == null) return;
        this.lastOrgId = orgId;
        this.lastBranchId = branchId;
        this.lastUserId = userId;

        String queueType = "PURCHASE".equals(doc.type) ? TYPE_QUEUE_PURCHASE : TYPE_QUEUE_SALE;
        String json = serializeDoc(doc, orgId, branchId, userId);

        ioExecutor.execute(() -> {
            draftDao.insertDraft(new DraftEntity(doc.docId, queueType, json, System.currentTimeMillis()));
            updatePendingCount();
            // Schedule debounced background sync after idle window
            mainHandler.removeCallbacks(autoFlushRunnable);
            mainHandler.postDelayed(autoFlushRunnable, IDLE_DEBOUNCE_MS);
        });
    }

    public void flushNow(String orgId, String branchId, String userId) {
        this.lastOrgId = orgId;
        this.lastBranchId = branchId;
        this.lastUserId = userId;
        mainHandler.removeCallbacks(autoFlushRunnable);

        if (flushing) return;
        flushing = true;
        isSyncing.postValue(true);

        ioExecutor.execute(() -> {
            List<DraftEntity> all = new ArrayList<>();
            List<DraftEntity> sales = draftDao.getDraftsByTypeSync(TYPE_QUEUE_SALE);
            List<DraftEntity> purchases = draftDao.getDraftsByTypeSync(TYPE_QUEUE_PURCHASE);
            if (sales != null) all.addAll(sales);
            if (purchases != null) all.addAll(purchases);

            if (all.isEmpty()) {
                flushing = false;
                isSyncing.postValue(false);
                pendingCount.postValue(0);
                return;
            }
            flushSequential(all, 0, 0, 0);
        });
    }

    private void flushSequential(List<DraftEntity> queue, int index, int okCount, int failCount) {
        if (index >= queue.size()) {
            flushing = false;
            isSyncing.postValue(false);
            updatePendingCount();
            if (okCount > 0) {
                lastSyncMessage.postValue("Synced " + okCount + (okCount == 1 ? " transaction" : " transactions"));
            } else if (failCount > 0) {
                lastSyncMessage.postValue(failCount + " queued — will retry when online");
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
                flushSequential(queue, index + 1, okCount, failCount + 1);
                return;
            }

            mainHandler.post(() -> postingEngine.postDocument(orgId, branchId, doc, userId, new PostingEngine.PostingCallback() {
                @Override
                public void onSuccess(String postingId) {
                    ioExecutor.execute(() -> {
                        draftDao.deleteDraft(entry);
                        updatePendingCount();
                        flushSequential(queue, index + 1, okCount + 1, failCount);
                    });
                }

                @Override
                public void onError(String message) {
                    // Duplicate posting means it already synced — remove cleanly
                    if (message != null && message.toLowerCase().contains("duplicate")) {
                        ioExecutor.execute(() -> {
                            draftDao.deleteDraft(entry);
                            updatePendingCount();
                            flushSequential(queue, index + 1, okCount + 1, failCount);
                        });
                    } else {
                        ioExecutor.execute(() ->
                                flushSequential(queue, index + 1, okCount, failCount + 1));
                    }
                }
            }));
        } catch (Exception e) {
            ioExecutor.execute(() -> {
                draftDao.deleteDraft(entry);
                flushSequential(queue, index + 1, okCount, failCount + 1);
            });
        }
    }

    private void refreshCountAsync() {
        ioExecutor.execute(this::updatePendingCount);
    }

    private void updatePendingCount() {
        int s = draftDao.countByType(TYPE_QUEUE_SALE);
        int p = draftDao.countByType(TYPE_QUEUE_PURCHASE);
        pendingCount.postValue(s + p);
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
