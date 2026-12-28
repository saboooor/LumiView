package io.github.saboooor.lumiview;

import com.destroystokyo.paper.ClientOption;
import io.papermc.paper.datacomponent.item.WrittenBookContent;
import io.papermc.paper.text.Filtered;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.ChiseledBookshelf;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.RayTraceResult;

/** Optional in-place reading. A feather click must never remove the selected book. */
record BookReading(boolean chiseled, boolean framed) implements Listener {
    static final List<String> SHELF_SLOTS = List.of("Top left", "Top middle", "Top right",
            "Bottom left", "Bottom middle", "Bottom right");

    record Slot(int index, ItemStack book) {}

    static boolean indexedReading(ConfigurationSection config) {
        return config.getBoolean("read-indexed-books", false) && config.getBoolean("read-placed-books", false)
                && config.getBoolean("book-pile-index", false) && config.getBoolean("world-displays", true);
    }

    static String textFor(Player reader, Filtered<String> text) {
        String filtered = text.filtered();
        return filtered != null && Boolean.TRUE.equals(reader.getClientOption(ClientOption.TEXT_FILTERING_ENABLED))
                ? filtered : text.raw();
    }

    // Book piles are stored bottom first. Concealed books still take a turn to pass.
    static Component index(Player reader, List<ItemStack> pile) {
        Component list = null;
        var books = pile.reversed();
        for (int turns = 0; turns < books.size(); turns++) {
            ItemStack book = books.get(turns);
            if (ItemComponents.hidesName(book)) continue;
            if (list == null) list = Component.text("Book pile · feather turns", NamedTextColor.GOLD);
            String label = turns == 0 ? "Top" : Integer.toString(turns);
            list = list.appendNewline().append(Component.text(label + " · ", NamedTextColor.AQUA))
                    .append(cover(reader, book));
        }
        return list;
    }

    static Component shelfIndex(Player reader, RayTraceResult hit) {
        Block block = hit.getHitBlock();
        if (block == null || block.getType() != Material.CHISELED_BOOKSHELF
                || !(block.getBlockData() instanceof org.bukkit.block.data.type.ChiseledBookshelf data)
                || data.getFacing() != hit.getHitBlockFace() || reader.getGameMode() == GameMode.SPECTATOR
                || !(block.getState(false) instanceof ChiseledBookshelf shelf) || !InventoryVisibility.canDisplay(shelf)) return null;
        var inventory = shelf.getInventory();
        Component list = null;
        for (int slot = 0; slot < SHELF_SLOTS.size(); slot++) {
            if (!data.isSlotOccupied(slot)) continue;
            var book = inventory.getItem(slot);
            if (book == null || book.isEmpty() || ItemComponents.hidesName(book)) continue;
            if (list == null) list = Component.text("Bookshelf", NamedTextColor.GOLD);
            list = list.appendNewline().append(Component.text(SHELF_SLOTS.get(slot) + " · ", NamedTextColor.AQUA))
                    .append(cover(reader, book));
        }
        return list;
    }

    private static Component cover(Player reader, ItemStack book) {
        var name = ItemComponents.customName(book);
        if (name != null) return name;
        var signed = ItemComponents.writtenBook(book);
        if (signed == null) return book.effectiveName();
        return titleText(textFor(reader, signed.title()));
    }

    private static Component titleText(String title) {
        return title.isBlank() ? Component.translatable("item.minecraft.written_book") : Component.text(title);
    }

    // All nearby viewers share this label. effectiveName() can contain the raw signed title.
    static Component sharedCover(ItemStack item) {
        return sharedCover(item, ItemComponents.writtenBook(item));
    }

    static Component sharedCover(ItemStack book, WrittenBookContent signed) {
        var filtered = filteredCover(book, signed);
        return filtered != null ? filtered : book.effectiveName();
    }

    static Component filteredCover(ItemStack book, WrittenBookContent signed) {
        String filtered = signed == null ? null : signed.title().filtered();
        if (filtered == null) return null;
        var name = ItemComponents.customName(book);
        return name != null ? name : titleText(filtered);
    }

