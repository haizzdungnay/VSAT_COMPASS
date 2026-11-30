package com.example.v_sat_compass.util;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

import java.io.IOException;
import java.security.GeneralSecurityException;

/**
 * Provides Android Keystore-backed EncryptedSharedPreferences for sensitive auth tokens,
 * user role cache, and per-device offline encryption keys.
 */
public final class SecurePreferencesHelper {

    private static final String TAG = "SecurePrefsHelper";
    public static final String PREF_NAME = "vsat_prefs";

    private static volatile SharedPreferences cachedPrefs;
    private static volatile SharedPreferences testOverride;

    private SecurePreferencesHelper() {
    }

    public static void setOverrideForTest(SharedPreferences prefs) {
        testOverride = prefs;
        cachedPrefs = prefs;
    }

    public static SharedPreferences getPrefs(Context context) {
        if (testOverride != null) {
            return testOverride;
        }
        if (cachedPrefs != null) {
            return cachedPrefs;
        }
        synchronized (SecurePreferencesHelper.class) {
            if (testOverride != null) {
                return testOverride;
            }
            if (cachedPrefs != null) {
                return cachedPrefs;
            }
            Context appCtx = context.getApplicationContext();
            try {
                cachedPrefs = createEncryptedPrefs(appCtx);
            } catch (GeneralSecurityException | IOException ex) {
                Log.w(TAG, "EncryptedSharedPreferences init failed; resetting corrupted prefs", ex);
                appCtx.deleteSharedPreferences(PREF_NAME);
                try {
                    cachedPrefs = createEncryptedPrefs(appCtx);
                } catch (GeneralSecurityException | IOException retryEx) {
                    throw new IllegalStateException("Cannot initialize EncryptedSharedPreferences", retryEx);
                }
            }
            return cachedPrefs;
        }
    }

    private static SharedPreferences createEncryptedPrefs(Context appCtx)
            throws GeneralSecurityException, IOException {
        MasterKey masterKey = new MasterKey.Builder(appCtx)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build();
        return EncryptedSharedPreferences.create(
                appCtx,
                PREF_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        );
    }
}
