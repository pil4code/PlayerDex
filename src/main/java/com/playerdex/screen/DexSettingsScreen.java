package com.playerdex.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.playerdex.DexControls;
import com.playerdex.data.DexStore;
import com.playerdex.data.CameraPreferences.Option;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

public final class DexSettingsScreen extends Screen {
    private static final int INK = BookTheme.INK;
    private static final int MUTED = BookTheme.MUTED;
    private static final int ROW_HEIGHT = 18;
    private final Screen parent;
    private final DexStore dex;
    private final DexControls controls;
    private final Function<Screen, Screen> openBook;
    private final List<BindingRow> rows = new ArrayList<>();
    private final BookEffects effects;
    private KeyMapping listening;
    private boolean conflicts;
    private int left;
    private int top;
    private int panelWidth;
    private int footer;
    private int panelHeight;
    private int keyWidth;
    private boolean opened;
    private int optionsPage;
    private int bindingsPage;

    public DexSettingsScreen(Screen parent, DexStore dex, DexControls controls, Function<Screen, Screen> openBook) {
        super(Component.translatable("screen.playerdex.settings.title"));
        this.parent = parent;
        this.dex = dex;
        this.controls = controls;
        this.openBook = openBook;
        effects = new BookEffects(dex);
    }

    @Override
    protected void init() {
        rows.clear();
        panelWidth = Math.min(442, width - 36);
        panelHeight = Math.min(268, height - 38);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        footer = top + panelHeight - 26;
        int right = left + panelWidth;
        int middle = left + panelWidth / 2;
        int optionX = middle + 13;
        int optionWidth = right - 12 - optionX;
        keyWidth = Math.min(62, (middle - left) / 3);
        if (parent instanceof DexBookScreen book) {
            BookTheme.tabs(this::addRenderableWidget, left, top, panelWidth, BookTheme.Tab.SETTINGS, book::openTab);
        }
        addCameraOptions(optionX, optionWidth, right);
        addRenderableWidget(BookTheme.button(Component.translatable("playerdex.ui.camera_menu"), button ->
                minecraft.setScreenAndShow(new com.playerdex.camera.CameraMenuScreen(null, dex, controls, this)),
                optionX, footer - 17, Math.min(optionWidth, 90), 14));
        addRenderableWidget(BookTheme.button(Component.translatable("playerdex.data.title"), button ->
                minecraft.setScreenAndShow(new DataScreen(this, dex)), optionX + 93, footer - 17, Math.max(28, optionWidth - 93), 14));
        var bindings = controls.bindings();
        int rowsPerPage = Math.max(1, (footer - top - 26) / ROW_HEIGHT);
        int pages = Math.ceilDiv(bindings.size(), rowsPerPage);
        bindingsPage = Math.min(bindingsPage, pages - 1);
        int from = bindingsPage * rowsPerPage;
        for (KeyMapping key : bindings.subList(from, Math.min(from + rowsPerPage, bindings.size()))) {
            int y = top + 26 + rows.size() * ROW_HEIGHT;
            Button bind = addRenderableWidget(BookTheme.button(Component.empty(), button -> {
                listening = key;
                refreshButtons();
            }, middle - keyWidth - 43, y, keyWidth, 15));
            Button reset = addRenderableWidget(BookTheme.button(Component.translatable("controls.reset"), button ->
                    setBinding(key, key.getDefaultKey()), middle - 39, y, 32, 15));
            reset.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("controls.reset")));
            rows.add(new BindingRow(key, bind, reset, y));
        }
        if (pages > 1) {
            addRenderableWidget(BookTheme.button(Component.literal((bindingsPage + 1) + "/" + pages + com.playerdex.UiText.get("playerdex.ui.keys")), button -> {
                listening = null;
                bindingsPage = (bindingsPage + 1) % pages;
                rebuildWidgets();
            }, middle - 63, top + 5, 54, 15));
        }
        option(this::alertsLabel, dex::toggleNotifications, optionX, footer, Math.min(optionWidth - 48, 80));
        if (!(parent instanceof DexBookScreen)) {
            addRenderableWidget(BookTheme.button(Component.translatable("screen.playerdex.open_book"), button ->
                    minecraft.setScreenAndShow(openBook.apply(this)), left + 12, footer, 85, 15));
        }
        addRenderableWidget(BookTheme.button(Component.translatable("gui.done"), button -> onClose(),
                right - 50, footer, 38, 15));
        refreshButtons();
        if (!opened && parent instanceof DexBookScreen) {
            effects.turn(minecraft, 1);
        }
        opened = true;
    }

    private void addCameraOptions(int x, int w, int right) {
        var options = new ArrayList<Runnable>();
        var labels = new ArrayList<Supplier<Component>>();
        for (Option option : Option.values()) {
            if (option == Option.TIP_SEEN || option == Option.SCOPE
                    || option == Option.PAUSED || option == Option.STORAGE_CAP || option == Option.TIPS) continue;
            labels.add(() -> Component.literal(option.title() + ": " + dex.cameraSettings().preferences().label(option)));
            options.add(() -> dex.cycleCameraOption(option));
        }
        labels.add(() -> Component.literal(com.playerdex.UiText.get("playerdex.ui.minimum_size") + dex.cameraSettings().preferences().minimumSubjectPercent() + "%"));
        options.add(() -> {
            var preferences = dex.cameraSettings().preferences();
            int percent = preferences.minimumSubjectPercent();
            dex.updateCameraPreferences(preferences.withMinimum(percent >= 12 ? 0 : percent + 2));
        });
        labels.add(0, () -> toggleLabel(com.playerdex.UiText.get("playerdex.ui.scale_sensitivity"), dex.cameraSettings().scaleSensitivity()));
        options.add(0, () -> dex.updateViewfinder(null, !dex.cameraSettings().scaleSensitivity(), null, null));
        labels.add(0, () -> toggleLabel(com.playerdex.UiText.get("playerdex.ui.playerdex_zoom"), dex.cameraSettings().zoomEnabled()));
        options.add(0, () -> dex.updateViewfinder(!dex.cameraSettings().zoomEnabled(), null, null, null));
        labels.add(0, () -> Component.translatable("playerdex.skin.now"));
        options.add(0, () -> SkinSettingsScreen.startFrom(minecraft, this, dex));
        if (dex.editorMode()) {
            labels.add(0, () -> Component.translatable("playerdex.rarity.list"));
            options.add(0, () -> minecraft.setScreenAndShow(new RaritySettingsScreen(this, dex)));
        }
        labels.add(0, this::effectsLabel);
        options.add(0, dex::toggleUiEffects);
        int count = Math.max(1, (footer - top - 27) / ROW_HEIGHT);
        int pages = Math.max(1, Math.ceilDiv(options.size(), count));
        optionsPage = Math.min(optionsPage, pages - 1);
        int start = optionsPage * count;
        for (int i = start; i < Math.min(start + count, options.size()); i++) {
            Button button = option(labels.get(i), options.get(i), x, top + 26 + (i - start) * ROW_HEIGHT, w);
            if (i == Option.QUALITY.ordinal() + 3) {
                button.setTooltip(net.minecraft.client.gui.components.Tooltip.create(
                        Component.literal(dex.cameraSettings().preferences().quality().estimate())));
            }
        }
        if (pages > 1) {
            addRenderableWidget(BookTheme.button(Component.literal((optionsPage + 1) + "/" + pages + " ›"), button -> {
                optionsPage = (optionsPage + 1) % pages;
                rebuildWidgets();
            }, right - 50, top + 5, 37, 15));
        }
    }

    private Button option(Supplier<Component> label, Runnable change, int x, int y, int width) {
        return addRenderableWidget(BookTheme.button(label.get(), button -> {
            change.run();
            button.setMessage(label.get());
            if (button.getMessage().getString().startsWith(com.playerdex.UiText.get("playerdex.ui.quality"))) {
                button.setTooltip(net.minecraft.client.gui.components.Tooltip.create(
                        Component.literal(dex.cameraSettings().preferences().quality().estimate())));
            }
        }, x, y, width, 15));
    }

    private static Component toggleLabel(String label, boolean enabled) {
        return Component.literal(label + (enabled ? com.playerdex.UiText.get("playerdex.ui.on") : com.playerdex.UiText.get("playerdex.ui.off")));
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (listening == null) {
            return super.keyPressed(event);
        }
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
            listening = null;
            refreshButtons();
        } else {
            var input = event.key() == GLFW.GLFW_KEY_BACKSPACE ? InputConstants.UNKNOWN : InputConstants.getKey(event);
            setBinding(listening, input);
        }
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (listening == null) {
            return super.mouseClicked(event, doubleClick);
        }
        setBinding(listening, InputConstants.Type.MOUSE.getOrCreate(event.button()));
        return true;
    }

    private void setBinding(KeyMapping key, InputConstants.Key input) {
        key.setKey(input);
        KeyMapping.resetMapping();
        minecraft.options.save();
        listening = null;
        refreshButtons();
    }

    private void refreshButtons() {
        conflicts = false;
        for (BindingRow row : rows) {
            KeyMapping key = row.key;
            boolean duplicate = !key.isUnbound() && controls.bindings().stream().anyMatch(other ->
                    other != key && key.same(other));
            conflicts |= duplicate;
            Component label = key.getTranslatedKeyMessage();
            if (key == listening) {
                label = Component.translatable("screen.playerdex.binding_listening").withStyle(ChatFormatting.YELLOW);
            } else if (duplicate) {
                label = label.copy().withStyle(ChatFormatting.GOLD);
            }
            row.bind.setMessage(label);
            row.reset.active = !key.isDefault();
        }
    }

    private Component alertsLabel() {
        return Component.translatable(dex.notificationsEnabled() ? "screen.playerdex.alerts.on" : "screen.playerdex.alerts.off");
    }

    private Component effectsLabel() {
        return Component.translatable(dex.collectionSettings().uiEffects()
                ? "screen.playerdex.effects.on" : "screen.playerdex.effects.off");
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int right = left + panelWidth;
        BookTheme.book(graphics, left, top, panelWidth, panelHeight);
        graphics.text(font, com.playerdex.UiText.get("playerdex.ui.controls"), left + 12, top + 12, INK, false);
        graphics.text(font, com.playerdex.UiText.get("playerdex.ui.camera_and_effects"), left + panelWidth / 2 + 13, top + 12, INK, false);
        for (BindingRow row : rows) {
            String name = Component.translatable(row.key.getName()).getString();
            graphics.text(font, font.plainSubstrByWidth(name, panelWidth / 2 - keyWidth - 57),
                    left + 12, row.y + 4, INK, false);
        }
        if (listening != null || conflicts) {
            String key = listening != null ? "screen.playerdex.binding_help" : "screen.playerdex.shared_binding";
            graphics.text(font, font.plainSubstrByWidth(Component.translatable(key).getString(), panelWidth / 2 - 22),
                    left + 12, footer + 3, MUTED, false);
        }
        if (dex.editorMode()) graphics.text(font, Component.translatable("playerdex.rarity.editor"), left + 14, top + 15, MUTED, false);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        effects.draw(graphics, left + 7, top + 6, right - 7, top + panelHeight - 12);
    }

    @Override
    public void onClose() {
        minecraft.setScreenAndShow(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private record BindingRow(KeyMapping key, Button bind, Button reset, int y) {
    }
}
