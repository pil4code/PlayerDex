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

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

public final class DexBookScreen extends Screen {
    private static final int INK = BookTheme.INK;
    private static final int MUTED_INK = BookTheme.MUTED;
    private static final int ROW_HEIGHT = 23;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.SHORT);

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
    private int skinRefresh;
    private PlayerSkin selectedSkin;
    private String[] statLines;
    private String entryName;
    private java.util.List<String> chips = java.util.List.of();
    private String rarityTitle;
    private boolean turnOnReturn;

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
        defaultSkinLabel = com.playerdex.UiText.get("playerdex.skin.default");
        java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            try { return photos.storageFull(photos.usage()[1]); }
            catch (java.io.IOException failure) { return false; }
        }).thenAccept(full -> minecraft.execute(() -> fullStorage = full));

        bookWidth = Math.min(442, width - 66);
        bookHeight = Math.min(268, height - 38);
        left = (width - bookWidth) / 2;
        top = (height - bookHeight) / 2;
        int pageWidth = bookWidth / 2 - 30;
        int x = left + 14;
        int footerY = top + bookHeight - 26;
        int detailsX = left + bookWidth / 2 + 15;
        int half = (pageWidth - 4) * 55 / 100;

        BookTheme.tabs(this::addRenderableWidget, left, top, bookWidth, BookTheme.Tab.DEX, this::openTab);

        EditBox search = addRenderableWidget(new BookTheme.Field(font, x, top + 29, pageWidth, 16,
                Component.translatable("playerdex.ui.search_usernames"), false));
        search.setMaxLength(32);
        search.setValue(query);

        addRenderableWidget(BookTheme.button(Component.literal(sort.label()), button -> {
            var options = EntryQuery.Sort.values();
            sort = options[(sort.ordinal() + 1) % options.length];
            button.setMessage(Component.literal(sort.label()));
            page = 0;
            applySearch();
        }, x, top + 48, half, 15))
                .setTooltip(Tooltip.create(Component.translatable("playerdex.ui.change_sort_order")));
        clearFilters = addRenderableWidget(BookTheme.button(Component.empty(), button -> ribbons.clear(),
                x + half + 4, top + 48, pageWidth - half - 4, 15));
        clearFilters.setTooltip(Tooltip.create(Component.translatable("playerdex.ribbon.clear")));
        rows = new EntryRow[Math.max(1, (bookHeight - 98) / ROW_HEIGHT)];
        for (int i = 0; i < rows.length; i++) {
            rows[i] = addRenderableWidget(new EntryRow(x, top + 70 + i * ROW_HEIGHT, pageWidth));
        }

        previousPage = addRenderableWidget(BookTheme.button(Component.literal("‹"), button -> changePage(-1),
                x, footerY, 20, 14));
        previousPage.setTooltip(Tooltip.create(Component.translatable("playerdex.ui.previous_page")));
        nextPage = addRenderableWidget(BookTheme.button(Component.literal("›"), button -> changePage(1),
                x + pageWidth - 20, footerY, 20, 14));
        nextPage.setTooltip(Tooltip.create(Component.translatable("playerdex.ui.next_page")));
        favorite = addRenderableWidget(new FavoriteBookmark(detailsX + pageWidth - 15, top + 11));
        favorite.setTooltip(Tooltip.create(Component.translatable("playerdex.ui.toggle_favorite")));
        note = addRenderableWidget(new BookTheme.Field(font, detailsX, footerY - 18, pageWidth, 15,
                Component.translatable("playerdex.ui.write_a_note"), true));
        note.setMaxLength(store.collectionSettings().noteMaxLength());
        note.setResponder(this::updateNote);
        gallery = addRenderableWidget(BookTheme.button(Component.translatable("playerdex.gallery.player_button"), button -> {
            if (selected != null) {
                minecraft.setScreenAndShow(new PhotoGalleryScreen(this, store, photos, selected));
            }
        }, detailsX, footerY, pageWidth / 2 - 1, 14, BookTheme.GALLERY));
        addRenderableWidget(BookTheme.button(Component.translatable("playerdex.data.entry"), button -> {
            if (selected != null) DataScreen.confirm(minecraft, this, store, photos, selected, true);
        }, detailsX + pageWidth / 2, footerY, pageWidth / 2, 14));
        setRarity = store.editorMode() ? addRenderableWidget(BookTheme.button(Component.translatable("playerdex.rarity.set"),
                button -> cycleRarity(button), detailsX + pageWidth / 2, footerY - 36, pageWidth / 2, 14)) : null;
        var camera = addRenderableWidget(new CameraBookmark(left + bookWidth - 25, Math.max(top + 30, footerY - 86)));
        camera.setTooltip(Tooltip.create(Component.translatable("screen.playerdex.take_photos")));
        camera.active = minecraft.player != null && !minecraft.player.isSpectator();

        ribbons = new BookRibbons(filter, this::addRenderableWidget, this::removeWidget, () -> {
            page = 0;
            applySearch();
        }, store.collectionSettings().uiEffects(), left, top + 24, top + bookHeight - 10, List.of(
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
                Component.translatable("playerdex.ribbon.tag_count", labels.get(item.getKey()), item.getValue()))).toList();
    }

    private void cycleRarity(Button button) {
        var entry = selected == null ? null : store.get(selected);
        if (!store.editorMode() || entry == null) return;
        com.playerdex.data.LocalFiles.submit(() -> {
            var current = store.rarityList().rules().pin(entry.uuid());
            int next = current == null ? 0 : current.tier().ordinal() + 1;
            store.rarityList().set(entry.uuid(), entry.username(), next == Rarity.values().length ? null : Rarity.values()[next]);
            return null;
        }).whenComplete((ok, failure) -> {
            if (failure != null) minecraft.execute(() -> button.setTooltip(Tooltip.create(
                    Component.translatable("playerdex.rarity.error", failure.getCause().getMessage()))));
        });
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
        clearFilters.setMessage(Component.translatable("playerdex.ribbon.count", filter.count()));
        clearFilters.active = filter.count() != 0;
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
        gallery.active = entry != null;
        if (setRarity != null) {
            setRarity.active = entry != null;
            var pin = entry == null ? null : store.rarityList().rules().pin(entry.uuid());
            setRarity.setTooltip(Tooltip.create(pin == null ? Component.translatable("playerdex.rarity.auto")
                    : Component.literal(pin.tier().nameText())));
        }
        favorite.visible = entry != null;
        favorite.active = favorite.visible;
        favorite.setMessage(Component.literal(entry != null && entry.favorite() ? com.playerdex.UiText.get("playerdex.ui.remove_favorite") : com.playerdex.UiText.get("playerdex.ui.add_favorite")));
        if (entry != null) {
            var result = store.rarityDetails(entry);
            rarityTitle = result.tier().nameText();
            chips = result.tags().stream().map(com.playerdex.collection.IdentityRarity.Tag::label).toList();
            refreshSelectedSkin(entry);
            entryName = font.plainSubstrByWidth(entry.username(), bookWidth / 2 - 55);
            statLines = new String[]{com.playerdex.UiText.get("playerdex.ui.first") + formatDate(entry.firstSeen()), com.playerdex.UiText.get("playerdex.ui.last") + formatDate(entry.lastSeen()),
                    com.playerdex.UiText.get("playerdex.ui.seen") + com.playerdex.UiText.number(entry.timesSeen())};
        }
        note.setVisible(entry != null);
        updatingNote = true;
        try {
            note.setValue(entry == null ? "" : entry.note());
        } finally {
            updatingNote = false;
        }
    }

    private void updateNote(String value) {
        DexEntry entry = selected == null ? null : store.get(selected);
        if (!updatingNote && entry != null && !entry.note().equals(value)) {
            store.put(entry.withNote(value));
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

    private void openOverview(boolean showAchievements) {
        minecraft.setScreenAndShow(new DexOverviewScreen(this, store, achievements, showAchievements));
    }

    void openTab(BookTheme.Tab tab) {
        turnOnReturn = tab != BookTheme.Tab.DEX;
        switch (tab) {
            case STATS -> openOverview(false);
            case AWARDS -> openOverview(true);
            case GALLERY -> minecraft.setScreenAndShow(new GlobalGalleryScreen(this, store, photos));
            case SETTINGS -> minecraft.setScreenAndShow(PlayerDexClient.settings(this, store));
            case DEX -> minecraft.setScreenAndShow(this);
        }
    }

    public Screen photoGallery(UUID owner, String filename) {
        return new PhotoGalleryScreen(this, store, photos, owner, filename);
    }

    @Override
    public void tick() {
        ribbons.tick();
        if (store.collectionRevision() != seenRevision) { seenRevision = store.collectionRevision(); applySearch(); }
        if (++skinRefresh >= 20) {
            skinRefresh = 0;
            for (EntryRow row : rows) {
                if (row.entry != null) {
                    row.skin = skin(row.entry);
                }
            }
            var entry = selected == null ? null : store.get(selected);
            if (entry != null) refreshSelectedSkin(entry);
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
        int center = left + bookWidth / 2;
        int right = left + bookWidth;
        int bottom = top + bookHeight;
        BookTheme.book(graphics, left, top, bookWidth, bookHeight);
        text(graphics, fullStorage ? com.playerdex.UiText.get("playerdex.storage.book_full")
                : title.getString(), left + 14, top + 13, fullStorage ? 0xFF962D18 : INK);
        if (matches.isEmpty()) {
            int lineY = top + 74;
            for (var line : font.split(Component.translatable("playerdex.ribbon.no_matches"), bookWidth / 2 - 25)) {
                graphics.text(font, line, left + 16, lineY, MUTED_INK, false);
                lineY += 11;
            }
        }
        String pageText = com.playerdex.UiText.get("playerdex.ui.page_count", com.playerdex.UiText.number(page + 1), com.playerdex.UiText.number(pageCount()));
        text(graphics, pageText, left + bookWidth / 4 - font.width(pageText) / 2, bottom - 22, MUTED_INK);
        extractDetails(graphics, center + 15, right - center - 30, mouseX, mouseY);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        effects.draw(graphics, left + 7, top + 7, right - 7, bottom - 12);
    }

    private void extractDetails(GuiGraphicsExtractor graphics, int x, int pageWidth, int mouseX, int mouseY) {
        DexEntry entry = selected == null ? null : store.get(selected);
        if (entry == null) {
            return;
        }
        int visualY = top + 29;
        int visualH = Math.max(18, Math.min(78, bookHeight - 153));
        int modelWidth = Math.min((pageWidth - 11) / 2, visualH * 3 / 4);
        int offset = effects.selectionOffset();
        x += offset;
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
        } else if (!textures.draw(graphics, entry.uuid(), entry.photos().getLast(), photoX, photoY, photoW, photoH)) {
            BookTheme.sprite(graphics, PlayerDexArt.POLAROID, photoX, photoY, photoW, photoH);
        }
        BookTheme.sprite(graphics, BookTheme.TAPE, photoX + (photoW - 22) / 2, photoY - 4, 22, 8);
        pose.popMatrix();
        if (entry.photos().isEmpty() && visualH > 43) {
            String empty = font.plainSubstrByWidth(com.playerdex.UiText.get("playerdex.ui.no_photo_yet"), Math.max(1, pageWidth - modelWidth - 5));
            text(graphics, empty, photoX + (photoW - font.width(empty)) / 2, visualY + visualH - 9, MUTED_INK);
        }
        text(graphics, entryName, x, top + 13, INK);
        if (usingDefaultSkin && visualH > 30) {
            String label = defaultSkinLabel;
            int labelWidth = font.width(label);
            float scale = Math.min(1f, (modelWidth - 4) / (float) Math.max(1, labelWidth));
            graphics.fill(x + 1, visualY + visualH - 11, x + modelWidth - 1, visualY + visualH - 1, 0xD9FAF2DD);
            graphics.pose().pushMatrix().translate(x + (modelWidth - labelWidth * scale) / 2, visualY + visualH - 9).scale(scale);
            text(graphics, label, 0, 0, INK);
            graphics.pose().popMatrix();
        }
        int stampY = visualY + visualH + 3;
        drawRarityBadge(graphics, rarity, x, stampY);
        text(graphics, rarityTitle, x + 14, stampY + 2, store.rarityColor(rarity));
        int chipsY = stampY + 13;
        int chipX = x;
        int chipRows = chips.isEmpty() ? 0 : 1;
        for (String chip : chips) {
            int w = Math.min(pageWidth, font.width(chip) + 8);
            if (chipX + w > x + pageWidth) {
                if (chipRows == 2) break;
                chipRows++;
                chipX = x;
                chipsY += 12;
            }
            drawChip(graphics, font.plainSubstrByWidth(chip, w - 6), chipX, chipsY, w);
            chipX += w + 3;
        }
        for (int stat = 0; stat < statLines.length; stat++) {
            int y = stampY + 13 + chipRows * 12 + stat * 10;
            if (y + 8 >= (setRarity == null ? note.getY() : setRarity.getY()) - 3) {
                break;
            }
            BookTheme.sprite(graphics, stat == 2 ? BookTheme.EYE : BookTheme.CLOCK, x, y, 9, 9);
            text(graphics, font.plainSubstrByWidth(statLines[stat], pageWidth - 13), x + 13, y + 1, MUTED_INK);
        }
    }

    private void drawChip(GuiGraphicsExtractor graphics, String label, int x, int y, int width) {
        boolean contrast = store.cameraSettings().preferences().enabled(com.playerdex.data.CameraPreferences.Option.HIGH_CONTRAST);
        graphics.fill(x, y, x + width, y + 11, contrast ? 0xFF282323 : 0xFFDED4BE);
        text(graphics, label, x + 3, y + 2, contrast ? 0xFFFFFFFF : INK);
    }

    private void drawRarityBadge(GuiGraphicsExtractor graphics, Rarity rarity, int x, int y) {
        if (store.cameraSettings().preferences().enabled(com.playerdex.data.CameraPreferences.Option.HIGH_CONTRAST)) {
            graphics.fill(x, y, x + 11, y + 11, 0xFFFFF9E9);
            text(graphics, rarity.symbol(), x + (11 - font.width(rarity.symbol())) / 2, y + 1, INK);
        } else {
            BookTheme.sprite(graphics, BookTheme.gem(rarity), x, y, 11, 11);
        }
    }

    private static String formatDate(long time) {
        return DATE.withLocale(com.playerdex.UiText.locale()).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(time));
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

    private final class CameraBookmark extends AbstractButton {
        CameraBookmark(int x, int y) {
            super(x, y, 44, 35, Component.translatable("screen.playerdex.take_photos"));
        }

        @Override
        public void onPress(InputWithModifiers input) {
            var camera = PlayerDexClient.camera();
            if (camera != null && camera.openFromBook(minecraft)) {
                BookEffects.play(minecraft, store, SoundEvents.BOOK_PAGE_TURN, 0.77f);
            }
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            int x = getX();
            int y = getY();
            BookTheme.sprite(graphics, BookTheme.STRAP, x + 14, y - 12, 16, 26);
            float wiggle = isHoveredOrFocused() && store.collectionSettings().uiEffects()
                    ? (float) (0.10 * Math.sin(System.nanoTime() / 85_000_000.0)) : 0;
            graphics.pose().pushMatrix().rotateAbout(wiggle, x + 22, y + 4);
            BookTheme.sprite(graphics, PlayerDexArt.CAMERA, x, y - 4, 44, 44);
            graphics.pose().popMatrix();
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    private final class EntryRow extends AbstractButton {
        private DexEntry entry;
        private PlayerSkin skin;
        private Rarity rarity;
        private String label;
        private boolean tagged;

        EntryRow(int x, int y, int width) {
            super(x, y, width, ROW_HEIGHT - 2, Component.empty());
        }

        void setEntry(DexEntry entry) {
            this.entry = entry;
            visible = entry != null;
            active = visible;
            setMessage(visible ? Component.literal(entry.username()) : Component.empty());
            if (entry != null) {
                skin = skin(entry);
                rarity = store.rarity(entry);
                label = font.plainSubstrByWidth(entry.username(), Math.max(1, getWidth() - 46));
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
            text(graphics, label, x + 23, y + 7, INK);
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
