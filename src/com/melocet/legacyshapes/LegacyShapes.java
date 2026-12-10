/*
 * LegacyShapes - 1.8 collision shapes for ladders, lily pads and carpets on a modern Paper server
 * (the rest of the old-client fixes are in OldClientFeatures).
 *
 * Adapted from ViaRewind-Legacy-Support's BlockCollisionChanges
 * (https://github.com/ViaVersion/ViaRewind-Legacy-Support), Copyright (C) 2018-2026 ViaVersion and
 * contributors, so that it runs without ViaRewind on the same server (here ViaRewind is on the
 * Velocity proxy, which Legacy-Support can't work with).
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version. It is distributed WITHOUT ANY WARRANTY; see the
 * GNU General Public License (LICENSE) for more details.
 */
package com.melocet.legacyshapes;

import org.bukkit.plugin.java.JavaPlugin;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Map;
import java.util.logging.Level;

/**
 * 1.7 and 1.8 clients see ladders 2/16 thick, lily pads 1/64 high and carpets flat; since 1.9 the
 * server's shapes are bigger, so an old client's position ends up inside the block and the server
 * pulls the player back. The server's shapes are shrunk to the old ones (for everyone: newer clients
 * collide with their own bigger shape first, so nothing changes for them).
 *
 * <p>The shape objects are changed in place, never replaced, so every block state that already
 * cached them sees the new box too; Paper's per-shape cache is rebuilt afterwards.
 */
public final class LegacyShapes extends JavaPlugin {

    private static final String BLOCKS = "net.minecraft.world.level.block.";

    @Override
    public void onLoad() {
        saveDefaultConfig();
        if (getConfig().getBoolean("ladder", true)) fix("ladder", this::fixLadder);
        if (getConfig().getBoolean("lily-pad", true)) fix("lily pad", this::fixLilyPad);
        if (getConfig().getBoolean("carpet", true)) fix("carpet", this::fixCarpet);
        if (getConfig().getBoolean("candle", true)) fix("candle", this::fixCandles);
        if (getConfig().getBoolean("wall", true)) fix("wall", this::fixWalls);
        fix("block state cache", this::rebuildStateCaches);
    }

    @Override
    public void onEnable() {
        new org.bstats.bukkit.Metrics(this, 35978);   // bStats: anonymous usage numbers, off in plugins/bStats/config.yml
        // Client versions: from the proxy on our channel, or from ViaVersion here once every plugin is up
        getServer().getMessenger().registerIncomingPluginChannel(this, Clients.CHANNEL, (channel, player, data) -> Clients.fromProxy(player, data));
        getServer().getPluginManager().registerEvents(new org.bukkit.event.Listener() {
            @org.bukkit.event.EventHandler
            public void onQuit(org.bukkit.event.player.PlayerQuitEvent e) {
                Clients.forget(e.getPlayer());
            }
        }, this);
        getServer().getScheduler().runTask(this, () -> Clients.init(getLogger()));
        feature("extinguish-fire", new OldClientFeatures.Fire());
        feature("sounds", new OldClientFeatures.Sounds());
        feature("brewing", new OldClientFeatures.Brewing());
        feature("enchanting", new OldClientFeatures.Enchanting());
        feature("slime-bounce", new OldClientFeatures.SlimeBounce());
        feature("elytra", new OldClientFeatures.Elytra());
    }

    /** /legacyshapes: the client version of everyone online, and where it came from. */
    @Override
    public boolean onCommand(org.bukkit.command.CommandSender sender, org.bukkit.command.Command command, String label, String[] args) {
        sender.sendMessage("LegacyShapes " + getPluginMeta().getVersion() + (Clients.behindAProxy() ? ", behind a proxy" : "") + ":");
        for (org.bukkit.entity.Player p : getServer().getOnlinePlayers()) {
            int v = Clients.protocol(p);
            String age = v <= 0 ? "modern (unknown)" : v < Clients.V1_8 ? "1.7" : v < Clients.V1_9 ? "1.8" : v < Clients.V1_16 ? "1.9-1.15" : "1.16+";
            sender.sendMessage(" " + p.getName() + ": protocol " + v + ", " + age + ", from " + Clients.source(p));
        }
        return true;
    }

    private void feature(String key, org.bukkit.event.Listener listener) {
        if (getConfig().getBoolean(key, true)) {
            getServer().getPluginManager().registerEvents(listener, this);
        }
    }

