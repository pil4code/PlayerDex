package com.playerdex.data;

/** Automatic lookups remain disabled until the player accepts the disclosure. */
public record SkinFetchPreferences(boolean automatic, boolean consent) {
    public static final SkinFetchPreferences DEFAULT = new SkinFetchPreferences(false, false);

    public SkinFetchPreferences {
        automatic = automatic && consent;
    }

    public boolean needsConsent() { return !consent; }

    public SkinFetchPreferences withAutomatic(boolean enabled, boolean accepted) {
        return new SkinFetchPreferences(enabled, consent || accepted);
    }
}
