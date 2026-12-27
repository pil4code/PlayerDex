package com.playerdex.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.playerdex.UiText;
import com.playerdex.collection.FilterSet;
import com.playerdex.collection.IdentityRarity;
import com.playerdex.collection.Rarity;
import com.playerdex.data.DexStore;
import com.playerdex.data.LocalFiles;
import com.playerdex.data.RarityList;
import com.playerdex.editor.EditorLookup;
import com.playerdex.screen.BookLayout.Rect;
import com.playerdex.skin.SkinDisk;
import com.playerdex.tracking.EncounterTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

final class EditorScreen extends Screen {
    static final int STEP = 17;
    private final DexBookScreen book;
    private final DexStore dex;
    private final RarityList list;
    private final EncounterTracker tracker;
    private final SkinTextures skins;
    private final FilterSet filters = new FilterSet();
    private final List<RosterRow> roster = new ArrayList<>();
    private final List<Label> labels = new ArrayList<>();
    private EditorLookup lookup;
    private BookLayout layout;
    private BookRibbons ribbons;
    private Button previous, next, clear, resolve;
    private int page, scroll, scrollLimit;
    private boolean tags;
    private String query = "", lookupName = "", tagName = "", color = "neutral", icon = "none", tagId;
    private RarityList.Ref selection;
    private RarityList.Profile lookedUp;
    private SkinDisk.Pixels lookedUpSkin;
    private Component status = Component.empty();
    // Saved after a short pause in typing, so a whole note is one undo step.
    private static final int NOTE_DELAY = 15;
    private RarityList.Ref draftRef;
    private String draft;
    private int draftTicks;

    EditorScreen(DexBookScreen book, DexStore dex, EncounterTracker tracker, UUID initial) {
        super(Component.translatable("playerdex.editor.title"));
        this.book = book;
        this.dex = dex;
        list = dex.rarityList();
        this.tracker = tracker;
        skins = new SkinTextures(dex, tracker.skinDisk());
        if (initial != null) selection = new RarityList.Ref(initial, dex.get(initial) == null ? null : dex.get(initial).username());
    }

    @Override protected void init() {
        if (!list.editable()) { minecraft.setScreenAndShow(book); return; }
        if (lookup == null) lookup = new EditorLookup(list);
        layout = BookLayout.fit(width, height);
        var cover = layout.cover();
        BookTheme.tabs(this::addRenderableWidget, cover.x(), cover.y(), cover.width(), BookTheme.Tab.EDITOR, true, book::openTab);
        labels.clear();
        roster.clear();
        ribbons = null;
        buildRoster(layout.body(false));
        buildForm(layout.body(true));
        refreshRoster();
    }

    private void buildRoster(Rect area) {
        int y = area.y();
        var header = row(area, y);
        button("playerdex.editor.players", header.column(0, 2, 3), () -> pane(false)).active = tags;
        button("playerdex.editor.tags", header.column(1, 2, 3), () -> pane(true)).active = !tags;
        field(row(area, y + STEP), "playerdex.editor.search", query, 32, value -> { query = value; page = 0; refreshRoster(); });
        y += 2 * STEP;
        if (!tags) {
            var add = row(area, y);
            field(add.column(0, 2, 3), "playerdex.editor.add_player", lookupName, 16, value -> lookupName = value);
            button("playerdex.editor.lookup", add.column(1, 2, 3), this::lookupName);
            y += STEP;
        }
        int footer = area.bottom() - (tags ? 15 : 32);
        for (int top = y; top + 15 <= footer; top += STEP) roster.add(addRenderableWidget(new RosterRow(row(area, top))));
        var nav = row(area, footer);
        previous = addRenderableWidget(BookTheme.iconButton(UiIcon.LEFT, () -> { page--; refreshRoster(); }, nav.column(0, 3, 3)));
        clear = button("playerdex.ribbon.clear", nav.column(1, 3, 3), () -> { if (ribbons != null) ribbons.clear(); });
        next = addRenderableWidget(BookTheme.iconButton(UiIcon.RIGHT, () -> { page++; refreshRoster(); }, nav.column(2, 3, 3)));
        resolve = tags ? null : button("playerdex.editor.resolve", row(area, footer + STEP), this::resolveNames);
        if (!tags) ribbons = new BookRibbons(filters, this::addRenderableWidget, () -> { page = 0; refreshRoster(); },
                dex.collectionSettings().uiEffects(), false, layout,
                List.of(new BookRibbons.Spec("rarity", UiIcon.DIAMOND, () -> java.util.Arrays.stream(Rarity.values())
                                .map(tier -> new BookRibbons.Choice(tier.name(), Component.literal(tier.nameText()), null, BookTheme.gem(tier))).toList()),
                        new BookRibbons.Spec("tags", UiIcon.TAG_GRID, () -> list.rules().tags().values().stream()
                                .map(tag -> new BookRibbons.Choice(tag.id(), Component.literal(tag.label()), TagChip.icon(tag.icon()))).toList())));
    }

