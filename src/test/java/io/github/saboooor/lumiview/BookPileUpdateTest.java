package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.saboooor.lumiview.PlacedItems.Position;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockSupport;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentMatchers;
import org.mockito.MockedStatic;

class BookPileUpdateTest {
    private final World world = mock(World.class);
    private final Position position = new Position(UUID.randomUUID(), 1, 68, 2);
    private final List<BlockDisplay> displays = new ArrayList<>();
    private final List<Interaction> hitboxes = new ArrayList<>();
    private final LumiViewPlugin plugin = mock(LumiViewPlugin.class);
    private PlacedItems items;
    private MockedStatic<Bukkit> bukkit;
    private int failAt = -1;
    private int cancelAt = -1;
    private Runnable onNextSpawn;

    @BeforeEach
    void setUp(@TempDir File folder) {
        when(plugin.namespace()).thenReturn("lumiview");
        when(plugin.getDataFolder()).thenReturn(folder);
        when(plugin.getLogger()).thenReturn(mock(Logger.class));
        items = new PlacedItems(plugin);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.spawn(any(Location.class), eq(BlockDisplay.class), ArgumentMatchers.<Consumer<BlockDisplay>>any()))
                .thenAnswer(call -> {
                    if (displays.size() == failAt) throw new IllegalStateException("Spawn cancelled");
                    BlockDisplay display = mock(BlockDisplay.class);
                    boolean cancelled = displays.size() == cancelAt;
                    when(display.isDead()).thenReturn(cancelled);
                    when(display.isValid()).thenReturn(!cancelled);
                    displays.add(display);
                    if (onNextSpawn != null) {
                        Runnable callback = onNextSpawn;
                        onNextSpawn = null;
                        callback.run();
                    }
                    return display;
                });
        when(world.spawn(any(Location.class), eq(Interaction.class), ArgumentMatchers.<Consumer<Interaction>>any()))
                .thenAnswer(call -> {
                    Interaction hitbox = mock(Interaction.class);
                    when(hitbox.isValid()).thenReturn(true);
                    when(hitbox.getUniqueId()).thenReturn(UUID.randomUUID());
                    when(hitbox.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
                    call.<Consumer<Interaction>>getArgument(2).accept(hitbox);
                    hitboxes.add(hitbox);
                    return hitbox;
                });
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(() -> Bukkit.getWorld(position.world())).thenReturn(world);
    }

    @AfterEach
    void tearDown() {
        bukkit.close();
    }

    private ItemStack book(Material material) {
        ItemStack item = mock(ItemStack.class);
        when(item.getType()).thenReturn(material);
        when(item.getAmount()).thenReturn(1);
        when(item.clone()).thenReturn(item);
        return item;
    }

    @Test
    void aLegacyUpgradeDoesNotReplaceANewerPileBuiltByADropCallback() {
        ItemStack book = book(Material.BOOK);
        ItemStack extra = book(Material.WRITTEN_BOOK);
        var legacy = new PlacedStack(List.of(book, book, book, book, extra));
        var replacement = new PlacedStack(List.of(book(Material.ENCHANTED_BOOK)));
        assertTrue(items.store(position, legacy));
        when(world.dropItemNaturally(any(), same(extra))).thenAnswer(call -> {
            assertTrue(items.store(position, replacement));
            items.rebuild(position, replacement);
            return null;
        });
        items.rebuild(position, legacy);
        assertEquals(1, hitboxes.size());
        assertTrue(items.isHitbox(hitboxes.getFirst()));
        verify(hitboxes.getFirst()).setInteractionHeight(replacement.height());
    }

    @Test
    void compactModeUsesFewerEntitiesAndRetainsTheSamePickupTargets() {
        var config = new YamlConfiguration();
        config.set("compact-models", true);
        items = new PlacedItems(plugin, config);
        var book = book(Material.WRITTEN_BOOK);
        PlacedStack pile = new PlacedStack(List.of(book, book, book, book));
        items.rebuild(position, pile);
        assertEquals(28, displays.size());
        assertEquals(1, hitboxes.size());
        verify(hitboxes.getFirst()).setInteractionHeight(pile.height());
        verify(hitboxes.getFirst()).setInteractionWidth(pile.width());
        items.rebuild(position, pile.withoutTop());
        assertEquals(28, displays.size());
        displays.subList(0, 21).forEach(display -> verify(display, never()).remove());
        displays.subList(21, 28).forEach(display -> verify(display).remove());
        var bottle = book(Material.HONEY_BOTTLE);
        PlacedStack cluster = new PlacedStack(List.of(bottle, bottle, bottle, bottle));
        items.rebuild(position, cluster);
        assertEquals(28 + 24, displays.size());
        assertEquals(6, hitboxes.size());
        for (var box : hitboxes.subList(2, 6)) {
            assertTrue(items.isHitbox(box));
            verify(box).setInteractionWidth(cluster.width());
            verify(box).setInteractionHeight(cluster.height());
        }
    }

