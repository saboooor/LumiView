package io.github.saboooor.lumiview;

import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.inventory.ItemStack;

/** Access Paper item components without copying unrelated item metadata. */
final class ItemComponents {
    private ItemComponents() {}

    // Several private components have no typed Paper accessor.
    static final List<String> PRIVATE_KEYS = List.of(
            "written_book_content", "writable_book_content", "container", "bundle_contents", "container_loot",
            "lodestone_tracker", "map_decorations", "lock", "custom_data", "entity_data", "bucket_entity_data",
            "block_entity_data", "bees");

    private static final class Model {
        static final List<DataComponentType> PRIVATE = PRIVATE_KEYS.stream().map(NamespacedKey::minecraft)
                .map(Registry.DATA_COMPONENT_TYPE::getOrThrow).toList();
    }

    static List<DataComponentType> privateTypes() { return Model.PRIVATE; }

    static boolean hidesTooltip(ItemStack item) {
        var display = item.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        return display != null && display.hideTooltip();
    }

    static Component customName(ItemStack item) { return item.getData(DataComponentTypes.CUSTOM_NAME); }
}
