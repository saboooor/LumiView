package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** One standard route from water, checked forward against the current recipes before sharing. */
final class BrewNotes {
    private BrewNotes() {}

    static void show(Player player, ItemStack sample) {
        String base = ItemComponents.brewBase(sample);
        if (base == null) return;
        var type = sample.getType();
        var steps = steps(type, base);
        if (steps.isEmpty() || !matches(player.getServer(), steps, type, base)) {
            player.sendActionBar(Component.text("No standard brewing steps from water", NamedTextColor.YELLOW));
            return;
        }
        player.sendMessage(note(type, base, steps));
    }

    static List<Material> steps(Material bottle, String base) {
        var steps = new ArrayList<Material>(6);
        boolean longer = base.startsWith("long_"), stronger = base.startsWith("strong_");
        String effect = longer ? base.substring(5) : stronger ? base.substring(7) : base;
        switch (effect) {
            case "water" -> {}
            case "awkward" -> steps.add(Material.NETHER_WART);
            case "mundane" -> steps.add(Material.REDSTONE);
            case "thick" -> steps.add(Material.GLOWSTONE_DUST);
            case "weakness" -> steps.add(Material.FERMENTED_SPIDER_EYE);
            default -> {
                var ingredient = switch (effect) {
                    case "strength" -> Material.BLAZE_POWDER;
                    case "wind_charged" -> Material.BREEZE_ROD;
                    case "weaving" -> Material.COBWEB;
                    case "regeneration" -> Material.GHAST_TEAR;
                    case "healing" -> Material.GLISTERING_MELON_SLICE;
                    case "night_vision", "invisibility" -> Material.GOLDEN_CARROT;
                    case "fire_resistance" -> Material.MAGMA_CREAM;
                    case "slow_falling" -> Material.PHANTOM_MEMBRANE;
                    case "water_breathing" -> Material.PUFFERFISH;
                    case "leaping" -> Material.RABBIT_FOOT;
                    case "oozing" -> Material.SLIME_BLOCK;
                    case "poison", "harming" -> Material.SPIDER_EYE;
                    case "infested" -> Material.STONE;
                    case "swiftness", "slowness" -> Material.SUGAR;
                    case "turtle_master" -> Material.TURTLE_HELMET;
                    default -> null;
                };
                if (ingredient == null) return List.of();
                steps.add(Material.NETHER_WART);
                steps.add(ingredient);
                if (effect.equals("invisibility") || effect.equals("harming") || effect.equals("slowness")) {
                    steps.add(Material.FERMENTED_SPIDER_EYE);
                }
            }
        }
        if (longer) steps.add(Material.REDSTONE);
        if (stronger) steps.add(Material.GLOWSTONE_DUST);
        if (bottle != Material.POTION) steps.add(Material.GUNPOWDER);
        if (bottle == Material.LINGERING_POTION) steps.add(Material.DRAGON_BREATH);
        return steps;
    }

    private static boolean matches(Server server, List<Material> steps, Material target, String expected) {
        var bottle = ItemComponents.waterBottle();
        String base = "water";
        for (var type : steps) {
            var added = ItemStack.of(type);
            var recipe = BrewingPlan.lookup(server, bottle, base, added);
            bottle = BrewingPlan.result(recipe, bottle, added);
            if (bottle == null) return false;
            base = ItemComponents.brewBase(bottle);
            if (base == null) return false;
        }
        return bottle.getType() == target && base.equals(expected);
    }

    static Component note(Material type, String base, List<Material> steps) {
        var costs = new LinkedHashMap<Material, Long>();
        costs.put(Material.GLASS_BOTTLE, 3L);
        costs.put(Material.BLAZE_POWDER, 1L);
        String title = PotionReading.form(type) + " · " + base.replace('_', ' ');
        var order = new StringBuilder(title).append("\n1-3 water bottles");
        int index = 0;
        for (var material : steps) {
            costs.merge(material, 1L, Long::sum);
            order.append('\n').append(++index).append(". ").append(ItemIds.id(material).replace('_', ' '));
        }
        String fuel = steps.size() == 1 ? "1 fuel charge" : steps.size() + " fuel charges";
        return Component.text("Brewing · " + title + " · " + fuel, NamedTextColor.GOLD)
                .appendSpace().append(NoteItems.copy("Copy steps", order.toString()))
                .appendSpace().append(RequestPlan.copyList(costs, "Copy supplies"));
    }
}
