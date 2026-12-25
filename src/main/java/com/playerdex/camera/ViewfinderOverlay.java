package com.playerdex.camera;

import com.playerdex.data.CameraSettings;
import com.playerdex.data.CameraPreferences;
import com.playerdex.data.CameraPreferences.Option;
import com.playerdex.data.PhotoStore;
import com.playerdex.screen.PlayerDexArt;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import java.util.List;

final class ViewfinderOverlay {
    static final long TRANSITION = 300_000_000;
    static final long IRIS = 150_000_000;
    private static final int DISPLAY = 0xFFC1EADB;
    private static final int LOCKED = 0xFFA9F5CF;
    private static final int GUIDE = 0xECF6FAF9;
    private static final int GUIDE_SHADOW = 0x950E1519;
    private static final int BLADE = 0xFF1A2027;
    private long lockAt;
    private boolean locked;

    void draw(GuiGraphicsExtractor g, Font font, ViewfinderFrame f, CompactCameraLayout pocket, CameraControlLayout layout,
              CameraSettings settings,
              List<TargetSelection.Candidate<PhotoStore.Subject>> subjects, double zoom, long photos,
              double transition, boolean active, boolean effects, long shutterElapsed, long now) {
        boolean body = settings.hasCameraBody();
        boolean compact = pocket != null;
        int w = g.guiWidth();
        int h = g.guiHeight();
        int x = f.left();
        int y = f.top();
        int r = f.right();
        int b = f.bottom();
        int mid = x + f.width() / 2;
        int cy = y + f.height() / 2;
        int slide = slide(pocket, h, transition);
        String dimming = settings.preferences().get(Option.DIMMING);
        int opacity = body ? 196 : dimming.equals("auto") ? 0 : Integer.parseInt(dimming) * 255 / 100;
        int shade = ((int) (opacity * transition) << 24) | 0x0A1117;
        if (slide == 0) {
            g.fill(0, 0, w, y, shade);
            g.fill(0, b, w, h, shade);
            g.fill(0, y, x, b, shade);
            g.fill(r, y, w, b, shade);
        } else {
            g.fill(0, 0, w, h, shade);
        }
        g.pose().pushMatrix();
        g.pose().translate(0, slide);
        if (body) {
            var camera = new HandheldCameraLayout(f);
            camera.draw(g);

        } else if (compact) {
            compactBody(g, f, pocket, shutterElapsed);
        }
        status(g, font, layout, settings, subjects, zoom, photos, compact, body);
        g.pose().popMatrix();
        if (!active || slide != 0) {
            return;
        }
        g.enableScissor(x, y, r, b);
        if (settings.thirdsGrid()) {
            for (int part = 1; part < 3; part++) {
                g.verticalLine(x + f.width() * part / 3, y, b - 1, 0x447DF0D1);
                g.horizontalLine(x, r - 1, y + f.height() * part / 3, 0x447DF0D1);
            }
        }
        var main = subjects.isEmpty() ? null : subjects.getFirst();
        boolean centered = main != null && f.centerDistanceSquared(main.x(), main.y()) <= 0.03;
        if (centered != locked) {
            locked = centered;
            lockAt = now;
        }
        int pulse = locked && effects ? (int) (4 * Math.max(0, 1 - (now - lockAt) / 155_000_000.0)) : 0;
        screenGuides(g, f);
        int focus = Math.clamp(Math.min(f.width(), f.height()) / 14, 5, 16) + pulse;
        g.outline(mid - focus - 1, cy - focus - 1, focus * 2 + 3, focus * 2 + 3, GUIDE_SHADOW);
        g.outline(mid - focus, cy - focus, focus * 2 + 1, focus * 2 + 1, centered ? LOCKED : GUIDE);
        markers(g, font, f, settings.preferences(), subjects);
        if (shutterElapsed >= 0 && shutterElapsed < IRIS) {
            int blade = (int) Math.ceil(f.height() * 0.5 * Math.sin(Math.PI * shutterElapsed / IRIS));
            g.fill(x, y, r, y + blade, BLADE);
            g.fill(x, b - blade, r, b, BLADE);
        }
        g.disableScissor();
    }

    static int slide(CompactCameraLayout compact, int height, double transition) {
        int travel = compact == null ? height : Math.min(14, Math.max(0, height - compact.body().bottom()));
        return (int) Math.round(travel * (1 - transition) * (1 - transition));
    }