    private void buildForm(Rect area) {
        var form = new ArrayList<Consumer<Rect>>();
        if (tags) tagForm(form);
        else playerForm(form);
        int capacity = Math.max(0, (area.height() - 19) / STEP);
        scrollLimit = Math.max(0, form.size() - capacity);
        scroll = Math.clamp(scroll, 0, scrollLimit);
        for (int i = scroll; i < Math.min(scroll + capacity, form.size()); i++)
            form.get(i).accept(row(area, area.y() + (i - scroll) * STEP));
        var footer = row(area, area.bottom() - 15);
        button("playerdex.editor.undo", footer.column(0, 3, 3), () -> work(list::undo))
                .setTooltip(Tooltip.create(Component.translatable("playerdex.editor.undo_tip")));
        button("playerdex.rarity.reload", footer.column(1, 3, 3), () -> work(() -> { list.reload(); return null; }));
        button("playerdex.rarity.export", footer.column(2, 3, 3), () -> work(list::export))
                .setTooltip(Tooltip.create(Component.translatable("playerdex.editor.export_tip")));
    }

    private void playerForm(List<Consumer<Rect>> form) {
        var p = player();
        if (p == null) {
            form.add(r -> label("playerdex.editor.select_player", r));
            return;
        }
        form.add(r -> labels.add(new Label(Component.literal(displayName(p, dex)), insetLeft(r, 35))));
        form.add(r -> {
            if (p.uuid() != null) button("playerdex.editor.copy_uuid", insetLeft(r, 35), () -> {
                minecraft.keyboardHandler.setClipboard(p.uuid().toString());
                status = Component.translatable("playerdex.editor.copied");
            });
        });
        form.add(r -> label(seen(p) ? "playerdex.editor.seen_yes" : "playerdex.editor.seen_no", r));
        var actual = tier(p);
        form.add(r -> label("playerdex.editor.reason", r, actual.nameText(), p.tier() == null
                ? UiText.get("playerdex.editor.auto_reason", UiText.number(displayName(p, dex).length())) : UiText.get("playerdex.editor.pinned")));
        form.add(r -> {
            var label = Component.translatable("playerdex.editor.rarity", p.tier() == null ? UiText.get("playerdex.rarity.auto") : p.tier().nameText());
            button(label, r, () -> changePlayer(current -> {
                var options = Rarity.values();
                int wanted = current.tier() == null ? 0 : current.tier().ordinal() + 1;
                return new RarityList.Player(current.uuid(), current.name(), wanted == options.length ? null : options[wanted], current.note(), current.tags());
            }));
        });
        boolean editing = draftRef != null && draftRef.key().equals(p.ref().key());
        form.add(r -> field(r, "playerdex.ui.write_a_note", editing ? draft : p.note(), 200, value -> {
            if (draftRef != null && !draftRef.key().equals(p.ref().key())) saveDraft();
            draftRef = p.ref();
            draft = value;
            draftTicks = NOTE_DELAY;
        }));
        form.add(r -> label("playerdex.editor.tag_limit", r, UiText.number(p.tags().size()), UiText.number(RarityList.TAG_LIMIT)));
        var choices = new ArrayList<>(list.rules().tags().values());
        for (String key : p.tags()) if (!list.rules().tags().containsKey(key) && key.matches("[a-z0-9_-]{1,64}"))
            choices.add(new RarityList.TagDefinition(key, UiText.get("playerdex.editor.unknown_tag"), "neutral", "none"));
        for (int i = 0; i < choices.size(); i += 2) {
            int from = i;
            form.add(r -> {
                for (int col = 0; col < 2 && from + col < choices.size(); col++) {
                    var tag = choices.get(from + col);
                    Component label = Component.literal(tag.label());
                    boolean selected = p.tags().contains(tag.id());
                    var mark = selected ? UiIcon.CHECK : TagChip.icon(tag.icon());
                    var chip = addRenderableWidget(BookTheme.markedButton(label, mark, false,
                            ignored -> toggleTag(tag.id()), r.column(col, 2, 3)));
                    chip.setTooltip(Tooltip.create(selected ? Component.translatable("playerdex.ribbon.selected", label) : label));
                }
            });
        }
        form.add(r -> {
            button("playerdex.editor.remove_player", r.column(0, 2, 3), () -> confirm("playerdex.editor.remove_player",
                    Component.translatable("playerdex.editor.remove_player_confirm", displayName(p, dex)),
                    () -> { list.remove(p.ref()); return null; })).active = list.rules().players().containsKey(p.ref().key());
            button("playerdex.editor.open_dex", r.column(1, 2, 3), () -> book.focusEntry(p.uuid())).active = seen(p);
        });
    }

