package com.freshcart.admin.utils;

import java.text.NumberFormat;
import java.util.Locale;

public class CurrencyUtils {
    private static final Locale INDIAN_LOCALE = new Locale("en", "IN");

    public static String formatRupee(double amount) {
        try {
            NumberFormat formatter = NumberFormat.getNumberInstance(INDIAN_LOCALE);
            return "₹" + formatter.format((long) amount);
        } catch (Exception e) {
            return "₹" + (int) amount;
        }
    }

    public static String formatRupee(long amount) {
        try {
            NumberFormat formatter = NumberFormat.getNumberInstance(INDIAN_LOCALE);
            return "₹" + formatter.format(amount);
        } catch (Exception e) {
            return "₹" + amount;
        }
    }

    public static String formatRupee(int amount) {
        return formatRupee((long) amount);
    }

    public static String formatRupeeWithPlus(double amount) {
        return "+" + formatRupee(amount);
    }

    public static String formatRupeeWithPlus(long amount) {
        return "+" + formatRupee(amount);
    }
}
