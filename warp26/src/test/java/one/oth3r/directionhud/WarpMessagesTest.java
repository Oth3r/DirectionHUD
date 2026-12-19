package one.oth3r.directionhud;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class WarpMessagesTest {
    private static String plain(Component c) {
        return PlainTextComponentSerializer.plainText().serialize(c);
    }

    @Test void ticketIsScopedToOneGlyphAndNeverStealsTheAction() {
        var body=Component.text("查看").clickEvent(ClickEvent.runCommand("/jjwarp"));
        var line=WarpMessages.line(true,body);
        assertEquals("! 查看",plain(line));
        assertNull(line.font());
        var mark=line.children().getFirst();
        assertEquals("jiujiu_fishing_ticket14_20261129:notice",mark.font().asString());
        assertEquals(0xFFFFFF,mark.color().value());
        assertNull(mark.clickEvent());
        assertSame(body,line.children().getLast());
        assertNull(WarpMessages.line(false,body).children().getFirst().font());
        assertEquals("",plain(WarpMessages.line(true,Component.empty())));
    }

    @Test void arrivalMigratesOnlyShippedTextAndNeverInterpretsTheTitle() {
        var args=Map.of("%warp%","云海<red>%warp%&a");
        var body=WarpMessages.render("teleport.success","&#BBFFDD已传送至 &#33EEBB%warp%&#BBFFDD！",args);
        assertEquals("! 已抵达「云海<red>%warp%&a」",plain(WarpMessages.line(true,body)));
        assertEquals(0xA2E4DD,body.color().value());
        assertEquals(0xFFDE99,body.children().getLast().color().value());
        assertEquals(body,WarpMessages.render("teleport.success","&#A2E4DD已抵达&#FFDE99「%warp%」",args));
        assertEquals("已收藏「云海小镇」",plain(WarpMessages.named("已收藏","云海小镇")));
    }

    @Test void customLanguageAndLiteralValuesSurviveTogether() {
        var args=Map.of("%warp%","<red>港口%player%", "%player%","Alex");
        assertEquals("抵达 <red>港口%player% / Alex",plain(WarpMessages.render("teleport.success",
                "&#BBFFDD抵达 %warp% / %player%",args)));
    }

    @Test void countdownAndFailedTeleportUseTheSameTicket() {
        var delay=WarpMessages.render("teleport.in","&#BBFFDD将在 &#33EEBB%seconds% &#BBFFDD秒后传送，请不要移动。",Map.of("%seconds%","2"));
        assertEquals("! 2 秒后传送，请勿移动",plain(WarpMessages.line(true,delay)));
        var error=WarpMessages.render("errors.moved","&#FF4444检测到移动，已取消本次传送。",Map.of());
        assertEquals("! 检测到移动，已取消本次传送。",plain(WarpMessages.line(true,error)));
        assertEquals(0xFFA4AB,error.color().value());
    }

    @Test void voteCooldownRoundsUpAndUsesExistingHint() {
        long end=93000L;
        assertEquals(30,SharedPlaces.secondsLeft(end,63000));
        assertEquals(18,SharedPlaces.secondsLeft(end,75001));
        assertEquals(2,SharedPlaces.secondsLeft(end,91999));
        assertEquals(1,SharedPlaces.secondsLeft(end,92000));
        assertEquals(1,SharedPlaces.secondsLeft(end,92999));
        assertEquals(0,SharedPlaces.secondsLeft(end,93000));
        assertEquals(0,SharedPlaces.secondsLeft(end,93001));
        assertEquals(0,SharedPlaces.secondsLeft(0,63000));
        assertEquals("! 顶踩冷却还剩 18 秒",plain(WarpMessages.line(true,
                WarpMessages.cooldown("顶踩冷却还剩 %s 秒",SharedPlaces.secondsLeft(end,75001)))));
        assertEquals("顶踩共用 30 秒冷却",plain(WarpMessages.cooldown("顶踩共用 %s 秒冷却",30)));
    }

    @Test void cooldownHighlightsActualTimeAndPreservesOtherLanguages() {
        assertEquals("请等待 3 秒后再传送",plain(WarpMessages.cooldown("传送冷却还剩 %s 秒。",3)));
        assertEquals("Wait 1 seconds",plain(WarpMessages.cooldown("Wait %s seconds",1)));
    }
}
