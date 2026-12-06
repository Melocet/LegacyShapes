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

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.SoundGroup;
import org.bukkit.block.Block;
import org.bukkit.block.BrewingStand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerExpChangeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.BrewerInventory;
import org.bukkit.inventory.EnchantingInventory;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.Vector;

import java.util.concurrent.ThreadLocalRandom;

/** Gameplay that changed after 1.8 and that old clients can't do on their own. Each part has a config switch. */
final class OldClientFeatures {

    private OldClientFeatures() {
    }

    // ------------------------------------------------------------------------------------- fire

    /**
     * Before 1.16 fire can't be aimed at: to put it out, the client hits the block under it (or next to
     * it), and the server used to put the fire out instead. Today's server breaks that block, which in
     * creative is instant. For those clients the hit goes to the fire again. The fire's removal is
     * checked like any block break, so plot protection still decides who may put it out.
     */
    static final class Fire implements Listener {
        @EventHandler(priority = EventPriority.LOW)
        public void onLeftClick(PlayerInteractEvent event) {
            if (event.getAction() != Action.LEFT_CLICK_BLOCK || event.getClickedBlock() == null) return;
            Player player = event.getPlayer();
            if (!Clients.olderThan(player, Clients.V1_16)) return;
            Block fire = event.getClickedBlock().getRelative(event.getBlockFace());
            if (fire.getType() != Material.FIRE && fire.getType() != Material.SOUL_FIRE) return;
            event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
            event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
            BlockBreakEvent check = new BlockBreakEvent(fire, player);
            check.setDropItems(false);
            if (!check.callEvent()) return;
            fire.setType(Material.AIR);
            fire.getWorld().playSound(fire.getLocation().toCenterLocation(), Sound.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 0.5f, 2.6f);
        }
    }

    // ------------------------------------------------------------------------------------ sounds

    /**
     * Since 1.9 the client plays these sounds itself, so the server no longer sends them: 1.8 and
     * older clients heard nothing when placing a block or picking up items and experience.
     */
    static final class Sounds implements Listener {
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onBlockPlace(BlockPlaceEvent event) {
            Player player = event.getPlayer();
            if (!Clients.olderThan(player, Clients.V1_9)) return;
            SoundGroup group = event.getBlockPlaced().getBlockData().getSoundGroup();
            player.playSound(event.getBlockPlaced().getLocation().toCenterLocation(), group.getPlaceSound(), SoundCategory.BLOCKS,
                    (group.getVolume() + 1.0f) / 2.0f, group.getPitch() * 0.8f);
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onItemPickup(EntityPickupItemEvent event) {
            if (!(event.getEntity() instanceof Player player)) return;
            ThreadLocalRandom r = ThreadLocalRandom.current();
            nearbyOld(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.2f, (float) ((r.nextDouble() - r.nextDouble()) * 0.7 + 1.0) * 2.0f);
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onExperiencePickup(PlayerExpChangeEvent event) {
            ThreadLocalRandom r = ThreadLocalRandom.current();
            nearbyOld(event.getPlayer().getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.1f, (float) (0.5 * ((r.nextDouble() - r.nextDouble()) * 0.7 + 1.8)));
        }

        /** Plays the sound for the 1.8 and older clients within 16 blocks. */
        private static void nearbyOld(Location at, Sound sound, float volume, float pitch) {
            for (Player p : at.getWorld().getPlayers()) {
                if (Clients.olderThan(p, Clients.V1_9) && p.getLocation().distanceSquared(at) < 16 * 16) {
                    p.playSound(at, sound, SoundCategory.PLAYERS, volume, pitch);
                }
            }
        }
    }

    // ----------------------------------------------------------------------------------- brewing

    /**
     * 1.9 brewing stands need blaze powder as fuel, in a slot 1.8 and older clients don't have:
     * right-clicking the stand with blaze powder puts it in (sneak: the whole stack), left-clicking
     * takes it back out.
     */
    static final class Brewing implements Listener {
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onInteract(PlayerInteractEvent event) {
            if (!event.hasBlock() || event.getClickedBlock().getType() != Material.BREWING_STAND) return;
            Player player = event.getPlayer();
            if (!Clients.olderThan(player, Clients.V1_9)) return;
            if (!(event.getClickedBlock().getState() instanceof BrewingStand stand)) return;
            BrewerInventory inventory = stand.getInventory();
            ItemStack held = event.getItem() == null ? new ItemStack(Material.AIR) : event.getItem();
            ItemStack fuel = inventory.getFuel() == null ? new ItemStack(Material.AIR) : inventory.getFuel();
            boolean heldPowder = held.getType() == Material.BLAZE_POWDER;
            if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
                if (!heldPowder) return;
                if (fuel.getType() != Material.AIR && !fuel.isSimilar(held)) return;
                if (fuel.getAmount() >= 64) return;
                int amount = player.isSneaking() ? Math.min(held.getAmount(), 64 - fuel.getAmount()) : 1;
                held = held.getAmount() == amount ? new ItemStack(Material.AIR) : held.asQuantity(held.getAmount() - amount);
                fuel = fuel.getType() == Material.AIR ? new ItemStack(Material.BLAZE_POWDER, amount) : fuel.asQuantity(fuel.getAmount() + amount);
            } else if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
                if (fuel.getType() != Material.BLAZE_POWDER) return;
                if (!heldPowder && held.getType() != Material.AIR) return;
                if (held.getAmount() >= 64) return;
                int amount = player.isSneaking() ? Math.min(fuel.getAmount(), 64 - held.getAmount()) : 1;
                fuel = fuel.getAmount() == amount ? new ItemStack(Material.AIR) : fuel.asQuantity(fuel.getAmount() - amount);
                held = held.getType() == Material.AIR ? new ItemStack(Material.BLAZE_POWDER, amount) : held.asQuantity(held.getAmount() + amount);
            } else {
                return;
            }
            inventory.setFuel(fuel);
            if (event.getHand() == EquipmentSlot.OFF_HAND) {
                player.getInventory().setItemInOffHand(held);
            } else {
                player.getInventory().setItemInMainHand(held);
            }
            event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
            event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
        }
    }