    private void saveDraft() {
        if (draftRef == null || draftTicks == 0) return;
        draftTicks = 0;
        var ref = draftRef;
        String value = draft;
        LocalFiles.submit(() -> {
            list.update(ref, current -> new RarityList.Player(current.uuid(), current.name(), current.tier(), value, current.tags()));
            return null;
        }).whenComplete((done, failure) -> minecraft.execute(() -> {
            if (ref == draftRef && value.equals(draft) && draftTicks == 0) { draftRef = null; draft = null; }
            if (failure != null) error(failure);
        }));
    }

    private void tagForm(List<Consumer<Rect>> form) {
        var current = tagId == null ? null : list.rules().tags().get(tagId);
        form.add(r -> label(current == null ? "playerdex.editor.new_tag" : "playerdex.editor.edit_tag", r));
        form.add(r -> field(r, "playerdex.editor.tag_name", tagName, 20, value -> tagName = value));
        form.add(r -> button(Component.translatable("playerdex.editor.tag_color", UiText.get("playerdex.editor.color." + color)), r, () -> {
            color = cycle(RarityList.COLORS, color);
            if (current == null) rebuildWidgets(); else saveTag(current);
        }));
        form.add(r -> button(Component.translatable("playerdex.editor.tag_icon", UiText.get("playerdex.editor.icon." + icon)), r, () -> {
            icon = cycle(RarityList.ICONS, icon);
            if (current == null) rebuildWidgets(); else saveTag(current);
        }));
        form.add(r -> button(current == null ? "playerdex.editor.create_tag" : "playerdex.editor.save_tag", r, () -> saveTag(current)));
        if (current == null) return;
        form.add(r -> {
            button("playerdex.editor.tag_up", r.column(0, 2, 3), () -> work(() -> { list.reorderTag(current.id(), -1); return null; }));
            button("playerdex.editor.tag_down", r.column(1, 2, 3), () -> work(() -> { list.reorderTag(current.id(), 1); return null; }));
        });
        form.add(r -> button("playerdex.editor.delete_tag", r, () -> {
            long n = list.rules().players().values().stream().filter(p -> p.tags().contains(current.id())).count();
            confirm("playerdex.editor.delete_tag", Component.translatable("playerdex.editor.delete_tag_confirm", current.label(), UiText.number(n)),
                    () -> { list.deleteTag(current.id()); return null; });
        }));
        form.add(r -> button("playerdex.editor.new_tag", r, () -> chooseTag(null)));
    }

