package me.yousafwitherboss.blockrush;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

public final class Wand implements Listener, TabExecutor {

    private final BlockRush plugin;
    private final NamespacedKey key;
    private final Map<UUID, Location[]> floorCorners = new HashMap<>();
    private final Map<UUID, Location[]> outCorners = new HashMap<>();

    Wand(BlockRush plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "wand");
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use the wand.");
            return true;
        }
        boolean out = args.length > 0 && args[0].equalsIgnoreCase("out");
        String type = out ? "out" : "floor";

        ItemStack item = new ItemStack(out ? Material.BREEZE_ROD : Material.BLAZE_ROD);
        item.editMeta(meta -> {
            meta.displayName(Component.text(out ? "Out Area Wand" : "Floor Wand", out ? NamedTextColor.RED : NamedTextColor.GOLD)
                    .decoration(TextDecoration.ITALIC, false));
            meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, type);
        });
        player.getInventory().addItem(item);
        player.sendMessage(plugin.settings().chat("wand", Placeholder.unparsed("type", out ? "out area" : "floor")));
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        return args.length == 1 ? Stream.of("floor", "out").filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList() : List.of();
    }

    private String wandType(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return null;
        }
        return item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (block == null || event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        String type = wandType(event.getItem());
        Player player = event.getPlayer();
        if (type == null || !player.hasPermission("blockrush.host")) {
            return;
        }
        event.setCancelled(true);

        boolean out = type.equals("out");
        Location[] corners = (out ? outCorners : floorCorners).computeIfAbsent(player.getUniqueId(), id -> new Location[2]);
        int index = event.getAction() == Action.LEFT_CLICK_BLOCK ? 0 : 1;
        corners[index] = block.getLocation();
        player.sendMessage(plugin.settings().chat("corner",
                Placeholder.unparsed("number", String.valueOf(index + 1)),
                Placeholder.unparsed("pos", block.getX() + ", " + block.getY() + ", " + block.getZ())));

        if (corners[0] == null || corners[1] == null || corners[0].getWorld() != corners[1].getWorld()) {
            return;
        }
        Region region = Region.between(corners[0], corners[1]);
        if (out) {
            plugin.arena().setOut(region);
            player.sendMessage(plugin.settings().chat("out-saved"));
        } else {
            saveFloor(player, region);
        }
    }

    private void saveFloor(Player player, Region region) {
        Settings settings = plugin.settings();
        if (plugin.game().isRunning()) {
            player.sendMessage(settings.chat("running"));
        } else if (region.minY() != region.maxY()) {
            player.sendMessage(settings.chat("not-flat"));
        } else if (region.area() > settings.maxFloorBlocks) {
            player.sendMessage(settings.chat("too-big",
                    Placeholder.unparsed("size", String.valueOf(region.area())),
                    Placeholder.unparsed("limit", String.valueOf(settings.maxFloorBlocks))));
        } else {
            plugin.arena().setFloor(region);
            player.sendMessage(settings.chat("floor-saved",
                    Placeholder.unparsed("width", String.valueOf(region.width())),
                    Placeholder.unparsed("length", String.valueOf(region.length()))));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBreak(BlockBreakEvent event) {
        if (wandType(event.getPlayer().getInventory().getItemInMainHand()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        floorCorners.remove(event.getPlayer().getUniqueId());
        outCorners.remove(event.getPlayer().getUniqueId());
    }
}
