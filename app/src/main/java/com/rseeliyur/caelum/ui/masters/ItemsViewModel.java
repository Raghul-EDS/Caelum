package com.rseeliyur.caelum.ui.masters;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.ViewModel;

import com.rseeliyur.caelum.model.Item;
import com.rseeliyur.caelum.model.Stock;
import com.rseeliyur.caelum.repository.ItemRepository;
import com.rseeliyur.caelum.util.SessionManager;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ItemsViewModel extends ViewModel {
    private final ItemRepository repository;
    private final LiveData<List<Item>> allItems;
    private final MediatorLiveData<Map<String, Stock>> stockMap = new MediatorLiveData<>();
    private LiveData<Map<String, Stock>> currentStockSource;
    private String loadedBranchId;

    public ItemsViewModel() {
        repository = new ItemRepository();
        allItems = repository.getAllItems();
        stockMap.setValue(new HashMap<>());
        reloadStockForBranch(SessionManager.getInstance().getBranchId());
    }

    public void reloadStockForBranch(String branchId) {
        if (branchId == null || branchId.equals(loadedBranchId)) return;
        loadedBranchId = branchId;
        if (currentStockSource != null) {
            stockMap.removeSource(currentStockSource);
        }
        currentStockSource = repository.observeStock(branchId);
        stockMap.addSource(currentStockSource, stockMap::setValue);
    }

    public LiveData<List<Item>> getAllItems() {
        return allItems;
    }

    public LiveData<Map<String, Stock>> getStockMap() {
        return stockMap;
    }

    public void addItem(Item item) {
        repository.saveItem(item);
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        repository.cleanup();
    }
}
