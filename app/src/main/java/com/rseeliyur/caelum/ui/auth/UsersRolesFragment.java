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
        });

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
