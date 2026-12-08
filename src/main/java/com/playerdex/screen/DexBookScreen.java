package com.playerdex.screen;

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

    @Override
    protected void init() {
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
                Component.translatable("playerdex.ui.search_usernames"), false));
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

        previousPage = addRenderableWidget(BookTheme.button(Component.literal("‹"), button -> changePage(-1),
                x, footerY, 20, 14));
        previousPage.setTooltip(Tooltip.create(Component.translatable("playerdex.ui.previous_page")));
        nextPage = addRenderableWidget(BookTheme.button(Component.literal("›"), button -> changePage(1),
                x + pageWidth - 20, footerY, 20, 14));
        nextPage.setTooltip(Tooltip.create(Component.translatable("playerdex.ui.next_page")));
        favorite = addRenderableWidget(new FavoriteBookmark(detail.right() - 17, detail.y()));
        favorite.setTooltip(Tooltip.create(Component.translatable("playerdex.ui.toggle_favorite")));
        note = addRenderableWidget(new BookTheme.Field(font, detailsX, footerY - 18, detailsWidth, 15,
                Component.translatable("playerdex.ui.write_a_note"), true));
        note.setMaxLength(store.collectionSettings().noteMaxLength());
        note.setResponder(this::updateNote);
        gallery = addRenderableWidget(BookTheme.button(Component.translatable("playerdex.gallery.player_button"), button -> {
            if (selected != null) {
                minecraft.setScreenAndShow(new PhotoGalleryScreen(this, store, photos, selected));
            }
        }, detailsX, footerY, detailsWidth / 2 - 1, 14, BookTheme.GALLERY));
        deleteEntry = addRenderableWidget(BookTheme.button(Component.translatable("playerdex.data.entry"), button -> {
            if (selected != null) DataScreen.confirm(minecraft, this, store, photos, selected, true);
        }, detailsX + detailsWidth / 2, footerY, detailsWidth / 2, 14));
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
                new BookRibbons.Spec("favorite", "♥", null), new BookRibbons.Spec("photo", "▣", null),
                new BookRibbons.Spec("note", "✎", null), new BookRibbons.Spec("rarity", "◆", this::rarityChoices),
                new BookRibbons.Spec("tags", "#", this::tagChoices), new BookRibbons.Spec("length", "Aa", this::lengthChoices),
                new BookRibbons.Spec("recent", "◷", BookRibbons::recentChoices)));

        search.setResponder(value -> {
            query = value;
            page = 0;
            applySearch();
        });
        applySearch();
        if (turnOnReturn) {
            effects.turn(minecraft, -1);
            turnOnReturn = false;
        }
    }

    private List<BookRibbons.Choice> rarityChoices() {
        return java.util.Arrays.stream(Rarity.values())
                .map(tier -> new BookRibbons.Choice(tier.name(), Component.literal(tier.label()))).toList();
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
        return tags.entrySet().stream().map(item -> new BookRibbons.Choice(item.getKey(),
                Component.translatable("playerdex.ribbon.tag_count", labels.get(item.getKey()), com.playerdex.UiText.number(item.getValue())))).toList();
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

    private void applySearch() {
        // Rebuild only on screen open or when a search, sort, or filter changes.
        matches = EntryQuery.find(store, query, filter, sort);
        if (revealEntry != null) {
            for (int i = 0; i < matches.size(); i++) if (matches.get(i).uuid().equals(revealEntry)) { page = i / rows.length; break; }
            revealEntry = null;
        }
        clearFilters.setMessage(Component.translatable("playerdex.ribbon.count", com.playerdex.UiText.number(filter.count())));
        clearFilters.active = clearFilters.visible = filter.count() != 0;
        page = Math.min(page, pageCount() - 1);
        updateRows();
    }

    private void changePage(int direction) {
        page += direction;
        selected = null;
        updateRows();
        effects.turn(minecraft, direction);
    }

    private void updateRows() {
        int first = page * rows.length;
        int end = Math.min(first + rows.length, matches.size());
        if (matches.subList(first, end).stream().noneMatch(entry -> entry.uuid().equals(selected))) {
            selected = first < end ? matches.get(first).uuid() : null;
        }
        for (int offset = 0; offset < rows.length; offset++) {
            int index = first + offset;
            rows[offset].setEntry(index < end ? matches.get(index) : null);
        }
        previousPage.active = page > 0;
        nextPage.active = page + 1 < pageCount();
        updateSelection();
    }

    private void updateSelection() {
        DexEntry entry = selected == null ? null : store.get(selected);
        gallery.visible = gallery.active = entry != null;
        deleteEntry.visible = deleteEntry.active = entry != null;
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
            note.setValue(entry == null ? "" : entry.note());
        } finally {
            updatingNote = false;
        }
    }

    private void refreshStatLines(DexEntry entry) {
        long now = System.currentTimeMillis();
        statLines = new String[]{
                com.playerdex.UiText.get("playerdex.ui.first") + TimeText.relative(entry.firstSeen(), now).getString(),
                com.playerdex.UiText.get("playerdex.ui.last") + TimeText.relative(entry.lastSeen(), now).getString(),
                com.playerdex.UiText.get("playerdex.ui.seen") + com.playerdex.UiText.number(entry.timesSeen())
        };
    }

    private void updateNote(String value) {
        DexEntry entry = selected == null ? null : store.get(selected);
        if (!updatingNote && entry != null && !entry.note().equals(value)) {
            store.put(entry.withNote(value));
            note.setTooltip(value.isBlank() ? null : Tooltip.create(Component.literal(value)));
        }
    }

    private void toggleFavorite() {
        DexEntry entry = selected == null ? null : store.get(selected);
        if (entry != null) {
            store.put(entry.withFavorite(!entry.favorite()));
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
        if (store.collectionRevision() != seenRevision) { seenRevision = store.collectionRevision(); applySearch(); }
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
        TextFit.draw(graphics, font, fullStorage ? Component.translatable("playerdex.storage.book_full") : title,
                list.line(list.y(), 12), false, fullStorage ? 0xFF962D18 : INK, mouseX, mouseY);
        int footer = list.bottom() - 14;
        var skinProgress = PlayerDexClient.skinFetch().progress();
        boolean skinIndicator = skinProgress.running() && list.width() >= 78;
        var pager = new BookLayout.Rect(list.x() + 22, footer, list.width() - 44 - (skinIndicator ? 13 : 0), 14);
        if (skinIndicator) {
            var indicator = new BookLayout.Rect(pager.right(), footer, 13, 14);
            TextFit.draw(graphics, font, Component.translatable("playerdex.skin.activity"), indicator, true,
                    MUTED_INK, mouseX, mouseY);
            if (!ribbons.modal() && indicator.contains(mouseX, mouseY))
                graphics.setTooltipForNextFrame(SkinStatus.label(skinProgress), mouseX, mouseY);
        }
        TextFit.draw(graphics, font, Component.translatable("playerdex.ui.page_count",
                com.playerdex.UiText.number(page + 1), com.playerdex.UiText.number(pageCount())),
                pager, true, MUTED_INK, mouseX, mouseY);
        var detail = layout.right();
        graphics.enableScissor(detail.x(), detail.y(), detail.right(), detail.bottom());
        extractDetails(graphics, detail.x(), detail.width(), mouseX, mouseY);
        graphics.disableScissor();
        super.extractRenderState(graphics, ribbons.modal() ? -1 : mouseX, ribbons.modal() ? -1 : mouseY, partialTick);
        effects.draw(graphics, layout);
        ribbons.drawPanel(graphics, mouseX, mouseY, partialTick);
    }

    private void extractDetails(GuiGraphicsExtractor graphics, int x, int pageWidth, int mouseX, int mouseY) {
        DexEntry entry = selected == null ? null : store.get(selected);
        var area = layout.right();
        if (entry == null) {
            var label = Component.translatable(query.isBlank() && filter.count() == 0
                    ? "playerdex.dex.empty" : "playerdex.ribbon.no_matches");
            var bounds = layout.body(true);
            for (var line : font.split(label, Math.max(1, bounds.width() - 8))) {
                int y = bounds.y() + 8;
                if (y + 9 > bounds.bottom()) break;
                graphics.text(font, line, bounds.x() + 4, y, MUTED_INK, false);
                bounds = bounds.after(11);
            }
            return;
        }
        TextFit.draw(graphics, font, entryName, new BookLayout.Rect(x, area.y(), pageWidth - 19, 13), false, INK, mouseX, mouseY);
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
        var pose = graphics.pose();
        pose.pushMatrix().rotateAbout(0.09f, photoX + photoW / 2f, photoY + photoH / 2f);
        if (entry.photos().isEmpty()) {
            BookTheme.sprite(graphics, PlayerDexArt.POLAROID, photoX, photoY, photoW, photoH);
            BookTheme.sprite(graphics, BookTheme.GALLERY, photoX + (photoW - 12) / 2, photoY + (photoH - 12) / 2, 12, 12);
        } else if (!textures.draw(graphics, entry.uuid(), entry.portrait(), photoX, photoY, photoW, photoH)) {
            BookTheme.sprite(graphics, PlayerDexArt.POLAROID, photoX, photoY, photoW, photoH);
        }
        BookTheme.sprite(graphics, BookTheme.TAPE, photoX + (photoW - 22) / 2, photoY - 4, 22, 8);
        pose.popMatrix();
        if (entry.photos().isEmpty() && visualH > 43) {
            TextFit.draw(graphics, font, Component.translatable("playerdex.ui.no_photo_yet"),
                    new BookLayout.Rect(x + modelWidth + 4, visualY + visualH - 10, pageWidth - modelWidth - 4, 10),
                    true, MUTED_INK, mouseX, mouseY);
        }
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
            String label = TagChip.icon(chip.icon()) + chip.label();
            int w = Math.min(pageWidth, font.width(label) + 8);
            if (chipX + w > x + pageWidth) {
                if (chipRows == 2) break;
                chipRows++;
                chipX = x;
                chipsY += 12;
            }
            if (chipsY + 11 >= (setRarity == null ? note.getY() : setRarity.getY()) - 3) break;
            drawChip(graphics, label, chip.color(), chipX, chipsY, w, mouseX, mouseY);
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
    }

    private void drawChip(GuiGraphicsExtractor graphics, String label, String color, int x, int y, int width, int mouseX, int mouseY) {
        boolean contrast = highContrast();
        graphics.fill(x, y, x + width, y + 11, contrast ? 0xFF282323 : TagChip.color(color));
        TextFit.draw(graphics, font, label, new BookLayout.Rect(x + 3, y, width - 6, 11), false,
                contrast ? 0xFFFFFFFF : INK, mouseX, mouseY);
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
        if (shortcut != null && shortcut.pickingUp() && event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
            shortcut.skip();
            return true;
        }
        return ribbons.keyPressed(event) || super.keyPressed(event);
    }

    private void drawRarityBadge(GuiGraphicsExtractor graphics, Rarity rarity, int x, int y) {
        if (highContrast()) {
            graphics.fill(x, y, x + 11, y + 11, 0xFFFFF9E9);
            text(graphics, rarity.symbol(), x + (11 - font.width(rarity.symbol())) / 2, y + 1, INK);
        } else {
            BookTheme.sprite(graphics, BookTheme.gem(rarity), x, y, 11, 11);
        }
    }

    private void text(GuiGraphicsExtractor graphics, String value, int x, int y, int color) {
        graphics.text(font, value, x, y, color, false);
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
                setTooltip(Tooltip.create(tagged ? Component.translatable("playerdex.ribbon.tag_tooltip", result.reason(), tags)
                        : Component.literal(result.reason())));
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
            if (tagged) text(graphics, "#", end - 24, y + 7, MUTED_INK);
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
