package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.datacomponent.item.LodestoneTracker;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Bed;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.MockedStatic;

class CompassReadingTest extends ItemComponentFixture {
    private final World world = mock(World.class);
    private final Block surface = mock(Block.class);
    private final Player player = mock(Player.class);
    private final ItemStack held = mock(ItemStack.class);
    private final ItemStack offhand = mock(ItemStack.class);
    private final ActivityLabels labels = mock(ActivityLabels.class);
    private final SpyglassPins pins = mock(SpyglassPins.class);
    private final SneakInspections compass = new SneakInspections(List.of(new CompassReading(labels, pins)));
    private final PlayerToggleSneakEvent sneak = new PlayerToggleSneakEvent(player, true);
    private final Location point = new Location(world, 2, 65, 4.9);
    private MockedStatic<Bukkit> bukkit;

    @BeforeEach
    void setup() {
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInMainHand()).thenReturn(held);
        when(inventory.getItemInOffHand()).thenReturn(offhand);
        when(offhand.getType()).thenReturn(Material.AIR);
        when(held.getType()).thenReturn(Material.RECOVERY_COMPASS);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getLocation()).thenReturn(new Location(world, 2.75, 64, 1.25));
        when(player.getEyeLocation()).thenReturn(new Location(world, 2, 65, 1));
        when(player.isChunkSent(0L)).thenReturn(true);
        UUID worldId = UUID.randomUUID();
        when(world.getUID()).thenReturn(worldId);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(surface.getType()).thenReturn(Material.STONE);
        when(surface.getX()).thenReturn(2);
        when(surface.getY()).thenReturn(65);
        when(surface.getZ()).thenReturn(5);
        when(world.rayTraceBlocks(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(2, 65, 5), surface, BlockFace.NORTH));
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
    }

    @AfterEach
    void reset() {
        bukkit.close();
        HologramGroup.clear();
    }

    @ParameterizedTest
    @CsvSource({"0,-1,N", "3,-3,NE", "1,0,E", "2,2,SE", "0,1,S", "-4,4,SW", "-1,0,W", "-1,-1,NW"})
    void bearingsFollowTheMinecraftAxes(int x, int z, String expected) {
        var origin = new Location(world, -.3, 0, -2.8);
        String actual = CompassReading.bearing(origin, origin.clone().add(x, 0, z));
        assertTrue(actual.startsWith(expected + " · "), actual);
    }

    @Test
    void projectsThePlayersOwnReadingFromTheirFeetWithoutLoadingTheDestination() {
        when(player.getLastDeathLocation()).thenReturn(new Location(world, 17, 58, -19));
        compass.onSneak(sneak);
        verify(labels).showInspection(player, point, Component.text("Last death", NamedTextColor.AQUA)
                .append(Component.newline()).append(Component.text("NE · 25 blocks · 6 below", NamedTextColor.GREEN)));
        verify(world, never()).isChunkLoaded(1, -2);
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
        verify(world, never()).getChunkAt(anyInt(), anyInt());
        verify(player, never()).setCompassTarget(any());
        assertFalse(sneak.isCancelled());
    }

    @Test
    void theOffhandDraftCanSaveTheCurrentDeathWithoutLosingTheBearing() {
        var death = new Location(world, -34.5, 22, 7.6);
        when(player.getLastDeathLocation()).thenReturn(death);
        when(player.getWorld()).thenReturn(world);
        when(world.getMinHeight()).thenReturn(-64);
        when(world.getMaxHeight()).thenReturn(320);
        when(offhand.getType()).thenReturn(Material.WRITABLE_BOOK);
        try (var access = mockStatic(CompassGuide.class)) {
            access.when(() -> CompassGuide.withinBorders(player, death)).thenReturn(true);
            access.when(() -> CompassGuide.coordinatesVisible(world)).thenReturn(false, true);
            compass.onSneak(sneak);
            verify(player, never()).sendMessage(any(Component.class));
            compass.onSneak(sneak);
            var message = org.mockito.ArgumentCaptor.forClass(Component.class);
            verify(player).sendMessage(message.capture());
            assertEquals(net.kyori.adventure.text.event.ClickEvent.copyToClipboard("@-35 22 7 Last death"),
                    message.getValue().children().getLast().clickEvent());
            verify(labels, times(2)).showInspection(eq(player), eq(point), any());
            verify(world, never()).getChunkAt(anyInt(), anyInt());
        }
    }

    @Test
    void aHiddenDraftAndAnOffWorldDeathNeverOfferCoordinates() {
        when(offhand.getType()).thenReturn(Material.WRITABLE_BOOK);
        when(player.getLastDeathLocation()).thenReturn(new Location(world, 9, 9, 9), new Location(null, 4, 6, 5));
        components.when(() -> ItemComponents.hidesName(offhand)).thenReturn(true, false);
        compass.onSneak(sneak);
        compass.onSneak(sneak);
        verify(labels, times(2)).showInspection(eq(player), eq(point), any());
        verify(player, never()).sendMessage(any(Component.class));
    }

    @Test
    void handlesTheSameBlockVerticalOffsetsAndRoundedDistance() {
        Location origin = new Location(world, 2, 0, -3);
        assertEquals("Here", CompassReading.bearing(origin, origin.clone()));
        assertEquals("11 above", CompassReading.bearing(origin, origin.clone().add(0, 11, 0)));
        assertEquals("5 below", CompassReading.bearing(origin, origin.clone().add(0, -5, 0)));
        assertEquals("E · 1 block", CompassReading.bearing(origin, origin.clone().add(1, 0, 0)));
        assertEquals("SW · 4 blocks · 1 above", CompassReading.bearing(origin, origin.clone().add(-3, 1, 3)));
    }

    @Test
    void otherWorldMissingAndUnloadedLocationsDoNotRevealAPosition() {
        var other = mock(World.class);
        UUID otherId = UUID.randomUUID();
        when(other.getUID()).thenReturn(otherId);
        bukkit.when(() -> Bukkit.getWorld(otherId)).thenReturn(other);
        when(player.getLastDeathLocation()).thenReturn(null, new Location(other, 51, -20, 900), new Location(null, 30, 3, 2));
        for (int i = 0; i < 3; i++) compass.onSneak(sneak);
        verify(labels, times(3)).showInspection(player, point, Component.text("Last death", NamedTextColor.AQUA)
                .append(Component.newline()).append(Component.text("No signal here", NamedTextColor.GRAY)));
        verify(player, never()).getLocation();
    }

    @Test
    void paperSelectsTheSavedRespawnWithoutCheckingTheBlockOrChangingAnActivePin() {
        when(held.getType()).thenReturn(Material.COMPASS);
        when(offhand.getType()).thenReturn(Material.PAPER);
        var location = new Location(world, -298, 71, 401);
        when(player.getRespawnLocation(false)).thenReturn(location);
        compass.onSneak(sneak);
        new CompassReading(labels, null).inspect(player, held);
        verify(labels, times(2)).showInspection(player, point, Component.text("Saved respawn", NamedTextColor.AQUA)
                .append(Component.newline()).append(Component.text("SW · 500 blocks · 7 above", NamedTextColor.GREEN)));
        verify(player, times(2)).getRespawnLocation(false);
        verify(player, never()).getRespawnLocation(true);
        verify(player, never()).setCompassTarget(any());
        verify(world, never()).isChunkLoaded(-19, 25);
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
        verify(world, never()).getChunkAt(anyInt(), anyInt());
        verify(offhand, never()).setAmount(anyInt());
        verifyNoInteractions(pins);
    }

    @Test
    void aimingAtAnAnchorComparesOnlyItsPositionWithoutUsingACharge() {
        when(held.getType()).thenReturn(Material.COMPASS);
        when(offhand.getType()).thenReturn(Material.PAPER);
        when(surface.getType()).thenReturn(Material.RESPAWN_ANCHOR);
        when(player.getRespawnLocation(false)).thenReturn(new Location(world, 2, 65, 5), new Location(world, 2, 66, 5));
        compass.onSneak(sneak);
        compass.onSneak(sneak);
        verify(labels).showInspection(player, point, Component.text("Saved respawn · This anchor", NamedTextColor.AQUA)
                .appendNewline().append(Component.text("S · 4 blocks · 1 above", NamedTextColor.GREEN)));
        verify(labels).showInspection(player, point, Component.text("Saved respawn · Elsewhere", NamedTextColor.AQUA)
                .appendNewline().append(Component.text("S · 4 blocks · 2 above", NamedTextColor.GREEN)));
        verify(surface, never()).getBlockData();
        verify(surface, never()).getState();
        verify(player, never()).getRespawnLocation(true);
    }

    @ParameterizedTest
    @CsvSource({"HEAD,NORTH,2,5", "FOOT,NORTH,2,4", "FOOT,SOUTH,2,6", "FOOT,EAST,3,5", "FOOT,WEST,1,5"})
    void eitherHalfIdentifiesTheSavedBedWithoutInspectingOtherBlocks(Bed.Part part, BlockFace face, int x, int z) {
        when(held.getType()).thenReturn(Material.COMPASS);
        when(offhand.getType()).thenReturn(Material.PAPER);
        var bed = mock(Bed.class);
        when(surface.getType()).thenReturn(Material.RED_BED);
        when(surface.getBlockData()).thenReturn(bed);
        when(bed.getPart()).thenReturn(part);
        when(bed.getFacing()).thenReturn(face);
        var head = new Location(world, x, 65, z);
        var adjacent = head.clone().add(face.getModZ(), 0, -face.getModX());
        when(player.getRespawnLocation(false)).thenReturn(head, adjacent);
        compass.onSneak(sneak);
        compass.onSneak(sneak);
        verify(labels).showInspection(player, point, Component.text("Saved respawn · This bed", NamedTextColor.AQUA)
                .appendNewline().append(Component.text(CompassReading.bearing(player.getLocation(), head), NamedTextColor.GREEN)));
        verify(labels).showInspection(player, point, Component.text("Saved respawn · Elsewhere", NamedTextColor.AQUA)
                .appendNewline().append(Component.text(CompassReading.bearing(player.getLocation(), adjacent), NamedTextColor.GREEN)));
        verify(surface, never()).getRelative(any(BlockFace.class));
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
        verify(player, never()).getRespawnLocation(true);
        verifyNoInteractions(pins);
    }

    @Test
    void missingAndOtherWorldRespawnsGiveNoBearingOrMarkerFallback() {
        when(held.getType()).thenReturn(Material.COMPASS);
        when(offhand.getType()).thenReturn(Material.PAPER);
        var other = mock(World.class);
        var otherId = UUID.randomUUID();
        when(other.getUID()).thenReturn(otherId);
        bukkit.when(() -> Bukkit.getWorld(otherId)).thenReturn(other);
        when(player.getRespawnLocation(false)).thenReturn(null, new Location(other, 250, 16, -71));
        compass.onSneak(sneak);
        compass.onSneak(sneak);
        verify(labels, times(2)).showInspection(player, point, Component.text("Saved respawn", NamedTextColor.AQUA)
                .append(Component.newline()).append(Component.text("No signal here", NamedTextColor.GRAY)));
        verify(player, never()).getLocation();
        verifyNoInteractions(pins);
    }

    @Test
    void concealedCompassDataCannotFallBackToAnUnrelatedDestination() {
        components.when(() -> ItemComponents.hidesCompass(held)).thenReturn(true);
        compass.onSneak(sneak);
        when(held.getType()).thenReturn(Material.COMPASS);
        compass.onSneak(sneak);
        when(offhand.getType()).thenReturn(Material.PAPER);
        compass.onSneak(sneak);
        verify(player, never()).getEyeLocation();
        verify(player, never()).getRespawnLocation(anyBoolean());
        verify(player, never()).getLastDeathLocation();
        components.verify(() -> ItemComponents.lodestone(held), never());
        verifyNoInteractions(labels, pins);
    }

    @Test
    void onlyAVisiblePlainCompassAndASentSurfaceReadTheRespawn() {
        when(offhand.getType()).thenReturn(Material.PAPER);
        compass.onSneak(sneak);
        when(held.getType()).thenReturn(Material.COMPASS);
        var bound = mock(LodestoneTracker.class);
        components.when(() -> ItemComponents.lodestone(held)).thenReturn(bound).thenReturn(null);
        components.when(() -> ItemComponents.hidesCompass(held)).thenReturn(false, true, false);
        when(bound.tracked()).thenReturn(true);
        compass.onSneak(sneak);
        compass.onSneak(sneak);
        when(player.isChunkSent(0L)).thenReturn(false);
        compass.onSneak(sneak);
        verify(bound).location();
        verify(player).getLastDeathLocation();
        verify(player, never()).getRespawnLocation(anyBoolean());
    }

    @Test
    void ordinaryCompassesProjectOnlyAnActiveMarkerWithoutChangingTheNeedle() {
        when(held.getType()).thenReturn(Material.COMPASS);
        new CompassReading(labels, null).inspect(player, held);
        compass.onSneak(sneak);
        verify(player, never()).getEyeLocation();
        verifyNoInteractions(labels);
        when(pins.destination(player)).thenReturn(new SpyglassPins.Destination(new Location(world, -1, 60, -3), null));
        compass.onSneak(sneak);
        components.when(() -> ItemComponents.hidesCompass(held)).thenReturn(false, true);
        compass.onSneak(sneak);
        compass.onSneak(sneak);
        verify(labels, times(2)).showInspection(player, point, Component.text("Spyglass marker", NamedTextColor.AQUA)
                .append(Component.newline()).append(Component.text("NW · 5 blocks · 4 below", NamedTextColor.GREEN)));
        verify(player, never()).setCompassTarget(any());
        verify(player, never()).getLastDeathLocation();
        verify(held, never()).getItemMeta();
        verify(held, never()).setItemMeta(any());
    }

    @Test
    void aNamedPinUsesItsOwnTitleForTheCompassBearing() {
        when(held.getType()).thenReturn(Material.COMPASS);
        when(pins.destination(player)).thenReturn(new SpyglassPins.Destination(new Location(world, -1, 60, -3), "Gate"));
        compass.onSneak(sneak);
        verify(labels).showInspection(player, point, Component.text("Gate", NamedTextColor.AQUA)
                .append(Component.newline()).append(Component.text("NW · 5 blocks · 4 below", NamedTextColor.GREEN)));
    }

    @Test
    void aLostOrCustomLodestoneAndARecoveryCompassNeverFallBackToAMarker() {
        compass.onSneak(sneak);
        verify(labels).showInspection(player, point, Component.text("Last death", NamedTextColor.AQUA)
                .append(Component.newline()).append(Component.text("No signal here", NamedTextColor.GRAY)));
        when(held.getType()).thenReturn(Material.COMPASS);
        var tracker = mock(LodestoneTracker.class);
        components.when(() -> ItemComponents.lodestone(held)).thenReturn(tracker);
        when(tracker.tracked()).thenReturn(false, true);
        compass.onSneak(sneak);
        components.when(() -> ItemComponents.hidesCompass(held)).thenReturn(true, false);
        compass.onSneak(sneak);
        verify(tracker, never()).location();
        compass.onSneak(sneak);
        verifyNoMoreInteractions(labels);
        when(tracker.location()).thenReturn(new Location(world, 2, 80, 1));
        compass.onSneak(sneak);
        verify(labels).showInspection(player, point, Component.text("Lodestone", NamedTextColor.AQUA)
                .append(Component.newline()).append(Component.text("16 above", NamedTextColor.GREEN)));
        verify(player).getLastDeathLocation();
        verifyNoInteractions(pins);
    }

    @Test
    void requiresAVisibleSurfaceAndAnIntentionalSneak() {
        compass.onSneak(new PlayerToggleSneakEvent(player, false));
        when(player.isDead()).thenReturn(true, false);
        compass.onSneak(sneak);
        when(player.hasActiveItem()).thenReturn(true, false);
        compass.onSneak(sneak);
        HologramGroup.ACTIVITY.setHidden(player, true);
        compass.onSneak(sneak);
        HologramGroup.ACTIVITY.setHidden(player, false);
        when(held.getType()).thenReturn(Material.CLOCK, Material.RECOVERY_COMPASS);
        compass.onSneak(sneak);
        verify(player, never()).getEyeLocation();
        when(player.isChunkSent(0L)).thenReturn(false, true);
        compass.onSneak(sneak);
        when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean())).thenReturn(null);
        compass.onSneak(sneak);
        verify(player, never()).getLastDeathLocation();
        verifyNoInteractions(labels);
    }
}
