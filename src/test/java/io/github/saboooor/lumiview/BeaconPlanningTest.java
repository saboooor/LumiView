package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Beacon;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

class BeaconPlanningTest extends ItemComponentFixture {
    private final World world = mock(World.class);
    private final Player player = mock(Player.class);
    private final Block floor = mock(Block.class);
    private final ItemStack held = mock(ItemStack.class);
    private final ItemStack other = mock(ItemStack.class);
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    private final ActivityLabels labels = mock(ActivityLabels.class);
    private final BeaconPlanning tool = new BeaconPlanning(labels);

    @ParameterizedTest
    @CsvSource({"0,0,1", "8,0,1", "9,0,1", "33,0,1", "34,0,2", "82,0,2", "83,0,3", "163,0,3",
            "164,0,4", "200,0,4", "0,2,2", "83,1,1", "15,3,3", "34,64,4"})
    void choosesAffordablePyramidUnlessPaperSelectsATier(int have, int sheets, int tier) {
        assertEquals(tier, BeaconPlanning.tier(have, sheets));
    }

    private void aim(BlockFace face) {
        when(held.getType()).thenReturn(Material.BEACON);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(other);
        when(player.getEyeLocation()).thenReturn(new Location(world, 8, 67, 5));
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.getMaxHeight()).thenReturn(320);
        when(player.isChunkSent(0L)).thenReturn(true);
        when(floor.getWorld()).thenReturn(world);
        when(floor.getLocation()).thenAnswer(call -> new Location(world, 8, 64, 8));
        when(floor.getY()).thenReturn(64);
        when(world.rayTraceBlocks(any(), any(), eq(6d), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(8, 65, 8), floor, face));
    }

    private String reading() {
        tool.inspect(player, held);
        var text = ArgumentCaptor.forClass(Component.class);
        verify(labels).showInspection(same(player), any(), text.capture());
        return PlainTextComponentSerializer.plainText().serialize(text.getValue());
    }

    @Test
    void mixesVisibleBaseMaterialsAndCountsOffhandJustOnce() {
        aim(BlockFace.UP);
        var iron = mock(ItemStack.class);
        var hidden = mock(ItemStack.class);
        when(iron.getAmount()).thenReturn(31);
        when(other.getType()).thenReturn(Material.GOLD_BLOCK);
        when(other.getAmount()).thenReturn(3);
        components.when(() -> ItemComponents.beaconBase(iron)).thenReturn(true);
        components.when(() -> ItemComponents.beaconBase(other)).thenReturn(true);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{iron, null, held, hidden});
        assertEquals("Tier 2 · 5 × 5 base\n34 blocks · Have 34\nMaterials ready", reading());
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(20)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        assertEquals(20, points.getAllValues().stream().distinct().count());
        for (var point : points.getAllValues()) {
            assertEquals(65.05, point.getY(), .0001);
            assertEquals(2.5, Math.max(Math.abs(point.getX() - 8.5), Math.abs(point.getZ() - 8.5)));
        }
        verify(hidden, never()).getAmount();
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
        verify(inventory).getStorageContents();
        verify(inventory).getItemInOffHand();
        verifyNoMoreInteractions(inventory);
    }

    @Test
    void includesTheBeaconAtTheCeilingAndNeverConsumesThePaper() {
        aim(BlockFace.UP);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[0]);
        when(other.getType()).thenReturn(Material.PAPER);
        when(other.getAmount()).thenReturn(4);
        when(world.getMaxHeight()).thenReturn(69, 70);
        assertEquals("Tier 4 · Lower the floor by 1", reading());
        verify(floor, never()).getLocation();
        clearInvocations(labels);
        assertEquals("Tier 4 · 9 × 9 base\n164 blocks · Have 0\nNeed 164 more", reading());
        verify(other, never()).setAmount(anyInt());
        verify(held, never()).setAmount(anyInt());
    }

    @Test
    void upgradesFromTheReportedTierWithoutInspectingThePyramid() {
        var beacon = targetBeacon(2);
        when(held.getAmount()).thenReturn(47);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{held});
        assertEquals("Tier 3 · 7 × 7 full layer\n49 blocks · Have 47\nNeed 2 more", reading());
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(28)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        for (var point : points.getAllValues()) {
            assertEquals(62.05, point.getY(), .0001);
            assertEquals(3.5, Math.max(Math.abs(point.getX() - 8.5), Math.abs(point.getZ() - 8.5)));
        }
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
        verify(floor, never()).getRelative(any(BlockFace.class));
        verify(beacon, never()).update();
    }

    private Beacon targetBeacon(int tier) {
        aim(BlockFace.NORTH);
        when(held.getType()).thenReturn(Material.IRON_BLOCK);
        components.when(() -> ItemComponents.beaconBase(held)).thenReturn(true);
        when(floor.getType()).thenReturn(Material.BEACON);
        var beacon = mock(Beacon.class);
        when(floor.getState(false)).thenReturn(beacon);
        when(beacon.getTier()).thenReturn(tier);
        return beacon;
    }

    @Test
    void fullLockedOrOutOfBoundsBeaconsDoNotReadStorageOrEmitOutlines() {
        var beacon = targetBeacon(4);
        when(beacon.isLocked()).thenReturn(true, false);
        tool.inspect(player, held);
        verify(beacon, never()).getTier();
        verifyNoInteractions(labels);
        assertEquals("Tier 4 · Maximum tier", reading());
        clearInvocations(labels);
        when(beacon.getTier()).thenReturn(0);
        when(world.getMinHeight()).thenReturn(64);
        assertEquals("Tier 1 · Raise the beacon by 1", reading());
        verifyNoInteractions(inventory);
        verify(floor, never()).getLocation();
    }

    @Test
    void ordinaryTargetsAndUnsupportedMaterialsNeverReadBlockState() {
        aim(BlockFace.UP);
        when(held.getType()).thenReturn(Material.STONE);
        tool.inspect(player, held);
        verify(player, never()).getEyeLocation();
        components.when(() -> ItemComponents.beaconBase(held)).thenReturn(true);
        when(floor.getType()).thenReturn(Material.GLASS);
        tool.inspect(player, held);
        verify(floor, never()).getState(anyBoolean());
        verifyNoInteractions(inventory, labels);
    }

    @Test
    void ignoresHiddenBeaconsWallsAndUnsentTargetsBeforeCountingAnything() {
        aim(BlockFace.NORTH);
        components.when(() -> ItemComponents.hidesName(held)).thenReturn(true, false);
        tool.inspect(player, held);
        verify(player, never()).getEyeLocation();
        tool.inspect(player, held);
        aim(BlockFace.UP);
        when(player.isChunkSent(0L)).thenReturn(false);
        tool.inspect(player, held);
        verifyNoInteractions(inventory, labels);
    }
}
