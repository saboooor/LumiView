package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BrewingStand;
import org.bukkit.block.Campfire;
import org.bukkit.block.Furnace;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ProcessingTimersTest {
    private final LumiViewPlugin plugin = mock(LumiViewPlugin.class);
    private final ActivityLabels labels = mock(ActivityLabels.class);
    private final ProcessingTimers timers = new ProcessingTimers(plugin, labels, true, true);
    private final World world = mock(World.class);
    private final Block block = mock(Block.class);
    private final Player player = mock(Player.class);
    private final PlayerInteractEvent click = mock(PlayerInteractEvent.class);
    private final Location key = new Location(world, 32, 70, -1);

    @BeforeEach
    void setup() {
        when(world.isChunkLoaded(2, -1)).thenReturn(true);
        when(block.getLocation()).thenAnswer(call -> key.clone());
        when(block.getType()).thenReturn(Material.FURNACE);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.isSneaking()).thenReturn(true);
        when(player.isOnline()).thenReturn(true);
        when(player.getWorld()).thenReturn(world);
        when(player.isChunkSent(Chunk.getChunkKey(2, -1))).thenReturn(true);
        when(player.getEyeLocation()).thenReturn(key.clone().add(1, 1, 2));
        when(click.getPlayer()).thenReturn(player);
        when(click.getMaterial()).thenReturn(Material.CLOCK);
        when(click.getHand()).thenReturn(EquipmentSlot.HAND);
        when(click.getAction()).thenReturn(Action.RIGHT_CLICK_BLOCK);
        when(click.getClickedBlock()).thenReturn(block);
    }

    @AfterEach
    void cleanup() { HologramGroup.clear(); }

    @ParameterizedTest
    @EnumSource(value = Material.class, names = {"FURNACE", "BLAST_FURNACE", "SMOKER"})
    void reportsRemainingRecipeTimeAndCurrentBurnWithoutOpeningTheInventory(Material material) {
        Furnace furnace = mock(Furnace.class);
        when(block.getType()).thenReturn(material);
        when(block.getState(false)).thenReturn(furnace);
        when(furnace.getCookTimeTotal()).thenReturn(125);
        when(furnace.getCookTime()).thenReturn((short) 64);
        when(furnace.getBurnTime()).thenReturn((short) 1201);
        timers.onInspect(click);
        verify(labels).showPrivateText(same(player), eq(key.clone().add(.5, 1.25, .5)),
                eq(Component.text("Cooking · 4s\nBurn · 1m 1s", NamedTextColor.GOLD)), eq(40));
        verify(furnace, never()).getInventory();
        verify(click, never()).setCancelled(anyBoolean());
    }

    @Test
    void idleBurnShowsOnlyTimeOnTheCurrentFuelAndCoolingGivesNoEstimate() {
        Furnace furnace = mock(Furnace.class);
        when(block.getState(false)).thenReturn(furnace);
        when(furnace.getBurnTime()).thenReturn((short) 20, (short) 0);
        when(furnace.getCookTime()).thenReturn((short) 0, (short) 47);
        when(furnace.getCookTimeTotal()).thenReturn(200);
        timers.onInspect(click);
        timers.onInspect(click);
        verify(labels).showPrivateText(same(player), any(), eq(Component.text("Burn · 1s", NamedTextColor.GOLD)), eq(40));
        verifyNoMoreInteractions(labels);
    }

    @Test
    void reportsBrewingTimeAndFuelOnlyForAnActiveUnlockedStand() {
        BrewingStand stand = mock(BrewingStand.class);
        when(block.getType()).thenReturn(Material.BREWING_STAND);
        when(block.getState(false)).thenReturn(stand);
        when(stand.isLocked()).thenReturn(true, false);
        when(stand.getBrewingTime()).thenReturn(0, 41);
        when(stand.getFuelLevel()).thenReturn(8);
        timers.onInspect(click);
        verify(stand, never()).getBrewingTime();
        timers.onInspect(click);
        verifyNoInteractions(labels);
        timers.onInspect(click);
        verify(labels).showPrivateText(same(player), any(),
                eq(Component.text("Brewing · 3s\nFuel · 8", NamedTextColor.LIGHT_PURPLE)), eq(40));
        verify(stand, never()).getInventory();
    }

    @Test
    void campfireReadingSkipsUnlitEmptyAndDisabledSlots() {
        var fire = mock(Campfire.class);
        var data = mock(org.bukkit.block.data.type.Campfire.class);
        when(block.getType()).thenReturn(Material.CAMPFIRE);
        when(block.getState(false)).thenReturn(fire);
        when(fire.getBlockData()).thenReturn(data);
        when(fire.getSize()).thenReturn(4);
        when(fire.getItem(1)).thenReturn(mock(ItemStack.class));
        when(fire.getCookTimeTotal(1)).thenReturn(600);
        when(fire.isCookingDisabled(1)).thenReturn(true);
        timers.onInspect(click);
        verify(fire, never()).getItem(anyInt());
        when(data.isLit()).thenReturn(true);
        timers.onInspect(click);
        verifyNoInteractions(labels);
    }

    @ParameterizedTest
    @EnumSource(value = Material.class, names = {"CAMPFIRE", "SOUL_CAMPFIRE"})
    void campfireClockNamesVisibleDishesAndUsesEachRecipeTime(Material type) {
        var fire = mock(Campfire.class);
        var data = mock(org.bukkit.block.data.type.Campfire.class);
        when(block.getType()).thenReturn(type);
        when(block.getState(false)).thenReturn(fire);
        when(fire.getBlockData()).thenReturn(data);
        when(data.isLit()).thenReturn(true);
        when(fire.getSize()).thenReturn(4);
        ItemStack first = mock(ItemStack.class), second = mock(ItemStack.class), hidden = mock(ItemStack.class);
        when(fire.getItem(0)).thenReturn(first);
        when(fire.getCookTimeTotal(0)).thenReturn(400);
        when(fire.getCookTime(0)).thenReturn(359);
        Component name = Component.text("Dinner", NamedTextColor.GOLD);
        when(first.effectiveName()).thenReturn(name);
        when(fire.getItem(1)).thenReturn(hidden);
        when(fire.getCookTimeTotal(1)).thenReturn(600);
        var meta = mock(ItemMeta.class);
        when(hidden.hasItemMeta()).thenReturn(true);
        when(hidden.getItemMeta()).thenReturn(meta);
        when(meta.isHideTooltip()).thenReturn(true);
        when(fire.getItem(3)).thenReturn(second);
        when(fire.getCookTimeTotal(3)).thenReturn(120);
        when(fire.getCookTime(3)).thenReturn(121);
        Component fish = Component.translatable("item.minecraft.cod");
        when(second.effectiveName()).thenReturn(fish);
        new ProcessingTimers(plugin, labels, false, false).onInspect(click);
        var expected = Component.empty().append(name).append(Component.text(" · 3s", NamedTextColor.GOLD))
                .append(Component.newline()).append(fish).append(Component.text(" · Ready", NamedTextColor.GREEN));
        verify(labels).showPrivateText(same(player), eq(key.clone().add(.5, 1.25, .5)), eq(expected), eq(40));
        verify(hidden, never()).effectiveName();
        verify(click, never()).setCancelled(anyBoolean());
    }

    @Test
    void blockedDisabledAndUnrelatedClicksNeverReadTheBlockEntity() {
        when(click.getHand()).thenReturn(EquipmentSlot.OFF_HAND, EquipmentSlot.HAND);
        timers.onInspect(click);
        when(player.isSneaking()).thenReturn(false, true);
        timers.onInspect(click);
        when(click.getMaterial()).thenReturn(Material.COMPASS, Material.CLOCK);
        timers.onInspect(click);
        when(click.useInteractedBlock()).thenReturn(Event.Result.DENY, Event.Result.DEFAULT);
        timers.onInspect(click);
        when(click.useItemInHand()).thenReturn(Event.Result.DENY, Event.Result.DEFAULT);
        timers.onInspect(click);
        when(plugin.isContainerCheck(click)).thenReturn(true, false);
        timers.onInspect(click);
        new ProcessingTimers(plugin, labels, false, true).onInspect(click);
        when(block.getType()).thenReturn(Material.BREWING_STAND);
        new ProcessingTimers(plugin, labels, true, false).onInspect(click);
        HologramGroup.ACTIVITY.setHidden(player, true);
        timers.onInspect(click);
        HologramGroup.ACTIVITY.setHidden(player, false);
        when(player.isChunkSent(anyLong())).thenReturn(false);
        timers.onInspect(click);
        verify(block, never()).getState(anyBoolean());
        verifyNoInteractions(labels);
    }
}
