package me.yousafwitherboss.blockrush;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

public record Spot(String world, double x, double y, double z, float yaw, float pitch) {

    static Spot of(Location location) {
        return new Spot(location.getWorld().getName(), location.getX(), location.getY(), location.getZ(),
                location.getYaw(), location.getPitch());
    }

    static Spot parse(String text) {
        if (text == null) {
            return null;
        }
        String[] parts = text.split(";");
        if (parts.length != 6) {
            return null;
        }
        try {
            return new Spot(parts[0], Double.parseDouble(parts[1]), Double.parseDouble(parts[2]), Double.parseDouble(parts[3]),
                    Float.parseFloat(parts[4]), Float.parseFloat(parts[5]));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    Location location() {
        World loaded = Bukkit.getWorld(world);
        return loaded == null ? null : new Location(loaded, x, y, z, yaw, pitch);
    }

    @Override
    public String toString() {
        return String.join(";", world, String.valueOf(x), String.valueOf(y), String.valueOf(z),
                String.valueOf(yaw), String.valueOf(pitch));
    }
}
