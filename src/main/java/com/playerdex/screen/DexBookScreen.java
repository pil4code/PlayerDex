package com.playerdex.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.playerdex.PlayerDexClient;
import com.playerdex.collection.EntryQuery;
import com.playerdex.collection.Rarity;
import com.playerdex.data.AchievementLog;
import com.playerdex.data.DexEntry;
import com.playerdex.data.DexStore;
import com.playerdex.data.PhotoStore;
import com.playerdex.tracking.EncounterTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.List;
import java.util.UUID;

public final class DexBookScreen extends Screen {
    private static final int INK = BookTheme.INK;
    private static final int MUTED_INK = BookTheme.MUTED;
    private static final int ROW_HEIGHT = 23;

    private final DexStore store;
    private final EncounterTracker tracker;
    private final PhotoStore photos;
    private final PhotoTextures textures;
    private final SkinTextures skinTextures;
    private boolean usingDefaultSkin;
    private String defaultSkinLabel;
    private final AchievementLog achievements;
    private final Screen parent;
    private final BookEffects effects;
    private final BookPortrait portrait = new BookPortrait();
    private boolean opened;
    private boolean fullStorage;
    private List<DexEntry> matches = List.of();
    private EntryRow[] rows;
    private Button previousPage;
    private Button nextPage;
    private Button gallery;
    private BookRibbons ribbons;
    private Button clearFilters;
    private Button setRarity;
    private FavoriteBookmark favorite;
    private EditBox note;
    private EditBox searchBox;
    private boolean updatingNote;
    private EntryQuery.Sort sort = EntryQuery.Sort.RECENT;
    private final com.playerdex.collection.FilterSet filter = new com.playerdex.collection.FilterSet();
    private String query = "";
    private UUID selected;
    private int page;
    private int left;
    private int top;
    private int bookWidth;
    private int bookHeight;
    private BookLayout layout;
    private Button deleteEntry;
    private Button share;
    private int skinRefresh;
    private PlayerSkin selectedSkin;
    private String[] statLines;
    private String entryName;
    private java.util.List<com.playerdex.collection.IdentityRarity.Tag> chips = java.util.List.of();
    private String rarityTitle;
    private boolean turnOnReturn;
    private CameraShortcut shortcut;
    private CameraShortcutLayout shortcutLayout;
    private String tourShortcut;
    private boolean tourHighContrast;
    private boolean tourShortcutHover;

    public DexBookScreen(DexStore store, EncounterTracker tracker, PhotoStore photos, AchievementLog achievements) {
        this(store, tracker, photos, achievements, null);
    }

    public DexBookScreen(DexStore store, EncounterTracker tracker, PhotoStore photos, AchievementLog achievements, Screen parent) {
        super(Component.translatable("playerdex.ui.playerdex"));
        this.store = store;
        this.tracker = tracker;
        this.photos = photos;
        this.textures = new PhotoTextures(photos);
        this.skinTextures = new SkinTextures(store, tracker.skinDisk());
        this.achievements = achievements;
        this.parent = parent;
        effects = new BookEffects(store);
    }

    /** A resize rebuilds every widget. Put the player back where they were typing. */
    @Override protected void rebuildWidgets() {
        boolean inNote = note != null && getFocused() == note;
        boolean inSearch = searchBox != null && getFocused() == searchBox;
        int cursor = inNote ? note.getCursorPosition() : inSearch ? searchBox.getCursorPosition() : 0;
        super.rebuildWidgets();
        var field = inNote ? note : inSearch ? searchBox : null;
        if (field == null) return;
        setFocused(field);
        field.setCursorPosition(cursor);
        field.setHighlightPos(cursor);
    }

