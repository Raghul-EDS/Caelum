package com.rseeliyur.caelum.repository;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.rseeliyur.caelum.model.PlatformConfig;
import com.rseeliyur.caelum.util.FirebaseUtil;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

public class PlatformRepository {
    private final DatabaseReference configRef;

    public PlatformRepository() {
        configRef = FirebaseUtil.getDatabase().getReference("platform/config");
    }

    public LiveData<PlatformConfig> getPlatformConfig() {
        MutableLiveData<PlatformConfig> configData = new MutableLiveData<>();
        configRef.addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                configData.setValue(snapshot.getValue(PlatformConfig.class));
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                // Handle error
            }
        });
        return configData;
    }
}
