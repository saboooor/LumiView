package io.github.saboooor.lumiview;

import io.papermc.paper.entity.Bucketable;
import io.papermc.paper.entity.SchoolableFish;
import java.util.Locale;
import java.util.StringJoiner;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.DyeColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Axolotl;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Salmon;
import org.bukkit.entity.Tadpole;
import org.bukkit.entity.TropicalFish;
import org.bukkit.inventory.ItemStack;

/** Identify visible aquarium inhabitants without reading their names or catching them. */
final class Aquarium {
    private static final Particle.DustOptions LEADER = new Particle.DustOptions(Color.AQUA, 1.8f);

    private Aquarium() {}

    static boolean tool(Material type) {
        return type == Material.NAME_TAG || type == Material.NAUTILUS_SHELL
                || type == Material.TROPICAL_FISH_BUCKET || type == Material.AXOLOTL_BUCKET || type == Material.SALMON_BUCKET;
    }

    static void inspect(Player viewer, ItemStack held) {
        var eye = viewer.getEyeLocation();
        if (held.getType() == Material.NAUTILUS_SHELL) {
            boolean water = viewer.getInventory().getItemInOffHand().getType() == Material.WATER_BUCKET;
            var target = Sightline.matchingEntity(viewer, eye, 6, water ? Aquarium::rescueTarget : SchoolableFish.class::isInstance);
            if (!(target instanceof LivingEntity animal) || animal.isDead() || !MobLabels.visibleMob(viewer, animal)) return;
            if (water) viewer.sendActionBar(rescue(animal));
            else if (animal instanceof SchoolableFish fish) school(viewer, eye, fish);
            return;
        }
        var hit = Sightline.matchingEntity(viewer, eye, 6, entity -> entity instanceof TropicalFish
                || entity instanceof Axolotl || entity instanceof Salmon);
        if (!(hit instanceof LivingEntity animal) || !MobLabels.visibleMob(viewer, animal)) return;
        boolean tag = held.getType() == Material.NAME_TAG;
        var reading = switch (animal) {
            case TropicalFish fish when tag || held.getType() == Material.TROPICAL_FISH_BUCKET ->
                    tropical(fish, tag ? null : held);
            case Axolotl axolotl when tag || held.getType() == Material.AXOLOTL_BUCKET ->
                    variant("Axolotl", axolotl.getVariant(), tag ? null : held);
            case Salmon salmon when tag || held.getType() == Material.SALMON_BUCKET ->
                    variant("Salmon", salmon.getVariant(), tag ? null : held);
            default -> null;
        };
        if (reading != null) viewer.sendActionBar(reading);
    }

    static boolean rescueTarget(Entity target) {
        return target instanceof org.bukkit.entity.Fish || target instanceof Axolotl;
    }

    static Component rescue(LivingEntity animal) {
        // Tadpole.fromBucket() always returns true, even for a freshly hatched tadpole.
        String origin = animal instanceof Tadpole ? " · Tadpole"
                : animal instanceof Bucketable fish && fish.isFromBucket() ? " · From bucket" : " · No bucket record";
        if (animal.isInWater()) return Component.text("In water" + origin, NamedTextColor.AQUA);
        if (animal instanceof Axolotl && animal.isInRain()) return Component.text("In rain" + origin, NamedTextColor.AQUA);
        if (animal.isMarkedInvulnerable()) {
            return Component.text("Out of water · Invulnerable" + origin, NamedTextColor.YELLOW);
        }
        // Fish and axolotls take damage when the air counter reaches -20, then reset it to zero.
        long ticks = Math.max(0, animal.getRemainingAir() + 20L);
        return Component.text("Drying · Damage in ~" + ActivityLabels.duration(ticks) + origin, NamedTextColor.RED);
    }

    private static void school(Player viewer, Location eye, SchoolableFish fish) {
        // Paper keeps the group count on the leader, including the leader itself.
        var leader = fish.getSchoolLeader();
        if (leader == fish) return;
        var marker = leader == null ? null : leaderPoint(viewer, eye, leader);
        if (leader != null && marker == null) {
            viewer.sendActionBar(Component.text("Following · Leader out of sight", NamedTextColor.GRAY));
            return;
        }
        var source = leader == null ? fish : leader;
        int size = source.getSchoolSize(), max = source.getMaxSchoolSize();
        if (size < 1 || max < 1 || leader != null && size == 1) return;
        String role = leader != null ? "Following · School " : size == 1 ? "Swimming alone · " : "School leader · ";
        viewer.sendActionBar(Component.text(role + size + "/" + max, NamedTextColor.AQUA));
        if (marker != null) BlockOutline.dot(viewer, marker, LEADER);
    }

    private static Location leaderPoint(Player viewer, Location eye, SchoolableFish leader) {
        if (leader.isDead() || !MobLabels.visibleMob(viewer, leader)) return null;
        var point = leader.getLocation().add(0, leader.getHeight() / 2, 0);
        if (point.getWorld() != eye.getWorld()) return null;
        double distance = eye.distance(point);
        return distance <= 8 && Sightline.clear(viewer, eye, point, distance, false) ? point : null;
    }

    private static Component variant(String species, Enum<?> variant, ItemStack bucket) {
        String name = variant.name().toLowerCase(Locale.ROOT);
        if (bucket == null) return Component.text(species + " · " + name, NamedTextColor.AQUA);
        var sample = ItemComponents.bucketVariant(bucket);
        if (sample == null) return null;
        if (sample == variant) return Component.text(species + " · Both " + name, NamedTextColor.GREEN);
        return Component.text("Bucket · " + sample.name().toLowerCase(Locale.ROOT) + " / " + species + " · " + name,
                NamedTextColor.YELLOW);
    }

    record Fish(TropicalFish.Pattern pattern, DyeColor body, DyeColor markings) {
        Component compare(Fish caught) {
            if (caught == null) return null;
            var differences = new StringJoiner(", ");
            if (pattern != caught.pattern()) differences.add("pattern");
            if (body != caught.body()) differences.add("body color");
            if (markings != caught.markings()) differences.add("marking color");
            return differences.length() == 0 ? Component.text("Same pattern and colors", NamedTextColor.GREEN)
                    : Component.text("Different · " + differences, NamedTextColor.YELLOW);
        }
    }

    static Component tropical(TropicalFish fish, ItemStack bucket) {
        var pattern = fish.getPattern();
        var body = fish.getBodyColor();
        var markings = fish.getPatternColor();
        if (pattern == null || body == null || markings == null) return null;
        if (bucket != null) return new Fish(pattern, body, markings).compare(ItemComponents.fishBucket(bucket));
        var title = ItemComponents.fishName(pattern, body, markings);
        if (title == null) return null;
        return Component.empty().append(title).append(Component.text(" · Body ", NamedTextColor.GOLD)).append(DyeSwatches.COLOR.of(body))
                .append(Component.text(" · Markings ", NamedTextColor.GOLD)).append(DyeSwatches.COLOR.of(markings));
    }
}
