package com.playerdex.screen;

import com.playerdex.data.RarityList;

final class TagChip {
    private TagChip() {}
    static int color(String name) {
        return switch (name) {
            case "teal" -> 0xFFB7D5C7;
            case "plum" -> 0xFFD6BFDD;
            case "rose" -> 0xFFE8BCB4;
            case "moss" -> 0xFFCBD2A5;
            case "ink" -> 0xFFB5C4D5;
            default -> 0xFFEAD8B2;
        };
    }

    static String label(RarityList.TagDefinition tag) { return icon(tag.icon()) + tag.label(); }

    static String icon(String icon) {
        return switch (icon) {
            case "star" -> "★ ";
            case "book" -> "▤ ";
            case "camera" -> "▣ ";
            case "flag" -> "⚑ ";
            default -> "";
        };
    }
}