    private void saveTag(RarityList.TagDefinition original) {
        if (tagName.isBlank()) { status = Component.translatable("playerdex.editor.tag_required"); return; }
        String label = tagName, tint = color, mark = icon;
        work(() -> {
            if (original == null) list.createTag(label, tint, mark);
            else list.setTag(new RarityList.TagDefinition(original.id(), label, tint, mark));
            return null;
        });
    }

    private static String cycle(List<String> values, String old) { return values.get((values.indexOf(old) + 1) % values.size()); }

    private void chooseTag(RarityList.TagDefinition tag) {
        tagId = tag == null ? null : tag.id();
        tagName = tag == null ? "" : tag.label();
        color = tag == null ? "neutral" : tag.color();
        icon = tag == null ? "none" : tag.icon();
        scroll = 0;
        rebuildWidgets();
    }

    private void toggleTag(String id) {
        var current = player();
        if (!current.tags().contains(id) && current.tags().size() >= RarityList.TAG_LIMIT) {
            status = Component.translatable("playerdex.editor.tag_limit", UiText.number(current.tags().size()), UiText.number(RarityList.TAG_LIMIT));
            return;
        }
        changePlayer(p -> {
            var next = new ArrayList<>(p.tags());
            if (!next.remove(id) && next.size() < RarityList.TAG_LIMIT) next.add(id);
            return new RarityList.Player(p.uuid(), p.name(), p.tier(), p.note(), next);
        });
    }

    private void changePlayer(UnaryOperator<RarityList.Player> update) {
        var p = player();
        if (p != null) work(() -> { list.update(p.ref(), update); return null; });
    }

    private void lookupName() {
        String name = lookupName.strip();
        var cached = list.cached(name);
        lookup.lookup(name, cached == null || knownSkin(cached.uuid()) == null).thenAccept(result -> minecraft.execute(() -> {
            if (minecraft.gui.screen() != this) return;
            resultStatus(result);
            if (result.profile() != null) {
                tourResult(result.profile());
                lookedUpSkin = result.portrait();
                rebuildWidgets();
            }
        }));
    }

    private void resolveNames() {
        if (lookup.busy()) { lookup.cancel(); return; }
        var ids = new ArrayList<UUID>();
        for (var p : list.rules().players().values()) if (p.uuid() != null && p.name() == null) {
            var entry = dex.get(p.uuid());
            if (entry == null || !RarityList.validName(entry.username())) ids.add(p.uuid());
            else dex.lockRarityName(p.uuid(), entry.username());
        }
        lookup.resolve(ids).thenAccept(result -> minecraft.execute(() -> {
            if (minecraft.gui.screen() == this) { resultStatus(result); rebuildWidgets(); }
        }));
    }

    private void resultStatus(EditorLookup.Result result) {
        status = Component.translatable("playerdex.editor.lookup." + result.state().name().toLowerCase(Locale.ROOT),
                UiText.number(result.waitSeconds()), UiText.number(result.count()));
    }

    private void error(Throwable failure) {
        var cause = failure.getCause() == null ? failure : failure.getCause();
        status = cause.getMessage() == null ? Component.translatable("playerdex.editor.failed")
                : Component.translatable("playerdex.editor.failed_detail", cause.getMessage());
    }

    private void confirm(String title, Component detail, Callable<?> action) {
        minecraft.setScreenAndShow(new ConfirmScreen(ok -> {
            minecraft.setScreenAndShow(this);
            if (ok) work(action);
        }, Component.translatable(title), detail));
    }

