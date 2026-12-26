package com.rseeliyur.caelum.ui.org;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.bumptech.glide.Glide;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.rseeliyur.caelum.R;
import com.rseeliyur.caelum.databinding.FragmentOrgProfileBinding;
import com.rseeliyur.caelum.model.Organization;
import com.rseeliyur.caelum.util.AccessControl;
import com.rseeliyur.caelum.util.FirebasePaths;
import com.rseeliyur.caelum.util.FirebaseUtil;
import com.rseeliyur.caelum.util.SessionManager;

public class OrgProfileFragment extends Fragment {

    private FragmentOrgProfileBinding binding;
    private DatabaseReference orgRef;
    private ValueEventListener orgListener;
    private Organization.Meta currentMeta;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentOrgProfileBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (AccessControl.redirectIfDenied(this, R.id.orgProfileFragment)) return;
        String orgId = SessionManager.getInstance().getOrgId();
        if (orgId == null) {
            Toast.makeText(getContext(), "Organization not found", Toast.LENGTH_SHORT).show();
            return;
        }

        orgRef = FirebaseUtil.getDatabase().getReference(FirebasePaths.getOrgPath(orgId)).child("meta");
        loadOrgData();
        binding.btnSave.setOnClickListener(v -> saveOrgData());
    }

    private void loadOrgData() {
        orgListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (binding == null) return;
                currentMeta = snapshot.getValue(Organization.Meta.class);
                if (currentMeta != null) {
                    binding.etName.setText(currentMeta.name);
                    binding.etLegalName.setText(currentMeta.legalName);
                    binding.etTaxId.setText(currentMeta.taxId);
                    binding.etCurrency.setText(currentMeta.currency);
                    binding.etEmail.setText(currentMeta.email);
                    binding.etPhone.setText(currentMeta.phone);
                    binding.etAddress.setText(currentMeta.address);
                    SessionManager.getInstance().setOrgMeta(currentMeta.name, currentMeta.currency);

                    if (currentMeta.logoUrl != null && !currentMeta.logoUrl.isEmpty()) {
                        binding.ivLogo.setPadding(0, 0, 0, 0);
                        binding.ivLogo.clearColorFilter();
                        Glide.with(OrgProfileFragment.this)
                                .load(currentMeta.logoUrl)
                                .placeholder(R.drawable.ic_building)
                                .circleCrop()
                                .into(binding.ivLogo);
                    }
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        orgRef.addValueEventListener(orgListener);
    }

    private void saveOrgData() {
        if (binding == null || orgRef == null) return;
        if (currentMeta == null) currentMeta = new Organization.Meta();

        currentMeta.name = textOf(binding.etName.getText());
        currentMeta.legalName = textOf(binding.etLegalName.getText());
        currentMeta.taxId = textOf(binding.etTaxId.getText());
        currentMeta.currency = textOf(binding.etCurrency.getText());
        currentMeta.email = textOf(binding.etEmail.getText());
        currentMeta.phone = textOf(binding.etPhone.getText());
        currentMeta.address = textOf(binding.etAddress.getText());

        SessionManager.getInstance().setOrgMeta(currentMeta.name, currentMeta.currency);
        orgRef.setValue(currentMeta).addOnCompleteListener(task -> {
            if (getContext() == null) return;
            Toast.makeText(getContext(), task.isSuccessful() ? "Organization updated" : "Failed to update", Toast.LENGTH_SHORT).show();
        });
    }

    private String textOf(@Nullable CharSequence cs) {
        return cs != null ? cs.toString().trim() : "";
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (orgRef != null && orgListener != null) orgRef.removeEventListener(orgListener);
        binding = null;
    }
}
