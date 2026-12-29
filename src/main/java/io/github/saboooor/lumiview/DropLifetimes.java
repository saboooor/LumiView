package io.github.saboooor.lumiview;

import java.util.HashMap;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;

/** Display estimates only. Paper does not expose a drop's effective despawn rate. */
record DropLifetimes(Rates defaults, Map<NamespacedKey, Rates> worlds) {
    static final DropLifetimes STANDARD = new DropLifetimes(new Rates(DroppedItemLabels.DESPAWN_TICKS, Map.of()), Map.of());

    private record Rates(int fallback, Map<Material, Integer> items) {
        Rates with(ConfigurationSection section) {
            int ticks = section.get("default") instanceof Integer value && value >= 0 ? value : fallback;
            var overrides = section.getConfigurationSection("items");
            if (overrides == null) return new Rates(ticks, items);
            var merged = new HashMap<>(items);
            overrides.getValues(false).forEach((name, setting) -> {
                if (setting instanceof Integer lifetime && lifetime >= 0) {
                    var type = ItemIds.parse(name);
                    if (type != null) merged.put(type, lifetime);
                }
            });
            return new Rates(ticks, Map.copyOf(merged));
        }
    }

    static DropLifetimes read(ConfigurationSection section) {
        if (section == null) return STANDARD;
        var defaults = STANDARD.defaults.with(section);
        var worlds = new HashMap<NamespacedKey, Rates>();
        var overrides = section.getConfigurationSection("worlds");
        if (overrides != null) {
            overrides.getValues(false).forEach((name, value) -> {
                var key = NamespacedKey.fromString(name);
                if (key != null && value instanceof ConfigurationSection local) worlds.put(key, defaults.with(local));
            });
        }
        return new DropLifetimes(defaults, Map.copyOf(worlds));
    }

    int ticks(World world, ItemStack stack) {
        var rates = worlds.isEmpty() ? defaults : worlds.getOrDefault(world.getKey(), defaults);
        return rates.items.isEmpty() ? rates.fallback : rates.items.getOrDefault(stack.getType(), rates.fallback);
    }
}
