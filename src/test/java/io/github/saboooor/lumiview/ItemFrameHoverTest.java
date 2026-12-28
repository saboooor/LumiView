package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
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
