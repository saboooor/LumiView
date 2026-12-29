package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** Match public shelf previews or the searcher's own items against a sample or shopping list. */
record ShelfSearch(List<ItemStack> samples, List<ShelfSearch.Term> terms, Set<Material> requestedTypes, boolean needsNames) {
    static final int MAX_TERMS = 12;

    private ShelfSearch(List<ItemStack> samples, List<Term> terms, Set<Material> requestedTypes) {
        this(samples, terms, requestedTypes, needsNames(terms));
    }

    private static boolean needsNames(List<Term> terms) {
        for (int i = 0; i < terms.size(); i++) if (!terms.get(i).phrase().startsWith("=")) return true;
        return false;
    }

    ShelfSearch(ItemStack sample, List<Term> terms) {
        this(terms.isEmpty() ? List.of(sample) : List.of(), terms, null);
    }

    static ShelfSearch request(Material type) {
        return requests(Set.of(type));
    }

    static ShelfSearch requests(Set<Material> types) {
        return new ShelfSearch(List.of(), List.of(), types);
    }

    static ShelfSearch missingPieces(PlacedStack group, PlayerInventory inventory) {
        if (group == null || !DisplaySupplies.visible(group)) return null;
        var missing = new ArrayList<ItemStack>();
        for (var supply : DisplaySupplies.count(group.items(), inventory)) {
            if (supply.carried() < supply.needed()) missing.add(supply.sample());
        }
        return missing.isEmpty() ? null : new ShelfSearch(missing, List.of(), null);
    }

    record Term(String phrase, int requested, boolean asciiInput) {
        Term(String phrase, int requested) {
            this(phrase, requested, ItemIds.ascii(phrase));
        }

        boolean complete(long count) { return count >= Math.max(1, requested); }

        String goalId() {
            if (requested == 0 || !asciiInput) return null;
            return (phrase.startsWith("=") ? phrase.substring(1) : phrase).replace(' ', '_');
        }
    }

    private static final Pattern QUANTITY = Pattern.compile("([1-9][0-9]{0,8})[xX×]\\s+(.+)");
    // Searches run on the server thread. Cache only the finite set of material names.
    private static final Map<Material, Target> MATERIALS = new EnumMap<>(Material.class);

    static ShelfSearch from(Player reader, ItemStack held) {
        return from(reader, held, MAX_TERMS);
    }

    static ShelfSearch orders(Player reader) {
        return from(reader, reader.getInventory().getItemInOffHand(), 1);
    }

    int quantity(Material output) {
        if (terms.isEmpty()) return 0;
        String id = ItemIds.id(output);
        for (var term : terms) if (id.equals(term.goalId())) return term.requested();
        return 0;
    }

    static ShelfSearch from(Player reader, ItemStack held, int pageLimit) {
        if (held.isEmpty() || ItemComponents.hidesName(held)) return null;
        var draft = held.getType() == Material.WRITABLE_BOOK ? ItemComponents.draft(held) : null;
        if (draft != null) {
            var pages = draft.pages();
            if (!pages.isEmpty()) {
                // Access Paper's lazy pages only when the previous visible page asks for another.
                int limit = Math.min(pageLimit, pages.size());
                if (limit == 1) return list(held, BookReading.textFor(reader, pages.getFirst()));
                var terms = new LinkedHashMap<String, Term>();
                for (int i = 0; i < limit; i++) {
                    if (!readPage(terms, BookReading.textFor(reader, pages.get(i)))) break;
                }
                return new ShelfSearch(held, List.copyOf(terms.values()));
            }
        }
        return new ShelfSearch(held, List.of());
    }

    static ShelfSearch list(ItemStack held, String page) {
        var terms = new LinkedHashMap<String, Term>();
        readPage(terms, page);
        return new ShelfSearch(held, List.copyOf(terms.values()));
    }

    private static boolean readPage(Map<String, Term> terms, String page) {
        boolean truncated = page.length() > 1024;
        if (truncated) page = page.substring(0, 1024);
        boolean entry = false;
        boolean more = false;
        var lines = page.lines().iterator();
        while (terms.size() < MAX_TERMS && lines.hasNext()) {
            String line = lines.next().strip();
            if (line.isEmpty()) continue;
            more = line.equals("+page");
            if (!line.startsWith("?")) continue;
            String phrase = clean(line.substring(1));
            if (phrase.isEmpty()) continue;
            int requested = 0;
            var quantity = QUANTITY.matcher(phrase);
            if (quantity.matches()) {
                requested = Integer.parseInt(quantity.group(1));
                phrase = quantity.group(2);
            }
            var term = selector(phrase, requested);
            if (term == null) continue;
            entry = true;
            terms.putIfAbsent(term.phrase(), term);
        }
        return entry && more && !truncated && terms.size() < MAX_TERMS;
    }