    private void work(Callable<?> action) {
        saveDraft();
        LocalFiles.submit(action).whenComplete((value, failure) -> minecraft.execute(() -> {
            if (minecraft.gui.screen() != this) return;
            if (failure == null) status = Component.translatable(Boolean.FALSE.equals(value) ? "playerdex.editor.undo_empty" : "playerdex.rarity.updated");
            else error(failure);
            if (tagId != null && !list.rules().tags().containsKey(tagId)) { tagId = null; tagName = ""; }
            rebuildWidgets();
        }));
    }

    private void pane(boolean showTags) {
        tags = showTags;
        page = scroll = 0;
        query = "";
        filters.clear();
        rebuildWidgets();
    }

    void refreshTourMode() { rebuildWidgets(); }
    void tourTags() { tags = true; }
    void tourResult(RarityList.Profile profile) {
        lookedUp = profile;
        selection = new RarityList.Ref(profile.uuid(), profile.name());
        scroll = 0;
    }

    private RarityList.Player player() {
        if (selection == null) return null;
        var record = list.rules().players().get(selection.key());
        if (record != null) return record;
        if (lookedUp != null && lookedUp.uuid().equals(selection.uuid()))
            return new RarityList.Player(lookedUp.uuid(), lookedUp.name(), null, "", List.of());
        var entry = selection.uuid() == null ? null : dex.get(selection.uuid());
        return entry == null ? null : new RarityList.Player(entry.uuid(), entry.username(), null, "", List.of());
    }

    static String displayName(RarityList.Player player, DexStore dex) {
        if (RarityList.validName(player.name())) return player.name();
        var entry = player.uuid() == null ? null : dex.get(player.uuid());
        return entry != null && RarityList.validName(entry.username()) ? entry.username() : UiText.get("playerdex.editor.unknown");
    }

    private boolean seen(RarityList.Player p) { return p.uuid() != null && dex.get(p.uuid()) != null; }
    private Rarity tier(RarityList.Player p) {
        if (p.tier() != null) return p.tier();
        if (!RarityList.validName(p.name()) && !seen(p)) return Rarity.COMMON;
        return list.rules().nameLength().get(IdentityRarity.band(displayName(p, dex).length()));
    }

    private PlayerSkin knownSkin(UUID id) {
        if (id == null) return null;
        var live = tracker.liveSkin(minecraft, id);
        if (live != null) return live;
        var entry = dex.get(id);
        var saved = entry == null ? null : skins.get(minecraft, entry);
        if (saved != null) return saved;
        return lookedUp != null && id.equals(lookedUp.uuid()) && lookedUpSkin != null ? skins.preview(minecraft, id, lookedUpSkin) : null;
    }

    private PlayerSkin skin(UUID id) {
        var known = knownSkin(id);
        return known == null ? DefaultPlayerSkin.get(id == null ? DexStore.ME : id) : known;
    }

    private void refreshRoster() {
        if (previous == null || next == null || clear == null) return;
        String q = query.strip().toLowerCase(Locale.ROOT);
        List<?> items = tags ? list.rules().tags().values().stream().filter(tag -> tag.label().toLowerCase(Locale.ROOT).contains(q)).toList()
                : list.rules().players().values().stream()
                        .filter(p -> displayName(p, dex).toLowerCase(Locale.ROOT).contains(q) || p.tags().stream()
                                .map(this::tagLabel).anyMatch(label -> label.toLowerCase(Locale.ROOT).contains(q)))
                        .filter(p -> filters.matches("rarity", name -> tier(p).name().equals(name)))
                        .filter(p -> filters.matches("tags", id -> p.tags().contains(id)))
                        .sorted(java.util.Comparator.comparing(p -> displayName(p, dex), String.CASE_INSENSITIVE_ORDER)).toList();
        int count = Math.max(1, Math.ceilDiv(items.size(), Math.max(1, roster.size())));
        page = Math.clamp(page, 0, count - 1);
        for (int i = 0; i < roster.size(); i++) {
            int at = page * roster.size() + i;
            roster.get(i).assign(at < items.size() ? items.get(at) : null);
        }
        previous.active = page > 0;
        next.active = page + 1 < count;
        clear.active = clear.visible = filters.count() > 0 && !tags && clear.getHeight() >= 12;
        clear.setMessage(Component.translatable("playerdex.ribbon.count", UiText.number(filters.count())));
    }

