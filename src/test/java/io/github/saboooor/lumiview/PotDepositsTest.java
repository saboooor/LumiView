package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.DecoratedPot;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.DecoratedPotInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.loot.LootTable;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

class PotDepositsTest {
    private final LumiViewPlugin plugin = mock(LumiViewPlugin.class);
    private final PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
    private final BukkitScheduler scheduler = mock(BukkitScheduler.class);
    private final PlayerInteractEvent event = mock(PlayerInteractEvent.class);
    private final Player viewer = mock(Player.class);
    private final UUID id = UUID.randomUUID();
    private final World world = mock(World.class);
    private final Block block = mock(Block.class);
    private final DecoratedPot pot = mock(DecoratedPot.class);
    private final DecoratedPotInventory inventory = mock(DecoratedPotInventory.class);
    private final ItemStack offered = mock(ItemStack.class);
    private final ItemStack snapshot = mock(ItemStack.class);
    private final ItemStack stored = mock(ItemStack.class);
    private ActivityLabels labels;
    private PotDeposits deposits;
    private MockedStatic<Bukkit> bukkit;

    @BeforeEach
    void setup() {
        when(plugin.getConfig()).thenReturn(new YamlConfiguration());
        when(sender.nextEntityId()).thenReturn(41, 42);
        labels = new ActivityLabels(plugin, sender);
        deposits = new PotDeposits(plugin, labels);
        when(event.getAction()).thenReturn(Action.RIGHT_CLICK_BLOCK);
        when(event.getClickedBlock()).thenReturn(block);
        when(event.getPlayer()).thenReturn(viewer);
        when(event.getItem()).thenReturn(offered);
        when(viewer.getUniqueId()).thenReturn(id);
        when(viewer.isOnline()).thenReturn(true);
        when(viewer.getWorld()).thenReturn(world);
        when(viewer.isChunkSent(Chunk.getChunkKey(-1, 0))).thenReturn(true);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, -2, 65, 2));
        when(world.isChunkLoaded(-1, 0)).thenReturn(true);
        when(block.getLocation()).thenAnswer(i -> new Location(world, -1, 64, 2));
        when(block.getX()).thenReturn(-1);
        when(block.getWorld()).thenReturn(world);
        when(block.getType()).thenReturn(Material.DECORATED_POT);
        when(block.getState(false)).thenReturn(pot);
        when(pot.getInventory()).thenReturn(inventory);
        when(inventory.getMaxStackSize()).thenReturn(64);
        when(offered.getMaxStackSize()).thenReturn(16);
        when(offered.clone()).thenReturn(snapshot);
        when(offered.isSimilar(stored)).thenReturn(true);
        when(snapshot.isSimilar(stored)).thenReturn(true);
        when(stored.getMaxStackSize()).thenReturn(16);
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
        bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(viewer);
    }

    @AfterEach
    void close() {
        bukkit.close();
        HologramGroup.GLOBAL.setHidden(viewer, false);
    }

    private Runnable schedule() {
        deposits.onDeposit(event);
        var task = ArgumentCaptor.forClass(Runnable.class);
        verify(scheduler).runTask(same(plugin), task.capture());
        clearInvocations(scheduler);
        return task.getValue();
    }

    @Test
    void reportsOnlyToTheDepositorReplacesAfterAnotherDepositAndExpires() {
        Runnable first = schedule();
        verifyNoInteractions(sender);
        when(inventory.getItem()).thenReturn(stored);
        when(stored.getAmount()).thenReturn(1);
        first.run();
        verify(sender).spawnText(same(viewer), eq(41), any(), eq(new Location(world, -.5, 65.15, 2.5)),
                eq(Component.text("Pot · 1/16", NamedTextColor.GOLD)), anyInt(), eq(0f), anyFloat(),
                eq(Display.Billboard.CENTER));
        when(stored.getAmount()).thenReturn(15);
        Runnable last = schedule();
        when(stored.getAmount()).thenReturn(16);
        last.run();
        verify(sender).destroy(viewer, 41);
        verify(sender).spawnText(same(viewer), eq(42), any(), any(),
                eq(Component.text("Pot · 16/16 · Full", NamedTextColor.GREEN)), anyInt(), eq(0f), anyFloat(), any());
        for (int i = 0; i < 15; i++) labels.refresh();
        verify(sender).destroy(viewer, 42);
        verify(world, never()).getPlayers();
        verify(inventory, never()).setItem(any());
        verify(event, never()).setCancelled(anyBoolean());
    }

    @Test
    void skipsDeniedInteractionsPendingLootAndIncompatibleOrFullStacks() {
        when(event.useItemInHand()).thenReturn(Event.Result.DENY, Event.Result.DEFAULT);
        deposits.onDeposit(event);
        verify(block, never()).getState(false);
        LootTable loot = mock(LootTable.class);
        when(pot.getLootTable()).thenReturn(loot).thenReturn(null);
        deposits.onDeposit(event);
        verify(pot, never()).getInventory();
        when(inventory.getItem()).thenReturn(stored);
        when(offered.isSimilar(stored)).thenReturn(false, true);
        deposits.onDeposit(event);
        when(inventory.getMaxStackSize()).thenReturn(8);
        when(stored.getAmount()).thenReturn(8);
        deposits.onDeposit(event);
        verifyNoInteractions(scheduler, sender);
    }

    @Test
    void requiresAnExactIncreaseOfOneMatchingItem() {
        when(inventory.getItem()).thenReturn(stored);
        when(stored.getAmount()).thenReturn(3);
        Runnable check = schedule();
        check.run();
        when(stored.getAmount()).thenReturn(5, 4);
        check.run();
        when(snapshot.isSimilar(stored)).thenReturn(false);
        check.run();
        verifyNoInteractions(sender);
    }

    @Test
    void rechecksThePlayerChunkAndBlockBeforeReadingTheResult() {
        Runnable check = schedule();
        HologramGroup.GLOBAL.setHidden(viewer, true);
        check.run();
        HologramGroup.GLOBAL.setHidden(viewer, false);
        when(world.isChunkLoaded(-1, 0)).thenReturn(false, true);
        check.run();
        when(viewer.getEyeLocation()).thenReturn(new Location(world, -20, 64, 2), new Location(world, -2, 65, 2));
        check.run();
        BlockState replacement = mock(BlockState.class);
        when(block.getState(false)).thenReturn(replacement, pot);
        check.run();
        when(pot.getLootTable()).thenReturn(mock(LootTable.class));
        check.run();
        verify(inventory).getItem();
        verifyNoInteractions(sender);
    }
}
