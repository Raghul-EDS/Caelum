package com.rseeliyur.caelum.engine;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.rseeliyur.caelum.model.Item;
import com.rseeliyur.caelum.model.Stock;
import com.rseeliyur.caelum.util.FirebasePaths;
import com.rseeliyur.caelum.util.FirebaseUtil;
import com.rseeliyur.caelum.util.Logger;
import com.rseeliyur.caelum.util.SessionManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class StockWatchManager {

    private static final String TAG = "StockWatchManager";

    public static class AlertEntry {
        public final String itemId;
        public final String itemName;
        public final String sku;
        public final double qtyOnHand;
        public final double reorderLevel;
        public final String severity; // CRITICAL (out of stock), WARNING (low stock)
        public final String message;

        public AlertEntry(String itemId, String itemName, String sku, double qtyOnHand, double reorderLevel, String severity, String message) {
            this.itemId = itemId;
            this.itemName = itemName;
            this.sku = sku;
            this.qtyOnHand = qtyOnHand;
            this.reorderLevel = reorderLevel;
            this.severity = severity;
            this.message = message;
        }
    }

    private final FirebaseDatabase database;
    private final MutableLiveData<List<String>> alerts = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<AlertEntry>> alertEntries = new MutableLiveData<>(new ArrayList<>());

    private DatabaseReference itemsRef;
    private DatabaseReference stockRef;
    private ValueEventListener itemsListener;
    private ValueEventListener stockListener;

    private final Map<String, Item> latestItems = new HashMap<>();
    private final Map<String, Stock> latestStock = new HashMap<>();

    public StockWatchManager() {
        this.database = FirebaseUtil.getDatabase();
    }

    public LiveData<List<String>> getAlerts() {
        return alerts;
    }

    public LiveData<List<AlertEntry>> getAlertEntries() {
        return alertEntries;
    }

    public void startWatching() {
        stopWatching();

        String orgId = SessionManager.getInstance().getOrgId();
        String branchId = SessionManager.getInstance().getBranchId();
        if (orgId == null || branchId == null) return;

        itemsRef = database.getReference(FirebasePaths.getItemsPath(orgId));
        stockRef = database.getReference(FirebasePaths.getStockPath(orgId, branchId));

        itemsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                latestItems.clear();
                for (DataSnapshot ds : snapshot.getChildren()) {
                    Item item = ds.getValue(Item.class);
                    if (item != null) {
                        if (item.itemId == null) item.itemId = ds.getKey();
                        latestItems.put(ds.getKey(), item);
                    }
                }
                recomputeAlerts();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Logger.e(TAG, "Items listener failed: " + error.getMessage());
            }
        };

        stockListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                latestStock.clear();
                for (DataSnapshot ds : snapshot.getChildren()) {
                    if ("__pendingPostingLocks".equals(ds.getKey())) continue;
                    Stock stock = ds.getValue(Stock.class);
                    if (stock != null) {
                        latestStock.put(ds.getKey(), stock);
                    }
                }
                recomputeAlerts();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Logger.e(TAG, "Stock listener failed: " + error.getMessage());
            }
        };

        itemsRef.addValueEventListener(itemsListener);
        stockRef.addValueEventListener(stockListener);
    }

    private void recomputeAlerts() {
        List<String> stringAlerts = new ArrayList<>();
        List<AlertEntry> entries = new ArrayList<>();

        for (Map.Entry<String, Item> entry : latestItems.entrySet()) {
            Item item = entry.getValue();
            if (!item.active) continue;
            Stock stock = latestStock.get(entry.getKey());
            double qty = stock != null ? stock.qtyOnHand : 0.0;
            if (qty <= 0) {
                String msg = "Out of stock — reorder immediately";
                stringAlerts.add("Out of Stock: " + item.name);
                entries.add(new AlertEntry(entry.getKey(), item.name, item.sku, qty, item.reorderLevel, "CRITICAL", msg));
            } else if (stock != null && StockVelocityWatcher.isLowStock(stock, item)) {
                String msg = "Low stock (" + qty + " left, reorder at " + item.reorderLevel + ")";
                stringAlerts.add("Low Stock: " + item.name + " (" + qty + " left)");
                entries.add(new AlertEntry(entry.getKey(), item.name, item.sku, qty, item.reorderLevel, "WARNING", msg));
            }
        }

        alerts.postValue(stringAlerts);
        alertEntries.postValue(entries);
    }

    public void stopWatching() {
        if (itemsRef != null && itemsListener != null) {
            itemsRef.removeEventListener(itemsListener);
        }
        if (stockRef != null && stockListener != null) {
            stockRef.removeEventListener(stockListener);
        }
        itemsListener = null;
        stockListener = null;
    }
}
