package com.rseeliyur.caelum.ui.splash;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModel;

import com.rseeliyur.caelum.model.PlatformConfig;
import com.rseeliyur.caelum.repository.PlatformRepository;

public class SplashViewModel extends ViewModel {
    private final PlatformRepository repository;
    private final LiveData<PlatformConfig> config;

    public SplashViewModel() {
        repository = new PlatformRepository();
        config = repository.getPlatformConfig();
    }

    public LiveData<PlatformConfig> getConfig() {
        return config;
    }
}
