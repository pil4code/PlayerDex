package com.playerdex.tracking;

import com.playerdex.data.DexEntry;
import com.playerdex.data.DexStore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Pattern;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class EncounterTracker {
    private static final int TICKS_BETWEEN_SCANS = 20;
    private static final Pattern HYPIXEL_ADDRESS = Pattern.compile(
            "(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)*hypixel\\.net\\.?(?::[0-9]{1,5})?",
            Pattern.CASE_INSENSITIVE);
    private static String checkedAddress;
    private static boolean checkedHypixel;

    private final DexStore store;
    private final com.playerdex.skin.SkinDisk skinDisk;
    private final Map<UUID, PlayerSkin> sessionSkins = new HashMap<>();
    private Set<UUID> presentLastScan = Set.of();
    private ClientLevel scannedLevel;
    private int ticksUntilScan;

    public EncounterTracker(DexStore store) {
        this.store = store;
        skinDisk = new com.playerdex.skin.SkinDisk(store);
    }

    public void tick(Minecraft client) {
        if (client.level != scannedLevel) {
            sessionSkins.clear();
            scannedLevel = client.level;
            presentLastScan = Set.of();
            ticksUntilScan = TICKS_BETWEEN_SCANS;
        }
        // Polling lets us check visibility and tab-list membership together after
        // both have arrived. Entity-load events can fire before the tab entry exists.
        if (scannedLevel == null || --ticksUntilScan > 0) {
            return;
        }
        ticksUntilScan = TICKS_BETWEEN_SCANS;
        ClientPacketListener connection = client.getConnection();
        var camera = client.gameRenderer.mainCamera();
        
        if (client.player == null || connection == null || !camera.isInitialized()
                || !allowed(client, store)) {
            presentLastScan = Set.of();
            return;
        }
        var frustum = camera.getCullFrustum();
        if (frustum == null) {
            return;
        }

        long now = System.currentTimeMillis();
        Set<UUID> seen = new HashSet<>();
        // Runs on the client thread, where entities and the tab list are updated.
        for (AbstractClientPlayer player : scannedLevel.players()) {
            UUID id = player.getUUID();
            if (!PlayerFilter.isLikelyRealPlayer(id, client.player.getUUID())
                    || player.isRemoved() || !player.isAlive() || player.isSpectator()
                    || player.isInvisibleTo(client.player)) {
                continue;
            }
            PlayerInfo info = connection.getPlayerInfo(id);
            String name = info == null ? null : info.getProfile().name();
            if (name == null || name.isBlank() || !frustum.isVisible(player.getBoundingBox())
                    || !client.player.hasLineOfSight(player)) {
                continue;
            }
            if (seen.add(id)) {
                record(client, id, name, info, now);
            }
        }
        presentLastScan = seen;
    }

    public com.playerdex.skin.SkinDisk skinDisk() { return skinDisk; }

    public PlayerSkin liveSkin(Minecraft client, UUID id) {
        var connection = client.getConnection();
        var info = connection == null ? null : connection.getPlayerInfo(id);
        var resolved = info instanceof ResolvedSkinView skinView ? skinView.playerdex$resolvedSkin() : null;
        var candidate = resolved == null ? sessionSkins.get(id) : resolved;
        if (candidate != null && candidate.body() instanceof net.minecraft.core.ClientAsset.DownloadedTexture) {
            var textures = client.getTextureManager();
            var body = textures.getTexture(candidate.body().texturePath()).getTexture();
            // Vanilla's missing texture is smaller than the 64-pixel skin layout.
            if (!body.isClosed() && body.getWidth(0) >= 64 && body.getHeight(0) >= 64) {
                return candidate;
            }
        }
        return null;
    }

    private void record(Minecraft client, UUID id, String name, PlayerInfo info, long now) {
        DexEntry previous = store.get(id);
        DexEntry entry;
        if (previous == null) {
            entry = new DexEntry(id, name, now, now, 1, "unknown", List.of());
            if (store.notificationsEnabled()) {
                com.playerdex.PlayerDexClient.newEntryToast(client, id, name);
            }
        } else {
            long count = previous.timesSeen();
            if (SightingCooldown.isNewEncounter(previous.lastSeen(), now, presentLastScan.contains(id))
                    && count < Long.MAX_VALUE) {
                count++;
            }
            entry = previous.seenAs(name, now, count);
        }

        // Consume only the result of a previous vanilla call. Calling getSkin()
        // ourselves could start a request when vanilla hasn't loaded it yet.
        PlayerSkin skin = info instanceof ResolvedSkinView view ? view.playerdex$resolvedSkin() : null;
        recordIdentity(client, entry, skin);
        if (skin != null && !skin.body().equals(DefaultPlayerSkin.get(id).body())) {
            sessionSkins.put(id, skin);
        }
    }

    public void observeIdentity(Minecraft client, UUID id, PlayerSkin skin) {
        var entry = store.get(id);
        if (entry != null && allowed(client, store)) recordIdentity(client, entry, skin);
    }

    private void recordIdentity(Minecraft client, DexEntry entry, PlayerSkin skin) {
        var id = entry.uuid();
        store.put(entry);
        store.lockRarityName(id, entry.username());
        skinDisk.observe(client, id, skin);
    }

    public static boolean allowed(Minecraft client, DexStore dex) {
        var pref = dex.cameraSettings().preferences();
        String scope = pref.get(com.playerdex.data.CameraPreferences.Option.SCOPE);
        return !pref.enabled(com.playerdex.data.CameraPreferences.Option.PAUSED)
                && ("all".equals(scope) || ("hypixel".equals(scope) && currentHypixel(client)));
    }

    /** Translation key that explains why nothing is recorded here, or null while tracking is active. */
    public static String pauseReason(Minecraft client, DexStore dex) {
        if (allowed(client, dex)) return null;
        var pref = dex.cameraSettings().preferences();
        if (pref.enabled(com.playerdex.data.CameraPreferences.Option.PAUSED)) return "playerdex.paused.manual";
        return "off".equals(pref.get(com.playerdex.data.CameraPreferences.Option.SCOPE)) ? "playerdex.paused.off" : "playerdex.paused.hypixel";
    }

    private static boolean currentHypixel(Minecraft client) {
        var server = client.getCurrentServer();
        String address = server == null || server.isLan() || client.hasSingleplayerServer() ? null : server.ip;
        if (!java.util.Objects.equals(checkedAddress, address)) {
            checkedAddress = address;
            checkedHypixel = isHypixelAddress(address);
        }
        return checkedHypixel;

    }

    public static boolean permits(String scope, boolean paused, String address) {
        return !paused && ("all".equals(scope) || ("hypixel".equals(scope) && isHypixelAddress(address)));
    }

    private static boolean isHypixelAddress(String address) {
        return address != null && HYPIXEL_ADDRESS.matcher(address.strip()).matches();
    }
}
