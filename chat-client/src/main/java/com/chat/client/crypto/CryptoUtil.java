package com.chat.client.crypto;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Hybrid RSA-2048 + AES-256-GCM encryption utility.
 * 
 * Encrypt flow:
 *   1. Generate a random AES-256 key
 *   2. Encrypt plaintext with AES-GCM (authenticated encryption)
 *   3. Encrypt the AES key with recipient's RSA public key
 *   4. Return: base64(encryptedAESKey) + "::" + base64(iv + ciphertext)
 * 
 * Decrypt flow:
 *   1. Split the bundle at "::"
 *   2. Decrypt the AES key with own RSA private key
 *   3. Decrypt the ciphertext with the recovered AES key + IV
 */
public class CryptoUtil {

    private static final String RSA_ALGORITHM = "RSA";
    private static final String RSA_CIPHER = "RSA/ECB/OAEPWithSHA-256AndMGF1Padding";
    private static final String AES_ALGORITHM = "AES";
    private static final String AES_CIPHER = "AES/GCM/NoPadding";
    private static final int RSA_KEY_SIZE = 2048;
    private static final int AES_KEY_SIZE = 256;
    private static final int GCM_IV_LENGTH = 12;    // 96 bits
    private static final int GCM_TAG_LENGTH = 128;   // 128 bits

    // ─── RSA Key Pair Generation ─────────────────────────────────────────

    /**
     * Generate a fresh RSA-2048 key pair for this session.
     */
    public static KeyPair generateKeyPair() throws NoSuchAlgorithmException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance(RSA_ALGORITHM);
        generator.initialize(RSA_KEY_SIZE, new SecureRandom());
        return generator.generateKeyPair();
    }

    // ─── Key Serialization ───────────────────────────────────────────────

    /**
     * Encode a PublicKey to a Base64 string (X.509 format) for transmission.
     */
    public static String publicKeyToBase64(PublicKey key) {
        return Base64.getEncoder().encodeToString(key.getEncoded());
    }

    /**
     * Decode a Base64 string back to a PublicKey object.
     */
    public static PublicKey base64ToPublicKey(String base64) throws Exception {
        byte[] keyBytes = Base64.getDecoder().decode(base64);
        X509EncodedKeySpec spec = new X509EncodedKeySpec(keyBytes);
        KeyFactory factory = KeyFactory.getInstance(RSA_ALGORITHM);
        return factory.generatePublic(spec);
    }

    // ─── Hybrid Encrypt ──────────────────────────────────────────────────

    /**
     * Encrypt a plaintext message using hybrid RSA+AES.
     * 
     * @param plaintext       The message to encrypt
     * @param recipientPubKey The recipient's RSA public key
     * @return Encrypted bundle: base64(rsaEncryptedAESKey)::base64(iv+aesCiphertext)
     */
    public static String hybridEncrypt(String plaintext, PublicKey recipientPubKey) throws Exception {
        // 1. Generate random AES-256 key
        KeyGenerator aesGen = KeyGenerator.getInstance(AES_ALGORITHM);
        aesGen.init(AES_KEY_SIZE, new SecureRandom());
        SecretKey aesKey = aesGen.generateKey();

        // 2. Encrypt plaintext with AES-GCM
        byte[] iv = new byte[GCM_IV_LENGTH];
        new SecureRandom().nextBytes(iv);

        Cipher aesCipher = Cipher.getInstance(AES_CIPHER);
        GCMParameterSpec gcmSpec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
        aesCipher.init(Cipher.ENCRYPT_MODE, aesKey, gcmSpec);
        byte[] ciphertext = aesCipher.doFinal(plaintext.getBytes("UTF-8"));

        // Combine IV + ciphertext
        byte[] ivAndCiphertext = new byte[iv.length + ciphertext.length];
        System.arraycopy(iv, 0, ivAndCiphertext, 0, iv.length);
        System.arraycopy(ciphertext, 0, ivAndCiphertext, iv.length, ciphertext.length);

        // 3. Encrypt the AES key with RSA
        Cipher rsaCipher = Cipher.getInstance(RSA_CIPHER);
        rsaCipher.init(Cipher.ENCRYPT_MODE, recipientPubKey);
        byte[] encryptedAESKey = rsaCipher.doFinal(aesKey.getEncoded());

        // 4. Return as: base64(encryptedAESKey)::base64(iv+ciphertext)
        String part1 = Base64.getEncoder().encodeToString(encryptedAESKey);
        String part2 = Base64.getEncoder().encodeToString(ivAndCiphertext);
        return part1 + "::" + part2;
    }

    // ─── Hybrid Decrypt ──────────────────────────────────────────────────

    /**
     * Decrypt a hybrid-encrypted bundle using own RSA private key.
     * 
     * @param encryptedBundle The bundle: base64(rsaEncryptedAESKey)::base64(iv+aesCiphertext)
     * @param myPrivateKey    Our RSA private key
     * @return The original plaintext
     */
    public static String hybridDecrypt(String encryptedBundle, PrivateKey myPrivateKey) throws Exception {
        String[] parts = encryptedBundle.split("::", 2);
        if (parts.length != 2) {
            throw new IllegalArgumentException("Invalid encrypted bundle format");
        }

        byte[] encryptedAESKey = Base64.getDecoder().decode(parts[0]);
        byte[] ivAndCiphertext = Base64.getDecoder().decode(parts[1]);

        // 1. Decrypt the AES key with RSA
        Cipher rsaCipher = Cipher.getInstance(RSA_CIPHER);
        rsaCipher.init(Cipher.DECRYPT_MODE, myPrivateKey);
        byte[] aesKeyBytes = rsaCipher.doFinal(encryptedAESKey);
        SecretKey aesKey = new SecretKeySpec(aesKeyBytes, AES_ALGORITHM);

        // 2. Extract IV and ciphertext
        byte[] iv = new byte[GCM_IV_LENGTH];
        byte[] ciphertext = new byte[ivAndCiphertext.length - GCM_IV_LENGTH];
        System.arraycopy(ivAndCiphertext, 0, iv, 0, GCM_IV_LENGTH);
        System.arraycopy(ivAndCiphertext, GCM_IV_LENGTH, ciphertext, 0, ciphertext.length);

        // 3. Decrypt with AES-GCM
        Cipher aesCipher = Cipher.getInstance(AES_CIPHER);
        GCMParameterSpec gcmSpec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
        aesCipher.init(Cipher.DECRYPT_MODE, aesKey, gcmSpec);
        byte[] plainBytes = aesCipher.doFinal(ciphertext);

        return new String(plainBytes, "UTF-8");
    }

    /**
     * Check if a string looks like a hybrid-encrypted bundle.
     */
    public static boolean isEncrypted(String text) {
        if (text == null || !text.contains("::")) return false;
        String[] parts = text.split("::", 2);
        if (parts.length != 2) return false;
        try {
            Base64.getDecoder().decode(parts[0]);
            Base64.getDecoder().decode(parts[1]);
            return parts[0].length() > 100; // RSA encrypted key is always long
        } catch (Exception e) {
            return false;
        }
    }
}
