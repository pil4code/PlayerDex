package com.playerdex.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.playerdex.DexControls;
import com.playerdex.data.DexStore;
import com.playerdex.data.CameraPreferences.Option;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

public final class DexSettingsScreen extends Screen {
    private static final int ROW_HEIGHT = 17;
    private final Screen parent;
    private final DexStore dex;
    private final DexControls controls;
    private final Function<Screen, Screen> openBook;
    private final List<BindingRow> keys = new ArrayList<>();
    private final List<Label> labels = new ArrayList<>();
    private BookLayout layout;
    private KeyMapping listening;
    private int scroll;
    private int maxScroll;
    private Button cancelSkin;

    public DexSettingsScreen(Screen parent, DexStore dex, DexControls controls, Function<Screen, Screen> openBook) {
        super(Component.translatable("screen.playerdex.settings.title"));
        this.parent = parent;
        this.dex = dex;
        this.controls = controls;
        this.openBook = openBook;
    }

    @Override protected void init() {
        layout = BookLayout.fit(width, height);
        keys.clear();
        labels.clear();
        var cover = layout.cover();
        if (parent instanceof DexBookScreen book) {
            BookTheme.tabs(this::addRenderableWidget, cover.x(), cover.y(), cover.width(), BookTheme.Tab.SETTINGS, dex.editorMode(), book::openTab);
        }
        controlsPage();
        optionsPage();
        refreshKeys();
    }

    private void controlsPage() {
        var area = layout.body(false);
        var bindings = controls.essential();
        int room = Math.max(1, (area.height() - 36) / ROW_HEIGHT);
        int keyRows = Math.min(bindings.size(), room);
        int first = Math.min(scroll, bindings.size() - keyRows);
        int resetWidth = Math.min(19, area.width() / 5);
        int valueWidth = Math.min(84, area.width() * 45 / 100);
        for (int i = 0; i < keyRows; i++) {
            var key = bindings.get(first + i);
            int y = area.y() + i * ROW_HEIGHT;
            int valueX = area.right() - valueWidth - resetWidth - 3;
            labels.add(new Label(Component.translatable("playerdex.settings.key." + (first + i)), new BookLayout.Rect(area.x(), y, valueX - area.x() - 3, 15), false));
            Button bind = button(Component.empty(), new BookLayout.Rect(valueX, y, valueWidth, 14), () -> {
                listening = key;
                refreshKeys();
            }, Component.translatable(key.getName()));
            Button reset = addRenderableWidget(BookTheme.iconButton(UiIcon.RESET,
                    () -> setBinding(key, key.getDefaultKey()), new BookLayout.Rect(area.right() - resetWidth, y, resetWidth, 14)));
            keys.add(new BindingRow(key, bind, reset));
        }
        button(Component.translatable("playerdex.settings.more_keys"), area.line(area.bottom() - (parent instanceof DexBookScreen ? 30 : 42), 22),
                () -> minecraft.setScreenAndShow(new ControlsScreen(this, minecraft.options)),
                Component.translatable("playerdex.settings.more_keys"));
        if (!(parent instanceof DexBookScreen)) {
            button(Component.translatable("screen.playerdex.open_book"), area.line(area.bottom() - 16, 15),
                    () -> minecraft.setScreenAndShow(openBook.apply(this)), null);
        }
        maxScroll = bindings.size() - keyRows;
    }

