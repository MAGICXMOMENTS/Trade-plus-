package com.example.data.firebase

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.edit
import com.example.BuildConfig
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"

private var hasLaunchDebugToken: Boolean = false

@SuppressLint("ApplySharedPref")
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (!ensureFirebaseAppInitialized(context)) {
            Log.w(TAG, "Skipping App Check setup: default FirebaseApp is not initialized.")
            return
        }

        if (BuildConfig.DEBUG) {
            val debugToken = try {
                intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()
            } catch (_: Throwable) {
                null
            }

            if (!debugToken.isNullOrEmpty()) {
                hasLaunchDebugToken = true
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // CRITICAL: MUST use commit = true instead of apply() so the secret is written
                // synchronously before DebugAppCheckProviderFactory reads it.
                prefs.edit(commit = true) {
                    putString(DEBUG_SECRET_KEY, debugToken)
                }
                Log.d(TAG, "App Check debug secret configured successfully.")
            } else {
                Log.w(TAG, "No debug token found in Intent extra.")
            }

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            installRecaptchaProvider(context)
        }
    } catch (t: Throwable) {
        Log.e(TAG, "Failed to initialize Firebase App Check", t)
    }
}

private fun installRecaptchaProvider(context: Context): Boolean {
    val siteKey = try {
        context.getString(R.string.recaptcha_site_key)
    } catch (_: Throwable) {
        Log.w(TAG, "recaptcha_site_key string resource not found in package.")
        return false
    }
    if (isPlaceholderFirebaseValue(siteKey)) {
        Log.w(TAG, "recaptcha_site_key resource string is blank or placeholder.")
        return false
    }
    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
        RecaptchaAppCheckProviderFactory.getInstance(siteKey.trim())
    )
    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
    return true
}

internal fun tryActivateRecaptchaFallback(context: Context): Boolean {
    if (!BuildConfig.DEBUG || hasLaunchDebugToken) return false
    return try {
        if (!ensureFirebaseAppInitialized(context)) return false
        installRecaptchaProvider(context)
    } catch (t: Throwable) {
        Log.w(TAG, "Recaptcha fallback activation failed: ${t.message}")
        false
    }
}

internal fun restoreDebugAppCheckProvider() {
    if (!BuildConfig.DEBUG) return
    try {
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance()
        )
    } catch (_: Throwable) {
        // Ignore
    }
}

fun getAppCheckDebugToken(context: Context): String? {
    if (!BuildConfig.DEBUG) return null
    return try {
        if (!ensureFirebaseAppInitialized(context)) return null
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val prefs = context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )
        prefs.getString(DEBUG_SECRET_KEY, null)?.takeIf { it.isNotBlank() }
    } catch (_: Throwable) {
        null
    }
}
