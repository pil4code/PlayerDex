# PlayerDex 0.0.10 compliance audit

PlayerDex observes loaded, visible entities using the client player list, frustum and line of sight. The camera uses the same rendered avatar states, projected aperture, distance, and visibility checks. Camera input comes from the player's keyboard and mouse. There is no auto-aim, packet sender, simulated input, Hypixel API call, or third-party player lookup. Fabric's world-join callback has an unused sender argument.

PlayerDex does not read ranks or capes. Old identity fields remain opaque in migrated saves and are excluded from rarity, filters, rendering and achievements. Name length and built-in pins determine rarity. Rarity and tags appear in the Book only. They trigger no alerts, sounds, or marker changes. The editor's export notification reports a user-initiated file operation.

## Button-triggered skin lookup

With automatic skin fetching off (the default), the only trigger is **Fetch missing skins now**. The first enable of automatic fetching requires a disclosure and consent. It waits for a settled world and checks saved entries with missing skins, including entries added later. Opening or closing a screen does not start or cancel a lookup. Players can turn automatic mode off in Settings or use **Cancel** to stop current work.

HTTPS GET is limited to `sessionserver.mojang.com` for UUID lookup and `textures.minecraft.net` for the returned texture hash. The code validates scheme, host and path, disables redirects, sends no account credentials, and rejects other destinations. The returned texture is used only for the skin. Automatic and manual skin jobs share this transport.

The queue starts up to two lookups with pacing. Retryable failures reduce concurrency and respect a valid Retry-After value, or back off exponentially up to five minutes. The Settings line shows the countdown. A missing profile is timestamped and eligible again in seven days in automatic mode, or immediately after another manual request. Cancellation interrupts pending work and blocks late results from writing skins. Game exit terminates the worker pools without waiting for network replies.

Tests use a fake transport. The allowlist test rejects unrelated hosts, spoofed suffixes, non-HTTPS URLs, and unexpected ports. Offline client tests verified the queue stays idle before a button press. The game and optional mods have separate networking code outside PlayerDex.

## Capture

A shot is read from the world render target immediately before the vanilla GUI renderer submits. Vanilla HUD and hand extraction are suppressed while camera framing is active. PlayerDex camera guides, labels, and controls are extracted for the separate GUI render and do not enter the saved crop. World effects, including visible particles or text displays, may be part of the scene. A paired isolated test confirmed that a world text display can appear in the PNG independently of the camera overlay. The specific live-server artifacts were not reproduced.

Hypixel has not approved or endorsed PlayerDex. Use it at your own risk.

## Maintainer profile lookup

The distributed JAR contains a gated player-name lookup. The hidden maintainer configuration and a specific click are both required. The entered Java username is sent to the Mojang profile endpoint on `api.minecraftservices.com` with redirects disabled. Only Mojang's existing UUID and texture endpoints are used for explicit portrait retrieval and UUID-only name resolution. Typing, opening the Book, and the screenshot tour do not initiate these calls.

The welcome spread, featured portraits, Profile statistics, gallery transitions and capture
feedback use local state. Photo feedback plays after the capture reads the completed world frame.
The maintainer tour is manually invoked, writes its screenshots locally, and uses a fabricated
record to show lookup results. The screenshot tour and the test fixtures issue no profile requests.
