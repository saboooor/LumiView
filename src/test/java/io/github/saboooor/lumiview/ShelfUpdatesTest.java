package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.item.WritableBookContent;
import io.papermc.paper.event.packet.PlayerChunkLoadEvent;
import io.papermc.paper.text.Filtered;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.block.Shelf;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.ShelfInventory;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;

class ShelfUpdatesTest extends ItemComponentFixture {
    private final LumiViewPlugin plugin = mock(LumiViewPlugin.class);
    private final ShelfUpdates updates = new ShelfUpdates(plugin, 0, false);
    private final World world = mock(World.class);
    private final Block block = mock(Block.class);
    private final Shelf live = mock(Shelf.class), outgoing = mock(Shelf.class);
    private final ShelfInventory snapshot = mock(ShelfInventory.class);
    private final Player viewer = mock(Player.class), waiting = mock(Player.class);
    private final Location first = new Location(world, -2, 64, 5);
    private final Location second = new Location(world, -1, 64, 5);
    private final ItemStack display = mock(ItemStack.class);

    @BeforeEach
    void setUp() {
        when(world.isChunkLoaded(-1, 0)).thenReturn(true);
        when(world.getBlockAt(any(Location.class))).thenReturn(block);
        when(block.getState(false)).thenReturn(live);
        when(block.getState()).thenReturn(outgoing);
        when(block.getWorld()).thenReturn(world);
        when(block.getX()).thenReturn(-2);
        when(block.getLocation()).thenReturn(first);
        when(live.getBlockData()).thenReturn(mock(org.bukkit.block.data.type.Shelf.class));
        when(outgoing.getSnapshotInventory()).thenReturn(snapshot);
        when(plugin.shelfPreview(live)).thenReturn(List.of(display));
        when(viewer.getUniqueId()).thenReturn(UUID.randomUUID());
        when(waiting.getUniqueId()).thenReturn(UUID.randomUUID());
        when(viewer.isChunkSent(Chunk.getChunkKey(-1, 0))).thenReturn(true);
        when(world.getPlayersSeeingChunk(-1, 0)).thenReturn(List.of(viewer, waiting));
        updates.track(first);
    }

    @Test
    void stripsBookPagesFromTheSentShelfButKeepsTheOriginalForMatchingAndHover() {
        var pages = mock(DataComponentType.class);
        components.when(() -> ItemComponents.privateTypes(display)).thenReturn(List.of(pages));
        when(display.hasData(pages)).thenReturn(true);
        when(display.isDataOverridden(pages)).thenReturn(true);
        var cover = mock(ItemStack.class);
        when(display.clone()).thenReturn(cover);
        when(live.getLocation()).thenReturn(first);
        when(waiting.isChunkSent(anyLong())).thenReturn(true);

        updates.refresh();
        verify(cover).resetData(pages);
        verify(snapshot).setItem(0, cover);
        verify(viewer).sendBlockUpdate(first, outgoing);
        verify(waiting).sendBlockUpdate(first, outgoing);
        verify(display, never()).resetData(any());
        assertSame(display, updates.shown(viewer, live, 0));
        assertSame(display, updates.shown(waiting, live, 0));
        // One scheduled repair per ten passes. Its phase depends on the world's hash.
        for (int i = 0; i < 10; i++) updates.refresh();
        verify(display, times(2)).clone();
        verify(cover, times(2)).resetData(pages);
        verify(snapshot, times(2)).setItem(0, cover);
    }

    @Test
    void aResentChangedOrInvalidatedShelfCannotUseAnotherViewersLastImage() {
        when(live.getLocation()).thenReturn(first);
        when(waiting.isChunkSent(anyLong())).thenReturn(true);
        updates.refresh();
        assertSame(display, updates.shown(viewer, live, 0));
        assertSame(display, updates.shown(waiting, live, 0));
        updates.forgetViewer(viewer.getUniqueId());
        assertNull(updates.shown(viewer, live, 0));
        assertSame(display, updates.shown(waiting, live, 0));
        updates.refresh();
        assertSame(display, updates.shown(viewer, live, 0));
        when(live.getBlockData()).thenReturn(mock(org.bukkit.block.data.type.Shelf.class));
        assertNull(updates.shown(viewer, live, 0));
        updates.refresh();
        assertSame(display, updates.shown(viewer, live, 0));
        updates.invalidate(block);
        assertNull(updates.shown(viewer, live, 0));
    }

