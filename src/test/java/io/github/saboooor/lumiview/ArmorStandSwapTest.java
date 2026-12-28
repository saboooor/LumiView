package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

class ArmorStandSwapTest {
    private final LumiViewPlugin plugin = mock(LumiViewPlugin.class);
    private final BukkitScheduler scheduler = mock(BukkitScheduler.class);
    private final PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
    private final PlayerArmorStandManipulateEvent event = mock(PlayerArmorStandManipulateEvent.class);
    private final Player player = mock(Player.class);
    private final UUID id = UUID.randomUUID();
    private final World world = mock(World.class);
    private final ArmorStand stand = mock(ArmorStand.class);
    private final EntityEquipment equipment = mock(EntityEquipment.class);
    private final ItemStack before = mock(ItemStack.class);
    private final ItemStack offered = mock(ItemStack.class);
    private final ItemStack after = mock(ItemStack.class);
    private ActivityLabels labels;

    @BeforeEach
    void setup() {
        when(plugin.getConfig()).thenReturn(new YamlConfiguration());
        when(sender.nextEntityId()).thenReturn(7, 8);
        labels = new ActivityLabels(plugin, sender);
        when(event.getPlayer()).thenReturn(player);
        when(event.getRightClicked()).thenReturn(stand);
        when(event.getSlot()).thenReturn(EquipmentSlot.HEAD);
        when(event.getPlayerItem()).thenReturn(offered);
        when(event.getArmorStandItem()).thenReturn(before);
        when(stand.getWorld()).thenReturn(world);
        when(stand.isValid()).thenReturn(true);
        when(stand.isVisible()).thenReturn(true);
        when(stand.isTrackedBy(player)).thenReturn(true);
        when(stand.getLocation()).thenAnswer(i -> new Location(world, 0, 65, 0));
        when(stand.getHeight()).thenReturn(1.0);
        when(stand.getEquipment()).thenReturn(equipment);
        when(equipment.getItem(EquipmentSlot.HEAD)).thenReturn(after);
        when(player.getUniqueId()).thenReturn(id);
        when(player.getWorld()).thenReturn(world);
        when(player.isOnline()).thenReturn(true);
        when(player.canSee(stand)).thenReturn(true);
        when(player.getHeight()).thenReturn(2.0);
        when(player.getLocation()).thenAnswer(i -> new Location(world, 1, 65, 0));
        when(before.clone()).thenReturn(before);
        when(offered.clone()).thenReturn(offered);
        when(after.clone()).thenReturn(after);
        when(offered.isSimilar(after)).thenReturn(true);
    }

    private Runnable schedule(MockedStatic<Bukkit> bukkit) {
        bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
        bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(player);
        labels.onArmorStand(event);
        var task = ArgumentCaptor.forClass(Runnable.class);
        verify(scheduler).runTask(same(plugin), task.capture());
        verifyNoInteractions(sender);
        return task.getValue();
    }

    @ParameterizedTest
    @CsvSource({"true,true", "true,false", "false,true"})
    void animatesOnlyTheConfirmedDirectionsAndCleansUp(boolean take, boolean place) {
        when(before.isEmpty()).thenReturn(!take);
        when(offered.isEmpty()).thenReturn(!place);
        when(after.isEmpty()).thenReturn(!place);
        try (var bukkit = mockStatic(Bukkit.class)) {
            schedule(bukkit).run();
            Location head = new Location(world, 0, 65.9, 0);
            Location hand = new Location(world, 1, 66.2, 0);
            verify(sender, times(take ? 1 : 0)).animateItem(same(player), anyInt(), any(), eq(head), eq(hand),
                    same(before), eq(.26f), eq(6));
            verify(sender, times(place ? 1 : 0)).animateItem(same(player), anyInt(), any(), eq(hand), eq(head),
                    same(after), eq(.26f), eq(6));
            for (int i = 0; i < 4; i++) labels.refresh();
            verify(sender).destroy(player, take && place ? new int[]{7, 8} : new int[]{7});
            verify(sender, times(take && place ? 2 : 1)).nextEntityId();
            verifyNoMoreInteractions(sender);
            verify(player, never()).getInventory();
            verify(world, never()).getPlayers();
            verify(event, never()).setCancelled(anyBoolean());
        }
    }

    @Test
    void rejectsUnchangedSlotsAndRechecksVisibilityAndWorld() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            Runnable task = schedule(bukkit);
            when(equipment.getItem(EquipmentSlot.HEAD)).thenReturn(before);
            task.run();
            when(equipment.getItem(EquipmentSlot.HEAD)).thenReturn(after);
            when(stand.isTrackedBy(player)).thenReturn(false, true);
            task.run();
            World other = mock(World.class);
            when(player.getWorld()).thenReturn(other);
            task.run();
            verifyNoInteractions(sender);
        }
    }

    @Test
    void dyingBeforeTheSlotUpdateCannotRestartTheAnimation() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            var task = schedule(bukkit);
            when(player.isDead()).thenReturn(true);
            task.run();
            verifyNoInteractions(sender);
            verify(stand, never()).getEquipment();
        }
    }

    @Test
    void hidingAnimationsBetweenTheClickAndTheSlotUpdateSuppressesTheSwap() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            var task = schedule(bukkit);
            HologramGroup.ANIMATIONS.setHidden(player, true);
            task.run();
            verifyNoInteractions(sender);
        } finally {
            HologramGroup.ANIMATIONS.setHidden(player, false);
        }
    }

    @Test
    void ignoresDisabledAnimationsHiddenStandsAndIdenticalExchanges() {
        plugin.getConfig().set("inventory-animations", false);
        new ActivityLabels(plugin, sender).onArmorStand(event);
        verifyNoInteractions(event);
        when(stand.isVisible()).thenReturn(false, true);
        labels.onArmorStand(event);
        when(before.isSimilar(offered)).thenReturn(true);
        labels.onArmorStand(event);
        verifyNoInteractions(sender);
    }
}
