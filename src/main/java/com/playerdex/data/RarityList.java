package com.playerdex.data;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.playerdex.collection.Rarity;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class RarityList {
    private static final Gson GSON = new Gson();
    private static final String RESOURCE = "/assets/playerdex/rarity_defaults.json";
    private static final JsonObject DEFAULT_FILE = defaults();
    public static final Rules DEFAULTS = parse(DEFAULT_FILE);

    private final Path path;
    private volatile Rules rules = DEFAULTS;
    private volatile long revision;
    private boolean editable;
    void setEditable(boolean editable) { this.editable = editable; }
    public boolean editable() { return editable; }

    RarityList(Path path) { this.path = path; }

    public Path path() { return path; }
    public Rules rules() { return rules; }
    public long revision() { return revision; }

    public synchronized void reload() throws IOException {
        if (!editable) return;
        if (!Files.exists(path)) {
            var empty = DEFAULT_FILE.deepCopy();
            empty.add("players", new JsonArray());
            LocalJson.write(path, empty);
        }
        try {
            apply(read());
        } catch (IOException | RuntimeException failure) {
            Path backup = path.resolveSibling("rarity_list.broken-" + UUID.randomUUID() + ".json");
            if (Files.isRegularFile(path)) Files.copy(path, backup);
            throw new IOException(failure.getMessage(), failure);
        }
    }

    public synchronized void lockName(UUID id, String name) throws IOException {
        if (!editable || !rules.pending(name)) return;
        JsonObject data = read();
        Rules current = parse(merged(data));
        if (!current.pending(name)) return;
        for (var element : players(data)) {
            var player = element.getAsJsonObject();
            if (enabled(player) && optional(player, "uuid") == null && name.equalsIgnoreCase(optional(player, "name"))) {
                player.addProperty("uuid", id.toString());
                if (current.pin(id) != null) {
                    // The explicit UUID pin wins, and the old name cannot bind to a later owner.
                    player.addProperty("disabled", true);
                    player.addProperty("_status", "Disabled after locking: this UUID already has a pin.");
                }
                save(data);
                return;
            }
        }
    }

    public synchronized void set(UUID id, String name, Rarity tier) throws IOException {
        if (!editable) return;
        JsonObject data = read();
        JsonArray players = players(data);
        for (int i = 0; i < players.size(); i++) {
            var pin = players.get(i).getAsJsonObject();
            String uuid = optional(pin, "uuid");
            if (enabled(pin) && uuid != null && id.equals(UUID.fromString(uuid))) {
                if (tier == null) players.remove(i);
                else pin.addProperty("tier", tier.name());
                save(data);
                return;
            }
        }
        if (tier == null) return;
        var pin = new JsonObject();
        pin.addProperty("uuid", id.toString());
        pin.addProperty("name", name);
        pin.addProperty("tier", tier.name());
        players.add(pin);
        save(data);
    }

    public synchronized void removePending(String name) throws IOException {
        if (!editable) return;
        JsonObject data = read();
        JsonArray players = players(data);
        for (int i = 0; i < players.size(); i++) {
            var pin = players.get(i).getAsJsonObject();
            if (enabled(pin) && optional(pin, "uuid") == null && name.equalsIgnoreCase(optional(pin, "name"))) {
                players.remove(i);
                save(data);
                return;
            }
        }
    }

    public synchronized Path export() throws IOException {
        if (!editable) throw new IOException("Rarity editing is unavailable");
        var release = merged(read());
        parse(release);
        Path output = path.resolveSibling("rarity_list_export.json");
        LocalJson.write(output, release);
        return output;
    }

    private static JsonObject merged(JsonObject user) {
        var result = DEFAULT_FILE.deepCopy();
        var pins = new JsonArray();
        var custom = players(user);
        var overridden = new java.util.HashSet<String>();
        for (var element : custom) {
            var pin = element.getAsJsonObject();
            if (enabled(pin)) overridden.add(pinKey(pin));
        }
        for (var item : players(DEFAULT_FILE)) {
            if (!overridden.contains(pinKey(item.getAsJsonObject()))) pins.add(item);
        }
        for (var item : custom) pins.add(item);
        result.add("players", pins);
        if (user.has("tiers")) {
            var lengths = user.getAsJsonObject("tiers").getAsJsonObject("nameLength");
            if (lengths != null) merge(result.getAsJsonObject("tiers").getAsJsonObject("nameLength"), lengths);
        }
        return result;
    }

    private static String pinKey(JsonObject pin) {
        String uuid = optional(pin, "uuid");
        String name = optional(pin, "name");
        return uuid != null ? "uuid:" + uuid.toLowerCase(Locale.ROOT)
                : "name:" + (name == null ? "" : name.toLowerCase(Locale.ROOT));
    }

    private static JsonObject defaults() {
        try (var reader = new InputStreamReader(RarityList.class.getResourceAsStream(RESOURCE), StandardCharsets.UTF_8)) {
            return GSON.fromJson(reader, JsonObject.class);
        } catch (IOException failure) {
            throw new ExceptionInInitializerError(failure);
        }
    }

    private JsonObject read() throws IOException {
        var data = LocalJson.read(path, JsonObject.class);
        if (data == null) throw new IOException("The file is empty. Use a JSON object with a players list.");
        return data;
    }

    private void save(JsonObject data) throws IOException {
        Rules next = parse(merged(data));
        LocalJson.write(path, data);
        rules = next;
        revision++;
    }

    private void apply(JsonObject data) {
        rules = parse(merged(data));
        revision++;
    }

    private static JsonArray players(JsonObject data) {
        var players = data.getAsJsonArray("players");
        if (players == null) {
            players = new JsonArray();
            data.add("players", players);
        }
        return players;
    }

    private static boolean enabled(JsonObject player) {
        return !player.has("disabled") || !player.get("disabled").getAsBoolean();
    }

    private static String optional(JsonObject data, String key) {
        var value = data.get(key);
        return value == null || value.isJsonNull() ? null : value.getAsString();
    }

    private static Rules parse(JsonObject data) {
        var ids = new HashMap<UUID, Pin>();
        var pending = new HashMap<String, Pin>();
        int index = 0;
        for (var element : players(data)) {
            index++;
            try {
                var json = element.getAsJsonObject();
                if (!enabled(json)) continue;
                String uuidText = optional(json, "uuid");
                UUID id = uuidText == null ? null : UUID.fromString(uuidText);
                if (id != null && !id.toString().equalsIgnoreCase(uuidText)) throw new IllegalArgumentException("Invalid UUID.");
                String name = optional(json, "name");
                if (id == null && (name == null || !name.matches("[A-Za-z0-9_]{1,16}")))
                    throw new IllegalArgumentException("Enter a UUID or a valid Minecraft username.");
                var tags = new java.util.LinkedHashSet<String>();
                if (json.has("tags")) for (var tag : json.getAsJsonArray("tags")) {
                    if (!tag.isJsonPrimitive() || !tag.getAsJsonPrimitive().isString()) throw new IllegalArgumentException("Tags must be strings.");
                    String value = tag.getAsString().strip();
                    if (!value.isEmpty()) tags.add(value);
                }
                var pin = new Pin(tier(optional(json, "tier")), optional(json, "note"), List.copyOf(tags));
                var collision = id == null ? pending.putIfAbsent(name.toLowerCase(Locale.ROOT), pin) : ids.putIfAbsent(id, pin);
                if (collision != null) throw new IllegalArgumentException("Duplicate UUID or pending name.");
            } catch (RuntimeException failure) {
                throw new IllegalArgumentException("Player entry " + index + ": " + failure.getMessage(), failure);
            }
        }
        var merged = DEFAULT_FILE.getAsJsonObject("tiers").deepCopy();
        if (data.has("tiers")) merge(merged, data.getAsJsonObject("tiers"));
        return new Rules(Map.copyOf(ids), Map.copyOf(pending), tiers(merged.getAsJsonObject("nameLength")));
    }

    private static void merge(JsonObject base, JsonObject custom) {
        for (var field : custom.entrySet()) {
            var previous = base.get(field.getKey());
            if (previous instanceof JsonObject section && field.getValue() instanceof JsonObject overrides) merge(section, overrides);
            else base.add(field.getKey(), field.getValue());
        }
    }

    private static Map<String, Rarity> tiers(JsonObject values) {
        var result = new HashMap<String, Rarity>();
        values.entrySet().forEach(item -> result.put(item.getKey(), tier(item.getValue().getAsString())));
        return Map.copyOf(result);
    }

    private static Rarity tier(String name) {
        try { return Rarity.valueOf(name.toUpperCase(Locale.ROOT)); }
        catch (RuntimeException failure) { throw new IllegalArgumentException("Tier must be Common, Uncommon, Rare, Epic, or Legendary."); }
    }

    public record Pin(Rarity tier, String note, List<String> tags) {}
    public record Rules(Map<UUID, Pin> pins, Map<String, Pin> pendingNames, Map<String, Rarity> nameLength) {
        public Pin pin(UUID id) { return pins.get(id); }
        public Pin pin(DexEntry entry) {
            var pin = pin(entry.uuid());
            return pin == null ? DEFAULTS.pendingNames.get(entry.username().toLowerCase(Locale.ROOT)) : pin;
        }
        public boolean pending(String name) { return pendingNames.containsKey(name.toLowerCase(Locale.ROOT)); }
    }
}
