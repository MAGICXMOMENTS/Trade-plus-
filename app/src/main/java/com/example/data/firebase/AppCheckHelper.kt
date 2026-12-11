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
private const val TOKEN_STORE_PREFIX = "com.google.firebase.appcheck.store."

@Volatile
private var hasLaunchDebugToken: Boolean = false
@Volatile
private var recaptchaFallbackActive: Boolean = false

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
                recaptchaFallbackActive = false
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
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "DebugAppCheckProviderFactory installed.")
            } else if (!recaptchaFallbackActive) {
                Log.w(TAG, "No debug token found in Intent extra.")
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "DebugAppCheckProviderFactory installed.")
            } else {
                Log.d(TAG, "Keeping active reCAPTCHA App Check fallback across new intent.")
            }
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

@SuppressLint("ApplySharedPref")
private fun clearExchangedTokenCache(context: Context) {
    try {
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        context.getSharedPreferences("$TOKEN_STORE_PREFIX$persistenceKey", Context.MODE_PRIVATE)
            .edit(commit = true) {
                clear()
            }
    } catch (_: Throwable) {
        // Ignore if FirebaseApp not ready
    }
}

private fun resetCachedAppCheckState(context: Context, appCheck: FirebaseAppCheck) {
    clearExchangedTokenCache(context)
    try {
        appCheck.javaClass.getMethod("resetAppCheckState").invoke(appCheck)
    } catch (_: Throwable) {
        // Safe fallback: getAppCheckToken(true) will overwrite any cached token.
    }
}

internal fun activateRecaptchaFallback(context: Context): Result<Unit> {
    if (!BuildConfig.DEBUG) {
        return Result.failure(IllegalStateException("Release build already uses reCAPTCHA App Check."))
    }
    if (hasLaunchDebugToken) {
        return Result.failure(IllegalStateException("Launch debug token was provided via Intent extra."))
    }
    return try {
        if (!ensureFirebaseAppInitialized(context)) {
            return Result.failure(IllegalStateException("FirebaseApp could not be initialized."))
        }
        val appCheck = FirebaseAppCheck.getInstance()
        resetCachedAppCheckState(context, appCheck)
        if (installRecaptchaProvider(context)) {
            recaptchaFallbackActive = true
            Result.success(Unit)
        } else {
            restoreDebugAppCheckProvider(context)
            Result.failure(IllegalStateException("recaptcha_site_key is missing or invalid."))
        }
    } catch (t: Throwable) {
        Log.w(TAG, "Recaptcha fallback activation failed: ${t.message}")
        restoreDebugAppCheckProvider(context)
        Result.failure(t)
    }
}

internal fun tryActivateRecaptchaFallback(context: Context): Boolean =
    activateRecaptchaFallback(context).isSuccess

internal fun restoreDebugAppCheckProvider(context: Context? = null) {
    if (!BuildConfig.DEBUG) return
    recaptchaFallbackActive = false
    try {
        val appCtx = context ?: FirebaseApp.getInstance().applicationContext
        val appCheck = FirebaseAppCheck.getInstance()
        resetCachedAppCheckState(appCtx, appCheck)
        appCheck.installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance()
        )
    } catch (_: Throwable) {
        // Ignore
    }
}

@SuppressLint("ApplySharedPref")
fun setCustomAppCheckDebugToken(context: Context, rawToken: String): Boolean {
    if (!BuildConfig.DEBUG) return false
    val clean = rawToken.trim()
    if (clean.isEmpty()) return false
    return try {
        if (!ensureFirebaseAppInitialized(context)) return false
        recaptchaFallbackActive = false
        val appCtx = context.applicationContext
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val prefs = appCtx.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )
        prefs.edit(commit = true) {
            putString(DEBUG_SECRET_KEY, clean)
        }
        val appCheck = FirebaseAppCheck.getInstance()
        resetCachedAppCheckState(appCtx, appCheck)
        appCheck.installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance()
        )
        Log.d(TAG, "Applied custom App Check debug token.")
        true
    } catch (t: Throwable) {
        Log.e(TAG, "Failed to apply custom App Check debug token", t)
        false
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
