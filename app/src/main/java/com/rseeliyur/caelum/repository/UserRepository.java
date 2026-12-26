package com.rseeliyur.caelum.repository;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.rseeliyur.caelum.model.Role;
import com.rseeliyur.caelum.model.User;
import com.rseeliyur.caelum.model.UserIndex;
import com.rseeliyur.caelum.util.FirebasePaths;
import com.rseeliyur.caelum.util.FirebaseUtil;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

public class UserRepository {
    private final DatabaseReference database;

    public UserRepository() {
        database = FirebaseUtil.getDatabase().getReference();
    }

    public LiveData<UserIndex> getUserIndex(String uid) {
        MutableLiveData<UserIndex> indexData = new MutableLiveData<>();
        database.child(FirebasePaths.USER_INDEX).child(uid)
                .addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                indexData.setValue(snapshot.getValue(UserIndex.class));
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                indexData.setValue(null);
            }
        });
        return indexData;
    }

    public LiveData<User> getUser(String orgId, String uid) {
        MutableLiveData<User> userData = new MutableLiveData<>();
        database.child(FirebasePaths.getUsersPath(orgId)).child(uid)
                .addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                userData.setValue(snapshot.getValue(User.class));
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                userData.setValue(null);
            }
        });
        return userData;
    }

    public LiveData<Role> getRole(String orgId, String roleId) {
        MutableLiveData<Role> roleData = new MutableLiveData<>();
        if (roleId == null || "admin".equals(roleId)) {
            // Admin role is virtual or predefined
            Role adminRole = new Role("admin", "Administrator", "Full Access");
            roleData.setValue(adminRole);
            return roleData;
        }
        database.child(FirebasePaths.getRolesPath(orgId)).child(roleId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                roleData.setValue(snapshot.getValue(Role.class));
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                roleData.setValue(null);
            }
        });
        return roleData;
    }
}
