package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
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
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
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
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentMatchers;
import org.mockito.MockedStatic;

class DisplayRotationTest {
    @TempDir Path folder;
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
        LumiViewPlugin plugin = mock(LumiViewPlugin.class);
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
