package com.rseeliyur.caelum.util;

import static org.junit.Assert.*;

import org.junit.Test;

public class FormatUtilTest {

    @Test
    public void testCurrencySymbols() {
        assertEquals("$", FormatUtil.currencySymbolFor("USD"));
        assertEquals("₹", FormatUtil.currencySymbolFor("INR"));
        assertEquals("€", FormatUtil.currencySymbolFor("EUR"));
        assertEquals("£", FormatUtil.currencySymbolFor("GBP"));
        assertEquals("$", FormatUtil.currencySymbolFor(null));
    }

    @Test
    public void testQtyFormatting() {
        assertEquals("5", FormatUtil.qty(5.0));
        assertEquals("5.25", FormatUtil.qty(5.25));
    }

    @Test
    public void testAccountNames() {
        assertEquals("Cash & Receivables", FormatUtil.accountName("11000"));
        assertEquals("Inventory Asset", FormatUtil.accountName("12000"));
        assertEquals("Accounts Payable", FormatUtil.accountName("21000"));
        assertEquals("Sales Revenue", FormatUtil.accountName("41000"));
        assertEquals("Cost of Goods Sold", FormatUtil.accountName("51000"));
        assertEquals("Inventory Adjustment", FormatUtil.accountName("52000"));
    }

    @Test
    public void testSafeAndShortId() {
        assertEquals("Fallback", FormatUtil.safe("   ", "Fallback"));
        assertEquals("Hello", FormatUtil.safe("  Hello  ", "Fallback"));
        assertEquals("ABCDEF12", FormatUtil.shortId("abcdef123456"));
        assertEquals("—", FormatUtil.shortId(null));
    }
}