    // --------------------------------------------------------------------------------- enchanting

    /**
     * 1.8 enchanting costs lapis, in a slot 1.7 clients don't have: while the table is open, the
     * player's lapis (up to a stack) sits in that slot, and goes back to their inventory on close.
     */
    static final class Enchanting implements Listener {
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onOpen(InventoryOpenEvent event) {
            if (!(event.getInventory() instanceof EnchantingInventory table)) return;
            if (!(event.getPlayer() instanceof Player player) || !Clients.olderThan(player, Clients.V1_8)) return;
            ItemStack slot = table.getSecondary();
            if (slot != null && !slot.getType().isAir()) return;
            PlayerInventory inv = player.getInventory();
            int amount = 0;
            for (int i = 0; i < inv.getSize() && amount < 64; i++) {
                ItemStack item = inv.getItem(i);
                if (item == null || item.getType() != Material.LAPIS_LAZULI || item.hasItemMeta()) continue;
                int take = Math.min(item.getAmount(), 64 - amount);
                amount += take;
                inv.setItem(i, item.getAmount() == take ? null : item.asQuantity(item.getAmount() - take));
            }
            if (amount > 0) table.setSecondary(new ItemStack(Material.LAPIS_LAZULI, amount));
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onClose(InventoryCloseEvent event) {
            if (!(event.getInventory() instanceof EnchantingInventory table)) return;
            if (!(event.getPlayer() instanceof Player player) || !Clients.olderThan(player, Clients.V1_8)) return;
            ItemStack lapis = table.getSecondary();
            if (lapis == null || lapis.getType().isAir()) return;
            table.setSecondary(null);
            for (ItemStack left : player.getInventory().addItem(lapis).values()) {
                player.getWorld().dropItem(player.getLocation(), left);
            }
        }
    }

    // -------------------------------------------------------------------------------------- slime

    /** Slime blocks came in 1.8: 1.7 clients see another block and land flat, so the bounce is sent to them. */
    static final class SlimeBounce implements Listener {
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onMove(PlayerMoveEvent event) {
            Location to = event.getTo();
            double dy = to.getY() - event.getFrom().getY();
            if (dy > -0.11) return; // only when falling onto it
            Player player = event.getPlayer();
            if (!Clients.olderThan(player, Clients.V1_8) || player.isSneaking()) return;
            if (Math.floor(to.getY()) + 0.01 < to.getY()) return;
            if (to.clone().add(0, -0.1, 0).getBlock().getType() != Material.SLIME_BLOCK) return;
            Vector velocity = player.getVelocity();
            velocity.setY(-dy * 1.05);
            player.setVelocity(velocity);
        }
    }

    // ------------------------------------------------------------------------------------- elytra

    /** Elytra came in 1.9: while a 1.8 or older client glides, the server flies it the way a 1.9 client would. */
    static final class Elytra implements Listener {
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onMove(PlayerMoveEvent event) {
            Player player = event.getPlayer();
            if (!player.isGliding() || !Clients.olderThan(player, Clients.V1_9)) return;
            Vector direction = player.getLocation().getDirection();
            Vector velocity = player.getVelocity();
            double mx = velocity.getX(), my = velocity.getY(), mz = velocity.getZ();
            float pitch = player.getLocation().getPitch() * 0.017453292F;
            double dirH = Math.sqrt(direction.getX() * direction.getX() + direction.getZ() * direction.getZ());
            double speedH = Math.sqrt(mx * mx + mz * mz);
            float lift = (float) Math.cos(pitch);
            lift = (float) (lift * lift * Math.min(1.0D, direction.length() / 0.4D));
            my += -0.08D + lift * 0.06D;
            if (my < 0.0D && dirH > 0.0D) {
                double d = my * -0.1D * lift;
                my += d;
                mx += direction.getX() * d / dirH;
                mz += direction.getZ() * d / dirH;
            }
            if (pitch < 0.0F && dirH > 0.0D) {
                double climb = speedH * -Math.sin(pitch) * 0.04D;
                my += climb * 3.2D;
                mx -= direction.getX() * climb / dirH;
                mz -= direction.getZ() * climb / dirH;
            }
            if (dirH > 0.0D) {
                mx += (direction.getX() / dirH * speedH - mx) * 0.1D;
                mz += (direction.getZ() / dirH * speedH - mz) * 0.1D;
            }
            player.setVelocity(new Vector(mx * 0.9900000095367432D, my * 0.9800000190734863D, mz * 0.9900000095367432D));
        }
    }
}