    /**
     * Block states keep their own copies of collision data (Paper caches a single-box shape as a box),
     * built when the server started: rebuild them for every ladder, lily pad and carpet state.
     */
    private void rebuildStateCaches() throws Exception {
        Class<?> ladder = Class.forName(BLOCKS + "LadderBlock");
        Class<?> lily = Class.forName(BLOCKS + "LilyPadBlock");
        Class<?> carpet = Class.forName(BLOCKS + "CarpetBlock");
        Class<?> candle = Class.forName(BLOCKS + "CandleBlock");
        Class<?> wall = Class.forName(BLOCKS + "WallBlock");
        Object registry = staticField("net.minecraft.core.registries.BuiltInRegistries", "BLOCK");
        int states = 0;
        for (Object block : (Iterable<?>) registry) {
            if (!(ladder.isInstance(block) || lily.isInstance(block) || carpet.isInstance(block) || candle.isInstance(block)
                    || wall.isInstance(block))) {
                continue;
            }
            Object definition = block.getClass().getMethod("getStateDefinition").invoke(block);
            for (Object state : (Iterable<?>) definition.getClass().getMethod("getPossibleStates").invoke(definition)) {
                Method init = method(state.getClass(), "initCache");
                if (init == null) {
                    throw new IllegalStateException("no initCache on " + state.getClass().getName());
                }
                init.invoke(state);
                states++;
            }
        }
        if (states == 0) {
            throw new IllegalStateException("no ladder, lily pad or carpet states found");
        }
    }

    private interface Fix {
        void run() throws Exception;
    }

    private void fix(String what, Fix fix) {
        try {
            fix.run();
            getLogger().info("Old-client " + what + " shape applied.");
        } catch (Exception | LinkageError ex) {
            getLogger().log(Level.SEVERE, "Could not change the " + what + " shape.", ex);
        }
    }

    private void fixLilyPad() throws Exception {
        setBox(staticField(BLOCKS + "LilyPadBlock", "SHAPE"), 0.0625, 0.0, 0.0625, 0.9375, 0.015625, 0.9375);
    }

    private void fixCarpet() throws Exception {
        setBox(staticField(BLOCKS + "CarpetBlock", "SHAPE"), 0.0, -0.0000001, 0.0, 1.0, 0.0000001, 1.0);
    }

    /**
     * Candles came in 1.17; older clients get a cocoa pod in their place (hanging off the side, higher
     * up), so they walk through the spot where the server's candle stands and get pulled back. Candles
     * lose their collision instead (like flowers): you walk through them, and their outline stays, so
     * they can still be aimed at and broken.
     */
    private void fixCandles() throws Exception {
        Class<?> candle = Class.forName(BLOCKS + "CandleBlock");
        Field hasCollision = field(Class.forName("net.minecraft.world.level.block.state.BlockBehaviour"), "hasCollision");
        if (hasCollision == null) {
            throw new IllegalStateException("no hasCollision field");
        }
        int done = 0;
        for (Object block : (Iterable<?>) staticField("net.minecraft.core.registries.BuiltInRegistries", "BLOCK")) {
            if (candle.isInstance(block)) {
                hasCollision.setBoolean(block, false);
                done++;
            }
        }
        if (done == 0) {
            throw new IllegalStateException("no candle blocks found");
        }
    }

    /**
     * Walls: up to 1.15 a wall between two connections is a straight strip 6/16 wide, and the post that
     * newer walls raise (with something on top, or at a corner) is 8/16. A newer server's post is
     * therefore 1/16 wider on each side than what an old client sees beside a straight wall, and the
     * player is pulled back when walking along it. The server's post becomes 6/16 (as wide as the
     * arms); arms stay as they are. Old clients' own walls are never narrower than that, and newer
     * clients collide with their own wider post first.
     */
    @SuppressWarnings("unchecked")
    private void fixWalls() throws Exception {
        Class<?> wallClass = Class.forName(BLOCKS + "WallBlock");
        Class<?> blockClass = Class.forName(BLOCKS + "Block");
        Class<?> shapeClass = Class.forName("net.minecraft.world.phys.shapes.VoxelShape");
        Class<?> shapes = Class.forName("net.minecraft.world.phys.shapes.Shapes");
        Method box = blockClass.getMethod("box", double.class, double.class, double.class, double.class, double.class, double.class);
        Method or = shapes.getMethod("or", shapeClass, java.lang.reflect.Array.newInstance(shapeClass, 0).getClass());
        Method emptyShape = shapes.getMethod("empty");
        Field collision = field(wallClass, "collisionShapes");
        if (collision == null) {
            throw new IllegalStateException("no collisionShapes field in WallBlock");
        }
        Object post = box.invoke(null, 5.0, 0.0, 5.0, 11.0, 24.0, 11.0);
        Object north = box.invoke(null, 5.0, 0.0, 0.0, 11.0, 24.0, 11.0);
        Object south = box.invoke(null, 5.0, 0.0, 5.0, 11.0, 24.0, 16.0);
        Object west = box.invoke(null, 0.0, 0.0, 5.0, 11.0, 24.0, 11.0);
        Object east = box.invoke(null, 5.0, 0.0, 5.0, 16.0, 24.0, 11.0);
        Object noShapes = java.lang.reflect.Array.newInstance(shapeClass, 0);
        int walls = 0;
        for (Object block : (Iterable<?>) staticField("net.minecraft.core.registries.BuiltInRegistries", "BLOCK")) {
            if (!wallClass.isInstance(block)) continue;
            Map<Object, Object> byState = new java.util.HashMap<>();
            Object definition = block.getClass().getMethod("getStateDefinition").invoke(block);
            for (Object state : (Iterable<?>) definition.getClass().getMethod("getPossibleStates").invoke(definition)) {
                Object shape = emptyShape.invoke(null);
                String s = state.toString();
                if (s.contains("up=true")) shape = or.invoke(null, shape, single(shapeClass, post));
                if (!s.contains("north=none")) shape = or.invoke(null, shape, single(shapeClass, north));
                if (!s.contains("south=none")) shape = or.invoke(null, shape, single(shapeClass, south));
                if (!s.contains("west=none")) shape = or.invoke(null, shape, single(shapeClass, west));
                if (!s.contains("east=none")) shape = or.invoke(null, shape, single(shapeClass, east));
                byState.put(state, shape);
            }
            java.util.function.Function<Object, Object> lookup = byState::get;
            collision.set(block, lookup);
            walls++;
        }
        if (walls == 0) {
            throw new IllegalStateException("no wall blocks found");
        }
    }

