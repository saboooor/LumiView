package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockSupport;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentMatchers;
import org.mockito.MockedStatic;

class DisplayRotationTest {
    @TempDir Path folder;
    private final LumiViewPlugin plugin = mock(LumiViewPlugin.class);
    private final PluginManager manager = mock(PluginManager.class);
    private final Player player = mock(Player.class);
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    private final ItemStack stick = item(Material.STICK);
    private final Block support = mock(Block.class);
    private final Block target = mock(Block.class);
    private final World world = mock(World.class);
    private MockedStatic<Bukkit> bukkit;
    private PlacedItems items;
    private Interaction hitbox;
    private final List<Interaction> spawned = new ArrayList<>();

    private static ItemStack item(Material type) {
        var item = mock(ItemStack.class);
        when(item.getAmount()).thenReturn(1);
        when(item.getType()).thenReturn(type);
        when(item.clone()).thenReturn(item);
        when(item.isSimilar(item)).thenReturn(true);
        return item;
    }

    @BeforeEach
    void setUp() {
        when(plugin.namespace()).thenReturn("lumiview");
        when(plugin.getDataFolder()).thenReturn(folder.toFile());
        when(plugin.getLogger()).thenReturn(mock(Logger.class));
        when(plugin.getConfig()).thenReturn(new YamlConfiguration());
        items = new PlacedItems(plugin);
        when(player.getInventory()).thenReturn(inventory);
        var empty = mock(ItemStack.class);
        when(empty.isEmpty()).thenReturn(true);
        when(inventory.getItemInOffHand()).thenReturn(empty);
        when(player.isOnline()).thenReturn(true);
        when(player.isSneaking()).thenReturn(true);
        when(player.getWorld()).thenReturn(world);
        when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(player.getFacing()).thenReturn(BlockFace.NORTH);

        UUID id = UUID.randomUUID();
        when(world.getUID()).thenReturn(id);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.getMaxHeight()).thenReturn(320);
        when(world.getBlockAt(any(Location.class))).thenReturn(target);
        WorldBorder border = mock(WorldBorder.class);
        when(world.getWorldBorder()).thenReturn(border);
        when(border.isInside(any())).thenReturn(true);
        BlockData data = mock(BlockData.class);
        when(support.getBlockData()).thenReturn(data);
        when(data.isFaceSturdy(BlockFace.UP, BlockSupport.FULL)).thenReturn(true);
        when(support.getRelative(BlockFace.UP)).thenReturn(target);
        when(target.getRelative(BlockFace.DOWN)).thenReturn(support);
        when(target.isEmpty()).thenReturn(true);
        when(target.getY()).thenReturn(70);
        when(target.getWorld()).thenReturn(world);
        when(target.getLocation()).thenReturn(new Location(world, 0, 70, 0));
        when(world.spawn(any(Location.class), eq(BlockDisplay.class), ArgumentMatchers.<Consumer<BlockDisplay>>any()))
                .thenAnswer(call -> mock(BlockDisplay.class));
        when(world.spawn(any(Location.class), eq(ItemDisplay.class), ArgumentMatchers.<Consumer<ItemDisplay>>any()))
                .thenAnswer(call -> mock(ItemDisplay.class));
        when(world.spawn(any(Location.class), eq(Interaction.class), ArgumentMatchers.<Consumer<Interaction>>any()))
                .thenAnswer(call -> {
                    hitbox = mock(Interaction.class);
                    spawned.add(hitbox);
                    when(hitbox.getUniqueId()).thenReturn(UUID.randomUUID());
                    return hitbox;
                });
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(Bukkit::getPluginManager).thenReturn(manager);
        bukkit.when(() -> Bukkit.getWorld(id)).thenReturn(world);
    }

    @AfterEach
    void tearDown() {
        bukkit.close();
    }

    private void place(Material type) {
        ItemStack held = item(type);
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(held);
        items.place(new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, held, support, BlockFace.UP, EquipmentSlot.HAND));
        assertNotNull(hitbox);
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(stick);
        clearInvocations(manager, player);
    }

    private void turn() {
        var click = new PlayerInteractEntityEvent(player, hitbox, EquipmentSlot.HAND);
        items.interact(click);
        assertTrue(click.isCancelled());
    }

    private ItemStack offer(Material type) {
        when(player.isChunkSent(anyLong())).thenReturn(true);
        when(player.getEyeLocation()).thenReturn(new Location(world, .5, 71, 3));
        var held = item(type);
        var brush = item(Material.BRUSH);
        when(inventory.getItemInOffHand()).thenReturn(brush);
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(held);
        when(inventory.getItem(EquipmentSlot.OFF_HAND)).thenReturn(brush);
        return held;
    }

    @ParameterizedTest
    @CsvSource({"LANTERN,15", "SOUL_LANTERN,10", "COPPER_LANTERN,15"})
    void lanternsLightOnlyTheDisplayUsingTheirBlockEmission(Material type, int emission) {
        var display = mock(BlockDisplay.class);
        var data = mock(BlockData.class);
        when(data.getLightEmission()).thenReturn(emission);
        bukkit.when(() -> Bukkit.createBlockData(type)).thenReturn(data);
        when(display.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
        when(world.spawn(any(Location.class), eq(BlockDisplay.class), ArgumentMatchers.<Consumer<BlockDisplay>>any()))
                .thenAnswer(call -> {
                    call.<Consumer<BlockDisplay>>getArgument(2).accept(display);
                    return display;
                });
        when(inventory.getItemInOffHand()).thenReturn(stick);
        place(type);
        verify(display).setBlock(data);
        verify(display).setBrightness(new Display.Brightness(emission, 0));
        verify(target, never()).setBlockData(any());
        verify(target, never()).setType(any());
        verify(stick, never()).setAmount(anyInt());
        assertTrue(items.displayAt(hitbox).lanterns());
    }

    @ParameterizedTest
    @CsvSource({"BOOK,WRITTEN_BOOK", "APPLE,BREAD", "GLASS_BOTTLE,POTION", "EMERALD,DIAMOND",
            "CLOCK,IRON_AXE", "OAK_PLANKS,BLUE_WOOL", "POPPY,CACTUS", "MUSIC_DISC_CAT,MUSIC_DISC_11",
            "FLOW_BANNER_PATTERN,HEART_POTTERY_SHERD", "PRIZE_POTTERY_SHERD,BOLT_ARMOR_TRIM_SMITHING_TEMPLATE",
            "LANTERN,WAXED_WEATHERED_COPPER_LANTERN", "MAGENTA_DYE,BLACK_DYE"})
    void exchangesOnePieceWithoutChangingTheArrangementOrNeedingASpareSlot(Material old, Material next) {
        var tool = item(old == Material.POPPY ? Material.FLOWER_POT : Material.STICK);
        var empty = inventory.getItemInOffHand();
        when(inventory.getItemInOffHand()).thenReturn(tool);
        for (int i = 0; i < (old == Material.CLOCK ? 1 : 4); i++) place(old);
        when(inventory.getItemInOffHand()).thenReturn(empty);
        if (items.displayAt(hitbox).rotatable()) turn();
        var before = items.displayAt(hitbox);
        int last = before.items().size() - 1;
        var replacement = offer(next);
        clearInvocations(player, manager);
        turn();
        var checks = inOrder(manager);
        checks.verify(manager).callEvent(argThat(event -> event instanceof BlockBreakEvent check
                && check.getBlock() == target && !check.isDropItems()));
        checks.verify(manager).callEvent(argThat(event -> event instanceof BlockPlaceEvent check
                && check.getBlockPlaced() == target && check.getItemInHand() == replacement));
        var after = items.displayAt(hitbox);
        assertEquals(before.rotation(), after.rotation());
        assertEquals(before.items().size(), after.items().size());
        assertEquals(before.items().subList(0, last), after.items().subList(0, last));
        assertSame(replacement, after.top());
        verify(player).swingHand(EquipmentSlot.HAND);
        verify(inventory).setItemInMainHand(before.top());
        verify(inventory, never()).addItem(any(ItemStack.class));
        verify(inventory, never()).setItemInOffHand(any());
        verify(world, never()).dropItemNaturally(any(), any());
    }

    private ItemStack offerStack() {
        var held = offer(Material.EMERALD);
        var unit = item(Material.EMERALD);
        var snapshot = item(Material.EMERALD);
        when(held.getAmount()).thenReturn(8);
        when(snapshot.getAmount()).thenReturn(8);
        when(snapshot.isSimilar(held)).thenReturn(true);
        when(held.clone()).thenReturn(unit, snapshot);
        when(inventory.getMaxStackSize()).thenReturn(64);
        return held;
    }

    @ParameterizedTest
    @CsvSource({"15,16,64,true,3", "16,16,64,true,1", "5,64,5,true,1", "1,64,64,false,1"})
    void stackedExchangePrefersASimilarPileThatFitsThenAnEmptyStorageSlot(int count, int limit,
                                                                          int capacity, boolean same, int slot) {
        place(Material.DIAMOND);
        var taken = items.displayAt(hitbox).top();
        var held = offerStack();
        var pile = item(Material.DIAMOND);
        var combined = item(Material.DIAMOND);
        when(pile.clone()).thenReturn(combined);
        when(pile.getAmount()).thenReturn(count);
        when(taken.isSimilar(pile)).thenReturn(same);
        when(taken.getMaxStackSize()).thenReturn(limit);
        when(inventory.getMaxStackSize()).thenReturn(capacity);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{held, null, stick, pile});
        turn();
        verify(manager).callEvent(argThat(event -> event instanceof BlockPlaceEvent placement
                && placement.getItemInHand().getAmount() == 1));
        var next = items.displayAt(hitbox);
        assertEquals(Material.EMERALD, next.top().getType());
        assertEquals(1, next.top().getAmount());
        var hand = org.mockito.ArgumentCaptor.forClass(ItemStack.class);
        verify(inventory).setItemInMainHand(hand.capture());
        verify(hand.getValue()).setAmount(7);
        verify(inventory).setItem(slot, slot == 3 ? combined : taken);
        if (slot == 3) verify(combined).setAmount(count + 1);
        verify(inventory, never()).addItem(any(ItemStack.class));
        verify(pile, never()).setAmount(anyInt());
        verify(held, never()).setAmount(anyInt());
        verify(world, never()).dropItemNaturally(any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"full", "filled during event", "count changed", "save failed"})
    void stackedExchangeKeepsBothSidesWhenRoomOrOfferDisappearsOrSavingFails(String failure) throws IOException {
        place(Material.DIAMOND);
        var before = items.displayAt(hitbox);
        String saved = Files.readString(folder.resolve("potions.yml"));
        var held = offerStack();
        var slots = new ItemStack[]{held, null};
        when(inventory.getStorageContents()).thenReturn(slots);
        when(before.top().getMaxStackSize()).thenReturn(64);
        if (failure.equals("full")) slots[1] = stick;
        if (failure.equals("save failed")) Files.createDirectory(folder.resolve("potions.yml.tmp"));
        doAnswer(call -> {
            if (failure.equals("filled during event")) slots[1] = stick;
            if (failure.equals("count changed")) when(held.getAmount()).thenReturn(7);
            return null;
        }).when(manager).callEvent(any(BlockPlaceEvent.class));
        turn();
        assertSame(before, items.displayAt(hitbox));
        assertEquals(saved, Files.readString(folder.resolve("potions.yml")));
        verify(inventory, never()).setItemInMainHand(any());
        verify(inventory, never()).setItem(anyInt(), any());
        verify(held, never()).setAmount(anyInt());
        verify(player, never()).swingHand(any());
        verify(world, never()).dropItemNaturally(any(), any());
        if (slots[1] == stick) {
            verify(player).sendActionBar(Component.text("Make room or hold just one replacement.", NamedTextColor.YELLOW));
        }
    }

    @Test
    void aCreativeStackCanReplaceOnePieceWithoutMakingRoomOrSpendingItems() {
        place(Material.DIAMOND);
        when(player.getGameMode()).thenReturn(GameMode.CREATIVE);
        var held = offerStack();
        turn();
        assertEquals(Material.EMERALD, items.displayAt(hitbox).top().getType());
        assertEquals(1, items.displayAt(hitbox).top().getAmount());
        verify(held, never()).setAmount(anyInt());
        verify(inventory, never()).getStorageContents();
        verify(inventory, never()).setItemInMainHand(any());
    }

    enum ExchangeFailure { WRONG_KIND, EMPTY, SAME, SLOT_CHANGE, ADVENTURE, DENIED_BREAK,
        DENIED_PLACE, NO_BUILD, REPLACED, NO_BRUSH, UNSENT, DISTANT, OBSTRUCTED, SAVE, LOST_SNEAK }

    @ParameterizedTest
    @EnumSource(ExchangeFailure.class)
    void aFailedExchangeCannotAddOrPickUpAnItem(ExchangeFailure reason) throws IOException {
        place(Material.DIAMOND);
        var original = hitbox;
        var before = items.displayAt(original);
        var saved = Files.readString(folder.resolve("potions.yml"));
        var replacement = offer(reason == ExchangeFailure.WRONG_KIND ? Material.CLOCK : Material.EMERALD);
        switch (reason) {
            case EMPTY -> when(replacement.getAmount()).thenReturn(0);
            case SAME -> when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(before.top());
            case ADVENTURE -> when(player.getGameMode()).thenReturn(GameMode.ADVENTURE);
            case UNSENT -> when(player.isChunkSent(anyLong())).thenReturn(false);
            case DISTANT -> when(player.getEyeLocation()).thenReturn(new Location(world, 8, 70, 0));
            case DENIED_BREAK, REPLACED -> doAnswer(call -> {
                if (reason == ExchangeFailure.DENIED_BREAK) call.<BlockBreakEvent>getArgument(0).setCancelled(true);
                else when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(stick);
                return null;
            }).when(manager).callEvent(any(BlockBreakEvent.class));
            case SAVE -> Files.createDirectory(folder.resolve("potions.yml.tmp"));
            default -> doAnswer(call -> {
                switch (reason) {
                    case DENIED_PLACE -> call.<BlockPlaceEvent>getArgument(0).setCancelled(true);
                    case NO_BUILD -> call.<BlockPlaceEvent>getArgument(0).setBuild(false);
                    case SLOT_CHANGE -> when(inventory.getHeldItemSlot()).thenReturn(1);
                    case NO_BRUSH -> when(inventory.getItemInOffHand()).thenReturn(stick);
                    case OBSTRUCTED -> when(target.isEmpty()).thenReturn(false);
                    case LOST_SNEAK -> when(player.isSneaking()).thenReturn(false);
                    default -> fail(reason.toString());
                }
                return null;
            }).when(manager).callEvent(any(BlockPlaceEvent.class));
        }
        turn();
        assertSame(original, hitbox);
        assertSame(before, items.displayAt(hitbox));
        assertEquals(saved, Files.readString(folder.resolve("potions.yml")));
        verify(player, never()).swingHand(any());
        verify(inventory, never()).setItemInMainHand(any());
        verify(inventory, never()).addItem(any(ItemStack.class));
        verify(replacement, never()).setAmount(0);
        if (reason == ExchangeFailure.REPLACED || reason == ExchangeFailure.DENIED_BREAK) {
            verify(manager, never()).callEvent(any(BlockPlaceEvent.class));
        }
    }

    @Test
    void creativeExchangeKeepsTheOriginalHandAndIgnoresRepeatedOrOffhandClicks() {
        place(Material.BOOK);
        when(player.getGameMode()).thenReturn(GameMode.CREATIVE);
        var replacement = offer(Material.WRITABLE_BOOK);
        var before = items.displayAt(hitbox);
        items.interact(new PlayerInteractEntityEvent(player, hitbox, EquipmentSlot.OFF_HAND));
        assertSame(before, items.displayAt(hitbox));
        doAnswer(call -> {
            assertNull(items.displayAt(hitbox));
            turn();
            return null;
        }).doNothing().when(manager).callEvent(any(BlockBreakEvent.class));
        turn();
        verify(manager).callEvent(any(BlockBreakEvent.class));
        verify(manager).callEvent(any(BlockPlaceEvent.class));
        assertEquals(List.of(replacement), items.displayAt(hitbox).items());
        verify(inventory, never()).setItemInMainHand(any());
        verify(replacement, never()).setAmount(0);
    }

    private Block preparePull(BlockFace facing) {
        return prepareMove(facing, Material.LEAD, -facing.getModX(), -facing.getModZ());
    }

    private Block prepareMove(BlockFace facing, Material type, int x, int z) {
        when(player.getFacing()).thenReturn(facing);
        when(player.isChunkSent(anyLong())).thenReturn(true);
        when(player.getEyeLocation()).thenReturn(new Location(world, .5, 71, .5)
                .subtract(facing.getDirection().multiply(3)));
        var tool = item(type);
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(tool);
        var destination = new Location(world, x, 70, z);
        when(world.isChunkLoaded(destination.getBlockX() >> 4, destination.getBlockZ() >> 4)).thenReturn(true);
        var block = mock(Block.class);
        when(block.getWorld()).thenReturn(world);
        when(block.getLocation()).thenReturn(destination);
        when(block.getX()).thenReturn(destination.getBlockX());
        when(block.getY()).thenReturn(70);
        when(block.getZ()).thenReturn(destination.getBlockZ());
        when(block.isEmpty()).thenReturn(true);
        when(block.getRelative(BlockFace.DOWN)).thenReturn(support);
        when(world.getBlockAt(destination)).thenReturn(block);
        return block;
    }

    @ParameterizedTest
    @CsvSource({"LEAD,NORTH,0,1", "LEAD,SOUTH,0,-1", "LEAD,WEST,1,0", "LEAD,EAST,-1,0",
            "PISTON,NORTH,0,-1", "PISTON,SOUTH,0,1", "PISTON,WEST,-1,0", "PISTON,EAST,1,0",
            "STICKY_PISTON,NORTH,0,-1", "STICKY_PISTON,SOUTH,0,1", "STICKY_PISTON,WEST,-1,0", "STICKY_PISTON,EAST,1,0"})
    void movesTheWholeGroupAlongTheFacingAxisInOneSave(Material type, BlockFace face, int x, int z) throws IOException {
        place(Material.EMERALD);
        place(Material.IRON_INGOT);
        turn();
        var old = hitbox;
        var stack = items.displayAt(old);
        var destination = prepareMove(face, type, x, z);
        var tool = inventory.getItem(EquipmentSlot.HAND);
        clearInvocations(manager, player);
        turn();
        var events = inOrder(manager);
        events.verify(manager).callEvent(argThat(event -> event instanceof BlockBreakEvent check
                && check.getBlock() == target && !check.isDropItems()));
        events.verify(manager).callEvent(argThat(event -> event instanceof BlockPlaceEvent check
                && check.getBlockPlaced() == destination && check.getItemInHand() == tool));
        assertFalse(items.isHitbox(old));
        assertSame(stack, items.displayAt(hitbox));
        assertEquals(90, items.displayAt(hitbox).rotation());
        var saved = Files.readString(folder.resolve("potions.yml"));
        assertEquals(1, saved.lines().filter(line -> line.contains("world:")).count());
        assertTrue(saved.contains("x: " + x + "\n") && saved.contains("z: " + z + "\n"), saved);
        verify(player).swingHand(EquipmentSlot.HAND);
        verify(tool, never()).setAmount(anyInt());
        verify(inventory, never()).addItem(any(ItemStack.class));
        verify(world, never()).dropItemNaturally(any(), any());
    }

    @Test
    void aSurvivalBundleTakesAnEntireGroupInOneProtectedEdit() throws IOException {
        place(Material.GOLD_INGOT);
        place(Material.EMERALD);
        var original = items.displayAt(hitbox);
        var bundle = offer(Material.BLUE_BUNDLE);
        var leather = item(Material.LEATHER);
        when(inventory.getItemInMainHand()).thenReturn(bundle);
        when(inventory.getItemInOffHand()).thenReturn(leather);
        var filled = item(Material.BLUE_BUNDLE);
        var hit = new PrePlayerAttackEntityEvent(player, hitbox, true);
        doAnswer(call -> {
            assertFalse(call.<BlockBreakEvent>getArgument(0).isDropItems());
            items.attack(new PrePlayerAttackEntityEvent(player, hitbox, true));
            assertNull(items.displayAt(hitbox));
            return null;
        }).when(manager).callEvent(any(BlockBreakEvent.class));
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.fillBundle(bundle, original.items())).thenReturn(filled);
            items.attack(hit);
        }
        assertTrue(hit.isCancelled());
        assertNull(items.displayAt(hitbox));
        assertFalse(Files.readString(folder.resolve("potions.yml")).contains("world:"));
        verify(manager).callEvent(any(BlockBreakEvent.class));
        verify(inventory).setItemInMainHand(filled);
        verify(inventory, never()).addItem(any(ItemStack[].class));
        verify(world, never()).dropItemNaturally(any(), any());
        verify(leather, never()).setAmount(anyInt());
    }

    @ParameterizedTest
    @ValueSource(strings = {"denied", "slot", "changed", "leather", "capacity", "creative", "hidden", "save", "unsupported"})
    void failedPackingNeverFallsThroughToAPickupOrEmptiesTheHand(String reason) throws IOException {
        place(reason.equals("unsupported") ? Material.BOOK : Material.DIAMOND);
        var original = items.displayAt(hitbox);
        var file = folder.resolve("potions.yml");
        var before = Files.readString(file);
        var bundle = offer(Material.BUNDLE);
        var leather = item(Material.LEATHER);
        var filled = item(Material.BUNDLE);
        when(inventory.getItemInMainHand()).thenReturn(bundle);
        when(inventory.getItemInOffHand()).thenReturn(leather);
        if (reason.equals("creative")) when(player.getGameMode()).thenReturn(GameMode.CREATIVE);
        if (reason.equals("save")) Files.createDirectory(folder.resolve("potions.yml.tmp"));
        doAnswer(call -> {
            switch (reason) {
                case "denied" -> call.<BlockBreakEvent>getArgument(0).setCancelled(true);
                case "slot" -> when(inventory.getHeldItemSlot()).thenReturn(2);
                case "changed" -> when(bundle.isSimilar(bundle)).thenReturn(false);
                case "leather" -> when(inventory.getItemInOffHand()).thenReturn(stick);
                default -> { }
            }
            return null;
        }).when(manager).callEvent(any(BlockBreakEvent.class));
        var hit = new PrePlayerAttackEntityEvent(player, hitbox, true);
        try (var components = mockStatic(ItemComponents.class)) {
            if (reason.equals("hidden")) components.when(() -> ItemComponents.hidesName(original.top())).thenReturn(true);
            if (!reason.equals("capacity")) components.when(() -> ItemComponents.fillBundle(bundle, original.items())).thenReturn(filled);
            items.attack(hit);
        }
        if (reason.equals("capacity")) verify(player).sendActionBar(
                Component.text("These pieces won't fit in one bundle.", NamedTextColor.YELLOW));
        assertTrue(hit.isCancelled());
        assertSame(original, items.displayAt(hitbox));
        assertEquals(before, Files.readString(file));
        verify(inventory, never()).setItemInMainHand(any());
        verify(inventory, never()).addItem(any(ItemStack[].class));
        verify(world, never()).dropItemNaturally(any(), any());
    }

    @Test
    void theBundleGestureSuppressesAnAccidentalAirUseOnlyWhileEnabledWithLeather() {
        var bundle = offer(Material.BLUE_BUNDLE);
        var leather = item(Material.LEATHER);
        var ordinary = new PlayerInteractEvent(player, Action.RIGHT_CLICK_AIR, bundle, null, BlockFace.SELF, EquipmentSlot.HAND);
        var vanilla = ordinary.useItemInHand();
        items.place(ordinary);
        assertEquals(vanilla, ordinary.useItemInHand());
        when(inventory.getItemInOffHand()).thenReturn(leather);
        var disabled = new YamlConfiguration();
        disabled.set("bundle-displays", false);
        new PlacedItems(plugin, disabled).place(ordinary);
        assertEquals(vanilla, ordinary.useItemInHand());
        when(player.isSneaking()).thenReturn(false);
        items.place(ordinary);
        assertEquals(vanilla, ordinary.useItemInHand());
        when(player.isSneaking()).thenReturn(true);
        items.place(ordinary);
        assertEquals(Event.Result.DENY, ordinary.useItemInHand());
        assertNotEquals(vanilla, ordinary.useItemInHand());
        verifyNoInteractions(manager);
        verify(inventory, never()).setItemInMainHand(any());
    }

    @Test
    void aPackedDisplayUsesOneProtectionCheckPerPieceAndKeepsTheEmptyBundle() {
        var bundle = offer(Material.RED_BUNDLE);
        var leather = item(Material.LEATHER);
        var empty = item(Material.RED_BUNDLE);
        when(inventory.getItemInMainHand()).thenReturn(bundle);
        when(inventory.getItemInOffHand()).thenReturn(leather);
        var gems = item(Material.DIAMOND);
        var ingot = item(Material.GOLD_INGOT);
        var piece = item(Material.DIAMOND);
        when(gems.getAmount()).thenReturn(2);
        when(gems.clone()).thenReturn(piece);
        var click = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, bundle, support, BlockFace.UP, EquipmentSlot.HAND);
        var checks = new ArrayList<Material>();
        doAnswer(call -> {
            var event = call.<BlockPlaceEvent>getArgument(0);
            assertSame(support, event.getBlockAgainst());
            assertEquals(1, event.getItemInHand().getAmount());
            checks.add(event.getItemInHand().getType());
            items.place(new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, bundle, support, BlockFace.UP, EquipmentSlot.HAND));
            return null;
        }).when(manager).callEvent(any(BlockPlaceEvent.class));
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.packedContents(bundle)).thenReturn(List.of(gems, ingot));
            components.when(() -> ItemComponents.emptyBundle(eq(bundle), anyList())).thenReturn(empty);
            assertTrue(items.handlesPlacement(click));
            items.place(click);
            assertEquals(Event.Result.DENY, click.useItemInHand());
            assertEquals(Event.Result.DENY, click.useInteractedBlock());
            var stack = items.displayAt(hitbox);
            assertNotNull(stack);
            assertEquals(List.of(Material.DIAMOND, Material.DIAMOND, Material.GOLD_INGOT), checks);
            assertEquals(checks, stack.items().stream().map(ItemStack::getType).toList());
            assertEquals(BookModel.rotationFor(BlockFace.NORTH), stack.rotation());
            items.place(new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, bundle, support, BlockFace.UP, EquipmentSlot.HAND));
            turn(); // A second click on the new display must not pick it up.
            assertSame(stack, items.displayAt(hitbox));
        }
        verify(inventory).setItemInMainHand(empty);
        verify(inventory, never()).addItem(any(ItemStack[].class));
        verify(leather, never()).setAmount(anyInt());
        verify(gems, never()).setAmount(anyInt());
        verify(bundle, never()).setAmount(anyInt());
    }

    @ParameterizedTest
    @ValueSource(strings = {"blocked", "side", "denied", "mixed", "large", "hidden", "empty", "category", "invalid",
            "occupied", "slot", "item", "modifier", "death", "sneak", "facing", "unloaded", "reach", "save", "creative"})
    void unpackingRequiresTheWholeArrangementToRemainValid(String reason) throws IOException {
        var bundle = offer(Material.BUNDLE);
        var leather = item(Material.LEATHER);
        var empty = item(Material.BUNDLE);
        when(inventory.getItemInMainHand()).thenReturn(bundle);
        when(inventory.getItemInOffHand()).thenReturn(leather);
        var first = item(Material.EMERALD);
        var last = item(reason.equals("mixed") ? Material.POPPY : Material.DIAMOND);
        if (reason.equals("category")) {
            var disabled = new YamlConfiguration();
            disabled.set("place-treasures", false);
            items = new PlacedItems(plugin, disabled);
        }
        if (reason.equals("large")) when(first.getAmount()).thenReturn(4);
        if (reason.equals("occupied")) when(target.isEmpty()).thenReturn(false);
        if (reason.equals("creative")) when(player.getGameMode()).thenReturn(GameMode.CREATIVE);
        if (reason.equals("reach")) when(player.getEyeLocation()).thenReturn(new Location(world, 0, 70, 9));
        if (reason.equals("save")) Files.createDirectory(folder.resolve("potions.yml.tmp"));
        doNothing().doAnswer(call -> {
            switch (reason) {
                case "denied" -> call.<BlockPlaceEvent>getArgument(0).setBuild(false);
                case "slot" -> when(inventory.getHeldItemSlot()).thenReturn(3);
                case "item" -> when(inventory.getItemInMainHand()).thenReturn(empty);
                case "modifier" -> when(inventory.getItemInOffHand()).thenReturn(stick);
                case "death" -> when(player.isDead()).thenReturn(true);
                case "sneak" -> when(player.isSneaking()).thenReturn(false);
                case "facing" -> when(player.getFacing()).thenReturn(BlockFace.SOUTH);
                case "unloaded" -> when(world.isChunkLoaded(0, 0)).thenReturn(false);
                default -> { }
            }
            return null;
        }).when(manager).callEvent(any(BlockPlaceEvent.class));
        var face = reason.equals("side") ? BlockFace.EAST : BlockFace.UP;
        var click = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, bundle, support, face, EquipmentSlot.HAND);
        if (reason.equals("blocked")) click.setUseInteractedBlock(Event.Result.DENY);
        try (var components = mockStatic(ItemComponents.class)) {
            var contents = reason.equals("empty") ? List.<ItemStack>of() : List.of(first, last);
            components.when(() -> ItemComponents.packedContents(bundle)).thenReturn(contents);
            if (reason.equals("hidden")) components.when(() -> ItemComponents.hidesName(first)).thenReturn(true);
            if (!reason.equals("invalid")) components.when(() -> ItemComponents.emptyBundle(eq(bundle), anyList())).thenReturn(empty);
            items.place(click);
            assertEquals(Event.Result.DENY, click.useItemInHand());
        }
        assertNull(hitbox);
        assertFalse(Files.exists(folder.resolve("potions.yml")));
        verify(inventory, never()).setItemInMainHand(any());
        verify(bundle, never()).setAmount(anyInt());
        verify(world, never()).dropItemNaturally(any(), any());
        if (reason.equals("denied")) verify(manager, times(2)).callEvent(any(BlockPlaceEvent.class));
    }

    @Test
    void repeatUsesACompleteSetFromStorageAndKeepsTheOriginalDisplayInPlace() throws IOException {
        place(Material.EMERALD);
        place(Material.IRON_INGOT);
        turn();
        var source = hitbox;
        var original = items.displayAt(source);
        var destination = preparePull(BlockFace.EAST);
        var table = item(Material.CRAFTING_TABLE);
        var iron = item(Material.IRON_INGOT);
        var gem = item(Material.EMERALD);
        when(inventory.getItemInOffHand()).thenReturn(table);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{null, iron, gem});
        when(inventory.getItem(1)).thenReturn(iron);
        when(inventory.getItem(2)).thenReturn(gem);
        when(original.items().getFirst().isSimilar(gem)).thenReturn(true);
        when(original.top().isSimilar(iron)).thenReturn(true);
        clearInvocations(manager, player);
        try (var components = mockStatic(ItemComponents.class)) {
            turn();
            components.verify(() -> ItemComponents.hidesName(original.top()));
        }
        assertSame(original, items.displayAt(source));
        assertNotSame(source, hitbox);
        assertEquals(List.of(gem, iron), items.displayAt(hitbox).items());
        assertEquals(original.rotation(), items.displayAt(hitbox).rotation());
        var events = inOrder(manager, inventory);
        events.verify(manager).callEvent(argThat(e -> e instanceof BlockPlaceEvent p
                && p.getBlock() == destination && p.getItemInHand() == gem));
        events.verify(manager).callEvent(argThat(e -> e instanceof BlockPlaceEvent p
                && p.getBlock() == destination && p.getItemInHand() == iron));
        verify(manager, never()).callEvent(any(BlockBreakEvent.class));
        events.verify(inventory).setItem(1, null);
        events.verify(inventory).setItem(2, null);
        verify(source, never()).remove();
        verify(table, never()).setAmount(anyInt());
        verify(player).swingHand(EquipmentSlot.HAND);
        assertEquals(2, Files.readString(folder.resolve("potions.yml")).lines().filter(s -> s.contains("world:")).count());
    }

    @ParameterizedTest
    @ValueSource(strings = {"disabled", "short", "hidden", "book", "occupied", "denied", "build", "supplies",
            "tool", "table", "support", "turn", "world", "death", "save"})
    void aRepeatChecksEachPieceBeforeChangingEitherInventoryOrDisplay(String failure) throws IOException {
        if (failure.equals("disabled")) {
            var config = plugin.getConfig();
            config.set("repeat-displays", false);
            items = new PlacedItems(plugin, config);
        }
        Material material = failure.equals("book") ? Material.BOOK : Material.EMERALD;
        place(material);
        place(material);
        var original = hitbox;
        var group = items.displayAt(original);
        var destination = prepareMove(BlockFace.NORTH, Material.STICKY_PISTON, 0, -1);
        var table = item(Material.CRAFTING_TABLE);
        when(inventory.getItemInOffHand()).thenReturn(table);
        var stock = item(material);
        when(stock.getAmount()).thenReturn(failure.equals("short") ? 1 : 2);
        for (var piece : group.items()) when(piece.isSimilar(stock)).thenReturn(true);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{null, stock});
        when(inventory.getItem(1)).thenReturn(stock);
        if (failure.equals("occupied")) assertTrue(items.store(PlacedItems.Position.at(destination), group));
        if (failure.equals("save")) Files.createDirectory(folder.resolve("potions.yml.tmp"));
        String before = Files.readString(folder.resolve("potions.yml"));
        // Simulate a listener changing conditions on the second placement check.
        doNothing().doAnswer(call -> {
            switch (failure) {
                case "denied" -> call.<BlockPlaceEvent>getArgument(0).setCancelled(true);
                case "build" -> call.<BlockPlaceEvent>getArgument(0).setBuild(false);
                case "supplies" -> when(inventory.getItem(1)).thenReturn(null);
                case "tool" -> when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(stick);
                case "table" -> when(inventory.getItemInOffHand()).thenReturn(stick);
                case "support" -> when(destination.isEmpty()).thenReturn(false);
                case "turn" -> when(player.getFacing()).thenReturn(BlockFace.SOUTH);
                case "world" -> when(player.getWorld()).thenReturn(mock(World.class));
                case "death" -> when(player.isDead()).thenReturn(true);
                case "save" -> { }
                default -> fail(failure);
            }
            return null;
        }).when(manager).callEvent(any(BlockPlaceEvent.class));
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.hidesName(group.top())).thenReturn(failure.equals("hidden"));
            turn();
        }
        int checks = switch (failure) {
            case "disabled", "short", "hidden", "book", "occupied" -> 0;
            default -> 2;
        };
        verify(manager, times(checks)).callEvent(any(BlockPlaceEvent.class));
        assertSame(original, hitbox);
        assertSame(group, items.displayAt(original));
        assertEquals(before, Files.readString(folder.resolve("potions.yml")));
        verify(player, never()).swingHand(any());
        verify(inventory, never()).setItem(anyInt(), any());
        verify(stock, never()).setAmount(0);
        if (failure.equals("short")) verify(player).sendActionBar(any(Component.class));
        if (failure.equals("save")) {
            Files.delete(folder.resolve("potions.yml.tmp"));
            try (var components = mockStatic(ItemComponents.class)) {
                turn();
                components.verify(() -> ItemComponents.hidesName(group.top()));
            }
            verify(inventory).setItem(1, null);
            assertNotSame(original, hitbox);
            assertSame(group, items.displayAt(original));
        }
    }

    @Test
    void creativeRepeatRequiresTheActualMatchingItemsWithoutConsumingThem() {
        place(Material.DIAMOND);
        var original = hitbox;
        var pattern = items.displayAt(original);
        prepareMove(BlockFace.WEST, Material.PISTON, -1, 0);
        when(player.getGameMode()).thenReturn(GameMode.CREATIVE);
        var table = item(Material.CRAFTING_TABLE);
        when(inventory.getItemInOffHand()).thenReturn(table);
        var diamond = item(Material.DIAMOND);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{null, diamond});
        when(inventory.getItem(1)).thenReturn(diamond);
        when(pattern.top().isSimilar(diamond)).thenReturn(false, true);
        try (var components = mockStatic(ItemComponents.class)) {
            turn();
            verifyNoInteractions(manager);
            assertSame(original, hitbox);
            turn();
            components.verify(() -> ItemComponents.hidesName(pattern.top()), times(2));
        }
        verify(manager).callEvent(any(BlockPlaceEvent.class));
        verify(inventory, never()).setItem(anyInt(), any());
        assertSame(pattern, items.displayAt(original));
        assertSame(diamond, items.displayAt(hitbox).top());
    }

    @Test
    void splitOnePieceAcrossAChunkBorderAndPushItBackWithoutChangingTheInventory() throws IOException {
        place(Material.DIAMOND);
        place(Material.EMERALD);
        place(Material.IRON_INGOT);
        turn();
        hitbox = spawned.get(spawned.size() - 2);
        var before = items.displayAt(hitbox);
        var selected = before.items().get(1);
        var hopper = item(Material.HOPPER);
        preparePull(BlockFace.EAST);
        when(inventory.getItemInOffHand()).thenReturn(hopper);
        clearInvocations(manager, player);
        turn();
        var split = items.displayAt(hitbox);
        var rest = items.displayAt(spawned.get(spawned.size() - 2));
        assertEquals(List.of(selected), split.items());
        assertEquals(List.of(before.items().getFirst(), before.top()), rest.items());
        assertEquals(before.rotation(), rest.rotation());
        assertEquals(before.rotation(), split.rotation());
        assertEquals(2, Files.readString(folder.resolve("potions.yml")).lines().filter(s -> s.contains("world:")).count());
        var piston = item(Material.STICKY_PISTON);
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(piston);
        turn();
        assertEquals(List.of(before.items().getFirst(), before.top(), selected), items.displayAt(hitbox).items());
        assertEquals(1, Files.readString(folder.resolve("potions.yml")).lines().filter(s -> s.contains("world:")).count());
        verify(manager, times(2)).callEvent(any(BlockBreakEvent.class));
        verify(manager, times(2)).callEvent(any(BlockPlaceEvent.class));
        verify(player, times(2)).swingHand(EquipmentSlot.HAND);
        verify(hopper, never()).setAmount(anyInt());
        verify(piston, never()).setAmount(anyInt());
        verify(inventory, never()).addItem(any(ItemStack[].class));
        verify(world, never()).dropItemNaturally(any(), any());
    }

    @Test
    void aHopperMovesTheTopBookAndRetainsBothOrientations() {
        place(Material.BOOK);
        place(Material.WRITTEN_BOOK);
        var sourceBox = hitbox;
        var original = items.displayAt(hitbox);
        var next = PlacedItems.Position.at(prepareMove(BlockFace.NORTH, Material.PISTON, 0, -1));
        var bottom = item(Material.WRITABLE_BOOK);
        var other = new PlacedStack(List.of(bottom), 270);
        assertTrue(items.store(next, other));
        items.rebuild(next, other);
        hitbox = sourceBox;
        var hopper = item(Material.HOPPER);
        when(inventory.getItemInOffHand()).thenReturn(hopper);
        turn();
        assertEquals(List.of(bottom, original.top()), items.displayAt(hitbox).items());
        assertEquals(270, items.displayAt(hitbox).rotation());
        var source = items.displayAt(spawned.get(spawned.size() - 2));
        assertEquals(List.of(original.items().getFirst()), source.items());
        assertEquals(original.rotation(), source.rotation());
    }

    @ParameterizedTest
    @CsvSource({"LEAD,1,0", "PISTON,-1,1", "STICKY_PISTON,-1,2", "LEAD,1,3"})
    void anIronChainTradesOneMatchingSlotAcrossFullGroupsAndKeepsBothFacings(Material tool, int offset, int slot) {
        var from = PlacedItems.Position.at(target);
        var to = PlacedItems.Position.at(prepareMove(BlockFace.WEST, tool, offset, 0));
        var a = new PlacedStack(List.of(item(Material.POPPY), item(Material.CACTUS),
                item(Material.OAK_SAPLING), item(Material.AZALEA)), 90);
        var b = new PlacedStack(List.of(item(Material.FERN), item(Material.DANDELION),
                item(Material.BLUE_ORCHID), item(Material.ALLIUM)), 270);
        assertTrue(items.store(from, a));
        assertTrue(items.store(to, b));
        items.rebuild(from, a);
        items.rebuild(to, b);
        var chain = item(Material.IRON_CHAIN);
        when(inventory.getItemInOffHand()).thenReturn(chain);
        hitbox = spawned.get(slot);
        turn();
        assertEquals(16, spawned.size());
        var source = items.displayAt(spawned.get(8));
        var other = items.displayAt(hitbox);
        assertEquals(90, source.rotation());
        assertEquals(270, other.rotation());
        for (int i = 0; i < 4; i++) {
            assertSame((i == slot ? b : a).items().get(i), source.items().get(i));
            assertSame((i == slot ? a : b).items().get(i), other.items().get(i));
            assertFalse(items.isHitbox(spawned.get(i)));
            assertFalse(items.isHitbox(spawned.get(i + 4)));
        }
        verify(manager, times(2)).callEvent(any(BlockBreakEvent.class));
        verify(manager, times(2)).callEvent(any(BlockPlaceEvent.class));
        verify(chain, never()).setAmount(anyInt());
        verify(player).swingHand(EquipmentSlot.HAND);
        verify(inventory, never()).addItem(any(ItemStack.class));
        verify(world, never()).dropItemNaturally(any(), any());
    }

    @Test
    void linkedPilesOfDifferentHeightsExposeOnlyTheirTopBooks() {
        place(Material.BOOK);
        place(Material.WRITTEN_BOOK);
        var first = hitbox;
        var pile = items.displayAt(first);
        var destination = PlacedItems.Position.at(preparePull(BlockFace.NORTH));
        var draft = item(Material.WRITABLE_BOOK);
        var other = new PlacedStack(List.of(draft), 270);
        assertTrue(items.store(destination, other));
        items.rebuild(destination, other);
        var chain = item(Material.IRON_CHAIN);
        when(inventory.getItemInOffHand()).thenReturn(chain);
        hitbox = first;
        turn();
        var source = items.displayAt(spawned.get(spawned.size() - 2));
        assertEquals(List.of(pile.items().getFirst(), draft), source.items());
        assertEquals(List.of(pile.top()), items.displayAt(hitbox).items());
        assertEquals(270, items.displayAt(hitbox).rotation());
    }

    @ParameterizedTest
    @ValueSource(strings = {"size", "category", "identical", "missing", "denied", "offhand", "save"})
    void linkedSlotsFailTogetherWithoutMovingOrSpendingAnything(String reason) throws IOException {
        place(Material.DIAMOND);
        var origin = hitbox;
        var before = items.displayAt(origin);
        var destination = PlacedItems.Position.at(preparePull(BlockFace.WEST));
        var other = switch (reason) {
            case "size" -> new PlacedStack(List.of(item(Material.EMERALD), item(Material.IRON_INGOT)));
            case "category" -> new PlacedStack(List.of(item(Material.BOOK)));
            case "identical" -> new PlacedStack(List.of(before.top()));
            default -> new PlacedStack(List.of(item(Material.EMERALD)));
        };
        if (!reason.equals("missing")) {
            assertTrue(items.store(destination, other));
            items.rebuild(destination, other);
        }
        var adjacent = hitbox;
        var chain = item(Material.IRON_CHAIN);
        when(inventory.getItemInOffHand()).thenReturn(chain);
        doAnswer(call -> {
            BlockPlaceEvent event = call.getArgument(0);
            if (event.getBlockPlaced() == target) {
                if (reason.equals("denied")) event.setCancelled(true);
                if (reason.equals("offhand")) when(inventory.getItemInOffHand()).thenReturn(stick);
            }
            return null;
        }).when(manager).callEvent(any(BlockPlaceEvent.class));
        if (reason.equals("save")) Files.createDirectory(folder.resolve("potions.yml.tmp"));
        var saved = Files.readString(folder.resolve("potions.yml"));
        hitbox = origin;
        turn();
        assertEquals(saved, Files.readString(folder.resolve("potions.yml")));
        assertSame(before, items.displayAt(origin));
        if (origin != adjacent) assertSame(other, items.displayAt(adjacent));
        verify(player, never()).swingHand(any());
        verify(chain, never()).setAmount(anyInt());
        if (List.of("size", "category", "identical", "missing").contains(reason)) verifyNoInteractions(manager);
        else verify(manager, times(2)).callEvent(any(BlockPlaceEvent.class));
    }

    @ParameterizedTest
    @CsvSource({"LEAD,1,SURVIVAL", "PISTON,-1,SURVIVAL", "STICKY_PISTON,-1,CREATIVE"})
    void slimeballTradesAdjacentGroupsWithTheirContentsAndOrientation(Material tool, int offset, GameMode mode) throws IOException {
        place(Material.BOOK);
        place(Material.WRITTEN_BOOK);
        var original = hitbox;
        var books = items.displayAt(original);
        var neighbor = prepareMove(BlockFace.WEST, tool, offset, 0);
        var position = PlacedItems.Position.at(neighbor);
        var gems = new PlacedStack(List.of(item(Material.DIAMOND), item(Material.EMERALD)), 270);
        assertTrue(items.store(position, gems));
        items.rebuild(position, gems);
        var adjacent = hitbox;
        var slime = item(Material.SLIME_BALL);
        when(inventory.getItemInOffHand()).thenReturn(slime);
        when(player.getGameMode()).thenReturn(mode);
        hitbox = original;
        turn();
        assertFalse(items.isHitbox(original));
        assertFalse(items.isHitbox(adjacent));
        assertSame(books, items.displayAt(hitbox));
        assertSame(gems, items.displayAt(spawned.get(spawned.size() - 2)));
        var events = inOrder(manager);
        for (var from : List.of(target, neighbor)) {
            events.verify(manager).callEvent(argThat(event -> event instanceof BlockBreakEvent check
                    && check.getBlock() == from && !check.isDropItems()));
            events.verify(manager).callEvent(argThat(event -> event instanceof BlockPlaceEvent check
                    && check.getBlockPlaced() == (from == target ? neighbor : target)));
        }
        assertEquals(2, Files.readString(folder.resolve("potions.yml")).lines().filter(line -> line.contains("world:")).count());
        verify(player).swingHand(EquipmentSlot.HAND);
        verify(slime, never()).setAmount(anyInt());
        verify(inventory.getItem(EquipmentSlot.HAND), never()).setAmount(anyInt());
        verify(inventory, never()).addItem(any(ItemStack.class));
        verify(world, never()).dropItemNaturally(any(), any());
    }

    enum SwapFailure { EMPTY, NO_MODEL, DISABLED, BREAK_FIRST, PLACE_FIRST, BREAK_SECOND, PLACE_SECOND, DENY_BUILD,
        OFFHAND, TURNED, BLOCKED, LOST_CHUNK, FAILED_SAVE }

    @ParameterizedTest
    @EnumSource(SwapFailure.class)
    void aFailedSwapCannotMoveEitherGroupOrOverwriteAnEmptySpace(SwapFailure failure) throws IOException {
        if (failure == SwapFailure.DISABLED) {
            plugin.getConfig().set("place-treasures", false);
            items = new PlacedItems(plugin, plugin.getConfig());
        }
        place(Material.BOOK);
        var first = hitbox;
        var source = items.displayAt(first);
        var block = preparePull(BlockFace.EAST);
        var position = PlacedItems.Position.at(block);
        var gems = new PlacedStack(List.of(item(Material.EMERALD)));
        if (failure != SwapFailure.EMPTY) {
            assertTrue(items.store(position, gems));
            if (failure != SwapFailure.NO_MODEL) items.rebuild(position, gems);
        }
        var second = hitbox;
        var slime = item(Material.SLIME_BALL);
        when(inventory.getItemInOffHand()).thenReturn(slime);
        if (failure == SwapFailure.FAILED_SAVE) Files.createDirectory(folder.resolve("potions.yml.tmp"));
        var saved = Files.readString(folder.resolve("potions.yml"));
        doAnswer(call -> {
            var event = call.getArgument(0);
            if (event instanceof BlockBreakEvent check) {
                if (failure == SwapFailure.BREAK_FIRST && check.getBlock() == target
                        || failure == SwapFailure.BREAK_SECOND && check.getBlock() == block) check.setCancelled(true);
            } else if (event instanceof BlockPlaceEvent check) {
                if (check.getBlockPlaced() == block) {
                    if (failure == SwapFailure.PLACE_FIRST) check.setCancelled(true);
                } else {
                    // Neither end can be picked up during the last callback.
                    assertNull(items.displayAt(first));
                    assertNull(items.displayAt(second));
                    switch (failure) {
                        case PLACE_SECOND -> check.setCancelled(true);
                        case DENY_BUILD -> check.setBuild(false);
                        case OFFHAND -> when(inventory.getItemInOffHand()).thenReturn(stick);
                        case TURNED -> when(player.getFacing()).thenReturn(BlockFace.NORTH);
                        case BLOCKED -> when(target.isEmpty()).thenReturn(false);
                        case LOST_CHUNK -> when(world.isChunkLoaded(-1, 0)).thenReturn(false);
                        default -> {}
                    }
                }
            }
            return null;
        }).when(manager).callEvent(any());
        hitbox = first;
        turn();
        assertSame(source, items.displayAt(first));
        if (second != first) assertSame(gems, items.displayAt(second));
        assertEquals(saved, Files.readString(folder.resolve("potions.yml")));
        verify(player, never()).swingHand(any());
        verify(first, never()).remove();
        verify(second, never()).remove();
        if (failure == SwapFailure.EMPTY || failure == SwapFailure.NO_MODEL || failure == SwapFailure.DISABLED) {
            verifyNoInteractions(manager);
        }
        if (failure == SwapFailure.FAILED_SAVE) {
            Files.delete(folder.resolve("potions.yml.tmp"));
            turn();
            assertSame(source, items.displayAt(hitbox));
            assertFalse(items.isHitbox(first));
        }
    }

    enum SplitFailure { FULL, WRONG_GROUP, FAILED_SPAWN, LOST_MODEL, DENIED, LOST_HOPPER, FAILED_SAVE }

    @ParameterizedTest
    @EnumSource(SplitFailure.class)
    void aFailedTransferKeepsBothExistingGroups(SplitFailure failure) throws IOException {
        place(Material.EMERALD);
        place(Material.IRON_INGOT);
        var origin = hitbox;
        var source = items.displayAt(origin);
        var destination = PlacedItems.Position.at(preparePull(BlockFace.WEST));
        var piece = item(failure == SplitFailure.WRONG_GROUP ? Material.BOOK : Material.DIAMOND);
        var group = new PlacedStack(failure == SplitFailure.FULL ? List.of(piece, piece, piece, piece) : List.of(piece));
        assertTrue(items.store(destination, group));
        if (failure == SplitFailure.FAILED_SPAWN) {
            var rejected = mock(BlockDisplay.class);
            when(rejected.isDead()).thenReturn(true);
            when(world.spawn(any(Location.class), eq(BlockDisplay.class), ArgumentMatchers.<Consumer<BlockDisplay>>any()))
                    .thenReturn(rejected);
        }
        items.rebuild(destination, group);
        var neighbor = hitbox;
        var hopper = item(Material.HOPPER);
        when(inventory.getItemInOffHand()).thenReturn(hopper);
        if (failure == SplitFailure.FAILED_SAVE) Files.createDirectory(folder.resolve("potions.yml.tmp"));
        if (failure == SplitFailure.DENIED || failure == SplitFailure.LOST_HOPPER || failure == SplitFailure.LOST_MODEL) {
            doAnswer(call -> {
                if (failure == SplitFailure.DENIED) call.<BlockPlaceEvent>getArgument(0).setCancelled(true);
                else if (failure == SplitFailure.LOST_MODEL) items.rebuild(destination, null);
                else when(inventory.getItemInOffHand()).thenReturn(stick);
                return null;
            }).when(manager).callEvent(any(BlockPlaceEvent.class));
        }
        var saved = Files.readString(folder.resolve("potions.yml"));
        hitbox = origin;
        turn();
        assertSame(source, items.displayAt(origin));
        if (failure == SplitFailure.LOST_MODEL) assertFalse(items.isHitbox(neighbor));
        else if (failure != SplitFailure.FAILED_SPAWN) assertSame(group, items.displayAt(neighbor));
        assertEquals(saved, Files.readString(folder.resolve("potions.yml")));
        verify(player, never()).swingHand(any());
        verify(origin, never()).remove();
        if (failure != SplitFailure.LOST_MODEL) verify(neighbor, never()).remove();
        if (failure == SplitFailure.FULL || failure == SplitFailure.WRONG_GROUP || failure == SplitFailure.FAILED_SPAWN) {
            verifyNoInteractions(manager);
        }
    }

    @Test
    void aPushRequiresBothEndsInReachAndTheSamePistonAfterEachProtectionCheck() throws IOException {
        place(Material.BOOK);
        var original = hitbox;
        var destination = prepareMove(BlockFace.EAST, Material.PISTON, 1, 0);
        var piston = inventory.getItem(EquipmentSlot.HAND);
        String saved = Files.readString(folder.resolve("potions.yml"));
        when(player.getEyeLocation()).thenReturn(new Location(world, -5, 70.5, .5));
        turn();
        verify(manager, never()).callEvent(any());
        verify(world, never()).getBlockAt(destination.getLocation());
        when(player.getEyeLocation()).thenReturn(new Location(world, -3, 70.5, .5));
        var lead = item(Material.LEAD);
        doAnswer(call -> {
            when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(lead);
            return null;
        }).doNothing().when(manager).callEvent(any(BlockBreakEvent.class));
        turn();
        verify(manager, never()).callEvent(any(BlockPlaceEvent.class));
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(piston);
        doAnswer(call -> {
            when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(lead);
            return null;
        }).when(manager).callEvent(any(BlockPlaceEvent.class));
        turn();
        verify(manager).callEvent(any(BlockPlaceEvent.class));
        assertSame(original, hitbox);
        assertTrue(items.isHitbox(original));
        assertEquals(saved, Files.readString(folder.resolve("potions.yml")));
        verify(player, never()).swingHand(any());
        verify(inventory, never()).addItem(any(ItemStack.class));
        verify(piston, never()).setAmount(anyInt());
    }

    enum PullFailure { DENIED_BREAK, DENIED_PLACE, NO_BUILD, UNLOADED, UNSENT, DISTANT, OCCUPIED, OBSTRUCTED, BORDER,
        BLOCKED_DURING_BREAK, LOST_SUPPORT, TURNED, LOST_LEAD, OFFHAND, DEATH, SAVE }

    @ParameterizedTest
    @EnumSource(PullFailure.class)
    void aFailedPullKeepsTheSourceModelAndFile(PullFailure reason) throws IOException {
        place(Material.BOOK);
        var original = hitbox;
        var before = items.displayAt(original);
        var destination = preparePull(BlockFace.EAST);
        switch (reason) {
            case UNLOADED -> when(world.isChunkLoaded(-1, 0)).thenReturn(false);
            case UNSENT -> when(player.isChunkSent(Chunk.getChunkKey(-1, 0))).thenReturn(false);
            case DISTANT -> when(player.getEyeLocation()).thenReturn(new Location(world, 30, 70, 0));
            case OCCUPIED -> assertTrue(items.store(PlacedItems.Position.at(destination), before));
            case OBSTRUCTED -> when(destination.isEmpty()).thenReturn(false);
            case BORDER -> when(world.getWorldBorder().isInside(destination.getLocation())).thenReturn(false);
            case DENIED_BREAK, BLOCKED_DURING_BREAK -> doAnswer(call -> {
                if (reason == PullFailure.DENIED_BREAK) call.<BlockBreakEvent>getArgument(0).setCancelled(true);
                else when(destination.isEmpty()).thenReturn(false);
                return null;
            }).when(manager).callEvent(any(BlockBreakEvent.class));
            case SAVE -> Files.createDirectory(folder.resolve("potions.yml.tmp"));
            default -> doAnswer(call -> {
                switch (reason) {
                    case DENIED_PLACE -> call.<BlockPlaceEvent>getArgument(0).setCancelled(true);
                    case NO_BUILD -> call.<BlockPlaceEvent>getArgument(0).setBuild(false);
                    case LOST_SUPPORT -> when(support.getBlockData().isFaceSturdy(BlockFace.UP, BlockSupport.FULL)).thenReturn(false);
                    case TURNED -> when(player.getFacing()).thenReturn(BlockFace.SOUTH);
                    case LOST_LEAD -> when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(stick);
                    case OFFHAND -> when(inventory.getItemInOffHand()).thenReturn(stick);
                    case DEATH -> when(player.isDead()).thenReturn(true);
                    default -> fail(reason.toString());
                }
                return null;
            }).when(manager).callEvent(any(BlockPlaceEvent.class));
        }
        var saved = Files.readString(folder.resolve("potions.yml"));
        turn();
        assertSame(original, hitbox);
        assertSame(before, items.displayAt(original));
        assertEquals(saved, Files.readString(folder.resolve("potions.yml")));
        verify(original, never()).remove();
        verify(player, never()).swingHand(any());
        if (reason == PullFailure.UNLOADED || reason == PullFailure.UNSENT) {
            verify(world, never()).getBlockAt(destination.getLocation());
        }
        if (reason == PullFailure.SAVE) {
            Files.delete(folder.resolve("potions.yml.tmp"));
            turn();
            assertFalse(items.isHitbox(original));
            assertSame(before, items.displayAt(hitbox));
        }
    }

    @Test
    void theDestinationRemainsReservedDuringProtectionCallbacks() {
        place(Material.GLASS_BOTTLE);
        var before = items.displayAt(hitbox);
        Block destination = preparePull(BlockFace.WEST);
        var supportBlock = mock(Block.class);
        var data = support.getBlockData();
        when(supportBlock.getBlockData()).thenReturn(data);
        when(supportBlock.getRelative(BlockFace.UP)).thenReturn(destination);
        doAnswer(call -> {
            var book = item(Material.BOOK);
            items.place(new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, book, supportBlock,
                    BlockFace.UP, EquipmentSlot.HAND));
            verify(book, never()).setAmount(anyInt());
            return null;
        }).doNothing().when(manager).callEvent(any(BlockPlaceEvent.class));
        turn();
        verify(manager).callEvent(any(BlockPlaceEvent.class));
        assertSame(before, items.displayAt(hitbox));
    }

    @Test
    void protectionCallbacksCannotStartAnotherMoveOrPickupOfTheSamePile() {
        place(Material.BOOK);
        place(Material.WRITTEN_BOOK);
        var before = items.displayAt(hitbox);
        preparePull(BlockFace.NORTH);
        doAnswer(call -> {
            assertNull(items.displayAt(hitbox));
            turn();
            var lead = inventory.getItem(EquipmentSlot.HAND);
            var empty = inventory.getItemInOffHand();
            when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(empty);
            turn();
            when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(lead);
            return null;
        }).when(manager).callEvent(any(BlockPlaceEvent.class));
        turn();
        verify(manager).callEvent(any(BlockBreakEvent.class));
        verify(manager).callEvent(any(BlockPlaceEvent.class));
        verify(inventory, never()).addItem(any(ItemStack.class));
        assertSame(before, items.displayAt(hitbox));
    }

    @ParameterizedTest
    @EnumSource(value = Material.class, names = {"BOOK", "APPLE", "GOLD_INGOT"})
    void turnsInPlaceSavesTheAngleAndNeverConsumesTheStick(Material type) throws IOException {
        place(type);
        for (int angle : List.of(90, 180, 270, 0)) {
            Interaction previous = hitbox;
            turn();
            assertTrue(Files.readString(folder.resolve("potions.yml")).contains("rotation: " + angle + ".0"));
            verify(previous).remove();
            assertFalse(items.isHitbox(previous));
            assertEquals(type, items.hoverTarget(hitbox).item().getType());
        }
        verify(manager, times(4)).callEvent(any(BlockPlaceEvent.class));
        verify(stick, never()).setAmount(anyInt());
        verify(player, times(4)).swingHand(EquipmentSlot.HAND);
    }

    @Test
    void offhandPaperReversesTheTurnAndFeatherCycleWithoutLeavingEitherHand() throws IOException {
        place(Material.WRITTEN_BOOK);
        place(Material.BOOK);
        place(Material.ENCHANTED_BOOK);
        var empty = inventory.getItemInOffHand();
        var paper = item(Material.PAPER);
        var feather = item(Material.FEATHER);
        when(inventory.getItemInOffHand()).thenReturn(paper);
        turn();
        assertTrue(Files.readString(folder.resolve("potions.yml")).contains("rotation: 270.0"));
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(feather);
        turn();
        assertEquals(Material.WRITTEN_BOOK, items.hoverTarget(hitbox).item().getType());
        when(inventory.getItemInOffHand()).thenReturn(empty);
        turn();
        assertEquals(Material.ENCHANTED_BOOK, items.hoverTarget(hitbox).item().getType());
        assertEquals(3, items.hoverTarget(hitbox).books());
        verify(manager, times(3)).callEvent(any(BlockPlaceEvent.class));
        verify(paper, never()).setAmount(anyInt());
        verify(feather, never()).setAmount(anyInt());
        verify(inventory, never()).addItem(any(ItemStack[].class));
    }

    private List<Interaction> prepareLinkedDisplays(Material single) {
        var from = PlacedItems.Position.at(target);
        var to = PlacedItems.Position.at(prepareMove(BlockFace.NORTH, Material.BRUSH, 3, 1));
        var a = new PlacedStack(List.of(item(single)), 90);
        var b = new PlacedStack(List.of(item(Material.FERN), item(Material.DANDELION),
                item(Material.BLUE_ORCHID), item(Material.ALLIUM)), 270);
        assertTrue(items.store(from, a));
        assertTrue(items.store(to, b));
        items.rebuild(from, a);
        items.rebuild(to, b);
        var chain = item(Material.IRON_CHAIN);
        when(inventory.getItemInOffHand()).thenReturn(chain);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        for (var box : spawned) {
            when(box.getWorld()).thenReturn(world);
            var position = box == spawned.getFirst() ? from : to;
            when(box.getX()).thenReturn(position.x() + .5);
            when(box.getZ()).thenReturn(position.z() + .5);
            when(box.isValid()).thenReturn(true);
            when(box.isTrackedBy(player)).thenReturn(true);
            when(world.getEntity(box.getUniqueId())).thenReturn(box);
            when(player.canSee(box)).thenReturn(true);
            when(player.hasLineOfSight(box)).thenReturn(true);
        }
        return List.copyOf(spawned);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aBrushAndChainTradeAnyTwoSlotsAcrossDifferentSizedGroups(boolean reverse) {
        var boxes = prepareLinkedDisplays(Material.POPPY);
        var single = boxes.getFirst();
        var corner = boxes.getLast();
        var a = items.displayAt(single);
        var b = items.displayAt(corner);
        pick(reverse ? corner : single);
        verifyNoInteractions(manager);
        when(player.getFacing()).thenReturn(BlockFace.SOUTH);
        pick(reverse ? single : corner);
        verify(manager, times(2)).callEvent(any(BlockBreakEvent.class));
        verify(manager, times(2)).callEvent(any(BlockPlaceEvent.class));
        var one = items.displayAt(spawned.get(reverse ? 5 : 9));
        var four = items.displayAt(spawned.get(reverse ? 6 : 5));
        assertEquals(90, one.rotation());
        assertEquals(270, four.rotation());
        assertEquals(List.of(b.top()), one.items());
        assertEquals(b.items().subList(0, 3), four.items().subList(0, 3));
        assertSame(a.top(), four.top());
        boxes.forEach(box -> assertFalse(items.isHitbox(box)));
        verify(inventory, never()).addItem(any(ItemStack[].class));
        verify(inventory.getItemInOffHand(), never()).setAmount(anyInt());
        verify(player).swingHand(EquipmentSlot.HAND);
    }

    enum LinkFailure { SAME_TABLE, DIFFERENT_KIND, WRONG_MODIFIER, HIDDEN, WALL, REMOVED, OUT_OF_RANGE, DISABLED, UNSENT_PATH,
        DENIED_SECOND_BREAK, DENIED_FINAL_PLACE, LOST_SIGHT, CHANGED_TOOL, FAILED_SAVE }

    @ParameterizedTest
    @EnumSource(LinkFailure.class)
    void aFailedCrossTableTradePreservesBothDisplaysAndTheSave(LinkFailure failure) throws IOException {
        if (failure == LinkFailure.DISABLED) {
            plugin.getConfig().set("place-plants", false);
            items = new PlacedItems(plugin, plugin.getConfig());
        }
        var boxes = prepareLinkedDisplays(failure == LinkFailure.DIFFERENT_KIND ? Material.APPLE : Material.POPPY);
        var single = boxes.getFirst();
        var corner = boxes.getLast();
        var a = items.displayAt(single);
        var b = items.displayAt(corner);
        var saved = Files.readString(folder.resolve("potions.yml"));
        pick(single);
        switch (failure) {
            case SAME_TABLE -> pick(single);
            case DIFFERENT_KIND, DISABLED -> {}
            case WRONG_MODIFIER -> {
                var string = item(Material.STRING);
                when(inventory.getItemInOffHand()).thenReturn(string);
            }
            case HIDDEN -> when(player.canSee(single)).thenReturn(false);
            case WALL -> when(player.hasLineOfSight(single)).thenReturn(false);
            case UNSENT_PATH -> {
                when(player.getEyeLocation()).thenReturn(new Location(world, -.5, 71, -.5));
                when(world.isChunkLoaded(-1, -1)).thenReturn(true);
            }
            case REMOVED -> when(world.getEntity(single.getUniqueId())).thenReturn(null);
            case OUT_OF_RANGE -> when(player.getEyeLocation()).thenReturn(new Location(world, 7, 71, 1));
            case DENIED_SECOND_BREAK -> doNothing().doAnswer(call -> {
                call.getArgument(0, BlockBreakEvent.class).setCancelled(true);
                return null;
            }).when(manager).callEvent(any(BlockBreakEvent.class));
            case DENIED_FINAL_PLACE, LOST_SIGHT, CHANGED_TOOL -> doNothing().doAnswer(call -> {
                if (failure == LinkFailure.LOST_SIGHT) when(player.canSee(corner)).thenReturn(false);
                if (failure == LinkFailure.CHANGED_TOOL) when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(stick);
                if (failure == LinkFailure.DENIED_FINAL_PLACE) call.getArgument(0, BlockPlaceEvent.class).setBuild(false);
                return null;
            }).when(manager).callEvent(any(BlockPlaceEvent.class));
            case FAILED_SAVE -> Files.createDirectory(folder.resolve("potions.yml.tmp"));
        }
        pick(corner);
        assertSame(a, items.displayAt(single));
        assertSame(b, items.displayAt(corner));
        assertEquals(saved, Files.readString(folder.resolve("potions.yml")));
        if (failure == LinkFailure.UNSENT_PATH) verify(player, never()).hasLineOfSight(single);
        verify(player, never()).swingHand(any());
        verify(world, never()).dropItemNaturally(any(), any());
    }

    private List<Interaction> selectPieces() {
        place(Material.BREAD);
        place(Material.APPLE);
        place(Material.COOKIE);
        place(Material.CARROT);
        var group = List.copyOf(spawned.subList(spawned.size() - 4, spawned.size()));
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.isChunkSent(anyLong())).thenReturn(true);
        when(player.getEyeLocation()).thenReturn(new Location(world, .5, 71, 3));
        var brush = item(Material.BRUSH);
        var string = item(Material.STRING);
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(brush);
        when(inventory.getItemInOffHand()).thenReturn(string);
        for (var box : group) {
            when(box.isTrackedBy(player)).thenReturn(true);
            when(player.canSee(box)).thenReturn(true);
        }
        return group;
    }

    private void pick(Interaction part) {
        var event = new PlayerInteractEntityEvent(player, part, EquipmentSlot.HAND);
        items.interact(event);
        assertTrue(event.isCancelled());
    }

    @Test
    void stringSwapsOppositePiecesOnlyAfterTheSecondChoiceAndApproval() throws IOException {
        var group = selectPieces();
        var original = items.displayAt(group.getFirst());
        String saved = Files.readString(folder.resolve("potions.yml"));
        pick(group.getFirst());
        verify(player).sendActionBar(Component.text("Piece selected · Pick another within 15s", NamedTextColor.AQUA));
        assertSame(original, items.displayAt(group.getFirst()));
        assertEquals(saved, Files.readString(folder.resolve("potions.yml")));
        verifyNoInteractions(manager);
        pick(group.getLast());
        verify(manager).callEvent(any(BlockPlaceEvent.class));
        verify(player).swingHand(EquipmentSlot.HAND);
        var changed = items.displayAt(hitbox);
        assertEquals(original.rotation(), changed.rotation());
        assertEquals(List.of(Material.CARROT, Material.APPLE, Material.COOKIE, Material.BREAD),
                changed.items().stream().map(ItemStack::getType).toList());
        group.forEach(box -> assertFalse(items.isHitbox(box)));
        verify(inventory, never()).addItem(any(ItemStack[].class));
        verify(inventory.getItemInOffHand(), never()).setAmount(anyInt());
        verify(inventory.getItem(EquipmentSlot.HAND), never()).setItemMeta(any());
    }

    enum SelectFailure { SAME, HIDDEN, OUT_OF_REACH, OTHER_PLAYER, EXPIRED, QUIT, DEATH, DENIED, CHANGED_TOOL, SAVE }

    @ParameterizedTest
    @EnumSource(SelectFailure.class)
    void noPartialSwapOnCancellationOrLostSelection(SelectFailure failure) throws IOException {
        var group = selectPieces();
        var original = items.displayAt(group.getFirst());
        String saved = Files.readString(folder.resolve("potions.yml"));
        pick(group.getFirst());
        switch (failure) {
            case SAME -> pick(group.getFirst());
            case HIDDEN -> when(player.canSee(group.getLast())).thenReturn(false);
            case OUT_OF_REACH -> when(player.getEyeLocation()).thenReturn(new Location(world, .5, 71, 8));
            case OTHER_PLAYER -> when(player.getUniqueId()).thenReturn(UUID.randomUUID());
            case EXPIRED -> {
                when(world.isChunkLoaded(0, 0)).thenReturn(false);
                for (int i = 0; i < 30; i++) items.validate();
                when(world.isChunkLoaded(0, 0)).thenReturn(true);
            }
            case QUIT -> items.forgetViewer(player.getUniqueId());
            case DEATH -> {
                var death = mock(PlayerDeathEvent.class);
                when(death.getEntity()).thenReturn(player);
                items.onDeath(death);
            }
            case DENIED -> doAnswer(call -> {
                call.getArgument(0, BlockPlaceEvent.class).setCancelled(true);
                return null;
            }).when(manager).callEvent(any(BlockPlaceEvent.class));
            case CHANGED_TOOL -> doAnswer(call -> {
                when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(stick);
                return null;
            }).when(manager).callEvent(any(BlockPlaceEvent.class));
            case SAVE -> Files.createDirectory(folder.resolve("potions.yml.tmp"));
        }
        pick(group.getLast());
        assertSame(original, items.displayAt(group.getFirst()));
        assertEquals(saved, Files.readString(folder.resolve("potions.yml")));
        verify(player, never()).swingHand(any());
    }

    @Test
    void anInterveningEditInvalidatesTheFirstChoiceEvenIfTheGroupSizeIsUnchanged() {
        var group = selectPieces();
        pick(group.getFirst());
        var brush = inventory.getItem(EquipmentSlot.HAND);
        var string = inventory.getItemInOffHand();
        var empty = item(Material.AIR);
        when(empty.isEmpty()).thenReturn(true);
        when(inventory.getItemInOffHand()).thenReturn(empty);
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(stick);
        pick(group.getLast());
        var rotated = items.displayAt(hitbox);
        assertNotSame(group.getLast(), hitbox);
        when(hitbox.isTrackedBy(player)).thenReturn(true);
        when(player.canSee(hitbox)).thenReturn(true);
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(brush);
        when(inventory.getItemInOffHand()).thenReturn(string);
        pick(hitbox);
        verify(manager).callEvent(any(BlockPlaceEvent.class));
        verify(player).sendActionBar(Component.text("Selection cleared", NamedTextColor.GRAY));
        assertSame(rotated, items.displayAt(hitbox));
    }

    @Test
    void brushingWithPaperSwapsWithThePreviousNeighbor() {
        place(Material.BREAD);
        place(Material.COOKIE);
        place(Material.APPLE);
        var brush = item(Material.BRUSH);
        var paper = item(Material.PAPER);
        when(inventory.getItemInOffHand()).thenReturn(paper);
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(brush);
        turn();
        assertEquals(Material.COOKIE, items.hoverTarget(hitbox).item().getType());
        verify(brush, never()).setItemMeta(any());
        verify(paper, never()).setAmount(anyInt());
    }

    @Test
    void changingDirectionDuringProtectionCancelsTheEditInBothDirections() throws IOException {
        place(Material.BOOK);
        var initial = hitbox;
        String saved = Files.readString(folder.resolve("potions.yml"));
        var empty = inventory.getItemInOffHand();
        var paper = item(Material.PAPER);
        doAnswer(call -> {
            when(inventory.getItemInOffHand()).thenReturn(paper);
            return null;
        }).doAnswer(call -> {
            when(inventory.getItemInOffHand()).thenReturn(empty);
            return null;
        }).when(manager).callEvent(any(BlockPlaceEvent.class));
        turn();
        turn();
        verify(manager, times(2)).callEvent(any(BlockPlaceEvent.class));
        assertSame(initial, hitbox);
        assertEquals(saved, Files.readString(folder.resolve("potions.yml")));
        verify(player, never()).swingHand(any());
    }

    @ParameterizedTest
    @EnumSource(value = Material.class, names = {"LEAD", "PISTON", "STICKY_PISTON"})
    void paperDoesNotEnableMovementWithAnOccupiedOffhand(Material type) {
        place(Material.BOOK);
        var tool = item(type);
        var paper = item(Material.PAPER);
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(tool);
        when(inventory.getItemInOffHand()).thenReturn(paper);
        turn();
        verifyNoInteractions(manager);
        verify(player, never()).getFacing();
        assertEquals(Material.BOOK, items.hoverTarget(hitbox).item().getType());
    }

    @Test
    void aRejectedBrushEditLeavesTheTargetsAndFileUntouched() throws IOException {
        place(Material.EMERALD);
        place(Material.IRON_INGOT);
        Interaction original = hitbox;
        String saved = Files.readString(folder.resolve("potions.yml"));
        var brush = item(Material.BRUSH);
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(brush);
        doAnswer(call -> {
            call.<BlockPlaceEvent>getArgument(0).setCancelled(true);
            return null;
        }).doAnswer(call -> {
            when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(stick);
            return null;
        }).doNothing().when(manager).callEvent(any(BlockPlaceEvent.class));
        turn();
        turn();
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(brush);
        Files.createDirectory(folder.resolve("potions.yml.tmp"));
        turn();
        assertSame(original, hitbox);
        assertEquals(saved, Files.readString(folder.resolve("potions.yml")));
        verify(manager, times(3)).callEvent(any(BlockPlaceEvent.class));
        verify(player, never()).playSound(any(Location.class), anyString(), any(), anyFloat(), anyFloat());
        verify(player, never()).swingHand(any());
    }

    @ParameterizedTest
    @CsvSource({"DIAMOND,GOLD_INGOT", "BREAD,APPLE", "GLASS_BOTTLE,HONEY_BOTTLE"})
    void brushingSwapsVisibleTargetsWithoutUsingTheBrush(Material left, Material right) {
        place(left);
        place(right);
        Interaction old = hitbox;
        var brush = item(Material.BRUSH);
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(brush);
        assertEquals(right, items.hoverTarget(hitbox).item().getType());
        turn();
        assertFalse(items.isHitbox(old));
        assertEquals(left, items.hoverTarget(hitbox).item().getType());
        turn();
        assertEquals(right, items.hoverTarget(hitbox).item().getType());
        verify(manager, times(2)).callEvent(argThat(e -> e instanceof BlockPlaceEvent change
                && change.getItemInHand().getType() == Material.BRUSH));
        verify(player, times(2)).playSound(any(Location.class), eq("minecraft:item.brush.brushing.generic"),
                eq(SoundCategory.BLOCKS), anyFloat(), anyFloat());
        verify(brush, never()).setAmount(anyInt());
        verify(brush, never()).setItemMeta(any());
        verify(inventory, never()).addItem(any(ItemStack[].class));
    }

    @ParameterizedTest
    @EnumSource(value = Material.class, names = {"BOOK", "GLASS_BOTTLE", "APPLE", "DIAMOND"})
    void brushingSingletonsAndBookPilesNeverPicksThemUp(Material material) {
        place(material);
        if (material == Material.BOOK) place(material);
        var brush = item(Material.BRUSH);
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(brush);
        turn();
        verifyNoInteractions(manager);
        assertEquals(material, items.hoverTarget(hitbox).item().getType());
        verify(player, never()).swingHand(any());
    }

    @Test
    void featherBrowsesThePileInOrderWithoutChangingItsFacingOrTakingAnyBooks() throws IOException {
        place(Material.WRITTEN_BOOK);
        var bottom = items.hoverTarget(hitbox).item();
        place(Material.ENCHANTED_BOOK);
        var middle = items.hoverTarget(hitbox).item();
        place(Material.WRITTEN_BOOK);
        var top = items.hoverTarget(hitbox).item();
        turn();
        var feather = item(Material.FEATHER);
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(feather);
        clearInvocations(manager);
        for (var next : List.of(middle, bottom, top)) {
            var previous = hitbox;
            turn();
            assertFalse(items.isHitbox(previous));
            assertSame(next, items.hoverTarget(hitbox).item());
            assertEquals(3, items.hoverTarget(hitbox).books());
            assertTrue(Files.readString(folder.resolve("potions.yml")).contains("rotation: 90.0"));
        }
        verify(manager, times(3)).callEvent(argThat(event -> event instanceof BlockPlaceEvent change
                && change.getItemInHand().getType() == Material.FEATHER));
        verify(feather, never()).setAmount(anyInt());
        verify(player, times(3)).playSound(target.getLocation(), "minecraft:item.book.page_turn",
                SoundCategory.BLOCKS, .6f, 1f);
        verify(inventory, never()).addItem(any(ItemStack.class));
    }

    @Test
    void interruptedBrowsingPreservesTheOriginalTopBook() throws IOException {
        place(Material.BOOK);
        place(Material.WRITTEN_BOOK);
        var feather = item(Material.FEATHER);
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(feather);
        var original = hitbox;
        var saved = Files.readString(folder.resolve("potions.yml"));
        doAnswer(call -> {
            call.<BlockPlaceEvent>getArgument(0).setCancelled(true);
            return null;
        }).doAnswer(call -> {
            when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(stick);
            return null;
        }).doNothing().when(manager).callEvent(any(BlockPlaceEvent.class));
        turn();
        turn();
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(feather);
        Files.createDirectory(folder.resolve("potions.yml.tmp"));
        turn();
        assertSame(original, hitbox);
        assertEquals(Material.WRITTEN_BOOK, items.hoverTarget(hitbox).item().getType());
        assertEquals(saved, Files.readString(folder.resolve("potions.yml")));
        verify(manager, times(3)).callEvent(any(BlockPlaceEvent.class));
        verify(player, never()).swingHand(any());
        verify(player, never()).playSound(any(Location.class), anyString(), any(), anyFloat(), anyFloat());
    }

    @ParameterizedTest
    @EnumSource(value = Material.class, names = {"WRITTEN_BOOK", "GLASS_BOTTLE", "APPLE"})
    void featherDoesNotRetrieveASingleItem(Material type) {
        place(type);
        var feather = item(Material.FEATHER);
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(feather);
        turn();
        verifyNoInteractions(manager);
        assertEquals(type, items.hoverTarget(hitbox).item().getType());
        verify(player, never()).swingHand(any());
    }

    @Test
    void holdingAShieldOrEquippingItDuringProtectionChecksPreventsRotation() throws IOException {
        place(Material.BOOK);
        var original = Files.readString(folder.resolve("potions.yml"));
        var empty = inventory.getItemInOffHand();
        var shield = item(Material.SHIELD);
        when(inventory.getItemInOffHand()).thenReturn(shield);
        turn();
        verifyNoInteractions(manager);
        when(inventory.getItemInOffHand()).thenReturn(empty);
        doAnswer(call -> {
            when(inventory.getItemInOffHand()).thenReturn(shield);
            return null;
        }).when(manager).callEvent(any(BlockPlaceEvent.class));
        turn();
        verify(manager).callEvent(any(BlockPlaceEvent.class));
        verify(player, never()).swingHand(any());
        verify(hitbox, never()).remove();
        assertEquals(original, Files.readString(folder.resolve("potions.yml")));
    }

    @ParameterizedTest
    @EnumSource(value = Material.class, names = {"BOOK", "APPLE", "GLASS_BOTTLE", "EMERALD"})
    void aSingleMainHandClickUsesAPlaceableOffhandInsteadOfRotatingOrRetrieving(Material type) {
        place(type);
        Interaction original = hitbox;
        if (type == Material.APPLE) {
            var empty = inventory.getItemInOffHand();
            when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(empty);
        }
        var offhand = item(type);
        when(inventory.getItemInOffHand()).thenReturn(offhand);
        when(inventory.getItem(EquipmentSlot.OFF_HAND)).thenReturn(offhand);
        when(player.isSneaking()).thenReturn(type != Material.BOOK);
        turn();
        verify(manager).callEvent(argThat(event -> event instanceof BlockPlaceEvent placement
                && placement.getHand() == EquipmentSlot.OFF_HAND));
        verify(offhand).setAmount(0);
        verify(player).swingHand(EquipmentSlot.OFF_HAND);
        verify(stick, never()).setAmount(anyInt());
        verify(inventory, never()).addItem(any(ItemStack.class));
        assertFalse(items.isHitbox(original));
        assertTrue(items.isHitbox(hitbox));
        // A second packet for the old target cannot add twice.
        items.interact(new PlayerInteractEntityEvent(player, original, EquipmentSlot.OFF_HAND));
        verify(offhand).setAmount(0);
        verifyNoMoreInteractions(manager);
    }

    @Test
    void mainHandHasPriorityWhenBothHandsCanAddABook() {
        place(Material.BOOK);
        var main = item(Material.WRITTEN_BOOK);
        var off = item(Material.BOOK);
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(main);
        when(inventory.getItemInOffHand()).thenReturn(off);
        when(inventory.getItem(EquipmentSlot.OFF_HAND)).thenReturn(off);
        turn();
        verify(main).setAmount(0);
        verify(off, never()).setAmount(anyInt());
        verify(player).swingHand(EquipmentSlot.HAND);
        assertEquals(Material.WRITTEN_BOOK, items.hoverTarget(hitbox).item().getType());
    }

    @Test
    void anOffhandChangedByTheProtectionCheckLeavesThePileIntact() throws IOException {
        place(Material.BOOK);
        var original = Files.readString(folder.resolve("potions.yml"));
        var book = item(Material.WRITTEN_BOOK);
        when(inventory.getItemInOffHand()).thenReturn(book);
        when(inventory.getItem(EquipmentSlot.OFF_HAND)).thenReturn(book);
        doAnswer(call -> {
            when(inventory.getItem(EquipmentSlot.OFF_HAND)).thenReturn(null);
            return null;
        }).when(manager).callEvent(any(BlockPlaceEvent.class));
        turn();
        verify(manager).callEvent(any(BlockPlaceEvent.class));
        verify(hitbox, never()).remove();
        verify(book, never()).setAmount(0);
        verify(player, never()).swingHand(any());
        assertEquals(original, Files.readString(folder.resolve("potions.yml")));
    }

    @Test
    void aStickInTheOffhandPlacesOneToolAndTurningPreservesIt() throws IOException {
        ItemStack pick = item(Material.DIAMOND_PICKAXE);
        ItemStack empty = inventory.getItemInOffHand();
        when(inventory.getItemInOffHand()).thenReturn(stick);
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(pick);
        var click = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, pick, support, BlockFace.UP, EquipmentSlot.HAND);
        items.place(click);
        assertNotNull(hitbox);
        assertSame(pick, items.hoverTarget(hitbox).item());
        verify(pick).setAmount(0);
        verify(stick, never()).setAmount(anyInt());
        verify(world).spawn(any(Location.class), eq(ItemDisplay.class), ArgumentMatchers.<Consumer<ItemDisplay>>any());
        Interaction first = hitbox;
        turn(); // A second tool cannot displace or pick up the first.
        assertSame(first, hitbox);
        verify(inventory, never()).addItem(any(ItemStack.class));
        when(inventory.getItemInOffHand()).thenReturn(empty);
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(stick);
        turn();
        assertFalse(items.isHitbox(first));
        assertSame(pick, items.hoverTarget(hitbox).item());
        assertTrue(Files.readString(folder.resolve("potions.yml")).contains("rotation: 90.0"));
    }

    @Test
    void losingTheOffhandStickDuringProtectionLeavesTheToolInHand() {
        ItemStack axe = item(Material.IRON_AXE);
        ItemStack empty = inventory.getItemInOffHand();
        when(inventory.getItemInOffHand()).thenReturn(stick);
        when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(axe);
        doAnswer(call -> {
            when(inventory.getItemInOffHand()).thenReturn(empty);
            return null;
        }).when(manager).callEvent(any(BlockPlaceEvent.class));
        items.place(new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, axe, support, BlockFace.UP, EquipmentSlot.HAND));
        verify(manager).callEvent(any(BlockPlaceEvent.class));
        verify(axe, never()).setAmount(anyInt());
        assertNull(hitbox);
        assertFalse(Files.exists(folder.resolve("potions.yml")));
    }

    @Test
    void inspectingAPileChecksTheCurrentBlockOnce() {
        place(Material.BOOK);
        clearInvocations(world);
        assertNotNull(items.hoverTarget(hitbox));
        verify(world).isChunkLoaded(0, 0);
        verify(world).getBlockAt(any(Location.class));
    }

    @Test
    void hoverSearchesEntitiesOnlyInReachOfAnActivePlacementOrWhileCheckingFrames() {
        var labels = new HoverLabels(mock(LumiViewPlugin.class), items, mock(PacketHolograms.Sender.class));
        bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(player));
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        var near = new Location(world, -1, 70, -1, -45, 0);
        when(player.isChunkSent(anyLong())).thenReturn(true);
        when(player.getEyeLocation()).thenReturn(near);
        when(player.isSneaking()).thenReturn(false);
        labels.refresh();
        verify(world, never()).rayTraceEntities(any(), any(), anyDouble(), anyDouble(), any());

        when(player.isSneaking()).thenReturn(true);
        place(Material.BOOK);
        when(player.isSneaking()).thenReturn(false);
        labels.refresh();
        verify(world).rayTraceEntities(any(), any(), anyDouble(), anyDouble(), any());
        when(player.getEyeLocation()).thenReturn(near.clone().add(64, 0, 0));
        labels.refresh();
        verify(world).rayTraceEntities(any(), any(), anyDouble(), anyDouble(), any());
        when(player.isSneaking()).thenReturn(true);
        labels.refresh();
        verify(world, times(2)).rayTraceEntities(any(), any(), anyDouble(), anyDouble(), any());
    }

    @Test
    void rechecksProtectionAndSpaceBeforeWriting() throws IOException {
        place(Material.BOOK);
        String original = Files.readString(folder.resolve("potions.yml"));
        doAnswer(call -> {
            call.<BlockPlaceEvent>getArgument(0).setBuild(false);
            return null;
        }).doAnswer(call -> {
            when(target.isEmpty()).thenReturn(false);
            return null;
        }).when(manager).callEvent(any(BlockPlaceEvent.class));
        turn();
        turn();
        assertEquals(original, Files.readString(folder.resolve("potions.yml")));
        verify(hitbox, never()).remove();
        verify(player, never()).swingHand(any());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void preservesTheDisplayIfTheProtectionListenerMovesOrKillsThePlayer(boolean dies) throws IOException {
        place(Material.BOOK);
        String original = Files.readString(folder.resolve("potions.yml"));
        doAnswer(call -> {
            if (dies) when(player.isDead()).thenReturn(true);
            else when(player.getX()).thenReturn(500.0);
            return null;
        }).when(manager).callEvent(any(BlockPlaceEvent.class));
        turn();
        verify(manager).callEvent(any(BlockPlaceEvent.class));
        assertEquals(original, Files.readString(folder.resolve("potions.yml")));
        verify(hitbox, never()).remove();
        verify(player, never()).swingHand(any());
    }

    @Test
    void aStickDoesNotRetrieveOrModifyBottles() {
        place(Material.GLASS_BOTTLE);
        turn();
        verifyNoInteractions(manager);
        verify(hitbox, never()).remove();
        verify(player, never()).swingHand(any());
    }

    @Test
    void failedSavePreservesOriginalDisplayAndNextAngle() throws IOException {
        place(Material.APPLE);
        Path obstruction = Files.createDirectory(folder.resolve("potions.yml.tmp"));
        turn();
        verify(hitbox, never()).remove();
        Files.delete(obstruction);
        turn();
        assertTrue(Files.readString(folder.resolve("potions.yml")).contains("rotation: 90.0"));
    }

    @Test
    void adventureAndSpectatorCannotRotateOrRetrieve() {
        place(Material.BOOK);
        when(player.getGameMode()).thenReturn(GameMode.ADVENTURE, GameMode.SPECTATOR);
        turn();
        turn();
        verifyNoInteractions(manager);
        verify(hitbox, never()).remove();
    }
}
