package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AnimalLabelsTest {
    private final PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
    private final AnimalLabels labels = new AnimalLabels(sender);
    private final Animals animal = mock(Animals.class);
    private final World world = mock(World.class);
    private final UUID worldId = UUID.randomUUID();
    private final Player viewer = mock(Player.class);
    private final UUID viewerId = UUID.randomUUID();
    private final ItemStack clock = mock(ItemStack.class);
    private final PlayerInteractEntityEvent event = mock(PlayerInteractEntityEvent.class);

    @BeforeEach
    void setup() {
        when(world.getUID()).thenReturn(worldId);
        when(sender.nextEntityId()).thenReturn(11, 12);
        when(animal.getWorld()).thenReturn(world);
        when(animal.isValid()).thenReturn(true);
        when(animal.getHeight()).thenReturn(.8);
        when(animal.getLocation()).thenAnswer(i -> new Location(world, 3, 64, 2));
        when(animal.isTrackedBy(viewer)).thenReturn(true);
        when(viewer.getUniqueId()).thenReturn(viewerId);
        when(viewer.getWorld()).thenReturn(world);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, 4, 65, 2));
        when(viewer.canSee(animal)).thenReturn(true);
        when(viewer.isChunkSent(Chunk.getChunkKey(0, 0))).thenReturn(true);
        when(viewer.isSneaking()).thenReturn(true);
        PlayerInventory inventory = mock(PlayerInventory.class);
        when(viewer.getInventory()).thenReturn(inventory);
        when(inventory.getItemInMainHand()).thenReturn(clock);
        when(clock.getType()).thenReturn(Material.CLOCK);
        when(event.getHand()).thenReturn(EquipmentSlot.HAND);
        when(event.getPlayer()).thenReturn(viewer);
        when(event.getRightClicked()).thenReturn(animal);
    }

    @Test
    void roundsTimersUpAndAvoidsPromisingBreedingForEveryAdult() {
        when(animal.getAge()).thenReturn(-1381, 1, 0, -1, 30);
        assertEquals(Component.text("Growing · 1m 10s", NamedTextColor.GOLD), AnimalLabels.status(animal));
        assertEquals(Component.text("Cooldown · 1s", NamedTextColor.GOLD), AnimalLabels.status(animal));
        assertEquals(Component.text("Adult", NamedTextColor.GREEN), AnimalLabels.status(animal));
        when(animal.getAgeLock()).thenReturn(true);
        assertEquals(Component.text("Baby · Age locked", NamedTextColor.GRAY), AnimalLabels.status(animal));
        assertEquals(Component.text("Adult · Age locked", NamedTextColor.GRAY), AnimalLabels.status(animal));
        when(animal.getLoveModeTicks()).thenReturn(41);
        assertEquals(Component.text("In love · 3s", NamedTextColor.LIGHT_PURPLE), AnimalLabels.status(animal));
    }

    @Test
    void followsOnlyTheInspectedAnimalUntilExpiryWithoutRepeatingPackets() {
        when(animal.getAge()).thenReturn(-21);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(viewerId)).thenReturn(viewer);
            bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
            labels.onInspect(event);
            verify(sender).spawnText(same(viewer), eq(11), any(), eq(new Location(world, 3, 65, 2)),
                    eq(Component.text("Growing · 2s", NamedTextColor.GOLD)), anyInt(), eq(0f), anyFloat(),
                    eq(Display.Billboard.CENTER));
            clearInvocations(sender);
            labels.refresh();
            verifyNoInteractions(sender);
            when(animal.getAge()).thenReturn(0);
            when(animal.getLocation()).thenAnswer(i -> new Location(world, 2, 64, 2));
            for (int i = 0; i < 18; i++) labels.refresh();
            verify(sender).teleport(viewer, 11, new Location(world, 2, 65, 2));
            verify(sender).updateText(viewer, 11, Component.text("Adult", NamedTextColor.GREEN));
            verifyNoMoreInteractions(sender);
            labels.refresh();
            verify(sender).destroy(viewer, 11);
            labels.disable();
            verifyNoMoreInteractions(sender);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aNewClientSessionDoesNotReceivePacketsForAnOldReading(boolean disconnect) {
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(viewerId)).thenReturn(viewer);
            bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
            labels.onInspect(event);
            verify(sender).nextEntityId();
            clearInvocations(sender);
            if (disconnect) {
                var quit = mock(PlayerQuitEvent.class);
                when(quit.getPlayer()).thenReturn(viewer);
                labels.quit(quit);
            } else {
                var change = mock(PlayerChangedWorldEvent.class);
                when(change.getPlayer()).thenReturn(viewer);
                labels.changeWorld(change);
            }
            when(animal.getAge()).thenReturn(-300);
            labels.refresh();
            labels.disable();
            verifyNoInteractions(sender);
        }
    }

    @Test
    void requiresGestureAndVisibleTrackedAnimal() {
        when(event.getHand()).thenReturn(EquipmentSlot.OFF_HAND, EquipmentSlot.HAND);
        labels.onInspect(event);
        when(viewer.isSneaking()).thenReturn(false, true);
        labels.onInspect(event);
        when(clock.getType()).thenReturn(Material.COMPASS, Material.CLOCK);
        labels.onInspect(event);
        when(animal.isTrackedBy(viewer)).thenReturn(false, true);
        labels.onInspect(event);
        when(viewer.canSee(animal)).thenReturn(false, true);
        labels.onInspect(event);
        when(animal.isInvisible()).thenReturn(true, false);
        labels.onInspect(event);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, 20, 65, 2));
        labels.onInspect(event);
        verifyNoInteractions(sender);
        verify(event, never()).setCancelled(anyBoolean());
    }

    @Test
    void replacesPreviousReadingAndRespectsVisibilityChangesAndShutdown() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(viewerId)).thenReturn(viewer);
            labels.onInspect(event);
            labels.onInspect(event);
            verify(sender).destroy(viewer, 11);
            HologramGroup.GLOBAL.setHidden(viewer, true);
            labels.refresh();
            verify(sender).destroy(viewer, 12);
            clearInvocations(sender);
            labels.onInspect(event);
            verifyNoInteractions(sender);
            HologramGroup.GLOBAL.setHidden(viewer, false);
            labels.onInspect(event);
            labels.disable();
            verify(sender).destroy(viewer, 12);
        } finally {
            HologramGroup.GLOBAL.setHidden(viewer, false);
        }
    }
}