    private static void compactBody(GuiGraphicsExtractor g, ViewfinderFrame f, CompactCameraLayout pocket,
                                    long shutterElapsed) {
        var body = pocket.body();
        int bezel = 0xFF242D32;
        g.fill(body.x(), body.y(), body.right(), f.top(), bezel);
        g.fill(body.x(), f.top(), f.left(), f.bottom(), bezel);
        g.fill(f.right(), f.top(), body.right(), f.bottom(), bezel);
        g.fill(body.x(), f.bottom(), body.right(), body.bottom(), bezel);
        g.outline(body.x(), body.y(), body.width(), body.height(), 0xFF46545B);
        g.fill(body.x() + 1, body.y() + 1, body.right() - 1, body.y() + 2, 0xFF637077);
        var shutter = pocket.shutter();
        int press = shutterElapsed >= 0 && shutterElapsed < IRIS ? Math.max(1, shutter.height() / 2) : 0;
        g.fill(shutter.x(), shutter.y() + press, shutter.right(), shutter.bottom(), 0xFF9C6252);
        g.fill(shutter.x() + 1, shutter.y() + press, shutter.right() - 1, shutter.y() + press + 1, 0xFFE3A48B);
    }

    private static void markers(GuiGraphicsExtractor g, Font font, ViewfinderFrame f, CameraPreferences settings,
                                List<TargetSelection.Candidate<PhotoStore.Subject>> subjects) {
        String mode = settings.get(Option.MARKERS);
        if (mode.equals("off")) {
            return;
        }
        int count = settings.enabled(Option.MAIN_ONLY) ? Math.min(1, subjects.size()) : subjects.size();
        for (int i = 0; i < count; i++) {
            var spot = subjects.get(i);
            int sx = (int) spot.x();
            int sy = (int) spot.y();
            int color = LOCKED;
            int radius = SubjectLabelLayout.markerRadius(i);
            if (!mode.equals("name_only") && (i == 0 || mode.equals("brackets") || mode.equals("corners_only"))) {
                int length = mode.equals("corners_only") && i != 0 ? 1 : radius / 2;
                for (int side = -1; side <= 1; side += 2) {
                    for (int edge = -1; edge <= 1; edge += 2) {
                        int x = sx + side * radius;
                        int y = sy + edge * radius;
                        g.horizontalLine(x, x - side * length, y, color);
                        g.verticalLine(x, y, y - edge * length, color);
                    }
                }
            } else if (mode.equals("dot")) {
                g.fill(sx - 1, sy - 1, sx + 2, sy + 2, color);
            } else if (mode.equals("ticks")) {
                g.fill(sx - 2, sy - 1, sx + 3, sy + 1, color);
            }
        }
        int scale = settings.uiScale();
        int pixelHeight = scale == 0 ? Math.clamp(Math.round(g.guiHeight() * f.guiScale() / 90f), 9, 16)
                : 7 + 2 * scale;
        float textScale = pixelHeight / (float) (font.lineHeight * f.guiScale());
        int padding = Math.max(1, Math.round(2f / f.guiScale()));
        int plateHeight = (int) Math.ceil(font.lineHeight * textScale) + padding * 2;
        for (var label : SubjectLabelLayout.place(f, subjects.subList(0, count), mode.equals("name_only") || settings.enabled(Option.MARKER_NAMES),
                plateHeight, Math.max(f.height() * 0.08, (pixelHeight + 8.0) / f.guiScale()),
                i -> (int) Math.ceil(font.width(subjects.get(i).subject().name()) * textScale) + padding * 2)) {
            var area = label.bounds();
            CameraUi.fill(g, area, 0xCA152023);
            CameraUi.text(g, font, area, subjects.get(label.subjectIndex()).subject().name(), DISPLAY, textScale, padding, false);
        }
    }

