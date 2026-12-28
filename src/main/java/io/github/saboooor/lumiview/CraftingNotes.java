package io.github.saboooor.lumiview;

import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.SmithingInventory;
import org.bukkit.inventory.StonecutterInventory;
import org.bukkit.inventory.view.AnvilView;
import org.bukkit.inventory.view.StonecutterView;

/** Snapshot the player's own table before the server returns the inputs. No recipes or grids are retained. */
record CraftingNotes(ActivityLabels labels, boolean templateCopies, boolean anvils) implements Listener {
    static boolean canPreview(Player player, World world, NamespacedKey key) {
        return player.hasDiscoveredRecipe(key) || Boolean.FALSE.equals(world.getGameRuleValue(GameRules.LIMITED_CRAFTING));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        if (event.getReason() != InventoryCloseEvent.Reason.PLAYER) return;
        var inventory = event.getInventory();
        if (!(inventory instanceof CraftingInventory || inventory instanceof StonecutterInventory
                || inventory instanceof SmithingInventory || anvils && inventory instanceof AnvilInventory)) return;
        // Both grids implement CraftingInventory. Only the table has nine inputs plus the result.
        if (inventory instanceof CraftingInventory && inventory.getSize() != 10) return;
        if (!(event.getPlayer() instanceof Player player) || !NoteItems.recording(player)) return;
        var site = inventory.getLocation();
        if (site == null || !ActivityLabels.canInspect(player, site)) return;
        var type = site.getBlock().getType();
        var text = switch (inventory) {
            case CraftingInventory table when type == Material.CRAFTING_TABLE -> recipe(player, table);
            case SmithingInventory table when type == Material.SMITHING_TABLE -> smith(player, site, table);
            case AnvilInventory anvil when event.getView() instanceof AnvilView view
                    && (type == Material.ANVIL || type == Material.CHIPPED_ANVIL || type == Material.DAMAGED_ANVIL)
                    -> AnvilQuote.note(player, anvil, view);
            case StonecutterInventory cutter when type == Material.STONECUTTER
                    && event.getView() instanceof StonecutterView view && view.getSelectedRecipeIndex() >= 0 -> cut(player, cutter);
            default -> null;
        };
        if (text != null) player.sendMessage(text);
    }

    private Component smith(Player player, Location site, SmithingInventory table) {
        var result = table.getResult();
        if (!NoteItems.visible(result)) return null;
        var template = table.getInputTemplate();
        var gear = table.getInputEquipment();
        var mineral = table.getInputMineral();
        if (!NoteItems.visible(template) || !NoteItems.visible(gear) || !NoteItems.visible(mineral)) return null;
        var costs = new LinkedHashMap<Material, Long>();
        costs.put(template.getType(), 1L);
        costs.merge(gear.getType(), 1L, Long::sum);
        costs.merge(mineral.getType(), 1L, Long::sum);
        var note = Component.text("Private smithing · ", NamedTextColor.GOLD)
                .append(Component.translatable(template.getType())).append(Component.text(" + "))
                .append(Component.translatable(gear.getType())).append(Component.text(" + "))
                .append(Component.translatable(mineral.getType())).append(Component.text(" → "))
                .append(Component.translatable(result.getType())).appendSpace().append(RequestPlan.copyList(costs));
        if (!templateCopies || !TemplateCopies.supports(template.getType())) return note;
        // Duplicate the original first. One of the resulting pair is used here and the other stays available.
        var centers = TemplateCopies.availableCenters(player, template.getType(), site);
        for (int i = 0; i < centers.size(); i++) {
            var extra = new LinkedHashMap<>(costs);
            extra.merge(Material.DIAMOND, 7L, Long::sum);
            extra.merge(centers.get(i), 1L, Long::sum);
            String title = centers.size() == 1 ? "Keep template" : "Keep template " + (i + 1);
            note = note.appendSpace().append(RequestPlan.copyList(extra, title));
        }
        return note;
    }

