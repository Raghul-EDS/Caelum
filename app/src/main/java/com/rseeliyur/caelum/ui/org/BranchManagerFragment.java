package com.rseeliyur.caelum.ui.org;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.rseeliyur.caelum.databinding.FragmentBranchManagerBinding;
import com.rseeliyur.caelum.model.Organization;
import com.rseeliyur.caelum.R;
import com.rseeliyur.caelum.util.AccessControl;
import com.rseeliyur.caelum.util.FirebasePaths;
import com.rseeliyur.caelum.util.FirebaseUtil;
import com.rseeliyur.caelum.util.Logger;
import com.rseeliyur.caelum.util.SessionManager;

import java.util.ArrayList;
import java.util.List;

public class BranchManagerFragment extends Fragment {

    private static final String TAG = "BranchManagerFragment";
    private FragmentBranchManagerBinding binding;
    private DatabaseReference branchesRef;
    private ValueEventListener branchesListener;
    private BranchAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentBranchManagerBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (AccessControl.redirectIfDenied(this, R.id.branchManagerFragment)) return;
        String orgId = SessionManager.getInstance().getOrgId();
        if (orgId == null) return;

        branchesRef = FirebaseUtil.getDatabase().getReference(FirebasePaths.getBranchesPath(orgId));

        adapter = new BranchAdapter(branchesRef);
        binding.rvBranches.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.rvBranches.setAdapter(adapter);

        loadBranches();

        binding.fabAddBranch.setOnClickListener(v -> showAddBranchDialog());
    }

    private void loadBranches() {
        branchesListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (binding == null) return;
                List<Organization.Branch> branches = new ArrayList<>();
                for (DataSnapshot ds : snapshot.getChildren()) {
                    Organization.Branch b = ds.getValue(Organization.Branch.class);
                    if (b != null) {
                        b.branchId = ds.getKey();
                        branches.add(b);
                    }
                }
                adapter.setBranches(branches);
                binding.emptyBranches.setVisibility(branches.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Logger.e(TAG, "Failed to load branches: " + error.getMessage());
            }
        };
        branchesRef.addValueEventListener(branchesListener);
    }

    private void showAddBranchDialog() {
        View dialogView = getLayoutInflater().inflate(com.rseeliyur.caelum.R.layout.dialog_add_branch, null);
        TextInputEditText etName = dialogView.findViewById(com.rseeliyur.caelum.R.id.et_branch_name);
        TextInputEditText etCode = dialogView.findViewById(com.rseeliyur.caelum.R.id.et_branch_code);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Add New Branch")
                .setView(dialogView)
                .setPositiveButton("Create", (dialog, which) -> {
                    String name = etName.getText().toString().trim();
                    String code = etCode.getText().toString().trim();
                    if (name.isEmpty()) {
                        Toast.makeText(getContext(), "Branch name is required", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    createBranch(name, code);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void createBranch(String name, String code) {
        String id = branchesRef.push().getKey();
        if (id == null) return;

        Organization.Branch branch = new Organization.Branch();
        branch.branchId = id;
        branch.name = name;
        branch.code = code;
        branch.active = true;

        branchesRef.child(id).setValue(branch).addOnSuccessListener(unused -> {
            Logger.i(TAG, "New branch created: " + name);
            Toast.makeText(getContext(), "Branch created", Toast.LENGTH_SHORT).show();
        }).addOnFailureListener(e -> {
            Logger.e(TAG, "Failed to create branch", e);
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (branchesRef != null && branchesListener != null) branchesRef.removeEventListener(branchesListener);
        binding = null;
    }
}
