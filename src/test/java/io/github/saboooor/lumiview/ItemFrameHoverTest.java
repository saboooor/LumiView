package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

import io.papermc.paper.world.MoonPhase;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.GlowItemFrame;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class ItemFrameHoverTest {
    private final Player player = mock(Player.class);
    private final World world = mock(World.class);
    private final ItemStack item = mock(ItemStack.class);
    private final PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
    private final HoverLabels labels = new HoverLabels(mock(LumiViewPlugin.class), null, sender);
    private final Location position = new Location(world, 2.5, 64.5, 4.5);
    private ItemFrame frame;

    @BeforeEach
    void setUp() {
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.isSneaking()).thenReturn(true);
        when(player.isChunkSent(0L)).thenReturn(true);
        when(player.getEyeLocation()).thenReturn(new Location(world, 2.5, 64.5, 1.5));
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        when(world.getBlockAt(any(Location.class))).thenReturn(mock(Block.class));
        when(world.rayTraceEntities(any(), any(), eq(HoverLabels.RANGE), eq(0.0), any())).thenAnswer(call -> {
            Predicate<Entity> filter = call.getArgument(4);
            return filter.test(frame) ? new RayTraceResult(position.toVector(), frame) : null;
        });
        when(sender.nextEntityId()).thenReturn(61);
        when(item.clone()).thenReturn(item);
        when(item.isSimilar(item)).thenReturn(true);
        when(item.computeTooltipLines(any(), same(player))).thenReturn(List.of(Component.text("Compass")));
        setFrame(mock(ItemFrame.class), BlockFace.NORTH);
    }

    private void setFrame(ItemFrame target, BlockFace facing) {
        frame = target;
        when(frame.isVisible()).thenReturn(true);
        when(player.canSee(frame)).thenReturn(true);
        when(frame.isTrackedBy(player)).thenReturn(true);
        when(frame.getFacing()).thenReturn(facing);
        when(frame.getLocation()).thenAnswer(call -> position.clone());
        when(frame.getItem()).thenReturn(item);
    }

    private void refresh() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(player));
            labels.refresh();
        }
    }

    @Test
    void aLoadedColumnBeyondTheClientViewStopsBothRays() {
        when(player.getEyeLocation()).thenReturn(new Location(world, 2.5, 64.5, 14.5));
        position.setZ(17);
        when(frame.getZ()).thenReturn(17.0);
        refresh();
        verify(frame, never()).getItem();
        verify(world).rayTraceBlocks(any(), any(), eq(1.499), any(), eq(false));
        verify(world).rayTraceEntities(any(), any(), eq(1.499), eq(0.0), any());
        when(player.isChunkSent(Chunk.getChunkKey(0, 1))).thenReturn(true);
        refresh();
        verify(frame).getItem();
    }

    @Test
    void aHitboxThatProtrudesIntoViewDoesNotRevealAFrameInAnUnsentColumn() {
        when(player.getEyeLocation()).thenReturn(new Location(world, 2.5, 64.5, 12));
        position.setZ(15.95);
        when(frame.getZ()).thenReturn(16.01);
        doAnswer(call -> {
            Predicate<Entity> filter = call.getArgument(4);
            return filter.test(frame) ? new RayTraceResult(position.toVector(), frame) : null;
        }).when(world).rayTraceEntities(any(), any(), anyDouble(), eq(0.0), any());
        refresh();
        verify(frame, never()).getItem();
        verifyNoInteractions(sender);
    }

    @Test
    void aWallClockTicksWithoutCloningTheItemOrRebuildingItsTooltip() {
        when(item.getType()).thenReturn(Material.CLOCK);
        when(item.computeTooltipLines(any(), same(player))).thenReturn(List.of(Component.text("Town clock")));
        when(world.hasSkyLight()).thenReturn(true);
        when(world.getTime()).thenReturn(17999L, 18000L, 18001L, 18002L);
        when(world.getMoonPhase()).thenReturn(MoonPhase.FULL_MOON, MoonPhase.FULL_MOON, MoonPhase.FULL_MOON, MoonPhase.NEW_MOON);
        for (int i = 0; i < 4; i++) refresh();
        var name = Component.empty().append(Component.text("Town clock")).append(Component.newline());
        verify(sender).spawnText(same(player), eq(61), any(), any(),
                eq(name.append(Component.text("23:59 · Full moon", NamedTextColor.GOLD))), anyInt(), anyFloat(), anyFloat(), any());
        verify(sender).updateText(player, 61, name.append(Component.text("00:00 · Full moon", NamedTextColor.GOLD)));
        verify(sender).updateText(player, 61, name.append(Component.text("00:00 · New moon", NamedTextColor.GOLD)));
        verify(sender, times(2)).updateText(any(), anyInt(), any());
        verify(item).computeTooltipLines(any(), same(player));
        verify(item).clone();
        verify(frame, never()).setRotation(any());
    }

    @Test
    void clocksKeepTheirOrdinaryTooltipWithoutDaylightAndNeverRevealHiddenTime() {
        when(item.getType()).thenReturn(Material.CLOCK);
        when(world.hasSkyLight()).thenReturn(false, true);
        when(world.isFixedTime()).thenReturn(true, false);
        refresh();
        refresh();
        verify(sender).spawnText(same(player), eq(61), any(), any(), eq(Component.empty().append(Component.text("Compass"))),
                anyInt(), anyFloat(), anyFloat(), any());
        var hidden = mock(ItemMeta.class);
        when(hidden.isHideTooltip()).thenReturn(true);
        when(item.hasItemMeta()).thenReturn(true);
        when(item.getItemMeta()).thenReturn(hidden);
        when(item.isSimilar(item)).thenReturn(false);
        refresh();
        verify(sender).destroy(player, 61);
        verify(sender, never()).updateText(any(), anyInt(), any());
        verify(world, never()).getTime();
        verify(world, never()).getMoonPhase();
    }

    @ParameterizedTest
    @CsvSource({"0,06:00", "16,06:00", "17,06:01", "6000,12:00", "12000,18:00", "18000,00:00", "23999,05:59"})
    void worldTimeUsesMinecraftDayBoundaries(long tick, String time) {
        when(world.hasSkyLight()).thenReturn(true);
        when(world.getTime()).thenReturn(tick);
        when(world.getMoonPhase()).thenReturn(MoonPhase.WANING_GIBBOUS);
        assertEquals(Component.text(time + " · Waning gibbous", NamedTextColor.GOLD), ClockFace.read(world).line());
    }

    @Test
    void hidingHoverLabelsStopsTargetingAndClearsTheCurrentFrame() {
        refresh();
        try {
            HologramGroup.HOVER.setHidden(player, true);
            refresh();
            verify(sender).destroy(player, 61);
            verify(world).rayTraceEntities(any(), any(), anyDouble(), anyDouble(), any());
        } finally {
            HologramGroup.clear();
        }
    }

    @Test
    void sneakingShowsOnePrivateLabelAndReleasingDismissesIt() {
        refresh();
        refresh();
        verify(sender).spawnText(same(player), eq(61), any(), eq(position.clone().add(0, .45, -.3)),
                eq(Component.empty().append(Component.text("Compass"))), anyInt(), anyFloat(), anyFloat(),
                eq(Display.Billboard.CENTER));
        verify(item).computeTooltipLines(any(), same(player));
        when(player.isSneaking()).thenReturn(false);
        refresh();
        verify(sender).destroy(player, 61);
        verify(world, times(2)).rayTraceEntities(any(), any(), anyDouble(), anyDouble(), any());
    }

    @ParameterizedTest
    @EnumSource(value = BlockFace.class, names = {"UP", "DOWN"})
    void offsetsGlowFrameLabelsAwayFromTheirSupportingSurface(BlockFace face) {
        setFrame(mock(GlowItemFrame.class), face);
        refresh();
        verify(sender).spawnText(same(player), eq(61), any(), eq(position.clone().add(0, .3 * face.getModY(), 0)),
                any(), anyInt(), anyFloat(), anyFloat(), any());
    }

    @Test
    void neverReadsContentsAcrossWallsOrFromUntrackedOrHiddenFrames() {
        when(frame.isVisible()).thenReturn(false, true);
        when(frame.isTrackedBy(player)).thenReturn(false, true);
        when(player.canSee(frame)).thenReturn(false, true);
        refresh();
        refresh();
        refresh();
        when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(2.5, 64.5, 3)));
        refresh();
        verify(frame, never()).getItem();
        verifyNoInteractions(sender);
    }

    @Test
    void hiddenPlacedModelsDoNotBlockVisibleFramesOrRevealTheirContents() {
        PlacedItems placed = mock(PlacedItems.class);
        HoverLabels combined = new HoverLabels(mock(LumiViewPlugin.class), placed, sender);
        Interaction hitbox = mock(Interaction.class);
        when(placed.isHitbox(hitbox)).thenReturn(true);
        when(hitbox.isTrackedBy(player)).thenReturn(false, true);
        when(player.canSee(hitbox)).thenReturn(false, true);
        doAnswer(call -> {
            Predicate<Entity> filter = call.getArgument(4);
            if (filter.test(hitbox)) return new RayTraceResult(new Vector(2.5, 64.5, 3), hitbox);
            return filter.test(frame) ? new RayTraceResult(position.toVector(), frame) : null;
        }).when(world).rayTraceEntities(any(), any(), eq(HoverLabels.RANGE), eq(0.0), any());
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(player));
            combined.refresh();
            combined.refresh();
            verify(placed, never()).hoverTarget(hitbox);
            verify(frame, times(2)).getItem();
            verify(sender).spawnText(same(player), eq(61), any(), any(), any(), anyInt(), anyFloat(), anyFloat(), any());
            combined.refresh();
            verify(placed).hoverTarget(hitbox);
            verify(sender).destroy(player, 61);
        }
    }

    @Test
    void anUnchangedNamedItemReadsMetadataOnlyForTheFirstFrame() {
        when(item.hasItemMeta()).thenReturn(true);
        when(item.getItemMeta()).thenReturn(mock(ItemMeta.class));
        for (int i = 0; i < 10; i++) refresh();
        verify(item).getItemMeta();
        verify(item).computeTooltipLines(any(), same(player));
    }

    @Test
    void suppressesEmptyAndHiddenItems() {
        when(item.isEmpty()).thenReturn(true, false);
        ItemMeta meta = mock(ItemMeta.class);
        when(item.hasItemMeta()).thenReturn(true);
        when(item.getItemMeta()).thenReturn(meta);
        when(meta.isHideTooltip()).thenReturn(true);
        refresh();
        refresh();
        verifyNoInteractions(sender);
    }
}
