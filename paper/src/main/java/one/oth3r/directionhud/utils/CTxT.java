package one.oth3r.directionhud.utils;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import one.oth3r.directionhud.common.files.LangReader;
import one.oth3r.directionhud.common.hud.HudRainbow;
import one.oth3r.directionhud.common.utils.LangEntry;
import java.util.ArrayList;

/** Mutable message builder. Each appended sibling keeps its own immutable Adventure style. */
public final class CTxT {
    private TextComponent body = Component.empty();
    private LangEntry lang;
    private Style style = Style.empty();
    private boolean brackets;
    private HudRainbow rainbow;
    private ArrayList<TextComponent> siblings;

    public CTxT() {}
    public CTxT(String text) { body = Component.text(text); }
    public CTxT(TextComponent text) { body = text; }
    public CTxT(LangEntry entry) { lang = entry; }
    public CTxT(CTxT source) { copyFromObject(source); }

    public void copyFromObject(CTxT source) {
        body = source.body;
        lang = source.lang;
        style = source.style;
        brackets = source.brackets;
        rainbow = source.rainbow;
        siblings = source.siblings == null ? null : new ArrayList<>(source.siblings);
    }

    @Override public CTxT clone() { return new CTxT(this); }

    public CTxT text(String text) {
        body = Component.text(text);
        lang = null;
        return this;
    }

    public CTxT text(CTxT text) {
        body = text.b();
        lang = null;
        return this;
    }

    public CTxT append(String value) { return append(Component.text(value)); }
    public CTxT append(LangEntry value) { return append(value.asCTxT()); }
    public CTxT append(CTxT value) { return append(value.b()); }
    public CTxT append(TextComponent value) {
        if (value == Component.empty()) return this;
        if (siblings == null) siblings = new ArrayList<>();
        siblings.add(value);
        return this;
    }

    public CTxT wrapper() { brackets = true; return this; }
    public CTxT rainbow(HudRainbow colors) { rainbow = colors; return this; }
    public CTxT color(String hex) {
        style = style.color(hex == null ? null : TextColor.fromHexString(hex.startsWith("#") ? hex : "#" + hex));
        return this;
    }
    public CTxT click(ClickEvent event) { style = style.clickEvent(event); return this; }
    public CTxT hover(CTxT hint) {
        style = style.hoverEvent(hint == null ? null : HoverEvent.showText(hint.b()));
        return this;
    }

    private CTxT decorate(TextDecoration key, boolean value) {
        style = style.decoration(key, value);
        return this;
    }
    public CTxT bold() { return bold(true); }
    public CTxT bold(boolean value) { return decorate(TextDecoration.BOLD, value); }
    public CTxT italic() { return italic(true); }
    public CTxT italic(boolean value) { return decorate(TextDecoration.ITALIC, value); }
    public CTxT strikethrough(boolean value) { return decorate(TextDecoration.STRIKETHROUGH, value); }
    public CTxT underline(boolean value) { return decorate(TextDecoration.UNDERLINED, value); }
    public CTxT obfuscate(boolean value) { return decorate(TextDecoration.OBFUSCATED, value); }

    public boolean isEmpty() {
        return !brackets && lang == null && body.content().isEmpty() && body.children().isEmpty() && siblings == null;
    }

    private TextComponent colored(TextComponent input) {
        if (rainbow == null) return input;
        var text = PlainTextComponentSerializer.plainText().serialize(input);
        var result = Component.text();
        for (int offset = 0, i = 0; offset < text.length(); i++) {
            int point = text.codePointAt(offset);
            result.append(Component.text(Character.toString(point), TextColor.color(rainbow.rgb(i))));
            offset += Character.charCount(point);
        }
        return result.build();
    }

    public TextComponent b() {
        var content = lang == null ? body : LangReader.of(lang.key(),lang.args()).getTxT().b();
        var rendered = colored(content);
        if (!style.isEmpty()) rendered = rendered.style(rendered.style().merge(style));
        if (!brackets && siblings == null) return rendered;
        var result = Component.text();
        if (brackets) {
            var actions = Style.style().clickEvent(style.clickEvent()).hoverEvent(style.hoverEvent()).build();
            result.append(Component.text("[").style(actions), rendered, Component.text("]").style(actions));
        } else result.append(rendered);
        if (siblings != null) result.append(siblings);
        return result.build();
    }

    @Override public String toString() {
        return PlainTextComponentSerializer.plainText().serialize(b());
    }
}
