package com.artillexstudios.jiujiuwarps.user;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;
import java.util.UUID;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class UsersTest {
    @AfterEach void clean() { Users.clear(); }
    @Test void delayedReadCannotResurrectQuitSessionEvenIfOnlineFlagIsStillTrue() {
        Player player=mock(Player.class); when(player.getUniqueId()).thenReturn(UUID.randomUUID()); when(player.isOnline()).thenReturn(true);
        try(MockedConstruction<WarpUser> construction=mockConstruction(WarpUser.class,(user,context)->{
            when(user.getPlayer()).thenReturn((Player)context.arguments().getFirst()); when(user.isActive()).thenReturn(true);
        })) {
            WarpUser user=Users.join(player); assertSame(user,Users.get(player));
            Users.remove(player);
            assertNull(Users.find(player));
            assertThrows(IllegalStateException.class,()->Users.get(player));
            assertTrue(Users.getPlayers().isEmpty()); assertEquals(1,construction.constructed().size()); verify(user).dispose();
        }
    }
    @Test void oldQuitCannotRemoveReconnectedSession() {
        UUID uuid=UUID.randomUUID(); Player old=mock(Player.class),current=mock(Player.class);
        for(Player player:new Player[]{old,current}) { when(player.getUniqueId()).thenReturn(uuid); when(player.isOnline()).thenReturn(true); }
        try(var construction=mockConstruction(WarpUser.class,(user,context)->{when(user.getPlayer()).thenReturn((Player)context.arguments().getFirst());when(user.isActive()).thenReturn(true);})) {
            Users.join(old); WarpUser next=Users.join(current); Users.remove(old);
            assertSame(next,Users.find(current)); assertEquals(1,Users.getPlayers().size());
        }
    }
    @Test void neverCreatesOfflineSession() {
        Player player=mock(Player.class); when(player.getUniqueId()).thenReturn(UUID.randomUUID()); when(player.isOnline()).thenReturn(false);
        assertThrows(IllegalStateException.class,()->Users.join(player)); assertTrue(Users.getPlayers().isEmpty());
    }
}
