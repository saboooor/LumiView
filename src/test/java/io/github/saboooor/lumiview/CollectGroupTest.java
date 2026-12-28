package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockSupport;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentMatchers;
import org.mockito.MockedStatic;

class CollectGroupTest {
    enum Interruption { INVENTORY, DROP, CANCELLED, DISCONNECT, UNLOAD }
    enum Callback { MODEL_REMOVAL, INVENTORY, DROP }

    @TempDir Path folder;
    private final Player player = mock(Player.class);
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    private final World world = mock(World.class);
    private final Block support = mock(Block.class);
    private final PluginManager manager = mock(PluginManager.class);
    private final List<Interaction> targets = new ArrayList<>();
    private final ItemStack empty = mock(ItemStack.class);
    private MockedStatic<Bukkit> bukkit;
    private PlacedItems items;

    @BeforeEach
    void setup() {
        var plugin = mock(LumiViewPlugin.class);
        when(plugin.namespace()).thenReturn("lumiview");
        when(plugin.getDataFolder()).thenReturn(folder.toFile());
        when(plugin.getLogger()).thenReturn(mock(Logger.class));
        items = new PlacedItems(plugin);
        when(player.getInventory()).thenReturn(inventory);
        when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(player.isOnline()).thenReturn(true);
        when(player.getWorld()).thenReturn(world);
        when(player.isSneaking()).thenReturn(true);
        when(player.getFacing()).thenReturn(BlockFace.NORTH);
        when(inventory.getItemInMainHand()).thenReturn(empty);
        when(empty.isEmpty()).thenReturn(true);
        UUID id = UUID.randomUUID();
        when(world.getUID()).thenReturn(id);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        var delivered = mock(Item.class);
        when(delivered.isValid()).thenReturn(true);
        when(world.dropItemNaturally(any(), any())).thenReturn(delivered);
        when(world.getMaxHeight()).thenReturn(320);
        WorldBorder border = mock(WorldBorder.class);
        when(world.getWorldBorder()).thenReturn(border);
        when(border.isInside(any())).thenReturn(true);
        Block target = mock(Block.class);
        when(world.getBlockAt(any(Location.class))).thenReturn(target);
        when(target.getWorld()).thenReturn(world);
        when(target.getLocation()).thenReturn(new Location(world, 0, 70, 0));
        when(target.getY()).thenReturn(70);
        when(target.isEmpty()).thenReturn(true);
        when(target.getRelative(BlockFace.DOWN)).thenReturn(support);
        when(support.getRelative(BlockFace.UP)).thenReturn(target);
        BlockData data = mock(BlockData.class);
        when(support.getBlockData()).thenReturn(data);
        when(data.isFaceSturdy(BlockFace.UP, BlockSupport.FULL)).thenReturn(true);
        when(world.spawn(any(), eq(BlockDisplay.class), ArgumentMatchers.<Consumer<BlockDisplay>>any()))
                .thenAnswer(i -> mock(BlockDisplay.class));
        when(world.spawn(any(), eq(ItemDisplay.class), ArgumentMatchers.<Consumer<ItemDisplay>>any()))
                .thenAnswer(i -> mock(ItemDisplay.class));
        when(world.spawn(any(), eq(Interaction.class), ArgumentMatchers.<Consumer<Interaction>>any()))
                .thenAnswer(i -> {
                    Interaction hit = mock(Interaction.class);
                    when(hit.getUniqueId()).thenReturn(UUID.randomUUID());
                    targets.add(hit);
                    return hit;
                });
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(Bukkit::getPluginManager).thenReturn(manager);
        bukkit.when(() -> Bukkit.getWorld(id)).thenReturn(world);
    }

    @AfterEach
    void close() {
        bukkit.close();
    }

