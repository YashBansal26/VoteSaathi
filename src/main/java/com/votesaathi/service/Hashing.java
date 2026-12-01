package com.votesaathi.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;

public final class Hashing {
    public static final SecureRandom RANDOM = new SecureRandom();
    private Hashing() {}

    public static String sha256(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Receipt code like 7F3A-91C2-0B5E: 48 random bits, easy to read out. */
    public static String receiptCode() {
        byte[] b = new byte[6];
        RANDOM.nextBytes(b);
        String h = HexFormat.of().withUpperCase().formatHex(b);
        return h.substring(0, 4) + "-" + h.substring(4, 8) + "-" + h.substring(8, 12);
    }

    public static String digits(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(RANDOM.nextInt(10));
        return sb.toString();
    }
}
