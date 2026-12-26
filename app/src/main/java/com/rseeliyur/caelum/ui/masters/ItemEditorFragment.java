package com.rseeliyur.caelum.ui.masters;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;

import com.bumptech.glide.Glide;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.rseeliyur.caelum.R;
import com.rseeliyur.caelum.databinding.FragmentItemEditorBinding;
import com.rseeliyur.caelum.model.Item;
import com.rseeliyur.caelum.util.AccessControl;
import com.rseeliyur.caelum.util.FirebasePaths;
import com.rseeliyur.caelum.util.FirebaseUtil;
import com.rseeliyur.caelum.util.SessionManager;

import java.util.Locale;

public class ItemEditorFragment extends Fragment {

    private FragmentItemEditorBinding binding;
    private DatabaseReference itemsRef;
    private String itemId;
    private Item currentItem;

    private static final String[] UNITS = {"Pcs", "Box", "Kg", "Gm", "Ltr", "Pack", "Set", "Dozen"};

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentItemEditorBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (AccessControl.redirectIfDenied(this, R.id.itemEditorFragment)) return;
        String orgId = SessionManager.getInstance().getOrgId();
        if (orgId == null) {
            Toast.makeText(getContext(), "No active organization selected", Toast.LENGTH_SHORT).show();
            return;
        }

        itemsRef = FirebaseUtil.getDatabase().getReference(FirebasePaths.getItemsPath(orgId));

