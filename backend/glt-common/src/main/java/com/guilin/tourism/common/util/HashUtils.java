package com.guilin.tourism.common.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 哈希工具。区块链存证只上链哈希摘要，不落明文，这里统一用 SHA-256。
 */
public final class HashUtils {

    private static final char[] HEX = "0123456789abcdef".toCharArray();
    /** 创世哈希，链上第一条记录的前置哈希 */
    public static final String GENESIS_HASH = "0x" + "0".repeat(64);

    private HashUtils() {
    }

    public static String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return "0x" + toHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private static String toHex(byte[] bytes) {
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            out[i * 2] = HEX[v >>> 4];
            out[i * 2 + 1] = HEX[v & 0x0F];
        }
        return new String(out);
    }

    /** 缩短展示用：0x7f3a9c41…c9d2 */
    public static String shorten(String hash) {
        if (hash == null || hash.length() <= 14) {
            return hash;
        }
        return hash.substring(0, 10) + "…" + hash.substring(hash.length() - 4);
    }
}
