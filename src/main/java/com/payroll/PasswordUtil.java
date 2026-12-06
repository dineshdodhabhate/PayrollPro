package com.payroll;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public final class PasswordUtil {
    public static final int ITERATIONS = 210_000;
    private static final SecureRandom RANDOM = new SecureRandom();
    private PasswordUtil() {}

    public static String newSalt() {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        return Base64.getEncoder().encodeToString(salt);
    }

    public static String hash(char[] password, String base64Salt, int iterations) throws Exception {
        byte[] salt = Base64.getDecoder().decode(base64Salt);
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, 256);
        try {
            byte[] bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return Base64.getEncoder().encodeToString(bytes);
        } finally { spec.clearPassword(); }
    }

    public static boolean verify(char[] password, String salt, int iterations, String storedHash) throws Exception {
        byte[] expected = Base64.getDecoder().decode(storedHash);
        byte[] actual = Base64.getDecoder().decode(hash(password, salt, iterations));
        return MessageDigest.isEqual(expected, actual);
    }
}
