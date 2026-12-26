package com.rseeliyur.caelum.util;

import android.content.Context;

import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;

/**
 * Provisions real Firebase Auth Email/Password accounts on a secondary FirebaseApp
 * instance so the currently signed-in Administrator is NEVER logged out when adding
 * a new team member.
 */
public class SecondaryAuthProvisioner {

    private static final String SECONDARY_APP_NAME = "CaelumAdminProvisioner";

    public interface ProvisionCallback {
        void onSuccess(String uid, boolean alreadyExisted);
        void onError(String message);
    }

    private static FirebaseAuth getSecondaryAuth(Context context) {
        FirebaseApp secondary = null;
        for (FirebaseApp app : FirebaseApp.getApps(context.getApplicationContext())) {
            if (SECONDARY_APP_NAME.equals(app.getName())) {
                secondary = app;
                break;
            }
        }
        if (secondary == null) {
            FirebaseOptions options = FirebaseApp.getInstance().getOptions();
            secondary = FirebaseApp.initializeApp(context.getApplicationContext(), options, SECONDARY_APP_NAME);
        }
        return FirebaseAuth.getInstance(secondary);
    }

    public static void createOrLinkUser(Context context, String email, String password, ProvisionCallback callback) {
        if (email == null || email.trim().isEmpty() || password == null || password.length() < 6) {
            callback.onError("Valid email and password (min 6 characters) are required.");
            return;
        }

        FirebaseAuth secondaryAuth = getSecondaryAuth(context);
        secondaryAuth.createUserWithEmailAndPassword(email.trim(), password).addOnCompleteListener(task -> {
            if (task.isSuccessful() && secondaryAuth.getCurrentUser() != null) {
                String newUid = secondaryAuth.getCurrentUser().getUid();
                secondaryAuth.signOut();
                callback.onSuccess(newUid, false);
            } else if (task.getException() instanceof FirebaseAuthUserCollisionException) {
                // Email already exists in Firebase Auth — verify password to safely obtain its real UID and link workspace
                secondaryAuth.signInWithEmailAndPassword(email.trim(), password).addOnCompleteListener(signTask -> {
                    if (signTask.isSuccessful() && secondaryAuth.getCurrentUser() != null) {
                        String existingUid = secondaryAuth.getCurrentUser().getUid();
                        secondaryAuth.signOut();
                        callback.onSuccess(existingUid, true);
                    } else {
                        String err = signTask.getException() != null
                                ? signTask.getException().getMessage()
                                : "Email already exists with a different password.";
                        callback.onError(err);
                    }
                });
            } else {
                String err = task.getException() != null
                        ? task.getException().getMessage()
                        : "Failed to create Firebase Auth account.";
                callback.onError(err);
            }
        });
    }
}
