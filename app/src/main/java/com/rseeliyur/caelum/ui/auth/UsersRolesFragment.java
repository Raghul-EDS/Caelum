package com.rseeliyur.caelum.ui.auth;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.android.material.tabs.TabLayout;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.rseeliyur.caelum.R;
import com.rseeliyur.caelum.databinding.FragmentUsersRolesBinding;
import com.rseeliyur.caelum.model.Role;
import com.rseeliyur.caelum.model.User;
import com.rseeliyur.caelum.util.AccessControl;
import com.rseeliyur.caelum.util.FirebasePaths;
import com.rseeliyur.caelum.util.FirebaseUtil;
import com.rseeliyur.caelum.util.SessionManager;

import java.util.ArrayList;
import java.util.List;

public class UsersRolesFragment extends Fragment {

    private FragmentUsersRolesBinding binding;
    private UserAdapter userAdapter;
    private RoleAdapter roleAdapter;
    private DatabaseReference usersRef;
    private DatabaseReference rolesRef;
    private ValueEventListener usersListener;
    private ValueEventListener rolesListener;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentUsersRolesBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (AccessControl.redirectIfDenied(this, R.id.usersRolesFragment)) return;
        String orgId = SessionManager.getInstance().getOrgId();
        if (orgId == null) return;

        usersRef = FirebaseUtil.getDatabase().getReference(FirebasePaths.getUsersPath(orgId));
        rolesRef = FirebaseUtil.getDatabase().getReference(FirebasePaths.getRolesPath(orgId));

        userAdapter = new UserAdapter(usersRef, user -> {
            Bundle args = new Bundle();
            args.putString("userId", user.uid);
            Navigation.findNavController(requireView()).navigate(R.id.action_usersRolesFragment_to_userEditorFragment, args);
        }, user -> {
            UserAccessBottomSheet.newInstance(user).show(getChildFragmentManager(), "UserAccessQr");
        }, SessionManager.getInstance().isAdmin() ? this::confirmRemoveUser : null);

        roleAdapter = new RoleAdapter(role -> {
            Bundle args = new Bundle();
            args.putString("roleId", role.id);
            Navigation.findNavController(requireView()).navigate(R.id.action_usersRolesFragment_to_roleEditorFragment, args);
        });

        binding.rvUsersRoles.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.rvUsersRoles.setAdapter(userAdapter);

        attachListeners();

        binding.tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                if (tab.getPosition() == 0) {
                    binding.rvUsersRoles.setAdapter(userAdapter);
                    binding.fabAdd.setText("Add User");
                } else {
                    binding.rvUsersRoles.setAdapter(roleAdapter);
                    binding.fabAdd.setText("Add Role");
                }
            }
            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });

        binding.fabAdd.setText("Add User");
        binding.fabAdd.setOnClickListener(v -> {
            if (binding.tabLayout.getSelectedTabPosition() == 0) {
                Navigation.findNavController(requireView()).navigate(R.id.action_usersRolesFragment_to_userEditorFragment);
            } else {
                Navigation.findNavController(requireView()).navigate(R.id.action_usersRolesFragment_to_roleEditorFragment);
            }
        });
    }

    private void confirmRemoveUser(User user) {
        if (binding == null || user == null || user.uid == null) return;
        String currentUid = FirebaseAuth.getInstance().getUid();
        if (user.uid.equals(currentUid)) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Cannot remove yourself")
                    .setMessage("Ask another administrator to remove this account.")
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
            return;
        }

        String name = user.name != null && !user.name.trim().isEmpty() ? user.name : user.email;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Remove team member?")
                .setMessage("Remove " + (name != null ? name : "this user")
                        + " from this workspace? They will lose workspace access. Their Firebase sign-in account is not deleted.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Remove", (dialog, which) -> removeUser(user))
                .show();
    }

    private void removeUser(User user) {
        if (binding == null || user.uid == null || user.uid.isEmpty()) return;
        String orgId = SessionManager.getInstance().getOrgId();
        if (orgId == null || orgId.isEmpty()) {
            android.widget.Toast.makeText(requireContext(), "No workspace is selected.",
                    android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        java.util.Map<String, Object> updates = new java.util.HashMap<>();
        updates.put(FirebasePaths.getUsersPath(orgId) + "/" + user.uid, null);
        updates.put(FirebasePaths.USER_INDEX + "/" + user.uid, null);
        updates.put(FirebasePaths.getLoginPassesPath(orgId) + "/" + user.uid, null);
        updates.put(FirebasePaths.getRemovedUsersPath(orgId) + "/" + user.uid, true);
        FirebaseUtil.getDatabase().getReference().updateChildren(updates, (error, reference) -> {
            if (getContext() == null) return;
            if (error != null) {
                com.rseeliyur.caelum.util.Logger.e("UsersRolesFragment", "Failed to remove team member", error.toException());
                android.widget.Toast.makeText(requireContext(), "Could not remove member: " + error.getMessage(),
                        android.widget.Toast.LENGTH_LONG).show();
            } else {
                android.widget.Toast.makeText(requireContext(), "Member removed from workspace",
                        android.widget.Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void attachListeners() {
        usersListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (binding == null) return;
                List<User> users = new ArrayList<>();
                for (DataSnapshot ds : snapshot.getChildren()) {
                    User user = ds.getValue(User.class);
                    if (user != null) {
                        if (user.uid == null) user.uid = ds.getKey();
                        users.add(user);
                    }
                }
                userAdapter.setUsers(users);
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };

        rolesListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (binding == null) return;
                List<Role> roles = new ArrayList<>();
                for (DataSnapshot ds : snapshot.getChildren()) {
                    Role role = ds.getValue(Role.class);
                    if (role != null) {
                        if (role.id == null) role.id = ds.getKey();
                        roles.add(role);
                    }
                }
                roleAdapter.setRoles(roles);
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };

        usersRef.addValueEventListener(usersListener);
        rolesRef.addValueEventListener(rolesListener);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (usersRef != null && usersListener != null) usersRef.removeEventListener(usersListener);
        if (rolesRef != null && rolesListener != null) rolesRef.removeEventListener(rolesListener);
        binding = null;
    }
}
