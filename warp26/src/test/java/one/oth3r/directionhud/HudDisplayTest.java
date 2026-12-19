package one.oth3r.directionhud;

import one.oth3r.directionhud.common.LoopManager;
import one.oth3r.directionhud.common.files.Config;
import one.oth3r.directionhud.common.files.FileData;
import one.oth3r.directionhud.common.files.playerdata.CachedPData;
import one.oth3r.directionhud.common.files.playerdata.PData;
import one.oth3r.directionhud.common.utils.Helper;
import one.oth3r.directionhud.common.utils.Vec;
import one.oth3r.directionhud.utils.DPlayer;
import one.oth3r.directionhud.utils.Utl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import java.io.BufferedReader;
import java.io.StringReader;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HudDisplayTest {
    private final Config previous = FileData.getConfig();
    @AfterEach void restore() { FileData.setConfig(previous); }

    @Test void oldConfigStopsExistingPlayersWithoutBlankingOtherPlugins() {
        Config old = new Config();
        old.updateFromReader(new BufferedReader(new StringReader(
                "{\"version\":1.8,\"hud\":{\"editing\":true,\"loop-ticks\":1}}")));
        FileData.setConfig(old);
        assertFalse(FileData.hudDisplayEnabled());
        DPlayer player = mock(DPlayer.class, CALLS_REAL_METHODS);
        doReturn("Player").when(player).getName();
        doReturn(new Vec(0,0,0)).when(player).getVec();
        doReturn(0L).when(player).getWorldTime();
        PData data = new PData(player);
        data.getHud().getSetting().setState(true);
        CachedPData cache = new CachedPData(data);
        doReturn(cache).when(player).getPCache();
        assertFalse(new Utl.CheckEnabled(player).hud());
        assertFalse(LoopManager.PlayerClock.active(player));
        player.updateHUD();
        var clock = new LoopManager.PlayerClock();
        clock.tick(player);
        clock.tick(player);
        verify(player,never()).sendActionBar(any());
        verify(player,never()).displayBossBar(any());
        verify(player,never()).sendHUDPackets(any());
        assertTrue(data.getHud().getSetting().getState());
        Config enabled = Helper.getGson().fromJson("{\"hud\":{\"display-enabled\":true}}", Config.class);
        FileData.setConfig(enabled);
        assertTrue(LoopManager.PlayerClock.active(player));
        cache.getHud().getSetting().setState(false);
        assertFalse(LoopManager.PlayerClock.active(player));
    }

    @Test void creationShowsCoordinatesAndDirectionWithHudOff() {
        FileData.setConfig(new Config());
        assertFalse(FileData.hudDisplayEnabled());
        var draft = new SharedPlaces.Place(UUID.randomUUID(), UUID.randomUUID(),
                "Player", "", "", "PLAYER_HEAD", "world", 5095,91,-3069,true,1,-46,0);
        assertEquals("X 5095   Y 91   Z -3069 · 东南（134°）",
                PlaceBoard.coords(draft)+" · "+PlaceBoard.facing(draft.yaw()));
    }
}
