package com.rseeliyur.caelum.ui.superadmin;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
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
import com.rseeliyur.caelum.databinding.FragmentOrgListBinding;
import com.rseeliyur.caelum.model.Organization;
import com.rseeliyur.caelum.util.FirebaseUtil;
import com.rseeliyur.caelum.util.Logger;

import java.util.ArrayList;
import java.util.List;

public class OrgListFragment extends Fragment {

    private static final String TAG = "OrgListFragment";
    private FragmentOrgListBinding binding;
    private OrgAdapter adapter;
    private DatabaseReference orgsRef;
    private ValueEventListener orgsListener;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentOrgListBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        orgsRef = FirebaseUtil.getDatabase().getReference("orgs");

        adapter = new OrgAdapter();
        binding.rvOrgs.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.rvOrgs.setAdapter(adapter);

        loadOrganizations();
        binding.fabAddOrg.setOnClickListener(v -> showCreateOrgDialog());
    }

    private void loadOrganizations() {
        orgsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (binding == null) return;
                List<Organization> orgs = new ArrayList<>();
                for (DataSnapshot ds : snapshot.getChildren()) {
                    Organization org = new Organization();
                    org.orgId = ds.getKey();
                    org.meta = ds.child("meta").getValue(Organization.Meta.class);
                    orgs.add(org);
                }
                adapter.setOrgs(orgs);
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {
                Logger.e(TAG, "Failed to load organizations: " + error.getMessage());
            }
        };
        orgsRef.addValueEventListener(orgsListener);
    }

    private void showCreateOrgDialog() {
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        LinearLayout container = new LinearLayout(requireContext());
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, 0);

        TextInputEditText etName = new TextInputEditText(requireContext());
        etName.setHint("Organization Name");
        TextInputEditText etPlan = new TextInputEditText(requireContext());
        etPlan.setHint("Plan (Starter / Pro / Enterprise)");
        container.addView(etName);
        container.addView(etPlan);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Create Organization")
                .setView(container)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Create", (d, w) -> {
                    String name = etName.getText() != null ? etName.getText().toString().trim() : "";
                    String plan = etPlan.getText() != null ? etPlan.getText().toString().trim() : "Pro";
                    if (name.isEmpty()) return;
                    if (plan.isEmpty()) plan = "Pro";

                    String orgId = orgsRef.push().getKey();
                    if (orgId == null) return;
                    Organization.Meta meta = new Organization.Meta();
                    meta.name = name;
                    meta.legalName = name;
                    meta.plan = plan;
                    meta.status = "ACTIVE";
                    meta.currency = "USD";
                    meta.createdAt = System.currentTimeMillis();
                    orgsRef.child(orgId).child("meta").setValue(meta)
                            .addOnSuccessListener(unused -> {
                                Toast.makeText(getContext(), "Organization created", Toast.LENGTH_SHORT).show();
                                Logger.i(TAG, "Created new organization: " + name + " (ID: " + orgId + ")");
                            })
                            .addOnFailureListener(e -> {
                                Logger.e(TAG, "Failed to create organization", e);
                            });
                })
                .show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (orgsRef != null && orgsListener != null) orgsRef.removeEventListener(orgsListener);
        binding = null;
    }
}
