package com.playerdex.screen;

import com.playerdex.UiText;
import com.playerdex.data.DexBackup;
import com.playerdex.data.LocalFiles;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Saves the Dex to a file, or picks a saved file to load. */
final class BackupScreen extends Screen {
    private final Screen parent;
    private final DexBackup backup;
    private BookLayout layout;
    private List<DexBackup.Found> files;
    private Component status = Component.empty();
    private boolean busy;
    private int scroll, maxScroll;

    BackupScreen(Screen parent, DexBackup backup) {
        super(tr("title"));
        this.parent = parent;
        this.backup = backup;
    }

    private static Component tr(String key, Object... args) { return Component.translatable("playerdex.backup." + key, args); }

    @Override protected void init() {
        layout = BookLayout.fit(width, height);
        var list = layout.body(false);
        var info = layout.body(true);
        button(tr("save"), list.line(list.y(), 15), this::save).active = !busy;
        int slots = Math.max(0, (list.height() - 34) / 17);
        maxScroll = files == null ? 0 : Math.max(0, files.size() - slots);
        scroll = Math.clamp(scroll, 0, maxScroll);
        for (int i = 0; files != null && i < Math.min(slots, files.size() - scroll); i++) {
            var file = files.get(scroll + i);
            var row = list.line(list.y() + 17 + i * 17, 15);
            String name = file.file().getFileName().toString();
            var button = button(file.info() == null ? Component.literal(name) : file.automatic()
                    ? tr("automatic", TimeText.exact(file.created())) : TimeText.exact(file.created()), row, () -> confirm(file));
            button.active = !busy && file.info() != null;
            button.setTooltip(Tooltip.create(file.info() == null ? tr("unreadable", name)
                    : tr("file_tip", name, UiText.number(file.info().players()), UiText.number(file.info().photos()))));
        }
        var foot = list.line(list.bottom() - 15, 15);
        button(Component.translatable("gui.back"), foot.column(0, maxScroll > 0 ? 3 : 1, 3), this::onClose);
        if (maxScroll > 0) {
            step(foot.column(1, 3, 3), -1);
            step(foot.column(2, 3, 3), 1);
        }
        button(tr("folder"), info.line(info.bottom() - 15, 15), this::openFolder);
        if (files == null) refresh();
    }

    private void step(BookLayout.Rect area, int direction) {
        var button = addRenderableWidget(BookTheme.iconButton(direction < 0 ? UiIcon.UP : UiIcon.DOWN, () -> scroll(direction * 3), area));
        button.active = direction < 0 ? scroll > 0 : scroll < maxScroll;
    }

    private void scroll(int by) {
        int next = Math.clamp(scroll + by, 0, maxScroll);
        if (next != scroll) { scroll = next; rebuildWidgets(); }
    }

    private Button button(Component label, BookLayout.Rect area, Runnable action) {
        return addRenderableWidget(BookTheme.button(label, ignored -> action.run(), area.x(), area.y(), area.width(), area.height()));
    }

    private void openFolder() {
        try {
            java.nio.file.Files.createDirectories(backup.folder());
            com.playerdex.compat.GameCompat.openFolder(backup.folder());
        } catch (java.io.IOException | RuntimeException failure) { status = Component.translatable("playerdex.data.error"); }
    }

    private void refresh() {
        CompletableFuture.supplyAsync(() -> {
            try { return backup.list(); }
            catch (java.io.IOException | RuntimeException failure) { return List.<DexBackup.Found>of(); }
        }).thenAccept(found -> minecraft.execute(() -> {
            files = found;
            if (minecraft.gui.screen() == this) rebuildWidgets();
        }));
    }

    private void save() {
        run(tr("saving"), () -> {
            var file = backup.save();
            return tr("saved", file.getFileName().toString());
        });
    }

    private void confirm(DexBackup.Found file) {
        minecraft.setScreenAndShow(new SafeConfirmation(this, ok -> {
            minecraft.setScreenAndShow(this);
            if (ok) run(tr("restoring"), () -> {
                var result = backup.restore(file.file());
                return tr(result.previous() == null ? "restored" : "restored_previous", UiText.number(result.players()), UiText.number(result.photos()));
            });
        }, tr("restore"), tr("restore_confirm", TimeText.exact(file.created()), UiText.number(file.info().players()),
                UiText.number(file.info().photos())), tr("restore")));
    }

    private void run(Component pending, java.util.concurrent.Callable<Component> work) {
        if (busy) return;
        busy = true;
        status = pending;
        rebuildWidgets();
        LocalFiles.submit(work).whenComplete((done, failure) -> minecraft.execute(() -> {
            busy = false;
            if (failure != null) LoggerFactory.getLogger("PlayerDex").warn("Backup failed", failure);
            status = done != null ? done : tr(failure.getCause() instanceof DexBackup.NewerVersionException ? "newer" : "failed");
            // Someone who already left still needs to know how it went.
            if (minecraft.gui.screen() != this) minecraft.gui.hud.getChat().addClientSystemMessage(status);
            refresh();
        }));
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        BookTheme.book(g, layout);
        var left = layout.left();
        var right = layout.right();
        TextFit.draw(g, font, title, left.line(left.y(), 12), false, BookTheme.INK, x, y);
        TextFit.draw(g, font, tr("heading"), right.line(right.y(), 12), false, BookTheme.INK, x, y);
        var list = layout.body(false);
        if (files != null && files.isEmpty()) TextFit.wrapped(g, font, tr("none"),
                new BookLayout.Rect(list.x(), list.y() + 24, list.width(), Math.max(0, list.height() - 42)), BookTheme.MUTED);
        var info = layout.body(true);
        int top = info.y();
        if (!status.getString().isEmpty()) {
            for (var line : font.split(status, Math.max(1, info.width()))) {
                g.text(font, line, info.x(), top, 0xFF7A3A1C, false);
                top += 10;
            }
            top += 5;
        }
        TextFit.wrapped(g, font, tr("about"), new BookLayout.Rect(info.x(), top, info.width(), Math.max(0, info.bottom() - 18 - top)), BookTheme.INK);
        super.extractRenderState(g, x, y, delta);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical == 0 || !layout.left().contains(x, y)) return super.mouseScrolled(x, y, horizontal, vertical);
        scroll(vertical < 0 ? 2 : -2);
        return true;
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        return com.playerdex.PlayerDexClient.closeBook(this, event) || super.keyPressed(event);
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { minecraft.setScreenAndShow(parent); }
}
