package one.oth3r.directionhud;

import com.artillexstudios.axapi.libs.boostedyaml.YamlDocument;
import com.artillexstudios.axapi.utils.MessageUtils;
import com.artillexstudios.axapi.utils.StringUtils;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import com.artillexstudios.jiujiuwarps.utils.Tasks;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.regex.Pattern;

/** Format one piece of personal feedback at delivery, never persistent HUD or broadcasts. */
public final class WarpMessages extends MessageUtils {
    private static final TextColor GOLD = TextColor.color(0xFFDE99);
    private static final TextColor MINT = TextColor.color(0xA2E4DD);
    private static final TextColor LIGHT = TextColor.color(0xDBE7F4);
    private static final TextColor PINK = TextColor.color(0xFFA4AB);
    private static final Component TICKET = Component.text("!", TextColor.color(0xFFFFFF))
            .font(Key.key("jiujiu_fishing_ticket14_20261129:notice"));
    private static final Component FALLBACK = Component.text("!", GOLD);
    private static final Pattern VARIABLE = Pattern.compile("%[a-zA-Z0-9_-]+%");
    private final YamlDocument language;

    public WarpMessages(YamlDocument language, YamlDocument settings) {
        super(language, "prefix", settings);
        this.language = language;
    }

    static Component line(boolean icon, Component body) {
        if (body.equals(Component.empty())) return body;
        // Siblings prevent the CE font and tint from leaking into Chinese text or click actions.
        return Component.empty().append(icon ? TICKET : FALLBACK).append(Component.space()).append(body);
    }

    private static Component hint(Player viewer, Component body) {
        return line(Landmarks.on("hint-icon") && viewer.hasResourcePack(), body);
    }

    public static void chat(CommandSender sender, Component body) {
        if (!(sender instanceof Player viewer)) {
            sender.sendMessage(body);
        } else if (Tasks.owns(viewer)) {
            viewer.sendMessage(hint(viewer, body));
        } else {
            // Admin database completions may run on the worker. Only query pack state on the player.
            Tasks.player(viewer, () -> viewer.sendMessage(hint(viewer, body)));
        }
    }

    public static void legacy(CommandSender sender, String body) {
        if (sender instanceof Player) chat(sender, LegacyComponentSerializer.legacySection().deserialize(body));
        else sender.sendMessage(body);
    }

    public static void help(CommandSender sender, Iterable<String> lines) {
        boolean first = true;
        for (String line : lines) {
            if (first && !line.isBlank() && sender instanceof Player) {
                chat(sender, StringUtils.format(line));
                first = false;
            } else sender.sendMessage(StringUtils.formatToString(line));
        }
    }

    static void bar(Player viewer, Component body) {
        viewer.sendActionBar(hint(viewer, body));
    }

    public static void error(Player viewer, String message) {
        chat(viewer, Component.text(message, PINK));
    }

    static Component named(String label, String name) {
        return Component.text(label, MINT).append(Component.text("「" + name + "」", GOLD));
    }

    static Component cooldown(String template, long seconds) {
        if (template.equals("传送冷却还剩 %s 秒。")) template = "请等待 %s 秒后再传送";
        return Component.text(template, LIGHT).replaceText(r -> r.matchLiteral("%s")
                .replacement(Component.text(Long.toString(seconds), GOLD)));
    }

    static Component render(String key, String raw, Map<String, String> args) {
        if (key.equals("teleport.success") && args.containsKey("%warp%") &&
                (raw.equals("&#BBFFDD已传送至 &#33EEBB%warp%&#BBFFDD！") ||
                 raw.equals("&#A2E4DD已抵达&#FFDE99「%warp%」"))) {
            return named("已抵达", args.get("%warp%"));
        }
        // Interpret configuration styling first. Player names, searches and titles are literal.
        if (key.equals("teleport.in") && raw.equals("&#BBFFDD将在 &#33EEBB%seconds% &#BBFFDD秒后传送，请不要移动。"))
            raw = "&#FFDE99%seconds% &#DBE7F4秒后传送，请勿移动";
        if (key.startsWith("errors.")) raw = raw.replace("&#FF4444","&#FFA4AB").replace("&#FF0000","&#FFDE99");
        Component formatted = raw.contains("<") || raw.contains("§")
                ? StringUtils.format(raw) : LegacyComponentSerializer.legacyAmpersand().deserialize(raw);
        if (args.isEmpty()) return formatted;
        return formatted.replaceText(r -> r.match(VARIABLE).replacement((match, builder) ->
                builder.content(args.getOrDefault(match.group(), match.group()))));
    }

    @Override public void sendLang(CommandSender sender, String key, Map<String,String> args) {
        if (!(sender instanceof Player)) {
            super.sendLang(sender, key, args);
            return;
        }
        String raw = language.getString(key);
        if (raw == null || raw.isBlank()) return;
        chat(sender, render(key, raw, args));
    }

    @Override public void sendLang(CommandSender sender, String key, TagResolver... resolvers) {
        if (!(sender instanceof Player)) {
            super.sendLang(sender, key, resolvers);
            return;
        }
        String raw = language.getString(key);
        if (raw == null || raw.isBlank()) return;
        chat(sender, resolvers.length == 0 ? render(key, raw, Map.of()) : StringUtils.format(raw, resolvers));
    }
}
