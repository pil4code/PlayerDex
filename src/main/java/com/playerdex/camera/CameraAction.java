package com.playerdex.camera;

import com.playerdex.data.CameraPreferences.Option;

public enum CameraAction {
    ASPECT("playerdex.ui.format", "◇", Option.ASPECT),
    GRID("playerdex.ui.thirds_grid", "#", Option.GRID),
    FLASH("playerdex.ui.flash", "ϟ", Option.FLASH),
    STYLE("playerdex.ui.camera_style", "◉", Option.STYLE),
    SELFIE("playerdex.ui.selfie", "↻"),
    NAMETAGS("playerdex.ui.hide_nametags", "Aa", Option.NAMETAGS),
    MARKERS("playerdex.ui.markers", "□", Option.MARKERS),
    PLAYBACK("playerdex.ui.playback", "▷"),
    ZOOM_IN("playerdex.ui.zoom_in", "+"),
    ZOOM_OUT("playerdex.ui.zoom_out", "−"),
    SHUTTER("playerdex.ui.shutter", "●"),
    MENU("playerdex.ui.camera_menu_suffix", "≡"),
    QUALITY("playerdex.ui.photo_quality", "Q", Option.QUALITY),
    SCALE("playerdex.ui.camera_scale", "×", Option.SCALE),
    MARKER_NAMES("playerdex.ui.marker_names", "Aa", Option.MARKER_NAMES),
    MAIN_ONLY("playerdex.ui.main_marker_only", "◎", Option.MAIN_ONLY),
    DELETE("playerdex.ui.delete_photo", "×"),
    SHOW_IN_BOOK("playerdex.ui.show_in_book", "▤"),
    COPY_IMAGE("playerdex.ui.copy_image", "▣"),
    SAVE_PNG("playerdex.ui.save_png", "↓");

    private final String label;
    private final String icon;
    private final Option option;

    CameraAction(String label, String icon) {
        this(label, icon, null);
    }

    CameraAction(String label, String icon, Option option) {
        this.label = label;
        this.icon = icon;
        this.option = option;
    }

    public String label() { return com.playerdex.UiText.get(label); }
    String icon() { return icon; }
    public boolean buttonOnly() {
        return this == DELETE || this == SHOW_IN_BOOK || this == COPY_IMAGE || this == SAVE_PNG;
    }
    public Option option() { return option; }
}
