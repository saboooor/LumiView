package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GuideNavigationTest extends ItemComponentFixture {
    private final LumiViewPlugin plugin = mock(LumiViewPlugin.class);
    private final Command command = mock(Command.class);
    private final YamlConfiguration config = new YamlConfiguration();
    private final Player player = mock(Player.class);
    private final List<Component> messages = new ArrayList<>();

    @BeforeEach
    void setup() {
        when(command.getName()).thenReturn("lumiview");
        when(plugin.getConfig()).thenReturn(config);
        doCallRealMethod().when(plugin).onCommand(any(), any(), anyString(), any());
        doCallRealMethod().when(plugin).onTabComplete(any(), any(), anyString(), any());
        doAnswer(call -> {
            messages.add(call.getArgument(0));
            return null;
        }).when(player).sendMessage(any(Component.class));
    }

    private Component help(String args) {
        int before = messages.size();
        assertTrue(plugin.onCommand(player, command, "lv", ("help " + args).split(" ")));
        assertEquals(before + 1, messages.size());
        return messages.getLast();
    }

    private static List<String> tips(Component part) {
        return PlainTextComponentSerializer.plainText().serialize(part).lines()
                .filter(line -> line.startsWith("• ")).toList();
    }

    private static List<String> links(Component part) {
        return part.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull)
                .filter(action -> action.action() == ClickEvent.Action.RUN_COMMAND)
                .map(action -> ((ClickEvent.Payload.Text) action.payload()).value()).toList();
    }

    @Test
    void longTopicsHaveThreeTipsPerPageInOrderAndKeepTheAlias() {
        var first = help("PLACE");
        var second = help("place 2");
        var third = help("place 3");
        var last = help("place 4");
        assertEquals(List.of("/lv help", "/lv help place 2", "/lv help place all"), links(first));
        assertEquals(List.of("/lv help", "/lv help place", "/lv help place 3", "/lv help place all"), links(second));
        assertEquals(List.of("/lv help", "/lv help place 2", "/lv help place 4", "/lv help place all"), links(third));
        assertEquals(List.of("/lv help", "/lv help place 3", "/lv help place all"), links(last));
        assertEquals(first, help("place 1"));
        assertEquals(last, help("place 999"));
        var complete = new ArrayList<String>();
        for (var part : List.of(first, second, third, last)) {
            assertTrue(tips(part).size() <= 3);
            complete.addAll(tips(part));
        }
        assertEquals(tips(help("place ALL")), complete);
        assertEquals(12, complete.size());
        verify(player, never()).getInventory();
        verify(player, never()).getPersistentDataContainer();
    }

    @Test
    void everyEnabledTopicCanBeReadInOrderWithoutRepetition() {
        for (boolean optional : List.of(false, true)) {
            config.set("book-pile-index", optional);
            config.set("read-placed-books", optional);
            config.set("read-indexed-books", optional);
            config.set("read-framed-books", optional);
            config.set("read-chiseled-books", optional);
            config.set("shelf-page-seconds", optional ? 5 : 0);
            for (String topic : List.of("shelves", "place", "edit", "inspect", "farm", "workshop", "explore")) {
                var expected = tips(help(topic + " all"));
                var collected = new ArrayList<String>();
                int pages = Math.ceilDiv(expected.size(), 3);
                for (int i = 1; i <= pages; i++) {
                    var current = help(topic + " " + i);
                    var text = PlainTextComponentSerializer.plainText().serialize(current);
                    assertEquals(i > 1, text.contains("[Prev]"));
                    assertEquals(i < pages, text.contains("[Next]"));
                    assertEquals(pages > 1, text.contains("[All]"));
                    collected.addAll(tips(current));
                }
                assertEquals(expected, collected, topic);
            }
        }
    }

    @Test
    void searchesLinkEveryMatchingPageOnceAndPreviewOnlyTheMatchingTips() {
        var plain = PlainTextComponentSerializer.plainText();
        for (boolean crops : List.of(true, false)) {
            config.set("farm-inspection", crops);
            var matches = help("find HORSE");
            var all = tips(help("farm all"));
            var expected = new ArrayList<String>();
            for (int i = 0; i < all.size(); i += 3) {
                var page = all.subList(i, Math.min(i + 3, all.size()));
                var horses = page.stream().filter(tip -> tip.contains("horse")).map(tip -> tip.substring(2)).toList();
                if (horses.isEmpty()) continue;
                String command = "/lv help farm" + (i == 0 ? "" : " " + (i / 3 + 1));
                expected.add(command);
                var button = matches.children().stream().filter(c -> ClickEvent.runCommand(command).equals(c.clickEvent()))
                        .findFirst().orElseThrow();
                assertEquals(expected.size() == 1 ? "[Farm]" : "[p" + (i / 3 + 1) + "]", plain.serialize(button));
                assertNotNull(button.hoverEvent());
                assertEquals(String.join("\n", horses), plain.serialize((Component) button.hoverEvent().value()));
                assertEquals(page, tips(help(command.substring("/lv help ".length()))));
            }
            assertTrue(expected.size() > 1);
            assertEquals(expected, links(matches).stream().filter(link -> link.startsWith("/lv help farm")).toList());
        }
        config.set("animal-inspection", false);
        assertTrue(links(help("find horse")).stream().noneMatch(link -> link.startsWith("/lv help farm")));
        verify(player, never()).getInventory();
        verify(player, never()).getEyeLocation();
    }

    @Test
    void matchingLinksAndPageCompletionsFollowTheCurrentlyEnabledTips() {
        assertTrue(links(help("find flower pot")).contains("/lv help place 3"));
        assertTrue(tips(help("place 3")).stream().anyMatch(line -> line.contains("flower pot")));
        assertTrue(links(help("find pottery sherds")).contains("/lv help place 4"));
        assertEquals(List.of("1", "2", "3", "4", "all"),
                plugin.onTabComplete(player, command, "lv", new String[]{"HELP", "Place", ""}));
        config.set("place-tools", false);
        config.set("place-discs", false);
        assertTrue(links(help("find flower pot")).contains("/lv help place 2"));
        assertTrue(links(help("find decorative lanterns")).contains("/lv help place 3"));
        config.set("place-lanterns", false);
        assertTrue(tips(help("place 3")).stream().anyMatch(line -> line.contains("pottery sherds")));
        config.set("place-artifacts", false);
        assertTrue(links(help("find four dyes")).contains("/lv help place 3"));
        config.set("place-dyes", false);
        assertTrue(links(help("find four arrows")).contains("/lv help place 3"));
        config.set("place-arrows", false);
        assertEquals(help("place 3"), help("place 2"));
        assertEquals(List.of("1", "2", "all"),
                plugin.onTabComplete(player, command, "lv", new String[]{"help", "place", ""}));
        config.set("placed-items", false);
        assertEquals(List.of("/lv help"), links(help("place")));
        assertTrue(plugin.onTabComplete(player, command, "lv", new String[]{"help", "place", ""}).isEmpty());
        verify(player, never()).getEyeLocation();
    }

    @Test
    void tabCompletionForBothHandsDoesNotReadInventoryOrAim() {
        for (String topic : List.of("held", "offhand", "hands", "here", "match", "hotbar")) {
            assertEquals(List.of("all"), plugin.onTabComplete(player, command, "lv", new String[]{"help", topic, ""}));
        }
        verify(player, never()).getInventory();
        verify(player, never()).getEyeLocation();
    }

    @Test
    void itemLookupOffersExamplesAndNeverReplaysUnknownInput() {
        assertEquals(List.of("item"), plugin.onTabComplete(player, command, "lv", new String[]{"HELP", "it"}));
        assertTrue(plugin.onTabComplete(player, command, "lv", new String[]{"help", "item", ""}).contains("clock"));
        var prompt = help("item");
        assertTrue(links(prompt).contains("/lv help item clock"));
        assertTrue(prompt.children().stream().anyMatch(line ->
                ClickEvent.suggestCommand("/lv help item ").equals(line.clickEvent())));
        for (String input : List.of("other:clock", "legacy_log", "/lv hide drops", "clock 0", "clock 9999999999")) {
            var reply = help("item " + input);
            assertEquals(links(prompt), links(reply));
            assertTrue(PlainTextComponentSerializer.plainText().serialize(reply).contains("Unknown item"));
        }
        verify(player, never()).getInventory();
        verify(player, never()).getEyeLocation();
        verify(player, never()).getPersistentDataContainer();
    }

    @Test
    void itemPagesCombineBothHandsOnceAndUseOnlyCanonicalIdsInNavigation() {
        var type = mock(Material.class);
        when(type.name()).thenReturn("CLOCK");
        when(type.isItem()).thenReturn(true);
        when(type.translationKey()).thenReturn("item.minecraft.clock");
        var sample = mock(ItemStack.class);
        when(sample.getType()).thenReturn(Material.CLOCK);
        when(sample.getAmount()).thenReturn(1);
        try (var types = mockStatic(Material.class, CALLS_REAL_METHODS);
             var stacks = mockStatic(ItemStack.class)) {
            types.when(() -> Material.getMaterial("CLOCK")).thenReturn(type);
            stacks.when(() -> ItemStack.of(type)).thenReturn(sample);
            var first = help("ItEm MINECRAFT:CloCK");
            assertEquals(List.of("/lv help", "/lv help item clock 2", "/lv help item clock all"), links(first));
            var second = help("item clock 2");
            assertTrue(links(second).contains("/lv help item clock"));
            var all = tips(help("item clock ALL"));
            assertEquals(all.subList(0, 3), tips(first));
            assertEquals(all.subList(3, 6), tips(second));
            assertEquals(all.stream().distinct().toList(), all);
            assertTrue(all.stream().anyMatch(line -> line.contains("timers on")));
            assertTrue(all.stream().anyMatch(line -> line.contains("mark its traits")));
            config.set("animal-inspection", false);
            assertTrue(tips(help("item clock all")).stream().noneMatch(line -> line.contains("mark its traits")));
        }
        verify(player, never()).getInventory();
        verify(player, never()).getEyeLocation();
        verify(player, never()).getPersistentDataContainer();
    }

    @Test
    void findCompletionUsesOnlyWordsThatMatchTheWholeQueryAndCurrentSettings() {
        assertTrue(complete("MI").contains("minecart"));
        assertEquals(List.of("duplication"), complete("allay", "du"));
        assertTrue(complete("water", "bu").contains("bucket"));
        assertTrue(complete("WaTeR_bu").contains("water_bucket"));
        assertTrue(complete("water-bu").contains("water-bucket"));
        assertTrue(complete("glow_ink_sa").contains("glow_ink_sac"));
        assertTrue(complete("inventory", "pr").contains("privacy"));
        assertTrue(complete("allay", "bu").isEmpty());
        config.set("animal-inspection", false);
        assertTrue(complete("allay", "du").isEmpty());
        config.set("block-measurements", false);
        assertFalse(complete("mi").contains("minecart"));
        config.set("animal-inspection", true);
        assertEquals(List.of("duplication"), complete("allay", "du"));
        verifyNoInteractions(player);
    }

    @Test
    void findCompletionIsBoundedAndEverySuggestionOpensAnEnabledResult() {
        for (var partial : List.of("", "b", "no-match-", "/lv", "/foo_bu", "§_ra", "item:br", "a__ra")) {
            assertTrue(complete(partial).isEmpty(), partial);
        }
        for (var partial : List.of("br", "re", "wa", "glow_in", "mineca", "ra", "cl", "st", "ho")) {
            var suggestions = complete(partial);
            assertFalse(suggestions.isEmpty(), partial);
            assertTrue(suggestions.size() <= 20);
            assertEquals(suggestions.stream().sorted().distinct().toList(), suggestions);
            for (var suggestion : suggestions) {
                assertTrue(suggestion.startsWith(partial));
                assertFalse(PlainTextComponentSerializer.plainText().serialize(PlayerGuide.find("lv", suggestion, config))
                        .contains("No matching"), suggestion);
            }
        }
        verifyNoInteractions(player);
    }

    private List<String> complete(String... words) {
        var args = new ArrayList<>(List.of("HELP", "Find"));
        args.addAll(List.of(words));
        return plugin.onTabComplete(player, command, "lv", args.toArray(String[]::new));
    }

    @Test
    void aNewHeldItemCanReplaceALongTopicBeforeTheNextClick() {
        var inventory = mock(PlayerInventory.class);
        var item = mock(ItemStack.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInMainHand()).thenReturn(item);
        when(item.getType()).thenReturn(Material.STRING);
        assertTrue(links(help("held")).contains("/lv help held 2"));
        when(item.getType()).thenReturn(Material.WATER_BUCKET);
        assertTrue(links(help("held")).contains("/lv help held 2"));
        assertTrue(tips(help("held")).stream().anyMatch(line -> line.contains("drying time")));
        assertTrue(tips(help("held 2")).stream().anyMatch(line -> line.contains("water tiles")));
        config.set("animal-inspection", false);
        var fresh = help("held 2");
        assertEquals(help("held"), fresh);
        assertTrue(tips(fresh).stream().anyMatch(line -> line.contains("water bucket")));
        assertTrue(tips(fresh).stream().anyMatch(line -> line.contains("water tiles")));
        assertFalse(tips(fresh).stream().anyMatch(line -> line.contains("two corners within 30 seconds")));
        verify(player, never()).getPersistentDataContainer();
    }

    @Test
    void invalidPageInputsReturnToTheMenuAndNeverRunAPlayerCommand() {
        for (String value : List.of("0", "-1", "4294967296", "2 more", "hide", "/other")) {
            assertEquals(PlayerGuide.menu("lv"), help("held " + value));
        }
        verify(player, never()).getInventory();
        verify(player, never()).getPersistentDataContainer();
        verify(player, never()).performCommand(anyString());
    }
}