    private ItemStack place(Material type) {
        ItemStack item = mock(ItemStack.class);
        when(item.getType()).thenReturn(type);
        when(item.getAmount()).thenReturn(1);
        when(item.clone()).thenReturn(item);
        when(item.isSimilar(item)).thenReturn(true);
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(item);
        targets.clear();
        items.place(new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, item, support, BlockFace.UP, EquipmentSlot.HAND));
        assertFalse(targets.isEmpty());
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(empty);
        return item;
    }

    private void punch(Interaction target) {
        var event = new PrePlayerAttackEntityEvent(player, target, true);
        items.attack(event);
        assertTrue(event.isCancelled());
    }

    @ParameterizedTest
    @CsvSource({"BOOK,WRITTEN_BOOK", "GLASS_BOTTLE,HONEY_BOTTLE", "BREAD,APPLE", "GOLD_INGOT,DIAMOND"})
    void oneProtectedPickupReturnsEachItemOnceAndDropsOnlyExcess(Material first, Material second) throws IOException {
        ItemStack lower = place(first);
        ItemStack upper = place(second);
        ItemStack selected = first == Material.BOOK ? upper : lower;
        ItemStack extra = first == Material.BOOK ? lower : upper;
        var leftovers = new HashMap<Integer, ItemStack>();
        leftovers.put(0, extra);
        when(inventory.addItem(extra)).thenReturn(leftovers);
        clearInvocations(player);
        clearInvocations(world);
        punch(targets.getFirst());
        verify(manager).callEvent(any(BlockBreakEvent.class));
        verify(player, times(2)).getZ();
        verify(world, times(3)).isChunkLoaded(0, 0); // Includes the check before dropping excess items.
        var order = inOrder(inventory);
        order.verify(inventory).addItem(selected);
        order.verify(inventory).addItem(extra);
        verify(inventory, times(2)).addItem(any(ItemStack.class));
        verify(world).dropItemNaturally(new Location(world, .5, 70.2, .5), extra);
        assertTrue(targets.stream().noneMatch(items::isHitbox));
        assertFalse(Files.readString(folder.resolve("potions.yml")).contains("world:"));
    }

    @Test
    void pickingOneGemRepositionsTheRemainingIngotAndRetiresBothOldTargets() {
        ItemStack bar = place(Material.IRON_INGOT);
        ItemStack gem = place(Material.EMERALD);
        assertEquals(2, targets.size());
        Interaction left = targets.getFirst(), right = targets.getLast();
        assertSame(bar, items.hoverTarget(left).item());
        assertSame(gem, items.hoverTarget(right).item());
        assertTrue(items.hoverTarget(left).location().getX() < items.hoverTarget(right).location().getX());
        when(player.isSneaking()).thenReturn(false);
        punch(right);
        verify(inventory).addItem(gem);
        verify(inventory, never()).addItem(bar);
        assertFalse(items.isHitbox(left));
        assertFalse(items.isHitbox(right));
        var remaining = items.hoverTarget(targets.getLast());
        assertSame(bar, remaining.item());
        assertEquals(.5, remaining.location().getX());
        assertEquals(.5, remaining.location().getZ());
    }

    @Test
    void failedSinglePickupLeavesTheEntirePileAvailable() throws IOException {
        ItemStack bottom = place(Material.BOOK);
        ItemStack top = place(Material.WRITTEN_BOOK);
        when(player.isSneaking()).thenReturn(false);
        String original = Files.readString(folder.resolve("potions.yml"));
        when(inventory.addItem(top)).thenThrow(new IllegalStateException("inventory unavailable"))
                .thenReturn(new HashMap<>());
        punch(targets.getFirst());
        assertEquals(original, Files.readString(folder.resolve("potions.yml")));
        assertEquals(2, items.hoverTarget(targets.getLast()).books());
        punch(targets.getLast());
        assertEquals(1, items.hoverTarget(targets.getLast()).books());
        verify(inventory, times(2)).addItem(top);
        verify(inventory, never()).addItem(bottom);
    }

    @ParameterizedTest
    @EnumSource(Interruption.class)
    void interruptedGroupPickupPreservesOnlyUnreturnedItems(Interruption interruption) throws IOException {
        ItemStack first = place(Material.GLASS_BOTTLE);
        ItemStack middle = place(Material.POTION);
        ItemStack last = place(Material.EXPERIENCE_BOTTLE);
        switch (interruption) {
            case INVENTORY -> when(inventory.addItem(last)).thenThrow(new IllegalStateException("cannot add"))
                    .thenReturn(new HashMap<>());
            case DROP, CANCELLED, UNLOAD -> {
                var leftover = new HashMap<Integer, ItemStack>();
                leftover.put(0, last);
                when(inventory.addItem(last)).thenAnswer(call -> {
                    if (interruption == Interruption.UNLOAD) when(world.isChunkLoaded(0, 0)).thenReturn(false);
                    return leftover;
                }).thenReturn(new HashMap<>());
                if (interruption == Interruption.CANCELLED) {
                    var rejected = mock(Item.class);
                    when(rejected.isDead()).thenReturn(true);
                    when(rejected.getItemStack()).thenReturn(last);
                    when(world.dropItemNaturally(any(), same(last))).thenReturn(rejected);
                } else {
                    when(world.dropItemNaturally(any(), same(last))).thenThrow(new IllegalStateException("cannot drop"));
                }
            }
            case DISCONNECT -> when(inventory.addItem(middle)).thenAnswer(call -> {
                when(player.isOnline()).thenReturn(false);
                return new HashMap<Integer, ItemStack>();
            });
        }
        punch(targets.get(1));
        verify(inventory, never()).addItem(first);
        boolean attempted = interruption == Interruption.DROP || interruption == Interruption.CANCELLED;
        verify(world, times(attempted ? 1 : 0)).dropItemNaturally(any(), same(last));
        assertTrue(Files.readString(folder.resolve("potions.yml")).contains("world:"));
        when(player.isOnline()).thenReturn(true);
        if (interruption == Interruption.UNLOAD) {
            when(world.isChunkLoaded(0, 0)).thenReturn(true);
            var chunk = mock(org.bukkit.Chunk.class);
            when(world.getChunkAt(0, 0)).thenReturn(chunk);
            when(chunk.isEntitiesLoaded()).thenReturn(true);
            items.validate();
        }
        assertSame(first, items.hoverTarget(targets.get(targets.size() - 2)).item());
        assertSame(last, items.hoverTarget(targets.getLast()).item());
        punch(targets.getLast());
        verify(inventory).addItem(first);
        verify(inventory).addItem(middle);
        verify(inventory, times(interruption == Interruption.DISCONNECT ? 1 : 2)).addItem(last);
        assertFalse(Files.readString(folder.resolve("potions.yml")).contains("world:"));
    }

    @Test
    void aDropListenerCannotTakeTheRemainingItemDuringRecovery() {
        var bottom = place(Material.BOOK);
        var top = place(Material.WRITTEN_BOOK);
        when(player.isSneaking()).thenReturn(false);
        var overflow = new HashMap<Integer, ItemStack>();
        overflow.put(0, top);
        when(inventory.addItem(top)).thenReturn(overflow).thenReturn(new HashMap<>());
        var rejected = mock(Item.class);
        when(rejected.getItemStack()).thenReturn(top);
        when(world.dropItemNaturally(any(), same(top))).thenAnswer(call -> {
            assertNull(items.displayAt(targets.getLast()));
            assertNull(items.hoverTarget(targets.getLast()));
            punch(targets.getLast());
            return rejected;
        });
        punch(targets.getFirst());
        verify(inventory, never()).addItem(bottom);
        assertEquals(2, items.hoverTarget(targets.getLast()).books());
        punch(targets.getLast());
        assertSame(bottom, items.hoverTarget(targets.getLast()).item());
    }

    @ParameterizedTest
    @EnumSource(Callback.class)
    void aReentrantPlacementCannotClaimTheSpaceOfARejectedPickup(Callback callback) {
        ItemStack original = place(Material.WRITTEN_BOOK);
        var overflow = new HashMap<Integer, ItemStack>();
        overflow.put(0, original);
        when(inventory.addItem(original)).thenReturn(overflow);
        ItemStack offered = mock(ItemStack.class);
        when(offered.getType()).thenReturn(Material.BOOK);
        when(offered.getAmount()).thenReturn(1);
        when(offered.clone()).thenReturn(offered);
        when(offered.isSimilar(offered)).thenReturn(true);
        var rejected = mock(Item.class);
        when(rejected.getItemStack()).thenReturn(original);
        Runnable replace = () -> {
            when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(offered);
            items.place(new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, offered, support,
                    BlockFace.UP, EquipmentSlot.HAND));
        };
        if (callback == Callback.MODEL_REMOVAL) doAnswer(call -> {
            replace.run();
            return null;
        }).when(targets.getFirst()).remove();
        if (callback == Callback.INVENTORY) when(inventory.addItem(original)).thenAnswer(call -> {
            replace.run();
            return overflow;
        });
        when(world.dropItemNaturally(any(), same(original))).thenAnswer(call -> {
            if (callback == Callback.DROP) replace.run();
            return rejected;
        });
        punch(targets.getFirst());
        verify(offered, atLeastOnce()).getType();
        verify(offered, never()).setAmount(anyInt());
        assertSame(original, items.hoverTarget(targets.getLast()).item());
        var next = place(Material.BOOK);
        assertSame(next, items.hoverTarget(targets.getLast()).item());
        assertEquals(2, items.hoverTarget(targets.getLast()).books());
    }

    @Test
    void simultaneousSupportLossReservesEveryPositionUntilItsItemsAreSafe() throws IOException {
        var original = place(Material.WRITTEN_BOOK);
        var other = new PlacedItems.Position(world.getUID(), 1, 70, 0);
        assertTrue(items.store(other, new PlacedStack(List.of(original), 270)));
        var chunk = mock(org.bukkit.Chunk.class);
        when(world.getChunkAt(0, 0)).thenReturn(chunk);
        when(chunk.isEntitiesLoaded()).thenReturn(true);
        var base = support.getRelative(BlockFace.UP);
        when(base.isEmpty()).thenReturn(false);
        var offered = mock(ItemStack.class);
        when(offered.getType()).thenReturn(Material.BOOK);
        when(offered.getAmount()).thenReturn(1);
        when(offered.clone()).thenReturn(offered);
        when(offered.isSimilar(offered)).thenReturn(true);
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(offered);
        var rejected = mock(Item.class);
        when(rejected.getItemStack()).thenReturn(original);
        when(world.dropItemNaturally(any(), same(original))).thenAnswer(call -> {
            int neighbor = 1 - call.<Location>getArgument(0).getBlockX();
            when(base.isEmpty()).thenReturn(true);
            when(base.getX()).thenReturn(neighbor);
            when(base.getLocation()).thenReturn(new Location(world, neighbor, 70, 0));
            items.place(new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, offered, support,
                    BlockFace.UP, EquipmentSlot.HAND));
            return rejected;
        }).thenReturn(rejected);
        items.validate();
        verify(world, times(2)).dropItemNaturally(any(), same(original));
        verify(offered, never()).setAmount(anyInt());
        assertEquals(2, Files.readAllLines(folder.resolve("potions.yml")).stream().filter(line -> line.contains("world:")).count());
    }

    @Test
    void protectionHandChangesAndStorageFailuresLeaveTheWholeGroupInPlace() throws IOException {
        place(Material.BOOK);
        place(Material.WRITTEN_BOOK);
        Path file = folder.resolve("potions.yml");
        String original = Files.readString(file);
        Interaction hit = targets.getFirst();
        doAnswer(call -> {
            call.<BlockBreakEvent>getArgument(0).setCancelled(true);
            return null;
        }).doAnswer(call -> {
            when(empty.isEmpty()).thenReturn(false);
            return null;
        }).doNothing().when(manager).callEvent(any(BlockBreakEvent.class));
        punch(hit);
        punch(hit);
        when(empty.isEmpty()).thenReturn(true);
        Files.createDirectory(folder.resolve("potions.yml.tmp"));
        punch(hit);
        assertEquals(original, Files.readString(file));
        assertEquals(2, items.hoverTarget(hit).books());
        verify(inventory, never()).addItem(any(ItemStack[].class));
        verify(world, never()).dropItemNaturally(any(), any());
    }

    @ParameterizedTest
    @CsvSource({"SURVIVAL,false,true,1", "SURVIVAL,true,false,1", "CREATIVE,true,true,0"})
    void ordinaryOrCreativePunchesStillRemoveOneBook(GameMode mode, boolean sneak, boolean bare, int returns) {
        ItemStack bottom = place(Material.BOOK);
        ItemStack top = place(Material.WRITTEN_BOOK);
        when(player.getGameMode()).thenReturn(mode);
        when(player.isSneaking()).thenReturn(sneak);
        when(empty.isEmpty()).thenReturn(bare);
        punch(targets.getFirst());
        assertEquals(1, items.hoverTarget(targets.getLast()).books());
        verify(inventory, times(returns)).addItem(top);
        verify(inventory, never()).addItem(bottom);
    }

    @ParameterizedTest
    @CsvSource({"true,false", "false,false", "false,true"})
    void keepsTheGroupIfAProtectionListenerMovesOrKillsThePlayer(boolean crossWorld, boolean dies) throws IOException {
        place(Material.BOOK);
        place(Material.WRITTEN_BOOK);
        Path file = folder.resolve("potions.yml");
        String original = Files.readString(file);
        World other = mock(World.class);
        doAnswer(call -> {
            if (dies) when(player.isDead()).thenReturn(true);
            else if (crossWorld) when(player.getWorld()).thenReturn(other);
            else when(player.getZ()).thenReturn(300.0);
            return null;
        }).when(manager).callEvent(any(BlockBreakEvent.class));
        punch(targets.getFirst());
        assertEquals(original, Files.readString(file));
        assertEquals(2, items.hoverTarget(targets.getFirst()).books());
        verify(inventory, never()).addItem(any(ItemStack[].class));
        verify(world, never()).dropItemNaturally(any(), any());
    }
}
