package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.AnaloguePowerable;
import org.bukkit.block.data.Powerable;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

class PulseMeterTest extends ItemComponentFixture {
    private final LumiViewPlugin plugin = mock(LumiViewPlugin.class);
    private final PulseMeter meter = new PulseMeter(plugin);
    private final BukkitScheduler scheduler = mock(BukkitScheduler.class);
    private final BukkitTask task = mock(BukkitTask.class);
    private final World world = mock(World.class);
    private final Location origin = new Location(world, -1, 65, 4);
    private final Block block = mock(Block.class);
    private final AnaloguePowerable analogue = mock(AnaloguePowerable.class);
    private final ItemStack clock = mock(ItemStack.class);
    private final ItemStack torch = mock(ItemStack.class);
    private final UUID worldId = UUID.randomUUID();
    private Player player;
    private MockedStatic<Bukkit> bukkit;

    @BeforeEach
    void setup() {
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
        bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
        when(scheduler.runTaskTimer(same(plugin), any(Runnable.class), eq(1L), eq(1L))).thenReturn(task);
        when(world.getUID()).thenReturn(worldId);
        when(world.isChunkLoaded(-1, 0)).thenReturn(true);
        when(world.getBlockAt(origin)).thenReturn(block);
        when(block.getX()).thenReturn(-1);
        when(block.getZ()).thenReturn(4);
        when(block.getLocation()).thenReturn(origin);
        when(block.getBlockData()).thenReturn(analogue);
        when(analogue.getMaterial()).thenReturn(Material.TARGET);
        when(analogue.getMaximumPower()).thenReturn(15);
        when(clock.getType()).thenReturn(Material.CLOCK);
        when(torch.getType()).thenReturn(Material.REDSTONE_TORCH);
        player = viewer();
    }

