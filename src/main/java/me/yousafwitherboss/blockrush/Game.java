package me.yousafwitherboss.blockrush;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class Game {

    private enum Phase { WAITING, LOADING, COUNTDOWN, SHUFFLE, FIND, DROP, ENDING, RESTORING }

    private final BlockRush plugin;
    private final PlayerState states;

    private final Set<UUID> waiting = new LinkedHashSet<>();
    private final Set<UUID> alive = new LinkedHashSet<>();
    private final Set<UUID> out = new LinkedHashSet<>();
    private final Set<UUID> arriving = new HashSet<>();
    private final Set<UUID> returning = new HashSet<>();
    private final Map<UUID, Integer> falling = new HashMap<>();
    private final List<UUID> lostThisRound = new ArrayList<>();
    private final Deque<Runnable> moves = new ArrayDeque<>();

    private Phase phase = Phase.WAITING;
    private Region region;
    private Floor floor;
    private Material target;
    private Stage stage;
    private String forcedStage;
    private double forcedSeconds;
    private int round;
    private int replays;
    private int started;
    private int ticksLeft;
    private int clock;

    Game(BlockRush plugin) {
        this.plugin = plugin;
        this.states = new PlayerState(plugin);
    }

    private Settings settings() {
        return plugin.settings();
    }

    boolean isRunning() {
        return phase != Phase.WAITING;
    }

    boolean isPlaying(Player player) {
        UUID id = player.getUniqueId();
        return returning.contains(id) || isRunning() && (alive.contains(id) || out.contains(id));
    }

    boolean isAlive(Player player) {
        return isRunning() && alive.contains(player.getUniqueId());
    }

    boolean isFloor(Block block) {
        return isRunning() && region != null && region.contains(block);
    }

    boolean join(Player player) {
        return waiting.add(player.getUniqueId());
    }

    int waitingCount() {
        return waiting.size();
    }

    boolean leave(Player player) {
        UUID id = player.getUniqueId();
        if (waiting.remove(id)) {
            return true;
        }
        if (!alive.remove(id) & !out.remove(id)) {
            return false;
        }
        falling.remove(id);
        lostThisRound.remove(id);
        sendBack(player);
        return true;
    }

    void quit(Player player) {
        UUID id = player.getUniqueId();
        waiting.remove(id);
        alive.remove(id);
        out.remove(id);
        falling.remove(id);
        arriving.remove(id);
        returning.remove(id);
        lostThisRound.remove(id);
    }

    void returned(Player player) {
        if (states.isSaved(player)) {
            Bukkit.getScheduler().runTask(plugin, () -> sendBack(player));
        }
    }

    void respawned(Player player) {
        UUID id = player.getUniqueId();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (out.contains(id)) {
                watch(id);
            } else {
                returned(player);
            }
        });
    }

    void start(CommandSender host) {
        if (isRunning()) {
            host.sendMessage(settings().chat("running"));
            return;
        }
        Region selected = plugin.arena().floor();
        World world = selected == null ? null : selected.bukkitWorld();
        if (world == null) {
            host.sendMessage(settings().chat("no-floor"));
            return;
        }
        waiting.removeIf(id -> Bukkit.getPlayer(id) == null);
        if (waiting.size() < settings().minPlayers) {
            host.sendMessage(settings().chat("not-enough", number("count", settings().minPlayers)));
            return;
        }

        phase = Phase.LOADING;
        region = selected;
        CompletableFuture<?>[] chunks = Floor.chunks(selected).stream()
                .map(key -> world.getChunkAtAsync((int) (long) key, (int) (key >> 32)))
                .toArray(CompletableFuture[]::new);
        CompletableFuture.allOf(chunks).thenRun(() -> Bukkit.getScheduler().runTask(plugin, () -> begin(host)));
    }

    private void begin(CommandSender host) {
        if (phase != Phase.LOADING) {
            return;
        }
        if (Floor.hasContainers(region)) {
            host.sendMessage(settings().chat("has-containers"));
            phase = Phase.WAITING;
            return;
        }
        floor = new Floor(region);
        plugin.backup(floor);
        floor.keepLoaded(plugin, true);
        round = 0;
        replays = 0;
        target = null;
        stage = currentStage(1);
        floor.shuffle(stage, settings().blocks);
        floor.work(Integer.MAX_VALUE);

        alive.addAll(waiting);
        waiting.clear();
        started = alive.size();

        int index = 0;
        for (UUID id : alive) {
            Location spot = floor.spot(index++, started);
            moves.add(() -> enterFloor(id, spot));
        }
        setPhase(Phase.COUNTDOWN, settings().countdown * 20);
    }

    private void enterFloor(UUID id, Location spot) {
        Player player = Bukkit.getPlayer(id);
        if (player == null || !alive.contains(id)) {
            return;
        }
        if (player.isDead()) {
            alive.remove(id);
            return;
        }
        states.save(player);
        player.leaveVehicle();
        player.closeInventory();
        player.setGameMode(GameMode.ADVENTURE);
        player.setAllowFlight(false);
        player.setGliding(false);
        player.setCollidable(false);
        states.hideFromLocatorBar(player, true);
        player.setFallDistance(0);
        player.setFireTicks(0);
        spot.setYaw(player.getYaw());
        arriving.add(id);
        player.teleportAsync(spot).whenComplete((done, error) -> arriving.remove(id));
    }

    void tick() {
        if (phase == Phase.WAITING || phase == Phase.LOADING) {
            return;
        }
        clock++;
        for (int i = 0; i < settings().teleportsPerTick && !moves.isEmpty(); i++) {
            moves.poll().run();
        }
        boolean floorReady = floor.work(settings().blocksPerTick);

        if (phase == Phase.RESTORING) {
            if (floorReady && moves.isEmpty() && returning.isEmpty()) {
                floor.keepLoaded(plugin, false);
                floor = null;
                region = null;
                phase = Phase.WAITING;
            }
            return;
        }
        if (phase == Phase.ENDING) {
            if (--ticksLeft <= 0) {
                restore();
            }
            return;
        }
        if (phase != Phase.COUNTDOWN) {
            checkFalling();
        }
        if (alive.isEmpty() && lostThisRound.isEmpty() || phase != Phase.DROP && started > 1 && alive.size() == 1) {
            finish(alive);
            return;
        }

        switch (phase) {
            case COUNTDOWN -> {
                if (ticksLeft % 20 == 0 && ticksLeft <= 100 && ticksLeft > 0) {
                    title(alive, settings().text("title-start", number("seconds", ticksLeft / 20)), settings().text("subtitle-start"), 1000);
                    sound(alive, "block.note_block.hat", 1f);
                }
                if (--ticksLeft <= 0) {
                    nextRound();
                }
            }
            case SHUFFLE -> {
                if (floorReady && moves.isEmpty() && arriving.isEmpty()) {
                    announce();
                }
            }
            case FIND -> find();
            case DROP -> {
                if (floorReady && --ticksLeft <= 0) {
                    settle();
                }
            }
            default -> {
            }
        }
    }

    private Stage currentStage(int nextRound) {
        Stage forced = forcedStage == null ? null : settings().stage(forcedStage);
        return forced != null ? forced : settings().stageFor(nextRound);
    }

    private void nextRound() {
        round++;
        lostThisRound.clear();
        stage = currentStage(round);
        floor.shuffle(stage, settings().blocks);
        setPhase(Phase.SHUFFLE, 0);
    }

    private void announce() {
        target = floor.randomBlock(target);
        double seconds = seconds();
        Component block = Names.block(target);
        title(alive, block, settings().text("subtitle-round", number("round", round)), (long) (seconds * 1000));
        sound(alive, "block.note_block.pling", 1.6f);
        setPhase(Phase.FIND, (int) Math.round(seconds * 20));
    }

    private double seconds() {
        return forcedSeconds > 0 ? forcedSeconds : stage.seconds();
    }

    private void find() {
        ticksLeft--;
        if (ticksLeft <= 0) {
            floor.dropAllExcept(target);
            sound(alive, "block.piston.contract", 0.8f);
            setPhase(Phase.DROP, (int) Math.round(stage.dropSeconds() * 20));
            return;
        }
        if (ticksLeft % 20 == 0 && ticksLeft <= 60) {
            sound(alive, "block.note_block.hat", 1.2f);
        }
    }

    private void checkFalling() {
        if (clock % 2 != 0) {
            return;
        }
        Region outArea = plugin.arena().out();
        World world = region.bukkitWorld();
        boolean checkOut = outArea != null && outArea.world().equals(region.world());
        for (UUID id : List.copyOf(alive)) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                alive.remove(id);
                continue;
            }
            if (arriving.contains(id)) {
                continue;
            }
            Location location = player.getLocation();
            if (location.getWorld() != world || player.isDead()) {
                knockOut(player);
                continue;
            }
            if (location.getY() >= region.minY() + 0.5) {
                falling.remove(id);
                if (checkOut && outArea.contains(location)) {
                    knockOut(player);
                }
                continue;
            }
            int since = falling.computeIfAbsent(id, key -> clock);
            if (clock - since >= settings().fallTicks || player.isInLava() || checkOut && outArea.contains(location)) {
                knockOut(player);
            }
        }
    }

    void knockOut(Player player) {
        UUID id = player.getUniqueId();
        if (!alive.remove(id)) {
            return;
        }
        out.add(id);
        falling.remove(id);
        lostThisRound.add(id);
        title(List.of(id), settings().text("title-out"), settings().text("subtitle-out", number("round", round)), 2000);
        moves.add(() -> watch(id));
    }

    private void watch(UUID id) {
        Player player = Bukkit.getPlayer(id);
        if (player == null || player.isDead() || !out.contains(id)) {
            return;
        }
        player.setGameMode(GameMode.SPECTATOR);
        player.setFireTicks(0);
        player.setFallDistance(0);
        player.teleportAsync(plugin.arena().spectate());
    }

    private void settle() {
        for (UUID id : List.copyOf(alive)) {
            Player player = Bukkit.getPlayer(id);
            Location location = player == null ? null : player.getLocation();
            if (location == null) {
                alive.remove(id);
            } else if (location.getWorld() != region.bukkitWorld() || !region.covers(location)
                    || location.getY() < region.minY() + 0.9 || location.getY() > region.minY() + 5) {
                knockOut(player);
            }
        }

        if (alive.isEmpty() && started > 1 && !lostThisRound.isEmpty()) {
            if (replays++ < settings().maxReplays) {
                replay();
            } else {
                finish(lostThisRound);
            }
            return;
        }
        if (alive.isEmpty() || alive.size() == 1 && started > 1) {
            finish(alive);
            return;
        }

        replays = 0;
        if (!lostThisRound.isEmpty()) {
            TagResolver left = number("alive", alive.size());
            broadcast(lostThisRound.size() > 5
                    ? settings().chat("round-out-many", number("count", lostThisRound.size()), left)
                    : settings().chat("round-out", names(lostThisRound), left));
        }
        nextRound();
    }

    private void replay() {
        broadcast(settings().chat("replay"));
        List<UUID> back = List.copyOf(lostThisRound);
        for (int i = 0; i < back.size(); i++) {
            UUID id = back.get(i);
            Location spot = floor.spot(i, back.size());
            out.remove(id);
            alive.add(id);
            moves.add(() -> enterFloor(id, spot));
        }
        nextRound();
    }

    private void finish(Collection<UUID> winners) {
        List<UUID> won = winners.stream().filter(id -> Bukkit.getPlayer(id) != null).toList();
        if (won.isEmpty()) {
            broadcast(settings().chat("no-winner"));
        } else {
            broadcast(settings().chat("winner", names(won), number("round", round)));
            title(everyone(), settings().text("title-win", names(won)), settings().text("subtitle-win"), 4000);
            sound(everyone(), "ui.toast.challenge_complete", 1f);
            for (UUID id : won) {
                String name = Bukkit.getPlayer(id).getName();
                for (String command : settings().winCommands) {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command.replace("%player%", name));
                }
            }
        }
        floor.shuffle(stage, settings().blocks);
        setPhase(Phase.ENDING, 100);
    }

    boolean stop() {
        if (phase == Phase.WAITING || phase == Phase.RESTORING) {
            return false;
        }
        broadcast(settings().chat("stopped"));
        if (phase == Phase.LOADING) {
            phase = Phase.WAITING;
            return true;
        }
        restore();
        return true;
    }

    private void restore() {
        moves.clear();
        for (UUID id : everyone()) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                moves.add(() -> sendBack(player));
            }
        }
        falling.clear();
        arriving.clear();
        lostThisRound.clear();
        floor.restore();
        setPhase(Phase.RESTORING, 0);
    }

    private void sendBack(Player player) {
        alive.remove(player.getUniqueId());
        out.remove(player.getUniqueId());
        if (!player.isOnline() || player.isDead()) {
            return;
        }
        Location location = states.savedLocation(player);
        if (location == null) {
            return;
        }
        UUID id = player.getUniqueId();
        returning.add(id);
        player.teleportAsync(location).whenComplete((done, error) -> {
            if (returning.remove(id)) {
                states.restore(player);
            }
        });
    }

    void shutdown() {
        if (floor == null) {
            return;
        }
        List<UUID> players = everyone();
        players.addAll(returning);
        returning.clear();
        for (UUID id : players) {
            Player player = Bukkit.getPlayer(id);
            Location location = player == null ? null : states.savedLocation(player);
            if (location != null) {
                player.teleport(location);
                states.restore(player);
            }
        }
        floor.restore();
        floor.work(Integer.MAX_VALUE);
        floor.keepLoaded(plugin, false);
    }

    void forceStage(String name) {
        forcedStage = name;
    }

    void forceSeconds(double seconds) {
        forcedSeconds = seconds;
    }

    Component status() {
        Stage shown = stage == null ? currentStage(1) : stage;
        return settings().chat("status", number("round", round), number("alive", alive.size()),
                Placeholder.unparsed("stage", shown.name()),
                Placeholder.unparsed("time", String.valueOf(forcedSeconds > 0 ? forcedSeconds : shown.seconds())));
    }

    private void setPhase(Phase next, int ticks) {
        phase = next;
        ticksLeft = ticks;
    }

    private List<UUID> everyone() {
        List<UUID> all = new ArrayList<>(alive);
        all.addAll(out);
        return all;
    }

    private void broadcast(Component message) {
        for (UUID id : phase == Phase.LOADING ? waiting : everyone()) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                player.sendMessage(message);
            }
        }
    }

    private void title(Collection<UUID> players, Component title, Component subtitle, long millis) {
        Title shown = Title.title(title, subtitle, Title.Times.times(Duration.ZERO, Duration.ofMillis(millis), Duration.ofMillis(250)));
        for (UUID id : players) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                player.showTitle(shown);
            }
        }
    }

    private void sound(Collection<UUID> players, String key, float pitch) {
        Sound sound = Sound.sound(Key.key(key), Sound.Source.MASTER, 1f, pitch);
        for (UUID id : players) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                player.playSound(sound);
            }
        }
    }

    private TagResolver names(Collection<UUID> players) {
        List<String> names = new ArrayList<>();
        for (UUID id : players) {
            String name = Bukkit.getOfflinePlayer(id).getName();
            if (name != null) {
                names.add(name);
            }
        }
        Collections.sort(names);
        int more = names.size() - 5;
        String text = String.join(", ", names.subList(0, Math.min(5, names.size())));
        return Placeholder.unparsed("names", more > 0 ? text + " +" + more : text);
    }

    private static TagResolver number(String key, int value) {
        return Placeholder.unparsed(key, String.valueOf(value));
    }
}
