package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.saboooor.lumiview.PlacedItems.Position;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Item;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PlacementSaveTest {
    @TempDir Path folder;
    private final Logger logger = mock(Logger.class);
    private final Item delivered = mock(Item.class);
    private final Position position = new Position(UUID.randomUUID(), 2, 70, 4);
    private PlacedItems items;

    @BeforeEach
    void setUp() {
        LumiViewPlugin plugin = mock(LumiViewPlugin.class);
        when(plugin.namespace()).thenReturn("lumiview");
        when(plugin.getDataFolder()).thenReturn(folder.toFile());
        when(plugin.getLogger()).thenReturn(logger);
        items = new PlacedItems(plugin);
    }

    private PlacedStack book(float rotation) {
        ItemStack book = mock(ItemStack.class);
        when(book.getType()).thenReturn(Material.BOOK);
        when(book.getAmount()).thenReturn(1);
        when(book.clone()).thenReturn(book);
        return new PlacedStack(List.of(book), rotation);
    }

    @Test
    void failedSnapshotCannotReplaceTheOriginalItemInALaterSave() throws IOException {
        assertTrue(items.store(position, book(90)));
        Path file = folder.resolve("potions.yml");
        String original = Files.readString(file);
        PlacedStack invalid = mock(PlacedStack.class);
        when(invalid.rotatable()).thenThrow(new IllegalStateException("unavailable item data"));

        assertFalse(items.store(position, invalid));
        verify(logger).severe(contains("unavailable item data"));
        assertEquals(original, Files.readString(file));
        assertTrue(items.store(new Position(UUID.randomUUID(), 3, 70, 4), book(180)));
        String saved = Files.readString(file);
        assertTrue(saved.contains(position.world().toString()));
        assertTrue(saved.contains("rotation: 90.0"));
        assertTrue(saved.contains("rotation: 180.0"));
    }

    private World obstructedWorld() {
        World world = mock(World.class);
        when(delivered.isValid()).thenReturn(true);
        when(world.dropItemNaturally(any(), any())).thenReturn(delivered);
        Chunk chunk = mock(Chunk.class);
        Block obstruction = mock(Block.class);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.getChunkAt(0, 0)).thenReturn(chunk);
        when(chunk.isEntitiesLoaded()).thenReturn(true);
        when(world.getMaxHeight()).thenReturn(320);
        when(world.getBlockAt(any(Location.class))).thenReturn(obstruction);
        when(obstruction.getWorld()).thenReturn(world);
        when(obstruction.getY()).thenReturn(70);
        when(obstruction.isEmpty()).thenReturn(false);
        return world;
    }

    @Test
    void savesAllFourBooksBeforeDroppingLegacyExtras() throws IOException {
        World world = obstructedWorld();
        var kept = book(90).top();
        var extra = book(90).top();
        var legacy = new PlacedStack(List.of(kept, kept, kept, kept, extra));
        assertTrue(items.store(position, legacy));
        Path original = folder.resolve("potions.yml");
        String saved = Files.readString(original);
        Files.createDirectory(folder.resolve("potions.yml.tmp"));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getWorld(position.world())).thenReturn(world);
            items.rebuild(position, legacy);
            verify(world, never()).dropItemNaturally(any(), any());
            assertEquals(saved, Files.readString(original));
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void interruptedLegacyUpgradePreservesOnlyUndeliveredExtrasWithTheBottomFour(boolean unload) throws IOException {
        World world = obstructedWorld();
        var kept = book(90).top();
        var first = book(90).top();
        var second = book(90).top();
        var third = book(90).top();
        var legacy = new PlacedStack(List.of(kept, kept, kept, kept, first, second, third), 270);
        assertTrue(items.store(position, legacy));
        when(world.dropItemNaturally(any(), same(first))).thenAnswer(call -> {
            if (unload) when(world.isChunkLoaded(0, 0)).thenReturn(false);
            return delivered;
        });
        if (!unload) {
            when(world.dropItemNaturally(any(), same(second)))
                    .thenThrow(new IllegalStateException("cannot spawn")).thenReturn(delivered);
        }
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getWorld(position.world())).thenReturn(world);
            items.rebuild(position, legacy);
            verify(world, never()).dropItemNaturally(any(), same(kept));
            verify(world, never()).dropItemNaturally(any(), same(third));
            assertTrue(Files.readString(folder.resolve("potions.yml")).contains("rotation: 270.0"));

            // The support was removed before the next pass. Recover every remaining book once.
            when(world.isChunkLoaded(0, 0)).thenReturn(true);
            items.validate();
            items.validate();
            verify(world, times(4)).dropItemNaturally(any(), same(kept));
            verify(world).dropItemNaturally(any(), same(first));
            verify(world, times(unload ? 1 : 2)).dropItemNaturally(any(), same(second));
            verify(world).dropItemNaturally(any(), same(third));
            assertFalse(Files.readString(folder.resolve("potions.yml")).contains("rotation"));
        }
    }

    @Test
    void retriesOnlyTheUndeliveredPartOfAPileAfterADropFails() throws IOException {
        World world = obstructedWorld();
        var first = book(90).top();
        var second = book(90).top();
        var other = book(180);
        assertTrue(items.store(position, new PlacedStack(List.of(first, second))));
        assertTrue(items.store(new Position(position.world(), 3, 70, 4), other));
        when(world.dropItemNaturally(any(), same(second)))
                .thenThrow(new IllegalStateException("cannot spawn")).thenReturn(delivered);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getWorld(position.world())).thenReturn(world);
            items.validate();
            String saved = Files.readString(folder.resolve("potions.yml"));
            assertTrue(saved.contains("rotation: 90.0"));
            assertFalse(saved.contains("rotation: 180.0"));
            verify(logger).severe(contains("cannot spawn"));
            items.validate();
            items.validate();
            verify(world).dropItemNaturally(any(), same(first));
            verify(world, times(2)).dropItemNaturally(any(), same(second));
            verify(world).dropItemNaturally(any(), same(other.top()));
            assertFalse(Files.readString(folder.resolve("potions.yml")).contains("rotation"));
        }
    }

    @Test
    void aFailedRecoveryWriteDoesNotForgetThePendingDrop() throws IOException {
        World world = obstructedWorld();
        assertTrue(items.store(position, book(90)));
        Path temporary = folder.resolve("potions.yml.tmp");
        when(world.dropItemNaturally(any(), any())).thenAnswer(call -> {
            Files.createDirectory(temporary);
            throw new IllegalStateException("cannot spawn");
        }).thenReturn(delivered);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getWorld(position.world())).thenReturn(world);
            items.validate();
            verify(logger).severe(contains("Cannot save placed items"));
            Files.delete(temporary);
            items.validate();
            items.validate();
            verify(world, times(2)).dropItemNaturally(any(), any());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"next pass", "shutdown", "another edit", "backoff"})
    void aFailedRecoverySaveIsRetriedWithoutNeedingAnotherSpawn(String retry) throws IOException {
        World world = obstructedWorld();
        var first = book(90).top();
        var last = book(90).top();
        var rejected = mock(Item.class);
        when(rejected.getItemStack()).thenReturn(last);
        assertTrue(items.store(position, new PlacedStack(List.of(first, last), 270)));
        Path temporary = folder.resolve("potions.yml.tmp");
        Path file = folder.resolve("potions.yml");
        when(world.dropItemNaturally(any(), same(last))).thenAnswer(call -> {
            Files.createDirectory(temporary);
            return rejected;
        });
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getWorld(position.world())).thenReturn(world);
            items.validate();
            verify(logger).severe(contains("Cannot save placed items"));
            assertFalse(Files.readString(file).contains("rotation"));
            when(world.isChunkLoaded(0, 0)).thenReturn(false);
            if (retry.equals("backoff")) {
                items.validate();
                for (int i = 1; i < 20; i++) items.validate();
                verify(logger, times(2)).severe(contains("Cannot save placed items"));
            }
            Files.delete(temporary);
            switch (retry) {
                case "next pass", "backoff" -> items.validate();
                case "shutdown" -> items.disable();
                case "another edit" -> assertTrue(items.store(new Position(position.world(), 3, 70, 4), book(180)));
            }
            assertTrue(Files.readString(file).contains("rotation: 270.0"));
            Files.createDirectory(temporary);
            clearInvocations(logger);
            items.validate();
            items.disable();
            verifyNoInteractions(logger);
            verify(world).dropItemNaturally(any(), same(first));
            verify(world).dropItemNaturally(any(), same(last));
        }
    }

    @Test
    void aRejectedSpawnPreservesOnlyTheUndeliveredItems() throws IOException {
        World world = obstructedWorld();
        var first = book(90).top();
        var second = book(90).top();
        var rejected = mock(Item.class);
        when(rejected.isDead()).thenReturn(true);
        when(rejected.getItemStack()).thenReturn(second);
        when(world.dropItemNaturally(any(), same(second))).thenReturn(rejected, delivered);
        var stack = new PlacedStack(List.of(first, second), 270);
        assertTrue(items.store(position, stack));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getWorld(position.world())).thenReturn(world);
            items.validate();
            Path saved = folder.resolve("potions.yml");
            assertTrue(Files.readString(saved).contains("rotation: 270.0"));
            Path temporary = Files.createDirectory(folder.resolve("potions.yml.tmp"));
            items.rebuild(position, stack.without(0));
            verify(world, never()).spawn(any(), eq(BlockDisplay.class), org.mockito.ArgumentMatchers.<Consumer<BlockDisplay>>any());
            for (int check = 1; check < 20; check++) items.validate();
            verify(world).dropItemNaturally(any(), same(second));
            verifyNoInteractions(logger);
            Files.delete(temporary);
            items.validate();
            verify(world).dropItemNaturally(any(), same(first));
            verify(world, times(2)).dropItemNaturally(any(), same(second));
            assertFalse(Files.readString(folder.resolve("potions.yml")).contains("rotation"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"removed", "picked-up", "empty", "in-world"})
    void neverRecreatesItemsAlreadyHandledByAnotherListener(String outcome) throws IOException {
        World world = obstructedWorld();
        var handled = mock(Item.class);
        switch (outcome) {
            case "removed" -> when(handled.getRemoveEventCause()).thenReturn(EntityRemoveEvent.Cause.PLUGIN);
            case "picked-up" -> when(handled.getRemoveEventCause()).thenReturn(EntityRemoveEvent.Cause.PICKUP);
            case "empty" -> {
                var empty = mock(ItemStack.class);
                when(empty.isEmpty()).thenReturn(true);
                when(handled.getItemStack()).thenReturn(empty);
            }
            case "in-world" -> when(handled.isInWorld()).thenReturn(true);
        }
        when(world.dropItemNaturally(any(), any())).thenReturn(handled);
        assertTrue(items.store(position, book(90)));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getWorld(position.world())).thenReturn(world);
            items.validate();
            items.validate();
            verify(world).dropItemNaturally(any(), any());
            assertFalse(Files.readString(folder.resolve("potions.yml")).contains("rotation"));
        }
    }

    @Test
    void repairingTheSupportDuringADenialImmediatelyRestoresTheDisplay() {
        World world = obstructedWorld();
        var pile = book(90);
        var rejected = mock(Item.class);
        when(rejected.getItemStack()).thenReturn(pile.top());
        when(world.dropItemNaturally(any(), any())).thenReturn(rejected);
        assertTrue(items.store(position, pile));
        items = spy(items);
        doNothing().when(items).rebuild(any(), any());
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getWorld(position.world())).thenReturn(world);
            items.validate();
            var base = world.getBlockAt(new Location(world, 2, 70, 4));
            var support = mock(Block.class);
            var data = mock(BlockData.class);
            when(base.isEmpty()).thenReturn(true);
            when(base.getRelative(BlockFace.DOWN)).thenReturn(support);
            when(support.getBlockData()).thenReturn(data);
            when(data.isFaceSturdy(BlockFace.UP, BlockSupport.FULL)).thenReturn(true);
            items.validate();
            verify(items).rebuild(position, pile);
            verify(world).dropItemNaturally(any(), any());
        }
    }

    @Test
    void aFailedBatchKeepsAllDisplacedItemsUntilOneSuccessfulWrite() throws IOException {
        World world = obstructedWorld();
        Position next = new Position(position.world(), 3, 70, 4);
        Position unloaded = new Position(position.world(), 32, 70, 4);
        PlacedStack first = book(90), second = book(180);
        var untouched = spy(book(270));
        assertTrue(items.store(position, first));
        assertTrue(items.store(next, second));
        assertTrue(items.store(unloaded, untouched));
        Path file = folder.resolve("potions.yml");
        String original = Files.readString(file);
        Path blocked = Files.createDirectory(folder.resolve("potions.yml.tmp"));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getWorld(position.world())).thenReturn(world);
            items.validate();
            verify(logger).severe(contains("Cannot save placed items"));
            verify(world, never()).dropItemNaturally(any(), any());
            assertEquals(original, Files.readString(file));

            Files.delete(blocked);
            clearInvocations(untouched);
            items.validate();
            items.validate();
            verifyNoInteractions(untouched); // Unchanged serialized data survives both batches.
            verify(world).dropItemNaturally(new Location(world, 2.5, 70.2, 4.5), first.top());
            verify(world).dropItemNaturally(new Location(world, 3.5, 70.2, 4.5), second.top());
            verify(world, times(2)).dropItemNaturally(any(), any());
            String saved = Files.readString(file);
            assertTrue(saved.contains("rotation: 270.0"));
            assertFalse(saved.contains("rotation: 90.0"));
            assertFalse(saved.contains("rotation: 180.0"));
        }
    }

    @Test
    void aRestartPreparesTheSavedRowsBeforeTheFirstLiveEdit() throws IOException {
        var writer = new PlacementWriter();
        var placements = new PlacementIndex();
        var prior = spy(book(270));
        placements.restore(position, prior);
        writer.prepare(placements);
        Path file = folder.resolve("potions.yml");
        assertFalse(Files.exists(file));
        clearInvocations(prior);
        placements.set(new Position(position.world(), 14, 70, 4), book(180));
        writer.save(file, placements);
        verifyNoInteractions(prior);
        String data = Files.readString(file);
        assertTrue(data.contains("rotation: 270.0"));
        assertTrue(data.contains("rotation: 180.0"));
    }

    @Test
    void editsOnlySerializeReplacedStacksAndKeepContiguousKeysAfterRemoval() throws IOException {
        var first = spy(book(90));
        var second = spy(book(180));
        var next = new Position(position.world(), -125, 80, 40);
        assertTrue(items.store(position, first));
        assertTrue(items.store(next, second));
        verify(first).rotatable();
        verify(second).rotatable();
        clearInvocations(first, second);
        var turned = spy(book(270));
        assertTrue(items.store(position, turned));
        var saved = Files.readString(folder.resolve("potions.yml"));
        assertTrue(saved.contains("rotation: 270.0"));
        assertTrue(saved.contains("rotation: 180.0"));
        assertFalse(saved.contains("rotation: 90.0"));
        assertTrue(items.store(position, null));
        assertTrue(items.store(next, second));
        saved = Files.readString(folder.resolve("potions.yml"));
        assertTrue(saved.startsWith("'0':\n  world: "));
        assertFalse(saved.contains("'1':"));
        assertTrue(saved.contains("x: -125"));
        assertFalse(saved.contains("rotation: 270.0"));
        verify(turned).rotatable();
        verifyNoInteractions(first, second);
        assertTrue(items.store(next, null));
        assertTrue(Files.readString(folder.resolve("potions.yml")).isBlank());
        assertTrue(items.store(next, second));
        verify(second).rotatable();
    }

    @Test
    void failedWriteCannotRemoveAnItemFromTheNextSave() throws IOException {
        assertTrue(items.store(position, book(90)));
        Path file = folder.resolve("potions.yml");
        String original = Files.readString(file);
        Path obstruction = Files.createDirectory(folder.resolve("potions.yml.tmp"));

        assertFalse(items.store(position, null));
        verify(logger).severe(contains("Cannot save placed items"));
        assertEquals(original, Files.readString(file));
        Files.delete(obstruction);
        assertTrue(items.store(new Position(UUID.randomUUID(), 3, 70, 4), book(180)));
        assertTrue(Files.readString(file).contains(position.world().toString()));
    }
}
