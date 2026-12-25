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
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;

public final class RarityList {
    private static final String RESOURCE = "/assets/playerdex/rarity_defaults.json";
    private static final int BACKUPS = 5;
    public static final int TAG_LIMIT = 4;
    public static final List<String> COLORS = List.of("neutral", "teal", "plum", "rose", "moss", "ink");
    public static final List<String> ICONS = List.of("none", "star", "book", "camera", "flag");
    private static final JsonObject DEFAULT_FILE = defaults();
    public static final Rules DEFAULTS = parse(DEFAULT_FILE);

    private final Path path;
    private volatile Rules rules = DEFAULTS;
    private volatile Map<String, Profile> profiles = Map.of();
    private volatile long revision;
    private volatile boolean editable;

    RarityList(Path path) { this.path = path; }
    void setEditable(boolean editable) { this.editable = editable; }
    public boolean editable() { return editable; }
    public Path path() { return path; }
    public Rules rules() { return rules; }
    public long revision() { return revision; }

    void copyTourRules(RarityList source, boolean collection) {
        editable = true;
        rules = collection ? source.rules : new Rules(Map.of(), Map.of(), DEFAULTS.nameLength(), Map.of(), Map.of());
        profiles = collection ? source.profiles : Map.of();
    }

    public synchronized void reload() throws IOException {
        if (!editable) return;
        try {
            if (Files.notExists(path)) {
                save(blank());
                return;
            }
            var data = raw();
            if (migrate(data)) save(data);
            else publish(data, parse(merged(data)));
        } catch (IOException | RuntimeException failure) {
            if (Files.isRegularFile(path)) Files.copy(path, path.resolveSibling("rarity_list.broken-" + UUID.randomUUID() + ".json"));
            throw new IOException(failure.getMessage(), failure);
        }
    }

    public boolean needsName(UUID id, String name) {
        if (!editable || !validName(name)) return false;
        var stored = rules.players().get(key(id, null));
        return rules.pending(name) || stored != null && !name.equals(stored.name());
    }

    public synchronized void lockName(UUID id, String name) throws IOException {
        if (!needsName(id, name)) return;
        var data = read();
        var effective = parse(merged(data));
        var pending = effective.players().get(key(null, name));
        var existing = effective.players().get(key(id, null));
        if (pending != null && effective.pending(name)) {
            // A UUID pin wins. The name-only match is suppressed so a later owner cannot inherit it.
            replace(data, pending.ref(), DEFAULTS.players().containsKey(pending.ref().key()) ? tombstone(pending.ref()) : null);
            if (existing == null) existing = pending;
        }
        if (existing == null) return;
        var current = new Player(id, name, existing.tier(), existing.note(), existing.tags());
        if (!current.equals(effective.players().get(key(id, null))) || pending != null) {
            replace(data, current.ref(), encode(current));
            // The mod makes this change by itself. It must not use up an undo step.
            save(data, false);
        }
    }

    public synchronized void set(UUID id, String name, Rarity tier) throws IOException {
        update(new Ref(id, name), player -> new Player(player.uuid(), player.name(), tier, player.note(), player.tags()));
    }

    public synchronized void update(Ref ref, UnaryOperator<Player> change) throws IOException {
        if (!editable) return;
        var data = read();
        var current = parse(merged(data)).players().get(ref.key());
        if (current == null) current = new Player(ref.uuid(), ref.name(), null, "", List.of());
        else if (validName(ref.name()) && ref.uuid() != null) current = new Player(current.uuid(), ref.name(), current.tier(), current.note(), current.tags());
        var next = change.apply(current);
        if (!ref.key().equals(next.ref().key())) throw new IOException("A player edit cannot change its identity.");
        if (next.equals(current)) return;
        replace(data, ref, encode(next));
        save(data);
    }

    public synchronized void remove(Ref ref) throws IOException {
        if (!editable) return;
        var data = read();
        replace(data, ref, DEFAULTS.players().containsKey(ref.key()) ? tombstone(ref) : null);
        save(data);
    }