    private static String clean(String value) {
        return value.replace('_', ' ').strip();
    }

    private static String normalize(String value) {
        return clean(value).toLowerCase(Locale.ROOT);
    }

    // Use one key for the short and namespaced forms, distinct from a partial name search.
    private static Term selector(String input, int requested) {
        if (input.isEmpty()) return null;
        // A Unicode name can lowercase to an ASCII word. Keep searching names without sharing it as an ID.
        boolean ascii = ItemIds.ascii(input);
        String phrase = input.toLowerCase(Locale.ROOT);
        boolean exact = phrase.startsWith("=");
        if (exact) phrase = phrase.substring(1).stripLeading();
        if (phrase.startsWith("minecraft:")) {
            exact = true;
            phrase = phrase.substring("minecraft:".length()).stripLeading();
        }
        if (!exact) return new Term(phrase, requested, ascii);
        // Once stripped, a second namespace must never become valid when sharing this goal.
        if (!ascii || phrase.indexOf(':') >= 0 || phrase.isEmpty()) return null;
        return new Term("=" + phrase, requested, true);
    }

    static ShelfSearch phrase(String words) {
        var term = selector(clean(words), 0);
        return term == null ? null : new ShelfSearch(null, List.of(term));
    }

    boolean matches(ItemStack preview) {
        if (requestedTypes != null) {
            return preview != null && requestedTypes.contains(preview.getType()) && !ItemComponents.hidesName(preview);
        }
        if (!terms.isEmpty()) return matchesText(target(preview));
        for (int i = 0; i < samples.size(); i++) {
            if (samples.get(i).isSimilar(preview)) return true;
        }
        return false;
    }

    boolean matchesText(Target target) {
        if (target == null) return false;
        for (int i = 0; i < terms.size(); i++) if (target.matches(terms.get(i).phrase())) return true;
        return false;
    }

    boolean hasGoals() {
        for (Term term : terms) if (term.requested() > 0) return true;
        return false;
    }

    // Skip the actual list even when searching for books.
    long[] onHand(PlayerInventory inventory) {
        return count(Arrays.asList(inventory.getStorageContents()), inventory.getHeldItemSlot());
    }

    // An empty term list normally starts an exact sample search. A finished list must stop instead.
    ShelfSearch missing(PlayerInventory inventory) {
        if (terms.isEmpty()) return null;
        long[] counts = onHand(inventory);
        var remaining = new ArrayList<Term>(terms.size());
        for (int i = 0; i < counts.length; i++) {
            Term term = terms.get(i);
            if (!term.complete(counts[i])) remaining.add(term);
        }
        if (remaining.isEmpty()) return null;
        return remaining.size() == terms.size() ? this : new ShelfSearch(List.of(), List.copyOf(remaining), null);
    }

    long[] packed(List<ItemStack> contents) {
        return count(contents, -1);
    }

    long[] count(List<ItemStack> items, int skip) {
        long[] counts = new long[terms.size()];
        for (int slot = 0; slot < items.size(); slot++) {
            ItemStack item = items.get(slot);
            if (slot == skip || item == null || item.isEmpty()) continue;
            var target = target(item);
            if (target == null) continue;
            for (int i = 0; i < counts.length; i++) {
                if (target.matches(terms.get(i).phrase())) counts[i] += item.getAmount();
            }
        }
        return counts;
    }

    record Target(String material, String name) {
        boolean matches(String term) {
            if (term.startsWith("=")) return term.length() == material.length() + 1 && term.endsWith(material);
            return material.contains(term) || name.contains(term);
        }
    }

    Target target(ItemStack item) {
        if (ItemComponents.hidesName(item)) return null;
        var plain = MATERIALS.computeIfAbsent(item.getType(), type -> new Target(normalize(type.name()), ""));
        if (!needsNames) return plain;
        var name = ItemComponents.customName(item);
        return name == null ? plain : new Target(plain.material(), normalize(PlainTextComponentSerializer.plainText().serialize(name)));
    }
}
