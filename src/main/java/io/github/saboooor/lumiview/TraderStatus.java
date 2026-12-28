package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Piglin;
import org.bukkit.entity.PiglinAbstract;
import org.bukkit.entity.Villager;
import org.bukkit.entity.WanderingTrader;
import org.bukkit.entity.ZombieVillager;
import org.bukkit.entity.memory.MemoryKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Read barter rules, cure timers and career progress. Asking for offers can create trades on a new villager. */
final class TraderStatus {
    private TraderStatus() {}

    static Component barter(PiglinAbstract target, ItemStack sample) {
        if (!(target instanceof Piglin piglin)) return Component.text("Brute · No bartering", NamedTextColor.GRAY);
        if (!piglin.isAdult()) return Component.text("Baby · No bartering", NamedTextColor.GRAY);
        if (sample != null) return value(piglin, sample);
        if (!piglin.hasAI() || !piglin.isAware()) return Component.text("Inactive · Keep your gold", NamedTextColor.YELLOW);
        // Paper blocks the interaction on the presence of either memory, even a stored false.
        if (piglin.getMemory(MemoryKey.ADMIRING_DISABLED) != null) {
            return Component.text("Bartering paused", NamedTextColor.YELLOW);
        }
        if (piglin.getMemory(MemoryKey.ADMIRING_ITEM) != null) {
            return Component.text("Admiring an item", NamedTextColor.GOLD);
        }
        return Component.text("Ready to barter gold", NamedTextColor.GREEN);
    }

    private static Component value(Piglin piglin, ItemStack sample) {
        if (!NoteItems.visible(sample)) return Component.text("Hold a visible offhand sample", NamedTextColor.GRAY);
        var type = sample.getType();
        var name = Component.translatable(type, NamedTextColor.WHITE);
        // Paper exposes extra materials per piglin, in addition to gold and the server tag.
        if (type == Material.GOLD_INGOT || piglin.getBarterList().contains(type)) {
            return name.append(Component.text(" · Barter item", NamedTextColor.GREEN));
        }
        if (ItemComponents.piglinLoved(type) || piglin.getInterestList().contains(type)) {
            return name.append(Component.text(" · Valued · No barter", NamedTextColor.GOLD));
        }
        return name.append(Component.text(" · No barter", NamedTextColor.GRAY));
    }

    static Component cure(ZombieVillager zombie) {
        // Paper only exposes the timer during conversion. Nearby blocks can speed it up.
        if (zombie.isConverting()) {
            int ticks = zombie.getConversionTime();
            String time = ticks > 0 ? "about " + ActivityLabels.duration(ticks) : "nearly done";
            return Component.text("Curing · " + time, NamedTextColor.GREEN);
        }
        var weakness = zombie.getPotionEffect(PotionEffectType.WEAKNESS);
        return readiness(weakness == null ? 0 : weakness.getDuration());
    }

    static Component readiness(int ticks) {
        if (ticks != PotionEffect.INFINITE_DURATION && ticks <= 0) {
            return Component.text("Needs Weakness first", NamedTextColor.YELLOW);
        }
        String time = ticks == PotionEffect.INFINITE_DURATION ? "∞" : ActivityLabels.duration(ticks);
        return Component.text("Weakness · " + time + " · Use golden apple", NamedTextColor.GREEN);
    }

    static Component text(AbstractVillager trader) {
        if (trader instanceof WanderingTrader wandering) {
            int delay = wandering.getDespawnDelay();
            String time = delay <= 0 ? "No departure timer" : "Departure · " + ActivityLabels.duration(delay)
                    + (wandering.isTrading() ? " · Paused" : "");
            return Component.translatable("entity.minecraft.wandering_trader", NamedTextColor.AQUA)
                    .append(Component.newline()).append(Component.text(time, NamedTextColor.GOLD));
        }
        if (!(trader instanceof Villager villager)) return Component.empty();
        int age = villager.getAge();
        if (age < 0) {
            return Component.text(villager.getAgeLock() ? "Baby · Age locked" : "Growing · " + ActivityLabels.duration(age),
                    NamedTextColor.GOLD);
        }
        var job = villager.getProfession();
        if (job == Villager.Profession.NONE) return Component.text("Unemployed", NamedTextColor.GRAY);
        if (job == Villager.Profession.NITWIT) return Component.translatable(job, NamedTextColor.GRAY);
        return career(Component.translatable(job, NamedTextColor.AQUA), villager.getVillagerLevel(),
                villager.getVillagerExperience(), villager.getRestocksToday());
    }

    static Component career(Component job, int level, int xp, int restocks) {
        // Cumulative XP thresholds in VillagerData for the server version targeted here.
        int next = switch (level) {
            case 1 -> 10;
            case 2 -> 70;
            case 3 -> 150;
            case 4 -> 250;
            default -> 0;
        };
        String rank = level == 5 ? "Master" : "Level " + level;
        Component text = job.append(Component.text(" · " + rank, NamedTextColor.GOLD));
        if (next > 0) {
            String progress = xp >= next ? "Level threshold reached" : "XP " + xp + "/" + next;
            text = text.append(Component.newline()).append(Component.text(progress, NamedTextColor.GREEN));
        }
        return text.append(Component.newline()).append(Component.text("Restocks today · " + restocks, NamedTextColor.GRAY));
    }
}
