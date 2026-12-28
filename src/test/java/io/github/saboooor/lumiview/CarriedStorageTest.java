package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.destroystokyo.paper.ClientOption;
import io.papermc.paper.datacomponent.item.WritableBookContent;
import io.papermc.paper.datacomponent.item.WrittenBookContent;
import io.papermc.paper.text.Filtered;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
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
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class CarriedStorageTest extends ItemComponentFixture {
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
        components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
        assertEquals("Supplies\nStone × 80\nKeystone × 2", summary(List.of(stone, air, named, hidden, more)));
        assertEquals("Supplies\nEmpty", summary(List.of(air)));
        assertNull(CarriedStorage.summary(title, List.of(air, hidden), null));
        verify(hidden, never()).getAmount();
        verify(hidden, never()).hasItemMeta();
        verify(hidden, never()).getItemMeta();
        verify(hidden, never()).effectiveName();
        verify(stone, never()).setAmount(anyInt());
    }

    @Test
    void packingListsUseOnlyTheVisibleCoverWithoutLoadingPagesOrOtherMetadata() {
        var signed = mock(WrittenBookContent.class);
        when(signed.title()).thenReturn(Filtered.of("Raw", "Notes"));
        var book = item("Raw", 2);
        components.when(() -> ItemComponents.writtenBook(book)).thenReturn(signed);
        assertEquals("Supplies\nNotes × 2", summary(List.of(book)));
        verify(book, never()).effectiveName();
        verify(book, never()).getItemMeta();
        verify(signed, never()).pages();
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
        components.when(() -> ItemComponents.customName(spare)).thenReturn(Component.text("Backup Pick"));
        contents.addAll(List.of(iron, spare, iron));
        var matches = ShelfSearch.list(mock(ItemStack.class), "?iron\n?backup");
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("Supplies · Matches\nIron × 26\nBackup Pick × 1",
                plain.serialize(CarriedStorage.summary(title, contents, matches)));
        components.when(() -> ItemComponents.hidesName(spare)).thenReturn(true);
        assertEquals("Supplies\nNo matches", plain.serialize(CarriedStorage.summary(title, List.of(spare), matches)));
        assertEquals("Supplies\nNo matches", plain.serialize(CarriedStorage.summary(title, List.of(), matches)));
    }

    @Test
    void listWithPaperShowsPrivateCountsIncludingMissingTermsInPageOrder() {
        var labels = mock(ActivityLabels.class);
        var tool = new CarriedStorage(labels);
        var player = mock(Player.class);
        var world = mock(World.class);
        var inventory = mock(PlayerInventory.class);
        var list = item("Shopping list", 1);
        var book = mock(WritableBookContent.class);
        when(list.getType()).thenReturn(Material.WRITABLE_BOOK);
        components.when(() -> ItemComponents.draft(list)).thenReturn(book);
        when(book.pages()).thenReturn(List.of(Filtered.of("?Iron\n?book\n?pick\n?iron\n?oak log", null),
                Filtered.of("?secret", null)));
        var offhand = mock(ItemStack.class);
        when(offhand.getType()).thenReturn(Material.COMPASS, Material.WRITABLE_BOOK, Material.PAPER);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(offhand);
        when(player.getEyeLocation()).thenReturn(new Location(world, 3, 65, 2));
        when(player.isChunkSent(0L)).thenReturn(false, true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        var block = mock(Block.class);
        when(world.rayTraceBlocks(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(3, 65, 5), block, BlockFace.NORTH));
        tool.inspect(player, list);
        tool.inspect(player, list);
        verify(player, never()).getEyeLocation();
        tool.inspect(player, list);
        verify(inventory, never()).getStorageContents();
        verifyNoInteractions(labels);

        var iron = item("Iron", 13);
        when(iron.getType()).thenReturn(Material.IRON_INGOT);
        var named = item("Iron Pick", 1);
        when(named.getType()).thenReturn(Material.IRON_PICKAXE);
        components.when(() -> ItemComponents.customName(named)).thenReturn(Component.text("Iron Pick"));
        var hidden = item("Hidden", 2);
        components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
        var oak = item("Oak", 4);
        when(oak.getType()).thenReturn(Material.STONE);
        components.when(() -> ItemComponents.customName(oak)).thenReturn(Component.text("Oak_Log sample"));
        when(inventory.getHeldItemSlot()).thenReturn(2);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{iron, named, list, null, hidden, iron, oak});
        tool.inspect(player, list);
        var text = org.mockito.ArgumentCaptor.forClass(Component.class);
        verify(labels).showPrivateText(same(player), eq(new Location(world, 3, 65, 4.9)), text.capture(), eq(100));
        assertEquals("On hand · 3/4\niron × 27\nbook × 0\npick × 1\noak log × 4",
                PlainTextComponentSerializer.plainText().serialize(text.getValue()));
        verify(inventory).getStorageContents();
        verify(inventory, never()).getArmorContents();
        verify(list, never()).getItemMeta();
        verify(list, never()).setItemMeta(any());
        verify(hidden, never()).getType();
        verify(block, never()).getState(anyBoolean());
    }

    @Test
    void aChestChecksLooseItemsAndOneLayerOfPackedSuppliesFromOneInventorySnapshot() {
        var labels = mock(ActivityLabels.class);
        var tool = new CarriedStorage(labels);
        var player = mock(Player.class);
        var world = mock(World.class);
        var inventory = mock(PlayerInventory.class);
        var list = item("Shopping list", 1);
        var book = mock(WritableBookContent.class);
        when(list.getType()).thenReturn(Material.WRITABLE_BOOK);
        components.when(() -> ItemComponents.draft(list)).thenReturn(book);
        when(book.pages()).thenReturn(List.of(Filtered.of("?64x stone\n?bundle\n?chest\n?book", null)));
        var offhand = item("Chest", 1);
        when(offhand.getType()).thenReturn(Material.ENDER_CHEST, Material.CHEST);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(offhand);
        when(player.getEyeLocation()).thenReturn(new Location(world, 1, 65, 2));
        when(player.isChunkSent(0L)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.rayTraceBlocks(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(1, 65, 4), mock(Block.class), BlockFace.NORTH));
        var box = item("Blue box", 2);
        var bundle = item("Bag", 1);
        var nested = item("Nested", 1);
        var locked = item("Locked", 1);
        var stone = item("Stone", 12);
        var packed = item("Stone", 20);
        var hidden = item("Secret", 32);
        when(box.getType()).thenReturn(Material.BLUE_SHULKER_BOX);
        when(bundle.getType()).thenReturn(Material.BUNDLE);
        when(nested.getType()).thenReturn(Material.YELLOW_BUNDLE);
        when(locked.getType()).thenReturn(Material.SHULKER_BOX);
        when(stone.getType()).thenReturn(Material.STONE);
        when(packed.getType()).thenReturn(Material.STONE);
        components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
        components.when(() -> ItemComponents.packedContents(box)).thenReturn(List.of(packed, nested, hidden));
        components.when(() -> ItemComponents.packedContents(bundle)).thenReturn(List.of(stone));
        components.when(() -> ItemComponents.packedContents(locked)).thenReturn(null);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{stone, box, list, null, locked, bundle});
        when(inventory.getHeldItemSlot()).thenReturn(2);
        tool.inspect(player, list);
        verifyNoInteractions(labels);
        verify(inventory, never()).getStorageContents();
        tool.inspect(player, list);
        var text = org.mockito.ArgumentCaptor.forClass(Component.class);
        verify(labels).showPrivateText(same(player), any(), text.capture(), eq(100));
        assertEquals("On hand + packed · 2/4\nstone × 64/64\nbundle × 3\nchest × 0\nbook × 0",
                PlainTextComponentSerializer.plainText().serialize(text.getValue()));
        components.verify(() -> ItemComponents.packedContents(nested), never());
        verify(inventory).getStorageContents();
        verify(inventory, never()).getArmorContents();
        verify(box, never()).getItemMeta();
        verify(player, never()).getEnderChest();
        verify(hidden, never()).getType();
    }

    @Test
    void matchingBoxesShareAPackedCountButASecondGestureRechecksAccess() {
        var inventory = mock(PlayerInventory.class);
        var list = item("List", 1);
        var box = item("Box", 1);
        var other = item("Other", 1);
        var stone = item("Stone", 64);
        when(stone.getType()).thenReturn(Material.STONE);
        when(box.getType()).thenReturn(Material.SHULKER_BOX);
        when(other.getType()).thenReturn(Material.SHULKER_BOX);
        var search = ShelfSearch.list(list, "?stone");
        var contents = new ItemStack[]{list, box, null, box, box, other};
        when(inventory.getStorageContents()).thenReturn(contents);
        components.when(() -> ItemComponents.packedContents(box)).thenReturn(List.of(stone)).thenReturn(null);
        components.when(() -> ItemComponents.packedContents(other)).thenReturn(List.of(stone, stone));
        var text = PlainTextComponentSerializer.plainText();
        assertEquals("On hand + packed · 1/1\nstone × 320", text.serialize(CarriedStorage.withPacked(search, inventory)));
        components.verify(() -> ItemComponents.packedContents(box));
        assertEquals("On hand + packed · 1/1\nstone × 128", text.serialize(CarriedStorage.withPacked(search, inventory)));
        // Identical protected boxes still get a cheap access check. Never read their stacks.
        components.verify(() -> ItemComponents.packedContents(box), times(4));
        verify(box, never()).setAmount(anyInt());
    }

    @Test
    void longChecklistNamesUseTheFullPhraseForMatchingAndNeverSplitASurrogatePair() {
        String prefix = "💎".repeat(24);
        var inventory = mock(PlayerInventory.class);
        var item = item("Diamond", 2);
        when(item.getType()).thenReturn(Material.DIAMOND);
        components.when(() -> ItemComponents.customName(item)).thenReturn(Component.text(prefix + " gem"));
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{null, item});
        var search = ShelfSearch.list(mock(ItemStack.class), "?" + prefix + " mineral");
        assertEquals("On hand · 0/1\n" + prefix + "… × 0", PlainTextComponentSerializer.plainText()
                .serialize(CarriedStorage.checklist(search, inventory)));
    }

    @Test
    void aPackingGoalChecksEverySlotAndCountsOnlyVisibleItemsAtThisLevel() {
        var list = ShelfSearch.list(mock(ItemStack.class), "?64x iron ingot\n?10x log\n?glass\n?shulker");
        var ingots = item("Iron", 32);
        var logs = item("Oak", 5);
        var hidden = item("Hidden", 8);
        var nested = item("Shulker Box", 1);
        var air = mock(ItemStack.class);
        when(air.isEmpty()).thenReturn(true);
        when(ingots.getType()).thenReturn(Material.IRON_INGOT);
        when(logs.getType()).thenReturn(Material.OAK_LOG);
        when(hidden.getType()).thenReturn(Material.GLASS);
        when(nested.getType()).thenReturn(Material.RED_SHULKER_BOX);
        components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
        var contents = new ArrayList<>(java.util.Collections.nCopies(27, air));
        contents.set(0, ingots);
        contents.set(4, logs);
        contents.set(8, hidden);
        contents.set(13, nested);
        contents.set(26, ingots);
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("Supplies · Packed 2/4\niron ingot × 64/64\nlog × 5/10\nglass × 0\nshulker × 1",
                plain.serialize(CarriedStorage.summary(title, contents, list)));
        assertEquals("Supplies · Packed 0/4\niron ingot × 0/64\nlog × 0/10\nglass × 0\nshulker × 0",
                plain.serialize(CarriedStorage.summary(title, List.of(), list)));
        verify(nested, never()).getItemMeta();
        verify(nested, never()).getData(any());
        verify(ingots, never()).setAmount(anyInt());
        verify(hidden, never()).getAmount();
    }

    @Test
    void goalsCountOnlyReadyLinesAndDistinguishShortagesFromMissingItems() {
        var inventory = mock(PlayerInventory.class);
        var logs = item("Oak Log", 32);
        when(logs.getType()).thenReturn(Material.OAK_LOG);
        var ingots = item("Iron Ingot", 16);
        when(ingots.getType()).thenReturn(Material.IRON_INGOT);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{null, logs, ingots, logs});
        var search = ShelfSearch.list(mock(ItemStack.class), "?64x oak log\n?20x iron\n?8x glass\n?log\n?2× ingot");
        var message = CarriedStorage.checklist(search, inventory);
        assertEquals("Ready · 3/5\noak log × 64/64\niron × 16/20\nglass × 0/8\nlog × 64\ningot × 16/2",
                PlainTextComponentSerializer.plainText().serialize(message));
        var rows = message.children().getFirst().children();
        assertTrue(rows.contains(Component.text("oak log × 64/64", NamedTextColor.GREEN)));
        assertTrue(rows.contains(Component.text("iron × 16/20", NamedTextColor.YELLOW)));
        assertTrue(rows.contains(Component.text("glass × 0/8", NamedTextColor.RED)));
        verify(inventory, never()).getItemInOffHand();
    }

    @Test
    void ordinaryNotesAndConcealedListsNeverStartAStorageSearch() {
        var player = mock(Player.class);
        var inventory = mock(PlayerInventory.class);
        var held = item("Box", 1);
        var list = mock(ItemStack.class);
        var book = mock(WritableBookContent.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(list);
        when(held.getType()).thenReturn(Material.SHULKER_BOX);
        when(list.getType()).thenReturn(Material.WRITABLE_BOOK);
        components.when(() -> ItemComponents.draft(list)).thenReturn(book);
        components.when(() -> ItemComponents.hidesName(list)).thenReturn(false, true);
        when(book.pages()).thenReturn(List.of(Filtered.of("gather ?iron", null)));
        var labels = mock(ActivityLabels.class);
        var tool = new CarriedStorage(labels);
        tool.inspect(player, held);
        tool.inspect(player, held);
        verify(player, never()).getEyeLocation();
        verifyNoInteractions(labels);
    }

    @Test
    void aFilteredPageWithoutAQueryCannotExposeTheOriginalChecklist() {
        var player = mock(Player.class);
        var inventory = mock(PlayerInventory.class);
        var list = mock(ItemStack.class);
        var content = mock(WritableBookContent.class);
        var paper = mock(ItemStack.class);
        when(player.getInventory()).thenReturn(inventory);
        when(player.getClientOption(ClientOption.TEXT_FILTERING_ENABLED)).thenReturn(true);
        when(player.getEyeLocation()).thenReturn(new Location(mock(World.class), 0, 65, 0));
        when(inventory.getItemInOffHand()).thenReturn(paper);
        when(paper.getType()).thenReturn(Material.PAPER);
        when(list.getType()).thenReturn(Material.WRITABLE_BOOK);
        components.when(() -> ItemComponents.draft(list)).thenReturn(content);
        when(content.pages()).thenReturn(List.of(Filtered.of("?original", "")));
        var labels = mock(ActivityLabels.class);
        new CarriedStorage(labels).inspect(player, list);
        verify(player, never()).getEyeLocation();
        verify(inventory, never()).getStorageContents();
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
            storage.when(() -> CarriedStorage.bundle(Material.RED_BUNDLE)).thenCallRealMethod();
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
