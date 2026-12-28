package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.Command;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PlayerGuideTest {
    private final YamlConfiguration config = new YamlConfiguration();
    private final Player player = mock(Player.class);

    @BeforeEach
    void setup() { when(player.getUniqueId()).thenReturn(UUID.randomUUID()); }

    @AfterEach
    void reset() { HologramGroup.clear(); }

    private String page(String topic) {
        return PlainTextComponentSerializer.plainText().serialize(PlayerGuide.page("lv", topic, config, player));
    }

    @Test
    void everyButtonUsesThePlayersAliasAndEveryPageHasAWayBack() {
        Component menu = PlayerGuide.menu("lv");
        var links = menu.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList();
        assertEquals(PlayerGuide.TOPICS.stream().map(name -> ClickEvent.runCommand("/lv help " + name)).toList(), links);
        for (String topic : PlayerGuide.TOPICS) {
            var detail = PlayerGuide.page("lv", topic, config, player);
            assertTrue(detail.children().stream().anyMatch(line -> ClickEvent.runCommand("/lv help").equals(line.clickEvent())));
            assertTrue(page(topic).contains("• "));
        }
        assertEquals(menu, PlayerGuide.page("lv", "not-a-page", config, player));
    }

    @Test
    void showsIndependentSavedChoicesDuringGlobalHideAndUsesExplicitActions() {
        HologramGroup.DROPS.setHidden(player, true);
        HologramGroup.GLOBAL.setHidden(player, true);
        var settings = PlayerGuide.page("lv", "SeTTings", config, player);
        var links = settings.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList();
        assertEquals(List.of("help", "help settings", "show", "hide hover", "show drops", "hide blocks",
                "hide workstations", "hide activity").stream().map(s -> ClickEvent.runCommand("/lv " + s)).toList(), links);
        assertTrue(page("settings").contains("Group choices stay saved"));
        assertTrue(page("settings").contains("drops  Off [Show]"));
        assertTrue(page("settings").contains("hover  On [Hide]"));
        verify(player, never()).getPersistentDataContainer();
    }

    @Test
    void refreshIsPersonalAndReflectsChanges() {
        Player other = mock(Player.class);
        when(other.getUniqueId()).thenReturn(UUID.randomUUID());
        HologramGroup.ACTIVITY.setHidden(other, true);
        assertTrue(page("settings").contains("activity  On [Hide]"));
        HologramGroup.ACTIVITY.setHidden(player, true);
        assertTrue(page("settings").contains("activity  Off [Show]"));
        assertFalse(page("settings").contains("Group choices stay saved"));
    }

    @Test
    void listsOnlyAvailableGesturesAndHonorsDefaultOffOptions() {
        assertFalse(page("edit").contains("signed book"));
        assertFalse(page("shelves").contains("next page"));
        assertFalse(page("shelves").contains("signed book"));
        config.set("read-placed-books", true);
        config.set("shelf-page-seconds", 2);
        config.set("place-tools", false);
        config.set("shelf-finder", false);
        assertTrue(page("edit").contains("signed book"));
        assertTrue(page("shelves").contains("next page"));
        config.set("read-chiseled-books", true);
        config.set("shelves", false);
        assertTrue(page("shelves").contains("signed book"));
        assertFalse(page("shelves").contains("open storage"));
        config.set("shelves", true);
        assertFalse(page("shelves").contains("compass"));
        assertTrue(page("explore").contains("string"));
        config.set("block-measurements", false);
        assertFalse(page("explore").contains("string"));
        assertTrue(page("farm").contains("bone meal"));
        config.set("farm-inspection", false);
        assertFalse(page("farm").contains("bone meal"));
        assertFalse(page("farm").contains("farmland"));
        assertTrue(page("inspect").contains("emerald"));
        config.set("trader-inspection", false);
        assertFalse(page("inspect").contains("emerald"));
        assertTrue(page("farm").contains("animal"));
        assertTrue(page("workshop").contains("clock"));
        assertTrue(page("workshop").contains("anvil"));
        assertTrue(page("inspect").contains("/lv present"));
        config.set("item-presentations", false);
        assertFalse(page("inspect").contains("present"));
        assertFalse(page("place").contains("tool"));
        config.set("world-displays", false);
        assertTrue(page("inspect").contains("armor stands"));
        assertTrue(page("farm").contains("disabled"));
        assertTrue(page("workshop").contains("disabled"));
        assertTrue(page("explore").contains("disabled"));
        config.set("placed-items", false);
        assertTrue(page("place").contains("disabled"));
        assertTrue(page("edit").contains("disabled"));
    }

    @Test
    void menuAndCaseInsensitiveHelpNeverWriteVisibilitySettings() {
        var plugin = mock(LumiViewPlugin.class);
        when(plugin.getConfig()).thenReturn(config);
        doCallRealMethod().when(plugin).onCommand(any(), any(), anyString(), any());
        doCallRealMethod().when(plugin).onTabComplete(any(), any(), anyString(), any());
        var command = mock(Command.class);
        when(command.getName()).thenReturn("lumiview");
        for (String[] args : List.of(new String[0], new String[]{"HELP"}, new String[]{"help", "show", "drops"})) {
            assertTrue(plugin.onCommand(player, command, "lv", args));
        }
        verify(player, times(3)).sendMessage(PlayerGuide.menu("lv"));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"hElP", "pLaCe"}));
        verify(player).sendMessage(PlayerGuide.page("lv", "place", config, player));
        assertEquals(List.of("edit", "explore"), plugin.onTabComplete(player, command, "lv", new String[]{"HELP", "E"}));
        assertTrue(plugin.onTabComplete(player, command, "lv", new String[]{"help", "drops"}).isEmpty());
        verify(player, never()).getPersistentDataContainer();
    }
}
