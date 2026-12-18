package com.artillexstudios.jiujiuwarps.warps;

import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class WarpQueueTest {
    @AfterEach void reset(){WarpQueue.stop();}
    @Test void staleTeleportCannotReleaseNewSession(){
        UUID id=UUID.randomUUID();
        Player first=mock(Player.class),second=mock(Player.class);
        when(first.getUniqueId()).thenReturn(id);
        when(second.getUniqueId()).thenReturn(id);
        Object old=WarpQueue.begin(first);
        assertNotNull(old);
        assertNull(WarpQueue.begin(first));
        WarpQueue.finish(first);
        Object current=WarpQueue.begin(second);
        assertNotNull(current);
        WarpQueue.finish(first);
        assertFalse(WarpQueue.finish(id,old));
        assertTrue(WarpQueue.current(id,current));
        assertTrue(WarpQueue.finish(id,current));
        assertNotNull(WarpQueue.begin(second));
    }
    @Test void replacingCountdownRejectsStaleTimerAndCancelsAccumulatedMovement(){
        var player=mock(Player.class);
        UUID id=UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(id);
        var location=mock(org.bukkit.Location.class);
        var nearby=mock(org.bukkit.Location.class);
        var far=mock(org.bukkit.Location.class);
        when(location.distanceSquared(nearby)).thenReturn(.002);
        when(location.distanceSquared(far)).thenReturn(.008);
        when(player.getLocation()).thenReturn(location);
        var first=new WarpQueue.Countdown(player,mock(Warp.class));
        var last=new WarpQueue.Countdown(player,mock(Warp.class));
        Runnable old=mock(Runnable.class),current=mock(Runnable.class);
        first.cancel=old;last.cancel=current;
        WarpQueue.replace(id,first);
        WarpQueue.replace(id,last);
        verify(old).run();
        assertFalse(WarpQueue.retire(id,first));
        assertFalse(WarpQueue.moved(player,nearby));
        assertTrue(WarpQueue.moved(player,far));
        assertFalse(WarpQueue.moved(player,far));
        verify(current).run();
    }
    @Test void confirmationIsClaimedAtStartOfCountdown(){
        Player player=mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        var warp=mock(Warp.class);
        var here=new org.bukkit.Location(null,1,80,1);
        when(warp.getId()).thenReturn(7);
        when(warp.getLocation()).thenReturn(here);
        WarpQueue.confirm(player,7,here,10000);
        var first=new WarpQueue.Countdown(player,warp);
        assertEquals(here,first.accepted);
        assertNull(new WarpQueue.Countdown(player,warp).accepted);
    }
    @Test void confirmationCannotCrossDestinationsOrLogout(){
        Player player=mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        var here=new org.bukkit.Location(null,1,80,1);
        WarpQueue.confirm(player,8,here,10000);
        assertFalse(WarpQueue.confirmed(player,9,here));
        assertTrue(WarpQueue.confirmed(player,8,here));
        assertFalse(WarpQueue.confirmed(player,8,here));
        WarpQueue.confirm(player,8,here,10000);
        assertFalse(WarpQueue.confirmed(player,8,here.clone().add(1,0,0)));
        WarpQueue.confirm(player,8,here,10000);
        WarpQueue.clearConfirmation(player);
        assertFalse(WarpQueue.confirmed(player,8,here));
    }
}
