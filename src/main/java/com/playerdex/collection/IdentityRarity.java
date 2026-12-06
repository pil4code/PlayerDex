package com.playerdex.collection;

import com.playerdex.UiText;
import com.playerdex.data.DexEntry;
import com.playerdex.data.RarityList;

import java.util.ArrayList;
import java.util.List;

public final class IdentityRarity {
    public static final int UNCOMMON_LENGTH = 4, RARE_LENGTH = 3, EPIC_MAX_LENGTH = 2;

    private IdentityRarity() {}

    public static int length(DexEntry entry) {
        return entry.username().codePointCount(0, entry.username().length());
    }

    public static String band(int length) {
        return length <= EPIC_MAX_LENGTH ? "1-2" : length == RARE_LENGTH ? "3" : length == UNCOMMON_LENGTH ? "4" : "5+";
    }

    public static Result of(DexEntry entry, RarityList.Rules rules) {
        var pin = rules.pin(entry);
        int length = length(entry);
        var tags = new ArrayList<Tag>();
        if (length <= UNCOMMON_LENGTH) tags.add(new Tag("length:" + length, null, length));
        if (pin != null) for (String tag : pin.tags()) {
            var definition = rules.tags().get(tag);
            tags.add(new Tag("tag:" + tag, definition == null ? UiText.get("playerdex.editor.unknown_tag") : definition.label(), 0,
                    definition == null ? "neutral" : definition.color(), definition == null ? "none" : definition.icon()));
        }
        boolean pinned = pin != null && pin.tier() != null;
        return new Result(pinned ? pin.tier() : rules.nameLength().get(band(length)),
                pinned, length, pin == null ? null : pin.note(), List.copyOf(tags));
    }

    public record Tag(String id, String customLabel, int length, String color, String icon) {
        Tag(String id, String customLabel, int length) { this(id, customLabel, length, "neutral", "none"); }
        public String label() {
            return customLabel == null ? UiText.get("playerdex.rarity.length", UiText.number(length)) : customLabel;
        }
    }

    public record Result(Rarity tier, boolean pinned, int length, String note, List<Tag> tags) {
        public String reason() {
            if (!pinned) return UiText.get("playerdex.rarity.length", UiText.number(length));
            return note == null || note.isBlank() ? UiText.get("playerdex.rarity.in_list")
                    : UiText.get("playerdex.rarity.list_reason", note);
        }
    }
}
