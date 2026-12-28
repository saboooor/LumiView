package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import net.kyori.adventure.text.Component;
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
import org.mockito.ArgumentCaptor;

class ProjectileReadingTest extends ItemComponentFixture {
    private final Player player = mock(Player.class);
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    private final ItemStack held = mock(ItemStack.class);
    private final ItemStack paper = mock(ItemStack.class);
    private final SneakInspections tools = new SneakInspections(List.of(new ProjectileReading()));

    @BeforeEach
    void setup() {
        when(player.getInventory()).thenReturn(inventory);
        when(player.getUniqueId()).thenReturn(java.util.UUID.randomUUID());
        when(inventory.getItemInMainHand()).thenReturn(held);
        when(inventory.getItemInOffHand()).thenReturn(paper);
        when(paper.getType()).thenReturn(Material.PAPER);
        when(held.getType()).thenReturn(Material.TRIDENT);
    }

    private String read() {
        tools.onSneak(new PlayerToggleSneakEvent(player, true));
        var text = ArgumentCaptor.forClass(Component.class);
        verify(player).sendActionBar(text.capture());
        return PlainTextComponentSerializer.plainText().serialize(text.getValue());
    }

    @ParameterizedTest
    @CsvSource({"false,false,Need water or rain", "true,false,Spin ready", "false,true,Spin ready", "true,true,Spin ready"})
    void riptideChecksThePlayersLocalConditions(boolean water, boolean rain, String status) {
        components.when(() -> ItemComponents.trident(held)).thenReturn(new ProjectileReading.Trident(2, 3, 0, false));
        when(player.isInWater()).thenReturn(water);
        when(player.isInRain()).thenReturn(rain);
        assertEquals("Riptide 3 · " + status + " · 2 durability", read());
        if (water) verify(player, never()).isInRain();
        verify(player, never()).getWorld();
        verify(held, never()).setAmount(anyInt());
    }

    @ParameterizedTest
    @CsvSource({"0,0,Repair first", "1,0,Repair first", "1,20,Repair first", "10,21,Cooldown 2s", "10,1,Cooldown 1s"})
    void checkBreakageAndCustomCooldownBeforeTheWeather(int left, int ticks, String status) {
        components.when(() -> ItemComponents.trident(held)).thenReturn(new ProjectileReading.Trident(left, 2, 0, false));
        when(player.getCooldown(held)).thenReturn(ticks);
        assertEquals("Riptide 2 · " + status + " · " + left + " durability", read());
        verify(player, never()).isInWater();
        verify(player, never()).isInRain();
        verify(player, never()).getCooldown(Material.TRIDENT);
    }

    @Test
    void ordinaryThrowsRemindThePlayerToRetrieveTheTrident() {
        components.when(() -> ItemComponents.trident(held)).thenReturn(new ProjectileReading.Trident(250, 0, 0, false));
        assertEquals("Throw ready · No Loyalty · 250 durability", read());
        verify(player, never()).isInWater();
        verify(player, never()).isInRain();
    }

    @Test
    void unbreakableItemsCanCarryLoyaltyWithoutADurabilityCount() {
        components.when(() -> ItemComponents.trident(held)).thenReturn(new ProjectileReading.Trident(null, 0, 3, false));
        assertEquals("Throw ready · Loyalty 3 · Unbreakable", read());
    }

    @Test
    void aTridentWithAnOffhandRodExplainsWhyItCannotChannelBeforeTracing() {
        when(paper.getType()).thenReturn(Material.WEATHERED_LIGHTNING_ROD);
        components.when(() -> ItemComponents.lightningRod(paper)).thenReturn(true);
        components.when(() -> ItemComponents.trident(held)).thenReturn(
                new ProjectileReading.Trident(12, 0, 0, false),
                new ProjectileReading.Trident(12, 2, 0, false),
                new ProjectileReading.Trident(1, 0, 0, true),
                new ProjectileReading.Trident(12, 0, 0, true));
        when(player.getCooldown(held)).thenReturn(21);
        for (String message : List.of("Need Channeling", "Riptide prevents throws", "Repair first", "Cooldown 2s")) {
            clearInvocations(player);
            assertEquals(message, read());
            verify(player, never()).getEyeLocation();
        }
    }

