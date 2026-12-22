package com.artillexstudios.jiujiuwarps.commands;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.ComponentLike;
import one.oth3r.directionhud.WarpMessages;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import revxrsal.commands.bukkit.BukkitCommandActor;
import revxrsal.commands.bukkit.BukkitCommandHandler;

import java.util.UUID;

/** Keep the command framework's localized errors, decorating only its player replies. */
record HintActor(BukkitCommandActor delegate) implements BukkitCommandActor {
    public void reply(String text) { if (!text.isBlank()) WarpMessages.legacy(getSender(), text); }
    public void error(String text) { reply(text); }
    public void reply(ComponentLike body) { WarpMessages.chat(getSender(), body.asComponent()); }
    public String getName() { return delegate.getName(); }
    public UUID getUniqueId() { return delegate.getUniqueId(); }
    public CommandSender getSender() { return delegate.getSender(); }
    public boolean isPlayer() { return delegate.isPlayer(); }
    public boolean isConsole() { return delegate.isConsole(); }
    public Player getAsPlayer() { return delegate.getAsPlayer(); }
    public Player requirePlayer() { return delegate.requirePlayer(); }
    public ConsoleCommandSender requireConsole() { return delegate.requireConsole(); }
    public Audience audience() { return delegate.audience(); }
    public BukkitCommandHandler getCommandHandler() { return delegate.getCommandHandler(); }
}