    private String tagLabel(String id) {
        var tag = list.rules().tags().get(id);
        return tag == null ? UiText.get("playerdex.editor.unknown_tag") : tag.label();
    }

    private void label(String key, Rect area, Object... args) { labels.add(new Label(Component.translatable(key, args), area)); }
    private Button button(String key, Rect r, Runnable action) { return button(Component.translatable(key), r, action); }
    private Button button(Component label, Rect r, Runnable action) {
        var b = addRenderableWidget(BookTheme.button(label, ignored -> action.run(), r.x(), r.y(), r.width(), r.height()));
        b.visible = r.height() >= 12 && r.width() >= 8;
        return b;
    }

    private void field(Rect r, String key, String value, int max, Consumer<String> change) {
        if (r.width() < 16 || r.height() < 12) return;
        var f = addRenderableWidget(new BookTheme.Field(font, r.x(), r.y(), r.width(), r.height(), Component.translatable(key), false));
        f.setMaxLength(max);
        f.setValue(value);
        f.setResponder(change);
    }

    static Rect row(Rect area, int y) {
        return y < area.y() || y >= area.bottom() ? new Rect(area.x(), area.y(), 0, 0) : area.line(y, 15);
    }

    private static Rect insetLeft(Rect r, int n) { return new Rect(r.x() + Math.min(n, r.width()), r.y(), r.width() - n, r.height()); }

