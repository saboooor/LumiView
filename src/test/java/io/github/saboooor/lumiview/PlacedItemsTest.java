package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.WorldBorder;
import org.bukkit.Location;
import org.bukkit.plugin.PluginManager;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockSupport;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentMatchers;

class PlacedItemsTest {
    @TempDir Path folder;

    private ItemStack item(Material material) {
        ItemStack item = mock(ItemStack.class);
        when(item.getType()).thenReturn(material);
        when(item.getAmount()).thenReturn(1);
        return item;
    }

    private PlacedItems potions() {
        LumiViewPlugin plugin = mock(LumiViewPlugin.class);
        when(plugin.namespace()).thenReturn("lumiview");
        when(plugin.getDataFolder()).thenReturn(folder.toFile());
        return new PlacedItems(plugin);
    }

    @Test
    void onlyBottledItemsWithPositiveCountsArePlaceable() {
        assertTrue(PlacedItems.isBottle(item(Material.POTION)));
        assertTrue(PlacedItems.isBottle(item(Material.SPLASH_POTION)));
        assertTrue(PlacedItems.isBottle(item(Material.LINGERING_POTION)));
        assertTrue(PlacedItems.isBottle(item(Material.GLASS_BOTTLE)));
        assertTrue(PlacedItems.isBottle(item(Material.DRAGON_BREATH)));
        assertTrue(PlacedItems.isBottle(item(Material.HONEY_BOTTLE)));
        assertTrue(PlacedItems.isBottle(item(Material.EXPERIENCE_BOTTLE)));
        assertTrue(PlacedItems.isBottle(item(Material.OMINOUS_BOTTLE)));
        assertFalse(PlacedItems.isBottle(item(Material.MILK_BUCKET)));
        assertFalse(PlacedItems.isBottle(item(Material.DIAMOND)));
        assertFalse(PlacedItems.isBottle(null));
        ItemStack empty = item(Material.POTION);
        when(empty.getAmount()).thenReturn(0);
        assertFalse(PlacedItems.isBottle(empty));
    }