    @ParameterizedTest
    @CsvSource({
        "true,true,15,Thunderstorm,Rod has sky",
        "true,true,14,Thunderstorm,Rod needs sky",
        "true,false,0,Need thunder,Rod needs sky",
        "false,true,15,Need thunder,Rod has sky",
        "false,false,15,Need thunder,Rod has sky"
    })
    void channelingChecksTheRodsOwnSkyLightAndBothWeatherFlags(boolean wet, boolean thunder, int sky,
                                                               String weather, String exposure) {
        var world = mock(World.class);
        var rod = mock(Block.class);
        when(paper.getType()).thenReturn(Material.LIGHTNING_ROD);
        components.when(() -> ItemComponents.lightningRod(paper)).thenReturn(true);
        components.when(() -> ItemComponents.trident(held)).thenReturn(new ProjectileReading.Trident(54, 0, 3, true));
        when(rod.getType()).thenReturn(Material.OXIDIZED_LIGHTNING_ROD);
        components.when(() -> ItemComponents.rodBlock(Material.OXIDIZED_LIGHTNING_ROD)).thenReturn(true);
        when(rod.getLightFromSky()).thenReturn((byte) sky);
        when(player.getEyeLocation()).thenReturn(new Location(world, 4, 66, 1));
        when(player.isChunkSent(0L)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.hasSkyLight()).thenReturn(true);
        when(world.hasStorm()).thenReturn(wet);
        when(world.isThundering()).thenReturn(thunder);
        when(world.rayTraceBlocks(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(4, 66, 4), rod, BlockFace.NORTH));
        assertEquals("Channeling · " + weather + " · " + exposure, read());
        verify(rod, never()).getState();
        verify(held, never()).setAmount(anyInt());
    }

    @Test
    void untrackedChunksAndNonRodsCannotReportSkyExposure() {
        var world = mock(World.class);
        when(world.hasSkyLight()).thenReturn(true);
        when(world.hasStorm()).thenReturn(true);
        when(world.isThundering()).thenReturn(true);
        when(player.getEyeLocation()).thenReturn(new Location(world, 1, 64, 1));
        when(paper.getType()).thenReturn(Material.WAXED_LIGHTNING_ROD);
        components.when(() -> ItemComponents.lightningRod(paper)).thenReturn(true);
        components.when(() -> ItemComponents.trident(held)).thenReturn(new ProjectileReading.Trident(null, 0, 3, true));
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        var wall = mock(Block.class);
        when(wall.getType()).thenReturn(Material.STONE);
        when(world.rayTraceBlocks(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(1, 64, 3), wall, BlockFace.NORTH));
        assertEquals("Channeling · Thunderstorm · Aim at a rod", read());
        verify(wall, never()).getType();
        clearInvocations(player);
        when(player.isChunkSent(0L)).thenReturn(true);
        assertEquals("Channeling · Thunderstorm · Aim at a rod", read());
        verify(wall).getType();
        verify(wall, never()).getLightFromSky();
    }

    @Test
    void aCrossbowRequiresPaperAndVisibleCharges() {
        when(held.getType()).thenReturn(Material.CROSSBOW);
        when(paper.getType()).thenReturn(Material.MAP, Material.PAPER);
        components.when(() -> ItemComponents.charged(held)).thenReturn(null);
        tools.onSneak(new PlayerToggleSneakEvent(player, true));
        tools.onSneak(new PlayerToggleSneakEvent(player, true));
        components.verify(() -> ItemComponents.charged(held));
        verify(player, never()).sendActionBar(any(Component.class));
    }

