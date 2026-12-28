package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class WeatherClockTest extends ItemComponentFixture {
    private final World world = mock(World.class);
    private final PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();

    @ParameterizedTest
    @CsvSource({
        "false,false,61,1,Clear,Rain or snow in ~4s",
        "false,true,1,80,Clear,Rain or snow in ~1s",
        "false,false,0,20,Clear,Next change pending",
        "true,false,1210,1220,Rain or snow,Clearing in ~1m 1s",
        "true,false,200,1,Rain or snow,Thunder in ~1s",
        "true,false,100,100,Rain or snow,Clearing in ~5s",
        "true,true,100,80,Thunderstorm,Thunder ends in ~4s",
        "true,true,101,101,Thunderstorm,Clearing in ~6s",
        "true,true,25,0,Thunderstorm,Clearing in ~2s",
        "true,true,-1,60,Thunderstorm,Next change pending"
    })
    void reportsOnlyChangesSupportedByTheWorldTimers(boolean wet, boolean thunder, int rainTicks, int thunderTicks,
                                                      String current, String forecast) {
        when(world.hasStorm()).thenReturn(wet);
        when(world.isThundering()).thenReturn(thunder);
        when(world.getWeatherDuration()).thenReturn(rainTicks);
        when(world.getThunderDuration()).thenReturn(thunderTicks);
        assertEquals("World weather · " + current + "\n" + forecast, plain.serialize(WeatherClock.reading(world, true)));
        if (!wet) verify(world, never()).getThunderDuration();
    }

    @Test
    void aFrozenCycleOrForcedClearSpellSupersedesBothCountdowns() {
        when(world.getClearWeatherDuration()).thenReturn(1200);
        assertEquals("World weather · Clear\nWeather cycle paused", plain.serialize(WeatherClock.reading(world, false)));
        verify(world, never()).getClearWeatherDuration();
        assertEquals("World weather · Clear\nClear override · 1m 0s left", plain.serialize(WeatherClock.reading(world, true)));
        verify(world, never()).getWeatherDuration();
        verify(world, never()).getThunderDuration();
    }

    @ParameterizedTest
    @ValueSource(strings = {"rod", "offhand", "hidden", "skylight", "ceiling", "end", "unloaded"})
    void bothToolsAndAVisibleSurfaceInAWeatherDimensionAreRequired(String missing) {
        var player = mock(Player.class);
        var bag = mock(PlayerInventory.class);
        var rod = mock(ItemStack.class);
        var clock = mock(ItemStack.class);
        var labels = mock(ActivityLabels.class);
        when(player.getInventory()).thenReturn(bag);
        when(bag.getItemInOffHand()).thenReturn(clock);
        when(clock.getType()).thenReturn(missing.equals("offhand") ? Material.PAPER : Material.CLOCK);
        components.when(() -> ItemComponents.lightningRod(rod)).thenReturn(!missing.equals("rod"));
        components.when(() -> ItemComponents.hidesName(clock)).thenReturn(missing.equals("hidden"));
        when(player.getEyeLocation()).thenReturn(new Location(world, 0, 64, 1));
        when(world.hasSkyLight()).thenReturn(!missing.equals("skylight"));
        when(world.hasCeiling()).thenReturn(missing.equals("ceiling"));
        if (missing.equals("end")) when(world.getKey()).thenReturn(NamespacedKey.minecraft("the_end"));
        new WeatherClock(labels).inspect(player, rod);
        verifyNoInteractions(labels);
        verify(world, never()).hasStorm();
        if (!missing.equals("unloaded")) verify(world, never()).isChunkLoaded(anyInt(), anyInt());
    }
}
