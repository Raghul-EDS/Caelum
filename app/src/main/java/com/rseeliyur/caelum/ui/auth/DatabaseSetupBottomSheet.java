package com.rseeliyur.caelum.ui.auth;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseUser;
import com.rseeliyur.caelum.databinding.BottomSheetDbSetupBinding;
import com.rseeliyur.caelum.util.DatabaseBootstrapManager;

public class DatabaseSetupBottomSheet extends BottomSheetDialogFragment {

    public interface SetupListener {
        void onSetupCompleted(boolean isSuperAdmin);
    }

    private BottomSheetDbSetupBinding binding;
    private SetupListener listener;
    private FirebaseAuth mAuth;

    private static final String[] CURRENCIES = {"USD", "INR", "EUR", "GBP", "AED", "SGD", "AUD", "CAD"};

    public void setSetupListener(SetupListener listener) {
        this.listener = listener;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = BottomSheetDbSetupBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        mAuth = FirebaseAuth.getInstance();

        ArrayAdapter<String> currencyAdapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_dropdown_item_1line, CURRENCIES);
        binding.actvSetupCurrency.setAdapter(currencyAdapter);

        FirebaseUser current = mAuth.getCurrentUser();
        if (current != null && current.getEmail() != null) {
            binding.etSetupEmail.setText(current.getEmail());
            binding.tilSetupPassword.setHint("Password (optional — already signed in)");
        }

        binding.btnRunSetup.setOnClickListener(v -> runSetup());
    }

    private void runSetup() {
        String name = textOf(binding.etSetupName.getText());
        String email = textOf(binding.etSetupEmail.getText());
        String password = textOf(binding.etSetupPassword.getText());
        String company = textOf(binding.etSetupCompany.getText());
        String currency = textOf(binding.actvSetupCurrency.getText());
        String branch = textOf(binding.etSetupBranch.getText());
        boolean seedDemo = binding.switchSeedDemo.isChecked();
        boolean superAdmin = binding.switchSuperAdmin.isChecked();

        binding.tilSetupName.setError(null);
        binding.tilSetupEmail.setError(null);
        binding.tilSetupPassword.setError(null);
        binding.tvSetupError.setVisibility(View.GONE);

        if (TextUtils.isEmpty(name)) {
            binding.tilSetupName.setError("Owner name is required");
            return;
        }

        FirebaseUser existingUser = mAuth.getCurrentUser();
        if (existingUser != null && existingUser.getEmail() != null
                && existingUser.getEmail().equalsIgnoreCase(email)) {
            // Already authenticated via Firebase Auth -> directly initialize database
            setBusy(true);
            performBootstrap(existingUser.getUid(), name, existingUser.getEmail(),
                    company, currency, branch, superAdmin, seedDemo);
            return;
        }

        if (TextUtils.isEmpty(email)) {
            binding.tilSetupEmail.setError("Email is required");
            return;
        }
        if (password.length() < 6) {
            binding.tilSetupPassword.setError("Enter a password with at least 6 characters");
            return;
        }

        setBusy(true);

        // Try creating the Firebase Auth user; if already registered, sign in instead.
        mAuth.createUserWithEmailAndPassword(email, password).addOnCompleteListener(task -> {
            if (binding == null) return;
            if (task.isSuccessful() && mAuth.getCurrentUser() != null) {
                performBootstrap(mAuth.getCurrentUser().getUid(), name, email,
                        company, currency, branch, superAdmin, seedDemo);
            } else if (task.getException() instanceof FirebaseAuthUserCollisionException) {
                mAuth.signInWithEmailAndPassword(email, password).addOnCompleteListener(signTask -> {
                    if (binding == null) return;
                    if (signTask.isSuccessful() && mAuth.getCurrentUser() != null) {
                        performBootstrap(mAuth.getCurrentUser().getUid(), name, email,
                                company, currency, branch, superAdmin, seedDemo);
                    } else {
                        setBusy(false);
                        showError(signTask.getException() != null
                                ? signTask.getException().getMessage()
                                : "Email exists — wrong password.");
                    }
                });
            } else {
                setBusy(false);
                showError(task.getException() != null
                        ? task.getException().getMessage()
                        : "Could not create Firebase Auth account.");
            }
        });
    }

    private void performBootstrap(String uid, String name, String email, String company,
                                  String currency, String branch, boolean superAdmin, boolean seedDemo) {
        DatabaseBootstrapManager.SetupOptions opts = new DatabaseBootstrapManager.SetupOptions();
        opts.uid = uid;
        opts.ownerName = name;
        opts.email = email;
        opts.companyName = company;
        opts.currencyCode = currency;
        opts.branchName = branch;
        opts.grantSuperAdmin = superAdmin;
        opts.seedSampleData = seedDemo;

        DatabaseBootstrapManager.initializeWorkspace(opts, new DatabaseBootstrapManager.SetupCallback() {
            @Override
            public void onSuccess(String orgId, String branchId, String roleType) {
                if (binding == null) return;
                setBusy(false);
                dismissAllowingStateLoss();
                if (listener != null) {
                    listener.onSetupCompleted("SUPER_ADMIN".equals(roleType));
                }
            }

            @Override
            public void onError(String message) {
                if (binding == null) return;
                setBusy(false);
                showError(message);
            }
        });
    }

    private void setBusy(boolean busy) {
        binding.btnRunSetup.setEnabled(!busy);
        binding.btnRunSetup.setText(busy ? "Setting up workspace..." : "Initialize Database & Enter App");
        binding.progressSetup.setVisibility(busy ? View.VISIBLE : View.GONE);
    }

    private void showError(String msg) {
        binding.tvSetupError.setText(msg);
        binding.tvSetupError.setVisibility(View.VISIBLE);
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