    @Test
    void bottlePlacementRequiresSneakingAndAllowsEitherHand() {
        Player player = mock(Player.class);
        Block block = mock(Block.class);
        for (EquipmentSlot hand : new EquipmentSlot[]{EquipmentSlot.HAND, EquipmentSlot.OFF_HAND}) {
            PlayerInteractEvent event = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK,
                    item(Material.POTION), block, BlockFace.UP, hand);
            when(player.isSneaking()).thenReturn(false);
            assertFalse(PlacedItems.isPlacement(event));
            when(player.isSneaking()).thenReturn(true);
            assertTrue(PlacedItems.isPlacement(event));
        }
    }

    @Test
    void deniedPlacementNeverConsumesOrThrowsPotion() {
        Player player = mock(Player.class);
        when(player.isSneaking()).thenReturn(true);
        ItemStack item = item(Material.SPLASH_POTION);
        PlayerInteractEvent event = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK,
                item, mock(Block.class), BlockFace.UP, EquipmentSlot.HAND);
        event.setUseInteractedBlock(Event.Result.DENY);
        potions().place(event);
        assertEquals(Event.Result.DENY, event.useItemInHand());
        verify(item, never()).setAmount(anyInt());
        verify(player, never()).getInventory();
        assertFalse(folder.resolve("potions.yml").toFile().exists());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = Material.class, names = {
            "DRAGON_BREATH", "HONEY_BOTTLE", "EXPERIENCE_BOTTLE", "OMINOUS_BOTTLE", "GLASS_BOTTLE"})
    void stackedBottlesUsePlacementGestureAndCannotBeConsumedWhenDenied(Material type) {
        for (EquipmentSlot hand : new EquipmentSlot[]{EquipmentSlot.HAND, EquipmentSlot.OFF_HAND}) {
            Player player = mock(Player.class);
            when(player.isSneaking()).thenReturn(true);
            ItemStack bottle = item(type);
            when(bottle.getAmount()).thenReturn(16);
            PlayerInteractEvent event = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK,
                    bottle, mock(Block.class), BlockFace.UP, hand);
            assertTrue(PlacedItems.isPlacement(event));
            event.setUseItemInHand(Event.Result.DENY);
            potions().place(event);
            assertEquals(Event.Result.DENY, event.useInteractedBlock());
            assertEquals(Event.Result.DENY, event.useItemInHand());
            verify(bottle, never()).setAmount(anyInt());
            verify(player, never()).getInventory();
        }
    }

    @Test
    void adventureModeCannotPlaceButGestureStillSuppressesDrinking() {
        Player player = mock(Player.class);
        when(player.isSneaking()).thenReturn(true);
        when(player.getGameMode()).thenReturn(GameMode.ADVENTURE);
        ItemStack item = item(Material.POTION);
        PlayerInteractEvent event = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK,
                item, mock(Block.class), BlockFace.UP, EquipmentSlot.HAND);
        potions().place(event);
        assertEquals(Event.Result.DENY, event.useItemInHand());
        verify(item, never()).setAmount(anyInt());
    }

    enum Change { CANCEL, DENY_BUILD, DISCONNECT, MODE, WORLD, TELEPORT, DEATH, UNLOAD, BORDER, STACK }

    private class Placement {
        final Player player = mock(Player.class);
        final Block clicked = mock(Block.class), target = mock(Block.class);
        final ItemStack item, original;
        final World world = mock(World.class);
        final WorldBorder border = mock(WorldBorder.class);
        final PlayerInventory inventory = mock(PlayerInventory.class);
        final PluginManager manager = mock(PluginManager.class);

        Placement(Material material) {
            item = item(material);
            original = item(material);
            when(player.isSneaking()).thenReturn(true);
            when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
            BlockData supportData = mock(BlockData.class);
            when(supportData.isFaceSturdy(BlockFace.UP, BlockSupport.FULL)).thenReturn(true);
            when(clicked.getBlockData()).thenReturn(supportData);
            when(clicked.getRelative(BlockFace.UP)).thenReturn(target);
            when(target.getRelative(BlockFace.DOWN)).thenReturn(clicked);
            when(target.isEmpty()).thenReturn(true);
            when(target.getY()).thenReturn(70);
            when(world.getUID()).thenReturn(UUID.randomUUID());
            when(target.getWorld()).thenReturn(world);
            when(target.getLocation()).thenReturn(new Location(world, 0, 70, 0));
            when(world.isChunkLoaded(0, 0)).thenReturn(true);
            when(world.getMaxHeight()).thenReturn(320);
            when(world.getWorldBorder()).thenReturn(border);
            when(border.isInside(any())).thenReturn(true);
            when(player.isOnline()).thenReturn(true);
            when(player.getFacing()).thenReturn(BlockFace.NORTH);
            when(player.getWorld()).thenReturn(world);
            when(player.getInventory()).thenReturn(inventory);
            when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(item);
            when(item.clone()).thenReturn(original);
            when(item.isSimilar(item)).thenReturn(true);
            when(item.isSimilar(original)).thenReturn(true);
        }

        void place(PlacedItems items) {
            items.place(new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK,
                    item, clicked, BlockFace.UP, EquipmentSlot.HAND));
        }
    }

    @ParameterizedTest
    @EnumSource(Change.class)
    void virtualPlacementRejectsChangesDuringProtectionChecks(Change change) {
        var setup = new Placement(Material.POTION);
        doAnswer(call -> {
            BlockPlaceEvent placement = call.getArgument(0);
            switch (change) {
                case CANCEL -> placement.setCancelled(true);
                case DENY_BUILD -> placement.setBuild(false);
                case DISCONNECT -> when(setup.player.isOnline()).thenReturn(false);
                case MODE -> when(setup.player.getGameMode()).thenReturn(GameMode.CREATIVE);
                case WORLD -> when(setup.player.getWorld()).thenReturn(mock(World.class));
                case TELEPORT -> when(setup.player.getZ()).thenReturn(600.0);
                case DEATH -> when(setup.player.isDead()).thenReturn(true);
                case UNLOAD -> when(setup.world.isChunkLoaded(0, 0)).thenReturn(false);
                case BORDER -> when(setup.border.isInside(any())).thenReturn(false);
                case STACK -> when(setup.item.isSimilar(setup.original)).thenReturn(false);
            }
            return null;
        }).when(setup.manager).callEvent(any(BlockPlaceEvent.class));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getPluginManager).thenReturn(setup.manager);
            setup.place(potions());
            verify(setup.manager).callEvent(any(BlockPlaceEvent.class));
            verify(setup.item, never()).setAmount(anyInt());
            if (change == Change.STACK) verify(setup.item).isSimilar(setup.original);
            else verify(setup.player, never()).getInventory();
            assertFalse(folder.resolve("potions.yml").toFile().exists());
        }
    }

    @ParameterizedTest
    @CsvSource({"RED_WOOL,OAK_PLANKS,STICK", "POPPY,FLOWERING_AZALEA,FLOWER_POT", "MUSIC_DISC_5,MUSIC_DISC_CAT,STICK",
            "HEART_POTTERY_SHERD,FLOW_BANNER_PATTERN,STICK", "FLOW_BANNER_PATTERN,NETHERITE_UPGRADE_SMITHING_TEMPLATE,STICK"})
    void groupedDisplaysRequireTheirToolAfterProtectionAndCanGrowThroughTheHitbox(
            Material initial, Material next, Material required) throws IOException {
        var setup = new Placement(initial);
        var items = potions();
        var tool = item(required);
        var shield = item(Material.SHIELD);
        when(setup.inventory.getItemInOffHand()).thenReturn(tool);
        var first = mock(Interaction.class);
        var left = mock(Interaction.class);
        var right = mock(Interaction.class);
        for (var hit : List.of(first, left, right)) when(hit.getUniqueId()).thenReturn(UUID.randomUUID());
        when(setup.world.getBlockAt(any(Location.class))).thenReturn(setup.target);
        when(setup.world.spawn(any(Location.class), eq(BlockDisplay.class), ArgumentMatchers.<Consumer<BlockDisplay>>any()))
                .thenAnswer(call -> mock(BlockDisplay.class));
        when(setup.world.spawn(any(Location.class), eq(ItemDisplay.class), ArgumentMatchers.<Consumer<ItemDisplay>>any()))
                .thenAnswer(call -> mock(ItemDisplay.class));
        when(setup.world.spawn(any(Location.class), eq(Interaction.class), ArgumentMatchers.<Consumer<Interaction>>any()))
                .thenReturn(first, left, right);
        doAnswer(call -> {
            when(setup.inventory.getItemInOffHand()).thenReturn(shield);
            return null;
        }).doNothing().when(setup.manager).callEvent(any(BlockPlaceEvent.class));
        UUID id = setup.world.getUID();
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getPluginManager).thenReturn(setup.manager);
            bukkit.when(() -> Bukkit.getWorld(id)).thenReturn(setup.world);
            setup.place(items);
            verify(setup.item, never()).setAmount(anyInt());
            assertFalse(Files.exists(folder.resolve("potions.yml")));
            when(setup.inventory.getItemInOffHand()).thenReturn(tool);
            setup.place(items);
            verify(setup.item).setAmount(0);
            boolean discs = initial == Material.MUSIC_DISC_5;
            boolean flat = discs || initial == Material.HEART_POTTERY_SHERD || initial == Material.FLOW_BANNER_PATTERN;
            assertEquals(discs, items.displayAt(first).discs());
            assertEquals(flat, items.displayAt(first).usesItemDisplay());
            assertEquals(initial == Material.RED_WOOL, items.displayAt(first).samples());
            var second = item(next);
            var copy = item(next);
            when(second.clone()).thenReturn(copy);
            when(second.isSimilar(copy)).thenReturn(true);
            when(setup.original.clone()).thenReturn(setup.original);
            when(setup.inventory.getItem(EquipmentSlot.HAND)).thenReturn(second);
            var click = new PlayerInteractEntityEvent(setup.player, first, EquipmentSlot.HAND);
            items.interact(click);
            assertTrue(click.isCancelled());
            verify(second).setAmount(0);
            verify(tool, never()).setAmount(anyInt());
            verify(setup.manager, never()).callEvent(any(BlockBreakEvent.class));
            assertNull(items.displayAt(first));
            assertSame(items.displayAt(left), items.displayAt(right));
            assertEquals(List.of(initial, next),
                    items.displayAt(left).items().stream().map(ItemStack::getType).toList());
            verify(setup.world, times(flat ? 3 : 0)).spawn(any(Location.class), eq(ItemDisplay.class),
                    ArgumentMatchers.<Consumer<ItemDisplay>>any());
            verify(setup.world, times(flat ? 0 : 3)).spawn(any(Location.class), eq(BlockDisplay.class),
                    ArgumentMatchers.<Consumer<BlockDisplay>>any());
            verify(setup.target, never()).setType(any());
        }
    }

    @ParameterizedTest
    @EnumSource(value = Change.class, names = {"MODE", "TELEPORT", "DEATH"})
    void interruptedRetrievalKeepsTheSavedItemUntilTheNextValidClick(Change change) throws IOException {
        var setup = new Placement(Material.APPLE);
        var items = potions();
        var hitbox = mock(Interaction.class);
        when(hitbox.getUniqueId()).thenReturn(UUID.randomUUID());
        when(setup.world.getBlockAt(any(Location.class))).thenReturn(setup.target);
        when(setup.world.spawn(any(Location.class), eq(ItemDisplay.class), ArgumentMatchers.<Consumer<ItemDisplay>>any()))
                .thenReturn(mock(ItemDisplay.class));
        when(setup.world.spawn(any(Location.class), eq(Interaction.class), ArgumentMatchers.<Consumer<Interaction>>any()))
                .thenReturn(hitbox);
        ItemStack returned = item(Material.APPLE);
        when(setup.original.clone()).thenReturn(returned);
        UUID id = setup.world.getUID();
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getPluginManager).thenReturn(setup.manager);
            bukkit.when(() -> Bukkit.getWorld(id)).thenReturn(setup.world);
            setup.place(items);
            verify(setup.item).setAmount(0);
            assertTrue(items.isHitbox(hitbox));
            assertTrue(items.displayAt(hitbox).foods());
            var file = folder.resolve("potions.yml");
            String saved = Files.readString(file);
            assertTrue(saved.contains(id.toString()));

            when(setup.player.isSneaking()).thenReturn(false);
            doAnswer(call -> {
                switch (change) {
                    case MODE -> when(setup.player.getGameMode()).thenReturn(GameMode.CREATIVE);
                    case TELEPORT -> when(setup.player.getY()).thenReturn(240.0);
                    case DEATH -> when(setup.player.isDead()).thenReturn(true);
                    default -> fail("Unexpected change " + change);
                }
                return null;
            }).doNothing().when(setup.manager).callEvent(any(BlockBreakEvent.class));
            items.interact(new PlayerInteractEntityEvent(setup.player, hitbox));
            assertEquals(saved, Files.readString(file));
            assertTrue(items.isHitbox(hitbox));
            verify(setup.inventory, never()).addItem(any(ItemStack.class));

            when(setup.player.getGameMode()).thenReturn(GameMode.SURVIVAL);
            when(setup.player.getY()).thenReturn(0.0);
            when(setup.player.isDead()).thenReturn(false);
            items.interact(new PlayerInteractEntityEvent(setup.player, hitbox));
            verify(setup.inventory).addItem(returned);
            assertFalse(items.isHitbox(hitbox));
            assertNull(items.displayAt(hitbox));
            assertFalse(Files.readString(file).contains(id.toString()));
        }
    }

    @Test
    void thickerPilesRequireAirInEveryOccupiedBlock() {
        Block base = mock(Block.class), above = mock(Block.class);
        World world = mock(World.class);
        when(base.getWorld()).thenReturn(world);
        when(base.getY()).thenReturn(70);
        when(world.getMinHeight()).thenReturn(-64);
        when(world.getMaxHeight()).thenReturn(320);
        when(base.isEmpty()).thenReturn(true);
        when(base.getRelative(0, 1, 0)).thenReturn(above);
        assertTrue(PlacedItems.clearSpace(base, 4 * BookModel.THICKNESS));
        assertFalse(PlacedItems.clearSpace(base, 1.125f));
        when(above.isEmpty()).thenReturn(true);
        assertTrue(PlacedItems.clearSpace(base, 1.5f));
        when(base.isEmpty()).thenReturn(false);
        assertFalse(PlacedItems.clearSpace(base, BookModel.THICKNESS));
    }

    @Test
    void thickerPilesCannotExtendAboveWorldBuildHeight() {
        Block base = mock(Block.class);
        World world = mock(World.class);
        when(base.getWorld()).thenReturn(world);
        when(base.getY()).thenReturn(319);
        when(world.getMinHeight()).thenReturn(-64);
        when(world.getMaxHeight()).thenReturn(320);
        when(base.isEmpty()).thenReturn(true);
        assertTrue(PlacedItems.clearSpace(base, BookModel.THICKNESS));
        assertFalse(PlacedItems.clearSpace(base, 1.5f));
        verify(base, never()).getRelative(anyInt(), anyInt(), anyInt());
    }

    @Test
    void requiresFullTopSupport() {
        Block target = mock(Block.class), support = mock(Block.class);
        BlockData data = mock(BlockData.class);
        when(target.getRelative(BlockFace.DOWN)).thenReturn(support);
        when(support.getBlockData()).thenReturn(data);
        assertFalse(PlacedItems.supported(target));
        when(data.isFaceSturdy(BlockFace.UP, BlockSupport.FULL)).thenReturn(true);
        assertTrue(PlacedItems.supported(target));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "x: wrong", "x: 1.5", "x: 4294967296"})
    void refusesMalformedCoordinatesBeforeLoadingItems(String x) throws IOException {
        Path file = folder.resolve("potions.yml");
        String saved = "0:\n  world: " + UUID.randomUUID() + "\n  y: 64\n  z: 8\n  " + x + "\n";
        Files.writeString(file, saved);
        var failure = assertThrows(IllegalStateException.class, potions()::enable);
        assertTrue(failure.getCause().getMessage().contains("position"));
        assertEquals(saved, Files.readString(file));
    }

    @Test
    void refusesToSilentlyDefaultAnExplicitButInvalidSavedRotation() throws IOException {
        Path file = folder.resolve("potions.yml");
        String saved = "0:\n  world: " + UUID.randomUUID() + "\n  x: 4\n  y: 64\n  z: 8\n  rotation: east\n";
        Files.writeString(file, saved);
        var failure = assertThrows(IllegalStateException.class, potions()::enable);
        assertTrue(failure.getCause().getMessage().contains("rotation"));
        assertEquals(saved, Files.readString(file));
    }

    @Test
    void readsSingleAndGroupedItemsButNeverGuessesWhichOfTwoRecordsToKeep() {
        var section = new YamlConfiguration().createSection("5");
        var bottle = item(Material.GLASS_BOTTLE);
        when(bottle.clone()).thenReturn(bottle);
        section.set("item", bottle);
        assertEquals(90, PlacedItems.readStack(section).rotation());
        section.set("items", List.of(bottle, bottle));
        assertThrows(IllegalArgumentException.class, () -> PlacedItems.readStack(section));
        section.set("item", null);
        section.set("rotation", -90);
        assertEquals(-90, PlacedItems.readStack(section).rotation());
        section.set("rotation", 15.5);
        assertEquals(15.5, PlacedItems.readStack(section).rotation());
        assertEquals(2, PlacedItems.readStack(section).items().size());
        for (Object invalid : List.of(true, "45", Double.NaN, Double.MAX_VALUE, Double.NEGATIVE_INFINITY)) {
            section.set("rotation", invalid);
            assertThrows(IllegalArgumentException.class, () -> PlacedItems.readStack(section));
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 2, 64})
    void refusesToTruncateSavedAmountsInEitherFormat(int amount) {
        var section = new YamlConfiguration().createSection("5");
        var bottle = item(Material.GLASS_BOTTLE);
        when(bottle.getAmount()).thenReturn(amount);
        section.set("item", bottle);
        assertThrows(IllegalArgumentException.class, () -> PlacedItems.readStack(section));
        section.set("item", null);
        section.set("items", List.of(item(Material.POTION), bottle));
        assertThrows(IllegalArgumentException.class, () -> PlacedItems.readStack(section));
        verify(bottle, never()).setAmount(anyInt());
    }

    @Test
    void readsExplicitZeroAndRejectsMissingOrShortWorldIds() {
        var section = new YamlConfiguration().createSection("0");
        section.set("x", 0);
        section.set("y", -20);
        section.set("z", 30);
        assertThrows(IllegalArgumentException.class, () -> PlacedItems.Position.read(section));
        section.set("world", "1-2-3-4-5");
        assertThrows(IllegalArgumentException.class, () -> PlacedItems.Position.read(section));
        UUID world = UUID.randomUUID();
        section.set("world", world.toString());
        assertEquals(new PlacedItems.Position(world, 0, -20, 30), PlacedItems.Position.read(section));
    }

    @Test
    void positionKeepsWorldIdentityAndNegativeCoordinates() {
        Block block = mock(Block.class);
        World world = mock(World.class);
        UUID id = UUID.randomUUID();
        when(block.getWorld()).thenReturn(world);
        when(world.getUID()).thenReturn(id);
        when(block.getX()).thenReturn(-17);
        when(block.getY()).thenReturn(70);
        when(block.getZ()).thenReturn(31);
        assertEquals(new PlacedItems.Position(id, -17, 70, 31), PlacedItems.Position.at(block));
    }
}
