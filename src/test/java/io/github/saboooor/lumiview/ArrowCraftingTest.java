package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ComplexRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.util.RayTraceResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

class ArrowCraftingTest extends ItemComponentFixture {
    private final Player player = mock(Player.class);
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    private final Server server = mock(Server.class);
    private final World world = mock(World.class);
    private final ComplexRecipe recipe = mock(ComplexRecipe.class);
    private final ItemStack potion = mock(ItemStack.class);
    private final ItemStack arrow = mock(ItemStack.class);
    private final ItemStack single = mock(ItemStack.class);
    private final ItemStack output = mock(ItemStack.class);

    @BeforeEach
    void setup() {
        when(player.getWorld()).thenReturn(world);
        when(player.getServer()).thenReturn(server);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(arrow);
        when(arrow.getType()).thenReturn(Material.ARROW);
        when(arrow.asOne()).thenReturn(single);
        when(potion.getType()).thenReturn(Material.LINGERING_POTION);
        when(potion.asOne()).thenReturn(potion);
        when(player.hasDiscoveredRecipe(Material.TIPPED_ARROW.getKey())).thenReturn(true);
        when(server.getCraftingRecipe(any(), eq(world))).thenReturn(recipe);
        when(recipe.getKey()).thenReturn(Material.TIPPED_ARROW.getKey());
        when(recipe.getResult()).thenReturn(output);
        when(output.getType()).thenReturn(Material.TIPPED_ARROW);
        when(output.getAmount()).thenReturn(8);
        var brew = new ItemComponents.Brew(List.of(), .125f);
        components.when(() -> ItemComponents.brew(potion, output)).thenReturn(brew);
    }

    @ParameterizedTest
    @CsvSource({"1,0,1,Need 7", "4,3,7,Need 1", "1,7,8,Ready", "32,64,96,Ready"})
    void gridHasOnePotionAndEightArrowsAndTheCountIncludesOnlyExactMatches(int held, int extra, long total, String status) {
        var same = mock(ItemStack.class);
        var other = mock(ItemStack.class);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{potion, same, null, other});
        when(arrow.isSimilar(same)).thenReturn(true);
        when(arrow.getAmount()).thenReturn(held);
        when(same.getAmount()).thenReturn(extra);
        var line = ArrowCrafting.preview(player, potion, arrow);
        assertEquals("Tipped arrows × 8\neffect.none\nSurround potion with 8 arrows\nMatching × " + total + " · " + status,
                PlainTextComponentSerializer.plainText().serialize(line));
        var grid = ArgumentCaptor.forClass(ItemStack[].class);
        verify(server).getCraftingRecipe(grid.capture(), eq(world));
        assertEquals(9, grid.getValue().length);
        for (int i = 0; i < 9; i++) assertSame(i == 4 ? potion : single, grid.getValue()[i]);
        verify(other, never()).getAmount();
        verify(arrow, never()).setAmount(anyInt());
        verify(potion, never()).setAmount(anyInt());
    }

    @Test
    void absentReplacedAndHiddenResultsSkipSupplyCounts() {
        var changed = mock(ShapedRecipe.class);
        when(server.getCraftingRecipe(any(), eq(world))).thenReturn(null, changed, recipe);
        when(recipe.getKey()).thenReturn(Material.ARROW.getKey(), Material.TIPPED_ARROW.getKey());
        when(output.getType()).thenReturn(Material.ARROW, Material.TIPPED_ARROW);
        components.when(() -> ItemComponents.brew(potion, output)).thenReturn(null);
        for (int i = 0; i < 5; i++) assertNull(ArrowCrafting.preview(player, potion, arrow));
        components.verify(() -> ItemComponents.brew(potion, output));
        verify(inventory, never()).getStorageContents();
    }

    @Test
    void offhandArrowAndVisiblePotionAtACraftingTableAreRequired() {
        var eye = new Location(world, 0, 62, 1);
        when(player.getEyeLocation()).thenReturn(eye);
        var block = mock(Block.class);
        when(block.getType()).thenReturn(Material.FLETCHING_TABLE, Material.CRAFTING_TABLE);
        var hit = new RayTraceResult(eye.toVector(), block, BlockFace.UP);
        var labels = mock(ActivityLabels.class);
        var tool = new ArrowCrafting(labels);
        when(arrow.getType()).thenReturn(Material.SPECTRAL_ARROW, Material.ARROW);
        components.when(() -> ItemComponents.hidesBrew(potion)).thenReturn(true, false);
        components.when(() -> ItemComponents.hidesName(arrow)).thenReturn(true, false);
        try (var sight = mockStatic(Sightline.class)) {
            sight.when(() -> Sightline.block(player, eye, 6)).thenReturn(null, hit);
            sight.when(() -> Sightline.label(eye, hit)).thenReturn(eye);
            for (int i = 0; i < 5; i++) tool.inspect(player, potion);
            verifyNoInteractions(labels, server);
            when(inventory.getStorageContents()).thenReturn(new ItemStack[0]);
            tool.inspect(player, potion);
            verify(labels).showPrivateText(eq(player), eq(eye), any(Component.class), eq(100));
        }
    }
}
