package com.emergency.security;

import at.favre.lib.crypto.bcrypt.BCrypt;

/**
 * BCrypt password hashing and constant-time verification helper.
 */
public final class PasswordHasher {

    private static final int BCRYPT_COST = 12;

    private PasswordHasher() {
    }

    public static String hash(String rawPassword) {
        if (rawPassword == null || rawPassword.isEmpty()) {
            throw new IllegalArgumentException("Password cannot be empty.");
        }
        return BCrypt.withDefaults().hashToString(BCRYPT_COST, rawPassword.toCharArray());
    }

    public static boolean verify(String rawPassword, String storedHash) {
        if (rawPassword == null || storedHash == null || storedHash.isBlank()) {
            return false;
        }
        BCrypt.Result result = BCrypt.verifyer().verify(rawPassword.toCharArray(), storedHash);
        return result.verified;
    }
}
