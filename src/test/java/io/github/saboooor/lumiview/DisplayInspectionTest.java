package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.datacomponent.item.FoodProperties;
import java.util.List;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class DisplayInspectionTest extends ItemComponentFixture {
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    private final ItemStack wool = mock(ItemStack.class);
    private final ItemStack hidden = mock(ItemStack.class);

    @Test
    void hiddenTippedArrowEffectsAreExcludedFromSupplyCountsAndRestocking() {
        when(hidden.getType()).thenReturn(Material.TIPPED_ARROW);
        when(hidden.getAmount()).thenReturn(1);
        when(hidden.clone()).thenReturn(hidden);
        var display = new PlacedStack(List.of(hidden));
        components.when(() -> ItemComponents.hidesBrew(hidden)).thenReturn(true);
        assertFalse(DisplaySupplies.visible(display));
        assertNull(DisplayInspection.counts(display.items(), inventory));
        assertNull(ShelfSearch.missingPieces(display, inventory));
        verifyNoInteractions(inventory);
        verify(hidden, never()).effectiveName();
    }

    @Test
    void countsExactMatchesOncePerVisibleSampleIncludingTheOffhand() {
        var extra = mock(ItemStack.class);
        var other = mock(ItemStack.class);
        var offhand = mock(ItemStack.class);
        var glass = mock(ItemStack.class);
        when(wool.effectiveName()).thenReturn(Component.text("Curtain wool"));
        when(glass.effectiveName()).thenReturn(Component.text("Glass"));
        when(wool.isSimilar(extra)).thenReturn(true);
        when(wool.isSimilar(offhand)).thenReturn(true);
        when(extra.getAmount()).thenReturn(32);
        when(offhand.getAmount()).thenReturn(15);
        components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
        assertNull(DisplayInspection.counts(List.of(hidden), inventory));
        verifyNoInteractions(inventory);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{extra, null, other, extra});
        when(inventory.getItemInOffHand()).thenReturn(offhand);
        var result = DisplayInspection.counts(List.of(wool, hidden, glass, wool), inventory);
        assertEquals(Component.text("On hand", NamedTextColor.GOLD)
                .append(Component.newline()).append(Component.text("Curtain wool")).append(Component.text(" × 79", NamedTextColor.GREEN))
                .append(Component.text(" · 2 per set", NamedTextColor.GRAY))
                .append(Component.newline()).append(Component.text("Glass")).append(Component.text(" × 0", NamedTextColor.RED)), result);
        verify(inventory).getStorageContents();
        verify(inventory).getItemInOffHand();
        verifyNoMoreInteractions(inventory);
        verify(hidden, never()).effectiveName();
        verify(extra, never()).setAmount(anyInt());
        verify(other, never()).getAmount();
    }

    @Test
    void foodReadingsCompareOneServingPerPositionAndLeaveConcealedDishesOut() {
        var carrot = mock(ItemStack.class);
        var bread = mock(ItemStack.class);
        var golden = mock(FoodProperties.class);
        var loaf = mock(FoodProperties.class);
        when(carrot.effectiveName()).thenReturn(Component.translatable("item.minecraft.golden_carrot"));
        when(bread.effectiveName()).thenReturn(Component.text("Rye"));
        when(golden.nutrition()).thenReturn(6);
        when(golden.saturation()).thenReturn(14.400001f);
        when(loaf.nutrition()).thenReturn(5);
        when(loaf.saturation()).thenReturn(6f);
        components.when(() -> ItemComponents.food(carrot)).thenReturn(golden);
        components.when(() -> ItemComponents.food(bread)).thenReturn(loaf);
        assertNull(DisplayInspection.menu(List.of(hidden)));
        var expected = Component.text("Per item · Food · Saturation", NamedTextColor.GOLD);
        for (var dish : List.of(carrot, bread, carrot)) {
            expected = expected.appendNewline().append(dish.effectiveName())
                    .append(Component.text(dish == carrot ? " · 6" : " · 5", NamedTextColor.GREEN))
                    .append(Component.text(dish == carrot ? " · 14.4" : " · 6.0", NamedTextColor.AQUA));
        }
        assertEquals(expected, DisplayInspection.menu(List.of(carrot, hidden, bread, carrot)));
        verifyNoInteractions(hidden);
        verify(carrot, never()).getItemMeta();
        verify(bread, never()).getAmount();
    }

    @Test
    void onlyPaperAtAVisibleTableCanRequestAPrivateMenuWhenEnabled() {
        var placed = mock(PlacedItems.class);
        var labels = mock(ActivityLabels.class);
        var viewer = mock(Player.class);
        var paper = mock(ItemStack.class);
        var box = mock(Interaction.class);
        var group = mock(PlacedStack.class);
        var item = mock(ItemStack.class);
        var meal = mock(FoodProperties.class);
        var point = new Location(null, 4, 63, 1);
        when(paper.getType()).thenReturn(Material.BOOK, Material.PAPER);
        when(box.getLocation()).thenAnswer(call -> point.clone());
        when(placed.displayAt(box)).thenReturn(group);
        when(group.foods()).thenReturn(true);
        when(group.items()).thenReturn(List.of(item));
        when(item.effectiveName()).thenReturn(Component.text("Apple"));
        var tool = new DisplayInspection(placed, labels, new YamlConfiguration());
        when(viewer.getEyeLocation()).thenReturn(point);
        try (var sight = mockStatic(Sightline.class)) {
            var hit = new RayTraceResult(point.toVector(), box);
            sight.when(() -> Sightline.trace(viewer, point, 6, Interaction.class)).thenReturn(null, hit);
            tool.inspect(viewer, paper);
            tool.inspect(viewer, paper);
            var config = new YamlConfiguration();
            config.set("food-readings", false);
            new DisplayInspection(placed, labels, config).inspect(viewer, paper);
            verify(group, never()).items();
            tool.inspect(viewer, paper);
            verifyNoInteractions(labels);
            components.when(() -> ItemComponents.food(item)).thenReturn(meal);
            tool.inspect(viewer, paper);
            verify(labels).showPrivateText(viewer, point.clone().add(0, 1, 0), DisplayInspection.menu(List.of(item)), 100);
            verify(viewer, never()).getInventory();
            verify(paper, never()).setAmount(anyInt());
            verify(box, never()).remove();
        }
    }

    @Test
    void theTrackListKeepsOrderAndDuplicateSongsButDoesNotCountConcealedDiscs() {
        var first = mock(ItemStack.class);
        var last = mock(ItemStack.class);
        var a = new ItemComponents.Disc(Component.translatable("jukebox_song.minecraft.cat"), 1291, 2);
        var b = new ItemComponents.Disc(Component.text("Custom track"), 600, 15);
        components.when(() -> ItemComponents.disc(first)).thenReturn(a);
        components.when(() -> ItemComponents.disc(last)).thenReturn(b);
        assertNull(DisplayInspection.tracks(List.of(hidden)));
        Component expected = Component.text("Track · Length · Signal", NamedTextColor.GOLD);
        for (var song : List.of(a, a, b)) {
            expected = expected.appendNewline().append(song.description())
                    .append(Component.text(song == a ? " · 1m 5s" : " · 30s", NamedTextColor.AQUA))
                    .append(Component.text(song == a ? " · 2/15" : " · 15/15", NamedTextColor.RED));
        }
        assertEquals(expected, DisplayInspection.tracks(List.of(first, hidden, first, last)));
        assertEquals(Component.text("Disc length · 1m 5s\nComparator output · 2/15", NamedTextColor.RED),
                RedstoneLabels.discSignal(first));
        assertNull(RedstoneLabels.discSignal(hidden));
        verifyNoInteractions(first, last, hidden);
    }

    @Test
    void paperShowsVisibleTracksPrivatelyOnlyWhenRedstoneReadingsAreOn() {
        var placed = mock(PlacedItems.class);
        var labels = mock(ActivityLabels.class);
        var player = mock(Player.class);
        var paper = mock(ItemStack.class);
        var hit = mock(Interaction.class);
        var disc = mock(ItemStack.class);
        var group = mock(PlacedStack.class);
        var world = mock(World.class);
        var origin = new Location(world, 0, 67, 0);
        when(player.getEyeLocation()).thenReturn(origin);
        when(paper.getType()).thenReturn(Material.PAPER);
        when(hit.getLocation()).thenAnswer(call -> origin.clone());
        when(placed.displayAt(hit)).thenReturn(group);
        when(group.discs()).thenReturn(true);
        when(group.items()).thenReturn(List.of(disc));
        try (var sight = mockStatic(Sightline.class)) {
            var target = new RayTraceResult(origin.toVector(), hit);
            sight.when(() -> Sightline.trace(player, origin, 6, Interaction.class)).thenReturn(target);
            var config = new YamlConfiguration();
            config.set("redstone-labels", false);
            new DisplayInspection(placed, labels, config).inspect(player, paper);
            verify(group, never()).items();
            var tool = new DisplayInspection(placed, labels, new YamlConfiguration());
            tool.inspect(player, paper);
            verifyNoInteractions(labels);
            components.when(() -> ItemComponents.disc(disc)).thenReturn(new ItemComponents.Disc(Component.text("Song"), 1800, 5));
            tool.inspect(player, paper);
            verify(labels).showPrivateText(player, origin.clone().add(0, 1, 0), DisplayInspection.tracks(List.of(disc)), 100);
            verify(player, never()).getInventory();
            verifyNoInteractions(disc);
            verify(paper, never()).setAmount(anyInt());
        }
    }

    @Test
    void fullSetsAccountForRepeatedPiecesAndTheScarcestMaterial() {
        var red = mock(ItemStack.class);
        var redStack = mock(ItemStack.class);
        var woolStack = mock(ItemStack.class);
        when(red.effectiveName()).thenReturn(Component.text("Poppy"));
        when(wool.effectiveName()).thenReturn(Component.text("Named poppy"));
        when(red.isSimilar(redStack)).thenReturn(true);
        when(wool.isSimilar(woolStack)).thenReturn(true);
        when(redStack.getAmount()).thenReturn(7, 7, 1);
        when(woolStack.getAmount()).thenReturn(2, 6, 6);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{redStack, woolStack});
        when(inventory.getItemInOffHand()).thenReturn(mock(ItemStack.class));
        var arrangement = List.of(red, wool, red);
        var plain = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText();
        assertEquals("On hand · 2 sets\nPoppy × 7 · 2 per set\nNamed poppy × 2",
                plain.serialize(DisplayInspection.counts(arrangement, inventory)));
        assertTrue(plain.serialize(DisplayInspection.counts(arrangement, inventory)).startsWith("On hand · 3 sets\n"));
        var shortfall = DisplayInspection.counts(arrangement, inventory);
        assertTrue(plain.serialize(shortfall).startsWith("On hand · 0 sets\n"));
        assertTrue(shortfall.children().contains(Component.text(" × 1", NamedTextColor.YELLOW)));
        verify(inventory, times(3)).getStorageContents();
    }

    @Test
    void onlyPaperAndASentVisiblePaletteReadTheViewersInventory() {
        var placed = mock(PlacedItems.class);
        var labels = mock(ActivityLabels.class);
        var tool = new DisplayInspection(placed, labels, new YamlConfiguration());
        var player = mock(Player.class);
        var paper = mock(ItemStack.class);
        var world = mock(World.class);
        var hit = mock(Interaction.class);
        var group = mock(PlacedStack.class);
        when(paper.getType()).thenReturn(Material.MAP, Material.PAPER);
        when(player.getEyeLocation()).thenReturn(new Location(world, 1, 65, 1));
        when(player.getInventory()).thenReturn(inventory);
        when(player.isChunkSent(0L)).thenReturn(false, true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(player.canSee(hit)).thenReturn(false, true);
        when(hit.isTrackedBy(player)).thenReturn(true);
        when(hit.getLocation()).thenReturn(new Location(world, 1, 64, 4));
        when(world.rayTrace(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any()))
                .thenAnswer(call -> {
                    Predicate<Entity> filter = call.getArgument(6);
                    return filter.test(hit) ? new RayTraceResult(new Vector(1, 64, 4), hit) : null;
                });
        when(placed.displayAt(hit)).thenReturn(null, group);
        when(group.showsSupplies()).thenReturn(false, true);
        when(group.items()).thenReturn(List.of(wool));
        when(wool.effectiveName()).thenReturn(Component.text("Wool"));
        for (int i = 0; i < 5; i++) tool.inspect(player, paper);
        verifyNoInteractions(inventory, labels);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[0]);
        when(inventory.getItemInOffHand()).thenReturn(mock(ItemStack.class));
        tool.inspect(player, paper);
        verify(labels).showPrivateText(eq(player), eq(new Location(world, 1, 65, 4)), any(), eq(100));
        verify(paper, never()).setAmount(anyInt());
        verify(hit, never()).remove();
        verify(placed, never()).hoverTarget(any());
    }
}
