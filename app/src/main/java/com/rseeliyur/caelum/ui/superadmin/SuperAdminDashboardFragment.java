package com.rseeliyur.caelum.ui.superadmin;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.rseeliyur.caelum.databinding.FragmentSuperAdminDashboardBinding;
import com.rseeliyur.caelum.util.FirebasePaths;
import com.rseeliyur.caelum.util.FirebaseUtil;
import com.rseeliyur.caelum.util.Logger;

public class SuperAdminDashboardFragment extends Fragment {

    private static final String TAG = "SuperAdminDashboard";
    private FragmentSuperAdminDashboardBinding binding;
    private DatabaseReference configRef;
    private DatabaseReference orgsRef;
    private ValueEventListener orgsListener;
    private ValueEventListener maintListener;
    private boolean updatingSwitch = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentSuperAdminDashboardBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        configRef = FirebaseUtil.getDatabase().getReference(FirebasePaths.PLATFORM_CONFIG);
        orgsRef = FirebaseUtil.getDatabase().getReference("orgs");

        loadPlatformStats();
        observeMaintenanceMode();

        binding.switchMaintenance.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (updatingSwitch) return;
            configRef.child("maintenanceMode").setValue(isChecked)
                    .addOnFailureListener(e -> {
                        Logger.e(TAG, "Failed to toggle maintenance mode", e);
                        if (getContext() != null) Toast.makeText(getContext(), "Failed to update", Toast.LENGTH_SHORT).show();
                    });
        });
    }

    private void loadPlatformStats() {
        orgsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (binding == null) return;
                long orgCount = snapshot.getChildrenCount();
                binding.tvTotalOrgs.setText(String.valueOf(orgCount));

                long branchCount = 0;
                for (DataSnapshot orgSnap : snapshot.getChildren()) {
                    branchCount += orgSnap.child("branches").getChildrenCount();
                }
                binding.tvActiveBranches.setText(String.valueOf(branchCount));
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {
                Logger.e(TAG, "Stats fetch failed: " + error.getMessage());
            }
        };
        orgsRef.addValueEventListener(orgsListener);
    }

    private void observeMaintenanceMode() {
        maintListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (binding == null) return;
                Boolean mode = snapshot.getValue(Boolean.class);
                if (mode != null) {
                    updatingSwitch = true;
                    binding.switchMaintenance.setChecked(mode);
                    updatingSwitch = false;
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {
                Logger.w(TAG, "Maintenance mode observer failed: " + error.getMessage());
            }
        };
        configRef.child("maintenanceMode").addValueEventListener(maintListener);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (orgsRef != null && orgsListener != null) orgsRef.removeEventListener(orgsListener);
        if (configRef != null && maintListener != null) configRef.child("maintenanceMode").removeEventListener(maintListener);
        binding = null;
    }
}
