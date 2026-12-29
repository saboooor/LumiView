package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.datacomponent.item.WritableBookContent;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Rotation;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.ChiseledBookshelf;
import org.bukkit.block.Jukebox;
import org.bukkit.block.Lectern;
import org.bukkit.block.Orientation;
import org.bukkit.block.SculkSensor;
import org.bukkit.block.data.AnaloguePowerable;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.Lightable;
import org.bukkit.block.data.Rail;
import org.bukkit.block.data.type.Beehive;
import org.bukkit.block.data.type.Cake;
import org.bukkit.block.data.type.Comparator;
import org.bukkit.block.data.type.CopperBulb;
import org.bukkit.block.data.type.Crafter;
import org.bukkit.block.data.type.DaylightDetector;
import org.bukkit.block.data.type.Dispenser;
import org.bukkit.block.data.type.EndPortalFrame;
import org.bukkit.block.data.type.Hopper;
import org.bukkit.block.data.type.Observer;
import org.bukkit.block.data.type.Piston;
import org.bukkit.block.data.type.RedstoneRail;
import org.bukkit.block.data.type.RedstoneWire;
import org.bukkit.block.data.type.Repeater;
import org.bukkit.block.data.type.RespawnAnchor;
import org.bukkit.block.data.type.Switch;
import org.bukkit.entity.Entity;
import org.bukkit.entity.GlowItemFrame;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;

class RedstoneLabelsTest {
    private final LumiViewPlugin plugin = mock(LumiViewPlugin.class);
    private final ActivityLabels labels = mock(ActivityLabels.class);
    private final RedstoneLabels listener = new RedstoneLabels(plugin, labels);
    private final BukkitScheduler scheduler = mock(BukkitScheduler.class);
    private final World world = mock(World.class);
    private final UUID id = UUID.randomUUID();
    private final Location key = new Location(world, 16, 64, -1);
    private final Block block = mock(Block.class);
    private final Repeater repeater = mock(Repeater.class);
    private final PlayerInteractEvent click = mock(PlayerInteractEvent.class);

    @BeforeEach
    void setUp() {
        when(click.getHand()).thenReturn(EquipmentSlot.HAND);
        when(click.getAction()).thenReturn(Action.RIGHT_CLICK_BLOCK);
        when(click.getClickedBlock()).thenReturn(block);
        when(block.getLocation()).thenReturn(key);
        when(block.getType()).thenReturn(Material.REPEATER);
        when(block.getBlockData()).thenReturn(repeater);
        when(repeater.getDelay()).thenReturn(1);
        when(repeater.getFacing()).thenReturn(BlockFace.WEST);
        when(world.getUID()).thenReturn(id);
    }

    private Runnable schedule() {
        when(Bukkit.getScheduler()).thenReturn(scheduler);
        listener.onAdjust(click);
        var task = ArgumentCaptor.forClass(Runnable.class);
        verify(scheduler).runTask(same(plugin), task.capture());
        return task.getValue();
    }

