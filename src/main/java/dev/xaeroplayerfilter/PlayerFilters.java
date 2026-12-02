package dev.xaeroplayerfilter;

import com.google.common.collect.Iterators;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

public final class PlayerFilters {
    public enum Surface { MAP, WORLD }
    public enum Mode {
        ALL, SELECTED, OFF;

        public Mode next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    public record PlayerRule(String name, boolean map, boolean world) {
        public boolean includes(Surface surface) {
            return surface == Surface.MAP ? map : world;
        }
    }

    private record Settings(Mode map, Mode world, List<PlayerRule> players, Boolean distantModels) {}

    private static final Logger LOGGER = LoggerFactory.getLogger("XaeroSee");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("xaero-player-filter.json");
    private static final Map<String, PlayerRule> PLAYERS = new LinkedHashMap<>();
    private static Mode map = Mode.ALL;
    private static Mode world = Mode.ALL;
    private static boolean distantModels = true;

    private PlayerFilters() {}

    public static Mode mode(Surface surface) {
        return surface == Surface.MAP ? map : world;
    }

    static boolean distantModels() {
        return distantModels;
    }

    static void toggleDistantModels() {
        distantModels = !distantModels;
    }

    static List<PlayerRule> players() {
        return new ArrayList<>(PLAYERS.values());
    }

    static boolean contains(String name) {
        return PLAYERS.containsKey(key(name));
    }

    static boolean validName(String name) {
        return name != null && !name.isBlank() && name.length() <= 32
            && name.codePoints().noneMatch(ch -> Character.isWhitespace(ch) || Character.isISOControl(ch));
    }

    static boolean add(String name) {
        if (!validName(name) || contains(name)) {
            return false;
        }
        PLAYERS.put(key(name), new PlayerRule(name, true, true));
        return true;
    }

    static void remove(String name) {
        PLAYERS.remove(key(name));
    }

    static void toggle(PlayerRule rule, Surface surface) {
        PLAYERS.put(key(rule.name()), new PlayerRule(
            rule.name(), rule.map() ^ (surface == Surface.MAP), rule.world() ^ (surface == Surface.WORLD)
        ));
    }

    static void cycleMode(Surface surface) {
        switch (surface) {
            case MAP -> map = map.next();
            case WORLD -> world = world.next();
        }
    }

    public static <T> Iterator<T> filter(Iterator<T> players, Surface surface, Function<T, UUID> id) {
        return switch (mode(surface)) {
            case ALL -> players;
            case OFF -> Collections.emptyIterator();
            case SELECTED -> Iterators.filter(players, player -> allows(id.apply(player), surface));
        };
    }

    public static boolean allows(UUID id, Surface surface) {
        Mode mode = mode(surface);
        if (mode != Mode.SELECTED) {
            return mode == Mode.ALL;
        }

        var connection = Minecraft.getInstance().getConnection();
        if (connection == null) {
            return false;
        }
        PlayerInfo info = connection.getPlayerInfo(id);
        if (info == null) {
            info = connection.getSeenPlayers().get(id);
        }
        return info != null && includes(info.getProfile().name(), surface);
    }

    public static boolean allowsMapName(String name) {
        return switch (map) {
            case ALL -> true;
            case OFF -> false;
            case SELECTED -> includes(name, Surface.MAP);
        };
    }

    static boolean allowsWorldName(String name) {
        return world == Mode.ALL || (world == Mode.SELECTED && includes(name, Surface.WORLD));
    }

    private static boolean includes(String name, Surface surface) {
        var rule = PLAYERS.get(key(name));
        return rule != null && rule.includes(surface);
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    static void load() {
        if (!Files.isRegularFile(FILE)) {
            return;
        }
        try (var reader = Files.newBufferedReader(FILE)) {
            Settings settings = GSON.fromJson(reader, Settings.class);
            if (settings == null) {
                return;
            }
            map = settings.map() == null ? Mode.ALL : settings.map();
            world = settings.world() == null ? Mode.ALL : settings.world();
            distantModels = settings.distantModels() == null || settings.distantModels();
            if (settings.players() != null) {
                for (var rule : settings.players()) {
                    if (rule != null && validName(rule.name())) {
                        PLAYERS.put(key(rule.name()), rule);
                    }
                }
            }
        } catch (IOException | RuntimeException error) {
            LOGGER.warn("Could not read {}", FILE, error);
        }
    }

    static boolean save() {
        Path temporary = FILE.resolveSibling(FILE.getFileName() + ".tmp");
        try {
            Files.createDirectories(FILE.getParent());
            try (var writer = Files.newBufferedWriter(temporary)) {
                GSON.toJson(new Settings(map, world, players(), distantModels), writer);
            }
            try {
                Files.move(temporary, FILE, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, FILE, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException | RuntimeException error) {
            LOGGER.warn("Could not save {}", FILE, error);
            return false;
        }
    }
}
