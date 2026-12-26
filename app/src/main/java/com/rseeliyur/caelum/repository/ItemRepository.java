package com.rseeliyur.caelum.repository;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.rseeliyur.caelum.model.Item;
import com.rseeliyur.caelum.model.Stock;
import com.rseeliyur.caelum.util.FirebasePaths;
import com.rseeliyur.caelum.util.FirebaseUtil;
import com.rseeliyur.caelum.util.SessionManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ItemRepository {
    private DatabaseReference itemsRef;
    private DatabaseReference stockRef;
    private ValueEventListener itemsListener;
    private ValueEventListener stockListener;

    public ItemRepository() {
        String orgId = SessionManager.getInstance().getOrgId();
        if (orgId != null) {
            itemsRef = FirebaseUtil.getDatabase().getReference(FirebasePaths.getItemsPath(orgId));
        }
    }

    public LiveData<List<Item>> getAllItems() {
        MutableLiveData<List<Item>> itemsLiveData = new MutableLiveData<>(new ArrayList<>());
        if (itemsRef == null) return itemsLiveData;

        if (itemsListener != null) {
            itemsRef.removeEventListener(itemsListener);
        }
        itemsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<Item> items = new ArrayList<>();
                for (DataSnapshot postSnapshot : snapshot.getChildren()) {
                    Item item = postSnapshot.getValue(Item.class);
                    if (item != null) {
                        if (item.itemId == null) item.itemId = postSnapshot.getKey();
                        items.add(item);
                    }
                }
                itemsLiveData.setValue(items);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                // Keep previous cached data
            }
        };
        itemsRef.addValueEventListener(itemsListener);
        return itemsLiveData;
    }

    public LiveData<Map<String, Stock>> observeStock(String branchId) {
        MutableLiveData<Map<String, Stock>> stockLiveData = new MutableLiveData<>(new HashMap<>());
        String orgId = SessionManager.getInstance().getOrgId();
        if (orgId == null || branchId == null) return stockLiveData;

        detachStockListener();
        stockRef = FirebaseUtil.getDatabase().getReference(FirebasePaths.getStockPath(orgId, branchId));
        stockListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Map<String, Stock> map = new HashMap<>();
                for (DataSnapshot ds : snapshot.getChildren()) {
                    if ("__pendingPostingLocks".equals(ds.getKey())) continue;
                    Stock s = ds.getValue(Stock.class);
                    if (s != null) {
                        map.put(ds.getKey(), s);
                    }
                }
                stockLiveData.setValue(map);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        stockRef.addValueEventListener(stockListener);
        return stockLiveData;
    }

    public boolean saveItem(Item item) {
        if (itemsRef == null) return false;
        if (!SessionManager.getInstance().canManageMasters()) {
            return false;
        }
        if (item.itemId == null || item.itemId.isEmpty()) {
            item.itemId = itemsRef.push().getKey();
        }
        if (item.itemId == null) return false;
        itemsRef.child(item.itemId).setValue(item);
        return true;
    }

    public void deleteItem(String itemId) {
        if (itemsRef == null || itemId == null) return;
        if (!SessionManager.getInstance().canManageMasters()) return;
        itemsRef.child(itemId).removeValue();
    }

    public void detachStockListener() {
        if (stockRef != null && stockListener != null) {
            stockRef.removeEventListener(stockListener);
        }
        stockListener = null;
    }

    public void cleanup() {
        if (itemsRef != null && itemsListener != null) {
            itemsRef.removeEventListener(itemsListener);
        }
        itemsListener = null;
        detachStockListener();
    }
}
