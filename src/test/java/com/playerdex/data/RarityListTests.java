package com.playerdex.data;

import com.playerdex.collection.Rarity;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

public final class RarityListTests {
    public static void run(Path root) throws IOException {
        var file = root.resolve("dex.json");
        var normal = DexStore.load(file);
        var id = UUID.randomUUID();
        var list = normal.rarityList();
        list.reload();
        list.set(id, "Ab", Rarity.COMMON);
        list.lockName(id, "Ab");
        check(!normal.editorMode() && Files.notExists(list.path()), "Normal mode never creates the list");
        Files.writeString(list.path(), "{broken");
        list.reload();
        check(list.rules() == RarityList.DEFAULTS && Files.readString(list.path()).equals("{broken"), "Normal mode ignores bad file");
        try { list.export(); throw new AssertionError("Normal mode exported"); }
        catch (IOException expected) { check(!Files.exists(root.resolve("rarity_list_export.json")), "No export file"); }

        Files.writeString(file, """
                {"formatVersion":5,"editorMode":true,"entries":{"%s":{
                   "uuid":"%s","username":"Ab","firstSeen":1,"lastSeen":50,"timesSeen":2,"shiny":true,"capeType":"old",
                   "identity":{"rank":"admin","capes":{"old":{"firstSeen":10,"lastSeen":20}}}}},
                 "camera":{"preferences":{"choices":{"FETCH_SKINS":"on"},"mePhotoCap":11}}}
                """.formatted(id, id));
        var dex = DexStore.load(file);
        check(dex.editorMode() && dex.get(id).shiny() && dex.get(id).capeType().equals("old"), "Migrate legacy fields");
        var oldIdentity = dex.get(id).identity();
        dex.put(dex.get(id).withIdentity(oldIdentity.withSkin("rgb", 100, true)));
        dex.save();
        var restored = DexStore.load(file).get(id).identity();
        check(restored.rank().equals(oldIdentity.rank()) && restored.capes().equals(oldIdentity.capes()),
                "A skin update preserves opaque rank and cape history");
        check(!Files.readString(file).contains("FETCH_SKINS") && !Files.readString(file).contains("mePhotoCap"), "Remove legacy settings");

        list = dex.rarityList();
        Files.writeString(list.path(), """
                {"players":[{"name":"AB","tier":"Common","note":"hello","tags":["Creator","Creator"]}],
                 "tiers":{"nameLength":{"5+":"RARE"},"ranks":{"admin":"EPIC"}}}
                """);
        list.reload();
        list.lockName(id, "ab");
        var result = dex.rarityDetails(dex.get(id));
        check(result.tier() == Rarity.COMMON && result.tags().size() == 2 && result.note().equals("hello"), "Pin lowers tier and contributes one tag");
        list.lockName(UUID.randomUUID(), "Ab");
        check(list.rules().pins().size() == RarityList.DEFAULTS.pins().size() + 1 && !list.rules().pending("Ab"),
                "Pending name can't match twice");
        list.set(id, "Ab", Rarity.LEGENDARY);
        check(dex.rarity(dex.get(id)) == Rarity.LEGENDARY, "Pin raises tier and invalidates cache");
        var export = LocalJson.read(list.export(), com.google.gson.JsonObject.class);
        check(export.has("_help") && export.getAsJsonObject("tiers").keySet().equals(java.util.Set.of("nameLength"))
                && export.getAsJsonArray("players").size() == RarityList.DEFAULTS.players().size() + 1,
                "Export includes the shipped roster and the single active local pin");
        var migrated = list.rules().players().get(new RarityList.Ref(id, "Ab").key());
        check(migrated.tags().size() == 1 && list.rules().tags().get(migrated.tags().getFirst()).label().equals("Creator"),
                "Free-text assignments migrate to neutral tag definitions");
        var added = list.createTag("Fixture label", "teal", "star");
        list.update(migrated.ref(), p -> new RarityList.Player(p.uuid(), p.name(), p.tier(), p.note(), java.util.List.of(added.id())));
        list.setTag(new RarityList.TagDefinition(added.id(), "Renamed label", "plum", "book"));
        check(list.rules().tags().get(added.id()).label().equals("Renamed label"), "Renaming preserves the ID");
        list.deleteTag(added.id());
        check(list.rules().players().get(migrated.ref().key()).tags().isEmpty(), "Deleting removes assignments");
        check(list.undo() && list.rules().players().get(migrated.ref().key()).tags().contains(added.id()), "Undo restores last backup");
        try (var backups = Files.list(root)) {
            check(backups.filter(p -> p.getFileName().toString().startsWith("rarity_list.backup.")).count() == 5,
                    "Exactly five backups after rotation");
        }
        export = LocalJson.read(list.export(), com.google.gson.JsonObject.class);
        check(export.has("tagDefinitions") && !export.has("resolvedProfiles") && !export.has("removedTags"), "Export matches the bundled format");

        list.set(id, "Ab", null);
        check(dex.rarity(dex.get(id)) == Rarity.EPIC, "Auto ignores dormant rank");
        var previous = list.rules();
        Files.writeString(list.path(), "{broken");
        try { list.reload(); throw new AssertionError("Malformed list accepted"); }
        catch (IOException expected) { check(previous == list.rules(), "Retain last good list"); }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
