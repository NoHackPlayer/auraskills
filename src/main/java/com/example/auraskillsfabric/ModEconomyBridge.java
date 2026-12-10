package com.example.auraskillsfabric;

import java.lang.reflect.Method;
import java.text.DecimalFormat;
import java.util.UUID;

public final class ModEconomyBridge {
    private static boolean initialized = false;
    private static boolean available = false;
    private static Method mGetBalance;
    private static Method mAddCents;
    private static Method mSpendCents;
    private static Method mFormatCents;
    private static Method mSave;
    private static final DecimalFormat FMT = new DecimalFormat("#,##0.##");

    private ModEconomyBridge() {}

    private static synchronized void ensureInit() {
        if (initialized) return;
        initialized = true;
        try {
            Class<?> cls = Class.forName("com.example.randomoredrop.ModEconomy");
            mGetBalance = cls.getMethod("getBalanceCents", UUID.class);
            mAddCents = cls.getMethod("addCents", UUID.class, long.class);
            mSpendCents = cls.getMethod("spendCents", UUID.class, long.class);
            mFormatCents = cls.getMethod("formatCents", long.class);
            try {
                mSave = cls.getMethod("save");
            } catch (NoSuchMethodException ignored) {
                mSave = null;
            }
            available = true;
        } catch (Throwable ignored) {
            available = false;
        }
    }

    public static boolean isAvailable() {
        ensureInit();
        return available;
    }

    public static long getBalanceCents(UUID uuid) {
        ensureInit();
        if (!available || uuid == null) return 0L;
        try {
            Object res = mGetBalance.invoke(null, uuid);
            return (res instanceof Long l) ? l : 0L;
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    public static boolean addCents(UUID uuid, long cents) {
        ensureInit();
        if (!available || uuid == null || cents <= 0L) return false;
        try {
            mAddCents.invoke(null, uuid, cents);
            if (mSave != null) mSave.invoke(null);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean spendCents(UUID uuid, long cents) {
        ensureInit();
        if (!available || uuid == null || cents <= 0L) return false;
        try {
            Object res = mSpendCents.invoke(null, uuid, cents);
            if (res instanceof Boolean b && b) {
                if (mSave != null) mSave.invoke(null);
                return true;
            }
            return false;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static String formatCents(long cents) {
        ensureInit();
        if (available && mFormatCents != null) {
            try {
                Object res = mFormatCents.invoke(null, cents);
                if (res instanceof String s) return s;
            } catch (Throwable ignored) {}
        }
        return FMT.format(cents / 100.0);
    }
}
