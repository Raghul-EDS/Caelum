package com.rseeliyur.caelum.ui.dashboard;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.rseeliyur.caelum.model.Document;
import com.rseeliyur.caelum.model.Item;
import com.rseeliyur.caelum.model.Organization;
import com.rseeliyur.caelum.model.Stock;
import com.rseeliyur.caelum.util.FirebasePaths;
import com.rseeliyur.caelum.util.FirebaseUtil;
import com.rseeliyur.caelum.util.FormatUtil;
import com.rseeliyur.caelum.util.Logger;
import com.rseeliyur.caelum.util.SessionManager;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class DashboardViewModel extends ViewModel {

    private static final String TAG = "DashboardViewModel";

    public static class DailyTrendPoint {
        public final String dayLabel;
        public final float sales;
        public final float purchases;

        public DailyTrendPoint(String dayLabel, float sales, float purchases) {
            this.dayLabel = dayLabel;
            this.sales = sales;
            this.purchases = purchases;
        }
    }

    private final MutableLiveData<Double> todaySales = new MutableLiveData<>(0.0);
    private final MutableLiveData<Double> todayPurchases = new MutableLiveData<>(0.0);
    private final MutableLiveData<Double> totalSales = new MutableLiveData<>(0.0);
    private final MutableLiveData<Double> inventoryValue = new MutableLiveData<>(0.0);
    private final MutableLiveData<Integer> totalItemsCount = new MutableLiveData<>(0);
    private final MutableLiveData<Integer> lowStockCount = new MutableLiveData<>(0);
    private final MutableLiveData<Integer> activeUsersCount = new MutableLiveData<>(0);
    private final MutableLiveData<List<DailyTrendPoint>> trendPoints = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<Document>> recentDocuments = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<Organization.Branch>> branches = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<String> orgName = new MutableLiveData<>(SessionManager.getInstance().getOrgName());
    private final MutableLiveData<Long> lastSyncedAt = new MutableLiveData<>(0L);
    private final MutableLiveData<Boolean> isLoading = new MutableLiveData<>(true);

    private final FirebaseDatabase db = FirebaseUtil.getDatabase();

    private DatabaseReference orgMetaRef, itemsRef, usersRef, branchesRef;
    private DatabaseReference stockRef, salesRef, purchasesRef;
    private ValueEventListener orgMetaListener, itemsListener, usersListener, branchesListener;
    private ValueEventListener stockListener, salesListener, purchasesListener;

    private final Map<String, Item> itemsMap = new HashMap<>();
    private final Map<String, Stock> stockMap = new HashMap<>();
    private final List<Document> salesDocs = new ArrayList<>();
    private final List<Document> purchaseDocs = new ArrayList<>();

    private String currentOrgId;
    private String currentBranchId;

    public DashboardViewModel() {
        currentOrgId = SessionManager.getInstance().getOrgId();
        currentBranchId = SessionManager.getInstance().getBranchId();
        attachOrgListeners();
        attachBranchListeners(currentBranchId);
    }

    public void switchBranch(String branchId, String branchName) {
        SessionManager.getInstance().setSelectedBranch(branchId, branchName);
        if (branchId == null || branchId.equals(currentBranchId)) return;
        currentBranchId = branchId;
        attachBranchListeners(branchId);
    }

    public void refresh() {
        attachBranchListeners(SessionManager.getInstance().getBranchId());
    }

    private void attachOrgListeners() {
        if (currentOrgId == null) {
            isLoading.setValue(false);
            return;
        }

        orgMetaRef = db.getReference(FirebasePaths.getOrgPath(currentOrgId)).child("meta");
        orgMetaListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Organization.Meta meta = snapshot.getValue(Organization.Meta.class);
                if (meta != null) {
                    SessionManager.getInstance().setOrgMeta(meta.name, meta.currency);
                    orgName.setValue(SessionManager.getInstance().getOrgName());
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Logger.e(TAG, "Org meta fetch failed: " + error.getMessage());
            }
        };
        orgMetaRef.addValueEventListener(orgMetaListener);

        SessionManager session = SessionManager.getInstance();
        if (session.canManageMasters() || session.canManageInventory() || session.canManageFinance()) {
            itemsRef = db.getReference(FirebasePaths.getItemsPath(currentOrgId));
            itemsListener = new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    itemsMap.clear();
                    int activeItems = 0;
                    for (DataSnapshot ds : snapshot.getChildren()) {
                        Item item = ds.getValue(Item.class);
                        if (item != null) {
                            if (item.itemId == null) item.itemId = ds.getKey();
                            itemsMap.put(ds.getKey(), item);
                            if (item.active) activeItems++;
                        }
                    }
                    totalItemsCount.setValue(activeItems);
                    recomputeInventoryMetrics();
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    Logger.e(TAG, "Items sync failed: " + error.getMessage());
                }
            };
            itemsRef.addValueEventListener(itemsListener);
        }

        if (session.canManageUsers()) {
            usersRef = db.getReference(FirebasePaths.getUsersPath(currentOrgId));
            usersListener = new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    int count = 0;
                    for (DataSnapshot ds : snapshot.getChildren()) {
                        Boolean active = ds.child("active").getValue(Boolean.class);
                        if (Boolean.TRUE.equals(active)) count++;
                    }
                    activeUsersCount.setValue(Math.max(count, 1));
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    Logger.e(TAG, "Users count fetch failed: " + error.getMessage());
                }
            };
            usersRef.addValueEventListener(usersListener);
        }

        if (session.canSwitchBranch()) {
            branchesRef = db.getReference(FirebasePaths.getBranchesPath(currentOrgId));
            branchesListener = new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    List<Organization.Branch> list = new ArrayList<>();
                    for (DataSnapshot ds : snapshot.getChildren()) {
                        Organization.Branch b = ds.getValue(Organization.Branch.class);
                        if (b != null) {
                            b.branchId = ds.getKey();
                            if (b.active) list.add(b);
                        }
                    }
                    branches.setValue(list);
                    if (currentBranchId == null && !list.isEmpty()) {
                        currentBranchId = list.get(0).branchId;
                        SessionManager.getInstance().setSelectedBranch(list.get(0).branchId, list.get(0).name);
                        attachBranchListeners(currentBranchId);
                    }
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    Logger.e(TAG, "Branches fetch failed: " + error.getMessage());
                }
            };
            branchesRef.addValueEventListener(branchesListener);
        } else {
            branches.setValue(new ArrayList<>());
        }
    }

    private void attachBranchListeners(String branchId) {
        detachBranchListeners();
        if (currentOrgId == null || branchId == null) {
            isLoading.setValue(false);
            return;
        }
        isLoading.setValue(true);

        SessionManager session = SessionManager.getInstance();
        if (session.canManageMasters() || session.canManageInventory() || session.canManageFinance()) {
            stockRef = db.getReference(FirebasePaths.getStockPath(currentOrgId, branchId));
            stockListener = new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    stockMap.clear();
                    for (DataSnapshot ds : snapshot.getChildren()) {
                        if ("__pendingPostingLocks".equals(ds.getKey())) continue;
                        Stock s = ds.getValue(Stock.class);
                        if (s != null) stockMap.put(ds.getKey(), s);
                    }
                    recomputeInventoryMetrics();
                    lastSyncedAt.setValue(System.currentTimeMillis());
                    isLoading.setValue(false);
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    Logger.e(TAG, "Stock sync failed: " + error.getMessage());
                    isLoading.setValue(false);
                }
            };
            stockRef.addValueEventListener(stockListener);
        }

        if (session.canManageSales() || session.canManageFinance()) {
            salesRef = db.getReference(FirebasePaths.getSalesPath(currentOrgId, branchId));
            salesListener = new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    salesDocs.clear();
                    for (DataSnapshot ds : snapshot.getChildren()) {
                        Document doc = ds.getValue(Document.class);
                        if (doc != null) {
                            if (doc.docId == null) doc.docId = ds.getKey();
                            if (doc.type == null) doc.type = "SALE";
                            salesDocs.add(doc);
                        }
                    }
                    recomputeDocumentMetrics();
                    lastSyncedAt.setValue(System.currentTimeMillis());
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    Logger.e(TAG, "Sales metrics sync failed: " + error.getMessage());
                }
            };
            salesRef.addValueEventListener(salesListener);
        }

        if (session.canManagePurchase() || session.canManageFinance()) {
            purchasesRef = db.getReference(FirebasePaths.getPurchasesPath(currentOrgId, branchId));
            purchasesListener = new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    purchaseDocs.clear();
                    for (DataSnapshot ds : snapshot.getChildren()) {
                        Document doc = ds.getValue(Document.class);
                        if (doc != null) {
                            if (doc.docId == null) doc.docId = ds.getKey();
                            if (doc.type == null) doc.type = "PURCHASE";
                            purchaseDocs.add(doc);
                        }
                    }
                    recomputeDocumentMetrics();
                    lastSyncedAt.setValue(System.currentTimeMillis());
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    Logger.e(TAG, "Purchases metrics sync failed: " + error.getMessage());
                }
            };
            purchasesRef.addValueEventListener(purchasesListener);
        }
    }

    private void recomputeInventoryMetrics() {
        double totalValue = 0;
        int lowCount = 0;

        for (Map.Entry<String, Item> entry : itemsMap.entrySet()) {
            Item item = entry.getValue();
            if (!item.active) continue;
            Stock stock = stockMap.get(entry.getKey());
            if (stock != null) {
                double unitCost = stock.avgCost > 0 ? stock.avgCost : item.purchasePrice;
                totalValue += (Math.max(0, stock.qtyOnHand) * unitCost);
                if (stock.qtyOnHand <= item.reorderLevel) {
                    lowCount++;
                }
            } else if (item.reorderLevel > 0) {
                lowCount++;
            }
        }
        inventoryValue.setValue(totalValue);
        lowStockCount.setValue(lowCount);
    }

    private void recomputeDocumentMetrics() {
        String todayKey = FormatUtil.dayKey(System.currentTimeMillis());
        double todaySalesSum = 0;
        double todayPurchaseSum = 0;
        double allTimeSales = 0;

        Map<String, float[]> dayTotals = new HashMap<>();
        List<String> orderedKeys = new ArrayList<>();
        List<String> orderedLabels = new ArrayList<>();

        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, -6);
        for (int i = 0; i < 7; i++) {
            long ts = cal.getTimeInMillis();
            String key = FormatUtil.dayKey(ts);
            orderedKeys.add(key);
            orderedLabels.add(FormatUtil.shortDay(ts));
            dayTotals.put(key, new float[]{0f, 0f});
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }

        List<Document> combined = new ArrayList<>();

        for (Document doc : salesDocs) {
            combined.add(doc);
            if ("VOIDED".equals(doc.status)) continue;
            allTimeSales += doc.totalAmount;
            String dk = FormatUtil.dayKey(doc.date);
            if (todayKey.equals(dk)) todaySalesSum += doc.totalAmount;
            float[] bucket = dayTotals.get(dk);
            if (bucket != null) bucket[0] += (float) doc.totalAmount;
        }

        for (Document doc : purchaseDocs) {
            combined.add(doc);
            if ("VOIDED".equals(doc.status)) continue;
            String dk = FormatUtil.dayKey(doc.date);
            if (todayKey.equals(dk)) todayPurchaseSum += doc.totalAmount;
            float[] bucket = dayTotals.get(dk);
            if (bucket != null) bucket[1] += (float) doc.totalAmount;
        }

        List<DailyTrendPoint> points = new ArrayList<>();
        for (int i = 0; i < orderedKeys.size(); i++) {
            float[] bucket = dayTotals.get(orderedKeys.get(i));
            points.add(new DailyTrendPoint(orderedLabels.get(i), bucket[0], bucket[1]));
        }

        Collections.sort(combined, (a, b) -> Long.compare(b.date, a.date));
        List<Document> recent = combined.size() > 6 ? new ArrayList<>(combined.subList(0, 6)) : combined;

        todaySales.setValue(todaySalesSum);
        todayPurchases.setValue(todayPurchaseSum);
        totalSales.setValue(allTimeSales);
        trendPoints.setValue(points);
        recentDocuments.setValue(recent);
    }

    private void detachBranchListeners() {
        if (stockRef != null && stockListener != null) stockRef.removeEventListener(stockListener);
        if (salesRef != null && salesListener != null) salesRef.removeEventListener(salesListener);
        if (purchasesRef != null && purchasesListener != null) purchasesRef.removeEventListener(purchasesListener);
        stockListener = null;
        salesListener = null;
        purchasesListener = null;
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        if (orgMetaRef != null && orgMetaListener != null) orgMetaRef.removeEventListener(orgMetaListener);
        if (itemsRef != null && itemsListener != null) itemsRef.removeEventListener(itemsListener);
        if (usersRef != null && usersListener != null) usersRef.removeEventListener(usersListener);
        if (branchesRef != null && branchesListener != null) branchesRef.removeEventListener(branchesListener);
        detachBranchListeners();
    }

    public LiveData<Double> getTodaySales() { return todaySales; }
    public LiveData<Double> getTodayPurchases() { return todayPurchases; }
    public LiveData<Double> getTotalSales() { return totalSales; }
    public LiveData<Double> getInventoryValue() { return inventoryValue; }
    public LiveData<Integer> getTotalItemsCount() { return totalItemsCount; }
    public LiveData<Integer> getLowStockCount() { return lowStockCount; }
    public LiveData<Integer> getActiveUsersCount() { return activeUsersCount; }
    public LiveData<List<DailyTrendPoint>> getTrendPoints() { return trendPoints; }
    public LiveData<List<Document>> getRecentDocuments() { return recentDocuments; }
    public LiveData<List<Organization.Branch>> getBranches() { return branches; }
    public LiveData<String> getOrgName() { return orgName; }
    public LiveData<Long> getLastSyncedAt() { return lastSyncedAt; }
    public LiveData<Boolean> getIsLoading() { return isLoading; }
}
