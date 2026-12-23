package tn.chifaa.api.security;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;
import tn.chifaa.api.ApiException;
import tn.chifaa.api.Settings;

/**
 * Protects the content of the identities table.
 * Encryption (reversible with the key) keeps the number; the hash (not reversible) finds the account at login.
 */
@Component
public class PhoneVault {
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKeySpec encryptionKey;
    private final SecretKeySpec hashKey;
    private final SecureRandom random = new SecureRandom();

    PhoneVault(Settings settings) {
        byte[] key = Base64.getUrlDecoder().decode(settings.identityKey());
        if (key.length != 32) {
            throw new IllegalStateException("IDENTITY_KEY must be 32 bytes");
        }
        encryptionKey = new SecretKeySpec(key, "AES");
        hashKey = new SecretKeySpec(settings.phonePepper().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    /** "+216 20 123 456", "20123456" and "0021620123456" are the same number. */
    public static String normalize(String phone) {
        String digits = phone.replaceAll("[^0-9]", "").replaceFirst("^(00)?216(?=[0-9]{8}$)", "");
        if (!digits.matches("[0-9]{8}")) {
            throw ApiException.badRequest("invalid_phone", "A Tunisian number has 8 digits");
        }
        return "+216" + digits;
    }

    public byte[] encrypt(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, encryptionKey, new GCMParameterSpec(TAG_BITS, iv));
            byte[] secret = cipher.doFinal(text.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.allocate(iv.length + secret.length).put(iv).put(secret).array();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public String decrypt(byte[] stored) {
        if (stored == null) {
            return null;
        }
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, encryptionKey, new GCMParameterSpec(TAG_BITS, stored, 0, IV_BYTES));
            return new String(cipher.doFinal(stored, IV_BYTES, stored.length - IV_BYTES), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A plain SHA-256 could be reversed by trying the 100 million possible numbers, so a secret is mixed in. */
    public String hash(String normalizedPhone) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(hashKey);
            return HexFormat.of().formatHex(mac.doFinal(normalizedPhone.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
