package com.playerdex.data;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Settings shared by the Book and the live camera controls. */
public record CameraPreferences(Map<Option, String> choices, Integer minimumSubjectPercent) {
    public CameraPreferences {
        var kept = new EnumMap<Option, String>(Option.class);
        if (choices != null) {
            choices.forEach((option, value) -> {
                // Keep the old enum names readable by Gson while omitting obsolete tips from saved choices.
                if (option != null && option != Option.TIPS && option != Option.TIP_SEEN
                        && value != null && option.values.contains(value)) {
                    kept.put(option, value);
                }
            });
        }
        choices = Map.copyOf(kept);
        minimumSubjectPercent = minimumSubjectPercent == null ? 6 : Math.clamp(minimumSubjectPercent, 0, 50);
    }

    public String get(Option option) {
        return choices.getOrDefault(option, option.fallback());
    }

    public boolean enabled(Option option) {
        return get(option).equals("on");
    }

    public CameraPreferences cycle(Option option) {
        return cycle(option, false);
    }

    public CameraPreferences cycle(Option option, boolean advanced) {
        var available = option.values.stream().filter(v -> advanced || v.equals(get(option)) ||
                !(option == Option.ASPECT && v.equals("standard") || option == Option.QUALITY && v.equals("high") || option == Option.MARKERS && v.equals("dot"))).toList();
        int index = available.indexOf(get(option));
        return with(option, available.get((index + 1) % available.size()));
    }

    public CameraPreferences with(Option option, String value) {
        var next = new EnumMap<Option, String>(Option.class);
        next.putAll(choices);
        next.put(option, value);
        return new CameraPreferences(next, minimumSubjectPercent);
    }

    public CameraPreferences withMinimum(int percent) {
        return new CameraPreferences(choices, percent);
    }

    public PhotoAspect aspect() {
        return PhotoAspect.valueOf(get(Option.ASPECT).toUpperCase(java.util.Locale.ROOT));
    }

    public PhotoLook look() {
        return PhotoLook.valueOf(get(Option.LOOK).toUpperCase(java.util.Locale.ROOT));
    }

    /** Seconds before the shutter fires, or 0 without a self-timer. */
    public int timer() {
        return get(Option.TIMER).equals("off") ? 0 : Integer.parseInt(get(Option.TIMER));
    }

    public PhotoQuality quality() {
        return PhotoQuality.valueOf(get(Option.QUALITY).toUpperCase(java.util.Locale.ROOT));
    }

    public int uiScale() {
        String value = get(Option.SCALE);
        return value.equals("auto") ? 0 : value.charAt(0) - '0';
    }

    public CompactSize compactSize() {
        return CompactSize.valueOf(get(Option.COMPACT_SIZE).toUpperCase(java.util.Locale.ROOT));
    }

    public enum CompactSize {
        SMALL(40, 55), MEDIUM(50, 60), LARGE(65, 75);

        private final int windowPercent;
        private final int bodyPercent;

        CompactSize(int windowPercent, int bodyPercent) {
            this.windowPercent = windowPercent;
            this.bodyPercent = bodyPercent;
        }

        public int windowPercent() { return windowPercent; }
        public int bodyPercent() { return bodyPercent; }
    }

