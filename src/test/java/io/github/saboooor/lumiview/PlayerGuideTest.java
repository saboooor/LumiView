package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.Command;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class PlayerGuideTest {
    private final YamlConfiguration config = new YamlConfiguration();

    private String page(String topic) {
        return PlainTextComponentSerializer.plainText().serialize(PlayerGuide.page("lv", topic, config));
    }

    @Test
    void everyButtonUsesThePlayersAliasAndEveryPageHasAWayBack() {
        Component menu = PlayerGuide.menu("lv");
        var links = menu.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList();
        assertEquals(PlayerGuide.TOPICS.stream().map(name -> ClickEvent.runCommand("/lv help " + name)).toList(), links);
        for (String topic : PlayerGuide.TOPICS) {
            var detail = PlayerGuide.page("lv", topic, config);
            assertTrue(detail.children().stream().anyMatch(line -> ClickEvent.runCommand("/lv help").equals(line.clickEvent())));
            assertTrue(page(topic).contains("• "));
        }
        assertEquals(menu, PlayerGuide.page("lv", "not-a-page", config));
    }

    @Test
    void listsOnlyAvailableGesturesAndHonorsDefaultOffOptions() {
        assertFalse(page("edit").contains("signed book"));
        assertFalse(page("shelves").contains("next page"));
        config.set("read-placed-books", true);
        config.set("shelf-page-seconds", 2);
        config.set("place-tools", false);
        config.set("shelf-finder", false);
        assertTrue(page("edit").contains("signed book"));
        assertTrue(page("shelves").contains("next page"));
        assertFalse(page("shelves").contains("compass"));
        assertFalse(page("place").contains("tool"));
        config.set("world-displays", false);
        assertTrue(page("inspect").contains("armor stands"));
        assertFalse(page("inspect").contains("clock"));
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
        Player player = mock(Player.class);
        for (String[] args : List.of(new String[0], new String[]{"HELP"}, new String[]{"help", "show", "drops"})) {
            assertTrue(plugin.onCommand(player, command, "lv", args));
        }
        verify(player, times(3)).sendMessage(PlayerGuide.menu("lv"));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"hElP", "pLaCe"}));
        verify(player).sendMessage(PlayerGuide.page("lv", "place", config));
        assertEquals(List.of("edit", "explore"), plugin.onTabComplete(player, command, "lv", new String[]{"HELP", "E"}));
        assertTrue(plugin.onTabComplete(player, command, "lv", new String[]{"help", "drops"}).isEmpty());
        verify(player, never()).getPersistentDataContainer();
    }
}
