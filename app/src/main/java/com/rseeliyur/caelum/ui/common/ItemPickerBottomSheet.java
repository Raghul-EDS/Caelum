package com.rseeliyur.caelum.ui.common;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.rseeliyur.caelum.databinding.BottomSheetItemPickerBinding;
import com.rseeliyur.caelum.model.Item;
import com.rseeliyur.caelum.repository.ItemRepository;
import com.rseeliyur.caelum.ui.masters.ItemsAdapter;
import com.rseeliyur.caelum.util.SessionManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ItemPickerBottomSheet extends BottomSheetDialogFragment {

    public interface OnItemClickListener {
        void onItemClick(Item item);
    }

    private BottomSheetItemPickerBinding binding;
    private OnItemClickListener listener;
    private List<Item> allItems = new ArrayList<>();
    private ItemsAdapter adapter;
    private ItemRepository repository;

    public void setOnItemClickListener(OnItemClickListener listener) {
        this.listener = listener;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = BottomSheetItemPickerBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        repository = new ItemRepository();

        adapter = new ItemsAdapter(item -> {
            if (listener != null) {
                listener.onItemClick(item);
                dismiss();
            }
        });

        binding.rvItems.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.rvItems.setAdapter(adapter);

        repository.getAllItems().observe(getViewLifecycleOwner(), items -> {
            allItems = items != null ? items : new ArrayList<>();
            filter(binding.etSearch.getText() != null ? binding.etSearch.getText().toString() : "");
        });

        repository.observeStock(SessionManager.getInstance().getBranchId()).observe(getViewLifecycleOwner(),
                stockMap -> adapter.setStockMap(stockMap));

        binding.etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                filter(s != null ? s.toString() : "");
            }
            @Override
            public void afterTextChanged(Editable s) {}
        });
    }

    private void filter(String query) {
        String q = query.trim().toLowerCase(Locale.getDefault());
        List<Item> filtered = new ArrayList<>();
        for (Item i : allItems) {
            if (!i.active) continue;
            if (q.isEmpty()
                    || (i.name != null && i.name.toLowerCase(Locale.getDefault()).contains(q))
                    || (i.sku != null && i.sku.toLowerCase(Locale.getDefault()).contains(q))
                    || (i.category != null && i.category.toLowerCase(Locale.getDefault()).contains(q))) {
                filtered.add(i);
            }
        }
        adapter.submitList(filtered);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (repository != null) repository.cleanup();
        binding = null;
    }
}
