package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

class TimeTrialTest extends ItemComponentFixture {
    private final PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
    private final ActivityLabels labels = new ActivityLabels(null, sender);
    private final World world = mock(World.class);
    private final Location first = new Location(world, -5, 64, 4);
    private final Location last = new Location(world, 20, 64, 4);
    private final Location feet = first.clone().add(.5, 1, .5);
    private final Player player = mock(Player.class);
    private final UUID id = UUID.randomUUID();
    private final PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();
    private MockedStatic<Bukkit> bukkit;

    @BeforeEach
    void setup() {
        bukkit = mockStatic(Bukkit.class);
        var worldId = UUID.randomUUID();
        when(world.getUID()).thenReturn(worldId);
        bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
        bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(player);
        when(player.getUniqueId()).thenReturn(id);
        when(player.getWorld()).thenReturn(world);
        when(player.getLocation()).thenAnswer(c -> feet.clone());
        when(player.isChunkSent(anyLong())).thenReturn(true);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        var empty = mock(ItemStack.class);
        when(inventory.getItemInOffHand()).thenReturn(empty);
        when(empty.isEmpty()).thenReturn(true);
        when(empty.getType()).thenReturn(Material.AIR);
        when(sender.nextEntityId()).thenReturn(31, 32, 33, 34);
    }

    @AfterEach
    void reset() {
        bukkit.close();
        HologramGroup.clear();
    }

    private void mark() {
        labels.measure(player, first, first);
        labels.measure(player, last, last);
    }

    private void advance(int ticks) {
        for (int i = 0; i < ticks; i += 2) labels.refresh();
    }

    private String start() {
        return plain.serialize(labels.timeMeasurement(player, "lv", false));
    }

    @Test
    void startsOnGoAndTimesAFastFinishBetweenSamplesOnlyOnce() {
        mark();
        var text = labels.timeMeasurement(player, "lv", false);
        assertEquals(ClickEvent.runCommand("/lv measure time stop"), text.children().getLast().clickEvent());
        assertTrue(start().contains("already active"));
        advance(60);
        verify(player).sendActionBar(Component.text("Ready · 3", NamedTextColor.GOLD));
        verify(player).sendActionBar(Component.text("Ready · 2", NamedTextColor.GOLD));
        verify(player).sendActionBar(Component.text("Ready · 1", NamedTextColor.GOLD));
        verify(player).sendActionBar(Component.text("Go!", NamedTextColor.GREEN));
        feet.setX(18.8);
        advance(42);
        verify(player, never()).sendMessage(any(Component.class));
        feet.setX(22.2);
        advance(20);
        var result = ArgumentCaptor.forClass(Component.class);
        verify(player).sendMessage(result.capture());
        assertEquals("Finish · 2.2s [Again]", plain.serialize(result.getValue()));
        assertEquals(ClickEvent.runCommand("/lv measure time"), result.getValue().children().getLast().clickEvent());
        assertNotNull(labels.lastSize(player));
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
        verify(world, never()).getChunkAt(anyInt(), anyInt());
    }

    @Test
    void aFalseStartLeavesTheCourseAndItsDeadlineAlone() {
        mark();
        assertTrue(start().contains("Stay in aqua"));
        advance(58);
        feet.add(2, 0, 0);
        advance(6);
        var result = ArgumentCaptor.forClass(Component.class);
        verify(player).sendMessage(result.capture());
        assertEquals("Early start. [Retry]", plain.serialize(result.getValue()));
        assertTrue(start().contains("first mark at -5, 64, 4"));
        feet.subtract(2, 0, 0);
        assertTrue(start().contains("Stay in aqua"));
        assertEquals("Time trial cancelled.", plain.serialize(labels.timeMeasurement(player, "lv", true)));
        advance(1074);
        assertTrue(start().contains("Re-mark"));
        advance(62);
        assertNull(labels.lastSize(player));
    }

    @Test
    void requiresHorizontalSeparationAndAnActiveVisiblePlayer() {
        assertTrue(start().contains("Mark a start"));
        last.setX(-1);
        last.setY(114);
        mark();
        assertTrue(start().contains("5 blocks apart"));
        last.setZ(7);
        mark();
        when(player.getGameMode()).thenReturn(GameMode.SPECTATOR, GameMode.SURVIVAL);
        assertTrue(start().contains("spectator"));
        HologramGroup.ACTIVITY.setHidden(player, true);
        assertTrue(start().contains("Show holograms"));
        HologramGroup.ACTIVITY.setHidden(player, false);
        assertTrue(start().contains("Stay in aqua"));
    }