    public String label(Option option) {
        return switch (option) {
            case STORAGE_CAP -> get(option).equals("unlimited") ? com.playerdex.UiText.get("playerdex.value.unlimited")
                    : com.playerdex.UiText.number(Integer.parseInt(get(option)));
            case SCOPE -> com.playerdex.UiText.get("playerdex.scope." + get(option));
            case ASPECT -> aspect().label();
            case QUALITY -> quality().label();
            case LOOK -> look().label();
            case TIMER -> timer() == 0 ? com.playerdex.UiText.get("playerdex.ui.off_suffix")
                    : com.playerdex.UiText.get("playerdex.value.seconds", com.playerdex.UiText.number(timer()));
            case DISPLAY_QUALITY -> com.playerdex.UiText.get("playerdex.photo.display." + get(option));
            case SCALE -> uiScale() == 0 ? com.playerdex.UiText.get("playerdex.ui.auto") : uiScale() + "×";
            case DIMMING -> switch (get(option)) {
                case "0", "auto" -> com.playerdex.UiText.get("playerdex.ui.off_suffix");
                default -> get(option) + "%";
            };
            case SHORTCUT -> com.playerdex.UiText.get("playerdex.shortcut." + get(option));
            case MARKERS, COMPACT_SIZE -> com.playerdex.UiText.get("playerdex.value." + get(option));
            case NAMETAGS -> switch (get(option)) {
                case "players" -> com.playerdex.UiText.get("playerdex.ui.players_only");
                case "all" -> com.playerdex.UiText.get("playerdex.ui.all_labels");
                default -> com.playerdex.UiText.get("playerdex.ui.off_suffix");
            };
            case STYLE -> switch (get(option)) {
                case "compact" -> com.playerdex.UiText.get("playerdex.ui.compact");
                case "minimal" -> com.playerdex.UiText.get("playerdex.ui.minimal");
                default -> com.playerdex.UiText.get("playerdex.ui.full_body");
            };
            default -> get(option).equals("on") ? com.playerdex.UiText.get("playerdex.ui.on_suffix") : com.playerdex.UiText.get("playerdex.ui.off_suffix");
        };
    }

    public enum Option {
        STYLE("playerdex.ui.style", "camera_body", "compact", "minimal"),
        GRID("playerdex.ui.thirds_grid", "off", "on"),
        ASPECT("playerdex.ui.format", "wide", "classic", "standard", "square", "portrait"),
        FLASH("playerdex.ui.flash", "on", "off"),
        LOOK("playerdex.ui.look", "natural", "warm", "faded", "mono"),
        TIMER("playerdex.ui.timer", "off", "3", "10"),
        DISPLAY_QUALITY("playerdex.photo.display", "original", "balanced", "performance"),
        SHORTCUT("playerdex.settings.camera_shortcut", "auto", "pocket", "mini", "off"),
        QUALITY("playerdex.ui.quality_suffix", "low", "medium", "high", "ultra", "native"),
        SCALE("playerdex.ui.camera_scale", "auto", "1", "2", "3", "4", "5"),
        COMPACT_SIZE("playerdex.ui.compact_window_size", "medium", "large", "small"),
        DIMMING("playerdex.ui.viewfinder_dimming", "0", "15", "35", "60", "80", "auto"),
        MARKERS("playerdex.ui.markers", "brackets", "ticks", "corners_only", "name_only", "dot", "off"),
        MARKER_NAMES("playerdex.ui.other_marker_names", "off", "on"),
        MAIN_ONLY("playerdex.ui.main_marker_only", "off", "on"),
        NAMETAGS("playerdex.ui.hide_nametags", "off", "players", "all"),
        HIGH_CONTRAST("playerdex.ui.high_contrast_rarity", "off", "on"),
        SCOPE("playerdex.ui.tracking_scope", "hypixel", "all", "off"),
        PAUSED("playerdex.ui.pause_tracking", "off", "on"),
        HOOKS("playerdex.ui.camera_rendering_hooks", "on", "off"),
        STORAGE_CAP("playerdex.ui.photo_storage_limit_mib", "1024", "2048", "unlimited", "256"),
        WELCOME_SEEN("playerdex.welcome.title", "off", "on"),
        TIPS("", "on", "off"),
        TIP_SEEN("", "off", "on");

        private final String title;
        private final List<String> values;

        Option(String title, String... values) {
            this.title = title;
            this.values = List.of(values);
        }

        private String fallback() { return this == QUALITY ? "medium" : values.getFirst(); }

        public String title() {
            return com.playerdex.UiText.get(title);
        }
    }
}
