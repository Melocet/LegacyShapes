/*
 * LegacyShapes - old-client fixes for a modern Paper server, with ViaRewind on a Velocity proxy.
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version. It is distributed WITHOUT ANY WARRANTY; see the
 * GNU General Public License (LICENSE) for more details.
 */
package com.melocet.legacyshapes.velocity;

import com.google.inject.Inject;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.player.ServerPostConnectEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.plugin.PluginContainer;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import org.slf4j.Logger;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * LegacyShapes on Velocity. With ViaVersion on the proxy, the servers behind it only see the version
 * Via translates to, so this tells each server which version the player's client really is: on the
 * legacyshapes:client channel, every time the player reaches a server (and once more a second later,
 * in case the server wasn't listening yet). Players can't send on that channel themselves.
 */
public final class ProxyRelay {

    static final MinecraftChannelIdentifier CHANNEL = MinecraftChannelIdentifier.from("legacyshapes:client");

    private final ProxyServer proxy;
    private final Logger logger;
    private Object viaApi;
    private Method viaVersion;

    @Inject
    public ProxyRelay(ProxyServer proxy, Logger logger) {
        this.proxy = proxy;
        this.logger = logger;
    }

    @Subscribe
    public void onInit(ProxyInitializeEvent e) {
        proxy.getChannelRegistrar().register(CHANNEL);
        Optional<PluginContainer> via = proxy.getPluginManager().getPlugin("viaversion");
        if (via.isPresent() && via.get().getInstance().isPresent()) {
            try {
                ClassLoader cl = via.get().getInstance().get().getClass().getClassLoader();
                Object api = Class.forName("com.viaversion.viaversion.api.Via", true, cl).getMethod("getAPI").invoke(null);
                viaVersion = api.getClass().getMethod("getPlayerVersion", UUID.class);
                viaApi = api;
            } catch (ReflectiveOperationException | RuntimeException ex) {
                logger.warn("Couldn't read client versions from ViaVersion: {}", ex.toString());
            }
        }
        logger.info("Telling the servers behind this proxy each player's client version (from {}). Install LegacyShapes on those Paper servers too.",
                viaApi != null ? "ViaVersion" : "Velocity, ViaVersion isn't on this proxy");
    }

    /** The version the player's client really speaks. */
    private int clientVersion(Player p) {
        if (viaApi != null) {
            try {
                int v = (Integer) viaVersion.invoke(viaApi, p.getUniqueId());
                if (v > 0) return v;
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // fall back to what Velocity saw
            }
        }
        return p.getProtocolVersion().getProtocol();
    }

    @Subscribe
    public void onConnected(ServerPostConnectEvent e) {
        Player p = e.getPlayer();
        send(p);
        proxy.getScheduler().buildTask(this, () -> send(p)).delay(1, TimeUnit.SECONDS).schedule();
    }

    private void send(Player p) {
        if (!p.isActive()) return;
        int v = clientVersion(p);
        byte[] data = {(byte) (v >>> 24), (byte) (v >>> 16), (byte) (v >>> 8), (byte) v};
        p.getCurrentServer().ifPresent(s -> s.sendPluginMessage(CHANNEL, data));
    }

    /** Only the proxy speaks on the channel: a player's own message never reaches a server. */
    @Subscribe
    public void onMessage(PluginMessageEvent e) {
        if (CHANNEL.equals(e.getIdentifier()) && e.getSource() instanceof Player) {
            e.setResult(PluginMessageEvent.ForwardResult.handled());
        }
    }
}
