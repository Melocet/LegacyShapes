/*
 * LegacyShapes - old-client fixes for a modern Paper server behind a ViaRewind proxy.
 *
 * Adapted from ViaRewind-Legacy-Support (https://github.com/ViaVersion/ViaRewind-Legacy-Support),
 * Copyright (C) 2018-2026 ViaVersion and contributors.
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version. It is distributed WITHOUT ANY WARRANTY; see the
 * GNU General Public License (LICENSE) for more details.
 */
package com.melocet.legacyshapes;

import org.bukkit.entity.Player;

/**
 * The version each player's client really speaks. ViaVersion sits on the proxy, so this server only
 * sees the translated version; SplitNetBridge stores the real protocol as "splitnet-protocol".
 */
final class Clients {

    static final int V1_8 = 47;
    static final int V1_9 = 107;
    static final int V1_16 = 735;

    private Clients() {
    }

    /** The client's protocol, 0 while unknown (treated as a modern client). */
    static int protocol(Player p) {
        return p.getMetadata("splitnet-protocol").stream().mapToInt(v -> v.asInt()).findFirst().orElse(0);
    }

    /** True for a known client older than {@code version}. */
    static boolean olderThan(Player p, int version) {
        int protocol = protocol(p);
        return protocol > 0 && protocol < version;
    }
}
