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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class VisibilityTest {
    @AfterEach
    void reset() { HologramGroup.clear(); }

    @Test
    void inventoryPrivacySurvivesReconnectAndDoesNotHidePersonalFeedback() {
        var plugin = mock(LumiViewPlugin.class);
        doCallRealMethod().when(plugin).onCommand(any(), any(), anyString(), any());
        var player = mock(Player.class);
        var id = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(id);
        var data = mock(PersistentDataContainer.class);
        when(player.getPersistentDataContainer()).thenReturn(data);
        var key = NamespacedKey.fromString("lumiview:private_inventory");
        var command = mock(Command.class);
        when(command.getName()).thenReturn("lumiview");
        for (String[] args : List.of(new String[]{"privacy"}, new String[]{"privacy", "status"},
                new String[]{"privacy", "maybe"}, new String[]{"privacy", "on", "extra"})) {
            assertTrue(plugin.onCommand(player, command, "lv", args));
        }
        assertFalse(HologramGroup.privateInventory(player));
        verifyNoInteractions(data);
        verify(player, times(2)).sendMessage(Component.text("/lv privacy [on|off|status]", NamedTextColor.GRAY));
        for (int i = 0; i < 2; i++) plugin.onCommand(player, command, "lv", new String[]{"PRIVACY", "On"});
        verify(data).set(key, PersistentDataType.BYTE, (byte) 1);
        assertTrue(HologramGroup.privateInventory(player));
        assertTrue(HologramGroup.WORKSTATIONS.visibleTo(player));
        assertTrue(HologramGroup.ANIMATIONS.visibleTo(player));
        HologramGroup.forget(player);
        assertFalse(HologramGroup.privateInventory(player));
        var reconnected = mock(Player.class);
        when(reconnected.getUniqueId()).thenReturn(id);
        when(reconnected.getPersistentDataContainer()).thenReturn(data);
        when(data.has(key, PersistentDataType.BYTE)).thenReturn(true);
        HologramGroup.restore(reconnected);
        assertTrue(HologramGroup.privateInventory(reconnected));
        HologramGroup.GLOBAL.setHidden(reconnected, true);
        plugin.onCommand(reconnected, command, "lv", new String[]{"privacy", "off"});
        verify(data).remove(key);
        assertFalse(HologramGroup.privateInventory(reconnected));
        assertFalse(HologramGroup.GLOBAL.visibleTo(reconnected));
    }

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
        assertTrue(HologramGroup.GLOBAL.visibleTo(player));
        plugin.onCommand(player, command, "lumiview", new String[]{"toggle"});
        verify(data).set(key, PersistentDataType.BYTE, (byte) 1);
        assertFalse(HologramGroup.GLOBAL.visibleTo(player));
        plugin.onQuit(quit);
        assertTrue(HologramGroup.GLOBAL.visibleTo(player));
        verify(data, never()).remove(key);

        when(data.has(key, PersistentDataType.BYTE)).thenReturn(true);
        plugin.onJoin(join);
        assertFalse(HologramGroup.GLOBAL.visibleTo(player));
        plugin.onCommand(player, command, "lumiview", new String[]{"toggle"});
        verify(data).remove(key);
        assertTrue(HologramGroup.GLOBAL.visibleTo(player));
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
        assertFalse(HologramGroup.GLOBAL.visibleTo(player));
        verify(player, times(3)).sendMessage(Component.text("LumiView holograms hidden.", NamedTextColor.GRAY));
        verify(data).set(key, PersistentDataType.BYTE, (byte) 1);

        plugin.onCommand(player, command, "lumiview", new String[]{"show"});
        plugin.onCommand(player, command, "lumiview", new String[]{"SHOW"});
        assertTrue(HologramGroup.GLOBAL.visibleTo(player));
        verify(data).remove(key);
        verifyNoMoreInteractions(data);
    }

    @Test
    void groupPreferencesSurviveTheGlobalSwitchAndReconnect() {
        var plugin = mock(LumiViewPlugin.class, CALLS_REAL_METHODS);
        var command = mock(Command.class);
        when(command.getName()).thenReturn("lumiview");
        var viewer = mock(Player.class);
        var id = UUID.randomUUID();
        when(viewer.getUniqueId()).thenReturn(id);
        var data = mock(PersistentDataContainer.class);
        when(viewer.getPersistentDataContainer()).thenReturn(data);
        var drops = NamespacedKey.fromString("lumiview:hidden_drops");
        var master = NamespacedKey.fromString("lumiview:hidden_holograms");
        plugin.onCommand(viewer, command, "lv", new String[]{"hide", "DrOpS"});
        plugin.onCommand(viewer, command, "lv", new String[]{"HIDE", "drops"});
        verify(data).set(drops, PersistentDataType.BYTE, (byte) 1);
        assertFalse(HologramGroup.DROPS.visibleTo(viewer));
        assertTrue(HologramGroup.HOVER.visibleTo(viewer));
        plugin.onCommand(viewer, command, "lv", new String[]{"hide"});
        assertFalse(HologramGroup.HOVER.visibleTo(viewer));
        plugin.onCommand(viewer, command, "lv", new String[]{"status", "hover"});
        verify(viewer).sendMessage(Component.text("LumiView hover labels enabled. Run /lv show to restore enabled groups.",
                NamedTextColor.GRAY));
        plugin.onCommand(viewer, command, "lv", new String[]{"show"});
        assertTrue(HologramGroup.HOVER.visibleTo(viewer));
        assertFalse(HologramGroup.DROPS.visibleTo(viewer));
        verify(viewer).sendMessage(Component.text("LumiView holograms shown except for drops.",
                NamedTextColor.GREEN));
        verify(data).set(master, PersistentDataType.BYTE, (byte) 1);
        verify(data).remove(master);
        verifyNoMoreInteractions(data);

        var quit = mock(PlayerQuitEvent.class);
        when(quit.getPlayer()).thenReturn(viewer);
        plugin.onQuit(quit);
        assertTrue(HologramGroup.DROPS.visibleTo(viewer));
        var reconnect = mock(Player.class);
        when(reconnect.getUniqueId()).thenReturn(id);
        when(reconnect.getPersistentDataContainer()).thenReturn(data);
        when(data.has(drops, PersistentDataType.BYTE)).thenReturn(true);
        var join = mock(PlayerJoinEvent.class);
        when(join.getPlayer()).thenReturn(reconnect);
        plugin.onJoin(join);
        assertFalse(HologramGroup.DROPS.visibleTo(reconnect));
        plugin.onCommand(reconnect, command, "lv", new String[]{"status", "drops"});
        verify(reconnect).sendMessage(Component.text("LumiView dropped item labels hidden.", NamedTextColor.GRAY));
        plugin.onCommand(reconnect, command, "lv", new String[]{"toggle", "drops"});
        verify(data).remove(drops);
        verify(reconnect).sendMessage(Component.text("LumiView dropped item labels shown.", NamedTextColor.GREEN));
    }

    @ParameterizedTest
    @ValueSource(strings = {"hover", "drops", "blocks", "workstations", "activity", "animations"})
    void explicitCategorySwitchesAreIdempotent(String group) {
        var plugin = mock(LumiViewPlugin.class, CALLS_REAL_METHODS);
        var command = mock(Command.class);
        when(command.getName()).thenReturn("lumiview");
        var player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        var data = mock(PersistentDataContainer.class);
        when(player.getPersistentDataContainer()).thenReturn(data);
        var key = NamespacedKey.fromString("lumiview:hidden_" + group);
        var other = mock(Player.class);
        when(other.getUniqueId()).thenReturn(UUID.randomUUID());
        var selected = HologramGroup.parse(group);
        for (var action : List.of("hide", "hide", "status", "show", "show", "status")) {
            plugin.onCommand(player, command, "lv", new String[]{action, group});
            for (var category : HologramGroup.values()) {
                assertTrue(category.visibleTo(other));
                if (!action.equals("status")) {
                    boolean alsoHidden = selected == HologramGroup.ACTIVITY && category == HologramGroup.ANIMATIONS;
                    assertEquals(action.equals("show") || category != selected && !alsoHidden, category.visibleTo(player));
                }
            }
        }
        verify(data).set(key, PersistentDataType.BYTE, (byte) 1);
        verify(data).remove(key);
        verifyNoMoreInteractions(data);
    }

    @Test
    void animationPreferenceSurvivesReconnectAndTogglingTheParentGroup() {
        var player = mock(Player.class);
        var data = mock(PersistentDataContainer.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getPersistentDataContainer()).thenReturn(data);
        var key = NamespacedKey.fromString("lumiview:hidden_animations");
        when(data.has(key, PersistentDataType.BYTE)).thenReturn(true);
        HologramGroup.restore(player);
        assertTrue(HologramGroup.ACTIVITY.visibleTo(player));
        assertFalse(HologramGroup.ANIMATIONS.visibleTo(player));
        HologramGroup.ACTIVITY.apply(player, "hide", "lv");
        HologramGroup.ACTIVITY.apply(player, "show", "lv");
        assertFalse(HologramGroup.ANIMATIONS.visibleTo(player));
        HologramGroup.ACTIVITY.apply(player, "hide", "lv");
        HologramGroup.ANIMATIONS.apply(player, "show", "lv");
        verify(data).remove(key);
        verify(player).sendMessage(Component.text("LumiView moving item animations enabled. Run /lv show activity to see them.",
                NamedTextColor.GRAY));
        assertFalse(HologramGroup.ANIMATIONS.visibleTo(player));
        HologramGroup.ACTIVITY.apply(player, "show", "lv");
        assertTrue(HologramGroup.ANIMATIONS.visibleTo(player));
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
        for (String[] args : List.of(new String[0], new String[]{"other"}, new String[]{"toggle", "player"},
                new String[]{"hide", "drops", "extra"}, new String[]{"no", "drops"})) {
            assertTrue(plugin.onCommand(player, command, "lv", args));
        }
        verify(player, never()).getPersistentDataContainer();
        assertTrue(HologramGroup.GLOBAL.visibleTo(player));
        assertEquals(List.of("toggle", "show", "hide", "status", "help", "present", "pin", "locate", "privacy", "measure", "play"),
                plugin.onTabComplete(player, command, "lv", new String[]{""}));
        assertEquals(List.of("show", "status"), plugin.onTabComplete(player, command, "lv", new String[]{"S"}));
        assertTrue(plugin.onTabComplete(player, command, "lv", new String[]{"z"}).isEmpty());
        assertEquals(List.of("shears", "stop"), plugin.onTabComplete(player, command, "lv", new String[]{"PLAY", "S"}));
        assertTrue(plugin.onTabComplete(player, command, "lv", new String[]{"play", "rock", ""}).isEmpty());
        assertEquals(List.of("match"), plugin.onTabComplete(player, command, "lv", new String[]{"play", "m"}));
        assertEquals(List.of("shears", "stop"), plugin.onTabComplete(player, command, "lv", new String[]{"play", "MATCH", "s"}));
        assertEquals(List.of("hover", "drops", "blocks", "workstations", "activity", "animations"),
                plugin.onTabComplete(player, command, "lv", new String[]{"hide", ""}));
        assertEquals(List.of("workstations"), plugin.onTabComplete(player, command, "lv", new String[]{"SHOW", "Wo"}));
        assertEquals(List.of("status", "stop", "shell"), plugin.onTabComplete(player, command, "lv", new String[]{"PRESENT", "S"}));
        assertEquals(List.of("status", "stop"), plugin.onTabComplete(player, command, "lv", new String[]{"PRESENT", "St"}));
        assertEquals(List.of("status"), plugin.onTabComplete(player, command, "lv", new String[]{"present", "sta"}));
        assertEquals(List.of("stop"), plugin.onTabComplete(player, command, "lv", new String[]{"present", "sto"}));
        assertTrue(plugin.onTabComplete(player, command, "lv", new String[]{"PRESENT", "64", ""}).contains("oak_log"));
        assertEquals(List.of("packed"), plugin.onTabComplete(player, command, "lv", new String[]{"present", "LIST", "pa"}));
        assertEquals(List.of("private"), plugin.onTabComplete(player, command, "lv", new String[]{"present", "pri"}));
        assertEquals(List.of("compare"), plugin.onTabComplete(player, command, "lv", new String[]{"present", "COM"}));
        assertEquals(List.of("shell"), plugin.onTabComplete(player, command, "lv", new String[]{"present", "Private", "s"}));
        assertTrue(plugin.onTabComplete(player, command, "lv", new String[]{"present", "PRIVATE", "16", ""}).contains("oak_log"));
        for (String invalid : List.of("status", "stop", "0", "-2", "1.5", "012", "1000000000")) {
            assertTrue(plugin.onTabComplete(player, command, "lv", new String[]{"present", invalid, "stone"}).isEmpty());
        }
        assertEquals(List.of("copy", "clear"), plugin.onTabComplete(player, command, "lv", new String[]{"PIN", "C"}));
        assertEquals(List.of("missing"), plugin.onTabComplete(player, command, "lv", new String[]{"LOCATE", "M"}));
        assertEquals(List.of("find"), plugin.onTabComplete(player, command, "lv", new String[]{"LOCATE", "F"}));
        assertEquals(List.of("request", "room"), plugin.onTabComplete(player, command, "lv", new String[]{"LOCATE", "R"}));
        assertEquals(List.of("packed"), plugin.onTabComplete(player, command, "lv", new String[]{"locate", "p"}));
        assertEquals(List.of("room"), plugin.onTabComplete(player, command, "lv", new String[]{"locate", "RO"}));
        assertTrue(plugin.onTabComplete(player, command, "lv", new String[]{"locate", "find", ""}).isEmpty());
        assertEquals(List.of("on", "off"), plugin.onTabComplete(player, command, "lv", new String[]{"PRIVACY", "o"}));
        assertEquals(List.of("clear", "checkpoint", "compare"), plugin.onTabComplete(player, command, "lv", new String[]{"MEASURE", "C"}));
        assertEquals(List.of("share", "stop"), plugin.onTabComplete(player, command, "lv", new String[]{"measure", "s"}));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"measure"}));
        verify(player).sendMessage(Component.text("Block measurements are disabled on this server.", NamedTextColor.GRAY));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"measure", "other"}));
        assertEquals(List.of("list", "packed", "time", "group", "lap"), plugin.onTabComplete(player, command, "lv", new String[]{"MEASURE", "view", ""}));
        assertEquals(List.of("packed"), plugin.onTabComplete(player, command, "lv", new String[]{"measure", "VIEW", "P"}));
        assertEquals(List.of("time"), plugin.onTabComplete(player, command, "lv", new String[]{"measure", "T"}));
        assertEquals(List.of("group"), plugin.onTabComplete(player, command, "lv", new String[]{"measure", "G"}));
        assertEquals(List.of("group"), plugin.onTabComplete(player, command, "lv", new String[]{"measure", "view", "gr"}));
        assertEquals(List.of("stop"), plugin.onTabComplete(player, command, "lv", new String[]{"measure", "time", "s"}));
        assertEquals(List.of("lap"), plugin.onTabComplete(player, command, "lv", new String[]{"measure", "GROUP", "L"}));
        assertEquals(List.of("lap"), plugin.onTabComplete(player, command, "lv", new String[]{"measure", "LA"}));
        assertEquals(List.of("checkpoint"), plugin.onTabComplete(player, command, "lv", new String[]{"measure", "ch"}));
        assertEquals(List.of("undo", "clear"), plugin.onTabComplete(player, command, "lv", new String[]{"measure", "checkpoint", ""}));
        assertTrue(plugin.onTabComplete(player, command, "lv", new String[]{"measure", "list", ""}).isEmpty());
        for (String[] args : List.of(new String[]{"measure", "view", "clear"}, new String[]{"measure", "list", "packed"},
                new String[]{"measure", "view", "list", "extra"})) assertTrue(plugin.onCommand(player, command, "lv", args));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"measure", "time", "view"}));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"measure", "group", "time"}));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"measure", "checkpoint", "lap"}));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"measure", "view", "checkpoint"}));
        assertEquals(List.of("move"), plugin.onTabComplete(player, command, "lv", new String[]{"measure", "mo"}));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"measure", "view", "move"}));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"measure", "move", "clear"}));
        assertEquals(List.of("right", "left", "half"), plugin.onTabComplete(player, command, "lv", new String[]{"measure", "ROTATE", ""}));
        assertEquals(List.of("z"), plugin.onTabComplete(player, command, "lv", new String[]{"measure", "mirror", "Z"}));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"measure", "rotate", "x"}));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"measure", "mirror", "left"}));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"measure", "view", "rotate"}));
        assertEquals(List.of("reverse", "request"), plugin.onTabComplete(player, command, "lv", new String[]{"measure", "re"}));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"measure", "reverse", "rotate"}));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"measure", "view", "reverse"}));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"measure", "compare", "lap"}));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"measure", "view", "compare"}));
        verify(player, times(17)).sendMessage(Component.text("/lv measure [share|view|stop|clear|list|packed|time|group|lap|checkpoint|move|rotate|mirror|reverse|compare|request]", NamedTextColor.GRAY)
                .appendNewline().append(Component.text("/lv measure view [list|packed|time|group|lap]"))
                .appendNewline().append(Component.text("/lv measure group [lap]"))
                .appendNewline().append(Component.text("/lv measure time [stop]"))
                .appendNewline().append(Component.text("/lv measure compare [stop]"))
                .appendNewline().append(Component.text("/lv measure checkpoint [undo|clear]"))
                .appendNewline().append(Component.text("/lv measure rotate [right|left|half]"))
                .appendNewline().append(Component.text("/lv measure mirror [x|z]")));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"locate"}));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"locate", "FIND", "oak", "log"}));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"locate", "REQUEST"}));
        assertEquals(List.of("list"), plugin.onTabComplete(player, command, "lv", new String[]{"locate", "l"}));
        assertEquals(List.of("1", "10", "11", "12"), plugin.onTabComplete(player, command, "lv", new String[]{"locate", "List", "1"}));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"locate", "list"}));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"locate", "LIST", "12"}));
        assertEquals(List.of("packed"), plugin.onTabComplete(player, command, "lv", new String[]{"locate", "list", "3", "p"}));
        assertTrue(plugin.onTabComplete(player, command, "lv", new String[]{"locate", "list", "0", ""}).isEmpty());
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"locate", "list", "1", "PACKED"}));
        verify(player, times(6)).sendMessage(Component.text("The shelf finder is disabled on this server.", NamedTextColor.GRAY));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"locate", "find"}));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"locate", "missing", "oak"}));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"locate", "request", "extra"}));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"locate", "room", "extra"}));
        for (String bad : List.of("-1", "0", "13", "01", "99999999999")) {
            assertTrue(plugin.onCommand(player, command, "lv", new String[]{"locate", "list", bad}));
        }
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"locate", "list", "1", "extra"}));
        verify(player, times(10)).sendMessage(Component.text("/lv locate [missing|request|room]", NamedTextColor.GRAY)
                .appendNewline().append(Component.text("/lv locate list [1-12 [packed]]"))
                .appendNewline().append(Component.text("/lv locate find <words...>"))
                .appendNewline().append(Component.text("/lv locate packed [words...]")));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"locate", "packed", "oak log"}));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"locate", "ROOM"}));
        verify(player, times(2)).sendMessage(Component.text("Carried storage checks are disabled on this server.", NamedTextColor.GRAY));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"pin", "share"}));
        verify(player).sendMessage(Component.text("Spyglass markers are disabled on this server.", NamedTextColor.GRAY));
        assertTrue(plugin.onTabComplete(player, command, "lv", new String[]{"present", "drops"}).isEmpty());
        assertTrue(plugin.onTabComplete(player, command, "lv", new String[]{"unknown", "w"}).isEmpty());
        assertTrue(plugin.onTabComplete(player, command, "lv", new String[]{"show", "drops", ""}).isEmpty());
        var console = mock(CommandSender.class);
        assertTrue(plugin.onCommand(console, command, "lv", new String[]{"hide"}));
        verify(console).sendMessage(any(Component.class));
    }
}
