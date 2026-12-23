package tn.chifaa.app.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * The login token and the reading preferences.
 * The token is encrypted with a key that stays inside the phone's secure hardware (Android Keystore).
 */
public class Session {
    private static final String KEY_NAME = "session";
    private static final String TOKEN = "token";
    private static final int IV_BYTES = 12;

    private final SharedPreferences store;
    private String token;

    /** The profile of the logged-in person. Kept in memory only. */
    public Models.Profile profile;

    public Session(Context context) {
        store = context.getSharedPreferences("session", Context.MODE_PRIVATE);
        token = decrypt(store.getString(TOKEN, null));
    }

    public synchronized String token() {
        return token;
    }

    public synchronized void open(String newToken) {
        token = newToken;
        store.edit().putString(TOKEN, encrypt(newToken)).apply();
    }

    public synchronized void close() {
        token = null;
        profile = null;
        store.edit().remove(TOKEN).putBoolean("lock", false).apply();
    }

    /** 0 is the normal size, 3 the largest. It multiplies the size chosen in the phone settings. */
    public int textSize() {
        return store.getInt("text_size", 0);
    }

    public float textScale() {
        return 1f + 0.15f * textSize();
    }

    public void setTextSize(int step) {
        store.edit().putInt("text_size", step).apply();
    }

    public boolean locked() {
        return store.getBoolean("lock", false);
    }

    public void setLocked(boolean locked) {
        store.edit().putBoolean("lock", locked).apply();
    }

    private static SecretKey key() throws GeneralSecurityException, java.io.IOException {
        KeyStore keys = KeyStore.getInstance("AndroidKeyStore");
        keys.load(null);
        SecretKey existing = (SecretKey) keys.getKey(KEY_NAME, null);
        if (existing != null) {
            return existing;
        }
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY_NAME, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }

    private static String encrypt(String text) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key());
            byte[] secret = cipher.doFinal(text.getBytes(StandardCharsets.UTF_8));
            byte[] all = new byte[IV_BYTES + secret.length];
            System.arraycopy(cipher.getIV(), 0, all, 0, IV_BYTES);
            System.arraycopy(secret, 0, all, IV_BYTES, secret.length);
            return Base64.encodeToString(all, Base64.NO_WRAP);
        } catch (GeneralSecurityException | java.io.IOException e) {
            return null; // She stays logged in until the app closes, then logs in again.
        }
    }

    private static String decrypt(String stored) {
        if (stored == null) {
            return null;
        }
        try {
            byte[] all = Base64.decode(stored, Base64.NO_WRAP);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, all, 0, IV_BYTES));
            return new String(cipher.doFinal(all, IV_BYTES, all.length - IV_BYTES), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | java.io.IOException | IllegalArgumentException e) {
            return null; // The key is gone (new phone, reset): she logs in again.
        }
    }
}
