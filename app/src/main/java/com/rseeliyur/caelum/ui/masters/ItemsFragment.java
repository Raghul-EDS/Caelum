package com.rseeliyur.caelum.ui.masters;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.rseeliyur.caelum.R;
import com.rseeliyur.caelum.databinding.FragmentItemsBinding;
import com.rseeliyur.caelum.model.Item;
import com.rseeliyur.caelum.model.Stock;
import com.rseeliyur.caelum.util.AccessControl;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ItemsFragment extends Fragment {

    private FragmentItemsBinding binding;
    private ItemsViewModel viewModel;
    private ItemsAdapter adapter;

    private List<Item> allItems = new ArrayList<>();
    private Map<String, Stock> stockMap = new HashMap<>();
    private String currentQuery = "";
    private int currentFilterId = R.id.chip_all;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentItemsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (AccessControl.redirectIfDenied(this, R.id.itemsFragment)) return;
        viewModel = new ViewModelProvider(this).get(ItemsViewModel.class);

        adapter = new ItemsAdapter(item -> {
            Bundle args = new Bundle();
            args.putString("itemId", item.itemId);
            Navigation.findNavController(view).navigate(R.id.action_itemsFragment_to_itemEditorFragment, args);
        });

        binding.recyclerViewItems.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.recyclerViewItems.setAdapter(adapter);

        viewModel.getAllItems().observe(getViewLifecycleOwner(), items -> {
            allItems = items != null ? items : new ArrayList<>();
            updateSummaryAndList();
        });

        viewModel.getStockMap().observe(getViewLifecycleOwner(), map -> {
            stockMap = map != null ? map : new HashMap<>();
            adapter.setStockMap(stockMap);
            updateSummaryAndList();
        });

        com.rseeliyur.caelum.util.SessionManager.getInstance().getActiveBranchLive().observe(
                getViewLifecycleOwner(), branchId -> {
                    if (branchId != null) {
                        viewModel.reloadStockForBranch(branchId);
                    }
                });

        binding.etSearchItems.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentQuery = s != null ? s.toString().trim().toLowerCase(Locale.getDefault()) : "";
                applyFilters();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        binding.chipGroupFilter.setOnCheckedStateChangeListener((group, checkedIds) -> {
            currentFilterId = checkedIds.isEmpty() ? R.id.chip_all : checkedIds.get(0);
            applyFilters();
        });

        binding.fabAddItem.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.action_itemsFragment_to_itemEditorFragment));
    }

    private void updateSummaryAndList() {
        int total = allItems.size();
        int low = 0;
        int out = 0;

        for (Item item : allItems) {
            if (!item.active) continue;
            Stock s = item.itemId != null ? stockMap.get(item.itemId) : null;
            double qty = s != null ? s.qtyOnHand : 0.0;
            if (qty <= 0) out++;
            else if (qty <= item.reorderLevel) low++;
        }

        if (binding != null) {
            binding.tvSummaryTotal.setText(String.valueOf(total));
            binding.tvSummaryLow.setText(String.valueOf(low));
            binding.tvSummaryOut.setText(String.valueOf(out));
        }
        applyFilters();
    }

    private void applyFilters() {
        if (binding == null) return;
        List<Item> filtered = new ArrayList<>();

        for (Item item : allItems) {
            Stock s = item.itemId != null ? stockMap.get(item.itemId) : null;
            double qty = s != null ? s.qtyOnHand : 0.0;

            boolean matchesChip = true;
            if (currentFilterId == R.id.chip_in_stock) {
                matchesChip = item.active && qty > item.reorderLevel;
            } else if (currentFilterId == R.id.chip_low_stock) {
                matchesChip = item.active && qty > 0 && qty <= item.reorderLevel;
            } else if (currentFilterId == R.id.chip_out_stock) {
                matchesChip = item.active && qty <= 0;
            } else if (currentFilterId == R.id.chip_inactive) {
                matchesChip = !item.active;
            }

            boolean matchesQuery = currentQuery.isEmpty()
                    || (item.name != null && item.name.toLowerCase(Locale.getDefault()).contains(currentQuery))
                    || (item.sku != null && item.sku.toLowerCase(Locale.getDefault()).contains(currentQuery))
                    || (item.barcode != null && item.barcode.toLowerCase(Locale.getDefault()).contains(currentQuery))
                    || (item.category != null && item.category.toLowerCase(Locale.getDefault()).contains(currentQuery));

            if (matchesChip && matchesQuery) {
                filtered.add(item);
            }
        }

        adapter.submitList(filtered);
        boolean empty = filtered.isEmpty();
        binding.emptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.recyclerViewItems.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
