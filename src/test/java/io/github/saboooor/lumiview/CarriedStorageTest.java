package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.WritableBookMeta;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class CarriedStorageTest {
    private final Component title = Component.text("Supplies");

    private static ItemStack item(String name, int amount) {
        var item = mock(ItemStack.class);
        when(item.asOne()).thenReturn(item);
        when(item.effectiveName()).thenReturn(Component.text(name));
        when(item.getAmount()).thenReturn(amount);
        return item;
    }

    private String summary(List<ItemStack> contents) {
        return PlainTextComponentSerializer.plainText().serialize(CarriedStorage.summary(title, contents, null));
    }

    @Test
    void groupsMatchingStacksAndSkipsEmptySlotsAndConcealedNames() {
        var stone = item("Stone", 64);
        var more = item("Stone", 16);
        when(more.asOne()).thenReturn(stone);
        var named = item("Keystone", 2);
        var air = mock(ItemStack.class);
        when(air.isEmpty()).thenReturn(true);
        var hidden = mock(ItemStack.class);
        var meta = mock(ItemMeta.class);
        when(hidden.hasItemMeta()).thenReturn(true);
        when(hidden.getItemMeta()).thenReturn(meta);
        when(meta.isHideTooltip()).thenReturn(true);
        assertEquals("Supplies\nStone × 80\nKeystone × 2", summary(List.of(stone, air, named, hidden, more)));
        assertEquals("Supplies\nEmpty", summary(List.of(air)));
        assertNull(CarriedStorage.summary(title, List.of(air, hidden), null));
        verify(hidden, never()).getAmount();
        verify(hidden, never()).effectiveName();
        verify(stone, never()).setAmount(anyInt());
    }

    @Test
    void limitsLinesButCountsLateStacksAndUsesLongTotals() {
        var first = item("A", Integer.MAX_VALUE);
        var contents = new ArrayList<>(List.of(first));
        for (var label : List.of("B", "C", "D", "E", "F", "G")) contents.add(item(label, 1));
        contents.add(first);
        assertEquals("Supplies\nA × 4294967294\nB × 1\nC × 1\nD × 1\nE × 1\n+ 2 more", summary(contents));
    }

    @Test
    void listSearchFindsLateItemsAndCustomNamesWithoutExposingHiddenMatches() {
        var contents = new ArrayList<ItemStack>();
        for (int i = 0; i < 6; i++) {
            var stack = item("Extra " + i, 64);
            when(stack.getType()).thenReturn(Material.STONE);
            contents.add(stack);
        }
        var iron = item("Iron", 13);
        when(iron.getType()).thenReturn(Material.IRON_INGOT);
        var spare = item("Backup Pick", 1);
        when(spare.getType()).thenReturn(Material.STONE_PICKAXE);
        var name = mock(ItemMeta.class);
        when(spare.hasItemMeta()).thenReturn(true);
        when(spare.getItemMeta()).thenReturn(name);
        when(name.customName()).thenReturn(Component.text("Backup Pick"));
        contents.addAll(List.of(iron, spare, iron));
        var matches = new ShelfSearch(mock(ItemStack.class), List.of("iron", "backup"));
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("Supplies · Matches\nIron × 26\nBackup Pick × 1",
                plain.serialize(CarriedStorage.summary(title, contents, matches)));
        when(name.isHideTooltip()).thenReturn(true);
        assertEquals("Supplies\nNo matches", plain.serialize(CarriedStorage.summary(title, List.of(spare), matches)));
        assertEquals("Supplies\nNo matches", plain.serialize(CarriedStorage.summary(title, List.of(), matches)));
    }

    @Test
    void ordinaryNotesAndConcealedListsNeverStartAStorageSearch() {
        var player = mock(Player.class);
        var inventory = mock(PlayerInventory.class);
        var held = item("Box", 1);
        var list = mock(ItemStack.class);
        var book = mock(WritableBookMeta.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(list);
        when(held.getType()).thenReturn(Material.SHULKER_BOX);
        when(list.getType()).thenReturn(Material.WRITABLE_BOOK);
        when(list.hasItemMeta()).thenReturn(true);
        when(list.getItemMeta()).thenReturn(book);
        when(book.getPageCount()).thenReturn(1);
        when(book.isHideTooltip()).thenReturn(false, true);
        when(book.getPage(1)).thenReturn("gather ?iron");
        var labels = mock(ActivityLabels.class);
        var tool = new CarriedStorage(labels);
        tool.inspect(player, held);
        tool.inspect(player, held);
        verify(player, never()).getEyeLocation();
        verifyNoInteractions(labels);
    }

    @Test
    void onlyABoxOrBundleWithPaperAndASentSurfaceCanShowTheViewersList() {
        var labels = mock(ActivityLabels.class);
        var tool = new CarriedStorage(labels);
        var player = mock(Player.class);
        var held = mock(ItemStack.class);
        var paper = mock(ItemStack.class);
        var inventory = mock(PlayerInventory.class);
        var world = mock(World.class);
        var block = mock(Block.class);
        when(held.getType()).thenReturn(Material.CHEST, Material.PAPER, Material.LIGHT_BLUE_SHULKER_BOX, Material.RED_BUNDLE);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(paper);
        when(paper.getType()).thenReturn(Material.MAP, Material.PAPER);
        for (int i = 0; i < 3; i++) tool.inspect(player, held);
        verify(player, never()).getEyeLocation();
        when(player.getEyeLocation()).thenReturn(new Location(world, 3, 65, 2));
        when(player.isChunkSent(0L)).thenReturn(false, true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.rayTraceBlocks(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(3, 65, 5), block, BlockFace.NORTH));
        tool.inspect(player, held);
        verifyNoInteractions(labels);
        try (var storage = mockStatic(CarriedStorage.class)) {
            storage.when(() -> CarriedStorage.supports(Material.RED_BUNDLE)).thenCallRealMethod();
            storage.when(() -> CarriedStorage.preview(held, null)).thenReturn(null, title);
            tool.inspect(player, held);
            verifyNoInteractions(labels);
            tool.inspect(player, held);
            verify(labels).showPrivateText(player, new Location(world, 3, 65, 4.9), title, 100);
        }
        verify(inventory, never()).getStorageContents();
        verify(block, never()).getState(anyBoolean());
        verify(held, never()).setAmount(anyInt());
    }
}
