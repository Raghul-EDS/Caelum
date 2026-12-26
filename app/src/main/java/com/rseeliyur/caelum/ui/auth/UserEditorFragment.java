package com.rseeliyur.caelum.ui.auth;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.rseeliyur.caelum.databinding.FragmentUserEditorBinding;
import com.rseeliyur.caelum.R;
import com.rseeliyur.caelum.model.Role;
import com.rseeliyur.caelum.model.User;
import com.rseeliyur.caelum.model.UserIndex;
import com.rseeliyur.caelum.util.FirebasePaths;
import com.rseeliyur.caelum.util.FirebaseUtil;
import com.rseeliyur.caelum.util.AccessControl;
import com.rseeliyur.caelum.util.SecondaryAuthProvisioner;
import com.rseeliyur.caelum.util.SessionManager;
import com.rseeliyur.caelum.util.TotpUtil;

import java.util.ArrayList;
import java.util.List;

public class UserEditorFragment extends Fragment {

    private FragmentUserEditorBinding binding;
    private DatabaseReference usersRef;
    private DatabaseReference rolesRef;
    private DatabaseReference branchesRef;
    private String orgId;
    private String userId;
    private User currentUser;
    private final List<Role> availableRoles = new ArrayList<>();
    private final List<String> branchIds = new ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentUserEditorBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (AccessControl.redirectIfDenied(this, R.id.userEditorFragment)) return;
        orgId = SessionManager.getInstance().getOrgId();
        if (orgId == null) return;

        usersRef = FirebaseUtil.getDatabase().getReference(FirebasePaths.getUsersPath(orgId));
        rolesRef = FirebaseUtil.getDatabase().getReference(FirebasePaths.getRolesPath(orgId));
        branchesRef = FirebaseUtil.getDatabase().getReference(FirebasePaths.getBranchesPath(orgId));

        if (getArguments() != null) {
            userId = getArguments().getString("userId");
        }

        if (userId != null && !userId.isEmpty()) {
            // Existing user mode
            binding.tilUserPassword.setVisibility(View.GONE);
            binding.etUserEmail.setEnabled(false);
            binding.cardShiftQrAccess.setVisibility(View.VISIBLE);
            binding.btnSave.setText("Update Team Member");
            loadUser();
        } else {
            // New user mode: create real Firebase Auth account on secondary app
            binding.tilUserPassword.setVisibility(View.VISIBLE);
            binding.cardShiftQrAccess.setVisibility(View.GONE);
            binding.btnSave.setText("Create & Provision Member");
        }

        loadRolesAndBranches();

