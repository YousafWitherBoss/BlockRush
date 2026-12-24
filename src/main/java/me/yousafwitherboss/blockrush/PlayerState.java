package me.yousafwitherboss.blockrush;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

final class PlayerState {

    private final NamespacedKey key;
    private final Attribute locatorBar = Registry.ATTRIBUTE.get(NamespacedKey.minecraft("waypoint_transmit_range"));
    private final AttributeModifier hidden;

    PlayerState(BlockRush plugin) {
        key = new NamespacedKey(plugin, "before");
        hidden = new AttributeModifier(new NamespacedKey(plugin, "hidden"), -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1);
    }

    void save(Player player) {
        if (isSaved(player)) {
            return;
        }
        String value = player.getGameMode() + "|" + player.getAllowFlight() + "|" + Spot.of(player.getLocation());
        player.getPersistentDataContainer().set(key, PersistentDataType.STRING, value);
    }

    void hideFromLocatorBar(Player player, boolean hide) {
        AttributeInstance range = locatorBar == null ? null : player.getAttribute(locatorBar);
        if (range == null) {
            return;
        }
        range.removeModifier(hidden);
        if (hide) {
            range.addTransientModifier(hidden);
        }
    }

    boolean isSaved(Player player) {
        return player.getPersistentDataContainer().has(key, PersistentDataType.STRING);
    }

    Location savedLocation(Player player) {
        String value = player.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        if (value == null) {
            return null;
        }
        Spot spot = Spot.parse(value.split("\\|", 3)[2]);
        Location location = spot == null ? null : spot.location();
        return location == null ? player.getServer().getWorlds().getFirst().getSpawnLocation() : location;
    }

    void restore(Player player) {
        String value = player.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        if (value == null) {
            return;
        }
        player.getPersistentDataContainer().remove(key);
        String[] parts = value.split("\\|", 3);
        player.setGameMode(GameMode.valueOf(parts[0]));
        player.setAllowFlight(Boolean.parseBoolean(parts[1]));
        player.setCollidable(true);
        hideFromLocatorBar(player, false);
        player.setFallDistance(0);
        player.setFireTicks(0);
    }
}