    public Profile cached(String name) { return editable && validName(name) ? profiles.get(fold(name)) : null; }

    public synchronized void cache(Profile profile) throws IOException {
        if (!editable || !validName(profile.name())) return;
        var data = read();
        var cache = data.has("resolvedProfiles") ? data.getAsJsonObject("resolvedProfiles") : new JsonObject();
        var item = new JsonObject();
        item.addProperty("uuid", profile.uuid().toString());
        item.addProperty("name", profile.name());
        item.addProperty("lastChecked", profile.lastChecked());
        cache.add(fold(profile.name()), item);
        data.add("resolvedProfiles", cache);
        save(data, false);
    }

    public synchronized Profile cached(UUID id) {
        if (!editable || id == null) return null;
        return profiles.values().stream().filter(profile -> profile.uuid().equals(id))
                .max(java.util.Comparator.comparingLong(Profile::lastChecked)).orElse(null);
    }

    public synchronized TagDefinition createTag(String label, String color, String icon) throws IOException {
        var tag = new TagDefinition("tag-" + UUID.randomUUID().toString().substring(0, 12), label, color, icon);
        setTag(tag);
        return tag;
    }

    public synchronized void setTag(TagDefinition tag) throws IOException {
        if (!editable) return;
        var data = read();
        var all = tagMap(merged(data));
        all.put(tag.id(), tag);
        writeTags(data, all);
    }

    public synchronized void reorderTag(String id, int step) throws IOException {
        if (!editable) return;
        var data = read();
        var tags = new ArrayList<>(tagMap(merged(data)).values());
        int index = -1;
        for (int i = 0; i < tags.size(); i++) if (tags.get(i).id().equals(id)) index = i;
        int to = index + step;
        if (index < 0 || to < 0 || to >= tags.size()) return;
        Collections.swap(tags, index, to);
        var replacement = new LinkedHashMap<String, TagDefinition>();
        tags.forEach(tag -> replacement.put(tag.id(), tag));
        writeTags(data, replacement);
    }

    public synchronized void deleteTag(String id) throws IOException {
        if (!editable) return;
        var data = read();
        var effective = parse(merged(data));
        var tags = new LinkedHashMap<>(effective.tags());
        tags.remove(id);
        var suppressed = data.has("removedTags") ? data.getAsJsonArray("removedTags") : new JsonArray();
        if (DEFAULTS.tags().containsKey(id)) suppressed.add(id);
        data.add("removedTags", suppressed);
        for (var player : effective.players().values()) if (player.tags().contains(id)) {
            var updated = new Player(player.uuid(), player.name(), player.tier(), player.note(),
                    player.tags().stream().filter(tag -> !tag.equals(id)).toList());
            replace(data, player.ref(), encode(updated));
        }
        writeTags(data, tags);
    }

