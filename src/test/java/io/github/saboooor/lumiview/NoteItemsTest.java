package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.junit.jupiter.api.Test;

class NoteItemsTest {
    @Test
    void translatedEnchantmentsKeepTheirLevelButLoseInteractiveStylesAndExtraContent() {
        var description = Component.translatable("enchantment.minecraft.efficiency")
                .clickEvent(ClickEvent.runCommand("/op someone")).hoverEvent(Component.text("PRIVATE"))
                .append(Component.text("\nother line"));
        assertEquals(Component.translatable("enchantment.minecraft.efficiency", NamedTextColor.LIGHT_PURPLE)
                        .appendSpace().append(Component.translatable("enchantment.level.4")),
                NoteItems.effect(description, 4, 5, false));
        assertEquals(Component.translatable("enchantment.minecraft.mending", NamedTextColor.LIGHT_PURPLE),
                NoteItems.effect(Component.translatable("enchantment.minecraft.mending"), 1, 1, false));
        assertEquals(Component.translatable("enchantment.minecraft.efficiency", NamedTextColor.LIGHT_PURPLE)
                        .appendSpace().append(Component.text(40)), NoteItems.effect(description, 40, 5, false));
    }

    @Test
    void cursesUseRedSafeNamesAndNeverVanishBehindAnEmptyDescription() {
        var warning = Component.translatable("enchantment.minecraft.binding_curse")
                .clickEvent(ClickEvent.suggestCommand("/private")).append(Component.text("private"));
        assertEquals(Component.translatable("enchantment.minecraft.binding_curse", NamedTextColor.RED),
                NoteItems.effect(warning, 1, 1, true));
        assertEquals(Component.text("Curse", NamedTextColor.RED), NoteItems.effect(Component.empty(), 1, 1, true));
        assertEquals(Component.text("Unlucky", NamedTextColor.RED), NoteItems.effectName(Component.text("Unlucky"), true));
    }

    @Test
    void customEnchantmentsAreBoundedPlainCaptionsEvenWithInvalidTranslationKeys() {
        var description = Component.text("  Careful\n\t Cutting  ").clickEvent(ClickEvent.suggestCommand("/private"));
        assertEquals(Component.text("Careful Cutting", NamedTextColor.LIGHT_PURPLE), NoteItems.effect(description, 1, 1, false));
        assertEquals(Component.text("enchantment. line", NamedTextColor.LIGHT_PURPLE),
                NoteItems.effect(Component.translatable("enchantment.\nline"), 1, 1, false));
        assertEquals(Component.text("a".repeat(24) + "…", NamedTextColor.LIGHT_PURPLE),
                NoteItems.effect(Component.text("a".repeat(100)), 1, 1, false));
        assertNull(NoteItems.effect(Component.empty(), 1, 1, false));
    }
}