    private Component cut(Player player, StonecutterInventory cutter) {
        var result = cutter.getResult();
        if (!NoteItems.visible(result)) return null;
        var input = cutter.getInputItem();
        if (!NoteItems.visible(input)) return null;
        long count = input.getAmount();
        var copy = RequestPlan.copyList(Map.of(input.getType(), count));
        if (copy == null) return null;
        var note = Component.text("Private cut · " + count + " × ", NamedTextColor.GOLD)
                .append(Component.translatable(input.getType()))
                .append(Component.text(" → " + count * result.getAmount() + " × "))
                .append(Component.translatable(result.getType())).appendSpace().append(copy);
        return withPlans(player, note, result, Map.of(input.getType(), 1L));
    }

    private Component recipe(Player player, CraftingInventory table) {
        var result = table.getResult();
        if (!NoteItems.visible(result)) return null;
        var matrix = table.getMatrix();
        if (matrix.length != 9) return null;
        var amounts = new LinkedHashMap<Material, Long>();
        var numbers = new LinkedHashMap<Material, Integer>();
        var grid = new StringBuilder();
        for (int slot = 0; slot < matrix.length; slot++) {
            if (slot != 0) grid.append(slot % 3 == 0 ? '\n' : ' ');
            var item = matrix[slot];
            if (item == null || item.isEmpty()) {
                grid.append('-');
                continue;
            }
            if (ItemComponents.hidesName(item)) return null;
            // A stack of 64 in one cell still represents one ingredient in this layout.
            var type = item.getType();
            amounts.merge(type, 1L, Long::sum);
            grid.append(numbers.computeIfAbsent(type, ignored -> numbers.size() + 1));
        }
        var copy = RequestPlan.copyList(amounts);
        if (copy == null) return null;
        var layout = Component.text().append(Component.text(grid.toString(), NamedTextColor.AQUA));
        amounts.forEach((type, count) -> layout.appendNewline()
                .append(Component.text(numbers.get(type) + " · " + count + " × ", NamedTextColor.GRAY))
                .append(Component.translatable(type)));
        var note = Component.text("Private recipe · " + result.getAmount() + " × ", NamedTextColor.GOLD)
                .append(Component.translatable(result.getType())).appendSpace()
                .append(Component.text("[Grid]", NamedTextColor.GREEN).hoverEvent(layout.build()))
                .appendSpace().append(copy);
        return withPlans(player, note, result, amounts);
    }

    private Component withPlans(Player player, Component note, ItemStack result, Map<Material, Long> ingredients) {
        int output = result.getAmount();
        if (output < 1) return note;
        // Price the first exact material goal on the visible first page, even for non-block recipes.
        var list = ShelfSearch.from(player, player.getInventory().getItemInOffHand(), 1);
        if (list != null && list.hasGoals()) {
            String id = ItemIds.id(result.getType());
            for (var term : list.terms()) {
                if (!id.equals(term.goalId())) continue;
                note = scaled(note, "Order", BigInteger.valueOf(term.requested()), output, ingredients);
                break;
            }
        }
        if (!result.getType().isBlock()) return note;
        var size = labels.lastSize(player);
        if (size == null) return note;
        var fill = size.fill();
        note = scaled(note, "Fill", fill, output, ingredients);
        String outline = size.outline();
        if (outline != null) note = scaled(note, outline, size.outside(fill), output, ingredients);
        var frame = size.frame();
        return frame == null ? note : scaled(note, "Frame", frame, output, ingredients);
    }

    private static Component scaled(Component note, String title, BigInteger quantity, int output, Map<Material, Long> ingredients) {
        // The selection can exceed a long. No valid list can need more batches than its largest possible line.
        if (quantity.compareTo(BigInteger.valueOf((long) RequestPlan.MAX_QUANTITY * output)) > 0) return note;
        long batches = Math.ceilDiv(quantity.longValueExact(), output);
        long spare = batches * output - quantity.longValueExact();
        var totals = new LinkedHashMap<Material, Long>();
        ingredients.forEach((type, count) -> totals.put(type, count * batches));
        var copy = RequestPlan.copyList(totals, title + " " + quantity + (spare == 0 ? "" : " · " + spare + " spare"));
        return copy == null ? note : note.appendSpace().append(copy);
    }
}
