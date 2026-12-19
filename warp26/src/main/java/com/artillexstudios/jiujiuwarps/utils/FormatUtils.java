package com.artillexstudios.jiujiuwarps.utils;

import com.artillexstudios.axintegrations.types.CurrencyIntegration;
import com.artillexstudios.jiujiuwarps.hooks.HookManager;
import com.artillexstudios.jiujiuwarps.placeholders.WarpPlaceholders;

public class FormatUtils {

    public static String formatCurrency(CurrencyIntegration integration, double amount) {
        String formatted = WarpPlaceholders.format(amount);
        if (integration == null) return formatted;
        HookManager.CurrencyOptions currencyOptions = HookManager.getCurrencyOptions(integration);
        if (currencyOptions == null) return formatted;
        return currencyOptions.displayName().replace("%price%", formatted);
    }
}
