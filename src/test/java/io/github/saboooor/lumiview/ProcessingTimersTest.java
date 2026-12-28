package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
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
import org.bukkit.inventory.BrewerInventory;
import org.bukkit.inventory.FurnaceInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class ProcessingTimersTest extends ItemComponentFixture {
    private final LumiViewPlugin plugin = mock(LumiViewPlugin.class);
    private final ActivityLabels labels = mock(ActivityLabels.class);
    private final ProcessingTimers timers = new ProcessingTimers(plugin, labels, true, true);
    private final World world = mock(World.class);
    private final Block block = mock(Block.class);
    private final Player player = mock(Player.class);
    private final ItemStack offhand = mock(ItemStack.class);
    private final PlayerInteractEvent click = mock(PlayerInteractEvent.class);
    private final Location key = new Location(world, 32, 70, -1);

    @BeforeEach
    void setup() {
        when(world.isChunkLoaded(2, -1)).thenReturn(true);
        when(block.getLocation()).thenAnswer(call -> key.clone());
        when(block.getType()).thenReturn(Material.FURNACE);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(offhand);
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
        verify(furnace, never()).getSnapshotInventory();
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
    void paperAddsAnInputBatchEstimateWithoutOpeningStorageOrCountingQueuedFuel() {
        var furnace = mock(Furnace.class);
        var inventory = mock(FurnaceInventory.class);
        var input = mock(ItemStack.class);
        when(offhand.getType()).thenReturn(Material.PAPER);
        when(block.getState(false)).thenReturn(furnace);
        when(furnace.isLocked()).thenReturn(true, false);
        when(furnace.getCookTimeTotal()).thenReturn(200);
        when(furnace.getCookTime()).thenReturn((short) 50);
        when(furnace.getBurnTime()).thenReturn((short) 1551);
        when(furnace.getSnapshotInventory()).thenReturn(inventory);
        when(inventory.getSmelting()).thenReturn(input);
        when(input.getAmount()).thenReturn(10);
        timers.onInspect(click);
        verifyNoInteractions(labels);
        verify(furnace, never()).getSnapshotInventory();
        timers.onInspect(click);
        var expected = Component.text("Cooking · 8s\nBurn · 1m 18s", NamedTextColor.GOLD)
                .appendNewline().append(Component.text("Batch · 10 in 1m 38s", NamedTextColor.WHITE))
                .appendNewline().append(Component.text("This burn · 8/10", NamedTextColor.YELLOW));
        verify(labels).showPrivateText(same(player), eq(key.clone().add(.5, 1.25, .5)), eq(expected), eq(100));
        verify(inventory).getSmelting();
        verifyNoMoreInteractions(inventory);
        verify(input, never()).setAmount(anyInt());
        verify(offhand, never()).setAmount(anyInt());
        verify(click, never()).setCancelled(anyBoolean());
    }

    @ParameterizedTest
    @CsvSource({"200,199,1,64,0", "200,199,2,64,1", "200,1,1600,10,8", "100,1,800,10,8",
            "100,50,250,6,2", "100,50,251,6,3", "125,20,980,8,7", "125,20,981,8,8", "2,1,32767,4,4"})
    void countsCompletionsOnTheCurrentBurnOnly(int total, int progress, int burn, int count, int expected) {
        var furnace = mock(Furnace.class);
        var inventory = mock(FurnaceInventory.class);
        var input = mock(ItemStack.class);
        when(furnace.getCookTimeTotal()).thenReturn(total);
        when(furnace.getCookTime()).thenReturn((short) progress);
        when(furnace.getBurnTime()).thenReturn((short) burn);
        when(furnace.getSnapshotInventory()).thenReturn(inventory);
        when(inventory.getSmelting()).thenReturn(input);
        when(input.getAmount()).thenReturn(count);
        Component result = ProcessingTimers.cookingTime(furnace, true);
        assertEquals(Component.text("This burn · " + expected + "/" + count,
                expected == count ? NamedTextColor.GREEN : NamedTextColor.YELLOW), result.children().getLast());
    }

    @Test
    void batchSkipsIdleMissingEmptyAndHiddenInputsAndUsesLongDurationsForSlowRecipes() {
        var furnace = mock(Furnace.class);
        var inventory = mock(FurnaceInventory.class);
        var input = mock(ItemStack.class);
        when(furnace.getBurnTime()).thenReturn((short) 10);
        when(furnace.getCookTime()).thenReturn((short) 0, (short) 1);
        when(furnace.getCookTimeTotal()).thenReturn(Integer.MAX_VALUE);
        when(furnace.getSnapshotInventory()).thenReturn(inventory);
        when(inventory.getSmelting()).thenReturn(null, input);
        when(input.isEmpty()).thenReturn(true, false);
        when(input.getAmount()).thenReturn(64);
        components.when(() -> ItemComponents.hidesName(input)).thenReturn(true, false);
        assertEquals(Component.text("Burn · 1s", NamedTextColor.GOLD), ProcessingTimers.cookingTime(furnace, true));
        verify(furnace, never()).getSnapshotInventory();
        Component ordinary = ProcessingTimers.cookingTime(furnace, false);
        for (int i = 0; i < 3; i++) assertEquals(ordinary, ProcessingTimers.cookingTime(furnace, true));
        verify(input, never()).getAmount();
        Component visible = ProcessingTimers.cookingTime(furnace, true);
        assertTrue(PlainTextComponentSerializer.plainText().serialize(visible)
                .contains("Batch · 64 in " + ActivityLabels.duration(64L * Integer.MAX_VALUE - 1)));
    }

    @Test
    void paperChecksAnUnlockedBatchBeforeFuelAndWhileBrewing() {
        var stand = mock(BrewingStand.class);
        var slots = mock(BrewerInventory.class);
        var server = mock(org.bukkit.Server.class);
        when(player.getServer()).thenReturn(server);
        when(block.getType()).thenReturn(Material.BREWING_STAND);
        when(block.getState(false)).thenReturn(stand);
        when(offhand.getType()).thenReturn(Material.PAPER);
        when(stand.isLocked()).thenReturn(true, false);
        when(stand.getSnapshotInventory()).thenReturn(slots);
        when(stand.getBrewingTime()).thenReturn(0, 0, 40);
        when(stand.getFuelLevel()).thenReturn(0, 19);
        var line = Component.text("2 · Awkward Potion");
        try (var brews = mockStatic(BrewingPlan.class)) {
            brews.when(() -> BrewingPlan.batch(server, slots)).thenReturn(null, line);
            timers.onInspect(click);
            verify(stand, never()).getSnapshotInventory();
            timers.onInspect(click);
            verifyNoInteractions(labels);
            timers.onInspect(click);
            timers.onInspect(click);
            var idle = Component.text("Idle\nFuel · 0", NamedTextColor.LIGHT_PURPLE);
            var active = Component.text("Brewing · 2s\nFuel · 19", NamedTextColor.LIGHT_PURPLE);
            verify(labels).showPrivateText(same(player), any(), eq(idle.appendNewline().append(line)), eq(100));
            verify(labels).showPrivateText(same(player), any(), eq(active.appendNewline().append(line)), eq(100));
            verify(stand, never()).getInventory();
        }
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
        verify(stand, never()).getSnapshotInventory();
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
        components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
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
