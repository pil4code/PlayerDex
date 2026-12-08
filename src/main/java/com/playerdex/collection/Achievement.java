package com.playerdex.collection;

import java.util.List;
import java.util.function.ToLongFunction;

public record Achievement(String id, String nameKey, String descriptionKey, long goal, ToLongFunction<DexStats> count,
                          Category category, Shape shape, String icon, int order) {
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
            define("photobomb", 1, DexStats::photobombs, Category.PHOTOGRAPHY, Shape.DIAMOND, 12)
    );

    private static Achievement define(String id, long goal, ToLongFunction<DexStats> count, Category category, Shape shape, int order) {
        String key = "playerdex.award." + id;
        return new Achievement(id, key, key + ".description", goal, count, category, shape, id, order);
    }

    public String name() { return com.playerdex.UiText.get(nameKey); }
    public String description() { return com.playerdex.UiText.get(descriptionKey); }
    public boolean silent() { return false; }
    public long progress(DexStats stats) { return Math.min(goal, count.applyAsLong(stats)); }
}
