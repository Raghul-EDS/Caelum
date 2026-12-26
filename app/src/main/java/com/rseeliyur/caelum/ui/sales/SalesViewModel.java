package com.rseeliyur.caelum.ui.sales;

import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.rseeliyur.caelum.db.AppDatabase;
import com.rseeliyur.caelum.db.DraftEntity;
import com.rseeliyur.caelum.engine.PostingEngine;
import com.rseeliyur.caelum.model.Document;
import com.rseeliyur.caelum.util.FirebasePaths;
import com.rseeliyur.caelum.util.FirebaseUtil;
import com.rseeliyur.caelum.util.Logger;
import com.rseeliyur.caelum.util.SessionManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SalesViewModel extends AndroidViewModel {

    private static final String TAG = "SalesViewModel";

    private final MutableLiveData<List<Document.DocumentLine>> lines = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Double> subtotal = new MutableLiveData<>(0.0);
    private final MutableLiveData<Double> taxTotal = new MutableLiveData<>(0.0);
    private final MutableLiveData<Double> totalAmount = new MutableLiveData<>(0.0);
    private final MutableLiveData<String> postingStatus = new MutableLiveData<>();
    private final MutableLiveData<Boolean> isPosting = new MutableLiveData<>(false);
    private final MutableLiveData<List<Document>> recentSales = new MutableLiveData<>(new ArrayList<>());

    private final PostingEngine postingEngine;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Gson gson = new Gson();
    private DatabaseReference salesRef;
    private ValueEventListener salesListener;

    public SalesViewModel(@NonNull Application application) {
        super(application);
        this.postingEngine = new PostingEngine();
        loadDraft();
        attachHistoryListener();
    }

    public void attachHistoryListener() {
        detachHistoryListener();
        String orgId = SessionManager.getInstance().getOrgId();
        String branchId = SessionManager.getInstance().getBranchId();
        if (orgId == null || branchId == null) return;

        salesRef = FirebaseUtil.getDatabase().getReference(FirebasePaths.getSalesPath(orgId, branchId));
        salesListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                try {
                    List<Document> list = new ArrayList<>();
                    for (DataSnapshot ds : snapshot.getChildren()) {
                        Document doc = ds.getValue(Document.class);
                        if (doc != null) {
                            doc.docId = ds.getKey();
                            doc.type = "SALE";
                            list.add(doc);
                        }
                    }
                    list.sort((a, b) -> Long.compare(b.date, a.date));
                    recentSales.setValue(list);
                } catch (Exception e) {
                    Logger.e(TAG, "Failed to parse sales history", e);
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {
                Logger.e(TAG, "Sales history sync cancelled: " + error.getMessage());
            }
        };
        salesRef.addValueEventListener(salesListener);
    }

    private void saveDraft() {
        List<Document.DocumentLine> current = lines.getValue();
        if (current == null) return;
        executor.execute(() -> {
            try {
                String json = gson.toJson(current);
                AppDatabase.getDatabase(getApplication()).draftDao().insertDraft(
                        new DraftEntity("SALE_ACTIVE", "SALE", json, System.currentTimeMillis())
                );
            } catch (Exception e) {
                Logger.e(TAG, "Failed to save sales draft", e);
            }
        });
    }

    private void loadDraft() {
        executor.execute(() -> {
            try {
                DraftEntity draft = AppDatabase.getDatabase(getApplication()).draftDao().getDraftById("SALE_ACTIVE");
                if (draft != null && draft.jsonContent != null) {
                    List<Document.DocumentLine> loaded = gson.fromJson(draft.jsonContent, 
                            new TypeToken<List<Document.DocumentLine>>(){}.getType());
                    lines.postValue(loaded);
                    recalculateTotals(loaded);
                }
            } catch (Exception e) {
                Logger.e(TAG, "Failed to load sales draft", e);
            }
        });
    }

    public void addLine(String itemId, String itemName, double qty, double price, double taxRate) {
        List<Document.DocumentLine> updated = new ArrayList<>();
        List<Document.DocumentLine> existing = lines.getValue();
        boolean merged = false;

        if (existing != null) {
            for (Document.DocumentLine l : existing) {
                Document.DocumentLine copy = copyLine(l);
                if (itemId != null && itemId.equals(copy.itemId)) {
                    copy.quantity += qty;
                    copy.lineTotal = copy.quantity * copy.unitPrice;
                    merged = true;
                }
                updated.add(copy);
            }
        }
        if (!merged) {
            Document.DocumentLine line = new Document.DocumentLine();
            line.itemId = itemId; line.itemName = itemName; line.quantity = qty;
            line.unitPrice = price; line.taxRate = taxRate; line.lineTotal = qty * price;
            updated.add(line);
        }
        lines.setValue(updated);
        recalculateTotals(updated);
        saveDraft();
    }

    public void updateLineQty(String itemId, double delta) {
        List<Document.DocumentLine> existing = lines.getValue();
        if (existing == null) return;
        List<Document.DocumentLine> updated = new ArrayList<>();
        for (Document.DocumentLine l : existing) {
            if (itemId != null && itemId.equals(l.itemId)) {
                double nextQty = l.quantity + delta;
                if (nextQty > 0) {
                    Document.DocumentLine copy = copyLine(l);
                    copy.quantity = nextQty;
                    copy.lineTotal = copy.quantity * copy.unitPrice;
                    updated.add(copy);
                }
            } else {
                updated.add(copyLine(l));
            }
        }
        lines.setValue(updated);
        recalculateTotals(updated);
        saveDraft();
    }

    public void removeLine(String itemId) {
        List<Document.DocumentLine> existing = lines.getValue();
        if (existing == null) return;
        List<Document.DocumentLine> updated = new ArrayList<>();
        for (Document.DocumentLine l : existing) {
            if (itemId == null || !itemId.equals(l.itemId)) {
                updated.add(copyLine(l));
            }
        }
        lines.setValue(updated);
        recalculateTotals(updated);
        saveDraft();
    }

    public void clearLines() {
        lines.setValue(new ArrayList<>());
        recalculateTotals(new ArrayList<>());
        executor.execute(() -> {
            try {
                AppDatabase.getDatabase(getApplication()).draftDao().deleteDraft(
                        new DraftEntity("SALE_ACTIVE", "SALE", "", 0));
            } catch (Exception e) {
                Logger.e(TAG, "Failed to clear sales draft", e);
            }
        });
    }

    private void recalculateTotals(List<Document.DocumentLine> list) {
        double sub = 0, tax = 0;
        for (Document.DocumentLine l : list) {
            sub += l.lineTotal;
            tax += l.lineTotal * (l.taxRate / 100.0);
        }
        subtotal.postValue(sub);
        taxTotal.postValue(tax);
        totalAmount.postValue(sub + tax);
    }

    private Document.DocumentLine copyLine(Document.DocumentLine src) {
        Document.DocumentLine c = new Document.DocumentLine();
        c.itemId = src.itemId; c.itemName = src.itemName; c.quantity = src.quantity;
        c.unitPrice = src.unitPrice; c.taxRate = src.taxRate; c.lineTotal = src.lineTotal;
        return c;
    }

    public void postSales(String customerName, String userId) {
        String orgId = SessionManager.getInstance().getOrgId();
        String branchId = SessionManager.getInstance().getBranchId();
        List<Document.DocumentLine> currentLines = lines.getValue();

        if (orgId == null || branchId == null || currentLines == null || currentLines.isEmpty()) {
            postingStatus.setValue("Invalid invoice or session");
            return;
        }

        Document doc = new Document();
        doc.docId = UUID.randomUUID().toString();
        doc.type = "SALE";
        doc.date = System.currentTimeMillis();
        doc.partnerId = customerName.trim();
        doc.lines = new ArrayList<>(currentLines);
        doc.totalAmount = totalAmount.getValue() != null ? totalAmount.getValue() : 0.0;
        doc.postingId = "POST-" + doc.docId;

        isPosting.setValue(true);
        postingEngine.postDocument(orgId, branchId, doc, userId, new PostingEngine.PostingCallback() {
            @Override
            public void onSuccess(String pId) {
                Logger.i(TAG, "Sale posted: " + pId);
                isPosting.postValue(false);
                postingStatus.postValue("Invoice #" + doc.docId.substring(0, 8) + " posted");
                clearLines();
            }
            @Override
            public void onError(String msg) {
                Logger.e(TAG, "Sale posting failed: " + msg);
                isPosting.postValue(false);
                postingStatus.postValue("Failed: " + msg);
            }
        });
    }

    public void voidDocument(Document doc, String userId) {
        postingEngine.voidDocument(SessionManager.getInstance().getOrgId(), 
                SessionManager.getInstance().getBranchId(), doc, userId, new PostingEngine.PostingCallback() {
            @Override public void onSuccess(String pId) {
                Logger.i(TAG, "Sale voided: " + pId);
                postingStatus.postValue("Invoice voided");
            }
            @Override public void onError(String msg) {
                Logger.e(TAG, "Sale void failed: " + msg);
                postingStatus.postValue("Void failed: " + msg);
            }
        });
    }

    public LiveData<List<Document.DocumentLine>> getLines() { return lines; }
    public LiveData<Double> getSubtotal() { return subtotal; }
    public LiveData<Double> getTaxTotal() { return taxTotal; }
    public LiveData<Double> getTotalAmount() { return totalAmount; }
    public LiveData<String> getPostingStatus() { return postingStatus; }
    public LiveData<Boolean> getIsPosting() { return isPosting; }
    public LiveData<List<Document>> getRecentSales() { return recentSales; }
    public void clearPostingStatus() { postingStatus.setValue(null); }
    private void detachHistoryListener() { if (salesRef != null && salesListener != null) salesRef.removeEventListener(salesListener); }
    @Override protected void onCleared() { super.onCleared(); detachHistoryListener(); executor.shutdown(); }
}