    @Test
    void displaysTheResultOnlyAfterTheSettingChanges() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getWorld(id)).thenReturn(world);
            when(world.isChunkLoaded(1, -1)).thenReturn(true);
            Runnable task = schedule();
            task.run();
            verifyNoInteractions(labels);
            when(repeater.getDelay()).thenReturn(4);
            task.run();
            verify(labels).showText(key, key.clone().add(.5, .55, .5),
                    Component.text("Delay · 4 redstone ticks", NamedTextColor.RED), 30);
        }
    }

    @Test
    void skipsUnloadsAndReplacementsBeforeReadingNewData() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            Runnable task = schedule();
            task.run();
            verify(world, never()).isChunkLoaded(anyInt(), anyInt());
            bukkit.when(() -> Bukkit.getWorld(id)).thenReturn(world);
            task.run();
            when(world.isChunkLoaded(1, -1)).thenReturn(true);
            when(block.getType()).thenReturn(Material.LEVER);
            task.run();
            verify(block).getBlockData();
            verifyNoInteractions(labels);
        }
    }

    @Test
    void ignoresOffhandDuplicatesDeniedClicksAndUnrelatedBlocks() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
            when(click.getHand()).thenReturn(EquipmentSlot.OFF_HAND, EquipmentSlot.HAND);
            when(click.useInteractedBlock()).thenReturn(Event.Result.DENY, Event.Result.DEFAULT);
            listener.onAdjust(click);
            listener.onAdjust(click);
            when(block.getType()).thenReturn(Material.STONE_BUTTON);
            listener.onAdjust(click);
            verify(block, never()).getBlockData();
            verifyNoInteractions(scheduler, labels);
        }
    }

    @Test
    void compassReadsDelayPowerAndLockWithoutSchedulingAnAdjustment() {
        Player player = inspectWithCompass();
        when(repeater.isPowered()).thenReturn(true);
        when(repeater.isLocked()).thenReturn(true);
        listener.onAdjust(click);
        verify(labels).showPrivateText(player, key.clone().add(.5, 1.1, .5),
                Component.text("Delay · 1 redstone tick\nPowered · Locked", NamedTextColor.RED), 40);
        verify(click, never()).setCancelled(anyBoolean());
        verify(block, never()).getBlockPower();
        verify(block, never()).getState(anyBoolean());
    }

    private Player inspectWithCompass() {
        var player = mock(Player.class);
        when(click.getPlayer()).thenReturn(player);
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(mock(ItemStack.class));
        when(click.getMaterial()).thenReturn(Material.COMPASS);
        when(player.isSneaking()).thenReturn(true);
        when(player.isOnline()).thenReturn(true);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getWorld()).thenReturn(world);
        when(player.isChunkSent(Chunk.getChunkKey(1, -1))).thenReturn(true);
        when(player.getEyeLocation()).thenReturn(key.clone().add(0, 2, 0));
        when(world.isChunkLoaded(1, -1)).thenReturn(true);
        return player;
    }

    @ParameterizedTest
    @EnumSource(value = Material.class, names = {"REDSTONE_WIRE", "TARGET", "LIGHT_WEIGHTED_PRESSURE_PLATE",
            "HEAVY_WEIGHTED_PRESSURE_PLATE"})
    void reportsTheComponentsOwnSignal(Material type) {
        Player player = inspectWithCompass();
        var analogue = mock(AnaloguePowerable.class);
        when(block.getType()).thenReturn(type);
        when(block.getBlockData()).thenReturn(analogue);
        when(analogue.getPower()).thenReturn(7);
        when(analogue.getMaximumPower()).thenReturn(15);
        listener.onAdjust(click);
        verify(labels).showPrivateText(same(player), any(), eq(Component.text("Signal · 7/15", NamedTextColor.RED)), eq(40));
        verify(block, never()).getBlockPower();
        verify(block, never()).getState(anyBoolean());
    }

    @Test
    void reportsComparatorModeAndSensorInversionAlongsidePower() {
        var comparator = mock(Comparator.class);
        when(comparator.getMode()).thenReturn(Comparator.Mode.SUBTRACT);
        var detector = mock(DaylightDetector.class);
        when(detector.isInverted()).thenReturn(true);
        when(detector.getPower()).thenReturn(11);
        when(detector.getMaximumPower()).thenReturn(15);
        when(block.getBlockData()).thenReturn(comparator, detector);
        assertEquals(Component.text("Comparator · Subtract\nUnpowered", NamedTextColor.RED), RedstoneLabels.reading(block));
        assertEquals(Component.text("Sensor · Inverted\nSignal · 11/15", NamedTextColor.RED), RedstoneLabels.reading(block));
    }

    private ItemStack aimTorch(Player player, double height) {
        var torch = mock(ItemStack.class);
        when(torch.getType()).thenReturn(Material.REDSTONE_TORCH);
        when(block.getX()).thenReturn(16);
        when(block.getZ()).thenReturn(-1);
        var eye = key.clone().add(.5, 2, .5);
        eye.setPitch(90);
        when(player.getEyeLocation()).thenReturn(eye);
        when(world.rayTrace(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0d), any()))
                .thenReturn(new RayTraceResult(new Vector(16.5, height, -.5), block, BlockFace.UP));
        return torch;
    }

    @Test
    void dustShowsOnlyItsActualShapeAndKeepsTheCompactCompassSignal() {
        var player = inspectWithCompass();
        var wire = mock(RedstoneWire.class);
        when(wire.getPower()).thenReturn(10);
        when(wire.getMaximumPower()).thenReturn(15);
        when(wire.getFace(any())).thenReturn(RedstoneWire.Connection.NONE);
        when(wire.getFace(BlockFace.NORTH)).thenReturn(RedstoneWire.Connection.UP, RedstoneWire.Connection.NONE);
        when(wire.getFace(BlockFace.WEST)).thenReturn(RedstoneWire.Connection.SIDE, RedstoneWire.Connection.NONE);
        when(block.getBlockData()).thenReturn(wire);
        var torch = aimTorch(player, 64.06);
        assertEquals(Component.text("Signal · 10/15", NamedTextColor.RED), RedstoneLabels.reading(block));
        listener.inspect(player, torch);
        listener.inspect(player, torch);
        verify(labels).showInspection(eq(player), any(), eq(Component.text("Signal · 10/15\nWire · N↑ W", NamedTextColor.RED)));
        verify(labels).showInspection(eq(player), any(), eq(Component.text("Signal · 10/15\nWire · Dot", NamedTextColor.RED)));
        var points = ArgumentCaptor.forClass(Location.class);
        var dust = ArgumentCaptor.forClass(Particle.DustOptions.class);
        verify(player, times(3)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1),
                eq(0d), eq(0d), eq(0d), eq(0d), dust.capture());
        assertEquals(List.of(Color.ORANGE, Color.AQUA, Color.AQUA),
                dust.getAllValues().stream().map(Particle.DustOptions::getColor).toList());
        assertEquals(64.82, points.getAllValues().get(0).getY(), 1e-9);
        assertEquals(-.92, points.getAllValues().get(0).getZ(), 1e-9);
        assertEquals(16.08, points.getAllValues().get(1).getX(), 1e-9);
        assertEquals(key.clone().add(.5, .14, .5), points.getAllValues().get(2));
        verify(block, never()).getRelative(any(BlockFace.class));
        verify(block, never()).getBlockPower();
        verify(wire, never()).setFace(any(), any());
    }

    @Test
    void aComparatorShowsTheMainInputOppositeItsOutputAndControlsAtTheSides() {
        var player = inspectWithCompass();
        var comparator = mock(Comparator.class);
        when(comparator.getMode()).thenReturn(Comparator.Mode.SUBTRACT);
        when(comparator.getFacing()).thenReturn(BlockFace.SOUTH);
        when(block.getBlockData()).thenReturn(comparator);
        var torch = aimTorch(player, 64.25);
        listener.inspect(player, torch);
        var points = ArgumentCaptor.forClass(Location.class);
        var dust = ArgumentCaptor.forClass(Particle.DustOptions.class);
        verify(player, times(4)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1),
                eq(0d), eq(0d), eq(0d), eq(0d), dust.capture());
        assertEquals(List.of(Color.AQUA, Color.LIME, Color.ORANGE, Color.ORANGE),
                dust.getAllValues().stream().map(Particle.DustOptions::getColor).toList());
        var port = points.getAllValues();
        assertEquals(-.08, port.get(0).getZ(), 1e-9);
        assertEquals(-.92, port.get(1).getZ(), 1e-9);
        assertEquals(16.92, port.get(2).getX(), 1e-9);
        assertEquals(16.08, port.get(3).getX(), 1e-9);
        assertTrue(port.stream().allMatch(p -> p.getBlockX() == 16 && p.getY() == 64.28 && p.getBlockZ() == -1));
        verify(labels).showInspection(eq(player), any(), eq(Component.text(
                "Comparator · Subtract\nUnpowered\nFlow · south → north", NamedTextColor.RED)));
        verify(block).getBlockData();
        verify(block, never()).getRelative(any(BlockFace.class));
        verify(block, never()).getState(anyBoolean());
        assertEquals(new Location(world, 16, 64, -1), key);
    }

    @Test
    void tracingASlopeMarksBothEndsOfOnlyTheSelectedRail() {
        var player = inspectWithCompass();
        var rail = mock(Rail.class);
        when(rail.getShape()).thenReturn(Rail.Shape.ASCENDING_WEST);
        when(block.getBlockData()).thenReturn(rail);
        var torch = aimTorch(player, 64.5);
        listener.inspect(player, torch);
        var points = ArgumentCaptor.forClass(Location.class);
        var dust = ArgumentCaptor.forClass(Particle.DustOptions.class);
        verify(player, times(2)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), dust.capture());
        assertEquals(Color.AQUA, dust.getAllValues().getFirst().getColor());
        assertEquals(Color.ORANGE, dust.getAllValues().getLast().getColor());
        assertEquals(16.92, points.getAllValues().getFirst().getX(), 1e-9);
        assertEquals(16.08, points.getAllValues().getLast().getX(), 1e-9);
        assertEquals(64.22, points.getAllValues().getFirst().getY(), 1e-9);
        assertEquals(65.06, points.getAllValues().getLast().getY(), 1e-9);
        verify(labels).showInspection(eq(player), any(), eq(Component.text("Uphill · east → west", NamedTextColor.RED)));
        verify(block).getBlockData();
        verify(block, never()).getRelative(any(BlockFace.class));
        verify(block, never()).getState(anyBoolean());
        verify(rail, never()).setShape(any());
        assertEquals(new Location(world, 16, 64, -1), key);
    }

    @ParameterizedTest
    @CsvSource({"POWERED_RAIL,true,Powered · Boost", "POWERED_RAIL,false,Unpowered · Brake",
            "DETECTOR_RAIL,true,Detector · On", "DETECTOR_RAIL,false,Detector · Off",
            "ACTIVATOR_RAIL,true,Activator · On", "ACTIVATOR_RAIL,false,Activator · Off"})
    void specialRailsReadTheirOwnStateWithoutQueryingPassingCarts(Material type, boolean powered, String expected) {
        var rail = mock(RedstoneRail.class);
        when(rail.getMaterial()).thenReturn(type);
        when(rail.isPowered()).thenReturn(powered);
        when(rail.getShape()).thenReturn(Rail.Shape.NORTH_SOUTH);
        when(block.getBlockData()).thenReturn(rail);
        assertEquals(Component.text("Rail · north ↔ south\n" + expected, NamedTextColor.RED), RedstoneLabels.reading(block));
        verify(block, never()).getState(anyBoolean());
        verify(rail, never()).setPowered(anyBoolean());
        verify(block, never()).getWorld();
    }

    @Test
    void torchReadsTheVisibleFaceWithoutAnyAdjustmentOrClick() {
        var player = inspectWithCompass();
        var held = mock(ItemStack.class);
        when(held.getType()).thenReturn(Material.TORCH, Material.REDSTONE_TORCH);
        Location eye = key.clone().add(.5, 1.5, .5);
        eye.setPitch(90);
        when(player.getEyeLocation()).thenReturn(eye);
        when(block.getX()).thenReturn(16);
        when(block.getZ()).thenReturn(-1);
        when(world.rayTrace(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0d), any()))
                .thenReturn(new RayTraceResult(new Vector(16.5, 65, -.5), block, BlockFace.UP));
        listener.inspect(player, held);
        when(player.isChunkSent(anyLong())).thenReturn(false, true);
        listener.inspect(player, held);
        verify(world, never()).rayTrace(any(), any(), anyDouble(), any(), anyBoolean(), anyDouble(), any());
        verifyNoInteractions(labels);
        listener.inspect(player, held);
        verify(labels).showInspection(player, new Location(world, 16.5, 65.1, -.5),
                Component.text("Delay · 1 redstone tick\nUnpowered · Unlocked\nFlow · west → east", NamedTextColor.RED));
        verify(block, never()).getState(anyBoolean());
        verify(block, never()).setBlockData(any());
        verify(repeater, never()).setDelay(anyInt());
        verify(repeater, never()).setPowered(anyBoolean());
        verifyNoInteractions(plugin, scheduler);
    }

    @ParameterizedTest
    @CsvSource({"NONE,1", "CLOCKWISE_45,2", "CLOCKWISE,3", "CLOCKWISE_135,4", "FLIPPED,5",
            "FLIPPED_45,6", "COUNTER_CLOCKWISE,7", "COUNTER_CLOCKWISE_45,8"})
    void readsEachFrameStepWithoutInspectingTheItem(Rotation rotation, int signal) {
        var frame = mock(ItemFrame.class);
        var item = mock(ItemStack.class);
        when(frame.getItem()).thenReturn(item);
        when(frame.getRotation()).thenReturn(rotation);
        assertEquals(Component.text("Frame signal · " + signal, NamedTextColor.RED), RedstoneLabels.frameSignal(frame));
        verify(item).isEmpty();
        verifyNoMoreInteractions(item);
        verify(frame, never()).setRotation(any());
    }

    @Test
    void targetsVisibleGlowFramesInFrontOfCircuitsWithoutFallingThroughOrTurningThem() {
        var player = inspectWithCompass();
        when(player.getEyeLocation()).thenReturn(new Location(world, 16.5, 65, -6.25));
        var torch = mock(ItemStack.class);
        when(torch.getType()).thenReturn(Material.REDSTONE_TORCH);
        var frame = mock(GlowItemFrame.class);
        var empty = mock(ItemStack.class);
        when(empty.isEmpty()).thenReturn(true);
        when(frame.getItem()).thenReturn(empty);
        when(frame.isFixed()).thenReturn(true);
        when(frame.getX()).thenReturn(16.5);
        when(frame.getZ()).thenReturn(-.5);
        when(frame.getFacing()).thenReturn(BlockFace.NORTH);
        when(frame.getLocation()).thenReturn(new Location(world, 16.5, 65, -.5));
        when(frame.isTrackedBy(player)).thenReturn(true);
        when(player.canSee(frame)).thenReturn(false, true);
        when(frame.isVisible()).thenReturn(false, true);
        when(world.rayTrace(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0d), any()))
                .thenAnswer(call -> {
                    Predicate<Entity> filter = call.getArgument(6);
                    return filter.test(frame) ? new RayTraceResult(new Vector(16.5, 65, -.5), frame) : null;
                });
        listener.inspect(player, torch);
        listener.inspect(player, torch);
        verifyNoInteractions(labels);
        verify(frame, never()).getItem();
        listener.inspect(player, torch);
        verify(labels).showInspection(player, new Location(world, 16.5, 64.65, -.7),
                Component.text("Frame signal · 0 · Fixed", NamedTextColor.RED));
        verify(frame, never()).getRotation();
        verify(frame, never()).setRotation(any());
        verify(block, never()).getBlockData();
    }

    @Test
    void followsHopperAndDispenserOutputsWithoutInspectingOrTriggeringTheInventory() {
        var hopper = mock(Hopper.class);
        when(hopper.getFacing()).thenReturn(BlockFace.DOWN, BlockFace.EAST);
        when(hopper.isEnabled()).thenReturn(true, false);
        var dispenser = mock(Dispenser.class);
        when(dispenser.getFacing()).thenReturn(BlockFace.WEST, BlockFace.UP);
        when(dispenser.isTriggered()).thenReturn(true, false);
        when(block.getBlockData()).thenReturn(hopper, hopper, dispenser, dispenser);
        for (String expected : new String[]{"down\nEnabled", "east\nLocked", "west\nTriggered", "up\nUntriggered"}) {
            assertEquals(Component.text("Output · " + expected, NamedTextColor.RED), RedstoneLabels.reading(block));
        }
        verify(block, never()).getState(anyBoolean());
        verify(block, never()).getState();
        verify(block, never()).getBlockPower();
        verify(block, never()).setBlockData(any());
    }

    @ParameterizedTest
    @CsvSource({"DOWN_WEST,down,true,false,Triggered", "UP_SOUTH,up,false,true,Untriggered · Crafting",
            "NORTH_UP,north,true,true,Triggered · Crafting", "SOUTH_UP,south,false,false,Untriggered"})
    void crafterUsesTheFrontAndKeepsCraftingIndependentOfTheTrigger(
            Orientation orientation, String direction, boolean triggered, boolean crafting, String state) {
        var crafter = mock(Crafter.class);
        when(block.getBlockData()).thenReturn(crafter);
        when(crafter.getOrientation()).thenReturn(orientation);
        when(crafter.isTriggered()).thenReturn(triggered);
        when(crafter.isCrafting()).thenReturn(crafting);
        assertEquals(Component.text("Output · " + direction + "\n" + state, NamedTextColor.RED), RedstoneLabels.reading(block));
        verify(block, never()).getState(anyBoolean());
    }

    @Test
    void observersWatchTheFaceOppositeTheirSignalOutput() {
        var observer = mock(Observer.class);
        when(block.getBlockData()).thenReturn(observer);
        when(observer.getFacing()).thenReturn(BlockFace.NORTH, BlockFace.UP);
        when(observer.isPowered()).thenReturn(true, false);
        for (String expected : new String[]{"Watches · north\nOutput · south\nPowered", "Watches · up\nOutput · down\nUnpowered"}) {
            assertEquals(Component.text(expected, NamedTextColor.RED), RedstoneLabels.reading(block));
        }
    }

    @Test
    void copperBulbsKeepLightAndPowerIndependentAndPistonsReadActualExtension() {
        var bulb = mock(CopperBulb.class);
        when(bulb.isLit()).thenReturn(true, false);
        when(bulb.isPowered()).thenReturn(false, true);
        var piston = mock(Piston.class);
        when(piston.isExtended()).thenReturn(false, true);
        when(block.getType()).thenReturn(Material.COPPER_BULB);
        when(block.getBlockData()).thenReturn(bulb, bulb, piston, piston);
        for (String expected : new String[]{"Lit · Unpowered\nComparator output · 15/15",
                "Unlit · Powered\nComparator output · 0/15", "Retracted", "Extended"}) {
            assertEquals(Component.text(expected, NamedTextColor.RED), RedstoneLabels.reading(block));
        }
        verify(block, never()).getBlockPower();
    }

    @ParameterizedTest
    @EnumSource(value = Material.class, names = {"REDSTONE_LAMP", "REDSTONE_WALL_TORCH", "REDSTONE_TORCH"})
    void lightReadingsExcludeUnrelatedLitBlocks(Material type) {
        var lamp = mock(Lightable.class);
        when(block.getBlockData()).thenReturn(lamp);
        when(block.getType()).thenReturn(type, type, Material.CAMPFIRE);
        when(lamp.isLit()).thenReturn(false, true);
        assertEquals(Component.text("Unlit", NamedTextColor.RED), RedstoneLabels.reading(block));
        assertEquals(Component.text("Lit", NamedTextColor.RED), RedstoneLabels.reading(block));
        assertNull(RedstoneLabels.reading(block));
    }

    @Test
    void comparesVisibleFoodHoneyChargesAndEyesWithoutLookingUpBlockEntities() {
        var cake = mock(Cake.class);
        when(cake.getMaximumBites()).thenReturn(6);
        for (int bites = 0; bites <= 6; bites++) {
            when(cake.getBites()).thenReturn(bites);
            checkOutput(Material.CAKE, cake, 14 - bites * 2);
        }
        var hive = mock(Beehive.class);
        when(hive.getHoneyLevel()).thenReturn(4);
        checkOutput(Material.BEEHIVE, hive, 4);
        checkOutput(Material.BEE_NEST, hive, 4);
        var anchor = mock(RespawnAnchor.class);
        when(anchor.getMaximumCharges()).thenReturn(4);
        int[] outputs = {0, 3, 7, 11, 15};
        for (int level = 0; level < outputs.length; level++) {
            when(anchor.getCharges()).thenReturn(level);
            checkOutput(Material.RESPAWN_ANCHOR, anchor, outputs[level]);
        }
        var frame = mock(EndPortalFrame.class);
        checkOutput(Material.END_PORTAL_FRAME, frame, 0);
        when(frame.hasEye()).thenReturn(true);
        checkOutput(Material.END_PORTAL_FRAME, frame, 15);
    }

    @Test
    void comparesCauldronsCandleCakesAndCompostButNeverLiquidSourcesOrChests() {
        var basic = mock(BlockData.class);
        checkOutput(Material.CAULDRON, basic, 0);
        checkOutput(Material.LAVA_CAULDRON, basic, 3);
        checkOutput(Material.CANDLE_CAKE, basic, 14);
        checkOutput(Material.PINK_CANDLE_CAKE, mock(Lightable.class), 14);
        var fill = mock(Levelled.class);
        when(fill.getLevel()).thenReturn(2);
        checkOutput(Material.WATER_CAULDRON, fill, 2);
        checkOutput(Material.POWDER_SNOW_CAULDRON, fill, 2);
        when(fill.getLevel()).thenReturn(8);
        checkOutput(Material.COMPOSTER, fill, 8);
        checkOutput(Material.WATER, fill, -1);
        checkOutput(Material.LAVA, fill, -1);
        checkOutput(Material.CHEST, basic, -1);
    }

    @ParameterizedTest
    @CsvSource({"-1,None", "0,Top left", "1,Top middle", "2,Top right", "3,Bottom left",
            "4,Bottom middle", "5,Bottom right"})
    void shelfOutputTracksTheLastSlotEvenAfterRemovingABook(int slot, String last) {
        var shelf = mock(ChiseledBookshelf.class);
        var data = mock(org.bukkit.block.data.type.ChiseledBookshelf.class);
        when(block.getType()).thenReturn(Material.CHISELED_BOOKSHELF);
        when(block.getBlockData()).thenReturn(data);
        when(block.getState(false)).thenReturn(shelf);
        when(shelf.getLastInteractedSlot()).thenReturn(slot);
        assertTrue(RedstoneLabels.supports(Material.CHISELED_BOOKSHELF, data));
        verify(block, never()).getState(anyBoolean());
        assertEquals(Component.text("Last slot · " + last + "\nComparator output · " + (slot + 1) + "/15",
                NamedTextColor.RED), RedstoneLabels.reading(block));
        verify(shelf).getLastInteractedSlot();
        verifyNoMoreInteractions(shelf);
        verifyNoInteractions(data);
    }

    @Test
    void anEmptyLecternHasNoComparatorOutputAndNeedsNoBlockEntity() {
        var data = mock(org.bukkit.block.data.type.Lectern.class);
        when(block.getBlockData()).thenReturn(data);
        assertTrue(RedstoneLabels.supports(Material.LECTERN, data));
        assertEquals(Component.text("Unpowered\nComparator output · 0/15", NamedTextColor.RED),
                RedstoneLabels.reading(block));
        verify(block, never()).getState(anyBoolean());
    }

    @ParameterizedTest
    @CsvSource({"0,0,15", "1,0,15", "2,0,1", "2,1,15", "3,1,8", "9,1,2", "15,9,10", "100,98,14", "100,99,15"})
    void pageOutputIsIndependentOfTheLecternPulse(int pages, int page, int output) {
        var data = mock(org.bukkit.block.data.type.Lectern.class);
        when(block.getBlockData()).thenReturn(data);
        when(data.isPowered()).thenReturn(false, true);
        when(data.hasBook()).thenReturn(true);
        var stand = mock(Lectern.class);
        var inventory = mock(Inventory.class);
        var book = mock(ItemStack.class);
        when(block.getState(false)).thenReturn(stand);
        when(stand.getInventory()).thenReturn(inventory);
        when(stand.getPage()).thenReturn(page);
        when(inventory.getItem(0)).thenReturn(book);
        try (var components = mockStatic(ItemComponents.class)) {
            var content = mock(WritableBookContent.class);
            components.when(() -> ItemComponents.draft(book)).thenReturn(content);
            when(content.pages()).thenReturn(Collections.nCopies(pages, null));
            String reading = "\nComparator output · " + output + "/15";
            assertEquals(Component.text("Unpowered" + reading, NamedTextColor.RED), RedstoneLabels.reading(block));
            assertEquals(Component.text("Powered" + reading, NamedTextColor.RED), RedstoneLabels.reading(block));
            verify(stand, never()).setPage(anyInt());
            verify(book, never()).effectiveName();
            verify(book, never()).getItemMeta();
        }
    }

    @Test
    void unavailableHiddenOrChangingBooksKeepOnlyThePublicPulseReading() {
        var data = mock(org.bukkit.block.data.type.Lectern.class);
        when(block.getBlockData()).thenReturn(data);
        when(data.hasBook()).thenReturn(true);
        var stand = mock(Lectern.class);
        var inventory = mock(Inventory.class);
        var book = mock(ItemStack.class);
        when(block.getState(false)).thenReturn(null, stand);
        when(stand.getInventory()).thenReturn(inventory);
        when(inventory.getItem(0)).thenReturn(null, book);
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.hidesName(book)).thenReturn(true, false);
            var power = Component.text("Unpowered", NamedTextColor.RED);
            for (int i = 0; i < 3; i++) assertEquals(power, RedstoneLabels.reading(block));
            verify(stand, never()).getPage();
            components.verify(() -> ItemComponents.writtenBook(book), never());
            assertEquals(power, RedstoneLabels.reading(block));
            var content = mock(WritableBookContent.class);
            components.when(() -> ItemComponents.draft(book)).thenReturn(content);
            when(content.pages()).thenReturn(Collections.nCopies(8, null));
            when(stand.getPage()).thenReturn(-1, 8);
            assertEquals(power, RedstoneLabels.reading(block));
            assertEquals(power, RedstoneLabels.reading(block));
        }
    }

    @Test
    void missingAndOutOfRangeLastSlotsStaySilent() {
        var shelf = mock(ChiseledBookshelf.class);
        when(block.getType()).thenReturn(Material.CHISELED_BOOKSHELF);
        when(block.getBlockData()).thenReturn(mock(org.bukkit.block.data.type.ChiseledBookshelf.class));
        when(block.getState(false)).thenReturn(null, shelf);
        when(shelf.getLastInteractedSlot()).thenReturn(-2, 6);
        for (int check = 0; check < 3; check++) assertNull(RedstoneLabels.reading(block));
        verify(shelf, never()).getInventory();
    }

    @Test
    void aTorchInTheOffhandComparesOnlyTheHeldDiscAtAVisibleSurface() {
        var player = inspectWithCompass();
        var disc = mock(ItemStack.class);
        var torch = mock(ItemStack.class);
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(torch);
        when(torch.getType()).thenReturn(Material.TORCH, Material.REDSTONE_TORCH);
        when(disc.getType()).thenReturn(Material.DISC_FRAGMENT_5, Material.MUSIC_DISC_5);
        listener.inspect(player, disc);
        verifyNoInteractions(inventory);
        listener.inspect(player, disc);
        verify(player, never()).getEyeLocation();
        var eye = key.clone().add(.5, 2, .5);
        eye.setPitch(90);
        when(player.getEyeLocation()).thenReturn(eye);
        when(block.getX()).thenReturn(16);
        when(block.getZ()).thenReturn(-1);
        when(world.rayTraceBlocks(any(), any(), eq(6d), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(null, new RayTraceResult(new Vector(16.5, 65, -.5), block, BlockFace.UP));
        Component reading = Component.text("Disc length · 1m 5s\nComparator output · 2/15", NamedTextColor.RED);
        try (var reader = mockStatic(RedstoneLabels.class)) {
            reader.when(() -> RedstoneLabels.discSignal(disc)).thenReturn(null, reading);
            listener.inspect(player, disc);
            reader.verify(() -> RedstoneLabels.discSignal(disc), never());
            listener.inspect(player, disc);
            verifyNoInteractions(labels);
            listener.inspect(player, disc);
        }
        verify(labels).showInspection(player, new Location(world, 16.5, 65.1, -.5), reading);
        verify(block, never()).getState(anyBoolean());
        verify(disc, never()).setAmount(anyInt());
        verify(torch, never()).setAmount(anyInt());
    }

    @Test
    void anEmptyJukeboxReadsZeroWithoutRequestingAnItem() {
        var data = mock(org.bukkit.block.data.type.Jukebox.class);
        when(block.getType()).thenReturn(Material.JUKEBOX);
        when(block.getBlockData()).thenReturn(data);
        assertTrue(RedstoneLabels.supports(Material.JUKEBOX, data));
        assertEquals(Component.text("Empty\nComparator output · 0/15", NamedTextColor.RED), RedstoneLabels.reading(block));
        verify(block, never()).getState(anyBoolean());
    }

    @Test
    void discChecksLeavePlaybackAndInventoriesAloneAndIgnoreHiddenOrMissingDiscs() {
        var data = mock(org.bukkit.block.data.type.Jukebox.class);
        var jukebox = mock(Jukebox.class);
        var disc = mock(ItemStack.class);
        when(block.getType()).thenReturn(Material.JUKEBOX);
        when(block.getBlockData()).thenReturn(data);
        when(data.hasRecord()).thenReturn(true);
        when(block.getState(false)).thenReturn(null, jukebox);
        when(jukebox.getRecord()).thenReturn(disc);
        when(disc.isEmpty()).thenReturn(true, false);
        Component reading = Component.text("Disc length · 2m 4s\nComparator output · 12/15", NamedTextColor.RED);
        try (var labels = mockStatic(RedstoneLabels.class)) {
            labels.when(() -> RedstoneLabels.reading(block)).thenCallRealMethod();
            labels.when(() -> RedstoneLabels.discSignal(disc)).thenReturn(null, reading);
            for (int i = 0; i < 3; i++) assertNull(RedstoneLabels.reading(block));
            assertEquals(reading, RedstoneLabels.reading(block));
        }
        verify(jukebox, times(3)).getRecord();
        verifyNoMoreInteractions(jukebox);
        verify(disc, never()).getItemMeta();
    }

    private void checkOutput(Material type, BlockData data, int expected) {
        when(block.getType()).thenReturn(type);
        when(block.getBlockData()).thenReturn(data);
        assertEquals(expected >= 0, RedstoneLabels.supports(type, data));
        assertEquals(expected < 0 ? null : Component.text("Comparator output · " + expected + "/15", NamedTextColor.RED),
                RedstoneLabels.reading(block));
        verify(block, never()).getBlockPower();
        verify(block, never()).getState();
        verify(block, never()).getState(anyBoolean());
    }

    @Test
    void includesSensorRangeAndLastFrequencySeparatelyFromCurrentPower() {
        Player player = inspectWithCompass();
        var sensor = mock(org.bukkit.block.data.type.CalibratedSculkSensor.class);
        var state = mock(SculkSensor.class);
        when(block.getType()).thenReturn(Material.CALIBRATED_SCULK_SENSOR);
        when(block.getBlockData()).thenReturn(sensor);
        when(block.getState(false)).thenReturn(state);
        when(sensor.getMaximumPower()).thenReturn(15);
        when(state.getLastVibrationFrequency()).thenReturn(9);
        when(state.getListenerRange()).thenReturn(16);
        listener.onAdjust(click);
        verify(labels).showPrivateText(same(player), any(),
                eq(Component.text("Signal · 0/15\nRange · 16 blocks\nLast frequency · 9", NamedTextColor.RED)), eq(40));
        verify(state, never()).setLastVibrationFrequency(anyInt());
    }

    @Test
    void readingsRequireAnAllowedNearbyClickAndARelevantComponent() {
        Player player = inspectWithCompass();
        when(click.useItemInHand()).thenReturn(Event.Result.DENY, Event.Result.DEFAULT);
        listener.onAdjust(click);
        when(plugin.isContainerCheck(click)).thenReturn(true, false);
        listener.onAdjust(click);
        when(player.isChunkSent(anyLong())).thenReturn(false, true);
        listener.onAdjust(click);
        when(player.getEyeLocation()).thenReturn(key.clone().add(50, 0, 0), key.clone());
        listener.onAdjust(click);
        verify(block, never()).getBlockData();
        when(block.getType()).thenReturn(Material.LODESTONE);
        when(block.getBlockData()).thenReturn(mock(BlockData.class));
        listener.onAdjust(click);
        verifyNoInteractions(labels);
        verify(click, never()).setUseItemInHand(any());
    }

    @Test
    void formatsManualSettingsIndependentlyOfSignalStrength() {
        assertEquals("Delay · 1 redstone tick", RedstoneLabels.setting(repeater));
        var lever = mock(Switch.class);
        when(lever.isPowered()).thenReturn(true, false);
        assertEquals("Lever · On", RedstoneLabels.setting(lever));
        assertEquals("Lever · Off", RedstoneLabels.setting(lever));
        var comparator = mock(Comparator.class);
        when(comparator.getMode()).thenReturn(Comparator.Mode.COMPARE, Comparator.Mode.SUBTRACT);
        assertEquals("Comparator · Compare", RedstoneLabels.setting(comparator));
        assertEquals("Comparator · Subtract", RedstoneLabels.setting(comparator));
        var sensor = mock(DaylightDetector.class);
        when(sensor.isInverted()).thenReturn(true, false);
        assertEquals("Sensor · Inverted", RedstoneLabels.setting(sensor));
        assertEquals("Sensor · Normal", RedstoneLabels.setting(sensor));
    }
}
