package com.example.v_sat_compass.data.repository;

import android.content.Context;
import android.util.Log;

import com.example.v_sat_compass.util.SharedGson;
import com.google.gson.JsonSyntaxException;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.List;

/**
 * Unified AES-256-GCM encrypted JSON list store used for both the offline exam result sync queue
 * and the dead-letter queue, with atomic replacement and optional corrupt-file quarantine.
 */
public final class EncryptedQueueFileStore {

    private static final String TAG = "EncryptedQueueFileStore";

    private final String fileName;
    private final byte[] magicHeader;
    private final boolean quarantineOnCorrupt;

    public EncryptedQueueFileStore(String fileName, byte[] magicHeader, boolean quarantineOnCorrupt) {
        this.fileName = fileName;
        this.magicHeader = magicHeader;
        this.quarantineOnCorrupt = quarantineOnCorrupt;
    }

    public <T> List<T> loadList(Context context, byte[] keyBytes, Type listType) {
        File file = new File(context.getFilesDir(), fileName);
        if (!file.exists()) {
            return new ArrayList<>();
        }
        try {
            String json = readPayloadJson(file, keyBytes);
            List<T> items = SharedGson.get().fromJson(json, listType);
            return items != null ? items : new ArrayList<>();
        } catch (IOException | GeneralSecurityException | JsonSyntaxException e) {
            if (quarantineOnCorrupt) {
                Log.e(TAG, "loadList failed for " + fileName + ", quarantining corrupt file", e);
                quarantineCorruptFile(context, file);
            } else {
                Log.w(TAG, "loadList failed for " + fileName, e);
            }
            return new ArrayList<>();
        }
    }

    public <T> boolean saveList(Context context, byte[] keyBytes, List<T> items) {
        File target = new File(context.getFilesDir(), fileName);
        try {
            byte[] plainBytes = SharedGson.get().toJson(items).getBytes(StandardCharsets.UTF_8);
            byte[] encrypted = OfflineCryptoHelper.encrypt(plainBytes, keyBytes, magicHeader);
            OfflineCryptoHelper.writeAtomically(target, encrypted);
            return true;
        } catch (IOException | GeneralSecurityException e) {
            Log.e(TAG, "saveList failed for " + fileName, e);
            return false;
        }
    }

    private String readPayloadJson(File file, byte[] keyBytes)
            throws IOException, GeneralSecurityException {
        byte[] raw = OfflineCryptoHelper.readAllBytes(file);
        if (OfflineCryptoHelper.hasMagicHeader(raw, magicHeader)) {
            byte[] plain = OfflineCryptoHelper.decrypt(raw, keyBytes, magicHeader);
            return new String(plain, StandardCharsets.UTF_8);
        }
        // Backward-compatible read for legacy unencrypted JSON files (migrated on next save).
        return new String(raw, StandardCharsets.UTF_8);
    }

    private void quarantineCorruptFile(Context context, File file) {
        if (file == null || !file.exists()) {
            return;
        }
        File quarantine = new File(
                context.getFilesDir(), fileName + ".corrupt-" + System.currentTimeMillis());
        try {
            Files.move(file.toPath(), quarantine.toPath(), StandardCopyOption.REPLACE_EXISTING);
            Log.e(TAG, "Quarantined corrupt queue file to " + quarantine.getName());
        } catch (IOException moveEx) {
            Log.e(TAG, "Failed to quarantine corrupt queue file " + file.getName(), moveEx);
        }
    }
}
