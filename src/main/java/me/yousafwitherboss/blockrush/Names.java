package me.yousafwitherboss.blockrush;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.DyeColor;
import org.bukkit.Material;

import java.util.Map;

final class Names {

    private static final Map<String, TextColor> SPECIAL = Map.of(
            "GOLD_BLOCK", NamedTextColor.GOLD,
            "EMERALD_BLOCK", NamedTextColor.GREEN,
            "DIAMOND_BLOCK", NamedTextColor.AQUA,
            "BLACK", TextColor.color(0x7A7A80),
            "BLUE", TextColor.color(0x5C6BE6),
            "BROWN", TextColor.color(0xA9744A),
            "GRAY", TextColor.color(0x8A9296));

    private Names() {
    }

    static String colour(Material material) {
        return material.name().replace("_WOOL", "").replace("_CONCRETE", "");
    }

    static Component block(Material material) {
        String colour = colour(material);
        TextColor text = SPECIAL.get(colour);
        if (text == null) {
            text = NamedTextColor.WHITE;
            for (DyeColor dye : DyeColor.values()) {
                if (dye.name().equals(colour)) {
                    text = TextColor.color(dye.getColor().asRGB());
                }
            }
        }
        return Component.translatable(material.translationKey(), text);
    }
}