    private void optionsPage() {
        var area = layout.body(true);
        var items = new ArrayList<Setting>();
        items.add(section("display"));
        items.add(setting(Component.translatable(dex.collectionSettings().uiEffects()
                ? "screen.playerdex.effects.on" : "screen.playerdex.effects.off"), dex::toggleUiEffects, null));
        items.add(option(Option.DISPLAY_QUALITY));
        items.add(option(Option.SHORTCUT));
        items.add(option(Option.HIGH_CONTRAST));
        items.add(section("privacy"));
        items.add(setting(Component.translatable("playerdex.settings.manage_data"), () -> minecraft.setScreenAndShow(new DataScreen(this, dex)), null));
        items.add(setting(Component.translatable("playerdex.skin.now"), () -> com.playerdex.PlayerDexClient.skinFetch().start(),
                Component.translatable("playerdex.settings.skin_tip")));
        items.add(setting(Component.translatable("playerdex.settings.value", Component.translatable("playerdex.skin.auto"),
                Component.translatable(dex.skinFetchPreferences().automatic() ? "playerdex.ui.on_suffix" : "playerdex.ui.off_suffix")),
                this::toggleAutomaticSkins, Component.translatable("playerdex.skin.auto_tip")));
        items.add(section("tracking"));
        items.add(option(Option.SCOPE));
        items.add(option(Option.PAUSED));
        items.add(section("general"));
        items.add(setting(Component.translatable("playerdex.welcome.again"),
                () -> minecraft.setScreenAndShow(new WelcomeScreen(this,
                        parent instanceof DexBookScreen ? parent : openBook.apply(this), dex, controls)), null));
        items.add(setting(Component.translatable(dex.notificationsEnabled() ? "playerdex.settings.notifications_on" : "playerdex.settings.notifications_off"),
                dex::toggleNotifications, Component.translatable("playerdex.settings.notifications_tip")));
        items.add(setting(Component.translatable("playerdex.settings.value", Component.translatable("playerdex.settings.achievement_toasts"),
                Component.translatable(dex.collectionSettings().achievementToasts() ? "playerdex.ui.on_suffix" : "playerdex.ui.off_suffix")),
                dex::toggleAchievementToasts, Component.translatable("playerdex.settings.achievement_toasts_tip")));
        items.add(setting(Component.translatable("playerdex.settings.open_camera"),
                () -> minecraft.setScreenAndShow(new com.playerdex.camera.CameraMenuScreen(null, dex, controls, this)), null));

        int visible = Math.max(0, (area.height() - 34) / ROW_HEIGHT);
        int limit = Math.max(0, items.size() - visible);
        maxScroll = Math.max(maxScroll, limit);
        int first = Math.min(scroll, limit);
        for (int i = first; i < Math.min(first + visible, items.size()); i++) {
            var setting = items.get(i);
            var bounds = area.line(area.y() + (i - first) * ROW_HEIGHT, 15);
            if (setting.action() == null) labels.add(new Label(setting.label(), bounds, true));
            else button(setting.label(), bounds, () -> {
                setting.action().run();
                if (minecraft.gui.screen() == this) rebuildWidgets();
            }, setting.tip());
        }
        var status = skinStatusArea(area);
        int cancelWidth = Math.min(47, status.width() / 2);
        cancelSkin = button(Component.translatable("gui.cancel"), new BookLayout.Rect(status.right() - cancelWidth, status.y(),
                cancelWidth, status.height()), () -> com.playerdex.PlayerDexClient.skinFetch().cancel(), null);
        syncSkinControls();
        if (maxScroll > 0) {
            int w = Math.min(22, area.width() / 3);
            var footer = area.bottom() - 14;
            addRenderableWidget(BookTheme.iconButton(UiIcon.UP, () -> scroll(-1), new BookLayout.Rect(area.x(), footer, w, 14))).active = scroll > 0;
            addRenderableWidget(BookTheme.iconButton(UiIcon.DOWN, () -> scroll(1), new BookLayout.Rect(area.right() - w, footer, w, 14))).active = scroll < maxScroll;
        }
    }

    private void toggleAutomaticSkins() {
        var option = dex.skinFetchPreferences();
        if (!option.automatic() && option.needsConsent()) {
            minecraft.setScreenAndShow(new ConfirmScreen(ok -> {
                if (ok) setAutomaticSkins(true, true);
                minecraft.setScreenAndShow(this);
            }, Component.translatable("playerdex.skin.consent.title"), Component.translatable("playerdex.skin.consent.body"),
                    Component.translatable("playerdex.skin.enable"), Component.translatable("gui.cancel")));
            return;
        }
        setAutomaticSkins(!option.automatic(), false);
    }

    private void setAutomaticSkins(boolean enabled, boolean accepted) {
        dex.setSkinFetchPreferences(dex.skinFetchPreferences().withAutomatic(enabled, accepted));
        com.playerdex.PlayerDexClient.skinFetch().automaticChanged(enabled);
        com.playerdex.data.LocalFiles.submit(dex::save);
    }

    private void syncSkinControls() {
        cancelSkin.visible = cancelSkin.active = cancelSkin.getHeight() > 0 && com.playerdex.PlayerDexClient.skinFetch().progress().running();
    }

    static BookLayout.Rect skinStatusArea(BookLayout.Rect body) {
        return body.height() < 31 ? body.line(body.bottom(), 0) : body.line(body.bottom() - 31, 14);
    }

    @Override public void tick() { if (cancelSkin != null) syncSkinControls(); }

