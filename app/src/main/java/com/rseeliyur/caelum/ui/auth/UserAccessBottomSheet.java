package com.rseeliyur.caelum.ui.auth;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DatabaseReference;
import com.rseeliyur.caelum.databinding.BottomSheetUserAccessBinding;
import com.rseeliyur.caelum.model.User;
import com.rseeliyur.caelum.util.FirebasePaths;
import com.rseeliyur.caelum.util.FirebaseUtil;
import com.rseeliyur.caelum.util.FormatUtil;
import com.rseeliyur.caelum.util.QrCodeUtil;
import com.rseeliyur.caelum.util.SessionManager;
import com.rseeliyur.caelum.util.TotpUtil;

public class UserAccessBottomSheet extends BottomSheetDialogFragment {

    private BottomSheetUserAccessBinding binding;
    private User targetUser;
    private String currentSecret;
    private String currentOtp = "000000";
    private long lastWindowBucket = -1;
    private String orgId;

    private final Handler ticker = new Handler(Looper.getMainLooper());
    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            if (binding == null) return;
            updateOtpDisplay(false);
            ticker.postDelayed(this, 1000L);
        }
    };

    public static UserAccessBottomSheet newInstance(User user) {
        UserAccessBottomSheet sheet = new UserAccessBottomSheet();
        sheet.targetUser = user;
        return sheet;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = BottomSheetUserAccessBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        orgId = SessionManager.getInstance().getOrgId();
        if (targetUser == null || orgId == null || targetUser.uid == null) {
            dismissAllowingStateLoss();
            return;
        }

        int shiftHours = targetUser.shiftDurationHours > 0 ? targetUser.shiftDurationHours : 8;
        binding.tvAccessTitle.setText(FormatUtil.safe(targetUser.name, "Team Member"));
        binding.tvAccessSubtitle.setText(FormatUtil.safe(targetUser.email, "")
                + " · " + shiftHours + "h Shift Session");

        currentSecret = (targetUser.authSecret != null && !targetUser.authSecret.isEmpty())
                ? targetUser.authSecret
                : TotpUtil.generateSecret();

        // Persist secret if newly generated
        if (targetUser.authSecret == null || targetUser.authSecret.isEmpty()) {
            targetUser.authSecret = currentSecret;
            FirebaseUtil.getDatabase()
                    .getReference(FirebasePaths.getUsersPath(orgId))
                    .child(targetUser.uid)
                    .child("authSecret")
                    .setValue(currentSecret);
        }

        binding.btnCopyOtp.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("Caelum OTP", currentOtp));
                Toast.makeText(getContext(), "6-digit code copied", Toast.LENGTH_SHORT).show();
            }
        });

        binding.btnRegenerateOtp.setOnClickListener(v -> rotateSecretAndRefresh());

        updateOtpDisplay(true);
        ticker.postDelayed(tickRunnable, 1000L);
    }

    private void rotateSecretAndRefresh() {
        currentSecret = TotpUtil.generateSecret();
        targetUser.authSecret = currentSecret;
        FirebaseUtil.getDatabase()
                .getReference(FirebasePaths.getUsersPath(orgId))
                .child(targetUser.uid)
                .child("authSecret")
                .setValue(currentSecret);
        lastWindowBucket = -1;
        updateOtpDisplay(true);
        Toast.makeText(getContext(), "New 60s code & QR generated", Toast.LENGTH_SHORT).show();
    }

    private void updateOtpDisplay(boolean force) {
        if (binding == null || targetUser == null || orgId == null) return;
        long now = System.currentTimeMillis();
        long bucket = now / TotpUtil.STEP_MILLIS;
        int remaining = TotpUtil.secondsRemaining(now);

        binding.progressOtpTimer.setProgress(remaining);
        binding.tvOtpCountdown.setText("Expires in " + remaining + "s · Auto-rotates at 0s");

        if (force || bucket != lastWindowBucket) {
            lastWindowBucket = bucket;
            long expiresAt = TotpUtil.currentWindowEndMillis(now);
            int shiftHours = targetUser.shiftDurationHours > 0 ? targetUser.shiftDurationHours : 8;

            currentOtp = TotpUtil.generateCode(currentSecret, now);
            binding.tvOtpCode.setText(TotpUtil.formatCode(currentOtp));

            String payload = TotpUtil.buildQrPayload(orgId, targetUser.uid, targetUser.email,
                    currentOtp, expiresAt, shiftHours);
            Bitmap qr = QrCodeUtil.generateQrBitmap(payload, 520);
            if (qr != null) {
                binding.ivQrCode.setImageBitmap(qr);
            }

            // Publish active single-use 60s pass in Firebase RTDB
            String adminUid = FirebaseAuth.getInstance().getUid();
            DatabaseReference passRef = FirebaseUtil.getDatabase()
                    .getReference(FirebasePaths.getLoginPassesPath(orgId))
                    .child(targetUser.uid);
            passRef.setValue(TotpUtil.buildPassRecord(currentOtp, now, expiresAt, shiftHours, adminUid));
            FirebaseUtil.getDatabase()
                    .getReference(FirebasePaths.getUsersPath(orgId))
                    .child(targetUser.uid)
                    .child("lastOtpIssuedAt")
                    .setValue(now);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        ticker.removeCallbacks(tickRunnable);
        binding = null;
    }
}
