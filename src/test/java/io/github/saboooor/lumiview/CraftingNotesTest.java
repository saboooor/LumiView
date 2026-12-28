package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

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
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.StonecutterInventory;
import org.bukkit.inventory.view.StonecutterView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

class CraftingNotesTest extends ItemComponentFixture {
    private final ActivityLabels labels = mock(ActivityLabels.class);
    private final CraftingNotes notes = new CraftingNotes(labels);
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
        assertEquals(ClickEvent.copyToClipboard("?4x oak_planks\n?2x stick"), note.children().getLast().clickEvent());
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
        assertEquals(ClickEvent.copyToClipboard("?4x oak_planks\n?2x stick"), buttons.get(0).clickEvent());
        assertEquals(ClickEvent.copyToClipboard("?36x oak_planks\n?18x stick"), buttons.get(1).clickEvent());
        assertEquals(ClickEvent.copyToClipboard("?24x oak_planks\n?12x stick"), buttons.get(2).clickEvent());
    }

    @Test
    void aBoxHasAShellAndLinesHaveOnlyFillWhileOversizeListsStayOutOfChat() {
        when(result.getType().isBlock()).thenReturn(true);
        when(labels.lastSize(player)).thenReturn(new BlockMeasurements.Size(3, 3, 3),
                new BlockMeasurements.Size(1, 1, 9), new BlockMeasurements.Size(1, 1, 900_000_000),
                new BlockMeasurements.Size(Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE));
        for (int i = 0; i < 4; i++) close();
        var capture = ArgumentCaptor.forClass(Component.class);
        verify(player, times(4)).sendMessage(capture.capture());
        var texts = capture.getAllValues().stream().map(PlainTextComponentSerializer.plainText()::serialize).toList();
        assertTrue(texts.get(0).endsWith("[Fill 27] [Shell 26 · 1 spare]"));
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
        assertEquals(ClickEvent.copyToClipboard("?12x stone"), text.children().getLast().clickEvent());
        notes.onClose(new InventoryCloseEvent(menu, InventoryCloseEvent.Reason.PLAYER));
        verify(player, times(2)).sendMessage(capture.capture());
        var buttons = capture.getValue().children().stream().filter(c -> c.clickEvent() != null).toList();
        assertEquals(ClickEvent.copyToClipboard("?13x stone"), buttons.get(1).clickEvent());
        assertEquals(ClickEvent.copyToClipboard("?8x stone"), buttons.get(2).clickEvent());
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
    void aConcealedIngredientOrMalformedMatrixSuppressesTheWholeList() {
        components.when(() -> ItemComponents.hidesName(stick)).thenReturn(true);
        when(inventory.getMatrix()).thenReturn(grid, new ItemStack[4], new ItemStack[9]);
        for (int close = 0; close < 3; close++) close();
        verify(player, never()).sendMessage(any(Component.class));
    }
}
