package com.rseeliyur.caelum.util;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Generates and verifies 60-second rotating 6-digit One-Time Passcodes (TOTP-style HMAC-SHA256)
 * plus compact QR login payloads for Caelum shift authentication.
 */
public class TotpUtil {

    public static final long STEP_MILLIS = 60_000L; // 60-second rotation
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    public static class QrPayload {
        public String orgId;
        public String uid;
        public String email;
        public String otp;
        public long expiresAt;
        public int shiftHours;
    }

    public static String generateSecret() {
        byte[] bytes = new byte[20];
        RANDOM.nextBytes(bytes);
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            out[i * 2] = HEX[v >>> 4];
            out[i * 2 + 1] = HEX[v & 0x0F];
        }
        return new String(out);
    }

    public static String generateCode(String secret, long timeMillis) {
        if (secret == null || secret.isEmpty()) return "000000";
        long counter = timeMillis / STEP_MILLIS;
        try {
            byte[] key = secret.getBytes(StandardCharsets.UTF_8);
            byte[] data = ByteBuffer.allocate(8).putLong(counter).array();
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            byte[] hash = mac.doFinal(data);
            int offset = hash[hash.length - 1] & 0x0F;
            int binary = ((hash[offset] & 0x7F) << 24)
                    | ((hash[offset + 1] & 0xFF) << 16)
                    | ((hash[offset + 2] & 0xFF) << 8)
                    | (hash[offset + 3] & 0xFF);
            int otp = binary % 1_000_000;
            return String.format(Locale.US, "%06d", otp);
        } catch (Exception e) {
            return "000000";
        }
    }

    public static String formatCode(String code) {
        if (code == null || code.length() != 6) return code != null ? code : "— —";
        return code.substring(0, 3) + " " + code.substring(3);
    }

    public static boolean verifyCode(String secret, String submitted, long timeMillis) {
        if (secret == null || submitted == null) return false;
        String clean = submitted.replaceAll("\\s+", "");
        if (clean.length() != 6) return false;
        String current = generateCode(secret, timeMillis);
        if (current.equals(clean)) return true;
        // 5-second rollover grace window for slow typing right at :00
        long intoWindow = timeMillis % STEP_MILLIS;
        if (intoWindow < 5_000L) {
            String previous = generateCode(secret, timeMillis - STEP_MILLIS);
            return previous.equals(clean);
        }
        return false;
    }

    public static int secondsRemaining(long timeMillis) {
        long elapsed = (timeMillis % STEP_MILLIS) / 1000L;
        int rem = (int) (60L - elapsed);
        return rem <= 0 ? 60 : rem;
    }

    public static long currentWindowEndMillis(long timeMillis) {
        long windowStart = (timeMillis / STEP_MILLIS) * STEP_MILLIS;
        return windowStart + STEP_MILLIS;
    }

    public static String buildQrPayload(String orgId, String uid, String email,
                                        String otp, long expiresAtMillis, int shiftHours) {
        return "CAELUM1|"
                + sanitize(orgId) + "|"
                + sanitize(uid) + "|"
                + sanitize(email) + "|"
                + sanitize(otp) + "|"
                + expiresAtMillis + "|"
                + Math.max(1, shiftHours);
    }

    public static QrPayload parseQrPayload(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim();
        if (!trimmed.startsWith("CAELUM1|")) return null;
        String[] parts = trimmed.split("\\|");
        if (parts.length < 7) return null;
        try {
            QrPayload p = new QrPayload();
            p.orgId = parts[1];
            p.uid = parts[2];
            p.email = parts[3];
            p.otp = parts[4];
            p.expiresAt = Long.parseLong(parts[5]);
            p.shiftHours = Math.max(1, Integer.parseInt(parts[6]));
            return p;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static Map<String, Object> buildPassRecord(String otp, long issuedAt, long expiresAt, int shiftHours, String issuedBy) {
        Map<String, Object> m = new HashMap<>();
        m.put("otp", otp);
        m.put("issuedAt", issuedAt);
        m.put("expiresAt", expiresAt);
        m.put("shiftHours", Math.max(1, shiftHours));
        m.put("used", false);
        m.put("issuedBy", issuedBy != null ? issuedBy : "admin");
        return m;
    }

    private static String sanitize(String s) {
        return s == null ? "" : s.replace("|", "");
    }
}
