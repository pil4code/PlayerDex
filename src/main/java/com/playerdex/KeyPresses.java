package com.playerdex;

import net.minecraft.client.KeyMapping;

import java.util.HashSet;
import java.util.Set;

/** Minecraft queues another click for every key repeat. Toggles should only see the first press. */
public final class KeyPresses {
    private final Set<KeyMapping> held = new HashSet<>();

    /** Call once per tick for each key. */
    public boolean fresh(KeyMapping key) {
        boolean clicked = false;
        while (key.consumeClick()) clicked = true;
        boolean first = clicked && !held.contains(key);
        if (key.isDown()) held.add(key);
        else held.remove(key);
        return first;
    }
}