    private Player viewer() {
        var viewer = mock(Player.class);
        UUID id = UUID.randomUUID();
        when(viewer.getUniqueId()).thenReturn(id);
        bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(viewer);
        when(viewer.getWorld()).thenReturn(world);
        when(viewer.isOnline()).thenReturn(true);
        when(viewer.isChunkSent(Chunk.getChunkKey(-1, 0))).thenReturn(true);
        var eye = origin.clone().add(.5, 2, .5);
        eye.setPitch(90);
        when(viewer.getEyeLocation()).thenReturn(eye);
        var inventory = mock(PlayerInventory.class);
        when(viewer.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(clock);
        return viewer;
    }

    private Runnable sampling() {
        var tick = ArgumentCaptor.forClass(Runnable.class);
        verify(scheduler).runTaskTimer(same(plugin), tick.capture(), eq(1L), eq(1L));
        return tick.getValue();
    }

    @AfterEach
    void close() {
        bukkit.close();
        HologramGroup.clear();
    }

    @Test
    void aTorchAndClockStartAndFinishWithoutChangingTheComponent() {
        when(world.rayTrace(any(), any(), eq(6d), eq(FluidCollisionMode.NEVER), eq(false), eq(0d), any()))
                .thenReturn(new RayTraceResult(new Vector(-.5, 66, 4.5), block, BlockFace.UP));
        var labels = mock(ActivityLabels.class);
        var tool = new RedstoneLabels(plugin, labels);
        when(analogue.getPower()).thenReturn(11);
        tool.inspect(player, torch);
        verify(labels).showInspection(same(player), any(), eq(Component.text("Signal · 11/15", NamedTextColor.RED)));
        verify(block).getBlockData();
        var tick = sampling();
        when(analogue.getPower()).thenReturn(0, 2, 12, 8, 0, 0, 15, 0);
        for (int i = 0; i < 8; i++) tick.run();
        tool.inspect(player, torch);
        verify(player).sendActionBar(Component.text("Finished · Pulses 2 · High 1t · Cycle 5t", NamedTextColor.GREEN));
        tick.run();
        verify(task).cancel();
        verify(analogue, never()).setPower(anyInt());
        verify(block, never()).getState(anyBoolean());
        verify(block, never()).getBlockPower();
    }

    @Test
    void samplingEndsAtTwoHundredGameTicksAndReportsOnlyCompleteWidths() {
        var binary = mock(Powerable.class);
        when(binary.getMaterial()).thenReturn(Material.LEVER);
        when(block.getBlockData()).thenReturn(binary);
        meter.toggle(player, torch, block, binary);
        var tick = sampling();
        when(binary.isPowered()).thenReturn(true);
        for (int i = 1; i <= 199; i++) {
            if (i == 5) when(binary.isPowered()).thenReturn(false);
            tick.run();
        }
        verify(task, never()).cancel();
        verify(player).sendActionBar(Component.text("Timing · 9s · Pulses 1 · High 4t", NamedTextColor.AQUA));
        when(binary.isPowered()).thenReturn(true);
        tick.run();
        verify(player).sendActionBar(Component.text("Finished · Pulses 2 · High 4t · Cycle 199t", NamedTextColor.GREEN));
        verify(player, times(11)).sendActionBar(any(Component.class));
        verify(block, times(200)).getBlockData();
        verify(task).cancel();
    }

    @Test
    void switchingTargetsAndStoppingOnePlayerLeaveTheOtherMeterRunning() {
        meter.toggle(player, torch, block, analogue);
        var second = viewer();
        meter.toggle(second, torch, block, analogue);
        var tick = sampling();
        when(analogue.getPower()).thenReturn(3);
        tick.run();
        var another = mock(Block.class);
        var next = origin.clone().add(0, 0, 1);
        when(another.getLocation()).thenReturn(next);
        when(another.getBlockData()).thenReturn(analogue);
        when(world.getBlockAt(next)).thenReturn(another);
        meter.toggle(player, torch, another, analogue);
        when(analogue.getPower()).thenReturn(0);
        tick.run();
        meter.toggle(second, torch, block, analogue);
        verify(second).sendActionBar(Component.text("Finished · Pulses 1 · High 1t", NamedTextColor.GREEN));
        tick.run();
        verify(task, never()).cancel();
        meter.toggle(player, torch, another, analogue);
        verify(player).sendActionBar(Component.text("Finished · Pulses 0", NamedTextColor.GREEN));
        tick.run();
        verify(task).cancel();
        verify(another, times(2)).getBlockData();
        verify(block, times(3)).getBlockData();
    }

    @ParameterizedTest
    @ValueSource(strings = {"offline", "dead", "world", "hidden", "unloaded", "unsent", "distant", "clock", "concealed", "replaced"})
    void unavailableBlocksOrPlayersEndSamplingImmediately(String reason) {
        meter.toggle(player, torch, block, analogue);
        var tick = sampling();
        switch (reason) {
            case "offline" -> when(player.isOnline()).thenReturn(false);
            case "dead" -> when(player.isDead()).thenReturn(true);
            case "world" -> bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(null);
            case "hidden" -> HologramGroup.ACTIVITY.setHidden(player, true);
            case "unloaded" -> when(world.isChunkLoaded(-1, 0)).thenReturn(false);
            case "unsent" -> when(player.isChunkSent(anyLong())).thenReturn(false);
            case "distant" -> when(player.getEyeLocation()).thenReturn(origin.clone().add(9, .5, .5));
            case "clock" -> when(clock.getType()).thenReturn(Material.COMPASS);
            case "concealed" -> components.when(() -> ItemComponents.hidesName(clock)).thenReturn(true);
            case "replaced" -> when(analogue.getMaterial()).thenReturn(Material.REDSTONE_WIRE);
        }
        tick.run();
        verify(task).cancel();
        if (!reason.equals("replaced")) verify(world, never()).getBlockAt(any(Location.class));
        verify(player).sendActionBar(Component.text("Timing · 10s · Pulses 0", NamedTextColor.AQUA));
        verify(player).sendActionBar(any(Component.class));
    }

    @Test
    void noBackgroundTaskWithoutTwoVisibleTools() {
        components.when(() -> ItemComponents.hidesName(torch)).thenReturn(true);
        meter.toggle(player, torch, block, analogue);
        components.when(() -> ItemComponents.hidesName(torch)).thenReturn(false);
        when(clock.getType()).thenReturn(Material.COMPASS);
        meter.toggle(player, torch, block, analogue);
        verifyNoInteractions(scheduler);
        verify(player, never()).sendActionBar(any(Component.class));
    }
}
