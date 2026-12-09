/*
 * LegacyShapes - old-client fixes for a modern Paper server, with ViaRewind on the server or on a
 * Velocity proxy in front of it.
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

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

/**
 * The version each player's client really speaks, from whichever knows it:
 * <ol>
 * <li>the Velocity proxy, when LegacyShapes runs there too (it reads ViaVersion on the proxy and
 * sends the version on {@link #CHANNEL}; only accepted when this server is behind a proxy),</li>
 * <li>SplitNetBridge's "splitnet-protocol" metadata (the SplitCraft network),</li>
 * <li>ViaVersion on this server (behind a proxy with Via of its own, that is the version the proxy
 * translated to: a modern one, the same as unknown).</li>
 * </ol>
 * 0 when none of them knows: the player is treated as a modern client.
 */
final class Clients {

    static final int V1_8 = 47;
    static final int V1_9 = 107;
    static final int V1_16 = 735;
    /** Proxy to server: the client's protocol number, a 4-byte big-endian int. */
    static final String CHANNEL = "legacyshapes:client";

    private static final Map<UUID, Integer> fromProxy = new ConcurrentHashMap<>();
    private static volatile boolean behindProxy;
    private static volatile Object viaApi;
    private static volatile Method viaVersion;

    private Clients() {
    }

    /** Finds out whether this server is behind a proxy and whether ViaVersion runs here. */
    static void init(Logger log) {
        behindProxy = behindProxy();
        Plugin via = Bukkit.getPluginManager().getPlugin("ViaVersion");
        if (via != null && via.isEnabled()) {
            try {
                Class<?> c = Class.forName("com.viaversion.viaversion.api.Via", true, via.getClass().getClassLoader());
                Object api = c.getMethod("getAPI").invoke(null);
                viaVersion = api.getClass().getMethod("getPlayerVersion", UUID.class);
                viaApi = api;
            } catch (ReflectiveOperationException | RuntimeException e) {
                log.warning("Couldn't read client versions from ViaVersion: " + e);
            }
        }
        if (behindProxy) {
            log.info("Behind a proxy: client versions come from LegacyShapes on the proxy" + (viaApi != null ? ", or ViaVersion on this server" : "")
                    + ". With ViaVersion on the proxy, install LegacyShapes there too.");
        } else {
            log.info(viaApi != null ? "Client versions come from ViaVersion on this server."
                    : "ViaVersion isn't on this server: only the block shapes are fixed. Behind a proxy? Turn on its forwarding here.");
        }
    }

    /** Paper's Velocity forwarding or Spigot's BungeeCord mode. */
    private static boolean behindProxy() {
        try {
            Class<?> global = Class.forName("io.papermc.paper.configuration.GlobalConfiguration");
            Object config = global.getMethod("get").invoke(null);
            Object proxies = field(config, "proxies");
            Object velocity = field(proxies, "velocity");
            if (Boolean.TRUE.equals(field(velocity, "enabled"))) return true;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // not Paper, or another config layout
        }
        return spigotBungee();
    }

    private static boolean spigotBungee() {
        try {
            return (Boolean) Class.forName("org.spigotmc.SpigotConfig").getField("bungee").get(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    private static Object field(Object o, String name) throws ReflectiveOperationException {
        Field f = o.getClass().getField(name);
        return f.get(o);
    }

    /** A version the proxy sent for a player; ignored when this server isn't behind one. */
    static void fromProxy(Player p, byte[] data) {
        if (!behindProxy || data.length != 4) return;
        int protocol = (data[0] & 0xFF) << 24 | (data[1] & 0xFF) << 16 | (data[2] & 0xFF) << 8 | data[3] & 0xFF;
        if (protocol > 0) fromProxy.put(p.getUniqueId(), protocol);
    }

    static void forget(Player p) {
        fromProxy.remove(p.getUniqueId());
    }

    /** The client's protocol, 0 while unknown (treated as a modern client). */
    static int protocol(Player p) {
        Integer proxied = fromProxy.get(p.getUniqueId());
        if (proxied != null) return proxied;
        if (p.hasMetadata("splitnet-protocol")) {
            int v = p.getMetadata("splitnet-protocol").stream().mapToInt(m -> m.asInt()).findFirst().orElse(0);
            if (v > 0) return v;
        }
        Object api = viaApi;
        if (api != null) {
            try {
                return (Integer) viaVersion.invoke(api, p.getUniqueId());
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                return 0;
            }
        }
        return 0;
    }

    /** Where {@link #protocol} got a player's version, for /legacyshapes. */
    static String source(Player p) {
        if (fromProxy.containsKey(p.getUniqueId())) return "proxy";
        if (p.hasMetadata("splitnet-protocol")) return "SplitNet";
        if (viaApi != null) return "ViaVersion";
        return "unknown";
    }

    static boolean behindAProxy() {
        return behindProxy;
    }

    /** True for a known client older than {@code version}. */
    static boolean olderThan(Player p, int version) {
        int protocol = protocol(p);
        return protocol > 0 && protocol < version;
    }
}
