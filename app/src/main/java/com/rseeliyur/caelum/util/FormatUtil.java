package com.rseeliyur.caelum.util;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class FormatUtil {

    private static final SimpleDateFormat DATE_FORMAT = new SimpleDateFormat("MMM dd, yyyy", Locale.getDefault());
    private static final SimpleDateFormat DATE_TIME_FORMAT = new SimpleDateFormat("MMM dd · hh:mm a", Locale.getDefault());
    private static final SimpleDateFormat TIME_FORMAT = new SimpleDateFormat("hh:mm a", Locale.getDefault());
    private static final SimpleDateFormat SHORT_DAY_FORMAT = new SimpleDateFormat("EEE", Locale.getDefault());
    private static final SimpleDateFormat DAY_KEY_FORMAT = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    public static String currency(double amount) {
        String sym = SessionManager.getInstance().getCurrencySymbol();
        if (amount < 0) {
            return String.format(Locale.getDefault(), "-%s%,.2f", sym, Math.abs(amount));
        }
        return String.format(Locale.getDefault(), "%s%,.2f", sym, amount);
    }

    public static String currencyCompact(double amount) {
        String sym = SessionManager.getInstance().getCurrencySymbol();
        double abs = Math.abs(amount);
        String sign = amount < 0 ? "-" : "";
        if (abs >= 1_000_000) {
            return String.format(Locale.getDefault(), "%s%s%.1fM", sign, sym, abs / 1_000_000.0);
        } else if (abs >= 10_000) {
            return String.format(Locale.getDefault(), "%s%s%.1fK", sign, sym, abs / 1_000.0);
        }
        return String.format(Locale.getDefault(), "%s%s%,.2f", sign, sym, abs);
    }

    public static String qty(double quantity) {
        if (Math.abs(quantity - Math.rint(quantity)) < 0.001) {
            return String.format(Locale.getDefault(), "%.0f", quantity);
        }
        return String.format(Locale.getDefault(), "%.2f", quantity);
    }

    public static String date(long epochMillis) {
        if (epochMillis <= 0) return "—";
        return DATE_FORMAT.format(new Date(epochMillis));
    }

    public static String dateTime(long epochMillis) {
        if (epochMillis <= 0) return "—";
        return DATE_TIME_FORMAT.format(new Date(epochMillis));
    }

    public static String time(long epochMillis) {
        if (epochMillis <= 0) return "—";
        return TIME_FORMAT.format(new Date(epochMillis));
    }

    public static String shortDay(long epochMillis) {
        return SHORT_DAY_FORMAT.format(new Date(epochMillis));
    }

    public static String dayKey(long epochMillis) {
        return DAY_KEY_FORMAT.format(new Date(epochMillis));
    }

    public static String relativeTime(long epochMillis) {
        if (epochMillis <= 0) return "Just now";
        long diff = System.currentTimeMillis() - epochMillis;
        if (diff < 60_000) return "Just now";
        if (diff < 3_600_000) return (diff / 60_000) + "m ago";
        if (diff < 86_400_000) return (diff / 3_600_000) + "h ago";
        return (diff / 86_400_000) + "d ago";
    }

    public static String currencySymbolFor(String code) {
        if (code == null || code.trim().isEmpty()) return "$";
        switch (code.trim().toUpperCase(Locale.US)) {
            case "INR": return "₹";
            case "EUR": return "€";
            case "GBP": return "£";
            case "JPY": return "¥";
            case "AED": return "AED ";
            case "SGD": return "S$";
            case "AUD": return "A$";
            case "CAD": return "C$";
            case "USD":
            default: return "$";
        }
    }

    public static String accountName(String code) {
        if (code == null) return "Account";
        switch (code) {
            case "11000": return "Cash & Receivables";
            case "12000": return "Inventory Asset";
            case "21000": return "Accounts Payable";
            case "41000": return "Sales Revenue";
            case "51000": return "Cost of Goods Sold";
            case "52000": return "Inventory Adjustment";
            default: return "Account " + code;
        }
    }

    public static String safe(String value, String fallback) {
        return (value != null && !value.trim().isEmpty()) ? value.trim() : fallback;
    }

    public static String shortId(String id) {
        if (id == null || id.isEmpty()) return "—";
        return id.length() > 8 ? id.substring(0, 8).toUpperCase(Locale.US) : id.toUpperCase(Locale.US);
    }
}