    @Test
    void fastCrossingsRespectBothSidesOfEachAxisAndIgnoreCornerTouches() {
        var box = new BoundingBox(0, 0, 0, 3, 3, 3);
        assertTrue(TimeTrial.crosses(box, new Vector(1, 1, -3), new Vector(1, 1, 6)));
        assertTrue(TimeTrial.crosses(box, new Vector(6, 1, 1), new Vector(-3, 1, 1)));
        assertTrue(TimeTrial.crosses(box, new Vector(1, 6, 1), new Vector(1, -3, 1)));
        assertTrue(TimeTrial.crosses(box, new Vector(-2, -2, -2), new Vector(5, 5, 5)));
        assertTrue(TimeTrial.crosses(box, new Vector(0, -2, 0), new Vector(0, 5, 0)));
        assertFalse(TimeTrial.crosses(box, new Vector(3, -2, 0), new Vector(3, 5, 0)));
        assertFalse(TimeTrial.crosses(box, new Vector(-1, 1, 1), new Vector(1, 1, -1)));
        assertFalse(TimeTrial.crosses(box, new Vector(-4, 1, 1), new Vector(1, 6, 1)));
        assertFalse(TimeTrial.crosses(box, new Vector(-1, 1, 1), new Vector(-1, 1, 1)));
    }

    @Test
    void runningAlongTheWestEdgeCannotFinishBeforeReachingTheSquare() {
        last.setX(-4);
        last.setZ(24);
        feet.setX(-5);
        mark();
        start();
        advance(60);
        feet.add(0, 0, 1);
        advance(2);
        verify(player, never()).sendMessage(any(Component.class));
        feet.setZ(27);
        advance(2);
        verify(player).sendActionBar(Component.text("Finish · 0.2s", NamedTextColor.GREEN));
    }

    @Test
    void staysOnTheMarkedFloorAndHidesUnsentFinishDots() {
        mark();
        when(player.isChunkSent(Chunk.getChunkKey(last))).thenReturn(false);
        feet.setY(66.6);
        assertTrue(start().contains("Stay in aqua"));
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(12)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1),
                eq(0d), eq(0d), eq(0d), eq(0d), any(Particle.DustOptions.class));
        assertTrue(points.getAllValues().stream().allMatch(point -> point.getX() < 0));
        advance(60);
        feet.setY(70);
        feet.setX(20.5);
        advance(10);
        verify(player, never()).sendMessage(any(Component.class));
        when(player.isChunkSent(Chunk.getChunkKey(last))).thenReturn(true);
        feet.setY(66.6);
        advance(2);
        verify(player).sendActionBar(Component.text("Finish · 0.6s", NamedTextColor.GREEN));
    }

    @ParameterizedTest
    @ValueSource(strings = {"teleport", "clear", "replace", "forget", "death", "world", "spectator", "hide", "offline", "disable"})
    void cancellationDoesNotRecordAFinish(String reason) {
        mark();
        start();
        advance(60);
        switch (reason) {
            case "teleport" -> {
                var event = mock(PlayerTeleportEvent.class);
                when(event.getPlayer()).thenReturn(player);
                labels.onTrialTeleport(event);
                verify(player).sendActionBar(Component.text("Time trial cancelled · Teleport", NamedTextColor.GRAY));
            }
            case "clear" -> labels.clearMeasurement(player);
            case "replace" -> mark();
            case "forget" -> labels.forgetViewer(id);
            case "death" -> when(player.isDead()).thenReturn(true);
            case "world" -> when(player.getWorld()).thenReturn(mock(World.class));
            case "spectator" -> when(player.getGameMode()).thenReturn(GameMode.SPECTATOR);
            case "hide" -> HologramGroup.ACTIVITY.setHidden(player, true);
            case "offline" -> bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(null);
            case "disable" -> labels.disable();
            default -> fail(reason);
        }
        feet.setX(20.5);
        advance(4);
        verify(player, never()).sendMessage(any(Component.class));
        assertEquals("No active time trial.", plain.serialize(labels.timeMeasurement(player, "lv", true)));
    }

    @Test
    void runsEndWithTheOriginalMeasurementAndNeverReadAnIdlePlayersLocation() {
        mark();
        advance(1100);
        verify(player, never()).getLocation();
        start();
        advance(100);
        verify(player).sendActionBar(Component.text("Time trial ended · Measurement expired", NamedTextColor.GRAY));
        clearInvocations(player);
        advance(100);
        verify(player, never()).getLocation();
    }
}
