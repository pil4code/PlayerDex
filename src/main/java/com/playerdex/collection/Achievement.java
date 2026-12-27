package com.playerdex.collection;

import java.util.List;
import java.util.function.ToLongFunction;

public record Achievement(String id, String nameKey, String descriptionKey, long goal, ToLongFunction<DexStats> count,
                          Category category, Shape shape, String icon, int order, boolean secret) {
    public enum Category { COLLECTION, PHOTOGRAPHY }
    public enum Shape { CIRCLE, SHIELD, HEXAGON, DIAMOND, SQUARE }

    public static final List<Achievement> DEFINITIONS = List.of(
            define("first_entry", 1, DexStats::entries, Category.COLLECTION, Shape.CIRCLE, 0),
            define("social_butterfly", 10, DexStats::entries, Category.COLLECTION, Shape.CIRCLE, 1),
            define("dex_master", 100, DexStats::entries, Category.COLLECTION, Shape.SHIELD, 2),
            define("living_library", 500, DexStats::entries, Category.COLLECTION, Shape.SQUARE, 3),
            define("regular", 10, stats -> stats.mostSeen() == null ? 0 : stats.mostSeen().timesSeen(), Category.COLLECTION, Shape.SHIELD, 4),
            define("fan_club", 5, DexStats::favorites, Category.COLLECTION, Shape.CIRCLE, 5),
            define("note_taker", 1, DexStats::notes, Category.COLLECTION, Shape.SQUARE, 6),
            define("photographer", 1, DexStats::photos, Category.PHOTOGRAPHY, Shape.HEXAGON, 7),
            define("paparazzi", 50, DexStats::photos, Category.PHOTOGRAPHY, Shape.HEXAGON, 8),
            define("group_photo", 1, DexStats::groupPhotos, Category.PHOTOGRAPHY, Shape.HEXAGON, 9),
            define("zoom_lens", 1, DexStats::maxZoomPhotos, Category.PHOTOGRAPHY, Shape.DIAMOND, 10),
            define("say_cheese", 1, DexStats::selfies, Category.PHOTOGRAPHY, Shape.HEXAGON, 11),
            define("photobomb", 1, DexStats::photobombs, Category.PHOTOGRAPHY, Shape.DIAMOND, 12),
            define("hall_of_records", 1000, DexStats::entries, Category.COLLECTION, Shape.SHIELD, 13),
            define("well_travelled", 1000, DexStats::sightings, Category.COLLECTION, Shape.CIRCLE, 14),
            define("old_friend", 50, stats -> stats.mostSeen() == null ? 0 : stats.mostSeen().timesSeen(), Category.COLLECTION, Shape.SHIELD, 15),
            define("inner_circle", 25, DexStats::favorites, Category.COLLECTION, Shape.CIRCLE, 16),
            define("storyteller", 25, DexStats::notes, Category.COLLECTION, Shape.SQUARE, 17),
            define("short_list", 3, DexStats::shortNames, Category.COLLECTION, Shape.DIAMOND, 18),
            define("time_flies", 365, DexStats::daysKept, Category.COLLECTION, Shape.HEXAGON, 19),
            define("darkroom", 200, DexStats::photos, Category.PHOTOGRAPHY, Shape.SQUARE, 20),
            define("full_house", 5, DexStats::widestGroup, Category.PHOTOGRAPHY, Shape.SHIELD, 21),
            define("selfie_star", 10, DexStats::selfies, Category.PHOTOGRAPHY, Shape.CIRCLE, 22),
            define("film_buff", 3, DexStats::looks, Category.PHOTOGRAPHY, Shape.HEXAGON, 23),
            secret("night_owl", 1, DexStats::nightPhotos, Category.PHOTOGRAPHY, Shape.CIRCLE, 24),
            secret("number_one_fan", 10, DexStats::mostPhotosOfOne, Category.PHOTOGRAPHY, Shape.DIAMOND, 25),
            secret("identity_crisis", 1, DexStats::renamed, Category.COLLECTION, Shape.HEXAGON, 26),
            secret("mirror_mirror", 1, DexStats::mirroredNames, Category.COLLECTION, Shape.SQUARE, 27)
    );

    private static Achievement define(String id, long goal, ToLongFunction<DexStats> count, Category category, Shape shape, int order) {
        String key = "playerdex.award." + id;
        return new Achievement(id, key, key + ".description", goal, count, category, shape, id, order, false);
    }

    /** Secret patches stay unnamed until they are earned. */
    private static Achievement secret(String id, long goal, ToLongFunction<DexStats> count, Category category, Shape shape, int order) {
        String key = "playerdex.award." + id;
        return new Achievement(id, key, key + ".description", goal, count, category, shape, id, order, true);
    }

    public String name() { return com.playerdex.UiText.get(nameKey); }
    public String description() { return com.playerdex.UiText.get(descriptionKey); }
    public boolean silent() { return false; }
    public long progress(DexStats stats) { return Math.min(goal, count.applyAsLong(stats)); }
}
