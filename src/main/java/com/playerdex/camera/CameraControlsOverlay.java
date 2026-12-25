package com.playerdex.camera;

import com.playerdex.screen.Keycaps;
import net.minecraft.network.chat.Component;

import com.playerdex.DexControls;
import com.playerdex.data.CameraSettings;
import com.playerdex.data.PhotoStore.SavedPhoto;
import com.playerdex.screen.PhotoTextures;
import com.playerdex.screen.PhotoActions;
import com.playerdex.screen.PlayerDexArt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

final class CameraControlsOverlay {
    private static final int LIGHT = 0xFFDBF4EB;
    private static final int ACCENT = 0xFF86DFC3;
    private final List<Hit> hits = new ArrayList<>();
    private final List<Hit> controlsForLayout = new ArrayList<>();
    private final List<Hit> playbackControls = new ArrayList<>();
    private CameraControlLayout lastLayout;
    private Tooltip tooltip;

    void draw(Minecraft client, GuiGraphicsExtractor g, CameraControlLayout layout, DexControls controls, CameraSettings settings,
              boolean free, boolean selfie, SavedPhoto playback, boolean deletePending, String playbackMessage,
              PhotoTextures previews, int slide, boolean shutterPressed, boolean forceHover) {
        clear();
        var font = client.font;
        var window = client.getWindow();
        int mouseX = (int) client.mouseHandler.getScaledXPos(window);
        int mouseY = (int) client.mouseHandler.getScaledYPos(window);
        int mid = g.guiWidth() / 2;
        boolean compact = settings.viewfinderStyle().equals("compact");
        if (layout != lastLayout) {
            lastLayout = layout;
            controlsForLayout.clear();
            layout.controls().forEach((action, area) -> controlsForLayout.add(new Hit(action, area, false)));
        }

        var drawn = playback == null ? controlsForLayout : playbackControls;
        if (playback != null) {
            playbackControls.clear();
            if (g.guiWidth() < 52 || g.guiHeight() < 78) return;
            int cardHeight = Math.max(20, Math.min(176, Math.min(g.guiHeight() - 72, (g.guiWidth() - 20) * 5 / 4)));
            int cardWidth = cardHeight * 4 / 5;
            int x = mid - cardWidth / 2;
            int y = Math.max(5, (g.guiHeight() - cardHeight - 50) / 2);
            int panelWidth = Math.min(g.guiWidth() - 8, Math.max(192, cardWidth + 10));
            int panelX = mid - panelWidth / 2;
            PlayerDexArt.panel(g, PlayerDexArt.CAMERA_LCD, panelX, y - 4, panelWidth, cardHeight + 55);
            if (!previews.draw(g, playback.owner(), playback.filename(), x, y, cardWidth, cardHeight, true)) {
                g.text(font, com.playerdex.UiText.get("playerdex.ui.photo_unavailable"), x + 3, y + 6, LIGHT);
            }
            int row = y + cardHeight + 3;
            int start = panelX + 4;
            int available = panelWidth - 8;
            int half = (available - 3) / 2;
            drawn.add(new Hit(CameraAction.COPY_IMAGE, new CameraBounds(start, row, half, 14), true));
            drawn.add(new Hit(CameraAction.SAVE_PNG, new CameraBounds(start + half + 3, row, available - half - 3, 14), true));
            int third = (available - 6) / 3;
            int bookWidth = available - 2 * third - 6;
            drawn.add(new Hit(CameraAction.DELETE, new CameraBounds(start, row + 16, third, 14), true));
            drawn.add(new Hit(CameraAction.SHOW_IN_BOOK, new CameraBounds(start + third + 3, row + 16, bookWidth, 14), true));
            drawn.add(new Hit(CameraAction.PLAYBACK, new CameraBounds(start + third + bookWidth + 6, row + 16, third, 14), true));
            if (!playbackMessage.isEmpty()) {
                String notice = font.plainSubstrByWidth(playbackMessage, available);
                g.text(font, notice, mid - font.width(notice) / 2, row + 34, LIGHT, false);
            }
        }

        Hit hovered = null;
        if (free) hits.addAll(drawn);
        var forced = forceHover ? drawn.stream().filter(hit -> hit.action == CameraAction.MENU).findFirst()
                .orElse(drawn.isEmpty() ? null : drawn.getFirst()) : null;
        g.pose().pushMatrix().translate(0, playback == null ? slide : 0);
        for (var hit : drawn) {
            var area = hit.area;
            boolean hover = hit == forced || free && area.contains(mouseX, mouseY);
            boolean external = isZoom(hit.action) && !settings.zoomEnabled();
            boolean lit = switch (hit.action) {
                case GRID -> settings.thirdsGrid();
                case FLASH -> settings.flash();
                default -> false;
            };
            boolean shutter = hit.action == CameraAction.SHUTTER;
            if (!shutter && (free || hit.wide || compact)) {
                PlayerDexArt.panel(g, PlayerDexArt.CAMERA_CONTROL, area.x(), area.y(), area.width(), area.height());
            }
            if (hover) {
                if (!shutter || compact) g.outline(area.x(), area.y(), area.width(), area.height(), ACCENT);
                hovered = hit;
            }
            int color = external ? 0xFF7D8C91 : lit || hover ? ACCENT
                    : hit.action == CameraAction.GRID || hit.action == CameraAction.FLASH ? 0xFF8A9C9D : LIGHT;
            if (shutter) {
                if (!compact) drawShutter(g, area, hover, shutterPressed);
            } else {
                drawButton(g, font, hit, settings, color, selfie, playback != null, deletePending, compact ? window.getGuiScale() : 0);
            }
        }
        g.pose().popMatrix();
        if (hovered != null) {
            var action = hovered.action;
            String label = stateLabel(action, settings, selfie, playback != null, deletePending);
            var binding = controls.actions().get(action);
            Component key = binding == null ? null : Keycaps.name(binding);
            int keySpace = key == null ? 0 : Keycaps.width(font, key) + 4;
            label = font.plainSubstrByWidth(label, Math.max(0, g.guiWidth() - 12 - keySpace));
            var occupied = new ArrayList<>(playback == null ? layout.occupied() : drawn.stream().map(Hit::area).toList());
            if (playback == null) occupied.add(layout.aperture());
            var tip = CameraControlLayout.tooltip(layout.screen(), hovered.area, font.width(label) + 8 + keySpace, font.lineHeight + 8,
                    occupied);
            if (tip != null && !label.isEmpty()) {
                tooltip = new Tooltip(tip, label, key);
            }
        }
    }