    @Override
    protected void init() {
        int oldRows = rows == null ? 0 : rows.length;
        defaultSkinLabel = com.playerdex.UiText.get("playerdex.skin.default_short");
        java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            try { return photos.storageFull(photos.usage()[1]); }
            catch (java.io.IOException failure) { return false; }
        }).thenAccept(full -> minecraft.execute(() -> fullStorage = full));

        layout = BookLayout.fit(width, height);
        var cover = layout.cover();
        bookWidth = cover.width();
        bookHeight = cover.height();
        left = cover.x();
        top = cover.y();
        var list = layout.left();
        var detail = layout.right();
        int pageWidth = list.width();
        int x = list.x();
        int footerY = list.bottom() - 14;
        int detailsX = detail.x();
        int detailsWidth = detail.width();
        int half = (pageWidth - 4) * 55 / 100;
        int searchY = layout.body(false).y();
        int sortY = searchY + 18;
        int rowsY = sortY + 18;
        int rowHeight = Math.clamp(footerY - rowsY, 12, ROW_HEIGHT);

        BookTheme.tabs(this::addRenderableWidget, left, top, bookWidth, BookTheme.Tab.DEX, store.editorMode(), this::openTab);

        EditBox search = addRenderableWidget(new BookTheme.Field(font, x, searchY, pageWidth, 16,
                Component.translatable("playerdex.ui.search_names_and_notes"), false));
        searchBox = search;
        search.setMaxLength(32);
        search.setValue(query);

        addRenderableWidget(BookTheme.button(Component.literal(sort.label()), button -> {
            var options = EntryQuery.Sort.values();
            sort = options[(sort.ordinal() + 1) % options.length];
            button.setMessage(Component.literal(sort.label()));
            page = 0;
            applySearch();
        }, x, sortY, half, 15))
                .setTooltip(Tooltip.create(Component.translatable("playerdex.ui.change_sort_order")));
        clearFilters = addRenderableWidget(BookTheme.button(Component.empty(), button -> ribbons.clear(),
                x + half + 4, sortY, pageWidth - half - 4, 15));
        clearFilters.setTooltip(Tooltip.create(Component.translatable("playerdex.ribbon.clear")));
        rows = new EntryRow[Math.max(1, (footerY - rowsY - 2) / rowHeight)];
        for (int i = 0; i < rows.length; i++) {
            rows[i] = addRenderableWidget(new EntryRow(x, Math.min(footerY - rowHeight, rowsY) + i * rowHeight, pageWidth, rowHeight - 1));
        }

        previousPage = addRenderableWidget(BookTheme.iconButton(UiIcon.LEFT, () -> changePage(-1),
                new BookLayout.Rect(x, footerY, 20, 14)));
        previousPage.setTooltip(Tooltip.create(Component.translatable("playerdex.ui.previous_page")));
        nextPage = addRenderableWidget(BookTheme.iconButton(UiIcon.RIGHT, () -> changePage(1),
                new BookLayout.Rect(x + pageWidth - 20, footerY, 20, 14)));
        nextPage.setTooltip(Tooltip.create(Component.translatable("playerdex.ui.next_page")));
        favorite = addRenderableWidget(new FavoriteBookmark(detail.right() - 17, detail.y()));
        favorite.setTooltip(Tooltip.create(Component.translatable("playerdex.ui.toggle_favorite")));
        note = addRenderableWidget(new BookTheme.Field(font, detailsX, footerY - 18, detailsWidth, 15,
                Component.translatable("playerdex.ui.write_a_note"), true));
        note.setMaxLength(store.collectionSettings().noteMaxLength());
        note.setResponder(this::updateNote);
        var footerLine = detail.line(footerY, 14);
        // The gallery button carries an icon, so it gets the room the shorter labels leave.
        int wide = Math.max(footerLine.column(0, 3, 2).width(), Math.min(footerLine.width() * 2 / 5,
                font.width(Component.translatable("playerdex.gallery.player_button")) + 20));
        var others = new BookLayout.Rect(footerLine.x() + wide + 2, footerY, footerLine.width() - wide - 2, 14);
        var footer = new BookLayout.Rect[]{new BookLayout.Rect(footerLine.x(), footerY, wide, 14), others.column(0, 2, 2), others.column(1, 2, 2)};
        gallery = addRenderableWidget(BookTheme.button(Component.translatable("playerdex.gallery.player_button"), button -> {
            if (selected != null) {
                minecraft.setScreenAndShow(new PhotoGalleryScreen(this, store, photos, selected));
            }
        }, footer[0].x(), footerY, footer[0].width(), 14, BookTheme.GALLERY));
        share = addRenderableWidget(BookTheme.button(Component.translatable("playerdex.card.button"), button -> shareCard(),
                footer[1].x(), footerY, footer[1].width(), 14));
        share.setTooltip(Tooltip.create(Component.translatable("playerdex.card.button_tip")));
        var delete = Component.translatable("playerdex.data.entry");
        deleteEntry = addRenderableWidget(BookTheme.button(font.width(delete) + 5 <= footer[2].width() ? delete
                : Component.translatable("playerdex.ui.delete"), button -> {
            if (selected != null) DataScreen.confirm(minecraft, this, store, photos, selected, true);
        }, footer[2].x(), footerY, footer[2].width(), 14));
        deleteEntry.setTooltip(Tooltip.create(delete));
        setRarity = store.editorMode() ? addRenderableWidget(BookTheme.button(Component.translatable("playerdex.rarity.set"),
                button -> openEditor(selected), detailsX + detailsWidth / 2, footerY - 36, detailsWidth / 2, 14)) : null;
        var prefs = store.cameraSettings().preferences();
        String choice = tourShortcut == null ? prefs.get(com.playerdex.data.CameraPreferences.Option.SHORTCUT) : tourShortcut;
        shortcutLayout = CameraShortcutLayout.fit(layout, width, height, choice, prefs.uiScale());
        shortcut = null;
        if (shortcutLayout.placement() != CameraShortcutLayout.Placement.OFF) {
            shortcut = addRenderableWidget(new CameraShortcut(shortcutLayout, store, tourShortcutHover));
            shortcut.active = minecraft.player != null && !minecraft.player.isSpectator();
        }

        ribbons = new BookRibbons(filter, this::addRenderableWidget, () -> {
            page = 0;
            applySearch();
        }, store.collectionSettings().uiEffects(), highContrast(), layout, List.of(
                new BookRibbons.Spec("favorite", UiIcon.HEART, null), new BookRibbons.Spec("photo", UiIcon.CAMERA, null),
                new BookRibbons.Spec("note", UiIcon.PENCIL, null), new BookRibbons.Spec("rarity", UiIcon.DIAMOND, this::rarityChoices),
                new BookRibbons.Spec("tags", UiIcon.TAG_GRID, this::tagChoices), new BookRibbons.Spec("length", UiIcon.LETTERS, this::lengthChoices),
                new BookRibbons.Spec("recent", UiIcon.CLOCK, BookRibbons::recentChoices)));

        search.setResponder(value -> {
            query = value;
            page = 0;
            applySearch();
        });
        if (revealEntry == null && oldRows != 0 && oldRows != rows.length) revealEntry = selected;
        refreshEntries(true);
        if (turnOnReturn) {
            effects.turn(minecraft, -1);
            turnOnReturn = false;
        }
    }

    private List<BookRibbons.Choice> rarityChoices() {
        return java.util.Arrays.stream(Rarity.values())
                .map(tier -> new BookRibbons.Choice(tier.name(), Component.literal(tier.nameText()), null, BookTheme.gem(tier))).toList();
    }

    private List<BookRibbons.Choice> lengthChoices() {
        return List.of("1-2", "3", "4", "5+").stream().map(band -> new BookRibbons.Choice(band,
                Component.translatable("playerdex.ribbon.length_choice", band))).toList();
    }

    private List<BookRibbons.Choice> tagChoices() {
        var tags = new java.util.TreeMap<String, Integer>();
        var labels = new java.util.HashMap<String, String>();
        for (var entry : store.entries()) for (var tag : store.rarityDetails(entry).tags()) {
            tags.merge(tag.id(), 1, Integer::sum);
            labels.put(tag.id(), tag.label());
        }
        return tags.entrySet().stream().map(item -> {
            var definition = store.rarityList().rules().tags().get(item.getKey());
            var label = Component.translatable("playerdex.ribbon.tag_count", labels.get(item.getKey()),
                    com.playerdex.UiText.number(item.getValue()));
            return new BookRibbons.Choice(item.getKey(), label, definition == null ? null : TagChip.icon(definition.icon()));
        }).toList();
    }

    private void openEditor(UUID id) {
        if (store.editorMode()) minecraft.setScreenAndShow(new EditorScreen(this, store, tracker, id));
    }

    void focusEntry(UUID id) {
        query = "";
        filter.clear();
        selected = id;
        revealEntry = id;
        minecraft.setScreenAndShow(this);
    }

    private UUID revealEntry;

    private void applySearch() { refreshEntries(false); }

    /** Background changes keep the open entry, because the player may be reading it or typing a note. */
    private void refreshEntries(boolean keepSelection) {
        matches = EntryQuery.find(store, query, filter, sort);
        if (revealEntry != null) {
            for (int i = 0; i < matches.size(); i++) if (matches.get(i).uuid().equals(revealEntry)) { page = i / rows.length; break; }
            revealEntry = null;
        }
        clearFilters.setMessage(Component.translatable("playerdex.ribbon.count", com.playerdex.UiText.number(filter.count())));
        clearFilters.active = clearFilters.visible = filter.count() != 0;
        page = Math.min(page, pageCount() - 1);
        updateRows(keepSelection);
    }

    private void changePage(int direction) {
        page += direction;
        selected = null;
        updateRows(false);
        effects.turn(minecraft, direction);
    }

    private void updateRows(boolean keepSelection) {
        int first = page * rows.length;
        int end = Math.min(first + rows.length, matches.size());
        boolean kept = keepSelection && selected != null && store.get(selected) != null;
        if (!kept && matches.subList(first, end).stream().noneMatch(entry -> entry.uuid().equals(selected))) {
            selected = first < end ? matches.get(first).uuid() : null;
        }
        for (int offset = 0; offset < rows.length; offset++) {
            int index = first + offset;
            rows[offset].setEntry(index < end ? matches.get(index) : null);
        }
        previousPage.visible = nextPage.visible = pageCount() > 1;
        previousPage.active = page > 0;
        nextPage.active = page + 1 < pageCount();
        updateSelection();
    }

    private void updateSelection() {
        DexEntry entry = selected == null ? null : store.get(selected);
        gallery.visible = gallery.active = entry != null;
        deleteEntry.visible = deleteEntry.active = entry != null;
        share.visible = share.active = entry != null;
        if (setRarity != null) {
            setRarity.visible = setRarity.active = entry != null;
            var pin = entry == null ? null : store.rarityList().rules().pin(entry.uuid());
            setRarity.setTooltip(Tooltip.create(pin == null || pin.tier() == null ? Component.translatable("playerdex.rarity.auto")
                    : Component.literal(pin.tier().nameText())));
        }
        favorite.visible = entry != null;
        favorite.active = favorite.visible;
        favorite.setMessage(Component.literal(entry != null && entry.favorite() ? com.playerdex.UiText.get("playerdex.ui.remove_favorite") : com.playerdex.UiText.get("playerdex.ui.add_favorite")));
        if (entry != null) {
            var result = store.rarityDetails(entry);
            rarityTitle = result.tier().nameText();
            chips = result.tags();
            refreshSelectedSkin(entry);
            entryName = entry.username();
            refreshStatLines(entry);
        }
        note.setVisible(entry != null);
        note.setTooltip(entry == null || entry.note().isBlank() ? null : Tooltip.create(Component.literal(entry.note())));
        updatingNote = true;
        try {
            // Setting the same text again would move the cursor to the end.
            String text = entry == null ? "" : entry.note();
            if (!note.getValue().equals(text)) note.setValue(text);
        } finally {
            updatingNote = false;
        }
    }

    /** Newest first, because that is the name someone is most likely to remember. */
    private static String formerNames(DexEntry entry) {
        return com.playerdex.UiText.get("playerdex.ui.former_names", String.join(", ", entry.formerNames().reversed()));
    }

    private void refreshStatLines(DexEntry entry) {
        long now = System.currentTimeMillis();
        statLines = new String[]{
                com.playerdex.UiText.get("playerdex.ui.first") + TimeText.relative(entry.firstSeen(), now).getString(),
                com.playerdex.UiText.get("playerdex.ui.last") + TimeText.relative(entry.lastSeen(), now).getString(),
                com.playerdex.UiText.get("playerdex.ui.seen") + com.playerdex.UiText.number(entry.timesSeen())
        };
    }

    private void shareCard() {
        var entry = selected == null ? null : store.get(selected);
        if (entry != null) minecraft.setScreenAndShow(shareCard(entry));
    }

    Screen shareCard(DexEntry entry) {
        var result = store.rarityDetails(entry);
        var tags = result.tags().stream().map(tag -> new com.playerdex.data.ShareCard.Chip(tag.label(), TagChip.color(tag.color()))).toList();
        var content = new com.playerdex.data.ShareCard.Content(entry.username(), null, result.tier().nameText(), result.tier().color(), tags, List.of(
                stat("met", TimeText.date(entry.firstSeen())), stat("seen", TimeText.date(entry.lastSeen())),
                stat("encounters", com.playerdex.UiText.number(entry.timesSeen())),
                stat("photos", com.playerdex.UiText.number(entry.photos().size()))),
                ProfileScreen.frameColor("leather"), ProfileScreen.backgroundColor("paper"));
        return new ShareCardScreen(this, content, skin(entry), entry.portrait() == null ? null : photos.path(entry.uuid(), entry.portrait()));
    }

    static com.playerdex.data.ShareCard.Stat stat(String key, String value) {
        return new com.playerdex.data.ShareCard.Stat(com.playerdex.UiText.get("playerdex.card.stat." + key), value);
    }

    private void updateNote(String value) {
        DexEntry entry = selected == null ? null : store.get(selected);
        if (!updatingNote && entry != null && !entry.note().equals(value)) {
            store.update(selected, current -> current.withNote(value));
            note.setTooltip(value.isBlank() ? null : Tooltip.create(Component.literal(value)));
        }
    }

    private void toggleFavorite() {
        DexEntry entry = selected == null ? null : store.get(selected);
        if (entry != null) {
            store.update(selected, current -> current.withFavorite(!entry.favorite()));
            BookEffects.play(minecraft, store, SoundEvents.AMETHYST_BLOCK_CHIME, entry.favorite() ? 0.85f : 1.3f);
            if (filter.active("favorite")) {
                applySearch();
            } else {
                for (EntryRow row : rows) {
                    if (row.entry != null && row.entry.uuid().equals(selected)) {
                        row.setEntry(store.get(selected));
                    }
                }
                updateSelection();
            }
        }
    }

    void prepareTourShortcut(String choice, boolean hover) {
        tourShortcut = choice;
        tourShortcutHover = hover;
    }

    boolean tourShortcutMatches(String choice) {
        return switch (choice) {
            case "pocket" -> shortcutLayout.pocket();
            case "mini" -> shortcutLayout.placement() == CameraShortcutLayout.Placement.MINI;
            default -> shortcutLayout.placement() != CameraShortcutLayout.Placement.OFF;
        };
    }

    void prepareTour(UUID entry, String search) {
        selected = entry;
        revealEntry = entry;
        query = search;
    }

    void showTourRibbon(String key) { ribbons.showForTour(key); }
    void prepareTourContrast() { tourHighContrast = true; }

    void showTourRibbons() {
        filter.toggle("favorite", com.playerdex.collection.FilterSet.TOGGLE);
        filter.toggle("rarity", Rarity.RARE.name());
        ribbons.refresh();
        ribbons.showForTour("rarity");
    }

    void openTab(BookTheme.Tab tab) {
        turnOnReturn = tab != BookTheme.Tab.DEX;
        switch (tab) {
            case PROFILE -> minecraft.setScreenAndShow(new ProfileScreen(this, store, tracker, photos, achievements));
            case AWARDS -> minecraft.setScreenAndShow(new AchievementScreen(this, store, achievements));
            case GALLERY -> minecraft.setScreenAndShow(new GlobalGalleryScreen(this, store, photos));
            case SETTINGS -> minecraft.setScreenAndShow(PlayerDexClient.settings(this, store));
            case EDITOR -> openEditor(null);
            case DEX -> minecraft.setScreenAndShow(this);
        }
    }

    public Screen photoGallery(UUID owner, String filename) {
        return new PhotoGalleryScreen(this, store, photos, owner, filename);
    }

    @Override
    public void tick() {
        if (shortcut != null) shortcut.tick();
        if (store.collectionRevision() != seenRevision) { seenRevision = store.collectionRevision(); refreshEntries(true); }
        if (++skinRefresh >= 20) {
            skinRefresh = 0;
            for (EntryRow row : rows) {
                if (row.entry != null) {
                    row.skin = skin(row.entry);
                }
            }
            var entry = selected == null ? null : store.get(selected);
            if (entry != null) {
                refreshSelectedSkin(entry);
                refreshStatLines(entry);
            }
        }
    }

    private PlayerSkin skin(DexEntry entry) {
        PlayerSkin skin = tracker.liveSkin(minecraft, entry.uuid());
        if (skin == null) skin = skinTextures.get(minecraft, entry);
        return skin == null ? net.minecraft.client.resources.DefaultPlayerSkin.get(entry.uuid()) : skin;
    }

    private void refreshSelectedSkin(DexEntry entry) {
        selectedSkin = skin(entry);
        usingDefaultSkin = selectedSkin.equals(net.minecraft.client.resources.DefaultPlayerSkin.get(entry.uuid()));
    }

    private long seenRevision = -1;

    private int pageCount() {
        return Math.max(1, (matches.size() + rows.length - 1) / rows.length);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        var tour = PlayerDexClient.tour();
        if (tour != null) { mouseX = tour.pointerX(mouseX); mouseY = tour.pointerY(mouseY); }
        var list = layout.left();
        BookTheme.book(graphics, layout);
        TextFit.draw(graphics, font, notice(),
                list.line(list.y(), 12), false, notice() == title ? INK : 0xFF962D18, mouseX, mouseY);
        int footer = list.bottom() - 14;
        var skinProgress = PlayerDexClient.skinFetch().progress();
        boolean skinIndicator = skinProgress.running() && list.width() >= 78;
        var pager = new BookLayout.Rect(list.x() + 22, footer, list.width() - 44 - (skinIndicator ? 13 : 0), 14);
        if (skinIndicator) {
            var indicator = new BookLayout.Rect(pager.right(), footer, 13, 14);
            UiIcon.RESET.centered(graphics, indicator, MUTED_INK);
            if (!ribbons.modal() && indicator.contains(mouseX, mouseY))
                graphics.setTooltipForNextFrame(SkinStatus.label(skinProgress), mouseX, mouseY);
        }
        if (pageCount() > 1) TextFit.draw(graphics, font, Component.translatable("playerdex.ui.page_count",
                com.playerdex.UiText.number(page + 1), com.playerdex.UiText.number(pageCount())),
                pager, true, MUTED_INK, mouseX, mouseY);
        if (matches.isEmpty() && query.isBlank() && filter.count() == 0) blankRows(graphics);
        var detail = layout.right();
        graphics.enableScissor(detail.x(), detail.y(), detail.right(), detail.bottom());
        extractDetails(graphics, detail.x(), detail.width(), mouseX, mouseY);
        graphics.disableScissor();
        super.extractRenderState(graphics, ribbons.modal() ? -1 : mouseX, ribbons.modal() ? -1 : mouseY, partialTick);
        effects.draw(graphics, layout);
        ribbons.drawPanel(graphics, mouseX, mouseY, partialTick);
    }

    private void blankRows(GuiGraphicsExtractor graphics) {
        // Faint blank rows where the first players will be listed.
        for (int i = 0; i < Math.min(4, rows.length); i++) {
            int alpha = (0x30 - i * 0x0A) << 24, ry = rows[i].getY(), rh = rows[i].getHeight();
            graphics.fill(rows[i].getX(), ry, rows[i].getRight(), ry + rh - 1, alpha | 0x835632);
            graphics.fill(rows[i].getX() + 4, ry + 3, rows[i].getX() + 1 + rh - 3, ry + rh - 4, alpha | 0x835632);
            graphics.fill(rows[i].getX() + rh + 4, ry + rh / 2 - 2, rows[i].getX() + rh + 54 - i * 7, ry + rh / 2 + 1, alpha | 0x835632);
        }
    }

    private Component notice() {
        if (store.loadStatus() == DexStore.LoadStatus.NEWER) return Component.translatable("playerdex.load.read_only");
        return fullStorage ? Component.translatable("playerdex.storage.book_full") : title;
    }

    private void extractDetails(GuiGraphicsExtractor graphics, int x, int pageWidth, int mouseX, int mouseY) {
        DexEntry entry = selected == null ? null : store.get(selected);
        var area = layout.right();
        if (entry == null) {
            boolean emptyBook = query.isBlank() && filter.count() == 0;
            String paused = emptyBook ? EncounterTracker.pauseReason(minecraft, store) : null;
            var label = Component.translatable(paused != null ? paused : emptyBook ? "playerdex.dex.empty"
                    : filter.count() == 0 ? "playerdex.dex.no_search_matches" : "playerdex.ribbon.no_matches");
            var bounds = layout.body(true);
            for (var line : font.split(label, Math.max(1, bounds.width() - 8))) {
                int y = bounds.y() + 8;
                if (y + 9 > bounds.bottom()) break;
                graphics.text(font, line, bounds.x() + 4, y, MUTED_INK, false);
                bounds = bounds.after(11);
            }
            return;
        }
        var nameLine = new BookLayout.Rect(x, area.y(), pageWidth - 19, 13);
        TextFit.draw(graphics, font, entryName, nameLine, false, INK, mouseX, mouseY);
        int visualY = layout.body(true).y() + 3;
        int visualH = Math.min(78, (setRarity == null ? note.getY() : setRarity.getY()) - visualY - 42);
        if (visualH < 18 || pageWidth < 34) return;
        int modelWidth = Math.min((pageWidth - 11) / 2, visualH * 3 / 4);

        Rarity rarity = store.rarity(entry);
        PlayerDexArt.panel(graphics, BookTheme.PORTRAIT, x, visualY, modelWidth, visualH);
        portrait.draw(graphics, selectedSkin, x + 1, visualY + 1, modelWidth - 2, visualH - 2,
                mouseX, mouseY, store.collectionSettings().uiEffects());
        int photoW = Math.min(pageWidth - modelWidth - 17, (visualH - 4) * 4 / 5);
        int photoH = photoW * 5 / 4;
        int photoX = x + modelWidth + (pageWidth - modelWidth - photoW) / 2;
        int photoY = visualY + (visualH - photoH) / 2;
        int tapeY = photoY - 4;
        var pose = graphics.pose();
        pose.pushMatrix().rotateAbout(0.09f, photoX + photoW / 2f, photoY + photoH / 2f);
        if (entry.photos().isEmpty()) {
            BookTheme.sprite(graphics, PlayerDexArt.POLAROID, photoX, photoY, photoW, photoH);
            BookTheme.sprite(graphics, BookTheme.GALLERY, photoX + (photoW - 12) / 2, photoY + (photoH - 12) / 2, 12, 12);
        } else if (textures.draw(graphics, entry.uuid(), entry.portrait(), photoX, photoY, photoW, photoH)) {
            tapeY += (photoH - textures.fittedHeight(entry.uuid(), entry.portrait(), photoW, photoH)) / 2;
        } else {
            BookTheme.sprite(graphics, PlayerDexArt.POLAROID, photoX, photoY, photoW, photoH);
        }
        BookTheme.sprite(graphics, BookTheme.TAPE, photoX + (photoW - 22) / 2, tapeY, 22, 8);
        if (entry.photos().isEmpty() && photoH > 40) TextFit.draw(graphics, font, Component.translatable("playerdex.ui.no_photo_yet"),
                new BookLayout.Rect(photoX + 2, photoY + photoH - 11, photoW - 4, 10), true, MUTED_INK, mouseX, mouseY);
        pose.popMatrix();
        if (usingDefaultSkin && visualH > 30) {
            graphics.fill(x + 1, visualY + visualH - 11, x + modelWidth - 1, visualY + visualH - 1, 0xD9FAF2DD);
            var caption = new BookLayout.Rect(x + 2, visualY + visualH - 11, modelWidth - 4, 10);
            TextFit.draw(graphics, font, defaultSkinLabel, caption, true, INK, mouseX, mouseY);
            if (caption.contains(mouseX, mouseY))
                graphics.setTooltipForNextFrame(Component.translatable("playerdex.skin.default"), mouseX, mouseY);
        }
        int stampY = visualY + visualH + 3;
        drawRarityBadge(graphics, rarity, x, stampY);
        TextFit.draw(graphics, font, rarityTitle, new BookLayout.Rect(x + 14, stampY, pageWidth - 14, 11),
                false, store.rarityColor(rarity), mouseX, mouseY);
        int chipsY = stampY + 13;
        int chipX = x;
        int chipRows = chips.isEmpty() ? 0 : 1;
        for (var chip : chips) {
            var label = Component.literal(chip.label());
            var mark = TagChip.icon(chip.icon());
            int w = Math.min(pageWidth, TagChip.width(font, label, mark));
            if (chipX + w > x + pageWidth) {
                if (chipRows == 2) break;
                chipRows++;
                chipX = x;
                chipsY += 12;
            }
            if (chipsY + 11 >= (setRarity == null ? note.getY() : setRarity.getY()) - 3) break;
            boolean contrast = highContrast();
            TagChip.draw(graphics, font, new BookLayout.Rect(chipX, chipsY, w, 11), label, mark,
                    contrast ? 0xFF282323 : TagChip.color(chip.color()), contrast ? 0xFFFFFFFF : INK, mouseX, mouseY);
            chipX += w + 3;
        }
        for (int stat = 0; stat < statLines.length; stat++) {
            int y = stampY + 13 + chipRows * 12 + stat * 10;
            if (y + 8 >= (setRarity == null ? note.getY() : setRarity.getY()) - 3) {
                break;
            }
            BookTheme.sprite(graphics, stat == 2 ? BookTheme.EYE : BookTheme.CLOCK, x, y, 9, 9);
            var line = new BookLayout.Rect(x + 13, y, pageWidth - 13, 10);
            TextFit.draw(graphics, font, statLines[stat], line, false, MUTED_INK, mouseX, mouseY);
            if (stat < 2) TimeText.tooltip(graphics, font, line, mouseX, mouseY, stat == 0 ? entry.firstSeen() : entry.lastSeen());
        }
        if (!entry.formerNames().isEmpty()) {
            int y = stampY + 13 + chipRows * 12 + statLines.length * 10;
            if (y + 8 < (setRarity == null ? note.getY() : setRarity.getY()) - 3) {
                UiIcon.PENCIL.draw(graphics, x, y, 8, MUTED_INK);
                TextFit.draw(graphics, font, formerNames(entry), new BookLayout.Rect(x + 13, y, pageWidth - 13, 10),
                        false, MUTED_INK, mouseX, mouseY);
            }
            // Small pages have no room for the line, so the name itself also answers.
            if (nameLine.contains(mouseX, mouseY)) graphics.setTooltipForNextFrame(font, font.split(
                    Component.literal(entryName + "\n" + formerNames(entry)), Math.min(180, width / 2)), mouseX, mouseY);
        }
    }

    private boolean highContrast() {
        return tourHighContrast || store.cameraSettings().preferences().enabled(com.playerdex.data.CameraPreferences.Option.HIGH_CONTRAST);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!ribbons.modal() && vertical != 0 && layout.body(false).contains(x, y)) {
            if (vertical < 0 && nextPage.active) changePage(1);
            if (vertical > 0 && previousPage.active) changePage(-1);
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        return ribbons.mouseClicked(event, doubleClick) || super.mouseClicked(event, doubleClick);
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if (shortcut != null && shortcut.pickingUp() && event.key() == InputConstants.KEY_ESCAPE) {
            shortcut.skip();
            return true;
        }
        return ribbons.keyPressed(event) || PlayerDexClient.closeBook(this, event) || super.keyPressed(event);
    }

    private void drawRarityBadge(GuiGraphicsExtractor graphics, Rarity rarity, int x, int y) {
        if (highContrast()) {
            graphics.fill(x, y, x + 11, y + 11, 0xFFFFF9E9);
            // Same gem shapes as everywhere else, only darkened.
            graphics.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, BookTheme.gem(rarity),
                    x, y, 0f, 0f, 11, 11, 11, 11, 0xFF3A3230);
        } else {
            BookTheme.sprite(graphics, BookTheme.gem(rarity), x, y, 11, 11);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void added() {
        if (!opened) {
            opened = true;
            BookEffects.play(net.minecraft.client.Minecraft.getInstance(), store, SoundEvents.BOOK_PAGE_TURN, 0.94f);
        }
    }

    @Override
    public void onClose() {
        BookEffects.play(minecraft, store, SoundEvents.BOOK_PAGE_TURN, 0.77f);
        if (parent == null) {
            super.onClose();
        } else {
            minecraft.setScreenAndShow(parent);
        }
    }

    @Override
    public void removed() {
        textures.close();
        skinTextures.close();
        super.removed();
    }

    private final class EntryRow extends AbstractButton {
        private DexEntry entry;
        private PlayerSkin skin;
        private Rarity rarity;
        private String label;
        private boolean tagged;

        EntryRow(int x, int y, int width, int height) {
            super(x, y, width, height, Component.empty());
        }

        void setEntry(DexEntry entry) {
            this.entry = entry;
            visible = entry != null;
            active = visible;
            setMessage(visible ? Component.literal(entry.username()) : Component.empty());
            if (entry != null) {
                skin = skin(entry);
                rarity = store.rarity(entry);
                label = entry.username();
                var result = store.rarityDetails(entry);
                tagged = !result.tags().isEmpty();
                String tags = result.tags().stream().map(com.playerdex.collection.IdentityRarity.Tag::label)
                        .collect(java.util.stream.Collectors.joining(", "));
                var tip = tagged ? Component.translatable("playerdex.ribbon.tag_tooltip", result.reason(), tags)
                        : Component.literal(result.reason());
                setTooltip(Tooltip.create(entry.formerNames().isEmpty() ? tip : tip.append("\n").append(formerNames(entry))));
            }
        }

        @Override
        public void onPress(InputWithModifiers input) {
            if (!entry.uuid().equals(selected)) {
                BookEffects.play(minecraft, store, SoundEvents.ITEM_FRAME_ADD_ITEM, 1.32f);
                effects.selectionChanged();
            }
            selected = entry.uuid();
            updateSelection();
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            int x = getX();
            int y = getY();
            boolean chosen = entry.uuid().equals(selected);
            PlayerDexArt.panel(graphics, chosen ? BookTheme.CARD_SELECTED : isHoveredOrFocused() ? BookTheme.HOVER
                    : BookTheme.CARD, x, y, getWidth(), getHeight());
            PlayerFaceExtractor.extractRenderState(graphics, skin, x + 4, y + 3, 15);
            int end = x + getWidth();
            TextFit.draw(graphics, font, label, new BookLayout.Rect(x + 23, y, getWidth() - 59, getHeight()),
                    false, INK, mouseX, mouseY);
            drawRarityBadge(graphics, rarity, end - 15, y + 5);
            if (tagged) UiIcon.TAG.draw(graphics, end - 25, y + 7, 8, MUTED_INK);
            if (entry.favorite()) {
                BookTheme.sprite(graphics, BookTheme.FAVORITE, end - 35, y + 6, 7, 10);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    private final class FavoriteBookmark extends AbstractButton {
        FavoriteBookmark(int x, int y) {
            super(x, y, 17, 17, Component.translatable("playerdex.ui.favorite"));
        }

        @Override
        public void onPress(InputWithModifiers input) {
            toggleFavorite();
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            var entry = store.get(selected);
            if (isHoveredOrFocused()) {
                PlayerDexArt.panel(graphics, BookTheme.HOVER, getX(), getY(), getWidth(), getHeight());
            }
            BookTheme.sprite(graphics, entry != null && entry.favorite() ? BookTheme.FAVORITE : BookTheme.BOOKMARK,
                    getX() + 3, getY() + 1, 11, 14);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
