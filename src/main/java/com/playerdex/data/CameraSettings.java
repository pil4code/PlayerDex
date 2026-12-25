package com.playerdex.data;

import net.fabricmc.loader.api.FabricLoader;
import java.util.List;

public record CameraSettings(Integer maxPhotoDistance, Integer maxPhotosPerPlayer,
                             Boolean shutterSound, Boolean flash, Double maxZoom, Integer maxSubjects,
                             Boolean freezeFrame, Boolean developPreview, Boolean savedMessage,
                             Boolean playerDexZoom, Boolean scaleSensitivity, String viewfinderStyle,
                             Boolean thirdsGrid, Double viewfinderAspect, CameraPreferences preferences) {
    private static final List<String> KNOWN_ZOOM_MOD_IDS = List.of("zoomify", "ok_zoomer", "logical_zoom");
    public static final CameraSettings DEFAULT = new CameraSettings(null, null, null, null, null, null, null, null,
            null, null, null, null, null, null);
    public static final double MINIMAL_ASPECT = 232.0 / 246;
    public static final double CAMERA_ASPECT = 16.0 / 9;

    public CameraSettings(Integer distance, Integer limit, Boolean sound, Boolean flash, Double zoom, Integer subjects,
                          Boolean freeze, Boolean develop, Boolean message, Boolean builtIn, Boolean sensitivity,
                          String style, Boolean grid, Double aspect) {
        this(distance, limit, sound, flash, zoom, subjects, freeze, develop, message, builtIn, sensitivity,
                style, grid, aspect, null);
    }

    public CameraSettings {
        maxPhotoDistance = maxPhotoDistance == null ? 48 : Math.clamp(maxPhotoDistance, 1, 64);
        maxPhotosPerPlayer = maxPhotosPerPlayer == null ? 20 : Math.clamp(maxPhotosPerPlayer, 1, 100);
        shutterSound = !Boolean.FALSE.equals(shutterSound);
        flash = !Boolean.FALSE.equals(flash);
        maxZoom = maxZoom == null || !Double.isFinite(maxZoom) ? 4.0 : Math.clamp(maxZoom, 1.0, 8.0);
        maxSubjects = maxSubjects == null ? 3 : Math.clamp(maxSubjects, 1, 12);
        freezeFrame = !Boolean.FALSE.equals(freezeFrame);
        developPreview = !Boolean.FALSE.equals(developPreview);
        savedMessage = !Boolean.FALSE.equals(savedMessage);
        scaleSensitivity = !Boolean.FALSE.equals(scaleSensitivity);
        viewfinderStyle = "minimal".equalsIgnoreCase(viewfinderStyle) ? "minimal" : "camera_body";
        thirdsGrid = Boolean.TRUE.equals(thirdsGrid);
        if (preferences == null) {
            preferences = new CameraPreferences(java.util.Map.of(
                    CameraPreferences.Option.ASPECT, PhotoAspect.fromLegacy(viewfinderAspect).name().toLowerCase(java.util.Locale.ROOT),
                    CameraPreferences.Option.STYLE, viewfinderStyle,
                    CameraPreferences.Option.GRID, thirdsGrid ? "on" : "off",
                    CameraPreferences.Option.FLASH, flash ? "on" : "off"), null);
        }
        viewfinderStyle = preferences.get(CameraPreferences.Option.STYLE);
        thirdsGrid = preferences.enabled(CameraPreferences.Option.GRID);
        flash = preferences.enabled(CameraPreferences.Option.FLASH);
        viewfinderAspect = preferences.aspect().ratio();
    }

    public boolean hasCameraBody() {
        return viewfinderStyle.equals("camera_body");
    }

    public double apertureAspect() {
        return preferences.aspect().ratio();
    }

    public boolean zoomEnabled() {
        return playerDexZoom != null ? playerDexZoom : ZoomDefault.ENABLED;
    }

    public CameraSettings withCapture(boolean sound, boolean freeze, boolean develop, int subjects, double zoom) {
        return new CameraSettings(maxPhotoDistance, maxPhotosPerPlayer, sound, flash, zoom, subjects,
                freeze, develop, savedMessage, playerDexZoom, scaleSensitivity, viewfinderStyle, thirdsGrid,
                viewfinderAspect, preferences);
    }

    public CameraSettings withLimits(int distance, int photosPerPlayer, boolean message) {
        return new CameraSettings(distance, photosPerPlayer, shutterSound, flash, maxZoom, maxSubjects,
                freezeFrame, developPreview, message, playerDexZoom, scaleSensitivity, viewfinderStyle, thirdsGrid,
                viewfinderAspect, preferences);
    }

    CameraSettings withViewfinder(Boolean zoom, Boolean sensitivity, String style, Boolean grid) {
        return withPreferences(preferences.with(CameraPreferences.Option.STYLE, style)
                .with(CameraPreferences.Option.GRID, grid ? "on" : "off"), zoom, sensitivity);
    }

    public CameraSettings withPreferences(CameraPreferences updated, Boolean zoom, Boolean sensitivity) {
        return new CameraSettings(maxPhotoDistance, maxPhotosPerPlayer, shutterSound, flash, maxZoom, maxSubjects,
                freezeFrame, developPreview, savedMessage, zoom, sensitivity, viewfinderStyle, thirdsGrid, viewfinderAspect, updated);
    }

    private static final class ZoomDefault {
        private static final boolean ENABLED = KNOWN_ZOOM_MOD_IDS.stream().noneMatch(FabricLoader.getInstance()::isModLoaded);
    }
}