    public synchronized boolean undo() throws IOException {
        if (!editable || Files.notExists(backup(1))) return false;
        var previous = LocalJson.read(backup(1), JsonObject.class);
        if (previous == null) return false;
        // Looked-up names are not an edit, so keep them.
        var current = raw();
        if (current.has("resolvedProfiles")) previous.add("resolvedProfiles", current.get("resolvedProfiles"));
        save(previous, false);
        for (int index = 1; index <= BACKUPS; index++) {
            if (index < BACKUPS && Files.exists(backup(index + 1))) {
                Files.move(backup(index + 1), backup(index), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } else {
                Files.deleteIfExists(backup(index));
                break;
            }
        }
        return true;
    }

    public synchronized Path export() throws IOException {
        if (!editable) throw new IOException("Rarity editing is unavailable");
        var release = merged(read());
        parse(release);
        Path output = path.resolveSibling("rarity_list_export.json");
        LocalJson.write(output, release);
        return output;
    }

    private void writeTags(JsonObject data, Map<String, TagDefinition> tags) throws IOException {
        data.add("tagDefinitions", encodeTags(tags));
        save(data);
    }

    private JsonObject raw() throws IOException {
        var data = LocalJson.read(path, JsonObject.class);
        if (data == null) throw new IOException("Use a JSON object containing a players array.");
        return data;
    }

    private JsonObject read() throws IOException {
        var data = raw();
        migrate(data);
        return data;
    }

    private Path backup(int number) { return path.resolveSibling("rarity_list.backup." + number + ".json"); }

    private void save(JsonObject data) throws IOException { save(data, true); }

    private void save(JsonObject data, boolean undoable) throws IOException {
        Rules next = parse(merged(data));
        var cache = parseProfiles(data);
        if (undoable && Files.isRegularFile(path)) {
            for (int index = BACKUPS; index > 1; index--) {
                if (Files.exists(backup(index - 1))) Files.copy(backup(index - 1), backup(index), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            Files.copy(path, backup(1), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        LocalJson.write(path, data);
        rules = next;
        profiles = cache;
        revision++;
    }

    private void publish(JsonObject data, Rules next) {
        var cache = parseProfiles(data);
        rules = next;
        profiles = cache;
        revision++;
    }

    private static Map<String, Profile> parseProfiles(JsonObject data) {
        var result = new LinkedHashMap<String, Profile>();
        if (data.has("resolvedProfiles")) data.getAsJsonObject("resolvedProfiles").entrySet().forEach(field -> {
            var value = field.getValue().getAsJsonObject();
            String name = str(value, "name");
            if (validName(name) && value.has("lastChecked")) {
                var profile = new Profile(UUID.fromString(str(value, "uuid")), name, value.get("lastChecked").getAsLong());
                result.put(fold(name), profile);
            }
        });
        return Map.copyOf(result);
    }

    private static JsonObject blank() {
        var empty = new JsonObject();
        empty.add("players", new JsonArray());
        empty.add("tagDefinitions", new JsonArray());
        return empty;
    }

    private static JsonObject defaults() {
        try (var reader = new InputStreamReader(RarityList.class.getResourceAsStream(RESOURCE), StandardCharsets.UTF_8)) {
            return new Gson().fromJson(reader, JsonObject.class);
        } catch (IOException failure) { throw new ExceptionInInitializerError(failure); }
    }

    private static JsonObject merged(JsonObject user) {
        var result = DEFAULT_FILE.deepCopy();
        var custom = players(user);
        var overrides = new java.util.HashSet<String>();
        for (var item : custom) overrides.add(playerKey(item.getAsJsonObject()));
        var combined = new JsonArray();
        for (var item : players(DEFAULT_FILE)) if (!overrides.contains(playerKey(item.getAsJsonObject()))) combined.add(item.deepCopy());
        custom.forEach(item -> combined.add(item.deepCopy()));
        result.add("players", combined);
        var definitions = tagMap(user);
        tagMap(DEFAULT_FILE).forEach(definitions::putIfAbsent);
        if (user.has("removedTags")) user.getAsJsonArray("removedTags").forEach(tag -> definitions.remove(tag.getAsString()));
        result.add("tagDefinitions", encodeTags(definitions));
        if (user.has("tiers")) {
            var values = user.getAsJsonObject("tiers").getAsJsonObject("nameLength");
            if (values != null) values.entrySet().forEach(field ->
                    result.getAsJsonObject("tiers").getAsJsonObject("nameLength").add(field.getKey(), field.getValue().deepCopy()));
        }
        return result;
    }

    private static boolean migrate(JsonObject data) {
        if (data.has("tagDefinitions")) return false;
        var tags = new LinkedHashMap<String, TagDefinition>();
        for (var element : players(data)) {
            var player = element.getAsJsonObject();
            if (!player.has("tags")) continue;
            var converted = new JsonArray();
            var seen = new LinkedHashSet<String>();
            for (var old : player.getAsJsonArray("tags")) {
                if (!old.isJsonPrimitive() || !old.getAsJsonPrimitive().isString()) throw new IllegalArgumentException("Tags must be text.");
                String label = old.getAsString().strip();
                if (label.isEmpty()) continue;
                String id = "legacy-" + UUID.nameUUIDFromBytes(fold(label).getBytes(StandardCharsets.UTF_8)).toString().substring(0, 12);
                tags.putIfAbsent(id, new TagDefinition(id, shorten(label, 20), "neutral", "none"));
                if (seen.add(id)) converted.add(id);
            }
            player.add("tags", converted);
        }
        data.add("tagDefinitions", encodeTags(tags));
        return true;
    }

    private static LinkedHashMap<String, TagDefinition> tagMap(JsonObject data) {
        var result = new LinkedHashMap<String, TagDefinition>();
        if (data.has("tagDefinitions")) for (var element : data.getAsJsonArray("tagDefinitions")) {
            var item = element.getAsJsonObject();
            var tag = new TagDefinition(str(item, "id"), str(item, "label"), str(item, "color"), str(item, "icon"));
            if (result.putIfAbsent(tag.id(), tag) != null) throw new IllegalArgumentException("A tag ID appears twice.");
        }
        return result;
    }

    private static JsonArray encodeTags(Map<String, TagDefinition> tags) {
        var array = new JsonArray();
        tags.values().forEach(tag -> {
            var item = new JsonObject();
            item.addProperty("id", tag.id()); item.addProperty("label", tag.label());
            item.addProperty("color", tag.color()); item.addProperty("icon", tag.icon());
            array.add(item);
        });
        return array;
    }

    private static String playerKey(JsonObject json) {
        String id = str(json, "uuid");
        return key(id == null ? null : UUID.fromString(id), str(json, "name"));
    }

    private static String key(UUID id, String name) { return id == null ? "name:" + fold(name) : "uuid:" + id; }
    private static String fold(String value) { return value == null ? "" : value.toLowerCase(Locale.ROOT); }
    private static JsonArray players(JsonObject data) { return data.has("players") ? data.getAsJsonArray("players") : new JsonArray(); }

    private static JsonObject tombstone(Ref ref) {
        var data = encode(new Player(ref.uuid(), ref.name(), null, "", List.of()));
        data.addProperty("disabled", true);
        return data;
    }

    private static void replace(JsonObject data, Ref ref, JsonObject replacement) {
        var array = players(data);
        for (int i = array.size() - 1; i >= 0; i--) if (playerKey(array.get(i).getAsJsonObject()).equals(ref.key())) array.remove(i);
        if (replacement != null) array.add(replacement);
        data.add("players", array);
    }

    private static JsonObject encode(Player player) {
        var item = new JsonObject();
        if (player.uuid() != null) item.addProperty("uuid", player.uuid().toString());
        if (validName(player.name())) item.addProperty("name", player.name());
        if (player.tier() != null) item.addProperty("tier", player.tier().name());
        if (!player.note().isEmpty()) item.addProperty("note", player.note());
        var tags = new JsonArray();
        player.tags().forEach(tags::add);
        item.add("tags", tags);
        return item;
    }

    private static String str(JsonObject json, String name) {
        var value = json.get(name);
        return value == null || value.isJsonNull() ? null : value.getAsString();
    }

    private static Rules parse(JsonObject data) {
        var ids = new LinkedHashMap<UUID, Pin>();
        var pending = new LinkedHashMap<String, Pin>();
        var records = new LinkedHashMap<String, Player>();
        int index = 0;
        for (var element : players(data)) {
            index++;
            try {
                var json = element.getAsJsonObject();
                if (json.has("disabled") && json.get("disabled").getAsBoolean()) continue;
                String uuidText = str(json, "uuid");
                UUID id = uuidText == null ? null : UUID.fromString(uuidText);
                if (id != null && !id.toString().equalsIgnoreCase(uuidText)) throw new IllegalArgumentException("Invalid UUID.");
                String name = str(json, "name");
                if (!validName(name)) name = null;
                if (id == null && name == null) throw new IllegalArgumentException("Enter a UUID or a valid Minecraft username.");
                var tags = new LinkedHashSet<String>();
                if (json.has("tags")) for (var tag : json.getAsJsonArray("tags")) {
                    if (!tag.isJsonPrimitive() || !tag.getAsJsonPrimitive().isString()) throw new IllegalArgumentException("Tags must be text.");
                    if (!tag.getAsString().isBlank()) tags.add(tag.getAsString().strip());
                }
                var player = new Player(id, name, tier(str(json, "tier")), str(json, "note"), List.copyOf(tags));
                if (records.putIfAbsent(player.ref().key(), player) != null) throw new IllegalArgumentException("This UUID or name appears twice.");
                if (id == null) pending.put(fold(name), player.pin());
                else ids.put(id, player.pin());
            } catch (RuntimeException failure) {
                throw new IllegalArgumentException("Player entry " + index + " is invalid. " + failure.getMessage(), failure);
            }
        }
        var lengths = DEFAULT_FILE.getAsJsonObject("tiers").getAsJsonObject("nameLength").deepCopy();
        if (data.has("tiers") && data.getAsJsonObject("tiers").has("nameLength")) {
            data.getAsJsonObject("tiers").getAsJsonObject("nameLength").entrySet().forEach(field -> lengths.add(field.getKey(), field.getValue()));
        }
        var tiers = new LinkedHashMap<String, Rarity>();
        lengths.entrySet().forEach(entry -> tiers.put(entry.getKey(), java.util.Objects.requireNonNull(tier(entry.getValue().getAsString()))));
        return new Rules(Map.copyOf(ids), Map.copyOf(pending), Map.copyOf(tiers),
                Collections.unmodifiableMap(records), Collections.unmodifiableMap(tagMap(data)));
    }

    private static Rarity tier(String text) {
        if (text == null || text.equalsIgnoreCase("Auto")) return null;
        try { return Rarity.valueOf(text.toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException failure) { throw new IllegalArgumentException("Choose Auto, Common, Uncommon, Rare, Epic, or Legendary."); }
    }

    public static boolean validName(String name) { return name != null && name.matches("[A-Za-z0-9_]{1,16}"); }

    private static String shorten(String text, int limit) {
        return text.length() > limit ? text.substring(0, text.offsetByCodePoints(0, Math.min(limit, text.codePointCount(0, text.length())))) : text;
    }

    public record Ref(UUID uuid, String name) { public String key() { return RarityList.key(uuid, name); } }
    public record Profile(UUID uuid, String name, long lastChecked) {}
    public record TagDefinition(String id, String label, String color, String icon) {
        public TagDefinition {
            if (id == null || !id.matches("[a-z0-9_-]{1,64}") || label == null || label.isBlank()) {
                throw new IllegalArgumentException("A tag needs a valid ID and label.");
            }
            label = shorten(label.strip(), 20);
            color = color != null && COLORS.contains(color) ? color : "neutral";
            icon = icon != null && ICONS.contains(icon) ? icon : "none";
        }
    }
    public record Player(UUID uuid, String name, Rarity tier, String note, List<String> tags) {
        public Player {
            note = note == null ? "" : shorten(note, 200);
            tags = List.copyOf(tags);
        }
        public Ref ref() { return new Ref(uuid, name); }
        Pin pin() { return new Pin(tier, note.isBlank() ? null : note, tags); }
    }
    public record Pin(Rarity tier, String note, List<String> tags) {}
    public record Rules(Map<UUID, Pin> pins, Map<String, Pin> pendingNames, Map<String, Rarity> nameLength,
                        Map<String, Player> players, Map<String, TagDefinition> tags) {
        public Pin pin(UUID id) { return id == null ? null : pins.get(id); }
        public Pin pin(DexEntry entry) {
            var pin = pin(entry.uuid());
            return pin == null && pending(entry.username()) ? pendingNames.get(fold(entry.username())) : pin;
        }
        public boolean pending(String name) { return pendingNames.containsKey(fold(name)); }
    }
}