    @Test
    void noChargesMeansUnloaded() {
        when(held.getType()).thenReturn(Material.CROSSBOW);
        components.when(() -> ItemComponents.charged(held)).thenReturn(List.of());
        assertEquals("Unloaded · No arrows", read());
    }

    @ParameterizedTest
    @CsvSource({"0,Hotbar 1", "8,Hotbar 9", "9,Row 1 · Slot 1", "35,Row 3 · Slot 9", "36,Equipment"})
    void bowFindsTheFirstArrowWithoutReadingTheRestOfTheInventory(int slot, String position) {
        when(held.getType()).thenReturn(Material.BOW);
        when(inventory.getSize()).thenReturn(43);
        var arrow = ammo(Material.SPECTRAL_ARROW);
        when(arrow.getAmount()).thenReturn(23);
        components.when(() -> ItemComponents.arrow(Material.SPECTRAL_ARROW)).thenReturn(true);
        when(inventory.getItem(slot)).thenReturn(arrow);
        assertEquals("Next · " + position + " · 23 × Spectral arrow", read());
        verify(inventory, never()).getItem(slot + 1);
        verify(inventory, never()).getContents();
    }

    @Test
    void unloadedCrossbowSkipsStoredRockets() {
        when(held.getType()).thenReturn(Material.CROSSBOW);
        components.when(() -> ItemComponents.charged(held)).thenReturn(List.of());
        when(inventory.getSize()).thenReturn(43);
        var rocket = ammo(Material.FIREWORK_ROCKET);
        var arrow = ammo(Material.ARROW);
        when(arrow.getAmount()).thenReturn(9);
        when(inventory.getItem(0)).thenReturn(rocket);
        when(inventory.getItem(1)).thenReturn(arrow);
        components.when(() -> ItemComponents.arrow(Material.ARROW)).thenReturn(true);
        assertEquals("Unloaded · Hotbar 2 · 9 × Arrow", read());
        components.verify(() -> ItemComponents.rocket(rocket), never());
    }

    @Test
    void hiddenFirstArrowNeverFallsThroughToTheNextStackOrCreativeFallback() {
        when(held.getType()).thenReturn(Material.BOW);
        when(player.getGameMode()).thenReturn(org.bukkit.GameMode.CREATIVE);
        when(inventory.getSize()).thenReturn(43);
        var arrow = ammo(Material.ARROW);
        components.when(() -> ItemComponents.arrow(Material.ARROW)).thenReturn(true);
        components.when(() -> ItemComponents.hidesName(arrow)).thenReturn(true);
        when(inventory.getItem(0)).thenReturn(arrow);
        tools.onSneak(new PlayerToggleSneakEvent(player, true));
        verify(inventory, never()).getItem(1);
        verify(player, never()).sendActionBar(any(Component.class));
    }

    @Test
    void hiddenBowSkipsTheSearchEntirely() {
        when(held.getType()).thenReturn(Material.BOW);
        components.when(() -> ItemComponents.hidesName(held)).thenReturn(true);
        tools.onSneak(new PlayerToggleSneakEvent(player, true));
        verify(inventory, never()).getSize();
        verify(player, never()).sendActionBar(any(Component.class));
    }

    @ParameterizedTest
    @CsvSource({"CREATIVE,Creative arrow", "SURVIVAL,No arrows", "ADVENTURE,No arrows"})
    void emptyBowsCheckCreativeFallback(org.bukkit.GameMode mode, String expected) {
        when(held.getType()).thenReturn(Material.BOW);
        when(player.getGameMode()).thenReturn(mode);
        assertEquals("Next · " + expected, read());
    }

    private ItemStack ammo(Material type) {
        var shot = mock(ItemStack.class);
        when(shot.getType()).thenReturn(type);
        return shot;
    }

