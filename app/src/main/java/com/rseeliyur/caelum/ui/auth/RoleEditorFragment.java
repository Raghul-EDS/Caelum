package com.rseeliyur.caelum.ui.auth;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;

import com.rseeliyur.caelum.R;
import com.google.firebase.database.DatabaseReference;
import com.rseeliyur.caelum.databinding.FragmentRoleEditorBinding;
import com.rseeliyur.caelum.model.Role;
import com.rseeliyur.caelum.util.AccessControl;
import com.rseeliyur.caelum.util.FirebasePaths;
import com.rseeliyur.caelum.util.FirebaseUtil;
import com.rseeliyur.caelum.util.SessionManager;

public class RoleEditorFragment extends Fragment {

    private FragmentRoleEditorBinding binding;
    private DatabaseReference rolesRef;
    private String roleId;
    private Role currentRole;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentRoleEditorBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (AccessControl.redirectIfDenied(this, R.id.roleEditorFragment)) return;
        String orgId = SessionManager.getInstance().getOrgId();
        if (orgId == null) return;

        rolesRef = FirebaseUtil.getDatabase().getReference(FirebasePaths.getRolesPath(orgId));

        if (getArguments() != null) {
            roleId = getArguments().getString("roleId");
            if (roleId != null) {
                loadRole();
            }
        }

        binding.btnSave.setOnClickListener(v -> saveRole());
    }

    private void loadRole() {
        rolesRef.child(roleId).get().addOnSuccessListener(snapshot -> {
            currentRole = snapshot.getValue(Role.class);
            if (currentRole != null) {
                binding.etRoleName.setText(currentRole.name);
                binding.etRoleDescription.setText(currentRole.description);
                binding.switchMasters.setChecked(currentRole.canManageMasters);
                binding.switchPurchase.setChecked(currentRole.canManagePurchase);
                binding.switchSales.setChecked(currentRole.canManageSales);
                binding.switchInventory.setChecked(currentRole.canManageInventory);
                binding.switchFinance.setChecked(currentRole.canManageFinance);
                binding.switchUsers.setChecked(currentRole.canManageUsers);
                binding.switchPost.setChecked(currentRole.canPost);
                binding.switchVoid.setChecked(currentRole.canVoid);
                binding.switchPrint.setChecked(currentRole.canPrint);
            }
        });
    }

    private void saveRole() {
        String name = binding.etRoleName.getText().toString().trim();
        String description = binding.etRoleDescription.getText().toString().trim();

        if (name.isEmpty()) {
            Toast.makeText(getContext(), "Name is required", Toast.LENGTH_SHORT).show();
            return;
        }

        if (roleId == null) {
            roleId = rolesRef.push().getKey();
        }

        Role role = new Role(roleId, name, description);
        role.canManageMasters = binding.switchMasters.isChecked();
        role.canManagePurchase = binding.switchPurchase.isChecked();
        role.canManageSales = binding.switchSales.isChecked();
        role.canManageInventory = binding.switchInventory.isChecked();
        role.canManageFinance = binding.switchFinance.isChecked();
        role.canManageUsers = binding.switchUsers.isChecked();
        role.canPost = binding.switchPost.isChecked();
        role.canVoid = binding.switchVoid.isChecked();
        role.canPrint = binding.switchPrint.isChecked();

        rolesRef.child(roleId).setValue(role).addOnCompleteListener(task -> {
            if (task.isSuccessful()) {
                Toast.makeText(getContext(), "Role saved", Toast.LENGTH_SHORT).show();
                Navigation.findNavController(requireView()).navigateUp();
            } else {
                Toast.makeText(getContext(), "Error saving role", Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
