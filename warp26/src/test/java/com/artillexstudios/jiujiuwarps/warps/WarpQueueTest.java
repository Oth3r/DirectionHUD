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
        assertFalse(WarpQueue.finish(id,old));
        assertTrue(WarpQueue.current(id,current));
        assertTrue(WarpQueue.finish(id,current));
        assertNotNull(WarpQueue.begin(second));
    }
    @Test void confirmationCannotCrossDestinationsOrLogout(){
        Player player=mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        WarpQueue.confirm(player,8,10000);
        assertFalse(WarpQueue.confirmed(player,9));
        assertTrue(WarpQueue.confirmed(player,8));
        WarpQueue.clearConfirmation(player);
        assertFalse(WarpQueue.confirmed(player,8));
    }
}
