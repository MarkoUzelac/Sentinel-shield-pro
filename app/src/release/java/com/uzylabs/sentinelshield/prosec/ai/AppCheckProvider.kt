package com.uzylabs.sentinelshield.prosec.ai

import android.content.Intent
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

internal fun FirebaseApp.appCheckProvider(@Suppress("UNUSED_PARAMETER") intent: Intent?) =
    PlayIntegrityAppCheckProviderFactory.getInstance()
