package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.datacomponent.item.FoodProperties;
import java.util.List;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Cake;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class FoodReadingTest extends ItemComponentFixture {
    private final ActivityLabels labels = mock(ActivityLabels.class);
    private final FoodProperties food = mock(FoodProperties.class);
    private final World world = mock(World.class);
    private final Block target = mock(Block.class);
    private final Player player = mock(Player.class);
    private final ItemStack dish = mock(ItemStack.class), paper = mock(ItemStack.class);
    private final SneakInspections tools = new SneakInspections(List.of(new FoodReading(labels)));
    private final PlayerToggleSneakEvent press = new PlayerToggleSneakEvent(player, true);

    @BeforeEach
    void setup() {
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInMainHand()).thenReturn(dish);
        when(inventory.getItemInOffHand()).thenReturn(paper);
        when(dish.getType()).thenReturn(Material.BREAD);
        when(dish.getAmount()).thenReturn(32);
        when(paper.getType()).thenReturn(Material.PAPER);
        when(food.nutrition()).thenReturn(5);
        when(food.saturation()).thenReturn(6f);
        when(player.getFoodLevel()).thenReturn(18);
        when(player.getSaturation()).thenReturn(3.5f);
        when(player.getEyeLocation()).thenReturn(new Location(world, 1, 65, 1));
        when(player.isChunkSent(0L)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        var point = new RayTraceResult(new Vector(1, 65, 4), target, BlockFace.NORTH);
        when(world.rayTraceBlocks(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false))).thenReturn(point);
    }

    @ParameterizedTest
    @CsvSource({"CAKE,0,7 slices", "CAKE,3,4 slices", "CAKE,6,1 slice", "CANDLE_CAKE,0,7 slices", "RED_CANDLE_CAKE,0,7 slices"})
    void paperCountsServingsAndPreviewsOneBiteEvenWithTabletopPlacementOff(Material type, int bites, String count) {
        var config = new YamlConfiguration();
        var inspection = new DisplayInspection(null, labels, config);
        when(target.getType()).thenReturn(type);
        if (type == Material.CAKE) {
            var cake = mock(Cake.class);
            when(cake.getMaximumBites()).thenReturn(6);
            when(cake.getBites()).thenReturn(bites);
            when(target.getBlockData()).thenReturn(cake);
        } else when(target.getBlockData()).thenReturn(mock(org.bukkit.block.data.Lightable.class));
        inspection.inspect(player, paper);
        String expected = "Cake · " + count + " left\nFood · 18 → 20/20\nSaturation · 3.5 → 3.9";
        verify(labels).showPrivateText(eq(player), eq(Sightline.label(new Location(world, 1, 65, 4), BlockFace.NORTH)),
                argThat(text -> PlainTextComponentSerializer.plainText().serialize(text).equals(expected)), eq(100));
        config.set("food-readings", false);
        inspection.inspect(player, paper);
        config.set("food-readings", true);
        when(target.getType()).thenReturn(Material.CANDLE);
        inspection.inspect(player, paper);
        verifyNoMoreInteractions(labels);
        verify(target, never()).setBlockData(any());
        verify(player, never()).setFoodLevel(anyInt());
        verify(player, never()).setSaturation(anyFloat());
    }

    @ParameterizedTest
    @CsvSource({"18,3.5,5,6,20,9.5", "6,6,6,14.4,12,12.0", "19,19,4,9.6,20,20.0",
            "0,0,1,0.6,1,0.6", "4,3.8,0,-4,4,0.0", "15,1,2147483647,2,20,3.0"})
    void capsEachMeterAtItsOwnLimit(int level, float saturation, int hunger, float bonus, int after, float stored) {
        when(food.nutrition()).thenReturn(hunger);
        when(food.saturation()).thenReturn(bonus);
        String text = PlainTextComponentSerializer.plainText().serialize(FoodReading.estimate(food, level, saturation));
        assertEquals("Food · " + level + " → " + after + "/20\nSaturation · " + saturation + " → " + stored, text);
    }

    @Test
    void fullHungerOnlyPreviewsAConsumableWithAlwaysEat() {
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("Full · 20/20 food\nSaturation · 1.8", plain.serialize(FoodReading.estimate(food, 20, 1.79999f)));
        when(food.canAlwaysEat()).thenReturn(true);
        assertEquals("Food · 20 → 20/20\nSaturation · 1.8 → 7.8", plain.serialize(FoodReading.estimate(food, 20, 1.8f)));
    }

    @Test
    void privatelyPreviewsOnePortionWithoutChangingInventoryOrHunger() {
        components.when(() -> ItemComponents.food(dish)).thenReturn(food);
        tools.onSneak(press);
        var expected = FoodReading.estimate(food, 18, 3.5f);
        verify(labels).showPrivateText(eq(player), eq(Sightline.label(new Location(world, 1, 65, 4), BlockFace.NORTH)),
                eq(expected), eq(80));
        verifyNoMoreInteractions(labels);
        verify(dish, never()).setAmount(anyInt());
        verify(paper, never()).setAmount(anyInt());
        verify(player, never()).setFoodLevel(anyInt());
        verify(player, never()).setSaturation(anyFloat());
    }

    @ParameterizedTest
    @EnumSource(value = Material.class, names = {"PAPER", "WRITABLE_BOOK", "COMPASS", "RECOVERY_COMPASS",
            "FIREWORK_ROCKET", "FIREWORK_STAR", "GLOW_INK_SAC", "NETHERITE_UPGRADE_SMITHING_TEMPLATE", "CRAFTING_TABLE",
            "MAP", "FILLED_MAP", "SPYGLASS", "BUNDLE", "GREEN_BUNDLE", "SHULKER_BOX", "GRAY_SHULKER_BOX"})
    void customFoodsKeepTheirOtherPaperGestures(Material type) {
        when(dish.getType()).thenReturn(type);
        tools.onSneak(press);
        components.verifyNoInteractions();
        verifyNoInteractions(labels);
    }

    @Test
    void requiresPaperVisibleFoodAndASentSurface() {
        when(paper.getType()).thenReturn(Material.MAP, Material.PAPER);
        tools.onSneak(press);
        components.verifyNoInteractions();
        tools.onSneak(press);
        verify(player, never()).getEyeLocation();
        components.when(() -> ItemComponents.food(dish)).thenReturn(food);
        when(player.isChunkSent(0L)).thenReturn(false);
        tools.onSneak(press);
        verify(player, never()).getFoodLevel();
        verifyNoInteractions(labels);
    }
}
