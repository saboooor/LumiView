package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import io.papermc.paper.event.block.PlayerShearBlockEvent;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.Sheep;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerHarvestBlockEvent;
import org.bukkit.event.player.PlayerShearEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class HarvestHintsTest {
    private final PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
    private final ActivityLabels labels = new ActivityLabels(null, sender);
    private final HarvestHints hints = new HarvestHints(labels);
    private final World world = mock(World.class);
    private final Location key = new Location(world, -1, 64, 16);
    private final Block block = mock(Block.class);
    private final PlayerHarvestBlockEvent harvest = mock(PlayerHarvestBlockEvent.class);
    private final ItemStack berries = drop("Berries", 3);
    private Player player;
    private MockedStatic<Bukkit> bukkit;

    private ItemStack drop(String name, int amount) {
        ItemStack item = mock(ItemStack.class);
        when(item.getAmount()).thenReturn(amount);
        when(item.effectiveName()).thenReturn(Component.text(name));
        when(item.isSimilar(item)).thenReturn(true);
        when(item.clone()).thenReturn(item);
        return item;
    }

    private Player viewer() {
        Player viewer = mock(Player.class);
        UUID id = UUID.randomUUID();
        when(viewer.getUniqueId()).thenReturn(id);
        when(viewer.isOnline()).thenReturn(true);
        when(viewer.getWorld()).thenReturn(world);
        when(viewer.getEyeLocation()).thenReturn(key.clone().add(0, 1, 2));
        when(viewer.isChunkSent(Chunk.getChunkKey(-1, 1))).thenReturn(true);
        bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(viewer);
        return viewer;
    }

    @BeforeEach
    void setup() {
        bukkit = mockStatic(Bukkit.class);
        player = viewer();
        when(world.isChunkLoaded(-1, 1)).thenReturn(true);
        when(sender.nextEntityId()).thenReturn(51, 52, 53);
        when(block.getLocation()).thenAnswer(call -> key.clone());
        when(harvest.getPlayer()).thenReturn(player);
        when(harvest.getHarvestedBlock()).thenReturn(block);
        when(harvest.getItemsHarvested()).thenReturn(List.of(berries));
    }

    @AfterEach
    void cleanup() {
        bukkit.close();
        HologramGroup.clear();
    }

    private static Component tally(String item, long amount) {
        return Component.text("Harvest · ", NamedTextColor.GREEN).append(Component.text(item))
                .append(Component.text(" × " + amount, NamedTextColor.GRAY));
    }

    @Test
    void aRespawnStartsAFreshTallyAndLeavesOtherViewersAlone() {
        hints.onHarvest(harvest);
        labels.showInspection(player, key, Component.text("Light"));
        Player other = viewer();
        when(world.getPlayersSeeingChunk(-1, 1)).thenReturn(List.of(player, other));
        labels.showText(key, key, Component.text("Note"), 20);
        var death = mock(PlayerDeathEvent.class);
        when(death.getEntity()).thenReturn(player);
        labels.onDeath(death);
        for (int id : List.of(51, 52, 53)) verify(sender).destroy(player, id);
        verify(sender, never()).destroy(eq(other), anyInt());
        when(sender.nextEntityId()).thenReturn(54);
        hints.onHarvest(harvest);
        verify(sender).spawnText(same(player), eq(54), any(), any(), eq(tally("Berries", 3)),
                anyInt(), anyFloat(), anyFloat(), any());
        verify(sender, never()).updateText(any(), anyInt(), any());
        labels.disable();
        verify(sender).destroy(other, 53);
        verify(sender).destroy(player, 53);
    }

    @Test
    void repeatedHarvestsMoveOnePrivateCounterAndExtendItsExpiry() {
        hints.onHarvest(harvest);
        verify(sender).spawnText(same(player), eq(51), any(), eq(key.clone().add(.5, 1.2, .5)),
                eq(tally("Berries", 3)), anyInt(), anyFloat(), anyFloat(), eq(Display.Billboard.CENTER));
        for (int i = 0; i < 19; i++) labels.refresh();
        var next = key.clone().add(-1, 0, 0);
        when(block.getLocation()).thenAnswer(call -> next.clone());
        var more = drop("Berries", 2);
        when(berries.isSimilar(more)).thenReturn(true);
        when(harvest.getItemsHarvested()).thenReturn(List.of(more, more));
        hints.onHarvest(harvest);
        verify(sender).teleport(player, 51, next.clone().add(.5, 1.2, .5));
        verify(sender).updateText(player, 51, tally("Berries", 7));
        verify(sender).nextEntityId();
        for (int i = 0; i < 19; i++) labels.refresh();
        verify(sender, never()).destroy(any(), anyInt());
        labels.refresh();
        verify(sender).destroy(player, 51);
        hints.onHarvest(harvest);
        verify(sender).spawnText(same(player), eq(52), any(), any(), eq(tally("Berries", 4)),
                anyInt(), anyFloat(), anyFloat(), any());
        verify(more, never()).setAmount(anyInt());
        verify(harvest, never()).setCancelled(anyBoolean());
        verify(world, never()).getPlayers();
    }

    @Test
    void shearingUsesOnlyTheReportedDropsAndKeepsTheTwoPlayersSeparate() {
        var other = viewer();
        var sheep = mock(Sheep.class);
        var wool = drop("Wool", 1);
        var event = mock(PlayerShearEntityEvent.class);
        when(event.getPlayer()).thenReturn(player, other, player);
        when(event.getEntity()).thenReturn(sheep);
        when(sheep.getLocation()).thenAnswer(call -> key.clone());
        when(sheep.isTrackedBy(any())).thenReturn(true);
        when(sheep.isValid()).thenReturn(true);
        when(sheep.getHeight()).thenReturn(1.3);
        when(player.canSee(sheep)).thenReturn(true);
        when(other.canSee(sheep)).thenReturn(true);
        when(event.getDrops()).thenReturn(List.of(wool, wool, wool));
        for (int i = 0; i < 3; i++) hints.onShearEntity(event);
        verify(sender).spawnText(same(player), eq(51), any(), eq(key.clone().add(0, 1.5, 0)),
                eq(tally("Wool", 3)), anyInt(), anyFloat(), anyFloat(), any());
        verify(sender).spawnText(same(other), eq(52), any(), any(),
                eq(tally("Wool", 3)), anyInt(), anyFloat(), anyFloat(), any());
        verify(sender).updateText(player, 51, tally("Wool", 6));
        verify(sender, never()).updateText(same(other), anyInt(), any());
        verify(event, never()).setDrops(any());
        labels.forgetViewer(player.getUniqueId());
        hints.onShearEntity(event);
        verify(sender).spawnText(same(player), eq(53), any(), any(),
                eq(tally("Wool", 3)), anyInt(), anyFloat(), anyFloat(), any());
    }

    @Test
    void aDifferentDropOrMixedShearingResultReplacesTheCounterAndExcludesHiddenItems() {
        var event = mock(PlayerShearBlockEvent.class);
        var honey = drop("Honeycomb", 3);
        var hidden = drop("Secret", 64);
        var meta = mock(ItemMeta.class);
        when(hidden.hasItemMeta()).thenReturn(true);
        when(hidden.getItemMeta()).thenReturn(meta);
        when(meta.isHideTooltip()).thenReturn(true);
        when(event.getPlayer()).thenReturn(player);
        when(event.getBlock()).thenReturn(block);
        when(event.getDrops()).thenReturn(List.of(hidden));
        hints.onShearBlock(event);
        verifyNoInteractions(sender);
        hints.onHarvest(harvest);
        when(event.getDrops()).thenReturn(List.of(hidden, honey));
        hints.onShearBlock(event);
        verify(sender).destroy(player, 51);
        verify(sender).spawnText(same(player), eq(52), any(), any(), eq(tally("Honeycomb", 3)),
                anyInt(), anyFloat(), anyFloat(), any());
        when(event.getDrops()).thenReturn(List.of(berries, honey, hidden));
        hints.onShearBlock(event);
        verify(sender).destroy(player, 52);
        verify(sender).spawnText(same(player), eq(53), any(), any(),
                eq(Component.text("Harvest · 6 items", NamedTextColor.GREEN)), anyInt(), anyFloat(), anyFloat(), any());
        verify(hidden, never()).effectiveName();
        verify(event, never()).setCancelled(anyBoolean());
    }

    @Test
    void skipsInvisibleUntrackedOrInaccessibleTargetsAndEmptyHarvests() {
        var shear = mock(PlayerShearEntityEvent.class);
        var sheep = mock(Sheep.class);
        when(shear.getPlayer()).thenReturn(player);
        when(shear.getEntity()).thenReturn(sheep);
        when(sheep.isValid()).thenReturn(true);
        when(sheep.isInvisible()).thenReturn(true, false);
        when(sheep.isTrackedBy(player)).thenReturn(false, true);
        for (int i = 0; i < 3; i++) hints.onShearEntity(shear);
        verify(shear, never()).getDrops();
        when(world.isChunkLoaded(-1, 1)).thenReturn(false, true);
        when(player.isChunkSent(anyLong())).thenReturn(false, true);
        hints.onHarvest(harvest);
        hints.onHarvest(harvest);
        HologramGroup.ACTIVITY.setHidden(player, true);
        hints.onHarvest(harvest);
        HologramGroup.ACTIVITY.setHidden(player, false);
        when(harvest.getItemsHarvested()).thenReturn(List.of());
        hints.onHarvest(harvest);
        verifyNoInteractions(sender);
    }
}
