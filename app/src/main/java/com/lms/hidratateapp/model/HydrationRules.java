package com.lms.hidratateapp.model;

import java.util.List;

public final class HydrationRules {
    public static final int MAX_AMOUNT = 5000;

    private HydrationRules() {}

    /** Devuelve cero para entradas inválidas y -1 para cantidades superiores al límite. */
    public static int parseAmount(String text) {
        try {
            int amount = Integer.parseInt(text);
            return amount > MAX_AMOUNT ? -1 : Math.max(0, amount);
        } catch (NumberFormatException error) {
            return 0;
        }
    }

    public static boolean validGoal(int goal) {
        return goal >= 500 && goal <= 10000 && goal % 250 == 0;
    }

    public static int total(List<WaterRecord> records) {
        long total = 0;
        for (WaterRecord record : records) total += record.amount;
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    public static int percentage(int consumed, int goal) {
        return (int) Math.min(Integer.MAX_VALUE, Math.round(100.0 * consumed / goal));
    }
}