    void drawTooltip(GuiGraphicsExtractor g, Font font) {
        if (tooltip == null) return;
        var tip = tooltip.area;
        g.nextStratum();
        PlayerDexArt.panel(g, PlayerDexArt.CAMERA_LCD, tip.x(), tip.y(), tip.width(), tip.height());
        if (tooltip.key == null) {
            CameraUi.text(g, font, tip, tooltip.label, LIGHT, 1, 4, false);
        } else {
            g.text(font, tooltip.label, tip.x() + 4, tip.y() + (tip.height() - font.lineHeight) / 2, LIGHT, false);
            int width = Keycaps.width(font, tooltip.key);
            Keycaps.draw(g, font, tooltip.key, tip.right() - width - 4, tip.y() + (tip.height() - 11) / 2, width);
        }
    }

    private static void drawShutter(GuiGraphicsExtractor g, CameraBounds area, boolean hover, boolean pressed) {
        int frame = pressed ? 2 : hover ? 1 : 0;
        g.blit(PlayerDexArt.CAMERA_SHUTTER, area.x(), area.y(), area.right(), area.bottom(),
                frame / 3f, (frame + 1) / 3f, 0, 1);
    }

    private static void drawButton(GuiGraphicsExtractor g, Font font, Hit hit, CameraSettings settings, int color,
                                   boolean selfie, boolean playback, boolean deletePending, int compactScale) {
        if (hit.wide) {
            CameraUi.text(g, font, hit.area, stateLabel(hit.action, settings, selfie, playback, deletePending),
                    color, 1, 1, false);
            return;
        }
        if (hit.action == CameraAction.QUALITY) {
            // Rising bars. Four fit inside the smallest button, so some neighboring steps share a bar.
            int steps = 4;
            int levels = com.playerdex.data.PhotoQuality.values().length;
            int lit = Math.ceilDiv((settings.preferences().quality().ordinal() + 1) * steps, levels);
            int bar = Math.max(1, (hit.area.width() - 6) / (steps * 2 - 1));
            int left = hit.area.x() + (hit.area.width() - bar * (steps * 2 - 1)) / 2;
            int tall = Math.max(steps, hit.area.height() - 6);
            int base = hit.area.y() + (hit.area.height() + tall) / 2;
            for (int i = 0; i < steps; i++) {
                int x = left + i * bar * 2;
                g.fill(x, base - tall * (i + 1) / steps, x + bar, base,
                        i < lit ? color : 0xFF56666A);
            }
            return;
        }
        var icon = switch (hit.action) {
            case ASPECT -> CameraUi.Icon.ASPECT;
            case GRID -> CameraUi.Icon.GRID;
            case FLASH -> CameraUi.Icon.FLASH;
            case MENU -> CameraUi.Icon.MENU;
            case ZOOM_IN -> CameraUi.Icon.PLUS;
            case ZOOM_OUT -> CameraUi.Icon.MINUS;
            default -> throw new IllegalArgumentException("Missing camera control icon: " + hit.action);
        };
        CameraUi.icon(g, hit.area, icon, settings.preferences().aspect().ratio(), color, compactScale);
    }

    CameraAction hit(double x, double y) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            if (hits.get(i).area.contains(x, y)) {
                return hits.get(i).action;
            }
        }
        return null;
    }

    void clear() {
        hits.clear();
        tooltip = null;
    }

    private static String stateLabel(CameraAction action, CameraSettings settings, boolean selfie, boolean playback,
                                     boolean deletePending) {
        if (isZoom(action) && !settings.zoomEnabled()) {
            return com.playerdex.UiText.get("playerdex.ui.zoom_external");
        }
        if (action.option() != null) {
            return action.label() + ": " + settings.preferences().label(action.option());
        }
        return switch (action) {
            case SELFIE -> selfie ? com.playerdex.UiText.get("playerdex.ui.selfie_on") : com.playerdex.UiText.get("playerdex.ui.selfie_off");
            case DELETE -> deletePending ? com.playerdex.UiText.get("playerdex.ui.confirm") : com.playerdex.UiText.get("playerdex.ui.delete");
            case COPY_IMAGE -> PhotoActions.Action.COPY.label().getString();
            case SAVE_PNG -> PhotoActions.Action.SAVE.label().getString();
            case PLAYBACK -> playback ? com.playerdex.UiText.get("playerdex.ui.back") : action.label();
            default -> action.label();
        };
    }

    private static boolean isZoom(CameraAction action) {
        return action == CameraAction.ZOOM_IN || action == CameraAction.ZOOM_OUT;
    }

    private record Hit(CameraAction action, CameraBounds area, boolean wide) { }
    private record Tooltip(CameraBounds area, String label, Component key) { }
}
