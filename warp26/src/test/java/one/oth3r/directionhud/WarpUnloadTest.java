package one.oth3r.directionhud;

import bukkit.com.rylinaux.plugman.api.PlugManAPI;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WarpUnloadTest {
    private Plugin plugin() {
        var plugin = mock(Plugin.class);
        when(plugin.isEnabled()).thenReturn(true);
        when(plugin.getLogger()).thenReturn(Logger.getAnonymousLogger());
        return plugin;
    }

    @Test void actualManagerRegistrationVetoAndRemovalDoNotRetainPriorInstances() throws Exception {
        int before = PlugManAPI.getGentleUnloads().size();
        var other = plugin();
        try (var unrelated = WarpUnload.register(other, () -> true)) {
            for (int n = 0; n < 20; n++) {
                var owner = plugin();
                var idle = new AtomicBoolean();
                try (var guard = WarpUnload.register(owner, idle::get)) {
                    var hook = PlugManAPI.getGentleUnloads().get(owner);
                    assertSame(guard, hook);
                    assertThrows(IllegalStateException.class, () -> WarpUnload.register(owner, () -> true));
                    if(n == 0) assertFalse(hook.askingForGentleUnload());
                    idle.set(true);
                    assertTrue(hook.askingForGentleUnload());
                }
                assertFalse(PlugManAPI.getGentleUnloads().containsKey(owner));
                assertSame(unrelated, PlugManAPI.getGentleUnloads().get(other));
            }
        }
        assertEquals(before, PlugManAPI.getGentleUnloads().size());
    }

    @Test void onlyAuthorizedDisableOfThisPluginOrAllUsesTheGuard() throws Exception {
        var sender = mock(CommandSender.class);
        var checks = new AtomicInteger();
        try(var guard = WarpUnload.register(plugin(), () -> checks.incrementAndGet() > 2)) {
            assertFalse(guard.blockDisable(sender, "/plugman disable JiuJiuwarp"));
            when(sender.hasPermission("plugman.disable")).thenReturn(true);
            for (String s : new String[]{"plugman disable all", "plugman disable Other", "plugman reload JiuJiuwarp",
                    "plugman disable JiuJiuwarps", "/other:plm disable JiuJiuwarp", "/msg me plugman disable JiuJiuwarp"}) {
                assertFalse(guard.blockDisable(sender,s));
            }
            assertEquals(0,checks.get());
            assertTrue(guard.blockDisable(sender, "/plugmanx:plm  DISABLE jiUjiuwarp"));
            when(sender.hasPermission("plugman.disable.all")).thenReturn(true);
            assertTrue(guard.blockDisable(sender,"plugman disable all"));
            assertFalse(guard.blockDisable(sender,"plm disable JiuJiuwarp"));
            assertEquals(3,checks.get());
        }
    }
}
