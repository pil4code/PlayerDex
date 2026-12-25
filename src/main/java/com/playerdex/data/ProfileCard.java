package com.playerdex.data;

import java.util.List;

public record ProfileCard(String motto, String featuredPhoto, String frame, String background) {
    public static final List<String> FRAMES = List.of("leather", "brass", "canvas", "walnut", "slate");
    public static final List<String> BACKGROUNDS = List.of("paper", "sage", "rose", "sky", "ink");
    public static final ProfileCard DEFAULT = new ProfileCard("", null, null, null);

    public ProfileCard {
        motto = motto == null ? "" : motto.strip();
        int length = motto.codePointCount(0, motto.length());
        if (length > 40) motto = motto.substring(0, motto.offsetByCodePoints(0, 40));
        // Null shows the newest selfie. An empty name means the player wants no photo.
        featuredPhoto = featuredPhoto != null && featuredPhoto.matches("|(?:[0-9a-f-]{36}/[0-9]{1,19}|shared-[0-9a-f-]{36})\\.png")
                ? featuredPhoto : null;
        frame = frame != null && FRAMES.contains(frame) ? frame : FRAMES.getFirst();
        background = background != null && BACKGROUNDS.contains(background) ? background : BACKGROUNDS.getFirst();
    }

    public ProfileCard withMotto(String value) { return new ProfileCard(value, featuredPhoto, frame, background); }
    public ProfileCard withPhoto(String value) { return new ProfileCard(motto, value, frame, background); }
    public ProfileCard nextFrame() { return new ProfileCard(motto, featuredPhoto, next(FRAMES, frame), background); }
    public ProfileCard nextBackground() { return new ProfileCard(motto, featuredPhoto, frame, next(BACKGROUNDS, background)); }

    private static String next(List<String> values, String value) {
        return values.get((values.indexOf(value) + 1) % values.size());
    }
}
