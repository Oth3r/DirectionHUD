package com.artillexstudios.jiujiuwarps.hooks;

import com.artillexstudios.axapi.libs.boostedyaml.block.implementation.Section;
import com.artillexstudios.axintegrations.IntegrationManager;
import com.artillexstudios.axintegrations.IntegrationSetup;
import com.artillexstudios.axintegrations.IntegrationType;
import com.artillexstudios.axintegrations.api.AxIntegrationsAPI;
import com.artillexstudios.axintegrations.types.CurrencyIntegration;
import com.artillexstudios.jiujiuwarps.hooks.currency.PlaceholderCurrencyIntegration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.CURRENCIES;
import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.HOOKS;

public class HookManager {
    private static final Map<String, CurrencyOptions> currencyOptions = new java.util.concurrent.ConcurrentHashMap<>();
    private static final List<CurrencyIntegration> placeholderCurrencyIntegrations = new java.util.concurrent.CopyOnWriteArrayList<>();

    public record CurrencyOptions(String displayName) {}

    public static void setupHooks() {
        IntegrationSetup.builder()
                .enableCurrencyIntegrations(name -> {
                    Section currencies = CURRENCIES.getSection("currencies");
                    return currencies.getBoolean("%s.register".formatted(name), true);
                }, name -> {
                    Section currencies = CURRENCIES.getSection("currencies");
                    List<Map<?, ?>> list = currencies.getMapList("%s.enabled".formatted(name));
                    if (list.isEmpty()) { // this should never be called
                        String displayName = currencies.getString("%s.name".formatted(name));
                        currencyOptions.put(name, new CurrencyOptions(displayName));
                        return Collections.singletonList("");
                    }
                    Set<String> set = new HashSet<>();
                    for (Map<?, ?> map : list) {
                        String currencyName = (String) map.get("currency-name");
                        String displayName = (String) map.get("name");
                        set.add(currencyName);
                        currencyOptions.put("%s-%s".formatted(name, currencyName), new CurrencyOptions(displayName));
                    }
                    return new ArrayList<>(set);
                })
                .enableProtectionIntegrations(name -> {
                    return HOOKS.getBoolean("hooks.protection.%s".formatted(name), true);
                })
                .runAfterLoad(() -> {
                    {
                        boolean modified = false;
                        for (String name : IntegrationManager.listAvailableIntegrations(IntegrationType.PROTECTION).keySet()) {
                            String route = "%s.%s".formatted("hooks.protection", name);
                            if (HOOKS.getString(route) == null) {
                                HOOKS.set(route, true);
                                modified = true;
                            }
                        }
                        if (modified) HOOKS.save();
                    }
                    {
                        boolean modified = false;
                        Map<String, Boolean> currencyIntegrations = new HashMap<>();
                        for (String name : IntegrationManager.listAvailableIntegrations(IntegrationType.CURRENCY).values()) {
                            String[] st = name.split("-");
                            currencyIntegrations.put(st[0], st.length > 1);
                        }
                        for (Map.Entry<String, Boolean> entry : currencyIntegrations.entrySet()) {
                            String plugin = entry.getKey();
                            boolean multiCurrency = entry.getValue();
                            String route = "currencies.%s".formatted(plugin);
                            if (CURRENCIES.getSection(route) == null) {
                                CURRENCIES.set("%s.register".formatted(route), true);
                                if (!multiCurrency) {
                                    CURRENCIES.set("%s.name".formatted(route), defaultCurrencyName(plugin));
                                } else {
                                    List<Map<String, String>> mapList = new ArrayList<>();
                                    Map<String, String> map = new HashMap<>();
                                    map.put("currency-name", "coins");
                                    map.put("name", "%price% 金币");
                                    mapList.add(map);
                                    CURRENCIES.set("%s.enabled".formatted(route), mapList);
                                }
                                modified = true;
                            }
                        }
                        if (modified) CURRENCIES.save();
                    }

                    registerPlaceholderCurrencies();
                })
                .runAfterSetup(() -> {
                    for (CurrencyIntegration integration : CurrencyIntegration.list()) {
                        if (integration instanceof PlaceholderCurrencyIntegration) continue;
                        String name = integration.getName();
                        if (!integration.getFormattedName().equals(integration.getName())) continue;
                        currencyOptions.put(name, new CurrencyOptions(CURRENCIES.getString("currencies.%s.name".formatted(name))));
                    }
                })
                .setup();
    }

    private static String defaultCurrencyName(String plugin) {
        return "%price% " + switch (plugin) {
            case "Experience" -> "经验值";
            case "Level" -> "经验等级";
            case "PlayerPoints" -> "点券";
            default -> "金币";
        };
    }

    public static void updateHooks() {
        currencyOptions.clear();
        IntegrationManager.reload(() -> {
            for (CurrencyIntegration integration : placeholderCurrencyIntegrations) {
                AxIntegrationsAPI.unregisterIntegration(integration);
            }
            registerPlaceholderCurrencies();
        });
        for (CurrencyIntegration integration : CurrencyIntegration.list()) {
            if (integration instanceof PlaceholderCurrencyIntegration) continue;
            String name = integration.getFormattedName();
            if (!name.equals(integration.getName())) {
                String[] plugin = name.split("-");
                Section currencies = CURRENCIES.getSection("currencies");
                List<Map<?, ?>> list = currencies.getMapList("%s.enabled".formatted(plugin[0]));
                for (Map<?, ?> map : list) {
                    String currencyName = (String) map.get("currency-name");
                    if (!currencyName.equals(plugin[1])) continue;
                    String displayName = (String) map.get("name");
                    currencyOptions.put(name, new CurrencyOptions(displayName));
                }
                continue;
            }
            currencyOptions.put(name, new CurrencyOptions(CURRENCIES.getString("currencies.%s.name".formatted(name))));
        }
    }

    private static void registerPlaceholderCurrencies() {
        Section placeholderCurrencies = CURRENCIES.getSection("placeholder-currencies");
        for (String route : placeholderCurrencies.getRoutesAsStrings(false)) {
            Section section = placeholderCurrencies.getSection(route);
            if (!section.getBoolean("register", false)) continue;
            PlaceholderCurrencyIntegration integration = new PlaceholderCurrencyIntegration(route, section);
            if (!integration.canLoad()) continue;
            if (!integration.setup()) continue;
            AxIntegrationsAPI.registerIntegration(integration);
            placeholderCurrencyIntegrations.add(integration);
            String val = section.getString("name", "%price% 金币");
            currencyOptions.put(route, new CurrencyOptions(val));
        }
    }

    public static CurrencyOptions getCurrencyOptions(CurrencyIntegration integration) {
        return currencyOptions.get(integration.getFormattedName());
    }
}
