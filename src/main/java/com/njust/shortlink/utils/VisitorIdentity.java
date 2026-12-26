package com.njust.shortlink.utils;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.HexFormat;

/**
 * 访客标识 = SHA-256(进程随机盐 | 日期 | IP | UA)。每天轮换，不把原始 IP 写入数据库。
 */
@Component
public class VisitorIdentity {
    private final byte[] salt = new byte[32];

    public VisitorIdentity() {
        new SecureRandom().nextBytes(salt);
    }

    public String hash(String ip, String userAgent) {
        return hashOn(ip, userAgent, LocalDate.now());
    }

    String hashOn(String ip, String userAgent, LocalDate date) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(salt);
            digest.update((date + "|" + (ip == null ? "" : ip) + "|"
                    + (userAgent == null ? "" : userAgent)).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
