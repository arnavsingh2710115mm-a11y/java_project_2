package quiz;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Utility for salted PBKDF2-HMAC-SHA256 password hashing and constant-time verification.
 */
public class Passwords {

    /**
     * Generates a unique random salt and returns the encoded {@code salt:hash} string.
     *
     * @param password plain-text password
     * @return salted password hash suitable for database storage
     */
    public static String hash(String password) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        return Base64.getEncoder().encodeToString(salt) + ":" + derive(password, salt);
    }

    /**
     * Verifies a plain-text password against a stored {@code salt:hash} value.
     *
     * @param password plain-text candidate password
     * @param stored stored {@code salt:hash} string
     * @return {@code true} if the password matches
     */
    public static boolean matches(String password, String stored) {
        String[] parts = stored.split(":");
        byte[] salt = Base64.getDecoder().decode(parts[0]);
        return MessageDigest.isEqual(
            Base64.getDecoder().decode(parts[1]),
            Base64.getDecoder().decode(derive(password, salt))
        );
    }

    private static String derive(String password, byte[] salt) {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, 120000, 256);
        try {
            byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec)
                .getEncoded();
            return Base64.getEncoder().encodeToString(key);
        } catch (Exception e) {
            throw new IllegalStateException("Password protection is unavailable.", e);
        } finally {
            spec.clearPassword();
        }
    }
}
