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
        if (pin != null) for (String tag : pin.tags()) tags.add(new Tag("tag:" + tag, tag, 0));
        return new Result(pin == null ? rules.nameLength().get(band(length)) : pin.tier(),
                pin != null, length, pin == null ? null : pin.note(), List.copyOf(tags));
    }

    public record Tag(String id, String customLabel, int length) {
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
