package com.example.v_sat_compass.util;

import android.content.Context;

import androidx.appcompat.app.AlertDialog;

import com.example.v_sat_compass.R;

/**
 * In-app Vietnamese legal documents compliant with Decree 13/2023/NĐ-CP and Play Store policies.
 */
public final class LegalDialogs {

    private LegalDialogs() {}

    public static void showPrivacyPolicy(Context context) {
        if (context == null) return;
        new AlertDialog.Builder(context)
                .setTitle(R.string.legal_privacy_policy_title)
                .setMessage(R.string.legal_privacy_policy_body)
                .setPositiveButton(R.string.btn_close, null)
                .show();
    }

    public static void showTermsOfService(Context context) {
        if (context == null) return;
        new AlertDialog.Builder(context)
                .setTitle(R.string.legal_terms_title)
                .setMessage(R.string.legal_terms_body)
                .setPositiveButton(R.string.btn_close, null)
                .show();
    }
}
