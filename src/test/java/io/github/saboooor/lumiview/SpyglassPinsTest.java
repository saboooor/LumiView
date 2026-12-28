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
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

class SpyglassPinsTest {
    private final PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
    private final SpyglassPins pins = new SpyglassPins(sender);
    private final World world = mock(World.class);
    private final Player player = mock(Player.class);
    private final Location eye = new Location(world, 4, 65, 2);
    private final PlayerToggleSneakEvent sneak = new PlayerToggleSneakEvent(player, true);
    private final ItemStack glass = mock(ItemStack.class);
    private final Block target = mock(Block.class);
    private final UUID id = UUID.randomUUID();
    private MockedStatic<Bukkit> bukkit;

    @BeforeEach
    void setup() {
        UUID worldId = UUID.randomUUID();
        when(world.getUID()).thenReturn(worldId);
        when(player.getUniqueId()).thenReturn(id);
        when(player.getWorld()).thenReturn(world);
        when(player.getEyeLocation()).thenAnswer(call -> eye.clone());
        when(player.hasActiveItem()).thenReturn(true);
        when(player.getActiveItem()).thenReturn(glass);
        when(glass.getType()).thenReturn(Material.SPYGLASS);
        when(player.isChunkSent(anyLong())).thenReturn(true);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        when(target.getZ()).thenReturn(48);
        when(world.rayTraceBlocks(any(), any(), eq(64.0), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(4, 65, 48), target, BlockFace.NORTH));
        when(sender.nextEntityId()).thenReturn(91, 92);
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(player);
        bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
    }

    @AfterEach
    void tearDown() {
        bukkit.close();
        HologramGroup.clear();
    }

