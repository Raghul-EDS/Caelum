package com.rseeliyur.caelum;

import android.app.Application;
import android.util.Log;

import com.google.firebase.database.FirebaseDatabase;
import com.rseeliyur.caelum.util.Logger;

public class CaelumApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        
        // 1. Initialize Firebase with Persistence
        FirebaseDatabase.getInstance("https://caelum-erp-default-rtdb.asia-southeast1.firebasedatabase.app").setPersistenceEnabled(true);
        Logger.initialize(this);

        // 2. Setup Global Crash Reporter
        final Thread.UncaughtExceptionHandler defaultHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            try {
                Logger.crash("FatalCrash", throwable);
                // Give some time for Firebase to write the log to local disk before the process dies
                Thread.sleep(1500); 
            } catch (Exception e) {
                Log.e("CaelumApp", "Error in crash reporter", e);
            } finally {
                if (defaultHandler != null) {
                    defaultHandler.uncaughtException(thread, throwable);
                } else {
                    System.exit(1);
                }
            }
        });
        
        Logger.i("Application", "Caelum ERP started. App Version: "
                + com.rseeliyur.caelum.BuildConfig.VERSION_NAME);
    }
}
