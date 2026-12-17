package com.example.v_sat_compass.data.repository;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.v_sat_compass.util.SecurePreferencesHelper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Shared AES-256-GCM encryption, Keystore-backed key provisioning, and atomic file I/O
 * helper used by both offline exam bundles and the offline sync queue.
 * Parameterizes both {@code magicHeader} and {@code prefKey} to preserve format compatibility.
 */
public final class OfflineCryptoHelper {

    public static final String CIPHER_TRANSFORMATION = "AES/GCM/NoPadding";
    public static final int GCM_IV_LENGTH_BYTES = 12;
    public static final int GCM_TAG_BITS = 128;
    public static final int GCM_TAG_BYTES = 16;
    public static final int AES_KEY_SIZE_BYTES = 32;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final Object KEY_LOCK = new Object();

    private OfflineCryptoHelper() {}

    public static byte[] generateRandomKeyBytes() {
        byte[] key = new byte[AES_KEY_SIZE_BYTES];
        SECURE_RANDOM.nextBytes(key);
        return key;
    }

    public static byte[] loadOrCreateAesKey(Context context, String prefKey) {
        synchronized (KEY_LOCK) {
            SharedPreferences prefs = SecurePreferencesHelper.getPrefs(context);
            String encoded = prefs.getString(prefKey, null);
            if (encoded != null && !encoded.isEmpty()) {
                byte[] decoded = Base64.getDecoder().decode(encoded);
                if (decoded.length == 16 || decoded.length == 32) {
                    return decoded;
                }
            }
            byte[] newKey = generateRandomKeyBytes();
            prefs.edit()
                    .putString(prefKey, Base64.getEncoder().encodeToString(newKey))
                    .apply();
            return newKey;
        }
    }

    public static byte[] encrypt(byte[] plain, byte[] keyBytes, byte[] magicHeader)
            throws IOException, GeneralSecurityException {
        if (plain == null) {
            return new byte[0];
        }
        byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
        SECURE_RANDOM.nextBytes(iv);

        Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION);
        SecretKeySpec keySpec = new SecretKeySpec(keyBytes, "AES");
        GCMParameterSpec gcmSpec = new GCMParameterSpec(GCM_TAG_BITS, iv);
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, gcmSpec);

        byte[] cipherText = cipher.doFinal(plain);

        byte[] result = new byte[magicHeader.length + iv.length + cipherText.length];
        System.arraycopy(magicHeader, 0, result, 0, magicHeader.length);
        System.arraycopy(iv, 0, result, magicHeader.length, iv.length);
        System.arraycopy(cipherText, 0, result, magicHeader.length + iv.length, cipherText.length);
        return result;
    }

    public static byte[] decrypt(byte[] encryptedBytes, byte[] keyBytes, byte[] magicHeader)
            throws IOException, GeneralSecurityException {
        if (encryptedBytes == null || encryptedBytes.length == 0) {
            return new byte[0];
        }
        if (!hasMagicHeader(encryptedBytes, magicHeader)) {
            throw new IOException("Invalid encrypted payload: missing expected magic header");
        }
        int minLength = magicHeader.length + GCM_IV_LENGTH_BYTES + GCM_TAG_BYTES;
        if (encryptedBytes.length < minLength) {
            throw new IOException("Corrupted AES-GCM payload: truncated file (< " + minLength + " bytes)");
        }

        byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
        System.arraycopy(encryptedBytes, magicHeader.length, iv, 0, GCM_IV_LENGTH_BYTES);
        int cipherOffset = magicHeader.length + GCM_IV_LENGTH_BYTES;
        int cipherLen = encryptedBytes.length - cipherOffset;

        Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION);
        SecretKeySpec keySpec = new SecretKeySpec(keyBytes, "AES");
        GCMParameterSpec gcmSpec = new GCMParameterSpec(GCM_TAG_BITS, iv);
        cipher.init(Cipher.DECRYPT_MODE, keySpec, gcmSpec);

        return cipher.doFinal(encryptedBytes, cipherOffset, cipherLen);
    }

    public static boolean hasMagicHeader(byte[] data, byte[] magicHeader) {
        if (data == null || magicHeader == null || data.length < magicHeader.length) {
            return false;
        }
        for (int i = 0; i < magicHeader.length; i++) {
            if (data[i] != magicHeader[i]) {
                return false;
            }
        }
        return true;
    }

    public static byte[] readAllBytes(File file) throws IOException {
        return Files.readAllBytes(file.toPath());
    }

    public static void writeAtomically(File targetFile, byte[] bytes) throws IOException {
        File parentDir = targetFile.getParentFile();
        if (parentDir != null && !parentDir.exists() && !parentDir.mkdirs()) {
            throw new IOException("Cannot create directory " + parentDir.getAbsolutePath());
        }

        File tempFile = new File(parentDir, targetFile.getName() + ".tmp");
        if (tempFile.exists()) {
            tempFile.delete();
        }

        try {
            try (FileOutputStream fos = new FileOutputStream(tempFile)) {
                fos.write(bytes);
                fos.flush();
                fos.getFD().sync();
            }
            try {
                Files.move(
                        tempFile.toPath(),
                        targetFile.toPath(),
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING
                );
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(
                        tempFile.toPath(),
                        targetFile.toPath(),
                        StandardCopyOption.REPLACE_EXISTING
                );
            }
        } catch (IOException e) {
            if (tempFile.exists()) {
                tempFile.delete();
            }
            throw e;
        }
    }
}
