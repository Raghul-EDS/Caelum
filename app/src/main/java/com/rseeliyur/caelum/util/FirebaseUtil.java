package com.rseeliyur.caelum.util;

import com.google.firebase.database.FirebaseDatabase;

public class FirebaseUtil {
    private static final String DB_URL = "https://caelum-erp-default-rtdb.asia-southeast1.firebasedatabase.app";

    public static FirebaseDatabase getDatabase() {
        return FirebaseDatabase.getInstance(DB_URL);
    }
}