    @Test
    void multishotShowsTheNumberOfShotsWithoutReadingStackSizesOrNames() {
        when(held.getType()).thenReturn(Material.CROSSBOW);
        var load = List.of(ammo(Material.SPECTRAL_ARROW), ammo(Material.SPECTRAL_ARROW), ammo(Material.SPECTRAL_ARROW));
        components.when(() -> ItemComponents.charged(held)).thenReturn(load);
        assertEquals("Loaded × 3 · Spectral arrow", read());
        verify(inventory, never()).getSize();
        for (var shot : load) {
            verify(shot, never()).getAmount();
            verify(shot, never()).getItemMeta();
        }
    }

    @Test
    void showMixedLoadsOnlyIfAllOfTheProjectilesAreVisible() {
        when(held.getType()).thenReturn(Material.CROSSBOW);
        var arrow = ammo(Material.ARROW);
        var spectral = ammo(Material.SPECTRAL_ARROW);
        var last = ammo(Material.ARROW);
        var load = List.of(arrow, spectral, last);
        components.when(() -> ItemComponents.charged(held)).thenReturn(load);
        components.when(() -> ItemComponents.hidesName(last)).thenReturn(true, false);
        tools.onSneak(new PlayerToggleSneakEvent(player, true));
        verify(player, never()).sendActionBar(any(Component.class));
        assertEquals("Loaded × 3 · Mixed projectiles", read());
    }

    @Test
    void suppressUnusualLoadsAndHiddenEffects() {
        when(held.getType()).thenReturn(Material.CROSSBOW);
        var arrow = ammo(Material.ARROW);
        for (var load : List.of(List.of(ammo(Material.STONE)), List.of(ammo(Material.TIPPED_ARROW)),
                List.of(ammo(Material.FIREWORK_ROCKET)), List.of(arrow, arrow, arrow, arrow))) {
            components.when(() -> ItemComponents.charged(held)).thenReturn(load);
            tools.onSneak(new PlayerToggleSneakEvent(player, true));
        }
        verify(player, never()).sendActionBar(any(Component.class));
    }

    @Test
    void rocketsShowStarCountsPerShot() {
        when(held.getType()).thenReturn(Material.CROSSBOW);
        var shot = ammo(Material.FIREWORK_ROCKET);
        var rocket = mock(io.papermc.paper.datacomponent.item.Fireworks.class);
        var star = mock(org.bukkit.FireworkEffect.class);
        when(rocket.effects()).thenReturn(List.of(star, star));
        components.when(() -> ItemComponents.rocket(shot)).thenReturn(rocket);
        components.when(() -> ItemComponents.charged(held)).thenReturn(List.of(shot, shot, shot));
        assertEquals("Loaded × 3 · Rocket · 2 stars each", read());
    }

    @Test
    void tippedArrowsCanHaveNoEffects() {
        when(held.getType()).thenReturn(Material.CROSSBOW);
        var shot = ammo(Material.TIPPED_ARROW);
        var brew = new ItemComponents.Brew(List.of(), 0.125f);
        components.when(() -> ItemComponents.brew(shot)).thenReturn(brew);
        components.when(() -> ItemComponents.charged(held)).thenReturn(List.of(shot));
        assertEquals("Loaded × 1 · Tipped arrow · effect.none", read());
    }

    @Test
    void requireBothToolsVisibleDetailsAndAnIdlePlayer() {
        var event = new PlayerToggleSneakEvent(player, true);
        when(player.hasActiveItem()).thenReturn(true, false);
        tools.onSneak(event);
        when(held.getType()).thenReturn(Material.STICK, Material.TRIDENT);
        tools.onSneak(event);
        when(paper.getType()).thenReturn(Material.BOOK, Material.PAPER);
        tools.onSneak(event);
        tools.onSneak(event);
        components.verify(() -> ItemComponents.trident(held));
        verify(player, never()).sendActionBar(any(Component.class));
        verify(player, never()).getCooldown(held);
    }
}