    // Lecterns prefer signed content if a custom item carries both components.
    // An empty draft is a valid book with zero pages. Missing content returns -1.
    static int pageCount(ItemStack book) {
        return pageCount(book, ItemComponents.writtenBook(book));
    }

    static int pageCount(ItemStack book, WrittenBookContent signed) {
        if (signed != null) return signed.pages().size();
        var draft = ItemComponents.draft(book);
        return draft == null ? -1 : draft.pages().size();
    }

    private static boolean usingFeather(Player player) {
        if (!player.isSneaking()) return false;
        var inventory = player.getInventory();
        return inventory.getItemInMainHand().getType() == Material.FEATHER && inventory.getItemInOffHand().isEmpty();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFrame(PlayerInteractEntityEvent event) {
        if (!framed || event.isCancelled() || event.getHand() != EquipmentSlot.HAND
                || !(event.getRightClicked() instanceof ItemFrame frame) || !frame.isVisible()) return;
        Player player = event.getPlayer();
        if (!usingFeather(player) || !aimedAt(player, frame, ItemFrame.class)) return;
        ItemStack book = frame.getItem();
        if (book.getType() != Material.WRITTEN_BOOK) return;
        event.setCancelled(true); // Leave the rotation and the attached comparator unchanged.
        open(player, book);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onRead(PlayerInteractEvent event) {
        if (!chiseled || event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
                || event.getMaterial() != Material.FEATHER || event.useInteractedBlock() == Event.Result.DENY
                || event.useItemInHand() == Event.Result.DENY) return;
        Block block = event.getClickedBlock();
        Player player = event.getPlayer();
        if (block == null || block.getType() != Material.CHISELED_BOOKSHELF || !usingFeather(player)) return;

        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
        Location click = event.getInteractionPoint();
        if (click == null || player.isDead() || player.getGameMode() == GameMode.SPECTATOR) return;
        var hit = Sightline.block(player, player.getEyeLocation(), HoverLabels.RANGE);
        if (hit == null || !block.equals(hit.getHitBlock()) || hit.getHitBlockFace() != event.getBlockFace()) return;
        Slot slot = slot(player, block, hit, click);
        if (slot != null && slot.book().getType() == Material.WRITTEN_BOOK) open(player, slot.book());
    }

    static Slot slot(Player player, Block block, RayTraceResult hit, Location click) {
        if (!player.isChunkSent(Chunk.getChunkKey(block.getX() >> 4, block.getZ() >> 4))
                || !(block.getBlockData() instanceof org.bukkit.block.data.type.ChiseledBookshelf data)
                || hit.getHitBlockFace() != data.getFacing()
                || !(block.getState(false) instanceof ChiseledBookshelf shelf)) return null;
        var base = block.getLocation().toVector();
        int index = shelf.getSlot(hit.getHitPosition().subtract(base));
        if (index < 0 || index >= 6 || !data.isSlotOccupied(index)) return null;
        // Opening pages requires the authorized click and the viewer's current aim to agree.
        if (click != null && shelf.getSlot(click.toVector().subtract(base)) != index) return null;
        ItemStack book = shelf.getInventory().getItem(index);
        return book == null || book.isEmpty() ? null : new Slot(index, book);
    }

    static boolean aimedAt(Player player, Entity target, Class<? extends Entity> type) {
        return !player.isDead() && player.getGameMode() != GameMode.SPECTATOR && target.isValid()
                && player.isChunkSent(Chunk.getChunkKey(target.getLocation()))
                && target.equals(Sightline.entity(player, type, HoverLabels.RANGE));
    }

    static void open(Player player, ItemStack book) {
        if (ItemComponents.hidesName(book)) return;
        try {
            player.openBook(book.clone());
        } catch (IllegalArgumentException missingContent) {
            player.sendMessage(Component.text("This book has no readable content.", NamedTextColor.RED));
        }
    }
}
