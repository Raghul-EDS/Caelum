package com.rseeliyur.caelum.util;

import static org.junit.Assert.*;

import org.junit.Test;

public class TotpUtilTest {

    @Test
    public void testSecretAndCodeGeneration() {
        String secret = TotpUtil.generateSecret();
        assertNotNull(secret);
        assertEquals(40, secret.length());

        long now = 1_700_000_000_000L;
        String code1 = TotpUtil.generateCode(secret, now);
        String code2 = TotpUtil.generateCode(secret, now + 5_000L);
        assertEquals(6, code1.length());
        assertEquals(code1, code2);
        assertTrue(TotpUtil.verifyCode(secret, code1, now));
        assertFalse(TotpUtil.verifyCode(secret, "000000".equals(code1) ? "111111" : "000000", now));
    }

    @Test
    public void testSixtySecondRotation() {
        String secret = "abcdef0123456789abcdef0123456789abcdef01";
        long start = (1_700_000_000_000L / 60_000L) * 60_000L;
        String window1 = TotpUtil.generateCode(secret, start);
        String window2 = TotpUtil.generateCode(secret, start + 60_000L);
        assertNotEquals(window1, window2);
        // 2s rollover grace window still accepts previous code
        assertTrue(TotpUtil.verifyCode(secret, window1, start + 62_000L));
        // After grace window it is rejected
        assertFalse(TotpUtil.verifyCode(secret, window1, start + 70_000L));
    }

    @Test
    public void testQrPayloadRoundTrip() {
        long exp = 1_800_000_060_000L;
        String raw = TotpUtil.buildQrPayload("org_123", "uid_456", "cashier@shop.com", "482910", exp, 8);
        TotpUtil.QrPayload parsed = TotpUtil.parseQrPayload(raw);
        assertNotNull(parsed);
        assertEquals("org_123", parsed.orgId);
        assertEquals("uid_456", parsed.uid);
        assertEquals("cashier@shop.com", parsed.email);
        assertEquals("482910", parsed.otp);
        assertEquals(exp, parsed.expiresAt);
        assertEquals(8, parsed.shiftHours);
        assertNull(TotpUtil.parseQrPayload("INVALID_QR"));
    }

    @Test
    public void testSecondsRemainingAndFormatting() {
        long start = (1_700_000_000_000L / 60_000L) * 60_000L;
        assertEquals(60, TotpUtil.secondsRemaining(start));
        assertEquals(45, TotpUtil.secondsRemaining(start + 15_000L));
        assertEquals("482 910", TotpUtil.formatCode("482910"));
    }
}
