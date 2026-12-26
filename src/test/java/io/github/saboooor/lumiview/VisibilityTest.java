package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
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

    @Test
    void explicitChoicesAreIdempotentAndStatusDoesNotWritePlayerData() {
        var plugin = mock(LumiViewPlugin.class);
        doCallRealMethod().when(plugin).onCommand(any(), any(), anyString(), any());
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        var data = mock(PersistentDataContainer.class);
        when(player.getPersistentDataContainer()).thenReturn(data);
        var key = NamespacedKey.fromString("lumiview:hidden_holograms");
        Command command = mock(Command.class);
        when(command.getName()).thenReturn("lumiview");

        plugin.onCommand(player, command, "lumiview", new String[]{"status"});
        verify(player).sendMessage(Component.text("LumiView holograms shown.", NamedTextColor.GREEN));
        verifyNoInteractions(data);
        plugin.onCommand(player, command, "lumiview", new String[]{"HIDE"});
        plugin.onCommand(player, command, "lumiview", new String[]{"hide"});
        plugin.onCommand(player, command, "lumiview", new String[]{"StAtUs"});
        assertFalse(PacketHolograms.isVisible(player));
        verify(player, times(3)).sendMessage(Component.text("LumiView holograms hidden.", NamedTextColor.GRAY));
        verify(data).set(key, PersistentDataType.BYTE, (byte) 1);

        plugin.onCommand(player, command, "lumiview", new String[]{"show"});
        plugin.onCommand(player, command, "lumiview", new String[]{"SHOW"});
        assertTrue(PacketHolograms.isVisible(player));
        verify(data).remove(key);
        verifyNoMoreInteractions(data);
    }

    @Test
    void rejectsExtraArgumentsAndFiltersCompletionsByPrefix() {
        var plugin = mock(LumiViewPlugin.class);
        doCallRealMethod().when(plugin).onCommand(any(), any(), anyString(), any());
        doCallRealMethod().when(plugin).onTabComplete(any(), any(), anyString(), any());
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        Command command = mock(Command.class);
        when(command.getName()).thenReturn("lumiview");
        for (String[] args : List.of(new String[0], new String[]{"other"}, new String[]{"toggle", "player"})) {
            assertTrue(plugin.onCommand(player, command, "lv", args));
        }
        verify(player, never()).getPersistentDataContainer();
        assertTrue(PacketHolograms.isVisible(player));
        assertEquals(List.of("toggle", "show", "hide", "status"),
                plugin.onTabComplete(player, command, "lv", new String[]{""}));
        assertEquals(List.of("show", "status"), plugin.onTabComplete(player, command, "lv", new String[]{"S"}));
        assertTrue(plugin.onTabComplete(player, command, "lv", new String[]{"z"}).isEmpty());
        assertTrue(plugin.onTabComplete(player, command, "lv", new String[]{"hide", ""}).isEmpty());
        var console = mock(CommandSender.class);
        assertTrue(plugin.onCommand(console, command, "lv", new String[]{"hide"}));
        verify(console).sendMessage(any(Component.class));
    }
}
