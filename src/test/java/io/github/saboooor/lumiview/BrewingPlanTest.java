package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.inventory.BrewerInventory;
import org.bukkit.inventory.BrewingRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.util.RayTraceResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BrewingPlanTest extends ItemComponentFixture {
    private final Server server = mock(Server.class);
    private final BrewingRecipe recipe = mock(BrewingRecipe.class);
    private final RecipeChoice input = mock(RecipeChoice.class);
    private final RecipeChoice reagent = mock(RecipeChoice.class);
    private final ItemStack bottle = mock(ItemStack.class);
    private final ItemStack ingredient = mock(ItemStack.class);
    private final ItemStack sample = mock(ItemStack.class);
    private final ItemStack output = mock(ItemStack.class);

    @BeforeEach
    void setup() {
        when(bottle.getType()).thenReturn(Material.POTION);
        when(bottle.asOne()).thenReturn(bottle);
        when(ingredient.getType()).thenReturn(Material.NETHER_WART);
        when(ingredient.asOne()).thenReturn(sample);
        when(recipe.getInput()).thenReturn(input);
        when(input.test(bottle)).thenReturn(true);
        when(recipe.getIngredient()).thenReturn(reagent);
        when(reagent.test(sample)).thenReturn(true);
        when(recipe.getResult()).thenReturn(output);
        when(output.getType()).thenReturn(Material.POTION);
        when(output.effectiveName()).thenReturn(Component.text("Result"));
        components.when(() -> ItemComponents.brewBase(bottle)).thenReturn("water");
        var brew = new ItemComponents.Brew(List.of(), 1);
        components.when(() -> ItemComponents.brew(output)).thenReturn(brew);
    }

    @ParameterizedTest
    @CsvSource({"POTION,water,NETHER_WART,potion_water_nether_wart",
            "SPLASH_POTION,long_swiftness,DRAGON_BREATH,splash_potion_long_swiftness_dragon_breath",
            "LINGERING_POTION,healing,GLOWSTONE_DUST,lingering_potion_healing_glowstone_dust"})
    void looksUpTheBottleBaseAndReagentTogether(Material type, String base, Material added, String path) {
        when(bottle.getType()).thenReturn(type);
        when(ingredient.getType()).thenReturn(added);
        components.when(() -> ItemComponents.brewBase(bottle)).thenReturn(base);
        var key = NamespacedKey.minecraft("brewing/" + path);
        when(server.getRecipe(key)).thenReturn(recipe).thenReturn(null);
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("Brew · Result", plain.serialize(BrewingPlan.preview(server, bottle, ingredient)));
        assertEquals("No standard mix", plain.serialize(BrewingPlan.preview(server, bottle, ingredient)));
        verify(server, times(2)).getRecipe(key);
        verify(reagent).test(sample);
    }

    @Test
    void skipsReplacementsAndHiddenDetails() {
        components.when(() -> ItemComponents.brewBase(bottle)).thenReturn(null, "water");
        components.when(() -> ItemComponents.hidesName(ingredient)).thenReturn(true, false);
        assertNull(BrewingPlan.preview(server, bottle, ingredient));
        assertNull(BrewingPlan.preview(server, bottle, ingredient));
        verifyNoInteractions(server);
        var changed = mock(ShapedRecipe.class);
        when(server.getRecipe(any())).thenReturn(changed, recipe);
        when(input.test(bottle)).thenReturn(false, true);
        when(reagent.test(sample)).thenReturn(false, true);
        when(output.getType()).thenReturn(Material.APPLE, Material.POTION);
        components.when(() -> ItemComponents.brew(output)).thenReturn(null);
        for (int i = 0; i < 5; i++) assertNull(BrewingPlan.preview(server, bottle, ingredient));
        verify(output, never()).effectiveName();
        components.verify(() -> ItemComponents.brew(output));
    }

    @Test
    void mixedBatchKeepsMenuNumbersAndStopsAtHiddenIngredients() {
        var inventory = mock(BrewerInventory.class);
        when(inventory.getIngredient()).thenReturn(null, ingredient);
        components.when(() -> ItemComponents.hidesName(ingredient)).thenReturn(true, false);
        assertNull(BrewingPlan.batch(server, inventory));
        assertNull(BrewingPlan.batch(server, inventory));
        verify(inventory, never()).getItem(anyInt());
        var hidden = mock(ItemStack.class);
        when(hidden.getType()).thenReturn(Material.SPLASH_POTION);
        when(inventory.getItem(0)).thenReturn(bottle);
        when(inventory.getItem(1)).thenReturn(hidden);
        when(inventory.getItem(2)).thenReturn(bottle);
        when(server.getRecipe(any())).thenReturn(recipe).thenReturn(null);
        var lines = BrewingPlan.batch(server, inventory);
        assertEquals("1 · Result\n3 · No standard mix", PlainTextComponentSerializer.plainText().serialize(lines));
        verify(server, times(2)).getRecipe(any());
        verify(inventory, never()).getFuel();
        verify(inventory, never()).setItem(anyInt(), any());
    }

    @Test
    void recipeNotesRequireTheSettingAndAReadableBookOutsideSpectatorMode() {
        var player = mock(Player.class);
        var inventory = mock(PlayerInventory.class);
        var eye = new Location(mock(World.class), 2, 64, 2);
        when(player.getEyeLocation()).thenReturn(eye);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(ingredient);
        when(ingredient.getType()).thenReturn(Material.WRITABLE_BOOK);
        var block = mock(Block.class);
        when(block.getType()).thenReturn(Material.BREWING_STAND);
        var hit = new RayTraceResult(eye.toVector(), block, BlockFace.UP);
        var labels = mock(ActivityLabels.class);
        var enabled = new BrewingPlan(labels, true);
        try (var sight = mockStatic(Sightline.class); var notes = mockStatic(BrewNotes.class)) {
            sight.when(() -> Sightline.block(player, eye, 6)).thenReturn(hit);
            new BrewingPlan(labels, false).inspect(player, bottle);
            sight.verifyNoInteractions();
            when(player.getGameMode()).thenReturn(org.bukkit.GameMode.SPECTATOR, org.bukkit.GameMode.SURVIVAL);
            components.when(() -> ItemComponents.hidesName(ingredient)).thenReturn(true, false);
            enabled.inspect(player, bottle);
            enabled.inspect(player, bottle);
            notes.verifyNoInteractions();
            enabled.inspect(player, bottle);
            notes.verify(() -> BrewNotes.show(player, bottle));
            verifyNoInteractions(labels);
        }
    }

    @Test
    void aReadableStackSetsTheBottleCountAtAStandWithoutOpeningIt() {
        var player = mock(Player.class);
        var inventory = mock(PlayerInventory.class);
        var eye = new Location(mock(World.class), 2, 64, 2);
        when(player.getEyeLocation()).thenReturn(eye);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(ingredient);
        when(ingredient.getType()).thenReturn(Material.GLASS_BOTTLE);
        when(ingredient.getAmount()).thenReturn(0, 65, 10);
        when(ingredient.getMaxStackSize()).thenReturn(64);
        var block = mock(Block.class);
        when(block.getType()).thenReturn(Material.BREWING_STAND);
        var labels = mock(ActivityLabels.class);
        try (var sight = mockStatic(Sightline.class); var notes = mockStatic(BrewNotes.class)) {
            sight.when(() -> Sightline.block(player, eye, 6)).thenReturn(new RayTraceResult(eye.toVector(), block, BlockFace.UP));
            new BrewingPlan(labels, false).inspect(player, bottle);
            sight.verifyNoInteractions();
            when(player.getGameMode()).thenReturn(org.bukkit.GameMode.SPECTATOR, org.bukkit.GameMode.SURVIVAL);
            components.when(() -> ItemComponents.hidesName(ingredient)).thenReturn(true, false);
            var enabled = new BrewingPlan(labels, true);
            for (int i = 0; i < 4; i++) enabled.inspect(player, bottle);
            notes.verifyNoInteractions();
            enabled.inspect(player, bottle);
            notes.verify(() -> BrewNotes.show(player, bottle, 10));
            verify(block, never()).getState();
            verify(ingredient, never()).setAmount(anyInt());
            verifyNoInteractions(labels);
        }
    }

    @Test
    void inspectsOnlyHandsAndLeavesTheStandClosed() {
        var player = mock(Player.class);
        var inventory = mock(PlayerInventory.class);
        var eye = new Location(mock(World.class), 2, 64, 2);
        when(player.getEyeLocation()).thenReturn(eye);
        when(player.getServer()).thenReturn(server);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(ingredient);
        when(ingredient.getType()).thenReturn(Material.AIR, Material.NETHER_WART);
        when(server.getRecipe(any())).thenReturn(recipe);
        var block = mock(Block.class);
        when(block.getType()).thenReturn(Material.CAULDRON, Material.BREWING_STAND);
        var hit = new RayTraceResult(eye.toVector(), block, BlockFace.UP);
        var labels = mock(ActivityLabels.class);
        var tool = new BrewingPlan(labels, false);
        try (var sight = mockStatic(Sightline.class)) {
            sight.when(() -> Sightline.block(player, eye, 6)).thenReturn(null, hit);
            sight.when(() -> Sightline.label(eye, hit)).thenReturn(eye);
            for (int i = 0; i < 3; i++) tool.inspect(player, bottle);
            verifyNoInteractions(server, labels);
            tool.inspect(player, bottle);
            verify(labels).showPrivateText(eq(player), eq(eye), any(Component.class), eq(100));
            verify(block, never()).getState();
            verify(block, never()).getState(anyBoolean());
        }
    }
}