        binding.btnShowQr.setOnClickListener(v -> {
            if (currentUser != null) {
                UserAccessBottomSheet.newInstance(currentUser).show(getChildFragmentManager(), "UserAccessQr");
            }
        });
        binding.btnSave.setOnClickListener(v -> saveUser());
    }

    private void loadRolesAndBranches() {
        rolesRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (binding == null || getContext() == null) return;
                availableRoles.clear();
                List<String> roleNames = new ArrayList<>();
                roleNames.add("Administrator");
                availableRoles.add(new Role("admin", "Administrator", "Full Access"));

                for (DataSnapshot ds : snapshot.getChildren()) {
                    Role role = ds.getValue(Role.class);
                    if (role != null) {
                        if (role.id == null) role.id = ds.getKey();
                        if (!"admin".equals(role.id)) {
                            availableRoles.add(role);
                            roleNames.add(role.name);
                        }
                    }
                }
                ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(),
                        android.R.layout.simple_dropdown_item_1line, roleNames);
                binding.actvRole.setAdapter(adapter);

                if (currentUser != null) {
                    setSelectedRole(currentUser.roleId);
                } else if (roleNames.size() > 1) {
                    binding.actvRole.setText(roleNames.get(1), false);
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        });

        branchesRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (binding == null || getContext() == null) return;
                branchIds.clear();
                branchIds.add("All Branches");
                for (DataSnapshot ds : snapshot.getChildren()) {
                    branchIds.add(ds.getKey());
                }
                ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(),
                        android.R.layout.simple_dropdown_item_1line, branchIds);
                binding.actvBranch.setAdapter(adapter);

                if (currentUser != null) {
                    binding.actvBranch.setText(currentUser.branchId != null ? currentUser.branchId : "All Branches", false);
                } else {
                    String activeBranch = SessionManager.getInstance().getBranchId();
                    binding.actvBranch.setText(activeBranch != null ? activeBranch : "All Branches", false);
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private void setSelectedRole(String roleId) {
        if (binding == null) return;
        for (Role r : availableRoles) {
            if (r.id != null && r.id.equals(roleId)) {
                binding.actvRole.setText(r.name, false);
                break;
            }
        }
    }

    private void loadUser() {
        usersRef.child(userId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (binding == null) return;
                currentUser = snapshot.getValue(User.class);
                if (currentUser != null) {
                    if (currentUser.uid == null) currentUser.uid = snapshot.getKey();
                    binding.etUserName.setText(currentUser.name);
                    binding.etUserEmail.setText(currentUser.email);
                    binding.switchActive.setChecked(currentUser.active);
                    binding.switchShiftOnly.setChecked(currentUser.shiftOnly);
                    binding.etShiftHours.setText(String.valueOf(currentUser.shiftDurationHours > 0 ? currentUser.shiftDurationHours : 8));
                    setSelectedRole(currentUser.roleId);
                    binding.actvBranch.setText(currentUser.branchId != null ? currentUser.branchId : "All Branches", false);
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private void saveUser() {
        if (binding == null) return;
        String name = textOf(binding.etUserName.getText());
        String email = textOf(binding.etUserEmail.getText());
        String password = textOf(binding.etUserPassword.getText());
        String selectedRoleName = textOf(binding.actvRole.getText());
        String selectedBranch = textOf(binding.actvBranch.getText());
        boolean shiftOnly = binding.switchShiftOnly.isChecked();
        boolean active = binding.switchActive.isChecked();
        int shiftHours = parseShiftHours(textOf(binding.etShiftHours.getText()));

        binding.tilUserName.setError(null);
        binding.tilUserEmail.setError(null);
        binding.tilUserPassword.setError(null);

        if (name.isEmpty()) {
            binding.tilUserName.setError("Full name is required");
            return;
        }
        if (email.isEmpty()) {
            binding.tilUserEmail.setError("Email is required");
            return;
        }
        if (selectedRoleName.isEmpty()) {
            Toast.makeText(getContext(), "Please select a role", Toast.LENGTH_SHORT).show();
            return;
        }

        String roleId = "sales";
        for (Role r : availableRoles) {
            if (r.name != null && r.name.equals(selectedRoleName)) {
                roleId = r.id;
                break;
            }
        }
        final String finalRoleId = roleId;
        final String finalBranchId = ("All Branches".equals(selectedBranch) || selectedBranch.isEmpty())
                ? null : selectedBranch;

        if (userId == null || userId.isEmpty()) {
            // New member: MUST create real Firebase Auth login on secondary app (admin stays logged in!)
            if (password.length() < 6) {
                binding.tilUserPassword.setError("Password must be at least 6 characters");
                return;
            }
            setBusy(true);
            SecondaryAuthProvisioner.createOrLinkUser(requireContext(), email, password,
                    new SecondaryAuthProvisioner.ProvisionCallback() {
                        @Override
                        public void onSuccess(String uid, boolean alreadyExisted) {
                            if (binding == null) return;
                            persistUserAndIndex(uid, name, email, finalRoleId, finalBranchId,
                                    active, shiftOnly, shiftHours, true, alreadyExisted);
                        }

                        @Override
                        public void onError(String message) {
                            if (binding == null) return;
                            setBusy(false);
                            binding.tilUserPassword.setError(message);
                        }
                    });
        } else {
            // Updating existing member
            setBusy(true);
            persistUserAndIndex(userId, name, email, finalRoleId, finalBranchId,
                    active, shiftOnly, shiftHours, false, false);
        }
    }

    private void persistUserAndIndex(String uid, String name, String email, String roleId,
                                     String branchId, boolean active, boolean shiftOnly,
                                     int shiftHours, boolean isNew, boolean linkedExisting) {
        User user = new User(uid, name, email, currentUser != null ? currentUser.photoUrl : null,
                orgId, roleId, branchId, active);
        user.authSecret = (currentUser != null && currentUser.authSecret != null && !currentUser.authSecret.isEmpty())
                ? currentUser.authSecret
                : TotpUtil.generateSecret();
        user.shiftOnly = shiftOnly;
        user.shiftDurationHours = shiftHours;
        user.lastOtpIssuedAt = currentUser != null ? currentUser.lastOtpIssuedAt : 0L;

        String roleType = "admin".equals(roleId) ? "ORG_ADMIN" : "BRANCH_USER";
        UserIndex userIndex = new UserIndex(orgId, branchId, roleType);

        usersRef.child(uid).setValue(user).addOnCompleteListener(userTask -> {
            if (binding == null) return;
            if (!userTask.isSuccessful()) {
                setBusy(false);
                Toast.makeText(getContext(), "Failed to save member profile: "
                        + (userTask.getException() != null ? userTask.getException().getMessage() : "Error"),
                        Toast.LENGTH_LONG).show();
                return;
            }

            // Link user_index/<uid> so the new user routes straight to this workspace on login!
            FirebaseUtil.getDatabase().getReference(FirebasePaths.USER_INDEX).child(uid)
                    .setValue(userIndex)
                    .addOnCompleteListener(idxTask -> {
                        if (binding == null) return;
                        setBusy(false);
                        if (!idxTask.isSuccessful()) {
                            Toast.makeText(getContext(),
                                    "Profile saved, but could not write user_index. Publish latest database.rules.json!",
                                    Toast.LENGTH_LONG).show();
                        } else {
                            String msg = isNew
                                    ? (linkedExisting ? "Existing Auth account linked to workspace!" : "Member account created & ready!")
                                    : "Member updated";
                            Toast.makeText(getContext(), msg, Toast.LENGTH_SHORT).show();
                        }
                        if (isNew && shiftOnly) {
                            currentUser = user;
                            userId = uid;
                            binding.tilUserPassword.setVisibility(View.GONE);
                            binding.etUserEmail.setEnabled(false);
                            binding.cardShiftQrAccess.setVisibility(View.VISIBLE);
                            UserAccessBottomSheet.newInstance(user).show(getChildFragmentManager(), "UserAccessQr");
                        } else {
                            View v = getView();
                            if (v != null) Navigation.findNavController(v).navigateUp();
                        }
                    });
        });
    }

    private void setBusy(boolean busy) {
        if (binding == null) return;
        binding.btnSave.setEnabled(!busy);
        binding.progressSaveUser.setVisibility(busy ? View.VISIBLE : View.GONE);
    }

    private int parseShiftHours(String s) {
        try {
            int h = Integer.parseInt(s);
            return Math.max(1, Math.min(24, h));
        } catch (NumberFormatException e) {
            return 8;
        }
    }

    private String textOf(@Nullable CharSequence cs) {
        return cs != null ? cs.toString().trim() : "";
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
