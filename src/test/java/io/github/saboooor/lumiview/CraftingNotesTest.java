package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.destroystokyo.paper.ClientOption;
import io.papermc.paper.datacomponent.item.WritableBookContent;
import io.papermc.paper.text.Filtered;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.SmithingInventory;
import org.bukkit.inventory.StonecutterInventory;
import org.bukkit.inventory.view.AnvilView;
import org.bukkit.inventory.view.StonecutterView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

class CraftingNotesTest extends ItemComponentFixture {
    private final ActivityLabels labels = mock(ActivityLabels.class);
    private final CraftingNotes notes = new CraftingNotes(labels, false, true);
    private final Player player = mock(Player.class);
    private final World world = mock(World.class);
    private final Block table = mock(Block.class);
    private final PlayerInventory carried = mock(PlayerInventory.class);
    private final ItemStack book = mock(ItemStack.class);
    private final ItemStack planks = item("oak_planks");
    private final ItemStack stick = item("stick");
    private final ItemStack result = item("oak_fence");
    private final ItemStack[] grid = {null, null, null, planks, stick, planks, planks, stick, planks};
    private final InventoryView view = mock(InventoryView.class);
    private final CraftingInventory inventory = mock(CraftingInventory.class);

    private static ItemStack item(String id) {
        var type = mock(Material.class);
        when(type.name()).thenReturn(id.toUpperCase(Locale.ROOT));
        when(type.translationKey()).thenReturn("item.minecraft." + id);
        var stack = mock(ItemStack.class);
        when(stack.getType()).thenReturn(type);
        return stack;
    }