    private static void status(GuiGraphicsExtractor g, Font font, CameraControlLayout layout, CameraSettings settings,
                               List<TargetSelection.Candidate<PhotoStore.Subject>> subjects, double zoom,
                               long photos, boolean compact, boolean body) {
        var zoomArea = layout.zoom();
        var count = layout.count();
        var credit = layout.credit();
        if (!body && !compact && zoomArea != null) {
            PlayerDexArt.panel(g, PlayerDexArt.CAMERA_LCD, zoomArea.x(), zoomArea.y(),
                    count.right() - zoomArea.x(), zoomArea.height());
        }
        if (layout.iconReadout() && zoomArea != null) {
            // Too narrow for both readouts. Show the zoom while it is in use, otherwise the number of players.
            var area = new CameraBounds(zoomArea.x(), zoomArea.y(), count.right() - zoomArea.x(), zoomArea.height());
            if (zoom > 1.04) {
                String label = String.format(com.playerdex.UiText.locale(), "%.1f×", zoom);
                float fit = (area.width() - 2f) / font.width(label);
                CameraUi.text(g, font, area, label, DISPLAY, Math.clamp(fit, 0.35f, readoutScale(font, area, 0.85f)), 1, false);
            } else iconCount(g, font, area, CameraUi.Icon.PERSON, subjects.size());
            count = null;
        } else {
            String label = String.format(com.playerdex.UiText.locale(), "%.1f×", zoom);
            if (!settings.zoomEnabled() && body && zoomArea != null && font.width(com.playerdex.UiText.get("playerdex.camera.external_zoom", label)) + 2 <= zoomArea.width()) {
                label = com.playerdex.UiText.get("playerdex.camera.external_zoom", label);
            }
            CameraUi.text(g, font, zoomArea, label, settings.zoomEnabled() ? DISPLAY : 0xFFA4B4B3,
                    readoutScale(font, zoomArea, compact ? 0.85f : 1), 1, false);
        }
        String inFrame = com.playerdex.UiText.number(subjects.size()) + com.playerdex.UiText.get("playerdex.ui.in_frame");
        if (count != null && (compact || font.width(inFrame) * 0.85f + 2 > count.width())) {
            iconCount(g, font, count, CameraUi.Icon.PERSON, subjects.size());
        } else if (count != null) {
            CameraUi.text(g, font, count, inFrame, DISPLAY, readoutScale(font, count, 0.85f), 1, false);
        }
        if (layout.film() != null) {
            iconCount(g, font, layout.film(), CameraUi.Icon.FILM, photos);
        }
        if (credit != null && !subjects.isEmpty() && !settings.preferences().get(Option.MARKERS).equals("off")) {
            String name = subjects.getFirst().subject().name();
            float preferred = readoutScale(font, credit, compact ? 0.85f : 1);
            float fit = (credit.width() - 2f) / Math.max(1, font.width(name));
            CameraUi.text(g, font, credit, name, LOCKED, Math.clamp(fit, 0.35f, preferred), 1, body);
        }
    }

    private static float readoutScale(Font font, CameraBounds area, float preferred) {
        return area == null ? preferred : Math.clamp((area.height() - 2f) / font.lineHeight, 0.35f, preferred);
    }

    private static void iconCount(GuiGraphicsExtractor g, Font font, CameraBounds area, CameraUi.Icon icon,
                                  long count) {
        int iconWidth = Math.min(10, area.width() / 2);
        CameraUi.icon(g, new CameraBounds(area.x(), area.y(), iconWidth, area.height()), icon, 1, DISPLAY);
        int textWidth = area.width() - iconWidth;
        String number = com.playerdex.UiText.number(count);
        float scale = readoutScale(font, area, 0.8f);
        if (font.width(number) * scale + 2 > textWidth) number = "…";
        CameraUi.text(g, font, new CameraBounds(area.x() + iconWidth, area.y(), textWidth, area.height()),
                number, DISPLAY, scale, 1, true);
    }


    private static void screenGuides(GuiGraphicsExtractor g, ViewfinderFrame frame) {
        int height = Math.min(frame.width(), frame.height());
        int inset = Math.clamp(height / 23, 2, 12);
        int arm = Math.clamp(height / 9, 4, 24);
        for (int dx = -1; dx <= 1; dx += 2) {
            for (int dy = -1; dy <= 1; dy += 2) {
                int x = dx < 0 ? frame.left() + inset : frame.right() - inset - 1;
                int y = dy < 0 ? frame.top() + inset : frame.bottom() - inset - 1;
                g.horizontalLine(x - 1, x - dx * arm + 1, y + 1, GUIDE_SHADOW);
                g.verticalLine(x + 1, y - 1, y - dy * arm + 1, GUIDE_SHADOW);
                g.horizontalLine(x, x - dx * arm, y, GUIDE);
                g.verticalLine(x, y, y - dy * arm, GUIDE);
            }
        }
    }

    private static void sprite(GuiGraphicsExtractor g, Identifier texture, int x, int y, int w, int h) {
        if (w > 0 && h > 0) {
            g.blit(texture, x, y, x + w, y + h, 0, 1, 0, 1);
        }
    }
}
