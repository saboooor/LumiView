package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.RespawnAnchor;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

class AnchorChargesTest {
    private final LumiViewPlugin plugin = mock(LumiViewPlugin.class);
    private final ActivityLabels labels = mock(ActivityLabels.class);
    private final AnchorCharges anchors = new AnchorCharges(plugin, labels);
    private final BukkitScheduler scheduler = mock(BukkitScheduler.class);
    private final World world = mock(World.class);
    private final UUID worldId = UUID.randomUUID();
    private final Block block = mock(Block.class);
    private final Location key = new Location(world, -1, 64, 32);
    private final Player player = mock(Player.class);
    private final PlayerInteractEvent click = mock(PlayerInteractEvent.class);
    private final RespawnAnchor data = mock(RespawnAnchor.class);
    private MockedStatic<Bukkit> bukkit;

    @BeforeEach
    void setup() {
        when(world.getUID()).thenReturn(worldId);
        when(world.isChunkLoaded(-1, 2)).thenReturn(true);
        when(world.getBlockAt(key)).thenReturn(block);
        when(block.getLocation()).thenAnswer(call -> key.clone());
        when(block.getType()).thenReturn(Material.RESPAWN_ANCHOR);
        when(block.getBlockData()).thenReturn(data);
        when(data.getCharges()).thenReturn(3);
        when(data.getMaximumCharges()).thenReturn(4);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.isOnline()).thenReturn(true);
        when(player.getWorld()).thenReturn(world);
        when(player.getEyeLocation()).thenReturn(key.clone().add(2, 1, 0));
        when(player.isChunkSent(Chunk.getChunkKey(-1, 2))).thenReturn(true);
        when(click.getAction()).thenReturn(Action.RIGHT_CLICK_BLOCK);
        when(click.getClickedBlock()).thenReturn(block);
        when(click.getMaterial()).thenReturn(Material.GLOWSTONE);
        when(click.getPlayer()).thenReturn(player);
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
        bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
    }

    @AfterEach
    void close() {
        bukkit.close();
        HologramGroup.clear();
    }

    private Runnable charge() {
        anchors.onCharge(click);
        var task = ArgumentCaptor.forClass(Runnable.class);
        verify(scheduler).runTask(same(plugin), task.capture());
        verifyNoInteractions(labels);
        return task.getValue();
    }

    @ParameterizedTest
    @EnumSource(value = EquipmentSlot.class, names = {"HAND", "OFF_HAND"})
    void showsTheActualResultOnlyAfterAChargeIsAdded(EquipmentSlot hand) {
        when(click.getHand()).thenReturn(hand);
        var task = charge();
        task.run();
        verifyNoInteractions(labels);
        when(data.getCharges()).thenReturn(4);
        task.run();
        verify(labels).showPrivateText(same(player), eq(key.clone().add(.5, 1.15, .5)),
                eq(Component.text("Anchor · 4/4 · Full", NamedTextColor.GREEN)), eq(40));
        verify(data, never()).setCharges(anyInt());
        verify(click, never()).setCancelled(anyBoolean());
    }

    @Test
    void ignoresDeniedInteractionsOtherItemsAndAlreadyFullAnchors() {
        when(click.useInteractedBlock()).thenReturn(Event.Result.DENY, Event.Result.DEFAULT);
        when(click.useItemInHand()).thenReturn(Event.Result.DENY, Event.Result.DEFAULT);
        anchors.onCharge(click);
        anchors.onCharge(click);
        when(click.getMaterial()).thenReturn(Material.GLOWSTONE_DUST, Material.GLOWSTONE);
        anchors.onCharge(click);
        verify(block, never()).getBlockData();
        when(data.getCharges()).thenReturn(4);
        anchors.onCharge(click);
        verifyNoInteractions(scheduler, labels);
    }

    @Test
    void skipsUnavailableChunksAndViewersBeforeReadingTheResult() {
        var task = charge();
        clearInvocations(world);
        clearInvocations(block);
        bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(null, world);
        task.run();
        when(world.isChunkLoaded(-1, 2)).thenReturn(false, true);
        task.run();
        when(player.isChunkSent(anyLong())).thenReturn(false, true);
        task.run();
        when(player.getEyeLocation()).thenReturn(key.clone().add(12, 0, 0));
        task.run();
        HologramGroup.ACTIVITY.setHidden(player, true);
        task.run();
        verify(world, never()).getBlockAt(any(Location.class));
        verify(block, never()).getBlockData();
        verifyNoInteractions(labels);
    }

    @Test
    void warnsPrivatelyWhenTheLastChargeWasSpentAndIgnoresReplacementBlocks() {
        var event = mock(PlayerPostRespawnEvent.class);
        when(event.getPlayer()).thenReturn(player);
        anchors.onRespawn(event);
        verify(player, never()).getRespawnLocation(anyBoolean());
        when(event.isAnchorSpawn()).thenReturn(true);
        when(event.isMissingRespawnBlock()).thenReturn(true, false);
        anchors.onRespawn(event);
        verify(player, never()).getRespawnLocation(anyBoolean());
        when(player.getRespawnLocation(false)).thenReturn(key.clone());
        anchors.onRespawn(event);
        verify(player, never()).getRespawnLocation(true);
        verify(world, never()).getBlockAt(any(Location.class));
        var task = ArgumentCaptor.forClass(Runnable.class);
        verify(scheduler).runTaskLater(same(plugin), task.capture(), anyLong());
        when(block.getBlockData()).thenReturn(null, data);
        when(data.getCharges()).thenReturn(2, 0);
        task.getValue().run();
        verifyNoInteractions(labels);
        task.getValue().run();
        verify(labels).showPrivateText(same(player), eq(key.clone().add(.5, 1.15, .5)),
                eq(Component.text("Anchor · 2/4", NamedTextColor.GOLD)), eq(40));
        task.getValue().run();
        verify(labels).showPrivateText(same(player), eq(key.clone().add(.5, 1.15, .5)),
                eq(Component.text("Anchor · 0/4 · Empty", NamedTextColor.RED)), eq(40));
    }
}
