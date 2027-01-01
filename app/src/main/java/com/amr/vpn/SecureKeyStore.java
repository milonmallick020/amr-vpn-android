package com.amr.vpn;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import com.wireguard.crypto.KeyPair;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Creates one WireGuard client keypair on the phone and encrypts the private key
 * with an AES key held in Android Keystore. The private key is never embedded in
 * the APK or written to logs.
 */
public final class SecureKeyStore {
    private static final String PREFS = "amr_secure_v1";
    private static final String KEY_ALIAS = "amr_vpn_client_key_encryption";
    private static final String PREF_PRIVATE_CIPHER = "client_private_ciphertext";
    private static final String PREF_PRIVATE_IV = "client_private_iv";
    private static final String PREF_PUBLIC = "client_public_key";
    private static final String PREF_PAIRED = "server_peer_registered";

    private final SharedPreferences preferences;

    public SecureKeyStore(Context context) {
        preferences = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public synchronized ClientIdentity getOrCreateIdentity() throws Exception {
        String storedPublic = preferences.getString(PREF_PUBLIC, null);
        String storedCipher = preferences.getString(PREF_PRIVATE_CIPHER, null);
        String storedIv = preferences.getString(PREF_PRIVATE_IV, null);

        if (storedPublic != null && storedCipher != null && storedIv != null) {
            // Validate that the encrypted private key can still be opened.
            decrypt(storedCipher, storedIv);
            return new ClientIdentity(storedPublic);
        }

        KeyPair pair = new KeyPair();
        String privateKey = pair.getPrivateKey().toBase64();
        String publicKey = pair.getPublicKey().toBase64();
        encryptAndStore(privateKey);
        preferences.edit().putString(PREF_PUBLIC, publicKey).apply();
        return new ClientIdentity(publicKey);
    }

    public synchronized String getClientPrivateKey() throws Exception {
        String cipherText = preferences.getString(PREF_PRIVATE_CIPHER, null);
        String iv = preferences.getString(PREF_PRIVATE_IV, null);
        if (cipherText == null || iv == null) {
            throw new IllegalStateException("Device key is not initialized. Reopen AMR VPN.");
        }
        return decrypt(cipherText, iv);
    }

    public String getClientPublicKey() {
        return preferences.getString(PREF_PUBLIC, "");
    }

    public boolean isServerPeerRegistered() {
        return preferences.getBoolean(PREF_PAIRED, false);
    }

    public void setServerPeerRegistered(boolean registered) {
        preferences.edit().putBoolean(PREF_PAIRED, registered).apply();
    }

    private void encryptAndStore(String plainText) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKeystoreKey());
        byte[] encrypted = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
        preferences.edit()
                .putString(PREF_PRIVATE_CIPHER, Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .putString(PREF_PRIVATE_IV, Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP))
                .apply();
    }

    private String decrypt(String encryptedText, String ivText) throws Exception {
        byte[] encrypted = Base64.decode(encryptedText, Base64.NO_WRAP);
        byte[] iv = Base64.decode(ivText, Base64.NO_WRAP);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKeystoreKey(), new GCMParameterSpec(128, iv));
        return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
    }

    private SecretKey getOrCreateKeystoreKey() throws Exception {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        if (keyStore.containsAlias(KEY_ALIAS)) {
            return (SecretKey) keyStore.getKey(KEY_ALIAS, null);
        }

        KeyGenerator generator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build();
        generator.init(spec);
        return generator.generateKey();
    }

    public static final class ClientIdentity {
        public final String publicKey;

        private ClientIdentity(String publicKey) {
            this.publicKey = publicKey;
        }
    }
}
