package com.uzylabs.sentinelshield.prosec.ai

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck

private const val TAG = "AppCheckInit"

/** Install the build-specific provider before any Firebase-backed feature runs. */
@SuppressLint("LogNotTimber")
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val firebaseApp = if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        } else {
            FirebaseApp.getInstance()
        }

        if (firebaseApp == null) {
            Log.w(TAG, "Default FirebaseApp is not configured (missing google-services.json); skipping App Check setup.")
            return
        }

        FirebaseAppCheck.getInstance(firebaseApp)
            .installAppCheckProviderFactory(firebaseApp.appCheckProvider(intent))
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check: ${e.javaClass.simpleName}")
    }
}
