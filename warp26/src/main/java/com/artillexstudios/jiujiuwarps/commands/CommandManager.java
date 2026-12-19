package com.artillexstudios.jiujiuwarps.commands;

import com.artillexstudios.jiujiuwarps.JiuJiuWarps;
import com.artillexstudios.jiujiuwarps.commands.annotations.AllWarps;
import com.artillexstudios.jiujiuwarps.commands.annotations.OwnWarps;
import com.artillexstudios.jiujiuwarps.utils.CommandMessages;
import com.artillexstudios.jiujiuwarps.warps.Warp;
import com.artillexstudios.jiujiuwarps.warps.WarpManager;
import revxrsal.commands.bukkit.BukkitCommandActor;
import revxrsal.commands.bukkit.BukkitCommandHandler;
import revxrsal.commands.exception.CommandErrorException;
import revxrsal.commands.orphan.Orphans;

import java.util.Locale;
import java.util.Map;

import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.CONFIG;
import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.MESSAGEUTILS;

public class CommandManager {
    private static BukkitCommandHandler handler = null;

    public static void load() {
        handler = BukkitCommandHandler.create(JiuJiuWarps.getInstance());

        handler.getTranslator().add(new CommandMessages());
        var defaultErrors = handler.getExceptionHandler();
        handler.setExceptionHandler((error, actor) -> defaultErrors.handleException(error,
                actor instanceof BukkitCommandActor b && b.isPlayer() ? new HintActor(b) : actor));
        handler.setLocale(Locale.of("en", "US"));

        handler.getAutoCompleter().registerSuggestionFactory(parameter -> {
            if (parameter.hasAnnotation(AllWarps.class)) {
                return (args, sender, command) -> {
                    return WarpManager.getWarps().stream().map(Warp::getName).toList();
                };
            }
            if (parameter.hasAnnotation(OwnWarps.class)) {
                return (args, sender, command) -> {
                    return WarpManager.getWarps(sender.getUniqueId()).stream().map(Warp::getName).toList();
                };
            }
            return null;
        });

        handler.registerValueResolver(Warp.class, resolver -> {
            String name = resolver.popForParameter();
            Warp warp = WarpManager.getWarp(name);
            if (warp == null) {
                MESSAGEUTILS.sendLang(resolver.actor().as(BukkitCommandActor.class).getSender(), "errors.not-found", Map.of("%warp%", name));
                throw new CommandErrorException();
            }
            return warp;
        });

        reload();
    }

    public static void stop() { if(handler!=null) handler.unregisterAllCommands(); }

    public static void reload() {
        handler.unregisterAllCommands();

        handler.register(Orphans.path(CONFIG.getStringList("admin-command-aliases").toArray(String[]::new)).handler(new AdminCommand()));

        if (CONFIG.getBoolean("enable-brigadier-support", false)) {
            handler.registerBrigadier();
        }
    }
}
