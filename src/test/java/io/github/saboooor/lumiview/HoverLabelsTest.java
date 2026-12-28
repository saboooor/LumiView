package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.datacomponent.item.WrittenBookContent;
import io.papermc.paper.inventory.tooltip.TooltipContext;
import io.papermc.paper.text.Filtered;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Shelf;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class HoverLabelsTest extends ItemComponentFixture {
    @Test
    void mapsLeftCenterAndRightSlotsForEveryFacing() {
        double[] coordinates = {.1, .5, .9};
        for (int slot = 0; slot < 3; slot++) {
            double coordinate = coordinates[slot];
            assertEquals(slot, HoverLabels.shelfSlot(BlockFace.SOUTH, new Vector(coordinate, .5, 1)));
            assertEquals(slot, HoverLabels.shelfSlot(BlockFace.NORTH, new Vector(1 - coordinate, .5, 0)));
            assertEquals(slot, HoverLabels.shelfSlot(BlockFace.EAST, new Vector(1, .5, 1 - coordinate)));
            assertEquals(slot, HoverLabels.shelfSlot(BlockFace.WEST, new Vector(0, .5, coordinate)));
        }
        assertEquals(2, HoverLabels.shelfSlot(BlockFace.SOUTH, new Vector(1, .5, 1)));
    }

    @Test
    void excludesTopBottomAndInvalidFaces() {
        assertEquals(-1, HoverLabels.shelfSlot(BlockFace.NORTH, new Vector(.5, .05, 0)));
        assertEquals(-1, HoverLabels.shelfSlot(BlockFace.NORTH, new Vector(.5, .95, 0)));
        assertEquals(-1, HoverLabels.shelfSlot(BlockFace.UP, new Vector(.5, .5, 0)));
    }

    @Test
    void preservesOrdinaryCollisionsAndDoesNotRescanTheRay() {
        var labels = new HoverLabels(mock(LumiViewPlugin.class), mock(PlacedItems.class));
        Player viewer = mock(Player.class);
        World world = mock(World.class);
        Location eye = new Location(world, -.5, 64.5, -2.55);
        when(viewer.getEyeLocation()).thenReturn(eye);
        when(viewer.isChunkSent(anyLong())).thenReturn(true);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        Block block = mock(Block.class);
        when(block.getType()).thenReturn(Material.WATER, Material.SHORT_GRASS, Material.LIGHT, Material.STONE);
        when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false), any())).thenAnswer(call -> {
            Predicate<Block> collisions = call.getArgument(5);
            for (int i = 0; i < 4; i++) assertTrue(collisions.test(block));
            return new RayTraceResult(new Vector(-.5, 64.5, 0), block, BlockFace.NORTH);
        });
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(viewer));
            labels.refresh();
        }
        verify(world, never()).getBlockAt(any(Location.class));
        verify(block, never()).getState(false);
        verify(block, never()).getState();
    }

    @Test
    void slotBoundariesRoundInTheSamePrecisionAsVanillaClicks() {
        assertEquals(1, HoverLabels.shelfSlot(BlockFace.SOUTH, new Vector(Math.nextDown(1.0 / 3), .5, 1)));
        assertEquals(2, HoverLabels.shelfSlot(BlockFace.WEST, new Vector(0, .5, Math.nextDown(2.0 / 3))));
        assertEquals(1, HoverLabels.shelfSlot(BlockFace.NORTH, new Vector(Math.nextUp(2.0 / 3), .5, 0)));
        assertEquals(1, HoverLabels.shelfSlot(BlockFace.EAST, new Vector(1, .5, Math.nextUp(2.0 / 3))));
        assertEquals(0, HoverLabels.shelfSlot(BlockFace.SOUTH, new Vector(1.0 / 3 - .000001, .5, 1)));
        assertEquals(1, HoverLabels.shelfSlot(BlockFace.WEST, new Vector(0, .5, 2.0 / 3 - .000001)));
    }

    @Test
    void readsShelfStockOnlyWhileTheViewerHasTheShelfChunk() {
        var plugin = mock(LumiViewPlugin.class);
        var sender = mock(PacketHolograms.Sender.class);
        var labels = new HoverLabels(plugin, null, sender);
        Player viewer = mock(Player.class);
        World world = mock(World.class);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, -.5, 64.5, -2));
        when(viewer.isChunkSent(Chunk.getChunkKey(-1, -1))).thenReturn(true);
        when(viewer.getUniqueId()).thenReturn(UUID.randomUUID());
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        var block = mock(Block.class);
        when(block.getType()).thenReturn(Material.POPLAR_SHELF);
        when(block.getLocation()).thenReturn(new Location(world, -1, 64, 0));
        var shelf = mock(Shelf.class);
        var data = mock(org.bukkit.block.data.type.Shelf.class);
        when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false), any())).thenAnswer(call -> {
            if (call.<Double>getArgument(2) > 2) {
                Predicate<Block> collisions = call.getArgument(5);
                assertTrue(collisions.test(block));
            }
            return null; // The ray passed through the open front without hitting the shelf's backing.
        });
        when(block.getState(false)).thenReturn(shelf);
        when(block.getBoundingBox()).thenReturn(new BoundingBox(-1, 64, 0, 0, 65, 1));
        when(shelf.getBlockData()).thenReturn(data);
        when(data.getFacing()).thenReturn(BlockFace.NORTH);
        var stack = mock(ItemStack.class);
        when(stack.clone()).thenReturn(stack);
        when(stack.computeTooltipLines(any(), same(viewer))).thenReturn(List.of(Component.text("Apple")));
        when(plugin.shelfStock(viewer, shelf, 1)).thenReturn(new PreviewItems.Stock(stack, 10));
        when(sender.nextEntityId()).thenReturn(55);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(viewer));
            labels.refresh();
            verifyNoInteractions(sender);
            when(viewer.isChunkSent(Chunk.getChunkKey(-1, 0))).thenReturn(true);
            labels.refresh();
            verify(sender).spawnText(same(viewer), eq(55), any(), any(), any(), anyInt(), anyFloat(), anyFloat(), any());
            when(viewer.isChunkSent(Chunk.getChunkKey(-1, 0))).thenReturn(false);
            labels.refresh();
            verify(sender).destroy(viewer, 55);
            verify(plugin).shelfStock(viewer, shelf, 1);
            verify(block).getState(false);
        }
    }

    @Test
    void blocksLabelsBehindWallsButToleratesSurfaceRounding() {
        assertTrue(HoverLabels.visible(2, 3));
        assertTrue(HoverLabels.visible(2.01, 2));
        assertFalse(HoverLabels.visible(3, 2));
    }

    @Test
    void preservesTooltipFormattingAndLimitsLongTooltips() {
        ItemStack item = mock(ItemStack.class);
        Player player = mock(Player.class);
        when(item.computeTooltipLines(any(), same(player))).thenReturn(List.of(
                Component.text("Named potion"), Component.text("Speed II")));
        assertEquals(Component.empty().append(Component.text("Named potion")).append(Component.newline())
                .append(Component.text("Speed II")), HoverLabels.text(item, player));
        when(item.computeTooltipLines(any(), same(player))).thenReturn(
                java.util.stream.IntStream.range(0, 20).<Component>mapToObj(i -> Component.text("Line " + i)).toList());
        Component expected = Component.empty();
        for (int i = 0; i < 6; i++) {
            if (i > 0) expected = expected.append(Component.newline());
            expected = expected.append(Component.text("Line " + i));
        }
        assertEquals(expected.append(Component.newline()).append(Component.text("…")), HoverLabels.text(item, player));
    }

    @Test
    void aFilteredCoverReplacesOnlyTheTitleLineAndNeverFallsBackToTheRawName() {
        var book = mock(ItemStack.class);
        var signed = mock(WrittenBookContent.class);
        var reader = mock(Player.class);
        components.when(() -> ItemComponents.writtenBook(book)).thenReturn(signed);
        var author = Component.text("by Scout");
        var generation = Component.text("Original");
        when(book.computeTooltipLines(any(), same(reader))).thenReturn(List.of(Component.text("Raw"), author, generation))
                .thenReturn(List.of());
        when(signed.title()).thenReturn(Filtered.of("Raw", "Public")).thenReturn(Filtered.of("Raw", ""));
        assertEquals(Component.empty().append(Component.text("Public")).appendNewline().append(author)
                .appendNewline().append(generation), HoverLabels.text(book, reader));
        assertEquals(Component.translatable("item.minecraft.written_book"), HoverLabels.text(book, reader));
        verify(book, never()).effectiveName();
        verify(book, never()).getItemMeta();
        verify(signed, never()).pages();
    }

    @Test
    void addsOnlyTheLocalizedDurabilityReadingToDamagedGear() {
        var item = mock(ItemStack.class);
        var player = mock(Player.class);
        components.when(() -> ItemComponents.showsWear(item)).thenReturn(true);
        Component name = Component.text("Ridge");
        Component durability = Component.translatable("item.durability", Component.text("551"), Component.text("800"));
        when(item.computeTooltipLines(any(), same(player))).thenAnswer(call ->
                call.<TooltipContext>getArgument(0).isAdvanced()
                        ? List.of(name, durability, Component.text("minecraft:iron_pickaxe"), Component.translatable("item.components"))
                        : List.of(name));
        var target = new HoverLabels.Target(null, item, 2, 0, 3);
        assertEquals(Component.empty().append(name).append(Component.newline()).append(durability)
                .append(Component.newline()).append(Component.text("3 stored", net.kyori.adventure.text.format.NamedTextColor.GRAY)),
                HoverLabels.text(target, player));
        verify(item, never()).getItemMeta();
    }

    @Test
    void respectsSuppressedDamageAndAvoidsAdvancedTooltipsForUnwornOrUnbreakableGear() {
        var item = mock(ItemStack.class);
        var player = mock(Player.class);
        components.when(() -> ItemComponents.showsWear(item)).thenReturn(false, false, true);
        Component name = Component.text("Ridge");
        when(item.computeTooltipLines(any(), same(player))).thenAnswer(call ->
                call.<TooltipContext>getArgument(0).isAdvanced() ? List.of(name, Component.text("debug")) : List.of(name));
        var target = new HoverLabels.Target(null, item, 2);
        for (int i = 0; i < 3; i++) assertEquals(Component.empty().append(name), HoverLabels.text(target, player));
        verify(item, times(3)).computeTooltipLines(argThat(context -> !context.isAdvanced()), same(player));
        verify(item).computeTooltipLines(argThat(TooltipContext::isAdvanced), same(player));
    }

    @Test
    void hidesExplicitlySuppressedTooltipsEvenWhenReplacingAVisiblePile() {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(40, 41);
        var labels = new HoverLabels(mock(LumiViewPlugin.class), null, sender);
        var player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        var world = mock(World.class);
        var anchor = new Location(world, 3, 64, 7);
        var hidden = mock(ItemStack.class);
        components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
        when(hidden.effectiveName()).thenReturn(Component.text("Secret"));
        var pile = new HoverLabels.Target(anchor.clone().add(1, .5, 0), hidden, 2, 3);

        labels.update(player, pile);
        verifyNoInteractions(sender);

        var visible = mock(ItemStack.class);
        when(visible.clone()).thenReturn(visible);
        when(visible.isSimilar(visible)).thenReturn(true);
        when(visible.effectiveName()).thenReturn(Component.text("Apple"));
        var apple = new HoverLabels.Target(anchor, visible, 2);
        labels.update(player, apple);
        labels.update(player, pile);
        verify(sender).destroy(player, 40);
        verify(sender, never()).teleport(any(), anyInt(), any());
        verify(hidden, never()).computeTooltipLines(any(), any());
        verify(hidden, never()).effectiveName();
        verify(sender, never()).updateText(any(), anyInt(), any());
        labels.update(player, apple);
        verify(sender).spawnText(same(player), eq(41), any(), eq(anchor), eq(Component.text("Apple")),
                anyInt(), anyFloat(), anyFloat(), any());
    }

    @Test
    void bookHoverShowsTopTooltipAndPileCount() {
        ItemStack item = mock(ItemStack.class);
        Player player = mock(Player.class);
        when(item.computeTooltipLines(any(), same(player))).thenReturn(List.of(Component.text("My journal")));
        Component expected = Component.empty().append(Component.text("My journal"))
                .append(Component.newline()).append(Component.text("3 books · top book",
                        net.kyori.adventure.text.format.NamedTextColor.GRAY));
        assertEquals(expected, HoverLabels.text(new HoverLabels.Target(null, item, 2, 3), player));
    }

    @Test
    void spawnsUpdatesAndDestroysClientSideHologramOnlyForViewer() {
        LumiViewPlugin plugin = mock(LumiViewPlugin.class);
        PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(42);
        HoverLabels labels = new HoverLabels(plugin, mock(PlacedItems.class), sender);
        UUID playerId = UUID.randomUUID();
        Player player = mock(Player.class), other = mock(Player.class);
        when(player.getUniqueId()).thenReturn(playerId);
        World world = mock(World.class);
        Location location = new Location(world, .5, 70.8, .5);
        Location movedLocation = new Location(world, 1.5, 70.8, .5);
        ItemStack item = mock(ItemStack.class), snapshot = mock(ItemStack.class);
        when(item.clone()).thenReturn(snapshot);
        when(item.computeTooltipLines(any(), same(player))).thenReturn(List.of(Component.text("Potion")));
        when(snapshot.isSimilar(item)).thenReturn(true);

        var target = new HoverLabels.Target(location, item, 2);
        labels.update(player, target);
        verify(sender).spawnText(same(player), eq(42), any(UUID.class), eq(location),
                eq(Component.empty().append(Component.text("Potion"))), eq(HoverLabels.BACKGROUND_ARGB),
                eq(0f), eq(.4f), eq(Display.Billboard.CENTER));
        verify(sender, never()).spawnText(same(other), anyInt(), any(), any(), any(), anyInt(), anyFloat(), anyFloat(), any());
        verifyNoInteractions(world);

        labels.update(player, target);
        verify(sender, times(1)).spawnText(any(), anyInt(), any(), any(), any(), anyInt(), anyFloat(), anyFloat(), any());
        verify(sender, never()).teleport(any(), anyInt(), any());

        labels.update(player, new HoverLabels.Target(movedLocation, item, 2));
        verify(sender).teleport(same(player), eq(42), eq(movedLocation));

        labels.update(player, null);
        verify(sender).destroy(same(player), eq(42));

        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(playerId)).thenReturn(player);
            labels.disable();
        }
        verify(sender, times(1)).destroy(same(player), eq(42));
    }

    @Test
    void updatesStoredCountWithoutRespawningTheTooltip() {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(12);
        var labels = new HoverLabels(mock(LumiViewPlugin.class), null, sender);
        Player viewer = mock(Player.class);
        when(viewer.getUniqueId()).thenReturn(UUID.randomUUID());
        World world = mock(World.class);
        Location anchor = new Location(world, 5, 65, 7);
        ItemStack item = mock(ItemStack.class);
        when(item.clone()).thenReturn(item);
        when(item.isSimilar(item)).thenReturn(true);
        when(item.computeTooltipLines(any(), same(viewer))).thenReturn(List.of(Component.text("Apple")));

        labels.update(viewer, new HoverLabels.Target(anchor, item, 2, 0, 64));
        var changed = new HoverLabels.Target(anchor, item, 2, 0, 90);
        labels.update(viewer, changed);
        labels.update(viewer, changed);
        verify(sender).nextEntityId();
        verify(sender).updateText(viewer, 12, Component.empty().append(Component.text("Apple"))
                .append(Component.newline()).append(Component.text("90 stored",
                        net.kyori.adventure.text.format.NamedTextColor.GRAY)));
        verify(sender, times(1)).updateText(any(), anyInt(), any());
        verify(sender, never()).teleport(any(), anyInt(), any());
    }
}
