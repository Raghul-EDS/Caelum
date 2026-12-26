package com.rseeliyur.caelum.engine;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.MutableData;
import com.google.firebase.database.Transaction;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.rseeliyur.caelum.model.Document;
import com.rseeliyur.caelum.model.Journal;
import com.rseeliyur.caelum.model.PostingLock;
import com.rseeliyur.caelum.model.Stock;
import com.rseeliyur.caelum.model.StockMovement;
import com.rseeliyur.caelum.util.FirebasePaths;
import com.rseeliyur.caelum.util.FirebaseUtil;
import com.rseeliyur.caelum.util.Logger;
import com.rseeliyur.caelum.util.SessionManager;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class PostingEngine {

    private static final String TAG = "PostingEngine";
    private static final String PENDING_LOCKS = "__pendingPostingLocks";
    private static final Type UPDATE_MAP_TYPE = new TypeToken<HashMap<String, Object>>() {}.getType();
    private static final Gson GSON = new Gson();

    public interface PostingCallback {
        void onSuccess(String postingId);
        void onError(String message);
    }

    private final FirebaseDatabase database;

    public PostingEngine() {
        this.database = FirebaseUtil.getDatabase();
    }

    public void postDocument(final String orgId, final String branchId, final Document doc, final String userId, final PostingCallback callback) {
        if (orgId == null || orgId.isEmpty() || branchId == null || branchId.isEmpty()) {
            Logger.e(TAG, "Post aborted: Org or Branch ID is null");
            callback.onError("Organization and branch must be selected before posting.");
            return;
        }
        if (doc == null || doc.postingId == null || doc.postingId.isEmpty()) {
            Logger.e(TAG, "Post aborted: Missing postingId for document type " + (doc != null ? doc.type : "null"));
            callback.onError("Missing postingId for idempotency.");
            return;
        }
        if (doc.lines == null || doc.lines.isEmpty()) {
            Logger.e(TAG, "Post aborted: Document has no lines. Doc ID: " + doc.docId);
            callback.onError("Document must contain at least one line item.");
            return;
        }
        boolean isAdjust = "ADJUST".equals(doc.type);
        SessionManager session = SessionManager.getInstance();
        if (!session.canPost()
                || ("SALE".equals(doc.type) && !session.canManageSales())
                || ("PURCHASE".equals(doc.type) && !session.canManagePurchase())
                || (isAdjust && !session.canManageInventory())) {
            callback.onError("Your role is not allowed to post this transaction.");
            return;
        }
        for (Document.DocumentLine line : doc.lines) {
            if (line.itemId == null || line.unitPrice < 0 || (isAdjust ? line.quantity < 0 : line.quantity <= 0)) {
                Logger.e(TAG, "Post aborted: Invalid line item qty/price. Item ID: " + line.itemId);
                callback.onError("Invalid line item quantity or price.");
                return;
            }
        }

        final String[] abortReason = new String[1];
        DatabaseReference orgRef = database.getReference(FirebasePaths.getOrgPath(orgId));
        DatabaseReference stockRef = database.getReference(FirebasePaths.getStockPath(orgId, branchId));

        orgRef.child("postings").child(doc.postingId).get().addOnCompleteListener(existingPosting -> {
            if (!existingPosting.isSuccessful()) {
                String message = existingPosting.getException() != null
                        ? existingPosting.getException().getMessage() : "Could not verify posting status.";
                callback.onError(message);
                return;
            }
            if (existingPosting.getResult() != null && existingPosting.getResult().exists()) {
                callback.onError("Duplicate posting prevented.");
                return;
            }

            stockRef.runTransaction(new Transaction.Handler() {
            @NonNull
            @Override
            public Transaction.Result doTransaction(@NonNull MutableData currentData) {
                abortReason[0] = null;

                // Keep a durable lock record so a retry can safely finish a partially completed post.
                if (currentData.child(PENDING_LOCKS).child(doc.postingId).getValue() != null) {
                    abortReason[0] = "Posting already exists.";
                    return Transaction.abort();
                }

                long timestamp = System.currentTimeMillis();
                Map<String, Object> updates = new HashMap<>();
                List<Journal.JournalLine> journalLines = new ArrayList<>();

                double totalCogs = 0;
                double totalAdjustValueDelta = 0;

                for (Document.DocumentLine line : doc.lines) {
                    MutableData stockData = currentData.child(line.itemId);
                    Stock stock = stockData.getValue(Stock.class);
                    if (stock == null) stock = new Stock(0, 0, 0, 0, null);

                    double oldQty = stock.qtyOnHand;
                    double oldAvgCost = stock.avgCost > 0 ? stock.avgCost : line.unitPrice;
                    double newAvgCost = oldAvgCost;
                    double qtyDelta;
                    double newQty;

                    if (isAdjust) {
                        newQty = line.quantity; // Target stock quantity
                        qtyDelta = newQty - oldQty;
                        if (Math.abs(qtyDelta) < 0.0001) {
                            abortReason[0] = "New stock quantity matches current quantity for " + line.itemName;
                            return Transaction.abort();
                        }
                        totalAdjustValueDelta += (qtyDelta * oldAvgCost);
                    } else {
                        qtyDelta = calculateQtyDelta(doc.type, line.quantity);
                        if ("SALE".equals(doc.type) && oldQty < line.quantity) {
                            abortReason[0] = "Insufficient stock for " + (line.itemName != null ? line.itemName : line.itemId)
                                    + " (available: " + oldQty + ").";
                            return Transaction.abort();
                        }
                        newQty = oldQty + qtyDelta;
                        if ("PURCHASE".equals(doc.type)) {
                            newAvgCost = calculateNewAvgCost(oldQty, stock.avgCost, line.quantity, line.unitPrice);
                        } else if ("SALE".equals(doc.type)) {
                            totalCogs += (line.quantity * oldAvgCost);
                        }
                    }

                    stock.qtyOnHand = newQty;
                    stock.avgCost = newAvgCost;
                    stock.lastUpdatedAt = timestamp;
                    stock.lastTxId = doc.docId;
                    stockData.setValue(stock);

                    String moveId = "MOVE-" + doc.docId + "-" + line.itemId;
                    StockMovement move = new StockMovement(moveId, line.itemId, doc.type, qtyDelta,
                            "PURCHASE".equals(doc.type) ? line.unitPrice : oldAvgCost, timestamp, doc.docId);
                    updates.put("ledger/" + branchId + "/stock_movements/" + moveId, move);
                }

                // 2. Journal Generation
                if ("PURCHASE".equals(doc.type)) {
                    journalLines.add(new Journal.JournalLine("12000", doc.totalAmount, 0)); // Dr Inventory
                    journalLines.add(new Journal.JournalLine("21000", 0, doc.totalAmount)); // Cr Accounts Payable
                } else if ("SALE".equals(doc.type)) {
                    journalLines.add(new Journal.JournalLine("11000", doc.totalAmount, 0)); // Dr Cash/AR
                    journalLines.add(new Journal.JournalLine("41000", 0, doc.totalAmount)); // Cr Revenue
                    if (totalCogs > 0) {
                        journalLines.add(new Journal.JournalLine("51000", totalCogs, 0));    // Dr COGS
                        journalLines.add(new Journal.JournalLine("12000", 0, totalCogs));    // Cr Inventory
                    }
                } else if (isAdjust) {
                    double absVal = Math.abs(totalAdjustValueDelta);
                    if (absVal < 0.001) absVal = 0.0;
                    if (totalAdjustValueDelta >= 0) {
                        journalLines.add(new Journal.JournalLine("12000", absVal, 0)); // Dr Inventory
                        journalLines.add(new Journal.JournalLine("52000", 0, absVal)); // Cr Inventory Adjustment
                    } else {
                        journalLines.add(new Journal.JournalLine("52000", absVal, 0)); // Dr Inventory Adjustment
                        journalLines.add(new Journal.JournalLine("12000", 0, absVal)); // Cr Inventory
                    }
                    doc.totalAmount = absVal;
                }

                // Double-Entry Validation
                if (!isJournalBalanced(journalLines)) {
                    abortReason[0] = "Journal entry unbalanced. Sum(Dr) != Sum(Cr)";
                    return Transaction.abort();
                }

                String journalId = "JRN-" + doc.docId;
                Journal journal = new Journal(journalId, timestamp, doc.type, doc.docId,
                        doc.type + " · " + (doc.partnerId != null ? doc.partnerId : doc.docId), journalLines);
                updates.put("ledger/" + branchId + "/journals/" + journalId, journal);

                // 3. Persist Document & Posting Lock
                updates.put("postings/" + doc.postingId, new PostingLock(doc.type, doc.docId, timestamp, userId));
                String docTypePath = "PURCHASE".equals(doc.type) ? "purchases" : (isAdjust ? "adjustments" : "sales");
                String docPath = "documents/" + branchId + "/" + docTypePath + "/" + doc.docId;

                doc.status = "POSTED";
                updates.put(docPath, doc);

                currentData.child(PENDING_LOCKS).child(doc.postingId).child("status").setValue("PENDING");
                currentData.child(PENDING_LOCKS).child(doc.postingId).child("payload")
                        .setValue(GSON.toJson(updates));

                return Transaction.success(currentData);
            }

            @Override
            public void onComplete(@Nullable DatabaseError error, boolean committed, @Nullable DataSnapshot currentData) {
                DataSnapshot lock = currentData != null
                        ? currentData.child(PENDING_LOCKS).child(doc.postingId) : null;
                String status = lock != null ? lock.child("status").getValue(String.class) : null;
                if ("COMPLETED".equals(status)) {
                    callback.onError("Duplicate posting prevented.");
                    return;
                }
                String payload = lock != null ? lock.child("payload").getValue(String.class) : null;
                if (committed || ("PENDING".equals(status) && payload != null)) {
                    if (payload == null) {
                        callback.onError("Posting is pending but its recovery data is missing.");
                        return;
                    }
                    completePendingPosting(orgRef, stockRef, doc, payload, callback);
                } else {
                    String reason = abortReason[0] != null ? abortReason[0]
                            : (error != null ? error.getMessage() : "Transaction failed");
                    Logger.e(TAG, "Post failed for " + doc.docId + ": " + reason);
                    callback.onError(reason);
                }
            }
            });
        });
    }

    private void completePendingPosting(DatabaseReference orgRef, DatabaseReference stockRef,
                                        Document doc, String payload, PostingCallback callback) {
        final Map<String, Object> updates;
        try {
            updates = GSON.fromJson(payload, UPDATE_MAP_TYPE);
        } catch (Exception e) {
            callback.onError("Could not recover the pending posting: " + e.getMessage());
            return;
        }
        if (updates == null || updates.isEmpty()) {
            callback.onError("Pending posting recovery data is empty.");
            return;
        }
        String lockPath = "stock/" + stockRef.getKey() + "/" + PENDING_LOCKS + "/" + doc.postingId;
        updates.put(lockPath + "/status", "COMPLETED");
        updates.put(lockPath + "/payload", null);
        orgRef.updateChildren(updates, (error, reference) -> {
            if (error != null) {
                Logger.e(TAG, "Could not finalize posting " + doc.docId + ": " + error.getMessage());
                callback.onError("Posting could not be finalized: " + error.getMessage());
            } else {
                Logger.i(TAG, "Posted " + doc.type + ": " + doc.docId);
                callback.onSuccess(doc.postingId);
            }
        });
    }

    public void voidDocument(final String orgId, final String branchId, final Document doc, final String userId, final PostingCallback callback) {
        if (doc == null || !"POSTED".equals(doc.status)) {
            Logger.e(TAG, "Void aborted: Document not POSTED");
            callback.onError("Only POSTED documents can be voided.");
            return;
        }

        final String[] abortReason = new String[1];
        DatabaseReference orgRef = database.getReference(FirebasePaths.getOrgPath(orgId));

        orgRef.runTransaction(new Transaction.Handler() {
            @NonNull
            @Override
            public Transaction.Result doTransaction(@NonNull MutableData currentData) {
                abortReason[0] = null;
                String voidPostingId = "VOID-" + doc.postingId;
                if (currentData.child("postings").child(voidPostingId).getValue() != null) {
                    abortReason[0] = "Document already voided.";
                    return Transaction.abort();
                }

                long timestamp = System.currentTimeMillis();
                Map<String, Object> updates = new HashMap<>();
                List<Journal.JournalLine> journalLines = new ArrayList<>();

                for (Document.DocumentLine line : doc.lines) {
                    MutableData stockData = currentData.child("stock").child(branchId).child(line.itemId);
                    Stock stock = stockData.getValue(Stock.class);
                    if (stock != null) {
                        double qtyDelta = calculateQtyDelta(doc.type, line.quantity);
                        stock.qtyOnHand += qtyDelta;
                        stock.lastUpdatedAt = timestamp;
                        stock.lastTxId = "VOID-" + doc.docId;
                        stockData.setValue(stock);

                        String moveId = "MOVE-VOID-" + doc.docId + "-" + line.itemId;
                        StockMovement move = new StockMovement(moveId, line.itemId, "VOID_" + doc.type, qtyDelta, 0, timestamp, doc.docId);
                        updates.put("ledger/" + branchId + "/stock_movements/" + moveId, move);
                    }
                }

                journalLines.addAll(generateVoidJournalLines(doc));
                if (!journalLines.isEmpty() && !isJournalBalanced(journalLines)) {
                    abortReason[0] = "Reversal unbalanced.";
                    return Transaction.abort();
                }

                if (!journalLines.isEmpty()) {
                    String journalId = "JRN-VOID-" + doc.docId;
                    Journal journal = new Journal(journalId, timestamp, "VOID_" + doc.type, doc.docId, "Void " + doc.type, journalLines);
                    updates.put("ledger/" + branchId + "/journals/" + journalId, journal);
                }

                updates.put("postings/" + voidPostingId, new PostingLock("VOID_" + doc.type, doc.docId, timestamp, userId));
                String docTypePath = "PURCHASE".equals(doc.type) ? "purchases" : "sales";
                updates.put("documents/" + branchId + "/" + docTypePath + "/" + doc.docId + "/status", "VOIDED");

                for (Map.Entry<String, Object> entry : updates.entrySet()) {
                    currentData.child(entry.getKey()).setValue(entry.getValue());
                }

                return Transaction.success(currentData);
            }

            @Override
            public void onComplete(@Nullable DatabaseError error, boolean committed, @Nullable DataSnapshot currentData) {
                if (committed) {
                    Logger.i(TAG, "Voided " + doc.type + ": " + doc.docId);
                    callback.onSuccess("VOID-" + doc.postingId);
                } else {
                    String reason = abortReason[0] != null ? abortReason[0] : (error != null ? error.getMessage() : "Void failed");
                    Logger.e(TAG, "Void failed for " + doc.docId + ": " + reason);
                    callback.onError(reason);
                }
            }
        });
    }

    public static boolean isJournalBalanced(List<Journal.JournalLine> lines) {
        if (lines == null || lines.isEmpty()) return false;
        double totalDebit = 0, totalCredit = 0;
        for (Journal.JournalLine jl : lines) {
            totalDebit += jl.debit;
            totalCredit += jl.credit;
        }
        return Math.abs(totalDebit - totalCredit) < 0.001;
    }

    public static double calculateQtyDelta(String docType, double quantity) {
        if ("PURCHASE".equals(docType)) return quantity;
        if ("SALE".equals(docType)) return -quantity;
        return 0;
    }

    private double calculateNewAvgCost(double oQ, double oC, double nQ, double nP) {
        double tQ = oQ + nQ;
        if (tQ <= 0) return nP;
        return ((oQ * oC) + (nQ * nP)) / tQ;
    }

    public static List<Journal.JournalLine> generateVoidJournalLines(Document doc) {
        List<Journal.JournalLine> lines = new ArrayList<>();
        if ("PURCHASE".equals(doc.type)) {
            lines.add(new Journal.JournalLine("12000", 0, doc.totalAmount));
            lines.add(new Journal.JournalLine("21000", doc.totalAmount, 0));
        } else if ("SALE".equals(doc.type)) {
            lines.add(new Journal.JournalLine("11000", 0, doc.totalAmount));
            lines.add(new Journal.JournalLine("41000", doc.totalAmount, 0));
        }
        return lines;
    }
}
