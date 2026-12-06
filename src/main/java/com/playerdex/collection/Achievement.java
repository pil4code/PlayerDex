package com.playerdex.collection;

import java.util.List;
import java.util.function.ToLongFunction;

public record Achievement(String id, String name, String description, long goal, ToLongFunction<DexStats> count) {
    public static final List<Achievement> DEFINITIONS = List.of(
            new Achievement("first_entry", "playerdex.award.first_entry", "playerdex.award.first_entry.description", 1, DexStats::entries),
            new Achievement("social_butterfly", "playerdex.award.social_butterfly", "playerdex.award.social_butterfly.description", 10, DexStats::entries),
            new Achievement("dex_master", "playerdex.award.dex_master", "playerdex.award.dex_master.description", 100, DexStats::entries),
            new Achievement("living_library", "playerdex.award.living_library", "playerdex.award.living_library.description", 500, DexStats::entries),
            new Achievement("photographer", "playerdex.award.photographer", "playerdex.award.photographer.description", 1, DexStats::photos),
            new Achievement("paparazzi", "playerdex.award.paparazzi", "playerdex.award.paparazzi.description", 50, DexStats::photos),
            new Achievement("group_photo", "playerdex.award.group_photo", "playerdex.award.group_photo.description", 1, DexStats::groupPhotos),
            new Achievement("zoom_lens", "playerdex.award.zoom_lens", "playerdex.award.zoom_lens.description", 1, DexStats::maxZoomPhotos),
            new Achievement("say_cheese", "playerdex.award.say_cheese", "playerdex.award.say_cheese.description", 1, DexStats::selfies),
            new Achievement("photobomb", "playerdex.award.photobomb", "playerdex.award.photobomb.description", 1, DexStats::photobombs),
            new Achievement("regular", "playerdex.award.regular", "playerdex.award.regular.description", 10,
                    stats -> stats.mostSeen() == null ? 0 : stats.mostSeen().timesSeen()),
            new Achievement("note_taker", "playerdex.award.note_taker", "playerdex.award.note_taker.description", 1, DexStats::notes),
            new Achievement("fan_club", "playerdex.award.fan_club", "playerdex.award.fan_club.description", 5, DexStats::favorites)
    );

    public String name() { return com.playerdex.UiText.get(name); }
    public String description() { return com.playerdex.UiText.get(description); }

    public boolean silent() { return false; }

    public long progress(DexStats stats) {
        return Math.min(goal, count.applyAsLong(stats));
    }
}