    private Setting option(Option option) {
        String title = option == Option.DISPLAY_QUALITY ? com.playerdex.UiText.get("playerdex.settings.photo_display") : option.title();
        return setting(Component.translatable("playerdex.settings.value", title, dex.cameraSettings().preferences().label(option)),
                () -> dex.cycleCameraOption(option), null);
    }

    private static Setting section(String name) { return setting(Component.translatable("playerdex.settings." + name), null, null); }
    private static Setting setting(Component label, Runnable action, Component tip) { return new Setting(label, action, tip); }

    private Button button(Component caption, BookLayout.Rect rect, Runnable action, Component tip) {
        var button = addRenderableWidget(BookTheme.button(caption, ignored -> action.run(), rect.x(), rect.y(), rect.width(), rect.height()));
        if (tip != null) button.setTooltip(Tooltip.create(tip));
        return button;
    }

    void showTourBottom() { scroll(maxScroll); }
    void showTourPrivacy() { scroll(5); }

    private void scroll(int amount) {
        int next = Math.clamp(scroll + amount, 0, maxScroll);
        if (next != scroll) { scroll = next; rebuildWidgets(); }
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical != 0 && layout.cover().contains(x, y) && listening == null) {
            scroll(vertical < 0 ? 1 : -1);
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (listening == null) {
            if (event.key() == GLFW.GLFW_KEY_PAGE_DOWN || event.key() == GLFW.GLFW_KEY_PAGE_UP) {
                scroll(event.key() == GLFW.GLFW_KEY_PAGE_DOWN ? 4 : -4);
                return true;
            }
            return com.playerdex.PlayerDexClient.closeBook(this, event) || super.keyPressed(event);
        }
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
            listening = null;
            refreshKeys();
        } else {
            setBinding(listening, event.key() == GLFW.GLFW_KEY_BACKSPACE ? InputConstants.UNKNOWN : InputConstants.getKey(event));
        }
        return true;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (listening == null) return super.mouseClicked(event, doubleClick);
        setBinding(listening, InputConstants.Type.MOUSE.getOrCreate(event.button()));
        return true;
    }

    private void setBinding(KeyMapping key, InputConstants.Key input) {
        key.setKey(input);
        KeyMapping.resetMapping();
        minecraft.options.save();
        listening = null;
        refreshKeys();
    }

    private void refreshKeys() {
        for (BindingRow row : keys) {
            var key = row.key();
            Component message = Keycaps.name(key);
            if (key == listening) message = Component.translatable("screen.playerdex.binding_listening");
            var conflicts = key.isUnbound() ? java.util.List.<String>of() : java.util.Arrays.stream(minecraft.options.keyMappings)
                    .filter(other -> other != key && key.same(other))
                    .map(other -> Component.translatable(other.getName()).getString()).distinct().sorted().toList();
            BookTheme.bindingConflict(row.bind(), !conflicts.isEmpty());
            row.bind().setTooltip(Tooltip.create(conflicts.isEmpty() ? Component.translatable(key.getName())
                    : Component.translatable("playerdex.settings.conflict_detail", String.join(", ", conflicts))));
            row.bind().setMessage(message);
            row.reset().active = !key.isDefault();
        }
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        BookTheme.book(g, layout);
        var left = layout.left();
        var right = layout.right();
        TextFit.draw(g, font, Component.translatable("playerdex.ui.controls"), left.line(left.y(), 12), false, BookTheme.INK, x, y);
        TextFit.draw(g, font, title, right.line(right.y(), 12), false, BookTheme.INK, x, y);
        var status = skinStatusArea(layout.body(true));
        int available = cancelSkin.visible ? Math.max(0, cancelSkin.getX() - status.x() - 3) : status.width();
        var progress = com.playerdex.PlayerDexClient.skinFetch().progress();
        if (progress.state() != com.playerdex.skin.SkinFetchQueue.State.IDLE) TextFit.draw(g, font, SkinStatus.label(progress),
                new BookLayout.Rect(status.x(), status.y(), available, status.height()), false, BookTheme.MUTED, x, y);
        for (var label : labels) TextFit.draw(g, font, label.text(), label.bounds(), false,
                label.heading() ? BookTheme.INK : BookTheme.MUTED, x, y);
        super.extractRenderState(g, x, y, delta);
    }

    @Override public void onClose() { minecraft.setScreenAndShow(parent); }
    @Override public boolean isPauseScreen() { return false; }

    private record BindingRow(KeyMapping key, Button bind, Button reset) {}
    private record Setting(Component label, Runnable action, Component tip) {}
    private record Label(Component text, BookLayout.Rect bounds, boolean heading) {}
}
