package com.playerdex.data;

public record CollectionSettings(Boolean achievementToasts, Boolean shinySparkles, Integer noteMaxLength,
                                 Boolean uiEffects) {
    public static final CollectionSettings DEFAULT = new CollectionSettings(null, null, null, null);
    public static final int MAX_NOTE_LENGTH = 200;

    public CollectionSettings {
        achievementToasts = !Boolean.FALSE.equals(achievementToasts);
        shinySparkles = !Boolean.FALSE.equals(shinySparkles);
        noteMaxLength = noteMaxLength == null ? MAX_NOTE_LENGTH : Math.clamp(noteMaxLength, 1, MAX_NOTE_LENGTH);
        uiEffects = !Boolean.FALSE.equals(uiEffects);
    }
}