    @Test
    void marksOnlyTheCurrentPreviewSlotForTheSearcherWithNoExtraInventoryReads() {
        var search = new ShelfUpdates(plugin, 1, true);
        search.track(first);
        var sample = searchWithCompass();
        var other = mock(ItemStack.class);
        when(waiting.isChunkSent(anyLong())).thenReturn(true);
        when(plugin.shelfPreview(live)).thenReturn(List.of(other, display));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(viewer, waiting));
            search.refresh();
            verify(viewer).spawnParticle(Particle.HAPPY_VILLAGER, first.clone().add(.5, .78, .5).add(0, 0, -.3),
                    2, .04, .04, .04, 0);
            verify(waiting, never()).spawnParticle(any(), any(Location.class), anyInt(), anyDouble(), anyDouble(),
                    anyDouble(), anyDouble());
            // A page change, then loss of preview permission, both stop the effect immediately.
            when(plugin.shelfPreview(live)).thenReturn(List.of(other));
            search.refresh();
            when(plugin.shelfPreview(live)).thenReturn(List.of());
            search.refresh();
            verify(plugin, times(3)).shelfPreview(live);
            verify(live, never()).getInventory();
            verify(plugin, never()).shelfStock(any(), any(), anyInt());
            verify(world).rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false));
            verify(sample, never()).setAmount(anyInt());
        }
    }

    private ItemStack searchWithCompass() {
        var inventory = mock(PlayerInventory.class);
        var compass = mock(ItemStack.class);
        var sample = mock(ItemStack.class);
        when(sample.isSimilar(display)).thenReturn(true);
        when(compass.getType()).thenReturn(Material.COMPASS);
        when(inventory.getItemInOffHand()).thenReturn(compass);
        when(inventory.getItemInMainHand()).thenReturn(sample);
        when(viewer.getInventory()).thenReturn(inventory);
        when(viewer.isSneaking()).thenReturn(true);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, -1.5, 65, 2));
        var data = (org.bukkit.block.data.type.Shelf) live.getBlockData();
        when(data.getFacing()).thenReturn(BlockFace.NORTH);
        return sample;
    }

    private Container publicStorage() {
        when(live.getLocation()).thenReturn(first);
        when(live.getBlock()).thenReturn(block);
        var slots = mock(ShelfInventory.class);
        when(slots.isEmpty()).thenReturn(true);
        when(live.getInventory()).thenReturn(slots);
        var storage = mock(Container.class);
        var behind = mock(Block.class);
        when(block.getRelative(BlockFace.SOUTH)).thenReturn(behind);
        when(behind.getWorld()).thenReturn(world);
        when(behind.getX()).thenReturn(-2);
        when(behind.getState(false)).thenReturn(storage);
        return storage;
    }

    @Test
    void textSearchUsesTheClosestVisibleSlotAndRechecksAccessWithoutScanningStorage() {
        var search = new ShelfUpdates(plugin, 0, true);
        search.track(first);
        var sample = searchWithCompass();
        when(viewer.isSneaking()).thenReturn(false);
        when(viewer.getLocation()).thenReturn(new Location(world, -1.5, 63, 2));
        var material = mock(Material.class);
        when(material.translationKey()).thenReturn("block.minecraft.stone");
        when(display.getType()).thenReturn(material);
        when(plugin.shelfPreview(live)).thenReturn(List.of(mock(ItemStack.class), display));
        var storage = publicStorage();
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(viewer));
            search.refresh();
        }
        var none = Component.text("No matching shelf previews in sight within 12 blocks.", NamedTextColor.GRAY);
        assertEquals(Component.translatable("block.minecraft.stone", NamedTextColor.GREEN)
                .append(Component.text(" · Middle slot · S · 3 blocks · 1 above", NamedTextColor.WHITE)),
                search.locate(viewer, false));
        when(storage.isLocked()).thenReturn(true, false);
        assertEquals(none, search.locate(viewer, false));
        when(live.getInventory().isEmpty()).thenReturn(false, true);
        assertEquals(none, search.locate(viewer, false));
        when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false))).thenReturn(mock(RayTraceResult.class));
        assertEquals(none, search.locate(viewer, false));
        when(viewer.isChunkSent(anyLong())).thenReturn(false);
        assertEquals(none, search.locate(viewer, false));
        verify(world, times(4)).rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false));
        when(viewer.isChunkSent(anyLong())).thenReturn(true);
        search.track(second);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(viewer));
            search.refresh();
        }
        when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false)))
                .thenReturn(mock(RayTraceResult.class)).thenReturn(null);
        when(live.getLocation()).thenReturn(second);
        assertEquals(Component.translatable("block.minecraft.stone", NamedTextColor.GREEN)
                .append(Component.text(" · Middle slot · S · 3 blocks · 1 above", NamedTextColor.WHITE)),
                search.locate(viewer, false));
        verify(world).getBlockAt(ShelfUpdates.slotAnchor(second, BlockFace.NORTH, 1));
        verify(world, times(6)).rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false));
        verify(storage, never()).getInventory();
        verify(viewer.getInventory(), never()).getItemInOffHand();
        verify(sample, never()).setAmount(anyInt());
    }

    @Test
    void anEmptyHandAndCompassHighlightEveryVisibleVariantOfARequestedMaterialOnly() {
        var search = new ShelfUpdates(plugin, 0, true);
        search.track(first);
        var held = searchWithCompass();
        when(held.isEmpty()).thenReturn(true);
        when(plugin.requestedSupply(viewer)).thenReturn(ShelfSearch.request(Material.OAK_LOG));
        var renamed = mock(ItemStack.class);
        var stripped = mock(ItemStack.class);
        when(renamed.getType()).thenReturn(Material.OAK_LOG);
        when(display.getType()).thenReturn(Material.OAK_LOG);
        when(stripped.getType()).thenReturn(Material.STRIPPED_OAK_LOG);
        when(plugin.shelfPreview(live)).thenReturn(List.of(display, stripped, renamed));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(viewer));
            search.refresh();
            components.when(() -> ItemComponents.hidesName(renamed)).thenReturn(true);
            search.refresh();
            when(plugin.requestedSupply(viewer)).thenReturn(null);
            search.refresh();
            when(viewer.getInventory().getItemInOffHand().getType()).thenReturn(Material.RECOVERY_COMPASS);
            search.refresh();
        }
        verify(viewer, times(2)).spawnParticle(Particle.HAPPY_VILLAGER,
                ShelfUpdates.slotAnchor(first, BlockFace.NORTH, 0), 2, .04, .04, .04, 0);
        verify(viewer).spawnParticle(Particle.HAPPY_VILLAGER,
                ShelfUpdates.slotAnchor(first, BlockFace.NORTH, 2), 2, .04, .04, .04, 0);
        verify(plugin, times(3)).requestedSupply(viewer);
        verify(world, times(3)).rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false));
        verify(held, never()).isSimilar(any());
        components.verify(() -> ItemComponents.customName(any()), never());
    }

    @Test
    void emptyHandFindsOnlyTheShortfallForOneExactTabletopSet() {
        var search = new ShelfUpdates(plugin, 0, true);
        search.track(first);
        var storage = publicStorage();
        var hand = searchWithCompass();
        when(hand.isEmpty()).thenReturn(true);
        when(viewer.isSneaking()).thenReturn(false);
        when(viewer.getLocation()).thenReturn(new Location(world, -1.5, 63, 2));
        var material = mock(Material.class);
        when(material.name()).thenReturn("EMERALD");
        when(material.translationKey()).thenReturn("item.minecraft.emerald");
        var sample = mock(ItemStack.class);
        var other = mock(ItemStack.class);
        var carried = mock(ItemStack.class);
        when(sample.getType()).thenReturn(material);
        when(sample.isSimilar(display)).thenReturn(true);
        when(sample.isSimilar(carried)).thenReturn(true);
        when(other.getType()).thenReturn(material);
        var group = mock(PlacedStack.class);
        when(group.items()).thenReturn(List.of(sample, other, sample));
        when(group.showsSupplies()).thenReturn(true);
        when(plugin.aimedDisplay(viewer)).thenReturn(group);
        components.when(() -> ItemComponents.customName(other)).thenReturn(Component.text("Other\nkind")
                .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/bad")));
        when(viewer.getInventory().getStorageContents()).thenReturn(new ItemStack[]{carried});
        when(carried.getAmount()).thenReturn(1);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(viewer));
            search.refresh();
        }
        var plain = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText();
        var reply = search.locate(viewer, true);
        assertEquals("Need 1 × item.minecraft.emerald · Left slot · S · 3 blocks · 1 above\n"
                + "Need 1 × Other kind · No visible shelf\nMaterials only · [Copy missing] [Copy set]", plain.serialize(reply));
        var actions = reply.children().getLast().children();
        assertEquals(net.kyori.adventure.text.event.ClickEvent.copyToClipboard("?2x =emerald"), actions.getFirst().clickEvent());
        assertEquals(net.kyori.adventure.text.event.ClickEvent.copyToClipboard("?3x =emerald"), actions.getLast().clickEvent());
        assertFalse(reply.toString().contains("/bad"));
        when(storage.isLocked()).thenReturn(true);
        when(carried.getAmount()).thenReturn(0);
        assertEquals("Need 2 × item.minecraft.emerald · No visible shelf\n"
                + "Need 1 × Other kind · No visible shelf\nMaterials only · [Copy set]", plain.serialize(search.locate(viewer, true)));
        when(carried.getAmount()).thenReturn(2);
        var offhand = viewer.getInventory().getItemInOffHand();
        when(other.isSimilar(offhand)).thenReturn(true);
        when(viewer.getInventory().getItemInOffHand().getAmount()).thenReturn(1);
        assertEquals("You have a complete set for this display.\nMaterials only · [Copy set]",
                plain.serialize(search.locate(viewer, true)));
        verify(storage, never()).getInventory();
        verify(viewer, never()).spawnParticle(any(), any(Location.class), anyInt(), anyDouble(), anyDouble(), anyDouble(), anyDouble());
    }

    @Test
    void absentHiddenAndUnsupportedDisplaysNeverLeadToInventoryChecks() {
        var search = new ShelfUpdates(plugin, 0, true);
        var held = searchWithCompass();
        when(held.isEmpty()).thenReturn(true);
        var group = mock(PlacedStack.class);
        var item = mock(ItemStack.class);
        when(plugin.aimedDisplay(viewer)).thenReturn(null, group, group);
        when(group.showsSupplies()).thenReturn(false, true);
        when(group.items()).thenReturn(List.of(item));
        components.when(() -> ItemComponents.hidesName(item)).thenReturn(true);
        for (int i = 0; i < 3; i++) {
            assertEquals(Component.text("Aim at a tabletop arrangement or hold a shopping list.", NamedTextColor.GRAY),
                    search.locate(viewer, true));
        }
        verify(viewer.getInventory(), never()).getStorageContents();
        verify(item, never()).getType();
        verify(item, never()).isSimilar(any());
    }

    @Test
    void requestDirectionsRequireAVisibleRequestAndAnUnlockedShelf() {
        var search = new ShelfUpdates(plugin, 0, true);
        search.track(first);
        var storage = publicStorage();
        assertEquals(Component.text("Aim at a player requesting supplies within five blocks.", NamedTextColor.GRAY),
                search.locateRequest(viewer));
        var data = (org.bukkit.block.data.type.Shelf) live.getBlockData();
        when(data.getFacing()).thenReturn(BlockFace.NORTH);
        when(viewer.getLocation()).thenReturn(new Location(world, -1.5, 63, 2));
        when(viewer.getEyeLocation()).thenReturn(new Location(world, -1.5, 65, 2));
        var material = mock(Material.class);
        when(material.translationKey()).thenReturn("block.minecraft.oak_log");
        when(display.getType()).thenReturn(material);
        when(plugin.requestedSupply(viewer)).thenReturn(ShelfSearch.request(material));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(viewer));
            search.refresh();
        }
        assertEquals(Component.translatable("block.minecraft.oak_log", NamedTextColor.GREEN)
                .append(Component.text(" · Left slot · S · 3 blocks · 1 above", NamedTextColor.WHITE)), search.locateRequest(viewer));
        when(storage.isLocked()).thenReturn(true);
        assertEquals(Component.text("No matching shelf previews in sight within 12 blocks.", NamedTextColor.GRAY),
                search.locateRequest(viewer));
        verify(viewer, never()).getInventory();
        verify(storage, never()).getInventory();
    }

    @Test
    void aTypedSearchListsThreeSlotsInDistanceOrderWithoutReadingEitherInventory() {
        var search = new ShelfUpdates(plugin, 0, true);
        search.track(first);
        search.track(second);
        when(viewer.getLocation()).thenReturn(new Location(world, -1.5, 63, 2));
        when(viewer.getEyeLocation()).thenReturn(new Location(world, -1.5, 65, 2));
        var data = (org.bukkit.block.data.type.Shelf) live.getBlockData();
        when(data.getFacing()).thenReturn(BlockFace.NORTH);
        var material = mock(Material.class);
        when(material.translationKey()).thenReturn("block.minecraft.oak_log");
        when(material.name()).thenReturn(Material.OAK_LOG.name());
        when(material.ordinal()).thenReturn(Material.OAK_LOG.ordinal());
        when(display.getType()).thenReturn(material);
        when(plugin.shelfPreview(live)).thenReturn(List.of(display, display, display));
        var storage = publicStorage();
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(viewer));
            search.refresh();
        }
        var lines = List.of("Middle", "Right", "Left").stream().map(slot ->
                Component.translatable("block.minecraft.oak_log", NamedTextColor.GREEN)
                        .append(Component.text(" · " + slot + " slot · S · 3 blocks · 1 above", NamedTextColor.WHITE))).toList();
        assertEquals(Component.join(JoinConfiguration.newlines(), lines), search.find(viewer, "oak log"));
        verify(world, times(3)).rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false));
        assertEquals(Component.text("No matching shelf previews in sight within 12 blocks.", NamedTextColor.GRAY),
                search.find(viewer, "=log"));
        assertEquals(Component.join(JoinConfiguration.newlines(), lines), search.find(viewer, "=oak_log"));
        when(storage.isLocked()).thenReturn(true);
        assertEquals(Component.text("No matching shelf previews in sight within 12 blocks.", NamedTextColor.GRAY),
                search.find(viewer, "oak_log"));
        verify(storage, never()).getInventory();
        verify(viewer, never()).getInventory();
        verify(plugin, never()).shelfStock(any(), any(), anyInt());
    }

    @Test
    void emptyTypedSearchAndUnavailablePlayersNeverScanPreviews() {
        var search = new ShelfUpdates(plugin, 0, true);
        assertEquals(Component.text("Enter a material or custom name to search for.", NamedTextColor.GRAY),
                search.find(viewer, "_"));
        when(viewer.isDead()).thenReturn(true);
        assertEquals(Component.text("Respawn to search nearby shelves.", NamedTextColor.GRAY), search.find(viewer, "apple"));
        HologramGroup.HOVER.setHidden(viewer, true);
        try {
            assertEquals(Component.text("Show hover labels to use the shelf finder.", NamedTextColor.GRAY),
                    search.find(viewer, "apple"));
        } finally {
            HologramGroup.HOVER.setHidden(viewer, false);
        }
        verify(viewer, never()).getEyeLocation();
        verify(viewer, never()).getInventory();
    }

    @Test
    void textSearchDistinguishesHiddenHoverEmptySamplesAndFinishedLists() {
        var search = new ShelfUpdates(plugin, 0, true);
        var held = searchWithCompass();
        HologramGroup.HOVER.setHidden(viewer, true);
        try {
            assertEquals(Component.text("Show hover labels to use the shelf finder.", NamedTextColor.GRAY),
                    search.locate(viewer, false));
        } finally {
            HologramGroup.HOVER.setHidden(viewer, false);
        }
        when(held.isEmpty()).thenReturn(true, false);
        assertEquals(Component.text("Hold a sample or a shopping list in your main hand.", NamedTextColor.GRAY),
                search.locate(viewer, false));
        assertEquals(Component.text("Hold a book and quill with a shopping list on page one.", NamedTextColor.GRAY),
                search.locate(viewer, true));
        var draft = mock(WritableBookContent.class);
        when(held.getType()).thenReturn(Material.WRITABLE_BOOK);
        components.when(() -> ItemComponents.draft(held)).thenReturn(draft);
        when(draft.pages()).thenReturn(List.of(Filtered.of("?64x stone", null)));
        when(display.getType()).thenReturn(Material.STONE);
        when(display.getAmount()).thenReturn(64, 63);
        when(viewer.getInventory().getStorageContents()).thenReturn(new ItemStack[]{held, display});
        assertEquals(Component.text("All shopping list items are on hand.", NamedTextColor.GREEN), search.locate(viewer, true));
        assertEquals(Component.text("No matching shelf previews in sight within 12 blocks.", NamedTextColor.GRAY),
                search.locate(viewer, true));
    }

    @Test
    void menuUsesFilteredRowsAcrossPagesAndNeverPutsBookTextInCommands() {
        var hand = searchWithCompass();
        var inventory = viewer.getInventory();
        when(hand.getType()).thenReturn(Material.WRITABLE_BOOK);
        var draft = mock(WritableBookContent.class);
        components.when(() -> ItemComponents.draft(hand)).thenReturn(draft);
        when(viewer.getClientOption(com.destroystokyo.paper.ClientOption.TEXT_FILTERING_ENABLED)).thenReturn(true);
        when(draft.pages()).thenReturn(List.of(Filtered.of("?private", "?writable_book\n?=stone\n+page"),
                Filtered.of("?private 2", "?=stone\n?8x backup axe")));
        var axe = mock(ItemStack.class);
        when(axe.getType()).thenReturn(Material.IRON_AXE);
        when(axe.getAmount()).thenReturn(3);
        components.when(() -> ItemComponents.customName(axe)).thenReturn(Component.text("backup AXE"));
        when(display.getType()).thenReturn(Material.STONE);
        when(display.getAmount()).thenReturn(4);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{hand, display, axe});
        var plain = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText();
        var result = updates.locateList(viewer, "alias", 0, false, false);
        assertEquals("On hand · 1/3 [Refresh]\n1. writable book × 0 [Shelf]\n2. =stone × 4 [Shelf]\n3. backup axe × 3/8 [Shelf]",
                plain.serialize(result));
        assertEquals(net.kyori.adventure.text.event.ClickEvent.runCommand("/alias locate list"), result.children().getFirst().clickEvent());
        var buttons = result.children().getLast().children().stream().map(Component::clickEvent)
                .filter(java.util.Objects::nonNull).toList();
        assertEquals(List.of(1, 2, 3).stream().map(i ->
                net.kyori.adventure.text.event.ClickEvent.runCommand("/alias locate list " + i)).toList(), buttons);
        verify(viewer, never()).getEyeLocation();
        when(draft.pages()).thenReturn(List.of(Filtered.of("?apple", null)));
        assertTrue(plain.serialize(updates.locateList(viewer, "alias", 2, false, false)).contains("missing from the current list"));
        when(hand.getType()).thenReturn(Material.STICK);
        assertTrue(plain.serialize(updates.locateList(viewer, "alias", 1, false, false)).contains("book and quill"));
    }

    @Test
    void listSelectionRechecksExactMaterialCurrentStockAndShelfVisibility() {
        var hand = searchWithCompass();
        when(hand.getType()).thenReturn(Material.WRITABLE_BOOK);
        var draft = mock(WritableBookContent.class);
        components.when(() -> ItemComponents.draft(hand)).thenReturn(draft);
        when(draft.pages()).thenReturn(List.of(Filtered.of("?=log\n?16x =oak_log", null)));
        when(viewer.getLocation()).thenReturn(new Location(world, -1.5, 63, 2));
        var material = mock(Material.class);
        when(material.translationKey()).thenReturn("block.minecraft.oak_log");
        when(material.name()).thenReturn(Material.OAK_LOG.name());
        when(material.ordinal()).thenReturn(Material.OAK_LOG.ordinal());
        when(display.getType()).thenReturn(material);
        when(display.getAmount()).thenReturn(7, 16);
        when(viewer.getInventory().getStorageContents()).thenReturn(new ItemStack[]{hand, display});
        var storage = publicStorage();
        updates.refresh();
        var plain = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText();
        assertTrue(plain.serialize(updates.locateList(viewer, "lv", 1, false, true)).contains("No matching"));
        var detail = updates.locateList(viewer, "lv", 2, false, true);
        assertEquals("=oak log × 7/16 [List]\nblock.minecraft.oak_log · Left slot · S · 3 blocks · 1 above",
                plain.serialize(detail));
        assertEquals(net.kyori.adventure.text.event.ClickEvent.runCommand("/lv locate list"), detail.children().get(1).clickEvent());
        when(storage.isLocked()).thenReturn(true);
        assertTrue(plain.serialize(updates.locateList(viewer, "lv", 2, false, true)).startsWith("=oak log × 16/16 [List]\nNo matching"));
        verify(storage, never()).getInventory();
        verify(viewer, never()).sendMessage(any(Component.class));
    }

    @Test
    void packedButtonsRequireBothStorageAndActivityAndDoNotSearchAnyShelves() {
        var plain = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText();
        assertTrue(plain.serialize(updates.locateList(viewer, "lv", 1, true, false)).contains("require carried storage"));
        HologramGroup.ACTIVITY.setHidden(viewer, true);
        try {
            assertTrue(plain.serialize(updates.locateList(viewer, "lv", 1, true, true)).contains("visible activity"));
            verify(viewer, never()).getInventory();
            var hand = searchWithCompass();
            when(hand.getType()).thenReturn(Material.WRITABLE_BOOK);
            when(viewer.getInventory().getStorageContents()).thenReturn(new ItemStack[]{hand});
            var draft = mock(WritableBookContent.class);
            components.when(() -> ItemComponents.draft(hand)).thenReturn(draft);
            when(draft.pages()).thenReturn(List.of(Filtered.of("?iron\n?3x =stone", null)));
            assertFalse(plain.serialize(updates.locateList(viewer, "lv", 0, false, true)).contains("Packed"));
        } finally {
            HologramGroup.ACTIVITY.setHidden(viewer, false);
        }
        var menu = updates.locateList(viewer, "lv", 0, false, true);
        assertEquals(net.kyori.adventure.text.event.ClickEvent.runCommand("/lv locate list 2 packed"),
                menu.children().getLast().children().getLast().clickEvent());
        var text = plain.serialize(updates.locateList(viewer, "lv", 2, true, true));
        assertEquals("=stone [List]\nRequested × 3\nLoose 0 · Packed 0 · Need 3", text);
        verify(viewer, never()).getEyeLocation();
    }

    @Test
    void hiddenAndDeadReadersNeverOpenTheListOrScanTheirInventory() {
        HologramGroup.HOVER.setHidden(viewer, true);
        try {
            assertEquals(Component.text("Show hover labels to use the shelf finder.", NamedTextColor.GRAY),
                    updates.locateList(viewer, "lv", 0, false, true));
        } finally {
            HologramGroup.HOVER.setHidden(viewer, false);
        }
        when(viewer.isDead()).thenReturn(true);
        assertEquals(Component.text("Respawn to search nearby shelves.", NamedTextColor.GRAY), updates.locateList(viewer, "lv", 1, false, true));
        verify(viewer, never()).getInventory();
    }

    @Test
    void shoppingListsCanMatchMultipleSlotsWithoutTouchingStorageOrRevealingHiddenItems() {
        var search = new ShelfUpdates(plugin, 0, true);
        search.track(first);
        var held = searchWithCompass();
        var list = mock(WritableBookContent.class);
        when(held.getType()).thenReturn(Material.WRITABLE_BOOK);
        components.when(() -> ItemComponents.draft(held)).thenReturn(list);
        when(list.pages()).thenReturn(List.of(Filtered.of("Reminder\n?64x iron INGOT\n?backup pick", null)))
                .thenReturn(List.of(Filtered.of("?coal", null)));
        when(display.getType()).thenReturn(Material.IRON_INGOT);
        var tool = mock(ItemStack.class);
        when(tool.getType()).thenReturn(Material.DIAMOND_PICKAXE);
        components.when(() -> ItemComponents.customName(tool)).thenReturn(Component.text("Backup ").append(Component.text("Pickaxe")));
        var hidden = mock(ItemStack.class);
        when(hidden.getType()).thenReturn(Material.IRON_INGOT);
        components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
        when(plugin.shelfPreview(live)).thenReturn(List.of(display, tool, hidden));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(viewer));
            search.refresh();
            for (int slot = 0; slot <= 1; slot++) {
                verify(viewer).spawnParticle(Particle.HAPPY_VILLAGER, ShelfUpdates.slotAnchor(first, BlockFace.NORTH, slot),
                        2, .04, .04, .04, 0);
            }
            search.refresh();
            verify(viewer, times(2)).spawnParticle(eq(Particle.HAPPY_VILLAGER), any(Location.class),
                    anyInt(), anyDouble(), anyDouble(), anyDouble(), anyDouble());
            verify(world, times(2)).rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false));
            verify(live, never()).getInventory();
            verify(held, never()).isSimilar(any());
            components.verify(() -> ItemComponents.customName(hidden), never());
            verify(held, never()).getItemMeta();
            verify(held, never()).setItemMeta(any());
            verify(viewer, never()).sendMessage(any(Component.class));
        }
    }

    @Test
    void searchesReuseOnlyTheCurrentDetachedPageAcrossPlayersAndRepairResends() {
        var search = new ShelfUpdates(plugin, 0, true);
        search.track(first);
        var sample = searchWithCompass();
        when(waiting.isChunkSent(Chunk.getChunkKey(-1, 0))).thenReturn(true);
        when(waiting.getInventory()).thenAnswer(call -> viewer.getInventory());
        when(waiting.isSneaking()).thenReturn(true);
        when(waiting.getEyeLocation()).thenAnswer(call -> viewer.getEyeLocation());
        when(display.getType()).thenReturn(Material.PAPER);
        components.when(() -> ItemComponents.customName(display)).thenReturn(Component.text("Backup plan"));
        var draft = mock(WritableBookContent.class);
        components.when(() -> ItemComponents.draft(sample)).thenReturn(draft);
        when(draft.pages()).thenReturn(List.of(Filtered.of("?backup", null)));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(viewer, waiting));
            search.refresh(); // Exact samples should never need plain-text names.
            components.verify(() -> ItemComponents.customName(display), never());
            when(sample.getType()).thenReturn(Material.WRITABLE_BOOK);
            when(draft.pages()).thenReturn(List.of(Filtered.of("?=paper", null)));
            for (int i = 0; i < 5; i++) search.refresh();
            components.verify(() -> ItemComponents.customName(display), never());
            when(draft.pages()).thenReturn(List.of(Filtered.of("?backup", null)));
            for (int i = 0; i < 16; i++) search.refresh();
            components.verify(() -> ItemComponents.customName(display));
            var point = ShelfUpdates.slotAnchor(first, BlockFace.NORTH, 0);
            for (var builder : List.of(viewer, waiting)) {
                verify(builder, times(22)).spawnParticle(Particle.HAPPY_VILLAGER, point, 2, .04, .04, .04, 0);
            }
            var replacement = mock(ItemStack.class);
            when(replacement.getType()).thenReturn(Material.PAPER);
            components.when(() -> ItemComponents.customName(replacement)).thenReturn(Component.text("Plans"));
            when(plugin.shelfPreview(live)).thenReturn(List.of(replacement));
            search.refresh();
            components.verify(() -> ItemComponents.customName(replacement));
            search.invalidate(block);
            components.when(() -> ItemComponents.hidesName(replacement)).thenReturn(true);
            when(draft.pages()).thenReturn(List.of(Filtered.of("?plans", null)));
            search.refresh();
            search.refresh();
            components.verify(() -> ItemComponents.customName(replacement));
            components.verify(() -> ItemComponents.hidesName(replacement), times(2));
            verify(world, times(44)).rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false));
        }
    }

    @Test
    void anOffhandRecoveryCompassMarksOnlyMissingTabletopPiecesUntilTheSetIsComplete() {
        var search = new ShelfUpdates(plugin, 0, true);
        search.track(first);
        var empty = searchWithCompass();
        when(empty.isEmpty()).thenReturn(true);
        var inventory = viewer.getInventory();
        when(inventory.getItemInOffHand().getType()).thenReturn(Material.RECOVERY_COMPASS);
        var pattern = mock(PlacedStack.class);
        var red = mock(ItemStack.class);
        var blue = mock(ItemStack.class);
        var stock = mock(ItemStack.class);
        var blueSlot = mock(ItemStack.class);
        var other = mock(ItemStack.class);
        when(blue.isSimilar(blueSlot)).thenReturn(true);
        when(red.isSimilar(display)).thenReturn(true);
        when(red.isSimilar(stock)).thenReturn(true);
        when(pattern.showsSupplies()).thenReturn(true);
        when(pattern.items()).thenReturn(List.of(red, red, blue));
        when(plugin.aimedDisplay(viewer)).thenReturn(pattern);
        when(plugin.shelfPreview(live)).thenReturn(List.of(display, other, blueSlot));
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{stock});
        when(stock.getAmount()).thenReturn(1);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(viewer));
            search.refresh();
            when(stock.getAmount()).thenReturn(2);
            search.refresh();
            when(blueSlot.getAmount()).thenReturn(1);
            when(inventory.getStorageContents()).thenReturn(new ItemStack[]{stock, blueSlot});
            search.refresh();
            when(inventory.getStorageContents()).thenReturn(new ItemStack[0]);
            components.when(() -> ItemComponents.hidesName(red)).thenReturn(true);
            search.refresh();
            when(plugin.aimedDisplay(viewer)).thenReturn(null);
            search.refresh();
        }
        verify(viewer).spawnParticle(Particle.HAPPY_VILLAGER,
                ShelfUpdates.slotAnchor(first, BlockFace.NORTH, 0), 2, .04, .04, .04, 0);
        verify(viewer, times(2)).spawnParticle(Particle.HAPPY_VILLAGER,
                ShelfUpdates.slotAnchor(first, BlockFace.NORTH, 2), 2, .04, .04, .04, 0);
        verify(inventory, times(3)).getStorageContents();
        verify(world, times(3)).rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false));
        verify(plugin, never()).requestedSupply(any());
        verify(viewer, never()).sendMessage(any(Component.class));
    }

    @Test
    void aRecoveryCompassTracksOnlyUnfinishedLinesAndUpdatesAsSuppliesChange() {
        var search = new ShelfUpdates(plugin, 0, true);
        search.track(first);
        var list = searchWithCompass();
        var inventory = viewer.getInventory();
        var compass = inventory.getItemInOffHand();
        when(compass.getType()).thenReturn(Material.RECOVERY_COMPASS);
        when(list.getType()).thenReturn(Material.WRITABLE_BOOK);
        var draft = mock(WritableBookContent.class);
        components.when(() -> ItemComponents.draft(list)).thenReturn(draft);
        when(draft.pages()).thenReturn(List.of(Filtered.of("?64x iron ingot\n?apple", null)));
        var carried = mock(ItemStack.class);
        when(carried.getType()).thenReturn(Material.IRON_INGOT);
        when(carried.getAmount()).thenReturn(63, 64, 0);
        var apple = mock(ItemStack.class);
        when(apple.getType()).thenReturn(Material.APPLE);
        when(apple.getAmount()).thenReturn(1);
        when(display.getType()).thenReturn(Material.IRON_INGOT);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{list, apple, null, carried});
        when(plugin.shelfPreview(live)).thenReturn(List.of(display, apple, list));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(viewer));
            search.refresh();
            verify(viewer).spawnParticle(Particle.HAPPY_VILLAGER, ShelfUpdates.slotAnchor(first, BlockFace.NORTH, 0),
                    2, .04, .04, .04, 0);
            search.refresh();
            verify(world).rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false));
            search.refresh();
            verify(world, times(2)).rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false));
            verify(list, never()).isSimilar(any());
            when(compass.getType()).thenReturn(Material.COMPASS);
            search.refresh();
            verify(world, times(4)).rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false));
            verify(viewer, times(4)).spawnParticle(eq(Particle.HAPPY_VILLAGER), any(Location.class),
                    anyInt(), anyDouble(), anyDouble(), anyDouble(), anyDouble());
            verify(inventory, times(3)).getStorageContents();
            verify(live, never()).getInventory();
            verify(compass, never()).setAmount(anyInt());
        }
    }

    @Test
    void aRecoveryCompassNeverTreatsTheShoppingBookOrAnOrdinaryItemAsASample() {
        var search = new ShelfUpdates(plugin, 0, true);
        search.track(first);
        var sample = searchWithCompass();
        var inventory = viewer.getInventory();
        when(inventory.getItemInOffHand().getType()).thenReturn(Material.RECOVERY_COMPASS);
        var draft = mock(WritableBookContent.class);
        components.when(() -> ItemComponents.draft(sample)).thenReturn(draft);
        when(draft.pages()).thenReturn(List.of(Filtered.of("notes", null)));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(viewer));
            for (var type : List.of(Material.STONE, Material.WRITTEN_BOOK, Material.WRITABLE_BOOK)) {
                when(sample.getType()).thenReturn(type);
                search.refresh();
            }
            verify(sample, never()).isSimilar(any());
            verify(inventory, never()).getStorageContents();
            verify(world, never()).rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean());
        }
    }

    @Test
    void skipsHiddenToolsHiddenHoverPreferencesStaleChunksAndObstructions() {
        var search = new ShelfUpdates(plugin, 0, true);
        search.track(first);
        var sample = searchWithCompass();
        components.when(() -> ItemComponents.hidesName(sample)).thenReturn(true, false);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(viewer));
            search.refresh();
            HologramGroup.HOVER.setHidden(viewer, true);
            search.refresh();
            HologramGroup.HOVER.setHidden(viewer, false);
            when(viewer.isChunkSent(anyLong())).thenReturn(false, true);
            search.refresh();
            when(viewer.getEyeLocation()).thenReturn(new Location(world, -1.5, 65, 6),
                    new Location(world, -1.5, 85, 2), new Location(world, -1.5, 65, 2));
            search.refresh();
            search.refresh();
            verify(world, never()).rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean());
            when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false)))
                    .thenReturn(new RayTraceResult(new Vector(-1.5, 65, 3)));
            search.refresh();
            verify(world).rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false));
            verify(viewer, never()).spawnParticle(any(), any(Location.class), anyInt(), anyDouble(), anyDouble(),
                    anyDouble(), anyDouble());
        } finally {
            HologramGroup.clear();
        }
    }

    @ParameterizedTest
    @EnumSource(value = BlockFace.class, names = {"NORTH", "SOUTH", "EAST", "WEST"})
    void checksTheShelfFaceBeforeInspectingPreviewMetadata(BlockFace face) {
        var search = new ShelfUpdates(plugin, 0, true);
        search.track(first);
        var held = searchWithCompass();
        var list = mock(WritableBookContent.class);
        when(held.getType()).thenReturn(Material.WRITABLE_BOOK);
        components.when(() -> ItemComponents.draft(held)).thenReturn(list);
        when(list.pages()).thenReturn(List.of(Filtered.of("?iron", null)));
        when(display.getType()).thenReturn(Material.IRON_INGOT);
        var data = (org.bukkit.block.data.type.Shelf) live.getBlockData();
        when(data.getFacing()).thenReturn(face);
        Location middle = ShelfUpdates.slotAnchor(first, face, 1);
        when(viewer.getEyeLocation()).thenReturn(middle.clone().subtract(face.getDirection()),
                middle.clone().add(face.getDirection().multiply(.1)));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(viewer));
            search.refresh();
            components.verify(() -> ItemComponents.hidesName(display), never());
            verify(display, never()).getType();
            search.refresh();
            components.verify(() -> ItemComponents.hidesName(display));
            verify(viewer).spawnParticle(Particle.HAPPY_VILLAGER, ShelfUpdates.slotAnchor(first, face, 0), 2, .04, .04, .04, 0);
        }
    }

    @Test
    void capsTracesInDenseStorageAndStopsWhenTheCompassIsMoved() {
        var search = new ShelfUpdates(plugin, 0, true);
        searchWithCompass();
        for (int y = 58; y < 75; y++) search.track(new Location(world, -2, y, 5));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(viewer));
            search.refresh();
            when(viewer.getInventory().getItemInOffHand().getType()).thenReturn(Material.SHIELD);
            search.refresh();
            verify(world, times(12)).rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false));
            verify(viewer, times(12)).spawnParticle(eq(Particle.HAPPY_VILLAGER), any(Location.class),
                    eq(2), anyDouble(), anyDouble(), anyDouble(), anyDouble());
        }
    }

    @Test
    void usesServerTicksAndAvoidsIntegerOverflowForLongPageDurations() {
        for (int seconds : List.of(-1, 0, Integer.MAX_VALUE)) {
            var fixed = new ShelfUpdates(plugin, seconds, false);
            for (int i = 0; i < 10; i++) fixed.refresh();
            assertEquals(0, fixed.page());
        }
        var rotating = new ShelfUpdates(plugin, 2, false);
        assertEquals(0, rotating.page());
        for (int i = 0; i < 14; i++) {
            rotating.refresh();
            assertEquals(i / 4, rotating.page());
        }
    }

    @Test
    void discoversExistingShelvesAndRestoresRealContentsOnShutdown() {
        var manager = mock(PluginManager.class);
        var scheduler = mock(BukkitScheduler.class);
        var config = mock(FileConfiguration.class);
        when(config.getBoolean("shelves", true)).thenReturn(true);
        when(plugin.getConfig()).thenReturn(config);
        doCallRealMethod().when(plugin).onEnable();
        doCallRealMethod().when(plugin).onDisable();
        var chunk = mock(Chunk.class);
        when(world.getLoadedChunks()).thenReturn(new Chunk[]{chunk});
        when(chunk.getTileEntities(false)).thenReturn(new Shelf[]{live});
        when(live.getLocation()).thenReturn(first);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getPluginManager).thenReturn(manager);
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
            bukkit.when(Bukkit::getWorlds).thenReturn(List.of(world));
            plugin.onEnable();
            verify(manager).registerEvents(isA(ShelfUpdates.class), same(plugin));
            var task = ArgumentCaptor.forClass(Runnable.class);
            verify(scheduler).runTaskTimer(same(plugin), task.capture(), eq(1L), eq(10L));
            task.getValue().run();
            verify(viewer).sendBlockUpdate(first, outgoing);
            plugin.onDisable();
            task.getValue().run();
            verify(viewer, times(2)).sendBlockUpdate(first, outgoing);
            verify(snapshot).setItem(0, display);
            verify(plugin).shelfPreview(live);
        }
    }

    @Test
    void looksUpViewersOncePerChunkAndOnlyChangesSnapshots() {
        updates.track(second);
        updates.refresh();
        verify(world).getPlayersSeeingChunk(-1, 0);
        verify(world, never()).getPlayers();
        verify(viewer).isChunkSent(Chunk.getChunkKey(-1, 0));
        verify(viewer).sendBlockUpdate(first, outgoing);
        verify(viewer).sendBlockUpdate(second, outgoing);
        verify(waiting, never()).sendBlockUpdate(any(), any());
        verify(snapshot, times(2)).setItem(0, display);
        verify(live, never()).getSnapshotInventory();
        verify(outgoing, never()).getInventory();
    }

    @Test
    void checksEveryPassButSerializesStablePreviewsOnlyForPeriodicRepairs() {
        updates.refresh();
        for (int i = 0; i < 100; i++) updates.refresh();
        verify(plugin, times(101)).shelfPreview(live);
        verify(block, times(11)).getState();
        verify(viewer, times(11)).sendBlockUpdate(first, outgoing);
    }

    @Test
    void sendsItemAndPowerChangesAndClearsThePreviewOnceWhenAccessIsLost() {
        updates.refresh();
        ItemStack changed = mock(ItemStack.class);
        when(plugin.shelfPreview(live)).thenReturn(List.of(changed));
        updates.refresh();
        when(live.getBlockData()).thenReturn(mock(org.bukkit.block.data.type.Shelf.class));
        updates.refresh();
        when(plugin.shelfPreview(live)).thenReturn(List.of());
        for (int i = 0; i < 12; i++) updates.refresh();
        verify(viewer, times(4)).sendBlockUpdate(first, outgoing);
        verify(snapshot).setItem(0, display);
        verify(snapshot, times(2)).setItem(0, changed);
        verify(outgoing, times(3)).getSnapshotInventory();
    }

    @Test
    void sendsToNewAndReloadingClientsAndKeepsTheExistingViewer() {
        // The real shelf needs no periodic repairs, so every packet here represents a new audience.
        when(plugin.shelfPreview(live)).thenReturn(List.of());
        updates.refresh();
        when(waiting.isChunkSent(anyLong())).thenReturn(true);
        updates.refresh();
        updates.refresh();
        verify(viewer).sendBlockUpdate(first, outgoing);
        verify(waiting).sendBlockUpdate(first, outgoing);
        var chunk = mock(Chunk.class);
        when(chunk.getWorld()).thenReturn(world);
        when(chunk.getX()).thenReturn(-1);
        updates.chunkSent(new PlayerChunkLoadEvent(chunk, viewer));
        updates.refresh();
        verify(viewer, times(2)).sendBlockUpdate(first, outgoing);
        verify(waiting).sendBlockUpdate(first, outgoing);
        updates.forgetViewer(waiting.getUniqueId());
        updates.refresh();
        verify(waiting, times(2)).sendBlockUpdate(first, outgoing);
        updates.unload(chunk);
        updates.refresh();
        verify(world, times(5)).getPlayersSeeingChunk(-1, 0);
    }

    @Test
    void aClientReplacingAnotherBetweenRefreshesReceivesTheCurrentPreview() {
        updates.refresh();
        when(world.getPlayersSeeingChunk(-1, 0)).thenReturn(List.of(waiting));
        when(waiting.isChunkSent(anyLong())).thenReturn(true);
        updates.refresh();
        verify(viewer).sendBlockUpdate(first, outgoing);
        verify(waiting).sendBlockUpdate(first, outgoing);
        verify(snapshot, times(2)).setItem(0, display);
    }

    @Test
    void reusedListsKeepChunkAudiencesSeparateWhenViewersSwapOrLeave() {
        var other = new Location(world, 2, 68, 5);
        updates.track(other);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(waiting.isChunkSent(anyLong())).thenReturn(true);
        when(viewer.isChunkSent(Chunk.getChunkKey(0, 0))).thenReturn(true);
        when(world.getPlayersSeeingChunk(-1, 0)).thenReturn(List.of(viewer)).thenReturn(List.of(waiting))
                .thenReturn(List.of()).thenReturn(List.of(waiting));
        when(world.getPlayersSeeingChunk(0, 0)).thenReturn(List.of(waiting)).thenReturn(List.of(viewer));
        when(live.getLocation()).thenReturn(first);
        updates.refresh();
        assertSame(display, updates.shown(viewer, live, 0));
        assertNull(updates.shown(waiting, live, 0));
        verify(viewer, never()).sendBlockUpdate(eq(other), any());
        verify(waiting, never()).sendBlockUpdate(eq(first), any());
        updates.refresh();
        assertNull(updates.shown(viewer, live, 0));
        assertSame(display, updates.shown(waiting, live, 0));
        clearInvocations(viewer, waiting);
        updates.refresh();
        assertNull(updates.shown(waiting, live, 0));
        verify(waiting, never()).sendBlockUpdate(any(), any());
        updates.refresh();
        verify(waiting).sendBlockUpdate(first, outgoing);
        verify(viewer, never()).sendBlockUpdate(eq(first), any());
        verify(waiting, never()).sendBlockUpdate(eq(other), any());
        assertSame(display, updates.shown(waiting, live, 0));
    }

    @Test
    void skipsUnwatchedReadsAndRestoresRealContentsOnDisable() {
        updates.track(second);
        when(world.getPlayersSeeingChunk(-1, 0)).thenReturn(List.of(waiting)).thenReturn(List.of(viewer));
        updates.refresh();
        verify(world, never()).getBlockAt(any(Location.class));
        updates.disable();
        updates.refresh();
        verify(viewer, times(2)).sendBlockUpdate(any(), same(outgoing));
        verifyNoInteractions(plugin, snapshot);
    }

    @Test
    void removesUnloadedAndReplacedShelvesAndPreservesOccupiedSlots() {
        updates.track(second);
        updates.track(new Location(world, 0, 64, 5));
        Block removed = mock(Block.class);
        when(world.getBlockAt(second)).thenReturn(removed);
        when(plugin.shelfPreview(live)).thenReturn(List.of());
        updates.refresh();
        updates.refresh();
        verify(world, never()).getPlayersSeeingChunk(0, 0);
        verify(removed).getState(false);
        verify(viewer).sendBlockUpdate(first, outgoing);
        updates.invalidate(block);
        updates.refresh();
        updates.unload(world);
        updates.refresh();
        verify(viewer, times(2)).sendBlockUpdate(first, outgoing);
        verifyNoInteractions(snapshot);
    }
}
