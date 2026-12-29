package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Note;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType.SlotType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ActivityLabelsTest {
    @Test
    void plainPageAndStyledItemCaptionsUseTheSameUnicodeBoundaries() {
        assertNull(ActivityLabels.captionText(null));
        assertNull(ActivityLabels.captionText("\u00A0§\u0000\u2028\uE001"));
        String start = "🌲".repeat(21);
        String end = "\t§\u2029\u202E 🏔🪵🌱";
        var named = Component.text(start).append(Component.text(end, NamedTextColor.BLUE));
        assertEquals(start + " 🏔🪵…", ActivityLabels.caption(named));
        assertEquals(ActivityLabels.caption(named), ActivityLabels.captionText(start + end));
    }

    @Test
    void formatsNoteBlockAndComposterLabels() {
        assertEquals(Component.text("♪ F# · 0/24 · Harp", NamedTextColor.LIGHT_PURPLE),
                ActivityLabels.noteText("PIANO", Note.sharp(0, Note.Tone.F)));
        assertEquals(Component.text("Compost 5/8", NamedTextColor.GOLD),
                ActivityLabels.composterText(5, 8));
        assertEquals(Component.text("Compost Ready ✓", NamedTextColor.GREEN),
                ActivityLabels.composterText(8, 8));
    }

    @Test
    void distinguishesAllTuningPositionsIncludingTheThreeFSharps() {
        var labels = new java.util.HashSet<Component>();
        for (int step = 0; step <= 24; step++) labels.add(ActivityLabels.noteText("PIANO", new Note(step)));
        assertEquals(25, labels.size());
        for (int step : List.of(0, 12, 24)) {
            assertTrue(labels.contains(Component.text("♪ F# · " + step + "/24 · Harp", NamedTextColor.LIGHT_PURPLE)));
        }
    }

    @ParameterizedTest
    @CsvSource({"TRUMPET,Trumpet", "TRUMPET_EXPOSED,Exposed Trumpet",
            "TRUMPET_WEATHERED,Weathered Trumpet", "TRUMPET_OXIDIZED,Oxidized Trumpet"})
    void identifiesCopperInstruments(String instrument, String name) {
        assertEquals(Component.text("♪ G · 1/24 · " + name, NamedTextColor.LIGHT_PURPLE),
                ActivityLabels.noteText(instrument, new Note(1)));
    }

    @Test
    void labelsHeadSoundsWithoutSuggestingTheyCanBeTuned() {
        assertEquals(Component.text("♪ Wither Skeleton Skull", NamedTextColor.LIGHT_PURPLE),
                ActivityLabels.noteText("WITHER_SKELETON", new Note(12)));
        assertEquals(Component.text("♪ Player Head", NamedTextColor.LIGHT_PURPLE),
                ActivityLabels.noteText("CUSTOM_HEAD", new Note(24)));
    }

    @Test
    void spawnsAndExpiresTransientHologramAfterDuration() {
        PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(70);
        ActivityLabels labels = new ActivityLabels(null, sender);

        World world = mock(World.class);
        Location key = new Location(world, 3, 64, 5);
        Location displayLoc = key.clone().add(.5, 1.25, .5);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        long chunkKey = Chunk.getChunkKey(0, 0);

        Player viewer = mock(Player.class);
        UUID viewerId = UUID.randomUUID();
        when(viewer.getUniqueId()).thenReturn(viewerId);
        when(viewer.isChunkSent(chunkKey)).thenReturn(true);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, 3.5, 65.5, 7.0));
        when(world.getPlayersSeeingChunk(0, 0)).thenReturn(List.of(viewer));

        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(viewerId)).thenReturn(viewer);

            labels.showText(key, displayLoc, Component.text("♪ C · Harp", NamedTextColor.LIGHT_PURPLE), 4);
            verify(sender).spawnText(same(viewer), eq(70), any(UUID.class), eq(displayLoc),
                    eq(Component.text("♪ C · Harp", NamedTextColor.LIGHT_PURPLE)),
                    eq(ActivityLabels.BACKGROUND_ARGB), eq(0f), eq(ActivityLabels.TEXT_SCALE),
                    eq(Display.Billboard.CENTER));

            labels.refresh(); // tick 2 < 4: still active
            verify(sender, never()).destroy(any(), anyInt());

            labels.refresh(); // tick 4 >= 4: expired
            verify(sender).destroy(same(viewer), eq(70));
        }
    }

    @ParameterizedTest
    @CsvSource({
            "NOTHING, true, 0",
            "DROP_ONE_SLOT, true, 0",
            "PICKUP_ALL, true, 1",
            "PICKUP_HALF, false, 0",
            "SWAP_WITH_CURSOR, false, 0",
            "PLACE_ALL, false, 0"
    })
    void onlyFullPickupsFromATopResultSlotAnimateImmediately(InventoryAction action, boolean inTop, int expected) {
        ActivityLabels labels = mock(ActivityLabels.class);
        doCallRealMethod().when(labels).onInventoryClick(any());
        InventoryClickEvent event = mock(InventoryClickEvent.class);
        InventoryView view = mock(InventoryView.class);
        Inventory top = mock(Inventory.class);
        Player player = mock(Player.class);
        World world = mock(World.class);
        Location base = new Location(world, 3, 64, 5);
        Location center = base.clone().add(.5, 1, .5);
        Location hand = new Location(world, 5, 65.1, 5);
        ItemStack current = mock(ItemStack.class);
        when(event.getView()).thenReturn(view);
        when(view.getTopInventory()).thenReturn(top);
        when(top.getLocation()).thenReturn(base);
        when(event.getWhoClicked()).thenReturn(player);
        when(player.getLocation()).thenReturn(new Location(world, 5, 64, 5));
        when(event.getClickedInventory()).thenReturn(inTop ? top : mock(Inventory.class));
        when(event.getAction()).thenReturn(action);
        when(event.getSlotType()).thenReturn(SlotType.RESULT);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(event.getCurrentItem()).thenReturn(current);

        labels.onInventoryClick(event);
        verify(labels, times(expected)).animateItem(player, base, center, hand, current, .26f, 6);
        verify(labels, times(expected)).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
        verify(event, never()).getCursor();
    }

    @Test
    void skipsRemoteAndCrossWorldInventoryAnimations() {
        var labels = spy(new ActivityLabels(null, mock(PacketHolograms.Sender.class)));
        var event = mock(InventoryClickEvent.class);
        var top = mock(Inventory.class);
        var view = mock(InventoryView.class);
        var player = mock(Player.class);
        var world = mock(World.class);
        var other = mock(World.class);
        var item = mock(ItemStack.class);
        var base = new Location(world, 5, 64, 5);
        when(event.getView()).thenReturn(view);
        when(view.getTopInventory()).thenReturn(top);
        when(event.getClickedInventory()).thenReturn(top);
        when(event.getWhoClicked()).thenReturn(player);
        when(top.getLocation()).thenReturn(base);
        when(event.getAction()).thenReturn(InventoryAction.PICKUP_ALL);
        when(event.getSlotType()).thenReturn(SlotType.RESULT);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(event.getCurrentItem()).thenReturn(item);
        when(player.getLocation()).thenReturn(new Location(other, 5, 64, 5),
                new Location(world, 80, 64, 5), new Location(world, 6, 64, 5));

        labels.onInventoryClick(event);
        labels.onInventoryClick(event);
        verify(labels, never()).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
        labels.onInventoryClick(event);
        verify(labels).animateItem(same(player), eq(base), eq(base.clone().add(.5, 1, .5)),
                eq(new Location(world, 6, 65.1, 5)), same(item), anyFloat(), anyInt());
    }

    @Test
    void inventoryAnimationsNeverPointAtAPlayerHiddenFromTheViewer() {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(73);
        var labels = new ActivityLabels(null, sender);
        var event = mock(InventoryClickEvent.class);
        var top = mock(Inventory.class);
        var menu = mock(InventoryView.class);
        var world = mock(World.class);
        var base = new Location(world, 5, 64, 5);
        var actor = mock(Player.class);
        var observer = mock(Player.class);
        var staff = mock(Player.class);
        for (Player viewer : List.of(actor, observer, staff)) {
            when(viewer.getUniqueId()).thenReturn(UUID.randomUUID());
            when(viewer.getEyeLocation()).thenReturn(base);
            when(viewer.isChunkSent(anyLong())).thenReturn(true);
        }
        when(staff.canSee(actor)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.getPlayersSeeingChunk(0, 0)).thenReturn(List.of(actor, observer, staff));
        when(actor.getLocation()).thenReturn(base.clone());
        when(event.getWhoClicked()).thenReturn(actor);
        when(event.getAction()).thenReturn(InventoryAction.PICKUP_ALL);
        when(event.getSlotType()).thenReturn(SlotType.RESULT);
        when(event.getClickedInventory()).thenReturn(top);
        when(event.getView()).thenReturn(menu);
        when(menu.getTopInventory()).thenReturn(top);
        when(top.getLocation()).thenReturn(base);
        ItemStack stack = mock(ItemStack.class);
        when(stack.clone()).thenReturn(stack);
        when(event.getCurrentItem()).thenReturn(stack);

        labels.onInventoryClick(event);
        for (Player recipient : List.of(actor, staff)) {
            verify(sender).animateItem(same(recipient), eq(73), any(), any(), any(), same(stack), anyFloat(), anyInt());
        }
        verify(sender, never()).animateItem(same(observer), anyInt(), any(), any(), any(), any(), anyFloat(), anyInt());
        clearInvocations(sender);
        when(actor.getLocation()).thenReturn(base.clone());
        HologramGroup.setPrivateInventory(actor, true);
        try {
            labels.onInventoryClick(event);
            verify(sender).animateItem(same(actor), eq(73), any(), any(), any(), same(stack), anyFloat(), anyInt());
            verify(sender, never()).animateItem(same(staff), anyInt(), any(), any(), any(), any(), anyFloat(), anyInt());
        } finally {
            HologramGroup.setPrivateInventory(actor, false);
        }
    }

    @Test
    void animatesItemInAndOutAndCleansUpAfterInterpolation() {
        PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(71);
        ActivityLabels labels = new ActivityLabels(null, sender);

        World world = mock(World.class);
        Location key = new Location(world, 3, 64, 5);
        Location from = key.clone().add(.5, 1.0, .5);
        Location to = new Location(world, 4.0, 65.1, 6.0);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        long chunkKey = Chunk.getChunkKey(0, 0);

        Player viewer = mock(Player.class);
        UUID viewerId = UUID.randomUUID();
        when(viewer.getUniqueId()).thenReturn(viewerId);
        when(viewer.isChunkSent(chunkKey)).thenReturn(true);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, 3.5, 65.5, 7.0));
        when(world.getPlayersSeeingChunk(0, 0)).thenReturn(List.of(viewer));

        ItemStack stack = mock(ItemStack.class);
        when(stack.clone()).thenReturn(stack);

        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(viewerId)).thenReturn(viewer);

            labels.animateItem(viewer, key, from, to, stack, ActivityLabels.ANIMATION_SCALE, 6);
            verify(sender).animateItem(same(viewer), eq(71), any(UUID.class), eq(from), eq(to),
                    same(stack), eq(ActivityLabels.ANIMATION_SCALE), eq(6));

            for (int i = 0; i < 3; i++) labels.refresh(); // ticks 2, 4, 6 < 8
            verify(sender, never()).destroy(any(), anyInt());

            labels.refresh(); // tick 8 >= 8: expired
            verify(sender).destroy(same(viewer), eq(71));
        }
    }

    @Test
    void unchangedAudiencesNeedNoServerLookupsAndHiddenViewersAreRemovedBeforeExpiry() {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(81, 82, 83, 84);
        var labels = new ActivityLabels(null, sender);
        var world = mock(World.class);
        var here = new Location(world, 1, 70, 1);
        var viewer = mock(Player.class);
        var actor = mock(Player.class);
        var stack = mock(ItemStack.class);
        when(stack.clone()).thenReturn(stack);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.getPlayersSeeingChunk(0, 0)).thenReturn(List.of(viewer, actor));
        when(viewer.canSee(actor)).thenReturn(true);
        try (var bukkit = mockStatic(Bukkit.class)) {
            for (var player : List.of(viewer, actor)) {
                var id = UUID.randomUUID();
                when(player.getUniqueId()).thenReturn(id);
                when(player.getEyeLocation()).thenReturn(here);
                when(player.isChunkSent(0L)).thenReturn(true);
                bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(player);
            }
            labels.animateItem(actor, here, here, here, stack, .2f, 20);
            labels.showText(here, here, Component.text("Note"), 14);
            labels.showInspection(viewer, here, Component.text("Delay"));
            labels.showPrivateText(viewer, here, Component.text("XP"), 20);
            labels.refresh();
            labels.refresh();
            bukkit.verify(() -> Bukkit.getPlayer(any(UUID.class)), never());
            HologramGroup.ANIMATIONS.setHidden(viewer, true);
            labels.refresh();
            verify(sender).destroy(viewer, 81);
            verify(sender, never()).destroy(viewer, 82);
            HologramGroup.ACTIVITY.setHidden(viewer, true);
            labels.refresh();
            verify(sender).destroy(viewer, 82);
            verify(sender).destroy(viewer, 83);
            verify(sender).destroy(viewer, 84);
            bukkit.clearInvocations();
            labels.refresh();
            bukkit.verify(() -> Bukkit.getPlayer(any(UUID.class)), never());
            labels.refresh();
            labels.refresh();
            verify(sender).destroy(actor, 82);
            labels.forgetViewer(actor.getUniqueId());
            labels.disable();
            verify(sender, never()).destroy(actor, 81);
            verify(sender).destroy(viewer, 81);
        } finally {
            HologramGroup.clear();
        }
    }

    @Test
    void optingOutOfMotionMidFlightKeepsStaticHintsAndOtherViewersIntact() {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(91, 92, 93, 94);
        var labels = new ActivityLabels(null, sender);
        var world = mock(World.class);
        var here = new Location(world, 3, 65, 5);
        var viewer = mock(Player.class);
        var actor = mock(Player.class);
        var stack = mock(ItemStack.class);
        when(stack.clone()).thenReturn(stack);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.getPlayersSeeingChunk(0, 0)).thenReturn(List.of(viewer, actor));
        when(viewer.canSee(actor)).thenReturn(true);
        try (var bukkit = mockStatic(Bukkit.class)) {
            for (var player : List.of(viewer, actor)) {
                var id = UUID.randomUUID();
                when(player.getUniqueId()).thenReturn(id);
                when(player.getEyeLocation()).thenReturn(here);
                when(player.isChunkSent(0L)).thenReturn(true);
                bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(player);
            }
            labels.animateItem(actor, here, here, here, stack, .2f, 6);
            labels.showInspection(viewer, here, Component.text("Delay"));
            HologramGroup.ANIMATIONS.setHidden(viewer, true);
            labels.clearAnimations(viewer);
            verify(sender).destroy(viewer, 91);
            labels.animateItem(actor, here, here, here, stack, .2f, 6);
            labels.showItem(here, here, stack, .2f, 12);
            verify(sender, never()).animateItem(same(viewer), eq(93), any(), any(), any(), any(), anyFloat(), anyInt());
            verify(sender).animateItem(same(actor), eq(93), any(), any(), any(), any(), anyFloat(), anyInt());
            verify(sender).spawnItem(same(viewer), eq(94), any(), any(), any(), anyFloat(), any());
            for (int i = 0; i < 4; i++) labels.refresh();
            verify(sender).destroy(actor, 91, 93);
            verify(sender).destroy(viewer, 91);
            verify(sender, never()).destroy(viewer, 92);
            verify(sender, never()).destroy(viewer, 94);
        } finally {
            HologramGroup.clear();
        }
    }

    @Test
    void expiresEachViewersOwnAnimationIdsInOnePacketWithoutShiftingLaterDeadlines() {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(101, 102, 103, 104, 105);
        var labels = new ActivityLabels(null, sender);
        var world = mock(World.class);
        var here = new Location(world, 3, 65, 5);
        var actor = mock(Player.class);
        var helper = mock(Player.class);
        var stack = mock(ItemStack.class);
        when(stack.clone()).thenReturn(stack);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(helper.canSee(actor)).thenReturn(true);
        try (var bukkit = mockStatic(Bukkit.class)) {
            for (var player : List.of(actor, helper)) {
                var id = UUID.randomUUID();
                when(player.getUniqueId()).thenReturn(id);
                when(player.getEyeLocation()).thenReturn(here);
                when(player.isChunkSent(0L)).thenReturn(true);
                bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(player);
            }
            when(world.getPlayersSeeingChunk(0, 0)).thenReturn(List.of(actor, helper));
            labels.animateItem(actor, here, here, here, stack, .2f, 6);
            labels.animateItem(actor, here, here, here, stack, .2f, 12);
            when(world.getPlayersSeeingChunk(0, 0)).thenReturn(List.of(helper));
            labels.animateItem(actor, here, here, here, stack, .2f, 6);
            when(world.getPlayersSeeingChunk(0, 0)).thenReturn(List.of(actor));
            labels.animateItem(actor, here, here, here, stack, .2f, 6);
            labels.animateItem(actor, here, here, here, stack, .2f, 12);
            for (int i = 0; i < 3; i++) labels.refresh();
            bukkit.verifyNoInteractions();
            labels.refresh();
            verify(sender).destroy(actor, 101, 104);
            verify(sender).destroy(helper, 101, 103);
            bukkit.verify(() -> Bukkit.getPlayer(any(UUID.class)), times(2));
            for (int i = 0; i < 3; i++) labels.refresh();
            verify(sender).destroy(actor, 102, 105);
            verify(sender).destroy(helper, 102);
            clearInvocations(sender);
            labels.disable();
            verifyNoInteractions(sender);
        }
    }

    @Test
    void skipsDisplayAllocationsUntilSomeoneCanSeeTheEffect() {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(80, 81);
        var labels = new ActivityLabels(null, sender);
        World world = mock(World.class);
        Location key = new Location(world, -1, 64, 1);
        when(world.isChunkLoaded(-1, 0)).thenReturn(true);
        Player first = mock(Player.class), second = mock(Player.class);
        when(first.getUniqueId()).thenReturn(UUID.randomUUID());
        when(second.getUniqueId()).thenReturn(UUID.randomUUID());
        when(first.getEyeLocation()).thenReturn(key);
        when(second.getEyeLocation()).thenReturn(key.clone().add(40, 0, 0));
        long chunk = Chunk.getChunkKey(-1, 0);
        when(second.isChunkSent(chunk)).thenReturn(true);
        when(world.getPlayersSeeingChunk(-1, 0)).thenReturn(List.of(first, second));
        ItemStack item = mock(ItemStack.class), copy = mock(ItemStack.class);
        when(item.clone()).thenReturn(copy);

        labels.showItem(key, key, item, .2f, 10);
        labels.showText(key, key, Component.text("Demo"), 10);
        labels.animateItem(first, key, key, key, item, .2f, 6);
        verify(item, never()).clone();
        verifyNoInteractions(sender);

        when(first.isChunkSent(chunk)).thenReturn(true);
        when(second.canSee(first)).thenReturn(true);
        when(second.getEyeLocation()).thenReturn(key);
        labels.showItem(key, key, item, .2f, 10);
        labels.animateItem(first, key, key, key, item, .2f, 6);
        verify(item, times(2)).clone();
        verify(sender, times(2)).nextEntityId();
        for (Player viewer : List.of(first, second)) {
            verify(sender).spawnItem(same(viewer), eq(80), any(), eq(key), same(copy), eq(.2f), any());
            verify(sender).animateItem(same(viewer), eq(81), any(), eq(key), eq(key), same(copy), eq(.2f), eq(6));
        }
        verify(world, never()).getPlayers();
    }

    @Test
    void expiresTransferCooldownsIndependentlyWithoutExtendingThemOnRepeatedMoves() {
        var sender = mock(PacketHolograms.Sender.class);
        ActivityLabels labels = spy(new ActivityLabels(null, sender));
        World world = mock(World.class);
        var event = mock(org.bukkit.event.inventory.InventoryMoveItemEvent.class);
        var destination = mock(org.bukkit.inventory.Inventory.class);
        ItemStack item = mock(ItemStack.class);
        when(event.getItem()).thenReturn(item);
        when(event.getSource()).thenReturn(mock(Inventory.class));
        when(event.getDestination()).thenReturn(destination);
        Location first = new Location(world, 1, 64, 1);
        Location second = new Location(world, 2, 64, 1);
        when(destination.getLocation()).thenReturn(first, second, first, first, second, second);

        labels.onMove(event);
        labels.refresh();
        labels.onMove(event);
        for (int i = 0; i < 3; i++) labels.refresh();
        labels.onMove(event); // tick 8, first still suppressed
        verify(labels, times(2)).showItem(any(), any(), same(item), anyFloat(), anyInt());
        labels.refresh();
        labels.onMove(event); // tick 10, first expires
        labels.onMove(event); // second still suppressed
        verify(labels, times(3)).showItem(any(), any(), same(item), anyFloat(), anyInt());
        labels.refresh();
        labels.onMove(event); // tick 12, second expires
        verify(labels, times(4)).showItem(any(), any(), same(item), anyFloat(), anyInt());
    }
}