    @Test
    void flatEditsRetainOnlyTheVisualsAndRefreshEveryModelWithFilteredItems() {
        var visuals = trackItemDisplays();
        var first = book(Material.APPLE);
        var second = book(Material.BREAD);
        var safe = book(Material.BREAD);
        var pair = new PlacedStack(List.of(first, second), 0);
        try (var packets = mockStatic(PacketHolograms.class)) {
            packets.when(() -> PacketHolograms.modelItem(first)).thenReturn(first);
            packets.when(() -> PacketHolograms.modelItem(second)).thenReturn(safe);
            items.rebuild(position, pair);
            var edited = pair.brush(0, false).quarterTurn(false);
            items.rebuild(position, edited);
            assertEquals(2, visuals.size());
            assertEquals(4, hitboxes.size());
            verify(visuals.getFirst()).setItemStack(safe);
            verify(visuals.getLast()).setItemStack(first);
            for (int i = 0; i < 2; i++) {
                var point = edited.offset(i);
                verify(visuals.get(i)).setTransformationMatrix(FlatItemModel.transform(point.x(), point.z(), 90, i));
                verify(visuals.get(i), never()).setItemStack(second);
                verify(visuals.get(i), never()).remove();
                verify(hitboxes.get(i)).remove();
                assertFalse(items.isHitbox(hitboxes.get(i)));
                assertTrue(items.isHitbox(hitboxes.get(i + 2)));
            }
            items.rebuild(position, edited.without(1));
            verify(visuals.getLast()).remove();
            items.rebuild(position, pair);
            assertEquals(3, visuals.size());
            items.rebuild(position, null);
            visuals.forEach(display -> verify(display).remove());
            hitboxes.forEach(box -> verify(box).remove());
        }
    }

    @Test
    void unrelatedOrInvalidFlatDisplaysGetFreshVisualsAndFailedUpdatesRetireTheGroup() {
        var visuals = trackItemDisplays();
        var tool = new PlacedStack(List.of(book(Material.DIAMOND_PICKAXE)), 0);
        var disc = new PlacedStack(List.of(book(Material.MUSIC_DISC_CAT)));
        try (var packets = mockStatic(PacketHolograms.class)) {
            packets.when(() -> PacketHolograms.modelItem(any())).thenAnswer(call -> call.getArgument(0));
            items.rebuild(position, tool);
            items.rebuild(position, tool.quarterTurn(false));
            assertEquals(1, visuals.size());
            verify(visuals.getFirst()).setTransformationMatrix(ToolModel.transform(90));
            verify(visuals.getFirst()).setItemStack(tool.top());
            packets.verify(() -> PacketHolograms.modelItem(tool.top()));
            items.rebuild(position, disc);
            assertEquals(2, visuals.size());
            when(visuals.getLast().isValid()).thenReturn(false);
            items.rebuild(position, disc);
            assertEquals(3, visuals.size());
            doThrow(new IllegalStateException("removed")).when(visuals.getLast()).setTransformationMatrix(any());
            items.rebuild(position, disc.quarterTurn(false));
            visuals.forEach(display -> verify(display).remove());
            hitboxes.forEach(box -> assertFalse(items.isHitbox(box)));
            items.rebuild(position, disc);
            assertEquals(4, visuals.size());
            assertTrue(items.isHitbox(hitboxes.getLast()));
        }
    }

