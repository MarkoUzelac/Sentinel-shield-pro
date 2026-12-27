package com.uzylabs.sentinelshield.prosec.ai

import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

internal fun FirebaseApp.appCheckProvider(intent: Intent?): DebugAppCheckProviderFactory {
    val token = intent?.getStringExtra("FIREBASE_APPCHECK_DEBUG_TOKEN")
    if (!token.isNullOrEmpty()) {
        // The debug provider reads this preference during initialization.
        applicationContext.getSharedPreferences(
            "com.google.firebase.appcheck.debug.store.$persistenceKey",
            Context.MODE_PRIVATE
        ).edit(commit = true) {
            putString("com.google.firebase.appcheck.debug.DEBUG_SECRET", token)
        }
    }
    return DebugAppCheckProviderFactory.getInstance()
}