    private static Object single(Class<?> shapeClass, Object shape) {
        Object a = java.lang.reflect.Array.newInstance(shapeClass, 1);
        java.lang.reflect.Array.set(a, 0, shape);
        return a;
    }

    /** The ladder keeps its four facing shapes in a static map (Direction to shape). */
    private void fixLadder() throws Exception {
        Class<?> ladder = Class.forName(BLOCKS + "LadderBlock");
        Map<?, ?> shapes = null;
        for (Field f : ladder.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) && Map.class.isAssignableFrom(f.getType())) {
                f.setAccessible(true);
                shapes = (Map<?, ?>) f.get(null);
                break;
            }
        }
        if (shapes == null || shapes.isEmpty()) {
            throw new IllegalStateException("no shape map in LadderBlock");
        }
        int done = 0;
        for (Map.Entry<?, ?> e : shapes.entrySet()) {
            double[] box = switch (String.valueOf(e.getKey()).toUpperCase(java.util.Locale.ROOT)) {
                case "EAST" -> new double[]{0.0, 0.0, 0.0, 0.125, 1.0, 1.0};
                case "WEST" -> new double[]{0.875, 0.0, 0.0, 1.0, 1.0, 1.0};
                case "SOUTH" -> new double[]{0.0, 0.0, 0.0, 1.0, 1.0, 0.125};
                case "NORTH" -> new double[]{0.0, 0.0, 0.875, 1.0, 1.0, 1.0};
                default -> null;
            };
            if (box != null) {
                setBox(e.getValue(), box);
                done++;
            }
        }
        if (done != 4) {
            throw new IllegalStateException("changed " + done + " of 4 ladder shapes");
        }
    }

    private static Object staticField(String className, String name) throws ReflectiveOperationException {
        Field f = Class.forName(className).getDeclaredField(name);
        f.setAccessible(true);
        return f.get(null);
    }

    private static Field field(Class<?> c, String name) {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try {
                Field f = k.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                // try the superclass
            }
        }
        return null;
    }

    private static Method method(Class<?> c, String... names) {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            for (String n : names) {
                try {
                    Method m = k.getDeclaredMethod(n);
                    m.setAccessible(true);
                    return m;
                } catch (NoSuchMethodException ignored) {
                    // next name
                }
            }
        }
        return null;
    }

    /**
     * An ArrayVoxelShape is three coordinate lists (x, y, z); a one-box shape has two values in each.
     * After changing them, Paper's cached data for the shape is thrown away and built again.
     */
    private static void setBox(Object shape, double... v) throws ReflectiveOperationException {
        if (!shape.getClass().getSimpleName().equals("ArrayVoxelShape")) {
            throw new IllegalStateException("unexpected shape type " + shape.getClass().getName());
        }
        Field[] lists = Arrays.stream(shape.getClass().getDeclaredFields())
                .filter(f -> f.getType().getSimpleName().equals("DoubleList")).toArray(Field[]::new);
        if (lists.length < 3) {
            throw new IllegalStateException("found " + lists.length + " coordinate lists in " + shape.getClass().getName());
        }
        Method wrap = Class.forName(lists[0].getType().getName().replace("DoubleList", "DoubleArrayList"))
                .getMethod("wrap", double[].class);
        for (int i = 0; i < 3; i++) {
            lists[i].setAccessible(true);
            lists[i].set(shape, wrap.invoke(null, (Object) new double[]{v[i], v[i + 3]}));
        }

        Class<?> voxelShape = shape.getClass().getSuperclass();
        Field inner = field(voxelShape, "shape");
        if (inner == null) {
            return;
        }
        Field cached = field(inner.getType(), "cachedShapeData");
        if (cached == null) {
            return; // not Paper: nothing cached
        }
        cached.set(inner.get(shape), null);
        Field empty = field(voxelShape, "isEmpty");
        if (empty != null) {
            empty.setBoolean(shape, true);
        }
        Method init = method(voxelShape, "initCache", "moonrise$initCache");
        if (init == null) {
            throw new IllegalStateException("no initCache in " + voxelShape.getName());
        }
        init.invoke(shape);
    }
}
