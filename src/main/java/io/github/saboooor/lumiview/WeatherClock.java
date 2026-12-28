package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameRules;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Read the world's weather cycle. Local precipitation still depends on the biome and cover. */
record WeatherClock(ActivityLabels labels) implements SneakInspections.Tool {
    @Override
    public void inspect(Player player, ItemStack held) {
        if (!ItemComponents.lightningRod(held)) return;
        var clock = player.getInventory().getItemInOffHand();
        if (clock.getType() != Material.CLOCK || !NoteItems.visible(clock)) return;
        var eye = player.getEyeLocation();
        var world = eye.getWorld();
        if (!supported(world)) return;
        var hit = Sightline.block(player, eye, 6);
        if (hit == null) return;
        boolean advances = Boolean.TRUE.equals(world.getGameRuleValue(GameRules.ADVANCE_WEATHER));
        labels.showPrivateText(player, Sightline.label(eye, hit), reading(world, advances), 80);
    }

    static boolean supported(World world) {
        return world.hasSkyLight() && !world.hasCeiling() && !NamespacedKey.minecraft("the_end").equals(world.getKey());
    }

    static Component reading(World world, boolean advances) {
        boolean wet = world.hasStorm();
        // Paper exposes the thunder flag independently. It can run through a dry spell.
        boolean thunder = wet && world.isThundering();
        String current = !wet ? "Clear" : thunder ? "Thunderstorm" : "Rain or snow";
        return Component.text("World weather · " + current, NamedTextColor.GOLD).appendNewline()
                .append(Component.text(advances ? forecast(world, wet, thunder) : "Weather cycle paused", NamedTextColor.AQUA));
    }

    private static String forecast(World world, boolean wet, boolean thunder) {
        int clear = world.getClearWeatherDuration();
        if (clear > 0) return "Clear override · " + ActivityLabels.duration(clear) + " left";
        int rain = world.getWeatherDuration();
        if (rain <= 0) return "Next change pending";
        if (!wet) return "Rain or snow in ~" + ActivityLabels.duration(rain);
        int storm = world.getThunderDuration();
        if (storm > 0 && storm < rain) {
            return (thunder ? "Thunder ends in ~" : "Thunder in ~") + ActivityLabels.duration(storm);
        }
        return "Clearing in ~" + ActivityLabels.duration(rain);
    }
}