    @BeforeEach
    void setup() {
        when(view.getPlayer()).thenReturn(player);
        when(view.getTopInventory()).thenReturn(inventory);
        when(inventory.getSize()).thenReturn(10);
        when(inventory.getLocation()).thenReturn(new Location(world, 2, 70, 4));
        when(inventory.getMatrix()).thenReturn(grid);
        when(inventory.getResult()).thenReturn(result);
        when(player.getInventory()).thenReturn(carried);
        when(carried.getItemInOffHand()).thenReturn(book);
        when(book.getType()).thenReturn(Material.WRITABLE_BOOK);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getWorld()).thenReturn(world);
        when(player.getEyeLocation()).thenReturn(new Location(world, 2, 71, 3));
        when(player.isOnline()).thenReturn(true);
        when(player.isChunkSent(0L)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.getBlockAt(any(Location.class))).thenReturn(table);
        when(table.getType()).thenReturn(Material.CRAFTING_TABLE);
        when(result.getAmount()).thenReturn(3);
        when(planks.getAmount()).thenReturn(64);
    }

    @AfterEach
    void clear() { HologramGroup.clear(); }

    private void close() {
        notes.onClose(new InventoryCloseEvent(view, InventoryCloseEvent.Reason.PLAYER));
    }

    @Test
    void privatelyShowsTheExactGridButCopiesOnlyBaseMaterialsForOneBatch() {
        close();
        var capture = ArgumentCaptor.forClass(Component.class);
        verify(player).sendMessage(capture.capture());
        var note = capture.getValue();
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("Private recipe · 3 × item.minecraft.oak_fence [Grid] [Copy list]", plain.serialize(note));
        var layout = note.children().stream().filter(c -> plain.serialize(c).equals("[Grid]")).findFirst().orElseThrow();
        assertEquals("- - -\n1 2 1\n1 2 1\n1 · 4 × item.minecraft.oak_planks\n2 · 2 × item.minecraft.stick",
                plain.serialize((Component) layout.hoverEvent().value()));
        assertEquals(ClickEvent.copyToClipboard("?4x =oak_planks\n?2x =stick"), note.children().getLast().clickEvent());
        verify(inventory, never()).getRecipe();
        verify(inventory, never()).setMatrix(any());
        verify(book, never()).getItemMeta();
        verify(book, never()).setItemMeta(any());
        verify(planks, never()).getAmount();
        verify(result, never()).effectiveName();
        verify(carried, never()).getStorageContents();
    }

    @ParameterizedTest
    @EnumSource(value = InventoryCloseEvent.Reason.class, names = "PLAYER", mode = EnumSource.Mode.EXCLUDE)
    void forcedClosesAreIgnored(InventoryCloseEvent.Reason reason) {
        notes.onClose(new InventoryCloseEvent(view, reason));
        verify(inventory, never()).getMatrix();
        verify(player, never()).sendMessage(any(Component.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"personal", "virtual", "removed", "offhand", "hidden-book", "activity", "dead", "offline",
            "spectator", "remote", "unloaded", "unsent", "empty", "hidden-result"})
    void checksTheGestureAndThePhysicalTableBeforeInspectingInputs(String reason) {
        switch (reason) {
            case "personal" -> when(inventory.getSize()).thenReturn(5);
            case "virtual" -> when(inventory.getLocation()).thenReturn(null);
            case "removed" -> when(table.getType()).thenReturn(Material.AIR);
            case "offhand" -> when(book.getType()).thenReturn(Material.BOOK);
            case "hidden-book" -> components.when(() -> ItemComponents.hidesName(book)).thenReturn(true);
            case "activity" -> HologramGroup.ACTIVITY.setHidden(player, true);
            case "dead" -> when(player.isDead()).thenReturn(true);
            case "offline" -> when(player.isOnline()).thenReturn(false);
            case "spectator" -> when(player.getGameMode()).thenReturn(GameMode.SPECTATOR);
            case "remote" -> when(player.getEyeLocation()).thenReturn(new Location(world, 1, 70, 50));
            case "unloaded" -> when(world.isChunkLoaded(0, 0)).thenReturn(false);
            case "unsent" -> when(player.isChunkSent(0L)).thenReturn(false);
            case "empty" -> when(inventory.getResult()).thenReturn(null);
            case "hidden-result" -> components.when(() -> ItemComponents.hidesName(result)).thenReturn(true);
        }
        close();
        verify(player, never()).sendMessage(any(Component.class));
        verify(inventory, never()).getMatrix();
        if (reason.equals("unloaded") || reason.equals("unsent")) verify(world, never()).getBlockAt(any(Location.class));
    }

    @Test
    void theFilteredFirstPageCanOrderWholeBatchesAlongsideTheMeasurement() {
        var draft = mock(WritableBookContent.class);
        components.when(() -> ItemComponents.draft(book)).thenReturn(draft);
        when(draft.pages()).thenReturn(List.of(Filtered.of("?81x oak_fence", "?9x fence\n?17x minecraft:oak_fence\n?32x oak fence")));
        when(player.getClientOption(ClientOption.TEXT_FILTERING_ENABLED)).thenReturn(true);
        when(result.getType().isBlock()).thenReturn(true);
        when(labels.lastSize(player)).thenReturn(new BlockMeasurements.Size(3, 1, 2));
        close();
        var capture = ArgumentCaptor.forClass(Component.class);
        verify(player).sendMessage(capture.capture());
        var note = capture.getValue();
        assertTrue(PlainTextComponentSerializer.plainText().serialize(note)
                .endsWith("[Copy list] [Order 17 · 1 spare] [Fill 6]"));
        var buttons = note.children().stream().filter(c -> c.clickEvent() != null).toList();
        assertEquals(ClickEvent.copyToClipboard("?24x =oak_planks\n?12x =stick"), buttons.get(1).clickEvent());
        assertEquals(ClickEvent.copyToClipboard("?8x =oak_planks\n?4x =stick"), buttons.get(2).clickEvent());
        assertFalse(note.toString().contains("81x"));
        verify(carried, never()).getStorageContents();
        verify(book, never()).setAmount(anyInt());
    }

    @Test
    void ordersAlsoWorkForNonBlockOutputsWithPlainFullIds() {
        var draft = mock(WritableBookContent.class);
        components.when(() -> ItemComponents.draft(book)).thenReturn(draft);
        when(draft.pages()).thenReturn(List.of(Filtered.of("?12x STICK", null)));
        when(inventory.getMatrix()).thenReturn(new ItemStack[]{planks, null, null, planks, null, null, null, null, null});
        when(stick.getAmount()).thenReturn(4);
        when(inventory.getResult()).thenReturn(stick);
        close();
        var capture = ArgumentCaptor.forClass(Component.class);
        verify(player).sendMessage(capture.capture());
        var note = capture.getValue();
        assertTrue(PlainTextComponentSerializer.plainText().serialize(note).endsWith("[Copy list] [Order 12]"));
        assertEquals(ClickEvent.copyToClipboard("?6x =oak_planks"), note.children().getLast().clickEvent());
        verifyNoInteractions(labels);
    }

    @ParameterizedTest
    @ValueSource(strings = {"?12x oak", "?oak_fence", "?12x oaK_fence", "?999999999x =oak_fence", "?8x stick\n+page"})
    void unrelatedOrUncopyableGoalsAndLaterPagesDoNotChangeTheNote(String page) {
        var draft = mock(WritableBookContent.class);
        components.when(() -> ItemComponents.draft(book)).thenReturn(draft);
        when(draft.pages()).thenReturn(List.of(Filtered.of(page, null), Filtered.of("?10x =oak_fence", null)));
        close();
        var capture = ArgumentCaptor.forClass(Component.class);
        verify(player).sendMessage(capture.capture());
        assertTrue(PlainTextComponentSerializer.plainText().serialize(capture.getValue()).endsWith("[Grid] [Copy list]"));
        assertFalse(capture.getValue().toString().contains(page));
    }

    @Test
    void measurementScalesTheGridToWholeBatchesAndReportsExcess() {
        when(result.getType().isBlock()).thenReturn(true);
        when(labels.lastSize(player)).thenReturn(new BlockMeasurements.Size(5, 1, 5));
        close();
        var capture = ArgumentCaptor.forClass(Component.class);
        verify(player).sendMessage(capture.capture());
        var text = capture.getValue();
        var plain = PlainTextComponentSerializer.plainText();
        assertTrue(plain.serialize(text).endsWith("[Copy list] [Fill 25 · 2 spare] [Border 16 · 2 spare]"));
        var buttons = text.children().stream().filter(c -> c.clickEvent() != null).toList();
        assertEquals(ClickEvent.copyToClipboard("?4x =oak_planks\n?2x =stick"), buttons.get(0).clickEvent());
        assertEquals(ClickEvent.copyToClipboard("?36x =oak_planks\n?18x =stick"), buttons.get(1).clickEvent());
        assertEquals(ClickEvent.copyToClipboard("?24x =oak_planks\n?12x =stick"), buttons.get(2).clickEvent());
    }

    @Test
    void aBoxHasAShellAndFrameAndLinesHaveOnlyFillWhileOversizeListsStayOutOfChat() {
        when(result.getType().isBlock()).thenReturn(true);
        when(labels.lastSize(player)).thenReturn(new BlockMeasurements.Size(3, 3, 3),
                new BlockMeasurements.Size(1, 1, 9), new BlockMeasurements.Size(1, 1, 900_000_000),
                new BlockMeasurements.Size(Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE));
        for (int i = 0; i < 4; i++) close();
        var capture = ArgumentCaptor.forClass(Component.class);
        verify(player, times(4)).sendMessage(capture.capture());
        var texts = capture.getAllValues().stream().map(PlainTextComponentSerializer.plainText()::serialize).toList();
        assertTrue(texts.get(0).endsWith("[Fill 27] [Shell 26 · 1 spare] [Frame 20 · 1 spare]"));
        assertEquals(ClickEvent.copyToClipboard("?28x =oak_planks\n?14x =stick"),
                capture.getAllValues().getFirst().children().getLast().clickEvent());
        assertTrue(texts.get(1).endsWith("[Fill 9]"));
        assertTrue(texts.get(2).endsWith("[Copy list]"));
        assertTrue(texts.get(3).endsWith("[Copy list]"));
    }

    @Test
    void theSelectedCutScalesToTheStackAndCopiesOnlyItsSourceMaterial() {
        var menu = mock(StonecutterView.class);
        var cutter = mock(StonecutterInventory.class);
        var source = item("stone");
        var slabs = item("stone_slab");
        when(menu.getPlayer()).thenReturn(player);
        when(menu.getTopInventory()).thenReturn(cutter);
        when(menu.getSelectedRecipeIndex()).thenReturn(0);
        when(cutter.getLocation()).thenReturn(new Location(world, 2, 70, 4));
        when(table.getType()).thenReturn(Material.STONECUTTER);
        when(source.getAmount()).thenReturn(12);
        when(slabs.getAmount()).thenReturn(2);
        when(slabs.getType().isBlock()).thenReturn(true);
        when(labels.lastSize(player)).thenReturn(null, new BlockMeasurements.Size(5, 1, 5));
        when(cutter.getInputItem()).thenReturn(source);
        when(cutter.getResult()).thenReturn(slabs);
        notes.onClose(new InventoryCloseEvent(menu, InventoryCloseEvent.Reason.PLAYER));
        var capture = ArgumentCaptor.forClass(Component.class);
        verify(player).sendMessage(capture.capture());
        var text = capture.getValue();
        assertEquals("Private cut · 12 × item.minecraft.stone → 24 × item.minecraft.stone_slab [Copy list]",
                PlainTextComponentSerializer.plainText().serialize(text));
        assertEquals(ClickEvent.copyToClipboard("?12x =stone"), text.children().getLast().clickEvent());
        notes.onClose(new InventoryCloseEvent(menu, InventoryCloseEvent.Reason.PLAYER));
        verify(player, times(2)).sendMessage(capture.capture());
        var buttons = capture.getValue().children().stream().filter(c -> c.clickEvent() != null).toList();
        assertEquals(ClickEvent.copyToClipboard("?13x =stone"), buttons.get(1).clickEvent());
        assertEquals(ClickEvent.copyToClipboard("?8x =stone"), buttons.get(2).clickEvent());
        var draft = mock(WritableBookContent.class);
        components.when(() -> ItemComponents.draft(book)).thenReturn(draft);
        when(draft.pages()).thenReturn(List.of(Filtered.of("?25x =stone_slab", null)));
        notes.onClose(new InventoryCloseEvent(menu, InventoryCloseEvent.Reason.PLAYER));
        verify(player, times(3)).sendMessage(capture.capture());
        var updated = capture.getValue();
        assertTrue(PlainTextComponentSerializer.plainText().serialize(updated).contains("[Order 25 · 1 spare]"));
        assertEquals(ClickEvent.copyToClipboard("?13x =stone"), updated.children().stream()
                .filter(c -> c.clickEvent() != null).toList().get(1).clickEvent());
        verify(menu, never()).getRecipes();
        verify(cutter, never()).setInputItem(any());
        verify(source, never()).setAmount(anyInt());
    }

    @ParameterizedTest
    @ValueSource(strings = {"empty", "unselected", "wrong-block", "hidden-input", "hidden-result", "no-input", "no-book"})
    void onlyVisibleSelectedCutsAtARealStonecutterAreNoted(String reason) {
        var menu = mock(StonecutterView.class);
        var cutter = mock(StonecutterInventory.class);
        when(menu.getPlayer()).thenReturn(player);
        when(menu.getTopInventory()).thenReturn(cutter);
        when(cutter.getLocation()).thenReturn(new Location(world, 2, 70, 4));
        when(table.getType()).thenReturn(Material.STONECUTTER);
        when(cutter.getInputItem()).thenReturn(planks);
        when(cutter.getResult()).thenReturn(result);
        switch (reason) {
            case "empty" -> when(cutter.getResult()).thenReturn(null);
            case "unselected" -> when(menu.getSelectedRecipeIndex()).thenReturn(-1);
            case "wrong-block" -> when(table.getType()).thenReturn(Material.CRAFTING_TABLE);
            case "hidden-input" -> components.when(() -> ItemComponents.hidesName(planks)).thenReturn(true);
            case "hidden-result" -> components.when(() -> ItemComponents.hidesName(result)).thenReturn(true);
            case "no-input" -> when(cutter.getInputItem()).thenReturn(null);
            case "no-book" -> when(book.getType()).thenReturn(Material.BOOK);
        }
        notes.onClose(new InventoryCloseEvent(menu, InventoryCloseEvent.Reason.PLAYER));
        verify(player, never()).sendMessage(any(Component.class));
    }

    @Test
    void quotesOnlyTheIngotCountUsedAndShowsTheLevelShortageAndNextPenalty() {
        var menu = anvil(Material.CHIPPED_ANVIL);
        var top = menu.getTopInventory();
        var gear = top.getFirstItem();
        var material = top.getSecondItem();
        var output = top.getResult();
        components.when(() -> ItemComponents.priorWork(output)).thenReturn(7);
        when(player.getLevel()).thenReturn(2);
        notes.onClose(new InventoryCloseEvent(menu, InventoryCloseEvent.Reason.PLAYER));
        var capture = ArgumentCaptor.forClass(Component.class);
        verify(player).sendMessage(capture.capture());
        var note = capture.getValue();
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("Private anvil · 5 levels · Need 3 more [Inputs] [Copy list]\n1 × item.minecraft.iron_pickaxe"
                + " · Prior work +7", plain.serialize(note));
        var inputs = note.children().stream().filter(c -> plain.serialize(c).equals("[Inputs]")).findFirst().orElseThrow();
        assertEquals("Left · 1 × item.minecraft.iron_pickaxe\nRight · 2 × item.minecraft.iron_ingot",
                plain.serialize((Component) inputs.hoverEvent().value()));
        var copy = note.children().stream().filter(c -> c.clickEvent() != null).findFirst().orElseThrow();
        assertEquals(ClickEvent.copyToClipboard("?1x =iron_pickaxe\n?2x =iron_ingot"), copy.clickEvent());
        verify(menu, never()).getRenameText();
        verify(menu, never()).setRepairCost(anyInt());
        verify(gear, never()).effectiveName();
        verify(output, never()).getItemMeta();
        verify(material, never()).setAmount(anyInt());
        verify(player, never()).setLevel(anyInt());
    }

    private AnvilView anvil(Material block) {
        var menu = mock(AnvilView.class);
        var top = mock(AnvilInventory.class);
        var gear = item("iron_pickaxe");
        var material = item("iron_ingot");
        var repaired = item("iron_pickaxe");
        when(gear.getAmount()).thenReturn(1);
        when(material.getAmount()).thenReturn(64);
        when(repaired.getAmount()).thenReturn(1);
        when(menu.getTopInventory()).thenReturn(top);
        when(menu.getPlayer()).thenReturn(player);
        when(table.getType()).thenReturn(block);
        when(top.getLocation()).thenReturn(new Location(world, 2, 70, 4));
        when(top.getFirstItem()).thenReturn(gear);
        when(top.getSecondItem()).thenReturn(material);
        when(top.getResult()).thenReturn(repaired);
        when(menu.getRepairCost()).thenReturn(5);
        when(menu.getRepairItemCountCost()).thenReturn(2);
        return menu;
    }

    @ParameterizedTest
    @CsvSource({"ANVIL,0,0 levels", "CHIPPED_ANVIL,1,1 level", "DAMAGED_ANVIL,40,40 levels"})
    void usesTheQuotedPriceAndCombinesIdenticalInputsInCreative(Material block, int price, String cost) {
        var menu = anvil(block);
        var top = menu.getTopInventory();
        var second = item("iron_pickaxe");
        when(second.getAmount()).thenReturn(1);
        var type = top.getFirstItem().getType();
        when(second.getType()).thenReturn(type);
        when(top.getSecondItem()).thenReturn(second);
        when(menu.getRepairCost()).thenReturn(price);
        when(menu.getRepairItemCountCost()).thenReturn(0);
        when(player.getGameMode()).thenReturn(GameMode.CREATIVE);
        notes.onClose(new InventoryCloseEvent(menu, InventoryCloseEvent.Reason.PLAYER));
        var capture = ArgumentCaptor.forClass(Component.class);
        verify(player).sendMessage(capture.capture());
        var note = capture.getValue();
        assertTrue(PlainTextComponentSerializer.plainText().serialize(note).contains(cost + " [Inputs]"));
        assertTrue(note.children().stream().anyMatch(c -> ClickEvent.copyToClipboard("?2x =iron_pickaxe").equals(c.clickEvent())));
        verify(player, never()).getLevel();
    }

    @Test
    void disablingAnvilQuotesSkipsTheBookAndTheInventory() {
        var menu = anvil(Material.ANVIL);
        new CraftingNotes(labels, false, false).onClose(
                new InventoryCloseEvent(menu, InventoryCloseEvent.Reason.PLAYER));
        verify(menu.getTopInventory(), never()).getResult();
        verify(carried, never()).getItemInOffHand();
        verify(player, never()).sendMessage(any(Component.class));
    }

    @Test
    void renameOnlyQuotesNeverIncludeTheTypedName() {
        var menu = anvil(Material.ANVIL);
        when(menu.getTopInventory().getSecondItem()).thenReturn(null);
        when(menu.getRepairItemCountCost()).thenReturn(0);
        when(menu.getRepairCost()).thenReturn(1);
        when(player.getLevel()).thenReturn(1);
        notes.onClose(new InventoryCloseEvent(menu, InventoryCloseEvent.Reason.PLAYER));
        var capture = ArgumentCaptor.forClass(Component.class);
        verify(player).sendMessage(capture.capture());
        var note = capture.getValue();
        assertTrue(PlainTextComponentSerializer.plainText().serialize(note).contains("1 level [Inputs]"));
        assertTrue(note.children().stream().anyMatch(c -> ClickEvent.copyToClipboard("?1x =iron_pickaxe").equals(c.clickEvent())));
        verify(menu, never()).getRenameText();
    }

    @ParameterizedTest
    @ValueSource(strings = {"price", "missing", "empty", "hidden", "first", "second", "right-cost", "input-cost",
            "output-cost", "removed", "missing-right", "wrong-view", "no-book", "cancelled", "activity"})
    void incompleteOrConcealedAnvilInputsDoNotGiveAPartialQuote(String reason) {
        var menu = anvil(Material.ANVIL);
        var top = menu.getTopInventory();
        switch (reason) {
            case "price" -> when(menu.getRepairCost()).thenReturn(-1);
            case "missing" -> when(top.getFirstItem()).thenReturn(null);
            case "missing-right" -> when(top.getSecondItem()).thenReturn(null);
            case "empty" -> when(top.getResult()).thenReturn(null);
            case "hidden" -> components.when(() -> ItemComponents.hidesName(top.getResult())).thenReturn(true);
            case "first" -> components.when(() -> ItemComponents.hidesName(top.getFirstItem())).thenReturn(true);
            case "second" -> components.when(() -> ItemComponents.hidesName(top.getSecondItem())).thenReturn(true);
            case "right-cost" -> components.when(() -> ItemComponents.priorWork(top.getSecondItem())).thenReturn(null);
            case "input-cost" -> components.when(() -> ItemComponents.priorWork(top.getFirstItem())).thenReturn(null);
            case "output-cost" -> components.when(() -> ItemComponents.priorWork(top.getResult())).thenReturn(null);
            case "removed" -> when(table.getType()).thenReturn(Material.AIR);
            case "wrong-view" -> when(view.getTopInventory()).thenReturn(top);
            case "no-book" -> when(book.getType()).thenReturn(Material.BOOK);
            case "activity" -> HologramGroup.ACTIVITY.setHidden(player, true);
        }
        notes.onClose(new InventoryCloseEvent(reason.equals("wrong-view") ? view : menu, reason.equals("cancelled")
                ? InventoryCloseEvent.Reason.PLUGIN : InventoryCloseEvent.Reason.PLAYER));
        verify(player, never()).sendMessage(any(Component.class));
        verify(menu, never()).getRenameText();
    }

    @Test
    void smithingRecordsOneOfEachMaterialAndLeavesCustomNamesOut() {
        var smith = smithing();
        var template = smith.getInputTemplate();
        when(template.getAmount()).thenReturn(16);
        close();
        var capture = ArgumentCaptor.forClass(Component.class);
        verify(player).sendMessage(capture.capture());
        var note = capture.getValue();
        assertEquals("Private smithing · item.minecraft.coast_armor_trim_smithing_template + item.minecraft.diamond_helmet"
                + " + item.minecraft.gold_ingot → item.minecraft.diamond_helmet [Copy list]",
                PlainTextComponentSerializer.plainText().serialize(note));
        assertEquals(ClickEvent.copyToClipboard("?1x =coast_armor_trim_smithing_template\n?1x =diamond_helmet\n?1x =gold_ingot"),
                note.children().getLast().clickEvent());
        verify(player, never()).getServer();
        verify(smith, never()).getRecipe();
        verify(smith.getResult(), never()).effectiveName();
        verify(template, never()).setAmount(anyInt());
        verifyNoInteractions(labels);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    void preservationUsesOnlyAvailableAlternativesAndKeepsTheirCostsSeparate(int options) {
        var smith = smithing();
        var template = smith.getInputTemplate().getType();
        var site = smith.getLocation();
        var choices = java.util.List.of(Material.COPPER_BLOCK, Material.WAXED_COPPER_BLOCK).subList(0, options);
        try (var copies = mockStatic(TemplateCopies.class)) {
            copies.when(() -> TemplateCopies.supports(template)).thenReturn(true);
            copies.when(() -> TemplateCopies.availableCenters(player, template, site)).thenReturn(choices);
            new CraftingNotes(labels, true, true).onClose(new InventoryCloseEvent(view, InventoryCloseEvent.Reason.PLAYER));
        }
        var capture = ArgumentCaptor.forClass(Component.class);
        verify(player).sendMessage(capture.capture());
        var buttons = capture.getValue().children().stream().filter(c -> c.clickEvent() != null).toList();
        assertEquals(1 + options, buttons.size());
        String original = "?1x =coast_armor_trim_smithing_template\n?1x =diamond_helmet\n?1x =gold_ingot";
        assertEquals(ClickEvent.copyToClipboard(original), buttons.getFirst().clickEvent());
        for (int i = 0; i < options; i++) {
            String center = choices.get(i).name().toLowerCase(Locale.ROOT);
            assertEquals(ClickEvent.copyToClipboard(original + "\n?7x =diamond\n?1x =" + center), buttons.get(i + 1).clickEvent());
        }
    }

    private SmithingInventory smithing() {
        var smith = mock(SmithingInventory.class);
        when(view.getTopInventory()).thenReturn(smith);
        when(table.getType()).thenReturn(Material.SMITHING_TABLE);
        when(smith.getLocation()).thenReturn(new Location(world, 2, 70, 4));
        var template = item("coast_armor_trim_smithing_template");
        var gear = item("diamond_helmet");
        var metal = item("gold_ingot");
        var trimmed = item("diamond_helmet");
        when(smith.getInputTemplate()).thenReturn(template);
        when(smith.getInputEquipment()).thenReturn(gear);
        when(smith.getInputMineral()).thenReturn(metal);
        when(smith.getResult()).thenReturn(trimmed);
        return smith;
    }

    @ParameterizedTest
    @ValueSource(strings = {"no-output", "no-template", "no-input", "no-mineral", "hidden-output", "hidden-template",
            "hidden-equipment", "hidden-mineral", "wrong-block", "virtual", "cancelled", "no-book", "activity"})
    void incompleteOrConcealedSmithingGivesNoPartialNote(String reason) {
        var smith = smithing();
        switch (reason) {
            case "no-output" -> when(smith.getResult()).thenReturn(null);
            case "no-template" -> when(smith.getInputTemplate()).thenReturn(null);
            case "no-input" -> when(smith.getInputEquipment()).thenReturn(null);
            case "no-mineral" -> when(smith.getInputMineral()).thenReturn(null);
            case "hidden-output" -> components.when(() -> ItemComponents.hidesName(smith.getResult())).thenReturn(true);
            case "hidden-template" -> components.when(() -> ItemComponents.hidesName(smith.getInputTemplate())).thenReturn(true);
            case "hidden-equipment" -> components.when(() -> ItemComponents.hidesName(smith.getInputEquipment())).thenReturn(true);
            case "hidden-mineral" -> components.when(() -> ItemComponents.hidesName(smith.getInputMineral())).thenReturn(true);
            case "wrong-block" -> when(table.getType()).thenReturn(Material.ANVIL);
            case "virtual" -> when(smith.getLocation()).thenReturn(null);
            case "no-book" -> when(book.getType()).thenReturn(Material.BOOK);
            case "activity" -> HologramGroup.ACTIVITY.setHidden(player, true);
        }
        notes.onClose(new InventoryCloseEvent(view, reason.equals("cancelled")
                ? InventoryCloseEvent.Reason.PLUGIN : InventoryCloseEvent.Reason.PLAYER));
        verify(player, never()).sendMessage(any(Component.class));
        verify(player, never()).getServer();
    }

    @Test
    void aConcealedIngredientOrMalformedMatrixSuppressesTheWholeList() {
        components.when(() -> ItemComponents.hidesName(stick)).thenReturn(true);
        when(inventory.getMatrix()).thenReturn(grid, new ItemStack[4], new ItemStack[9]);
        for (int close = 0; close < 3; close++) close();
        verify(player, never()).sendMessage(any(Component.class));
    }
}
