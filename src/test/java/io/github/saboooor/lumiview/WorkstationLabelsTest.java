package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.inventory.DoubleChestInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.view.AnvilView;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class WorkstationLabelsTest {
    @Test
    void unchangedSlotsRequireMatchingAmountsAndMetadata() {
        ItemStack previous = item(), current = item();
        var display = new WorkstationLabels.SlotDisplay(20, UUID.randomUUID(), previous);
        when(previous.isSimilar(current)).thenReturn(true);
        when(previous.getAmount()).thenReturn(64);
        when(current.getAmount()).thenReturn(1, 64);
        assertFalse(display.matches(current));
        assertTrue(display.matches(current));
        when(previous.isSimilar(current)).thenReturn(false);
        assertFalse(display.matches(current));
    }

    private ItemStack item() {
        ItemStack stack = mock(ItemStack.class);
        when(stack.isEmpty()).thenReturn(false);
        when(stack.clone()).thenReturn(stack);
        return stack;
    }

    @Test
    void definesLayoutsForAllSupportedWorkstations() {
        assertEquals(10, WorkstationLabels.layoutFor("WORKBENCH").size());
        assertEquals(9, WorkstationLabels.layoutFor("CRAFTER").size());
        assertEquals(3, WorkstationLabels.layoutFor("ANVIL").size());
        assertEquals(2, WorkstationLabels.layoutFor("ENCHANTING").size());
        assertEquals(4, WorkstationLabels.layoutFor("LOOM").size());
        assertEquals(2, WorkstationLabels.layoutFor("STONECUTTER").size());
        assertEquals(3, WorkstationLabels.layoutFor("GRINDSTONE").size());
        assertEquals(4, WorkstationLabels.layoutFor("SMITHING").size());
        assertEquals(3, WorkstationLabels.layoutFor("CARTOGRAPHY").size());
        assertEquals(3, WorkstationLabels.layoutFor("CHEST").size());
        assertEquals(3, WorkstationLabels.layoutFor("ENDER_CHEST").size());
        assertEquals(3, WorkstationLabels.layoutFor("BARREL").size());
        assertEquals(3, WorkstationLabels.layoutFor("SHULKER_BOX").size());
        assertEquals(1, WorkstationLabels.layoutFor("BEACON").size());
        assertTrue(WorkstationLabels.layoutFor("UNKNOWN").isEmpty());
    }

    @ParameterizedTest
    @CsvSource({"5,40,SURVIVAL,false", "39,40,SURVIVAL,false", "40,40,SURVIVAL,true", "42,40,SURVIVAL,true",
            "8,8,SURVIVAL,true", "42,60,SURVIVAL,false", "42,40,CREATIVE,false", "1,2,SURVIVAL,false"})
    void anvilCostColorUsesTheCurrentRepairLimit(int cost, int limit, GameMode mode, boolean tooExpensive) {
        AnvilView view = mock(AnvilView.class);
        Player player = mock(Player.class);
        when(view.getPlayer()).thenReturn(player);
        when(player.getGameMode()).thenReturn(mode);
        when(view.getRepairCost()).thenReturn(cost);
        when(view.getMaximumRepairCost()).thenReturn(limit);

        assertEquals(Component.text(cost + (cost == 1 ? " level" : " levels") + (tooExpensive ? "\nToo expensive" : ""),
                tooExpensive ? NamedTextColor.RED : NamedTextColor.GREEN), WorkstationLabels.statusText(view));
    }

    @Test
    void showsMaterialCostFromTheCurrentAnvilOperationAndDropsItOnRename() {
        var view = mock(AnvilView.class);
        when(view.getMaximumRepairCost()).thenReturn(40);
        when(view.getRepairCost()).thenReturn(4, 1, 1);
        when(view.getRepairItemCountCost()).thenReturn(3, 1, 0);
        assertEquals(Component.text("4 levels · 3 materials", NamedTextColor.GREEN), WorkstationLabels.statusText(view));
        assertEquals(Component.text("1 level · 1 material", NamedTextColor.GREEN), WorkstationLabels.statusText(view));
        assertEquals(Component.text("1 level", NamedTextColor.GREEN), WorkstationLabels.statusText(view));
        verify(view, never()).getTopInventory();
    }

    @Test
    void hidesInactiveAnvilCosts() {
        AnvilView view = mock(AnvilView.class);
        when(view.getRepairCost()).thenReturn(-1, 0);
        assertNull(WorkstationLabels.statusText(view));
        assertNull(WorkstationLabels.statusText(view));
    }

    @Test
    void spawnsFlatCraftingGridAndFloatingResultAndDestroysWhenClosed() {
        PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(20, 21);
        WorkstationLabels labels = new WorkstationLabels(sender);

        World world = mock(World.class);
        Location tableLoc = new Location(world, 6, 64, 12);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        long chunkKey = Chunk.getChunkKey(0, 0);

        Player viewer = mock(Player.class);
        UUID viewerId = UUID.randomUUID();
        when(viewer.getUniqueId()).thenReturn(viewerId);
        when(viewer.isChunkSent(chunkKey)).thenReturn(true);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, 6.5, 65.5, 14.0));
        when(world.getPlayers()).thenReturn(List.of(viewer));

        Inventory inv = mock(Inventory.class);
        when(inv.getSize()).thenReturn(10);
        ItemStack plank = item(), sticks = item();
        when(inv.getItem(1)).thenReturn(plank);
        when(inv.getItem(0)).thenReturn(sticks);

        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(viewerId)).thenReturn(viewer);

            var key = WorkstationLabels.StationKey.forView(tableLoc, "WORKBENCH", viewer);
            labels.refresh(Map.of(key, new WorkstationLabels.OpenStation(inv, "WORKBENCH", null, List.of(viewer))));
            Location expectedInputLoc = new Location(world, 6.5 + (-1 * .22), 64.0 + 1.02, 12.5 + (-1 * .22), 0f, -90f);
            Location expectedResultLoc = new Location(world, 6.5, 64.0 + 1.28, 12.5, 0f, 0f);
            verify(sender).spawnItem(same(viewer), eq(20), any(UUID.class), eq(expectedInputLoc),
                    same(plank), eq(.18f), eq(Display.Billboard.FIXED));
            verify(sender).spawnItem(same(viewer), eq(21), any(UUID.class), eq(expectedResultLoc),
                    same(sticks), eq(.26f), eq(Display.Billboard.CENTER));
            for (int slot = 0; slot < 10; slot++) verify(inv).getItem(slot);
            verify(sender, times(2)).nextEntityId();

            // Closing the crafting table destroys the active station displays.
            labels.refresh(Map.of());
            verify(sender).destroy(same(viewer), eq(20), eq(21));
        }
    }

    @Test
    void samplesPlayersOncePerRefreshAcrossOpenStationsAndClearsDepartures() {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(56);
        var labels = new WorkstationLabels(sender);
        World world = mock(World.class);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        Player viewer = mock(Player.class);
        UUID id = UUID.randomUUID();
        when(viewer.getUniqueId()).thenReturn(id);
        when(viewer.isChunkSent(Chunk.getChunkKey(-1, 0))).thenReturn(true);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, 0, 65, 2), new Location(world, -100, 65, 2));
        when(world.getPlayers()).thenReturn(List.of(viewer));
        var active = new HashMap<WorkstationLabels.StationKey, WorkstationLabels.OpenStation>();
        var inventory = mock(Inventory.class);
        var plank = item();
        when(inventory.getSize()).thenReturn(10);
        when(inventory.getItem(1)).thenReturn(plank);
        for (int i = 0; i < 36; i++) {
            var base = new Location(world, i * 32 - 1, 64, 2);
            active.put(WorkstationLabels.StationKey.forView(base, "WORKBENCH", viewer),
                    new WorkstationLabels.OpenStation(inventory, "WORKBENCH", null, List.of(viewer)));
        }

        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(viewer);
            labels.refresh(active);
            verify(world).getPlayers();
            verify(viewer).getEyeLocation();
            verify(sender).spawnItem(same(viewer), eq(56), any(), any(), same(plank), anyFloat(), any());

            labels.refresh(active);
            verify(world, times(2)).getPlayers();
            verify(viewer, times(2)).getEyeLocation();
            verify(sender).destroy(viewer, 56);
            verify(inventory).getItem(1);
            verify(inventory).getSize();
        }
    }

    @Test
    void personalInventoriesAreExcludedFromPublicActivity() {
        for (String type : List.of("ENDER_CHEST", "PLAYER", "CRAFTING", "CREATIVE")) {
            assertTrue(WorkstationLabels.personal(type));
        }
        for (String type : List.of("CHEST", "HOPPER", "WORKBENCH", "CRAFTER")) {
            assertFalse(WorkstationLabels.personal(type));
        }
    }

    @Test
    void enderChestPreviewsStayPrivateEvenWhenTwoPlayersUseTheSameBlock() {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(70, 71);
        var labels = new WorkstationLabels(sender);
        World world = mock(World.class);
        Location base = new Location(world, 3, 64, 5);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        Player first = mock(Player.class), second = mock(Player.class), nearby = mock(Player.class);
        when(world.getPlayers()).thenReturn(List.of(first, second, nearby));
        for (Player player : List.of(first, second, nearby)) {
            when(player.getUniqueId()).thenReturn(UUID.randomUUID());
            when(player.isChunkSent(Chunk.getChunkKey(0, 0))).thenReturn(true);
            when(player.getEyeLocation()).thenReturn(base);
        }

        Inventory one = mock(Inventory.class), two = mock(Inventory.class);
        ItemStack apple = item(), diamond = item();
        when(one.getSize()).thenReturn(27);
        when(two.getSize()).thenReturn(27);
        when(one.getItem(0)).thenReturn(apple);
        when(two.getItem(0)).thenReturn(diamond);
        var firstKey = WorkstationLabels.StationKey.forView(base, "ENDER_CHEST", first);
        var secondKey = WorkstationLabels.StationKey.forView(base, "ENDER_CHEST", second);
        var firstView = new WorkstationLabels.OpenStation(one, "ENDER_CHEST", null, List.of(first));
        var secondView = new WorkstationLabels.OpenStation(two, "ENDER_CHEST", null, List.of(second));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(first.getUniqueId())).thenReturn(first);
            bukkit.when(() -> Bukkit.getPlayer(second.getUniqueId())).thenReturn(second);
            labels.refresh(Map.of(firstKey, firstView, secondKey, secondView));
            verify(sender).spawnItem(same(first), anyInt(), any(), any(), same(apple), anyFloat(), any());
            verify(sender).spawnItem(same(second), anyInt(), any(), any(), same(diamond), anyFloat(), any());
            verify(sender, times(2)).spawnItem(any(), anyInt(), any(), any(), any(), anyFloat(), any());
            labels.refresh(Map.of(secondKey, secondView));
            verify(sender).destroy(same(first), anyInt());
            verify(sender, never()).destroy(same(second), anyInt());
            verify(world, never()).getPlayers();
            verify(nearby, never()).getEyeLocation();
        }
        assertEquals(WorkstationLabels.StationKey.forView(base, "CHEST", first),
                WorkstationLabels.StationKey.forView(base, "CHEST", second));
    }

    @Test
    void doubleChestOpenersShareVisibilityOnlyWhenBothHalvesMatch() {
        var first = mock(DoubleChestInventory.class);
        var second = mock(DoubleChestInventory.class);
        var left = mock(Inventory.class);
        var right = mock(Inventory.class);
        when(first.getLeftSide()).thenReturn(left);
        when(first.getRightSide()).thenReturn(right);
        when(second.getLeftSide()).thenReturn(left);
        when(second.getRightSide()).thenReturn(right, mock(Inventory.class));
        var open = new WorkstationLabels.OpenStation(first, "CHEST", null, List.of(mock(Player.class)));
        assertTrue(open.sameInventory(second));
        assertFalse(open.sameInventory(second));
    }
}
