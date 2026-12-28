package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Brushable;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

class BrushProgressTest {
    private final PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
    private final ActivityLabels labels = new ActivityLabels(null, sender);
    private final BrushInspection tool = new BrushInspection(labels, false, false, false, true, false);
    private final UUID id = UUID.randomUUID();
    private final Player viewer = mock(Player.class);
    private final World world = mock(World.class);
    private final Block block = mock(Block.class);
    private final Brushable data = mock(Brushable.class);
    private final ItemStack brush = mock(ItemStack.class);
    private MockedStatic<Bukkit> bukkit;

    @BeforeEach
    void setup() {
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(viewer);
        when(viewer.getUniqueId()).thenReturn(id);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, 1, 65, 2));
        var inventory = mock(PlayerInventory.class);
        when(viewer.getInventory()).thenReturn(inventory);
        when(inventory.getItemInMainHand()).thenReturn(brush);
        when(brush.getType()).thenReturn(Material.BRUSH);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(viewer.isChunkSent(0L)).thenReturn(true);
        when(world.rayTraceBlocks(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(1, 65, 5), block, BlockFace.NORTH));
        when(block.getType()).thenReturn(Material.SUSPICIOUS_SAND);
        when(block.getBlockData()).thenReturn(data);
        when(data.getMaximumDusted()).thenReturn(3);
        when(sender.nextEntityId()).thenReturn(17, 18);
    }

    @AfterEach
    void reset() {
        bukkit.close();
        HologramGroup.clear();
    }

    private void refresh() {
        labels.refresh();
        labels.refresh();
    }

    @ParameterizedTest
    @EnumSource(value = Material.class, names = {"SUSPICIOUS_SAND", "SUSPICIOUS_GRAVEL"})
    void followsOnlyVisibleStageChangesIncludingDecayWithoutInspectingLoot(Material type) {
        when(block.getType()).thenReturn(type);
        tool.inspect(viewer, brush);
        var text = ArgumentCaptor.forClass(Component.class);
        verify(sender).spawnText(same(viewer), eq(17), any(), eq(new Location(world, 1, 65, 4.9)),
                text.capture(), anyInt(), anyFloat(), anyFloat(), any());
        var plain = PlainTextComponentSerializer.plainText();
        assertTrue(plain.serialize(text.getValue()).contains("10 strokes left"));
        for (int stage : new int[]{0, 1, 1, 2, 3, 3, 2, 0}) {
            when(data.getDusted()).thenReturn(stage);
            refresh();
        }
        verify(sender, times(5)).updateText(same(viewer), eq(17), text.capture());
        var expected = List.of("10", "8–9", "5–7", "1–4", "5–7", "10").stream()
                .map(amount -> "Brushing · " + amount + " strokes left").toList();
        assertEquals(expected, text.getAllValues().stream().map(plain::serialize).toList());
        verify(sender, never()).destroy(any(), anyInt());
        verify(sender).nextEntityId();
        verify(block, never()).getState(anyBoolean());
        verify(block, never()).getState();
        verify(block, never()).setBlockData(any());
        verify(data, never()).setDusted(anyInt());
        verify(brush, never()).setItemMeta(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"complete", "different", "wall", "unloaded", "unsent", "slot", "hidden", "dead", "replaced"})
    void stopsFollowingTheFirstTargetAsSoonAsItIsNoLongerAvailable(String reason) {
        tool.inspect(viewer, brush);
        clearInvocations(block, sender);
        switch (reason) {
            case "complete" -> when(block.getType()).thenReturn(Material.SAND);
            case "different" -> when(block.getType()).thenReturn(Material.SUSPICIOUS_GRAVEL);
            case "wall" -> {
                var wall = mock(Block.class);
                when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false)))
                        .thenReturn(new RayTraceResult(new Vector(1, 65, 4), wall, BlockFace.NORTH));
            }
            case "unloaded" -> when(world.isChunkLoaded(0, 0)).thenReturn(false);
            case "unsent" -> when(viewer.isChunkSent(0L)).thenReturn(false);
            case "slot" -> when(brush.getType()).thenReturn(Material.STICK);
            case "hidden" -> HologramGroup.ACTIVITY.setHidden(viewer, true);
            case "dead" -> when(viewer.isDead()).thenReturn(true);
            case "replaced" -> labels.showPrivateText(viewer, new Location(world, 1, 65, 5), Component.text("Other"), 100);
        }
        refresh();
        refresh();
        verify(sender).destroy(viewer, 17);
        verify(sender, never()).updateText(any(), anyInt(), any());
        verify(block, never()).getBlockData();
    }

    @Test
    void updatesHaveABoundedLifetimeEvenWhenThePlayerKeepsAiming() {
        tool.inspect(viewer, brush);
        for (int i = 0; i < 49; i++) refresh();
        verify(sender, never()).destroy(viewer, 17);
        refresh();
        verify(sender).destroy(viewer, 17);
        clearInvocations(block, sender);
        refresh();
        verifyNoInteractions(block, sender);
    }

    @Test
    void disabledToolsOrdinarySandAndUnrecognizedStatesDoNotStartTracking() {
        new BrushInspection(labels, true, false, false, false, false).inspect(viewer, brush);
        when(block.getType()).thenReturn(Material.SAND, Material.GRAVEL);
        tool.inspect(viewer, brush);
        tool.inspect(viewer, brush);
        verify(block, never()).getBlockData();
        when(block.getType()).thenReturn(Material.SUSPICIOUS_SAND);
        when(data.getMaximumDusted()).thenReturn(4);
        tool.inspect(viewer, brush);
        verifyNoInteractions(sender);
    }
}