    private List<ItemDisplay> trackItemDisplays() {
        var visuals = new ArrayList<ItemDisplay>();
        when(world.spawn(any(Location.class), eq(ItemDisplay.class), ArgumentMatchers.<Consumer<ItemDisplay>>any()))
                .thenAnswer(call -> {
                    var display = mock(ItemDisplay.class);
                    when(display.isValid()).thenReturn(true);
                    when(display.getUniqueId()).thenReturn(UUID.randomUUID());
                    when(display.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
                    call.<Consumer<ItemDisplay>>getArgument(2).accept(display);
                    visuals.add(display);
                    return display;
                });
        return visuals;
    }

    @Test
    void reusesTheGlassWhenSwappingBottlesAndReplacesEveryClickTarget() {
        var honey = book(Material.HONEY_BOTTLE);
        var breath = book(Material.DRAGON_BREATH);
        var stack = new PlacedStack(List.of(honey, breath, honey, breath));
        items.rebuild(position, stack);
        assertEquals(72, displays.size());
        items.rebuild(position, stack.brush(0, false));
        assertEquals(72, displays.size());
        assertEquals(8, hitboxes.size());
        displays.forEach(display -> verify(display, never()).remove());
        for (int index = 0; index < 4; index++) {
            verify(hitboxes.get(index)).remove();
            assertFalse(items.isHitbox(hitboxes.get(index)));
            assertTrue(items.isHitbox(hitboxes.get(4 + index)));
        }
        items.rebuild(position, null);
        displays.forEach(display -> verify(display).remove());
        hitboxes.forEach(box -> verify(box).remove());
    }

    @Test
    void whenTheBottleCountChangesOnlyTheDifferenceInPartsIsSpawnedOrRemoved() {
        var one = new PlacedStack(List.of(book(Material.HONEY_BOTTLE)));
        var two = one.add(book(Material.GLASS_BOTTLE));
        items.rebuild(position, one);
        items.rebuild(position, two);
        assertEquals(31, displays.size());
        items.rebuild(position, two.without(0));
        assertEquals(31, displays.size());
        displays.subList(0, 13).forEach(display -> verify(display, never()).remove());
        displays.subList(13, 31).forEach(display -> verify(display).remove());
        assertTrue(items.isHitbox(hitboxes.getLast()));
        items.rebuild(position, null);
        displays.forEach(display -> verify(display).remove());
    }

    @Test
    void repaintsAndTurnsExistingMiniaturesWithTheCorrectMaterialAndTransform() {
        var wool = book(Material.WHITE_WOOL);
        var stone = book(Material.STONE);
        var first = new PlacedStack(List.of(wool, stone), 0);
        var woolData = mock(BlockData.class);
        var stoneData = mock(BlockData.class);
        bukkit.when(() -> Bukkit.createBlockData(Material.WHITE_WOOL)).thenReturn(woolData);
        bukkit.when(() -> Bukkit.createBlockData(Material.STONE)).thenReturn(stoneData);
        items.rebuild(position, first);
        var changed = first.brush(0, false).quarterTurn(false);
        items.rebuild(position, changed);
        assertEquals(2, displays.size());
        verify(displays.getFirst()).setBlock(stoneData);
        verify(displays.getLast()).setBlock(woolData);
        for (int i = 0; i < 2; i++) {
            var point = changed.offset(i);
            var matrix = new org.joml.Matrix4f().translation(point.x(), 0, point.z()).rotateY((float) (Math.PI / 2))
                    .translate(-SampleModel.SIZE / 2, 0, -SampleModel.SIZE / 2).scale(SampleModel.SIZE);
            verify(displays.get(i)).setTransformationMatrix(matrix);
        }
    }

    @Test
    void invalidPartsAndUnrelatedCategoriesAlwaysStartWithFreshDisplays() {
        var row = new PlacedStack(List.of(book(Material.POPPY)));
        items.rebuild(position, row);
        when(displays.getFirst().isValid()).thenReturn(false);
        items.rebuild(position, row);
        items.rebuild(position, new PlacedStack(List.of(book(Material.LANTERN))));
        items.rebuild(position, new PlacedStack(List.of(book(Material.CACTUS))));
        assertEquals(4, displays.size());
        displays.subList(0, 3).forEach(display -> verify(display).remove());
        verify(displays.getLast(), never()).remove();
    }

    @Test
    void aFailedRepaintLeavesNoStaleTargetsAndRetriesFromTheSavedGroup() {
        savedPile();
        var stack = new PlacedStack(List.of(book(Material.POPPY), book(Material.CACTUS)));
        assertTrue(items.store(position, stack));
        items.rebuild(position, stack);
        doThrow(new IllegalStateException("Removed")).when(displays.getLast()).setTransformationMatrix(any());
        var updated = stack.brush(0, false);
        assertTrue(items.store(position, updated));
        items.rebuild(position, updated);
        displays.forEach(display -> verify(display).remove());
        hitboxes.forEach(box -> assertFalse(items.isHitbox(box)));
        for (int i = 0; i < 19; i++) items.validate();
        assertEquals(2, displays.size());
        items.validate();
        assertSame(updated, items.displayAt(hitboxes.getLast()));
        assertEquals(4, displays.size());
    }

    @Test
    void aNestedEditDuringTargetRemovalSupersedesTheEntireReusePass() {
        var pair = new PlacedStack(List.of(book(Material.POPPY), book(Material.CACTUS)));
        items.rebuild(position, pair);
        var next = pair.withoutTop();
        doAnswer(call -> {
            items.rebuild(position, next);
            return null;
        }).when(hitboxes.getFirst()).remove();
        items.rebuild(position, pair.brush(0, false));
        assertEquals(3, displays.size());
        assertEquals(3, hitboxes.size());
        assertTrue(items.isHitbox(hitboxes.getLast()));
        assertFalse(items.isHitbox(hitboxes.getFirst()));
        items.rebuild(position, null);
        displays.forEach(display -> verify(display).remove());
        hitboxes.forEach(box -> verify(box).remove());
    }

    @Test
    void addingAndRetrievingTheTopBookPreservesLowerDisplays() {
        ItemStack book = book(Material.BOOK);
        PlacedStack three = new PlacedStack(List.of(book, book, book));
        PlacedStack four = three.add(book(Material.ENCHANTED_BOOK));
        items.rebuild(position, three);
        int lowerParts = displays.size();
        items.rebuild(position, four);
        int total = lowerParts + BookModel.parts(Material.ENCHANTED_BOOK).size();
        assertEquals(total, displays.size());
        assertFalse(items.isHitbox(hitboxes.getFirst()));
        assertTrue(items.isHitbox(hitboxes.getLast()));
        verify(hitboxes.getLast()).setInteractionHeight(four.height());

        items.rebuild(position, three);
        assertEquals(total, displays.size());
        verify(hitboxes.getLast()).setInteractionHeight(three.height());
        displays.subList(0, lowerParts).forEach(display -> verify(display, never()).remove());
        displays.subList(lowerParts, total).forEach(display -> verify(display).remove());
        items.rebuild(position, null);
        displays.forEach(display -> verify(display).remove());
        hitboxes.forEach(hitbox -> assertFalse(items.isHitbox(hitbox)));
    }

    @Test
    void replacesInvalidOrRotatedLayers() {
        PlacedStack one = new PlacedStack(List.of(book(Material.WRITTEN_BOOK)), 90);
        items.rebuild(position, one);
        int parts = displays.size();
        when(displays.getFirst().isValid()).thenReturn(false);
        items.rebuild(position, one);
        assertEquals(parts * 2, displays.size());
        items.rebuild(position, new PlacedStack(one.items(), 180));
        assertEquals(parts * 3, displays.size());
        displays.subList(0, parts * 2).forEach(display -> verify(display).remove());
    }

    @Test
    void keepsOnlyTheMatchingPrefixWhenABookCoverChanges() {
        ItemStack book = book(Material.BOOK);
        items.rebuild(position, new PlacedStack(List.of(book, book)));
        int parts = BookModel.parts(Material.BOOK).size();
        items.rebuild(position, new PlacedStack(List.of(book, book(Material.WRITTEN_BOOK))));
        assertEquals(2 * parts + BookModel.parts(Material.WRITTEN_BOOK).size(), displays.size());
        displays.subList(0, parts).forEach(display -> verify(display, never()).remove());
        displays.subList(parts, 2 * parts).forEach(display -> verify(display).remove());
    }

    @Test
    void cancelledSpawnsBackOffUntilValidationCanBuildTheWholePileAgain() {
        var pile = savedPile();
        cancelAt = 2;
        items.rebuild(position, pile);
        for (int i = 1; i < 20; i++) items.validate();
        assertEquals(3, displays.size());
        assertTrue(hitboxes.isEmpty());
        items.validate();
        assertEquals(3 + BookModel.parts(Material.BOOK).size(), displays.size());
        assertTrue(items.isHitbox(hitboxes.getFirst()));
        for (int i = 0; i < 21; i++) items.validate();
        assertEquals(1, hitboxes.size());
        verify(world, never()).dropItemNaturally(any(), any());
    }

    @Test
    void anOngoingSpawnFailureDoesNotLogOrRebuildPartialLayersEveryHalfSecond() {
        var pile = savedPile();
        failAt = 2;
        items.rebuild(position, pile);
        for (int i = 0; i < 39; i++) items.validate();
        verify(plugin.getLogger(), times(2)).warning(contains("Spawn cancelled"));
        displays.forEach(display -> verify(display).remove());
        failAt = -1;
        items.validate();
        assertTrue(items.isHitbox(hitboxes.getFirst()));
    }

    @Test
    void aBrokenSupportStillReturnsAllItemsDuringASpawnDelay() {
        var pile = savedPile();
        cancelAt = 0;
        items.rebuild(position, pile);
        var dropped = mock(Item.class);
        when(dropped.isValid()).thenReturn(true);
        when(world.dropItemNaturally(any(), any())).thenReturn(dropped);
        when(world.getBlockAt(position.location()).isEmpty()).thenReturn(false);
        for (int i = 0; i <= 20; i++) items.validate();
        verify(world).dropItemNaturally(any(), same(pile.top()));
        assertEquals(1, displays.size());
        assertTrue(hitboxes.isEmpty());
    }

    @Test
    void aNewEditCanSupersedeAModelDelayAndStillGetNormalRepairs() {
        var pile = savedPile();
        cancelAt = 1;
        items.rebuild(position, pile);
        var edited = pile.add(book(Material.WRITTEN_BOOK));
        assertTrue(items.store(position, edited));
        items.rebuild(position, edited);
        assertTrue(items.isHitbox(hitboxes.getFirst()));
        when(hitboxes.getFirst().isValid()).thenReturn(false);
        items.validate();
        assertEquals(2, hitboxes.size());
        assertTrue(items.isHitbox(hitboxes.getLast()));
        verify(hitboxes.getLast()).setInteractionHeight(edited.height());
    }

    @Test
    void anObstructedLegacyPileWaitsForNormalRecoveryWithoutSplittingDuringChunkLoad() {
        var pile = savedPile();
        var book = pile.top();
        var legacy = new PlacedStack(List.of(book, book, book, book, book, book));
        assertTrue(items.store(position, legacy));
        var base = world.getBlockAt(position.location());
        when(base.isEmpty()).thenReturn(false);
        var dropped = mock(Item.class);
        when(dropped.isValid()).thenReturn(true);
        when(world.dropItemNaturally(any(), any())).thenReturn(dropped);
        items.loadEntities(new EntitiesLoadEvent(world.getChunkAt(0, 0), List.of()));
        verify(world, never()).dropItemNaturally(any(), any());
        assertTrue(displays.isEmpty());
        assertTrue(hitboxes.isEmpty());
        items.validate();
        items.validate();
        verify(world, times(6)).dropItemNaturally(any(), same(book));
        assertTrue(displays.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aMissingSupportOrBlockedSpaceCannotCreateAGhostPileDuringChunkLoad(boolean obstruction) {
        savedPile();
        var base = world.getBlockAt(position.location());
        var data = base.getRelative(BlockFace.DOWN).getBlockData();
        when(base.isEmpty()).thenReturn(!obstruction);
        when(data.isFaceSturdy(BlockFace.UP, BlockSupport.FULL)).thenReturn(obstruction);
        items.loadEntities(new EntitiesLoadEvent(world.getChunkAt(0, 0), List.of()));
        assertTrue(displays.isEmpty());
        assertTrue(hitboxes.isEmpty());
        when(base.isEmpty()).thenReturn(true);
        when(data.isFaceSturdy(BlockFace.UP, BlockSupport.FULL)).thenReturn(true);
        items.validate();
        assertTrue(items.isHitbox(hitboxes.getFirst()));
        verify(world, never()).dropItemNaturally(any(), any());
    }

    @Test
    void chunkReloadLetsAnInterruptedModelRecoverImmediately() {
        var pile = savedPile();
        cancelAt = 1;
        items.rebuild(position, pile);
        var chunk = world.getChunkAt(0, 0);
        items.unloadEntities(new EntitiesUnloadEvent(chunk, List.of()));
        items.loadEntities(new EntitiesLoadEvent(chunk, List.of()));
        assertTrue(items.isHitbox(hitboxes.getFirst()));
        when(displays.getLast().isValid()).thenReturn(false);
        items.validate();
        assertFalse(items.isHitbox(hitboxes.getFirst()));
        assertEquals(2, hitboxes.size());
        assertTrue(items.isHitbox(hitboxes.getLast()));
    }

    private PlacedStack savedPile() {
        Block base = mock(Block.class);
        Block support = mock(Block.class);
        BlockData data = mock(BlockData.class);
        var chunk = mock(Chunk.class);
        when(world.getUID()).thenReturn(position.world());
        when(world.getMaxHeight()).thenReturn(320);
        when(world.getChunkAt(0, 0)).thenReturn(chunk);
        when(chunk.getWorld()).thenReturn(world);
        when(chunk.isEntitiesLoaded()).thenReturn(true);
        when(world.getBlockAt(any(Location.class))).thenReturn(base);
        when(base.getWorld()).thenReturn(world);
        when(base.getY()).thenReturn(position.y());
        when(base.isEmpty()).thenReturn(true);
        when(base.getRelative(BlockFace.DOWN)).thenReturn(support);
        when(support.getBlockData()).thenReturn(data);
        when(data.isFaceSturdy(BlockFace.UP, BlockSupport.FULL)).thenReturn(true);
        var pile = new PlacedStack(List.of(book(Material.BOOK)));
        assertTrue(items.store(position, pile));
        return pile;
    }

    @Test
    void aDiscardedSpawnStopsTheBuildAndLeavesNoPartialPileOrHitbox() {
        PlacedStack one = new PlacedStack(List.of(book(Material.BOOK)));
        cancelAt = 2;
        items.rebuild(position, one);
        assertEquals(3, displays.size());
        displays.subList(0, 2).forEach(display -> verify(display).remove());
        assertTrue(hitboxes.isEmpty());

        items.rebuild(position, one);
        assertTrue(items.isHitbox(hitboxes.getFirst()));
        assertEquals(3 + BookModel.parts(Material.BOOK).size(), displays.size());
    }

    @Test
    void disablingDuringSpawnAlsoRemovesTheEntityThatHasNotReturnedYet() {
        onNextSpawn = items::disable;
        items.rebuild(position, new PlacedStack(List.of(book(Material.BOOK))));
        assertEquals(1, displays.size());
        verify(displays.getFirst()).remove();
        assertTrue(hitboxes.isEmpty());
    }

    @Test
    void aNestedRebuildKeepsTheNewerModelAndDiscardsTheInterruptedOne() {
        PlacedStack one = new PlacedStack(List.of(book(Material.BOOK)));
        PlacedStack two = one.add(book(Material.WRITTEN_BOOK));
        onNextSpawn = () -> items.rebuild(position, two);
        items.rebuild(position, one);
        verify(displays.getFirst()).remove();
        assertTrue(items.isHitbox(hitboxes.getFirst()));
        verify(hitboxes.getFirst()).setInteractionHeight(two.height());
        assertEquals(1, hitboxes.stream().filter(items::isHitbox).count());
        items.disable();
        displays.forEach(display -> verify(display).remove());
        hitboxes.forEach(hitbox -> verify(hitbox).remove());
    }

    @Test
    void failedAppendCleansBothRetainedAndNewDisplaysBeforeRecovery() {
        PlacedStack one = new PlacedStack(List.of(book(Material.BOOK)));
        PlacedStack two = one.add(book(Material.BOOK));
        items.rebuild(position, one);
        int parts = displays.size();
        failAt = parts + 3;
        items.rebuild(position, two);
        displays.forEach(display -> verify(display).remove());
        assertFalse(items.isHitbox(hitboxes.getFirst()));
        failAt = -1;
        items.rebuild(position, two);
        assertEquals(parts * 3 + 3, displays.size());
        assertTrue(items.isHitbox(hitboxes.getLast()));
        items.disable();
        displays.forEach(display -> verify(display).remove());
    }
}
