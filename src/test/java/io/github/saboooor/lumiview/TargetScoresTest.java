package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.event.block.TargetHitEvent;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

class TargetScoresTest {
    private final TargetScores scores = new TargetScores();
    private final World world = mock(World.class);
    private final Player shooter = mock(Player.class);
    private final Arrow arrow = mock(Arrow.class);
    private final TargetHitEvent hit = mock(TargetHitEvent.class);
    private final Block target = mock(Block.class);

    @BeforeEach
    void setup() {
        when(shooter.getUniqueId()).thenReturn(UUID.randomUUID());
        when(shooter.getWorld()).thenReturn(world);
        when(shooter.isOnline()).thenReturn(true);
        when(shooter.isChunkSent(Chunk.getChunkKey(-1, 2))).thenReturn(true);
        when(arrow.getShooter()).thenReturn(shooter);
        when(target.getLocation()).thenReturn(new Location(world, -1, 64, 32));
        when(hit.getHitBlock()).thenReturn(target);
        when(hit.getEntity()).thenReturn(arrow);
        when(hit.getSignalStrength()).thenReturn(15);
    }

    private String read() {
        scores.onHit(hit);
        var line = ArgumentCaptor.forClass(Component.class);
        verify(shooter).sendActionBar(line.capture());
        verify(hit, never()).setCancelled(anyBoolean());
        verify(hit, never()).setSignalStrength(anyInt());
        return PlainTextComponentSerializer.plainText().serialize(line.getValue());
    }

    @Test
    void observesOnlyAcceptedHits() throws ReflectiveOperationException {
        var listener = TargetScores.class.getDeclaredMethod("onHit", TargetHitEvent.class).getAnnotation(EventHandler.class);
        assertTrue(listener.ignoreCancelled());
        assertEquals(EventPriority.MONITOR, listener.priority());
    }

    @Test
    void bullseyeRangeUsesTheLaunchPointAndTheCenterOfTheTarget() {
        var origin = new Location(world, -3.5, 60.5, 20.5);
        when(arrow.getOrigin()).thenReturn(origin);
        assertEquals("Bullseye · 15/15 · 13.0 blocks", read());
        assertEquals(new Location(world, -3.5, 60.5, 20.5), origin);
        verify(shooter, never()).getLocation();
        verify(target, never()).getBlockPower();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 8, 14})
    void showTheEventScoreEvenWithoutAnOrigin(int strength) {
        when(hit.getSignalStrength()).thenReturn(strength);
        assertEquals("Target · " + strength + "/15", read());
    }

    @Test
    void skipTheRangeWhenTheProjectileChangedWorlds() {
        var other = mock(World.class);
        when(arrow.getOrigin()).thenReturn(new Location(other, 0, 60, 0));
        assertEquals("Bullseye · 15/15", read());
        java.lang.ref.Reference.reachabilityFence(other);
    }

    @Test
    void skipNonFiniteLaunchPositions() {
        when(arrow.getOrigin()).thenReturn(new Location(world, 0, 60, Double.NaN));
        assertEquals("Bullseye · 15/15", read());
    }

    @Test
    void skipNonPlayerHitsAndUnavailableTargets() {
        when(arrow.getShooter()).thenReturn(null, mock(org.bukkit.entity.Skeleton.class), shooter);
        scores.onHit(hit);
        scores.onHit(hit);
        when(hit.getHitBlock()).thenReturn(null, target);
        scores.onHit(hit);
        when(shooter.isOnline()).thenReturn(false, true);
        scores.onHit(hit);
        when(shooter.isDead()).thenReturn(true, false);
        scores.onHit(hit);
        when(shooter.getWorld()).thenReturn(mock(World.class), world);
        scores.onHit(hit);
        when(shooter.isChunkSent(Chunk.getChunkKey(-1, 2))).thenReturn(false);
        scores.onHit(hit);
        verify(arrow, never()).getOrigin();
        verify(shooter, never()).sendActionBar(any(Component.class));
    }

    @Test
    void bothDisplayPreferencesApplyBeforeReadingTheShot() {
        for (var group : new HologramGroup[] {HologramGroup.GLOBAL, HologramGroup.ACTIVITY}) {
            group.setHidden(shooter, true);
            try {
                scores.onHit(hit);
            } finally {
                group.setHidden(shooter, false);
            }
        }
        verify(arrow, never()).getOrigin();
        verify(shooter, never()).sendActionBar(any(Component.class));
    }
}
