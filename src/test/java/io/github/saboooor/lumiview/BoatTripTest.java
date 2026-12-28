package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Boat;
import org.bukkit.entity.ChestBoat;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BoatTripTest extends ItemComponentFixture {
    private final Player viewer = mock(Player.class);

    private String read(Material held, Entity target) {
        return PlainTextComponentSerializer.plainText().serialize(BoatTrip.reading(viewer, held, target));
    }

    @Test
    void standardBoatsAndRaftsExcludeLegacyAliases() {
        assertTrue(BoatTrip.tool(Material.OAK_CHEST_BOAT));
        assertTrue(BoatTrip.tool(Material.BAMBOO_RAFT));
        assertFalse(BoatTrip.tool(Material.valueOf("LEGACY_BOAT")));
        assertFalse(BoatTrip.tool(Material.CHEST_MINECART));
    }

    @Test
    void aMobsCurrentWidthMustBeStrictlyLessThanABoats() {
        var cow = mock(Cow.class);
        when(cow.getType()).thenReturn(EntityType.COW);
        when(cow.getWidth()).thenReturn(.45, Math.nextDown(1.375), 1.375, 1.4);
        assertEquals("Width fits · 2 seats · Load the mob first", read(Material.BAMBOO_RAFT, cow));
        assertEquals("Width fits · 1 seat · No room for a rower", read(Material.OAK_CHEST_BOAT, cow));
        assertEquals("Too wide for a boat", read(Material.POPLAR_BOAT, cow));
        assertEquals("Too wide for a boat", read(Material.BAMBOO_CHEST_RAFT, cow));
        components.when(() -> ItemComponents.excludedFromBoats(EntityType.COW)).thenReturn(true);
        assertEquals("Mob excluded from automatic boarding", read(Material.OAK_BOAT, cow));
        verify(cow, times(4)).getWidth();
        verify(cow, never()).getVehicle();
    }

    @ParameterizedTest
    @ValueSource(doubles = {0, -1, Double.NaN, Double.POSITIVE_INFINITY})
    void invalidWidthsNeverProduceAPositiveReading(double width) {
        var cow = mock(Cow.class);
        when(cow.getWidth()).thenReturn(width);
        assertNull(BoatTrip.reading(viewer, Material.OAK_BOAT, cow));
    }

    @Test
    void twoPlayersNeedMutualVisibilityAndABoatWithoutAChest() {
        var friend = mock(Player.class);
        when(friend.canSee(viewer)).thenReturn(true);
        when(viewer.isTrackedBy(friend)).thenReturn(false, true);
        assertNull(BoatTrip.reading(viewer, Material.BAMBOO_RAFT, friend));
        assertEquals("2 seats · Room for both of you", read(Material.BAMBOO_RAFT, friend));
        assertEquals("1 seat · Use a boat without a chest to ride together", read(Material.BAMBOO_CHEST_RAFT, friend));
        when(friend.getGameMode()).thenReturn(GameMode.SPECTATOR);
        assertNull(BoatTrip.reading(viewer, Material.OAK_BOAT, friend));
        verify(friend, never()).getInventory();
        verify(friend, never()).getPassengers();
    }

    @Test
    void showOnlyVisibleRidersAndNeverOpenTheStorage() {
        var chest = mock(ChestBoat.class);
        var boat = mock(Boat.class);
        var cow = mock(Cow.class);
        when(cow.isValid()).thenReturn(true);
        when(cow.isTrackedBy(viewer)).thenReturn(true);
        when(viewer.canSee(cow)).thenReturn(false, true);
        when(viewer.isChunkSent(anyLong())).thenReturn(true);
        when(viewer.isValid()).thenReturn(true);
        when(chest.getPassengers()).thenReturn(List.of(cow));
        when(boat.getPassengers()).thenReturn(List.of(cow, viewer));
        assertEquals("Visible riders 0/1 · Holding 2 seats", read(Material.BAMBOO_RAFT, chest));
        assertEquals("Visible riders 1/1 · Holding 2 seats", read(Material.CHERRY_BOAT, chest));
        assertEquals("Visible riders 2/2 · Holding 1 seat", read(Material.CHERRY_CHEST_BOAT, boat));
        when(cow.isInvisible()).thenReturn(true);
        assertEquals("Visible riders 1/2 · Holding 1 seat", read(Material.BAMBOO_CHEST_RAFT, boat));
        verify(chest, never()).getInventory();
        verify(boat, never()).addPassenger(any());
    }
}
