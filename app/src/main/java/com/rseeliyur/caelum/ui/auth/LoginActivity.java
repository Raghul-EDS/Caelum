package com.rseeliyur.caelum.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.view.autofill.AutofillManager;
import android.text.TextUtils;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;
import com.rseeliyur.caelum.MainActivity;
import com.rseeliyur.caelum.databinding.ActivityLoginBinding;
import com.rseeliyur.caelum.model.User;
import com.rseeliyur.caelum.repository.UserRepository;
import com.rseeliyur.caelum.ui.superadmin.SuperAdminActivity;
import com.rseeliyur.caelum.util.FirebasePaths;
import com.rseeliyur.caelum.util.FirebaseUtil;
import com.rseeliyur.caelum.util.FormatUtil;
import com.rseeliyur.caelum.util.AppUpdateManager;
import com.rseeliyur.caelum.util.SessionManager;
import com.rseeliyur.caelum.util.ShiftSessionStore;
import com.rseeliyur.caelum.util.TotpUtil;

public class LoginActivity extends AppCompatActivity {

    private ActivityLoginBinding binding;
    private FirebaseAuth mAuth;
    private UserRepository userRepository;
    private TotpUtil.QrPayload scannedQr;

    private final ActivityResultLauncher<ScanOptions> qrScannerLauncher =
            registerForActivityResult(new ScanContract(), result -> {
                if (result.getContents() != null) {
                    handleScannedQr(result.getContents());
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        mAuth = FirebaseAuth.getInstance();
        userRepository = new UserRepository();
        AppUpdateManager.promptIfAvailable(this);

        binding.btnLogin.setOnClickListener(v -> loginUser());
        binding.btnForgotPassword.setOnClickListener(v -> showForgotPasswordDialog());
        binding.btnScanQrLogin.setOnClickListener(v -> launchQrScanner());
        binding.btnClearQr.setOnClickListener(v -> clearScannedQr());

        String shiftMsg = getIntent().getStringExtra("expired_message");
        if (shiftMsg != null && !shiftMsg.isEmpty()) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("Shift Session Ended")
                    .setMessage(shiftMsg)
                    .setPositiveButton("OK", null)
                    .show();
        }
    }

    private void launchQrScanner() {
        ScanOptions options = new ScanOptions();
        options.setPrompt("Scan your Admin's live 60s QR Login Pass");
        options.setBeepEnabled(true);
        options.setOrientationLocked(true);
        options.setDesiredBarcodeFormats(ScanOptions.QR_CODE);
        qrScannerLauncher.launch(options);
    }

    private void handleScannedQr(String raw) {
        TotpUtil.QrPayload payload = TotpUtil.parseQrPayload(raw);
        if (payload == null) {
            Toast.makeText(this, "Invalid Caelum QR login code", Toast.LENGTH_LONG).show();
            return;
        }
        long now = System.currentTimeMillis();
        if (now > payload.expiresAt) {
            Toast.makeText(this, "QR code expired (60s limit). Ask your admin for a new QR code.", Toast.LENGTH_LONG).show();
            return;
        }
        scannedQr = payload;
        binding.etEmail.setText(payload.email);
        binding.tilOtp.setVisibility(View.VISIBLE);
        binding.etOtp.setText(payload.otp);
        binding.cardQrVerified.setVisibility(View.VISIBLE);
        long remSec = Math.max(1, (payload.expiresAt - now) / 1000L);
        binding.tvQrVerifiedText.setText("Shift QR attached · " + remSec + "s left · " + payload.shiftHours + "h shift");
        binding.etPassword.requestFocus();
    }

    private void clearScannedQr() {
        scannedQr = null;
        binding.cardQrVerified.setVisibility(View.GONE);
        binding.tilOtp.setVisibility(View.GONE);
        binding.etOtp.setText("");
    }

    private void loginUser() {
        String email = binding.etEmail.getText() != null ? binding.etEmail.getText().toString().trim() : "";
        String password = binding.etPassword.getText() != null ? binding.etPassword.getText().toString().trim() : "";

        binding.tilEmail.setError(null);
        binding.tilPassword.setError(null);

        if (TextUtils.isEmpty(email)) {
            binding.tilEmail.setError("Email is required");
            return;
        }
        if (TextUtils.isEmpty(password)) {
            binding.tilPassword.setError("Password is required");
            return;
        }

        if (scannedQr != null && System.currentTimeMillis() > scannedQr.expiresAt) {
            clearScannedQr();
            Toast.makeText(this, "Scanned QR expired (60s limit). Please rescan from your admin.", Toast.LENGTH_LONG).show();
            return;
        }

        setLoading(true);

        mAuth.signInWithEmailAndPassword(email, password)
                .addOnCompleteListener(this, task -> {
                    if (task.isSuccessful() && mAuth.getCurrentUser() != null) {
                        AutofillManager autofillManager = getSystemService(AutofillManager.class);
                        if (autofillManager != null) autofillManager.commit();
                        resolveUserSession(mAuth.getCurrentUser());
                    } else {
                        setLoading(false);
                        String msg = task.getException() != null ? task.getException().getMessage() : "Authentication failed";
                        binding.tilPassword.setError(msg);
                    }
                });
    }

    private void resolveUserSession(FirebaseUser firebaseUser) {
        String uid = firebaseUser.getUid();
        userRepository.getUserIndex(uid).observe(this, index -> {
            if (index == null) {
                // Check if this user is a platform Super Admin (no DB setup shown to regular users!)
                FirebaseUtil.getDatabase().getReference(FirebasePaths.SUPER_ADMINS).child(uid)
                        .get().addOnCompleteListener(saTask -> {
                            setLoading(false);
                            if (saTask.isSuccessful() && saTask.getResult() != null
                                    && Boolean.TRUE.equals(saTask.getResult().getValue(Boolean.class))) {
                                startActivity(new Intent(LoginActivity.this, SuperAdminActivity.class));
                                finish();
                            } else {
                                mAuth.signOut();
                                SessionManager.getInstance().logout();
                                new MaterialAlertDialogBuilder(this)
                                        .setTitle("Workspace Not Assigned")
                                        .setMessage("Your login succeeded, but no organization is linked to your account yet.\n\nAsk your administrator to link UID:\n"
                                                + FormatUtil.shortId(uid) + "\n\nOr add you inside Users & Roles.")
                                        .setPositiveButton("OK", null)
                                        .show();
                            }
                        });
                return;
            }

            SessionManager.getInstance().setUserIndex(index);

            if ("SUPER_ADMIN".equals(index.roleType)) {
                setLoading(false);
                ShiftSessionStore.clear(this);
                startActivity(new Intent(LoginActivity.this, SuperAdminActivity.class));
                finish();
                return;
            }

            if (index.orgId == null) {
                setLoading(false);
                mAuth.signOut();
                Toast.makeText(this, "No organization assigned to this account.", Toast.LENGTH_LONG).show();
                return;
            }

            userRepository.getUser(index.orgId, uid).observe(this, user -> {
                if (user == null) {
                    setLoading(false);
                    mAuth.signOut();
                    Toast.makeText(this, "Member profile missing. Ask your administrator.", Toast.LENGTH_LONG).show();
                    return;
                }
                if (!user.active) {
                    setLoading(false);
                    mAuth.signOut();
                    SessionManager.getInstance().logout();
                    Toast.makeText(this, "This account has been deactivated. Contact your admin.", Toast.LENGTH_LONG).show();
                    return;
                }

                // If account requires a 60s One-Time Pass / QR code, enforce single-use OTP check!
                if (user.shiftOnly) {
                    verifyOneTimePassThenEnter(index.orgId, user);
                } else {
                    ShiftSessionStore.clear(this);
                    loadRoleAndEnterMain(index.orgId, user);
                }
            });
        });
    }

    private void verifyOneTimePassThenEnter(String orgId, User user) {
        String submittedOtp = binding.etOtp.getText() != null
                ? binding.etOtp.getText().toString().replaceAll("\\s+", "").trim()
                : "";

        if (submittedOtp.length() != 6) {
            setLoading(false);
            promptOtpDialog(orgId, user);
            return;
        }

        consumePassAndLogin(orgId, user, submittedOtp);
    }

    private void promptOtpDialog(String orgId, User user) {
        TextInputEditText otpInput = new TextInputEditText(this);
        otpInput.setHint("6-digit code from Admin");
        otpInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        otpInput.setPadding(pad, pad, pad, pad);

        new MaterialAlertDialogBuilder(this)
                .setTitle("Enter 60s Shift Pass")
                .setMessage("This team account requires a live 60-second One-Time Pass or QR scan from your administrator.")
                .setView(otpInput)
                .setNegativeButton("Cancel", (d, w) -> {
                    mAuth.signOut();
                    SessionManager.getInstance().logout();
                })
                .setNeutralButton("Scan QR", (d, w) -> launchQrScanner())
                .setPositiveButton("Verify", (d, w) -> {
                    String code = otpInput.getText() != null ? otpInput.getText().toString().trim() : "";
                    if (code.length() != 6) {
                        mAuth.signOut();
                        Toast.makeText(this, "Enter a 6-digit code", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    setLoading(true);
                    consumePassAndLogin(orgId, user, code);
                })
                .show();
    }

    private void consumePassAndLogin(String orgId, User user, String submittedOtp) {
        DatabaseReference passRef = FirebaseUtil.getDatabase()
                .getReference(FirebasePaths.getLoginPassesPath(orgId))
                .child(user.uid);

        passRef.get().addOnCompleteListener(task -> {
            if (!task.isSuccessful() || task.getResult() == null || !task.getResult().exists()) {
                rejectShiftLogin("No active One-Time Pass found. Ask your admin to generate a QR / 60s code.");
                return;
            }
            DataSnapshot snap = task.getResult();
            String activeOtp = snap.child("otp").getValue(String.class);
            Boolean used = snap.child("used").getValue(Boolean.class);
            Long expiresAt = snap.child("expiresAt").getValue(Long.class);
            Long shiftHoursLong = snap.child("shiftHours").getValue(Long.class);
            long now = System.currentTimeMillis();

            if (Boolean.TRUE.equals(used)) {
                rejectShiftLogin("This One-Time Pass was already used. Ask your admin for a new code.");
                return;
            }
            if (expiresAt == null || now > expiresAt) {
                rejectShiftLogin("This One-Time Pass has expired (60s limit). Ask your admin for a fresh code.");
                return;
            }
            boolean matchPass = submittedOtp.equals(activeOtp);
            boolean matchTotp = user.authSecret != null && TotpUtil.verifyCode(user.authSecret, submittedOtp, now);
            if (!matchPass && !matchTotp) {
                rejectShiftLogin("Incorrect 6-digit code. Check the admin's live screen and try again.");
                return;
            }

            // Mark pass consumed immediately (single-use!) and start shift expiry timer
            int shiftHours = shiftHoursLong != null ? shiftHoursLong.intValue()
                    : (user.shiftDurationHours > 0 ? user.shiftDurationHours : 8);
            passRef.child("used").setValue(true);
            passRef.child("usedAt").setValue(now);

            ShiftSessionStore.startShiftSession(this, user.uid, shiftHours);
            loadRoleAndEnterMain(orgId, user);
        });
    }

    private void rejectShiftLogin(String reason) {
        setLoading(false);
        clearScannedQr();
        mAuth.signOut();
        SessionManager.getInstance().logout();
        new MaterialAlertDialogBuilder(this)
                .setTitle("One-Time Pass Rejected")
                .setMessage(reason)
                .setPositiveButton("OK", null)
                .show();
    }

    private void loadRoleAndEnterMain(String orgId, User user) {
        SessionManager.getInstance().setCurrentUser(user);
        userRepository.getRole(orgId, user.roleId).observe(this, role -> {
            setLoading(false);
            if (role != null) {
                SessionManager.getInstance().setCurrentRole(role);
            }
            startActivity(new Intent(LoginActivity.this, MainActivity.class));
            finish();
        });
    }

    private void showForgotPasswordDialog() {
        TextInputEditText emailInput = new TextInputEditText(this);
        emailInput.setHint("Enter your account email");
        if (binding.etEmail.getText() != null) {
            emailInput.setText(binding.etEmail.getText().toString().trim());
        }
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        emailInput.setPadding(pad, pad, pad, pad);

        new MaterialAlertDialogBuilder(this)
                .setTitle("Reset Password")
                .setMessage("We'll send a password reset link to your email address.")
                .setView(emailInput)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Send Link", (dialog, which) -> {
                    String email = emailInput.getText() != null ? emailInput.getText().toString().trim() : "";
                    if (email.isEmpty()) {
                        Toast.makeText(this, "Please enter an email address", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    mAuth.sendPasswordResetEmail(email)
                            .addOnSuccessListener(unused -> Toast.makeText(this, "Reset link sent to " + email, Toast.LENGTH_LONG).show())
                            .addOnFailureListener(e -> Toast.makeText(this, "Failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
                })
                .show();
    }

    private void setLoading(boolean loading) {
        binding.btnLogin.setEnabled(!loading);
        binding.btnLogin.setText(loading ? "Verifying..." : "Sign In");
        binding.progressLogin.setVisibility(loading ? View.VISIBLE : View.GONE);
    }
}