        ArrayAdapter<String> unitAdapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_dropdown_item_1line, UNITS);
        binding.actvUnit.setAdapter(unitAdapter);

        TextWatcher marginWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateLiveMargin();
            }
            @Override
            public void afterTextChanged(Editable s) {}
        };
        binding.etPurchasePrice.addTextChangedListener(marginWatcher);
        binding.etSalePrice.addTextChangedListener(marginWatcher);

        binding.etImageUrl.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                previewImage(s != null ? s.toString().trim() : "");
            }
            @Override
            public void afterTextChanged(Editable s) {}
        });

        if (getArguments() != null) {
            itemId = getArguments().getString("itemId");
        }

        if (itemId != null && !itemId.isEmpty()) {
            binding.btnDelete.setVisibility(View.VISIBLE);
            loadItem();
        }

        binding.btnSave.setOnClickListener(v -> saveItem());
        binding.btnDelete.setOnClickListener(v -> confirmDelete());
    }

    private void updateLiveMargin() {
        if (binding == null) return;
        double cost = parseDoubleSafe(binding.etPurchasePrice.getText());
        double sale = parseDoubleSafe(binding.etSalePrice.getText());
        double margin = sale > 0 ? ((sale - cost) / sale) * 100.0 : 0.0;
        binding.tvLiveMargin.setText(String.format(Locale.getDefault(), "Margin: %.1f%%", margin));
    }

    private void previewImage(String url) {
        if (binding == null || getContext() == null) return;
        if (!url.isEmpty() && (url.startsWith("http://") || url.startsWith("https://"))) {
            binding.ivItemPhoto.setPadding(0, 0, 0, 0);
            binding.ivItemPhoto.setScaleType(ImageView.ScaleType.CENTER_CROP);
            binding.ivItemPhoto.clearColorFilter();
            Glide.with(this)
                    .load(url)
                    .placeholder(R.drawable.ic_image_placeholder)
                    .into(binding.ivItemPhoto);
        }
    }

    private void loadItem() {
        itemsRef.child(itemId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (binding == null) return;
                currentItem = snapshot.getValue(Item.class);
                if (currentItem != null) {
                    if (currentItem.itemId == null) currentItem.itemId = snapshot.getKey();
                    binding.etName.setText(currentItem.name);
                    binding.etSku.setText(currentItem.sku);
                    binding.etBarcode.setText(currentItem.barcode);
                    binding.etCategory.setText(currentItem.category);
                    binding.etImageUrl.setText(currentItem.imageUrl);
                    binding.actvUnit.setText(currentItem.unit != null ? currentItem.unit : "Pcs", false);
                    binding.etPurchasePrice.setText(String.valueOf(currentItem.purchasePrice));
                    binding.etSalePrice.setText(String.valueOf(currentItem.salePrice));
                    binding.etTaxRate.setText(String.valueOf(currentItem.taxRate));
                    binding.etReorderLevel.setText(String.valueOf(currentItem.reorderLevel));
                    binding.switchActive.setChecked(currentItem.active);
                    previewImage(currentItem.imageUrl != null ? currentItem.imageUrl : "");
                    updateLiveMargin();
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private void saveItem() {
        if (binding == null || itemsRef == null) return;
        String name = binding.etName.getText() != null ? binding.etName.getText().toString().trim() : "";
        if (name.isEmpty()) {
            binding.tilName.setError("Item name is required");
            return;
        }
        binding.tilName.setError(null);

        if (currentItem == null) {
            currentItem = new Item();
            currentItem.itemId = (itemId != null && !itemId.isEmpty()) ? itemId : itemsRef.push().getKey();
        }
        if (currentItem.itemId == null) {
            Toast.makeText(getContext(), "Failed to generate item ID", Toast.LENGTH_SHORT).show();
            return;
        }

        currentItem.name = name;
        currentItem.sku = binding.etSku.getText() != null ? binding.etSku.getText().toString().trim() : "";
        if (currentItem.sku.isEmpty()) {
            currentItem.sku = "SKU-" + (System.currentTimeMillis() % 100000);
        }
        currentItem.barcode = binding.etBarcode.getText() != null ? binding.etBarcode.getText().toString().trim() : "";
        currentItem.category = binding.etCategory.getText() != null ? binding.etCategory.getText().toString().trim() : "General";
        if (currentItem.category.isEmpty()) currentItem.category = "General";
        currentItem.imageUrl = binding.etImageUrl.getText() != null ? binding.etImageUrl.getText().toString().trim() : "";
        currentItem.unit = binding.actvUnit.getText() != null ? binding.actvUnit.getText().toString().trim() : "Pcs";
        if (currentItem.unit.isEmpty()) currentItem.unit = "Pcs";

        currentItem.purchasePrice = parseDoubleSafe(binding.etPurchasePrice.getText());
        currentItem.salePrice = parseDoubleSafe(binding.etSalePrice.getText());
        currentItem.taxRate = parseDoubleSafe(binding.etTaxRate.getText());
        currentItem.reorderLevel = parseDoubleSafe(binding.etReorderLevel.getText());
        currentItem.active = binding.switchActive.isChecked();

        binding.btnSave.setEnabled(false);
        itemsRef.child(currentItem.itemId).setValue(currentItem).addOnCompleteListener(task -> {
            if (binding == null) return;
            binding.btnSave.setEnabled(true);
            if (task.isSuccessful()) {
                Toast.makeText(getContext(), "Item saved", Toast.LENGTH_SHORT).show();
                View v = getView();
                if (v != null) Navigation.findNavController(v).navigateUp();
            } else {
                Toast.makeText(getContext(), "Failed to save item", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void confirmDelete() {
        if (itemId == null || itemsRef == null) return;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Delete Item?")
                .setMessage("This will remove the item from your catalog.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (d, w) ->
                        itemsRef.child(itemId).removeValue().addOnSuccessListener(unused -> {
                            Toast.makeText(getContext(), "Item deleted", Toast.LENGTH_SHORT).show();
                            View v = getView();
                            if (v != null) Navigation.findNavController(v).navigateUp();
                        }))
                .show();
    }

    private double parseDoubleSafe(@Nullable CharSequence cs) {
        if (cs == null) return 0.0;
        String s = cs.toString().trim();
        if (s.isEmpty()) return 0.0;
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
