package one.oth3r.directionhud.common.files;

import net.kyori.adventure.text.event.ClickEvent;
import one.oth3r.directionhud.common.hud.HudRainbow;
import one.oth3r.directionhud.utils.CTxT;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class NativeTextTest {
    @Test void localeOverridesDoNotReadUnrelatedConfig(@TempDir Path root) throws Exception {
        Files.writeString(root.resolve("config.json"), "invalid");
        assertEquals("使用：", LangReader.load(root,"config").get("msg.usage"));
        Files.writeString(Files.createDirectory(root.resolve("lang")).resolve("zh_cn.json"),"{\"msg.usage\":\"用法\"}");
        var localized=LangReader.load(root,"zh_CN");
        assertEquals("用法",localized.get("msg.usage"));
        assertEquals("错误：",localized.get("msg.error"));
    }

    @Test void substitutionsAndActionsStayInTheirOwnComponents() {
        var click=ClickEvent.runCommand("/jjwarp");
        var link=new CTxT("地标").wrapper().click(click).hover(new CTxT("查看")).append("!");
        assertEquals("2 [地标]! [地标]! % %4$d", LangReader.format("%2$d %1$s %1$s %% %4$d",link,2).toString());
        var parts=link.b().children();
        assertEquals(click,parts.get(1).clickEvent());
        assertNotNull(parts.get(1).hoverEvent());
        assertNull(parts.getLast().clickEvent());
        assertNull(parts.getLast().hoverEvent());
    }

    @Test void rainbowUsesOneColorPerCodePoint(){
        var colored=new CTxT("🌸中").rainbow(new HudRainbow(15,45));
        assertEquals("🌸中",colored.toString());
        var children=colored.b().children();
        assertEquals(2,children.size());
        assertNotEquals(children.getFirst().color(),children.getLast().color());
    }
}
