package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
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

class MendingReadingTest extends ItemComponentFixture {
    private final ActivityLabels labels = mock(ActivityLabels.class);
    private final World world = mock(World.class);
    private final Player player = mock(Player.class);
    private final ItemStack bottles = mock(ItemStack.class), gear = mock(ItemStack.class);
    private final ItemComponents.Wear wear = new ItemComponents.Wear(50, 250);
    private final SneakInspections tools = new SneakInspections(List.of(new MendingReading(labels)));
    private final PlayerToggleSneakEvent press = new PlayerToggleSneakEvent(player, true);

    @BeforeEach
    void setup() {
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInMainHand()).thenReturn(bottles);
        when(inventory.getItemInOffHand()).thenReturn(gear);
        when(bottles.getType()).thenReturn(Material.EXPERIENCE_BOTTLE);
        when(bottles.getAmount()).thenReturn(3);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getEyeLocation()).thenReturn(new Location(world, 1, 65, 1));
        when(player.isChunkSent(0L)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        var hit = new RayTraceResult(new Vector(1, 65, 4), mock(Block.class), BlockFace.NORTH);
        when(world.rayTraceBlocks(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false))).thenReturn(hit);
        components.when(() -> ItemComponents.mendingWear(gear)).thenReturn(wear);
    }

    @Test
    void checksTheOffhandToolWithoutChangingGearOrThrowingBottles() {
        tools.onSneak(press);
        verify(labels).showPrivateText(player, new Location(world, 1, 65, 3.9), MendingReading.reading(wear, 3), 100);
        verify(bottles, never()).setAmount(anyInt());
        verifyNoInteractions(gear);
        verify(player, never()).giveExp(anyInt());
        assertFalse(press.isCancelled());
    }

    @Test
    void requiresVisibleBottlesMendingWearAndASentTarget() {
        when(bottles.getType()).thenReturn(Material.GLASS_BOTTLE, Material.EXPERIENCE_BOTTLE);
        tools.onSneak(press);
        components.when(() -> ItemComponents.hidesName(bottles)).thenReturn(true, false);
        tools.onSneak(press);
        components.when(() -> ItemComponents.mendingWear(gear)).thenReturn(null, wear);
        tools.onSneak(press);
        when(player.isChunkSent(0L)).thenReturn(false);
        tools.onSneak(press);
        verifyNoInteractions(labels);
    }

    @ParameterizedTest
    @CsvSource({"1,1 XP · 1 bottle", "6,3 XP · 1 bottle", "7,4 XP · 1–2 bottles", "22,11 XP · 1–4 bottles",
            "23,12 XP · 2–4 bottles", "50,25 XP · 3–9 bottles", "2147483647,1073741824 XP · 97612894–357913942 bottles"})
    void roundsUpOddDamageAndWholeBottles(int damage, String range) {
        var text = MendingReading.reading(new ItemComponents.Wear(damage, Integer.MAX_VALUE), 2);
        assertEquals("Mending · " + damage + " to repair\nIf all XP goes here\n" + range + "\nHeld × 2 · 6–22 XP",
                PlainTextComponentSerializer.plainText().serialize(text));
    }

    @Test
    void distinguishesGuaranteedPossibleAndInsufficientStacks() {
        assertEquals(NamedTextColor.GREEN, MendingReading.reading(wear, 9).children().getLast().color());
        assertEquals(NamedTextColor.YELLOW, MendingReading.reading(wear, 8).children().getLast().color());
        assertEquals(NamedTextColor.YELLOW, MendingReading.reading(wear, 3).children().getLast().color());
        assertEquals(NamedTextColor.RED, MendingReading.reading(wear, 2).children().getLast().color());
    }
}
