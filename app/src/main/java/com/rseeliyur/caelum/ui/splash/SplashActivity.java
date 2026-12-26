package com.rseeliyur.caelum.ui.splash;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.OvershootInterpolator;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.rseeliyur.caelum.MainActivity;
import com.rseeliyur.caelum.BuildConfig;
import com.rseeliyur.caelum.databinding.ActivitySplashBinding;
import com.rseeliyur.caelum.repository.UserRepository;
import com.rseeliyur.caelum.ui.auth.LoginActivity;
import com.rseeliyur.caelum.ui.superadmin.SuperAdminActivity;
import com.rseeliyur.caelum.util.SessionManager;

public class SplashActivity extends AppCompatActivity {

    private ActivitySplashBinding binding;
    private SplashViewModel viewModel;
    private UserRepository userRepository;
    private boolean navigated = false;
    private final Handler timeoutHandler = new Handler(Looper.getMainLooper());
    private final Runnable fallbackRunnable = this::checkUserStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySplashBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        animateBrand();

        viewModel = new ViewModelProvider(this).get(SplashViewModel.class);
        userRepository = new UserRepository();

        // Ensure splash never hangs if Firebase is slow or offline
        timeoutHandler.postDelayed(fallbackRunnable, 3500);
        observeConfig();
    }

    private void animateBrand() {
        binding.ivLogo.setAlpha(0f);
        binding.ivLogo.setScaleX(0.78f);
        binding.ivLogo.setScaleY(0.78f);
        binding.ivLogo.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(650)
                .setInterpolator(new OvershootInterpolator(0.8f))
                .start();

        binding.brandAccent.setAlpha(0f);
        binding.brandAccent.setScaleX(0f);
        binding.brandAccent.animate()
                .alpha(1f)
                .scaleX(1f)
                .setDuration(420)
                .setStartDelay(120)
                .start();

        binding.tvAppName.setAlpha(0f);
        binding.tvAppName.setTranslationY(12f);
        binding.tvAppName.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(420)
                .setStartDelay(180)
                .start();

        binding.tvTagline.setAlpha(0f);
        binding.tvTagline.setTranslationY(8f);
        binding.tvTagline.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(420)
                .setStartDelay(260)
                .start();
    }

    private void observeConfig() {
        viewModel.getConfig().observe(this, config -> {
            if (config == null || navigated) return;
            timeoutHandler.removeCallbacks(fallbackRunnable);

            if (config.maintenanceMode) {
                binding.progressBar.setVisibility(View.GONE);
                new MaterialAlertDialogBuilder(this)
                        .setTitle("Scheduled Maintenance")
                        .setMessage(config.maintenanceMessage != null && !config.maintenanceMessage.isEmpty()
                                ? config.maintenanceMessage
                                : "Caelum is temporarily undergoing maintenance. Please try again shortly.")
                        .setCancelable(false)
                        .setPositiveButton("Close", (d, w) -> finish())
                        .show();
                return;
            }

            int currentVersionCode = BuildConfig.VERSION_CODE;
            if (currentVersionCode < config.minSupportedVersionCode) {
                binding.progressBar.setVisibility(View.GONE);
                new MaterialAlertDialogBuilder(this)
                        .setTitle("Update Required")
                        .setMessage("A newer version of Caelum is required to continue.")
                        .setCancelable(false)
                        .setPositiveButton("Update Now", (d, w) -> {
                            if (config.updateUrl != null && !config.updateUrl.isEmpty()) {
                                try {
                                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(config.updateUrl)));
                                } catch (Exception ignored) {}
                            }
                            finish();
                        })
                        .show();
                return;
            }

            checkUserStatus();
        });
    }

    private void checkUserStatus() {
        if (navigated || isFinishing()) return;
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser != null) {
            // Auto-expire shift-bound team logins when shift ends
            if (com.rseeliyur.caelum.util.ShiftSessionStore.isShiftExpired(this)) {
                FirebaseAuth.getInstance().signOut();
                com.rseeliyur.caelum.util.ShiftSessionStore.clear(this);
                SessionManager.getInstance().logout();
                Intent i = new Intent(SplashActivity.this, LoginActivity.class);
                i.putExtra("expired_message", "Your shift has ended. Scan your admin's QR code or request a new 60s One-Time Pass.");
                navigated = true;
                startActivity(i);
                finish();
                return;
            }
            userRepository.getUserIndex(currentUser.getUid()).observe(this, index -> {
                if (navigated) return;
                if (index != null) {
                    SessionManager.getInstance().setUserIndex(index);
                    if ("SUPER_ADMIN".equals(index.roleType)) {
                        navigateToSuperAdmin();
                    } else if (index.orgId != null) {
                        userRepository.getUser(index.orgId, currentUser.getUid()).observe(this, user -> {
                            if (navigated) return;
                            if (user != null) {
                                SessionManager.getInstance().setCurrentUser(user);
                                userRepository.getRole(index.orgId, user.roleId).observe(this, role -> {
                                    if (navigated) return;
                                    if (role != null) {
                                        SessionManager.getInstance().setCurrentRole(role);
                                        navigateToMain();
                                    } else {
                                        navigateToLogin();
                                    }
                                });
                            } else {
                                navigateToLogin();
                            }
                        });
                    } else {
                        navigateToLogin();
                    }
                } else {
                    navigateToLogin();
                }
            });
        } else {
            new Handler(Looper.getMainLooper()).postDelayed(this::navigateToLogin, 1100);
        }
    }

    private void navigateToMain() {
        if (navigated) return;
        navigated = true;
        timeoutHandler.removeCallbacks(fallbackRunnable);
        startActivity(new Intent(SplashActivity.this, MainActivity.class));
        finish();
    }

    private void navigateToSuperAdmin() {
        if (navigated) return;
        navigated = true;
        timeoutHandler.removeCallbacks(fallbackRunnable);
        startActivity(new Intent(SplashActivity.this, SuperAdminActivity.class));
        finish();
    }

    private void navigateToLogin() {
        if (navigated) return;
        navigated = true;
        timeoutHandler.removeCallbacks(fallbackRunnable);
        startActivity(new Intent(SplashActivity.this, LoginActivity.class));
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        timeoutHandler.removeCallbacks(fallbackRunnable);
    }
}
