package com.rseeliyur.caelum.ui.inventory;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;

import com.google.firebase.auth.FirebaseAuth;
import com.rseeliyur.caelum.databinding.FragmentStockAdjustmentBinding;
import com.rseeliyur.caelum.engine.PostingEngine;
import com.rseeliyur.caelum.model.Document;
import com.rseeliyur.caelum.model.Item;
import com.rseeliyur.caelum.model.Stock;
import com.rseeliyur.caelum.repository.ItemRepository;
import com.rseeliyur.caelum.ui.common.ItemPickerBottomSheet;
import com.rseeliyur.caelum.util.DebouncedClickListener;
import com.rseeliyur.caelum.util.FormatUtil;
import com.rseeliyur.caelum.util.SessionManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class AdjustmentFragment extends Fragment {

    private FragmentStockAdjustmentBinding binding;
    private Item selectedItem;
    private Map<String, Stock> latestStockMap = new HashMap<>();
    private ItemRepository itemRepository;
    private PostingEngine postingEngine;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentStockAdjustmentBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        itemRepository = new ItemRepository();
        postingEngine = new PostingEngine();

        if (SessionManager.getInstance().getCurrentRole() != null
                && !SessionManager.getInstance().canManageInventory()) {
            Toast.makeText(getContext(), "Access Denied: Inventory permissions required", Toast.LENGTH_LONG).show();
            Navigation.findNavController(view).navigateUp();
            return;
        }

        binding.etItem.setOnClickListener(v -> showItemPicker());
        DebouncedClickListener.set(binding.btnSubmit, v -> submitAdjustment());

        String branchId = SessionManager.getInstance().getBranchId();
        itemRepository.observeStock(branchId).observe(getViewLifecycleOwner(), stockMap -> {
            latestStockMap = stockMap != null ? stockMap : new HashMap<>();
            updateStockDisplay();
        });
    }

    private void showItemPicker() {
        ItemPickerBottomSheet picker = new ItemPickerBottomSheet();
        picker.setOnItemClickListener(item -> {
            selectedItem = item;
            binding.tilItem.setError(null);
            binding.etItem.setText(item.name);
            updateStockDisplay();
        });
        picker.show(getChildFragmentManager(), "ItemPicker");
    }

    private void updateStockDisplay() {
        if (binding == null || selectedItem == null) return;
        Stock s = selectedItem.itemId != null ? latestStockMap.get(selectedItem.itemId) : null;
        double currentQty = s != null ? s.qtyOnHand : 0.0;
        binding.etCurrentStock.setText(FormatUtil.qty(currentQty));
    }

    private void submitAdjustment() {
        if (binding == null) return;
        if (selectedItem == null) {
            binding.tilItem.setError("Please select an item");
            return;
        }
        String newQtyStr = binding.etNewStock.getText() != null
                ? binding.etNewStock.getText().toString().trim() : "";
        if (newQtyStr.isEmpty()) {
            binding.etNewStock.setError("Enter new stock count");
            return;
        }

        double newQtyValue;
        try {
            newQtyValue = Double.parseDouble(newQtyStr);
        } catch (NumberFormatException e) {
            binding.etNewStock.setError("Enter a valid number");
            return;
        }
        if (newQtyValue < 0) {
            binding.etNewStock.setError("Stock cannot be negative");
            return;
        }

        String reason = binding.etReason.getText() != null
                ? binding.etReason.getText().toString().trim() : "";
        if (reason.isEmpty()) reason = "Manual Stock Count Adjustment";

        String orgId = SessionManager.getInstance().getOrgId();
        String branchId = SessionManager.getInstance().getBranchId();
        String userId = FirebaseAuth.getInstance().getUid();
        if (orgId == null || branchId == null) {
            Toast.makeText(getContext(), "Select an organization and branch first", Toast.LENGTH_SHORT).show();
            return;
        }

        Document doc = new Document();
        doc.docId = UUID.randomUUID().toString();
        doc.type = "ADJUST";
        doc.date = System.currentTimeMillis();
        doc.partnerId = reason;
        doc.postingId = "ADJ-" + doc.docId;

        Document.DocumentLine line = new Document.DocumentLine();
        line.itemId = selectedItem.itemId;
        line.itemName = selectedItem.name;
        line.quantity = newQtyValue;
        line.unitPrice = selectedItem.purchasePrice;
        line.lineTotal = newQtyValue * selectedItem.purchasePrice;
        doc.lines = new ArrayList<>();
        doc.lines.add(line);

        binding.btnSubmit.setEnabled(false);
        postingEngine.postDocument(orgId, branchId, doc, userId != null ? userId : "anonymous", new PostingEngine.PostingCallback() {
            @Override
            public void onSuccess(String postingId) {
                if (binding == null || getContext() == null) return;
                Toast.makeText(getContext(), "Stock adjusted successfully", Toast.LENGTH_SHORT).show();
                View v = getView();
                if (v != null) Navigation.findNavController(v).navigateUp();
            }

            @Override
            public void onError(String message) {
                if (binding == null || getContext() == null) return;
                binding.btnSubmit.setEnabled(true);
                Toast.makeText(getContext(), "Error: " + message, Toast.LENGTH_LONG).show();
            }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (itemRepository != null) itemRepository.cleanup();
        binding = null;
    }
}