    @Override public void tick() {
        if (draftTicks > 1) draftTicks--;
        else saveDraft();
        if (resolve != null) resolve.setMessage(Component.translatable(lookup.busy() ? "gui.cancel" : "playerdex.editor.resolve"));
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        if (layout == null) return;
        BookTheme.book(g, layout);
        var left = layout.left();
        var right = layout.right();
        TextFit.draw(g, font, title, left.line(left.y(), 12), false, BookTheme.INK, x, y);
        TextFit.draw(g, font, status, right.line(right.y(), 12), false, BookTheme.MUTED, x, y);
        var p = tags ? null : player();
        if (p != null && scroll == 0 && layout.body(true).height() >= 52 && right.width() >= 60) {
            int top = layout.body(true).y();
            PlayerDexArt.panel(g, BookTheme.PORTRAIT, right.x(), top, 32, 31);
            PlayerFaceExtractor.extractRenderState(g, skin(p.uuid()), right.x() + 5, top + 4, 22);
            BookTheme.sprite(g, BookTheme.gem(tier(p)), right.x() + 21, top + 21, 9, 9);
        }
        boolean modal = ribbons != null && ribbons.modal();
        for (var label : labels) TextFit.draw(g, font, label.text(), label.area(), false, BookTheme.INK, modal ? -1 : x, modal ? -1 : y);
        super.extractRenderState(g, modal ? -1 : x, modal ? -1 : y, delta);
        if (ribbons != null) ribbons.drawPanel(g, x, y, delta);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical != 0 && (ribbons == null || !ribbons.modal())) {
            if (layout.right().contains(x, y)) { scrollForm(vertical > 0 ? -1 : 1); return true; }
            if (layout.left().contains(x, y)) { page += vertical > 0 ? -1 : 1; refreshRoster(); return true; }
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    private void scrollForm(int step) {
        int desired = Math.clamp(scroll + step, 0, scrollLimit);
        if (desired != scroll) { scroll = desired; rebuildWidgets(); }
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (ribbons != null && ribbons.keyPressed(event)) return true;
        if (event.key() == InputConstants.KEY_PAGEUP || event.key() == InputConstants.KEY_PAGEDOWN) {
            scrollForm(event.key() == InputConstants.KEY_PAGEUP ? -3 : 3);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        return ribbons != null && ribbons.mouseClicked(event, twice) || super.mouseClicked(event, twice);
    }

    @Override public void removed() {
        saveDraft();
        if (lookup != null) { lookup.close(); lookup = null; }
        skins.close();
    }
    @Override public void onClose() { minecraft.setScreenAndShow(book); }
    @Override public boolean isPauseScreen() { return false; }

    private record Label(Component text, Rect area) {}

    private final class RosterRow extends Button {
        private Object item;
        RosterRow(Rect r) { super(r.x(), r.y(), r.width(), r.height(), Component.empty(), ignored -> {}, DEFAULT_NARRATION); }

        void assign(Object value) {
            item = value;
            visible = active = value != null;
            if (item instanceof RarityList.Player p) {
                String name = displayName(p, dex);
                setMessage(Component.literal(name));
                var tooltip = Component.literal(name);
                if (p.uuid() != null && !RarityList.validName(p.name()) && !seen(p)) {
                    tooltip.append(" ").append(Component.translatable("playerdex.editor.short_id", p.uuid().toString().substring(0, 8)));
                }
                if (!p.tags().isEmpty()) tooltip.append("\n").append(String.join(", ", p.tags().stream().map(EditorScreen.this::tagLabel).toList()));
                setTooltip(Tooltip.create(tooltip));
            } else if (item instanceof RarityList.TagDefinition tag) {
                setMessage(Component.literal(tag.label()));
                setTooltip(Tooltip.create(getMessage()));
            }
        }

        @Override public void onPress(InputWithModifiers input) {
            if (item instanceof RarityList.Player p) { selection = p.ref(); scroll = 0; rebuildWidgets(); }
            else if (item instanceof RarityList.TagDefinition tag) chooseTag(tag);
        }

        @Override protected void extractContents(GuiGraphicsExtractor g, int x, int y, float delta) {
            var area = new Rect(getX(), getY(), getWidth(), getHeight());
            PlayerDexArt.panel(g, isHoveredOrFocused() ? BookTheme.CARD_SELECTED : BookTheme.CARD, area.x(), area.y(), area.width(), area.height());
            if (item instanceof RarityList.Player p && area.width() >= 33) {
                PlayerFaceExtractor.extractRenderState(g, skin(p.uuid()), area.x() + 2, area.y() + 2, 11);
                BookTheme.sprite(g, BookTheme.gem(tier(p)), area.right() - 12, area.y() + 3, 8, 8);
                int end = area.right() - 14;
                if (!p.tags().isEmpty() && area.width() >= 52) {
                    var tag = list.rules().tags().get(p.tags().getFirst());
                    var label = Component.literal(tagLabel(p.tags().getFirst()));
                    var mark = tag == null ? null : TagChip.icon(tag.icon());
                    int fullWidth = TagChip.width(font, label, mark);
                    int available = Math.min(54, area.width() / 3);
                    int chip = Math.min(available, fullWidth);
                    if (fullWidth > available) {
                        mark = mark == null ? UiIcon.TAG : mark;
                        label = Component.empty();
                        chip = 13;
                    }
                    TagChip.draw(g, font, new Rect(end - chip, area.y() + 2, chip, area.height() - 4),
                            label, mark, TagChip.color(tag == null ? "neutral" : tag.color()), BookTheme.INK, -1, -1);
                    end -= chip + 3;
                }
                TextFit.draw(g, font, getMessage(), new Rect(area.x() + 16, area.y(), end - area.x() - 17, area.height()), false, BookTheme.INK, x, y);
            } else {
                if (item instanceof RarityList.TagDefinition tag) {
                    TagChip.draw(g, font, area.inset(2), getMessage(), TagChip.icon(tag.icon()), TagChip.color(tag.color()), BookTheme.INK, x, y);
                } else {
                    TextFit.draw(g, font, getMessage(), area.inset(2), true, BookTheme.INK, x, y);
                }
            }
        }
    }
}
