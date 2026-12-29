package io.github.saboooor.lumiview;

import java.util.LinkedHashMap;
import java.util.UUID;
import org.bukkit.entity.Player;

/** An offer is private until two nearby players independently choose one another. */
final class PartnerChoices<T> {
    record Choice<T>(UUID partner, T value, long expiresAt) {}

    private final LinkedHashMap<UUID, Choice<T>> pending = new LinkedHashMap<>();

    static boolean eligible(Player player) {
        return player != null && player.isOnline() && HologramGroup.ACTIVITY.visibleTo(player) && Sightline.visiblePlayer(player);
    }

    Choice<T> choose(UUID id, UUID partner, T value, long now) {
        var reply = pending.get(partner);
        if (reply == null || !reply.partner.equals(id)) {
            pending.putLast(id, new Choice<>(partner, value, now + 300));
            return null;
        }
        // Discard third-party offers too. A later round must start with fresh choices.
        forget(id);
        forget(partner);
        return reply;
    }

    Choice<T> pending(UUID id) { return pending.get(id); }

    boolean cancel(UUID id) { return pending.remove(id) != null; }

    void forget(UUID id) {
        if (pending.isEmpty()) return;
        pending.remove(id);
        pending.values().removeIf(choice -> choice.partner.equals(id));
    }

    void refresh(long now) {
        while (!pending.isEmpty() && pending.firstEntry().getValue().expiresAt <= now) pending.pollFirstEntry();
    }

    void clear() { pending.clear(); }
}
