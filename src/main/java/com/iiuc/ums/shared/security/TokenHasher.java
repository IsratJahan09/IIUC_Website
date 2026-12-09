package com.iiuc.ums.shared.security;

import com.iiuc.ums.shared.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Hashes OTPs and verification tokens with HMAC-SHA256 and a server secret, so the database
 * never contains a usable code. Also creates random URL-safe tokens.
 */
@Component
public class TokenHasher {

    private static final Logger log = LoggerFactory.getLogger(TokenHasher.class);

    private final byte[] key;
    private final SecureRandom random = new SecureRandom();

    public TokenHasher(AppProperties properties) {
        String secret = properties.otp().secret();
        if (secret != null && secret.length() >= 32) {
            this.key = secret.getBytes(StandardCharsets.UTF_8);
        } else {
            if (secret != null && !secret.isBlank()) {
                log.warn("UMS_OTP_SECRET is shorter than 32 characters; using a random secret instead.");
            }
            this.key = new byte[32];
            random.nextBytes(this.key);
        }
    }

    public String hash(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("HMAC-SHA256 not available", ex);
        }
    }

    /** Constant-time comparison of a raw value with a stored hash. */
    public boolean matches(String raw, String storedHash) {
        if (raw == null || storedHash == null) {
            return false;
        }
        return MessageDigest.isEqual(hash(raw).getBytes(StandardCharsets.US_ASCII),
                storedHash.getBytes(StandardCharsets.US_ASCII));
    }

    /** 32 random bytes, URL-safe Base64 (for email-verification links). */
    public String randomToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
