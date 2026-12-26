package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.UUID;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class VisibilityTest {
    @AfterEach
    void reset() { PacketHolograms.clearHidden(); }

    @Test
    void savesOnlyOptOutAndRestoresItAfterSessionCleanup() {
        var plugin = mock(LumiViewPlugin.class);
        doCallRealMethod().when(plugin).onCommand(any(), any(), anyString(), any());
        doCallRealMethod().when(plugin).onJoin(any());
        doCallRealMethod().when(plugin).onQuit(any());
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        var data = mock(PersistentDataContainer.class);
        when(player.getPersistentDataContainer()).thenReturn(data);
        var key = NamespacedKey.fromString("lumiview:hidden_holograms");
        Command command = mock(Command.class);
        when(command.getName()).thenReturn("lumiview");
        var join = mock(PlayerJoinEvent.class);
        when(join.getPlayer()).thenReturn(player);
        var quit = mock(PlayerQuitEvent.class);
        when(quit.getPlayer()).thenReturn(player);

        plugin.onJoin(join);
        assertTrue(PacketHolograms.isVisible(player));
        plugin.onCommand(player, command, "lumiview", new String[]{"toggle"});
        verify(data).set(key, PersistentDataType.BYTE, (byte) 1);
        assertFalse(PacketHolograms.isVisible(player));
        plugin.onQuit(quit);
        assertTrue(PacketHolograms.isVisible(player));
        verify(data, never()).remove(key);

        when(data.has(key, PersistentDataType.BYTE)).thenReturn(true);
        plugin.onJoin(join);
        assertFalse(PacketHolograms.isVisible(player));
        plugin.onCommand(player, command, "lumiview", new String[]{"toggle"});
        verify(data).remove(key);
        assertTrue(PacketHolograms.isVisible(player));
    }
}