    @Test
    void marksOneVisibleFaceUpdatesOnlyWholeBlockChangesAndStopsOnArrival() {
        pins.onSneak(sneak);
        verify(sender).spawnText(same(player), eq(91), any(), eq(new Location(world, 4, 65, 47.9)),
                eq(Component.text("◆ 46 blocks", NamedTextColor.AQUA)), anyInt(), anyFloat(), anyFloat(), any());
        when(player.hasActiveItem()).thenReturn(false);
        eye.setZ(2.3);
        pins.refresh();
        verify(sender, never()).updateText(any(), anyInt(), any());
        eye.setZ(38);
        pins.refresh();
        pins.refresh();
        verify(sender).updateText(player, 91, Component.text("◆ 10 blocks", NamedTextColor.AQUA));
        eye.setZ(46);
        pins.refresh();
        pins.disable();
        verify(sender).destroy(player, 91);
        verify(world).rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean());
        verify(target, never()).getState(anyBoolean());
    }

    @Test
    void verticalSightlinesMeasureTheCeilingAndKeepTextBelowIt() {
        eye.setPitch(-90);
        when(target.getZ()).thenReturn(2);
        when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean()))
                .thenReturn(new RayTraceResult(new Vector(4, 87, 2), target, BlockFace.DOWN));
        pins.onSneak(sneak);
        verify(sender).spawnText(same(player), eq(91), any(), eq(new Location(world, 4, 86.5, 2)),
                eq(Component.text("◆ 22 blocks", NamedTextColor.AQUA)), anyInt(), anyFloat(), anyFloat(), any());
    }

    @Test
    void aBoundaryHitCannotRevealTheUnsentSideOfAChunkBorder() {
        when(target.getZ()).thenReturn(48);
        when(player.isChunkSent(Chunk.getChunkKey(0, 3))).thenReturn(false);
        when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean()))
                .thenReturn(new RayTraceResult(new Vector(4, 65, 47.999), target, BlockFace.NORTH));
        pins.onSneak(sneak);
        verifyNoInteractions(sender);
    }

    @Test
    void aHitOutsideTheClippedRangeCannotBecomeAMarker() {
        when(world.isChunkLoaded(0, 1)).thenReturn(false);
        when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean()))
                .thenReturn(new RayTraceResult(new Vector(4, 65, 48), target, BlockFace.NORTH));
        pins.onSneak(sneak);
        verifyNoInteractions(sender);
    }

    @Test
    void aNewPointReplacesTheOldPinAndEmptySkyClearsIt() {
        pins.onSneak(sneak);
        eye.setZ(7);
        pins.onSneak(sneak);
        verify(sender).destroy(player, 91);
        when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean())).thenReturn(null);
        pins.onSneak(sneak);
        pins.disable();
        verify(sender).destroy(player, 92);
        verify(sender, times(2)).nextEntityId();
    }

    @Test
    void inactiveSpyglassOtherItemsSneakReleaseAndHiddenHintsDoNotTrace() {
        when(player.hasActiveItem()).thenReturn(false, true);
        pins.onSneak(sneak);
        when(glass.getType()).thenReturn(Material.BOW, Material.SPYGLASS);
        pins.onSneak(sneak);
        pins.onSneak(new PlayerToggleSneakEvent(player, false));
        HologramGroup.ACTIVITY.setHidden(player, true);
        pins.onSneak(sneak);
        verify(world, never()).rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean());
        verifyNoInteractions(sender);
    }

    @Test
    void cutsOffTheTraceBeforeDistantUnsentOrUnloadedColumns() {
        when(player.isChunkSent(Chunk.getChunkKey(0, 3))).thenReturn(false);
        pins.onSneak(sneak);
        verify(world).rayTraceBlocks(any(), any(), doubleThat(d -> Math.abs(d - 45.999) < .0001), any(), eq(false));
        verify(world, never()).isChunkLoaded(0, 4);
        when(world.isChunkLoaded(0, 2)).thenReturn(false);
        pins.onSneak(sneak);
        verify(world).rayTraceBlocks(any(), any(), doubleThat(d -> Math.abs(d - 29.999) < .0001), any(), eq(false));
        when(player.isChunkSent(Chunk.getChunkKey(0, 0))).thenReturn(false);
        pins.onSneak(sneak);
        verify(world, times(2)).rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean());
        verifyNoInteractions(sender);
    }

    @Test
    void checksBothSideColumnsAtExactCornersAcrossSeveralChunks() {
        eye.setX(2);
        when(player.isChunkSent(Chunk.getChunkKey(2, 1))).thenReturn(false);
        assertEquals(Math.sqrt(2) * 30 - .001,
                Sightline.loadedRange(eye, new Vector(1, 0, 1).normalize(), 64, player), .0001);
        verify(world, never()).isChunkLoaded(2, 2);
    }

    @Test
    void expiresOnceAfterThirtySecondsWithoutLeakingAViewer() {
        pins.onSneak(sneak);
        for (int tick = SpyglassPins.PERIOD; tick < 600; tick += SpyglassPins.PERIOD) pins.refresh();
        verify(sender, never()).destroy(any(), anyInt());
        pins.refresh();
        pins.disable();
        verify(sender).destroy(player, 91);
    }

    @ParameterizedTest
    @ValueSource(strings = {"death", "unsent", "hidden", "unloaded", "disable", "world"})
    void removesStaleMarkersImmediately(String reason) {
        pins.onSneak(sneak);
        switch (reason) {
            case "death" -> when(player.isDead()).thenReturn(true);
            case "unsent" -> when(player.isChunkSent(Chunk.getChunkKey(0, 3))).thenReturn(false);
            case "hidden" -> HologramGroup.GLOBAL.setHidden(player, true);
            case "unloaded" -> bukkit.when(() -> Bukkit.getWorld(world.getUID())).thenReturn(null);
            case "disable" -> pins.disable();
            case "world" -> when(player.getWorld()).thenReturn(mock(World.class));
        }
        pins.refresh();
        verify(sender).destroy(player, 91);
        pins.disable();
        verify(sender).destroy(player, 91);
    }

    @Test
    void clientWorldResetForgetsMarkersWithoutSendingPacketsToANewSession() {
        pins.onSneak(sneak);
        pins.forgetViewer(id);
        eye.setZ(15);
        pins.refresh();
        pins.disable();
        verify(sender, never()).updateText(any(), anyInt(), any());
        verify(sender, never()).destroy(any(), anyInt());
    }
}
