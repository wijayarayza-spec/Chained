package com.elementalchains;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Persistent per-player data (tracked by UUID). */
public final class PlayerData {
    final UUID uuid;
    final EnumSet<ChainType> owned = EnumSet.noneOf(ChainType.class);
    ChainType equipped;
    /** ability id -> epoch millis when the cooldown ends. */
    final Map<String, Long> cooldowns = new HashMap<>();

    PlayerData(UUID uuid) {
        this.uuid = uuid;
    }
}
