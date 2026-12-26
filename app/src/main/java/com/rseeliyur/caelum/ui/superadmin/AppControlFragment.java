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
import com.rseeliyur.caelum.databinding.FragmentAppControlBinding;
import com.rseeliyur.caelum.model.PlatformConfig;
import com.rseeliyur.caelum.util.FirebasePaths;
import com.rseeliyur.caelum.util.FirebaseUtil;

import java.util.HashMap;

public class AppControlFragment extends Fragment {

    private FragmentAppControlBinding binding;
    private DatabaseReference configRef;
    private ValueEventListener configListener;
    private PlatformConfig currentConfig;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentAppControlBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        configRef = FirebaseUtil.getDatabase().getReference(FirebasePaths.PLATFORM_CONFIG);

        loadConfig();
        binding.btnSaveConfig.setOnClickListener(v -> saveConfig());
        binding.btnOpenDbSetup.setOnClickListener(v -> {
            com.rseeliyur.caelum.ui.auth.DatabaseSetupBottomSheet sheet =
                    new com.rseeliyur.caelum.ui.auth.DatabaseSetupBottomSheet();
            sheet.setSetupListener(isSuperAdmin -> {
                if (getContext() != null) {
                    Toast.makeText(getContext(), "Database workspace initialized!", Toast.LENGTH_SHORT).show();
                }
            });
            sheet.show(getChildFragmentManager(), "SuperAdminDbSetup");
        });
    }

    private void loadConfig() {
        configListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (binding == null) return;
                currentConfig = snapshot.getValue(PlatformConfig.class);
                if (currentConfig != null) {
                    binding.etMinVersion.setText(String.valueOf(currentConfig.minSupportedVersionCode));
                    binding.etLatestVersion.setText(String.valueOf(currentConfig.latestVersionCode));
                    binding.etUpdateUrl.setText(currentConfig.updateUrl);

                    if (currentConfig.featureFlags != null) {
                        binding.switchPrint.setChecked(Boolean.TRUE.equals(currentConfig.featureFlags.get("enableEscPosPrint")));
                        binding.switchAnalytics.setChecked(Boolean.TRUE.equals(currentConfig.featureFlags.get("enableAnalyticsCharts")));
                        binding.switchSignup.setChecked(Boolean.TRUE.equals(currentConfig.featureFlags.get("allowNewOrgSignup")));
                    }
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        configRef.addValueEventListener(configListener);
    }

    private void saveConfig() {
        if (binding == null || configRef == null) return;
        if (currentConfig == null) currentConfig = new PlatformConfig();

        try {
            currentConfig.minSupportedVersionCode = Integer.parseInt(binding.etMinVersion.getText().toString().trim());
            currentConfig.latestVersionCode = Integer.parseInt(binding.etLatestVersion.getText().toString().trim());
            currentConfig.updateUrl = binding.etUpdateUrl.getText() != null ? binding.etUpdateUrl.getText().toString().trim() : "";

            if (currentConfig.featureFlags == null) currentConfig.featureFlags = new HashMap<>();
            currentConfig.featureFlags.put("enableEscPosPrint", binding.switchPrint.isChecked());
            currentConfig.featureFlags.put("enableAnalyticsCharts", binding.switchAnalytics.isChecked());
            currentConfig.featureFlags.put("allowNewOrgSignup", binding.switchSignup.isChecked());

            configRef.setValue(currentConfig).addOnCompleteListener(task -> {
                if (getContext() == null) return;
                Toast.makeText(getContext(), task.isSuccessful() ? "Platform config updated" : "Update failed", Toast.LENGTH_SHORT).show();
            });
        } catch (NumberFormatException e) {
            Toast.makeText(getContext(), "Enter valid numeric version codes", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (configRef != null && configListener != null) configRef.removeEventListener(configListener);
        binding = null;
    }
}
