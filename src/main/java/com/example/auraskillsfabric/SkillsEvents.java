package com.example.auraskillsfabric;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Random;
import java.util.Set;

public final class SkillsEvents {
    private static final ThreadLocal<Boolean> IN_TREE_FELL = ThreadLocal.withInitial(() -> false);
    private static final ThreadLocal<Boolean> IN_CRIT_BONUS = ThreadLocal.withInitial(() -> false);
    private static final Random RNG = new Random();
    private static int tickCounter = 0;

    private SkillsEvents() {}

    public static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (handler.getPlayer() != null) {
                SkillsManager.applyAttributes(handler.getPlayer());
            }
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            if (handler.getPlayer() != null) {
                SkillBossBarManager.removePlayer(handler.getPlayer().getUUID());
            }
        });

        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            SkillsManager.applyAttributes(newPlayer);
        });

        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (world instanceof ServerLevel sl && player instanceof ServerPlayer sp && !sp.isCreative() && !sp.isSpectator()) {
                handleBlockBreak(sl, sp, pos, state);
            }
        });

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (source != null && source.getEntity() instanceof ServerPlayer sp) {
                boolean isRanged = source.getDirectEntity() != null && source.getDirectEntity() != sp;
                double xp = Math.max(4.0, Math.min(80.0, entity.getMaxHealth() * 0.4));
                SkillsManager.grantXp(sp, isRanged ? SkillType.ARCHERY : SkillType.FIGHTING, xp);
            }
        });

        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, damageTaken, blocked) -> {
            if (entity instanceof ServerPlayer defender && damageTaken > 0.5F) {
                double defXp = Math.min(35.0, damageTaken * 1.5);
                SkillsManager.grantXp(defender, SkillType.DEFENSE, defXp);
                double red = SkillsManager.get(defender.getUUID()).getToughnessReduction();
                if (red > 0.01 && defender.isAlive()) {
                    float healBack = (float) (damageTaken * red * 0.25);
                    if (healBack > 0.05F) {
                        defender.heal(healBack);
                    }
                }
            }

            if (!IN_CRIT_BONUS.get() && source != null && source.getEntity() instanceof ServerPlayer attacker && entity != attacker && entity.isAlive()) {
                boolean isRanged = source.getDirectEntity() != null && source.getDirectEntity() != attacker;
                SkillsManager.grantXp(attacker, isRanged ? SkillType.ARCHERY : SkillType.FIGHTING, Math.min(18.0, damageTaken * 0.8));

                PlayerSkillData pdata = SkillsManager.get(attacker.getUUID());
                if (RNG.nextDouble() < pdata.getCritChance() && entity.level() instanceof ServerLevel sl) {
                    float extraDmg = (float) (damageTaken * (pdata.getCritDamageMultiplier() - 1.0));
                    if (extraDmg > 0.2F) {
                        IN_CRIT_BONUS.set(true);
                        try {
                            entity.hurtServer(sl, source, extraDmg);
                            attacker.level().playSound(null, entity.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.7F, 1.25F);
                        } finally {
                            IN_CRIT_BONUS.remove();
                        }
                    }
                }
            }
        });

        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (!world.isClientSide() && player instanceof ServerPlayer sp) {
                ItemStack stack = sp.getItemInHand(hand);
                if (!stack.isEmpty()) {
                    if (stack.is(Items.POTION) || stack.is(Items.SPLASH_POTION) || stack.is(Items.LINGERING_POTION)) {
                        SkillsManager.grantXp(sp, SkillType.ALCHEMY, 6.0);
                    } else if (sp.isShiftKeyDown()) {
                        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
                        if (path.endsWith("_pickaxe") || path.endsWith("_drill")
                                || path.endsWith("_sledge_hammer") || path.endsWith("_vein_hammer")
                                || path.equals("war_pick")) {
                            SkillsManager.activateAbility(sp, "speed_mine");
                        } else if (path.endsWith("_axe") || path.endsWith("_chainsaw")
                                || path.endsWith("_broad_axe") || path.equals("minotaur_axe")
                                || path.endsWith("_kama")) {
                            SkillsManager.activateAbility(sp, "treecapitator");
                        } else if (path.endsWith("_sword") || path.equals("nanosaber")
                                || path.endsWith("_cleaver") || path.endsWith("_dagger")
                                || path.endsWith("_scythe") || path.equals("swasher")
                                || path.equals("melting_pan")) {
                            SkillsManager.activateAbility(sp, "lightning_blade");
                        } else if (stack.is(Items.SHIELD) || path.equals("battlesign")) {
                            SkillsManager.activateAbility(sp, "absorption");
                        }
                    }
                }
            }
            return InteractionResult.PASS;
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            tickCounter++;
            SkillBossBarManager.tick(server);
            GamblingSkillTracker.tick(server);

            if (tickCounter % 20 == 0) {
                for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
                    PlayerSkillData data = SkillsManager.get(sp.getUUID());
                    double maxMana = data.getMaxMana();
                    if (data.mana < maxMana) {
                        double regen = 0.5 + data.getStat("wisdom") * 0.08;
                        data.mana = Math.min(maxMana, data.mana + regen);
                    }

                    if (sp.isSprinting() && !sp.isCreative() && !sp.isSpectator()) {
                        // 持續走動／衝刺獲得敏捷經驗時靜默累積，不彈出頂部 Boss Bar 干擾視線（升級時仍會通知）
                        SkillsManager.grantXp(sp, SkillType.AGILITY, 0.45, false);
                    }

                    int fishNow = sp.getStats().getValue(Stats.CUSTOM.get(Stats.FISH_CAUGHT));
                    if (data.lastFishStat >= 0 && fishNow > data.lastFishStat) {
                        SkillsManager.grantXp(sp, SkillType.FISHING, (fishNow - data.lastFishStat) * 18.0);
                    }
                    data.lastFishStat = fishNow;

                    int enchNow = sp.getStats().getValue(Stats.CUSTOM.get(Stats.ENCHANT_ITEM));
                    if (data.lastEnchantStat >= 0 && enchNow > data.lastEnchantStat) {
                        SkillsManager.grantXp(sp, SkillType.ENCHANTING, (enchNow - data.lastEnchantStat) * 22.0);
                    }
                    data.lastEnchantStat = enchNow;

                    if (sp.isAlive() && sp.getHealth() < sp.getMaxHealth() && sp.getFoodData().getFoodLevel() >= 18) {
                        double regStat = data.getStat("regeneration");
                        if (regStat > 0.5) {
                            float healAmt = (float) Math.min(3.0, 0.25 + regStat * 0.04);
                            sp.heal(healAmt);
                        }
                    }
                }
            }

            if (tickCounter % 200 == 0) {
                SkillsManager.saveIfDirty();
            }
        });
    }

    private static void handleBlockBreak(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
        Block block = state.getBlock();
        Identifier id = BuiltInRegistries.BLOCK.getKey(block);
        String ns = id.getNamespace();
        String path = id.getPath();

        if (block instanceof CropBlock crop && crop.isMaxAge(state)) {
            SkillsManager.grantXp(player, SkillType.FARMING, 3.5);
            tryLuckBonusDrop(level, player, pos, state);
            return;
        }
        if (block instanceof NetherWartBlock && state.getValue(NetherWartBlock.AGE) >= 3) {
            SkillsManager.grantXp(player, SkillType.FARMING, 4.5);
            tryLuckBonusDrop(level, player, pos, state);
            return;
        }
        if ("melon".equals(path) || "pumpkin".equals(path) || "sugar_cane".equals(path) || "cocoa".equals(path)) {
            SkillsManager.grantXp(player, SkillType.FARMING, 2.5);
            tryLuckBonusDrop(level, player, pos, state);
            return;
        }

        if (state.is(BlockTags.LOGS)) {
            SkillsManager.grantXp(player, SkillType.FORAGING, 4.0);
            tryLuckBonusDrop(level, player, pos, state);
            PlayerSkillData data = SkillsManager.get(player.getUUID());
            if (!IN_TREE_FELL.get() && System.currentTimeMillis() < data.treecapitatorUntilMs) {
                fellConnectedLogs(level, player, pos);
            }
            return;
        }
        if (state.is(BlockTags.LEAVES)) {
            SkillsManager.grantXp(player, SkillType.FORAGING, 0.6);
            return;
        }

        String enchStr = player.getMainHandItem().getEnchantments().toString();
        boolean silk = enchStr.contains("silk_touch");

        if (("randomoredrop".equals(ns) || "techreborn".equals(ns) || "tconstruct_core".equals(ns)) && path.contains("ore")) {
            if (!silk) {
                double xp = path.contains("iridium") ? 50.0
                        : (path.contains("sheldonite") ? 42.0
                        : (path.contains("tungsten") ? 40.0
                        : (path.contains("cobalt") ? 35.0
                        : (path.contains("titanium") || path.contains("bauxite") ? 30.0
                        : (path.contains("ruby") || path.contains("sapphire") || path.contains("peridot") ? 20.0
                        : (path.contains("silver") || path.contains("galena") ? 16.0 : 10.0))))));
                SkillsManager.grantXp(player, SkillType.MINING, xp);
                tryLuckBonusDrop(level, player, pos, state);
            }
            return;
        }

        if (path.endsWith("_ore") || "ancient_debris".equals(path)) {
            if (!silk) {
                double xp = "ancient_debris".equals(path) ? 48.0
                        : (path.contains("diamond") || path.contains("emerald") ? 22.0
                        : (path.contains("gold") ? 12.0
                        : (path.contains("iron") ? 8.0
                        : (path.contains("lapis") || path.contains("quartz") ? 6.5
                        : (path.contains("copper") || path.contains("redstone") ? 5.0 : 4.0)))));
                SkillsManager.grantXp(player, SkillType.MINING, xp);
                tryLuckBonusDrop(level, player, pos, state);
            }
            return;
        }

        if (state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.BASE_STONE_NETHER)
                || "end_stone".equals(path) || "obsidian".equals(path) || "crying_obsidian".equals(path)) {
            SkillsManager.grantXp(player, SkillType.MINING, "obsidian".equals(path) ? 10.0 : 0.8);
            return;
        }

        if (state.is(BlockTags.DIRT) || state.is(BlockTags.SAND)
                || "gravel".equals(path) || "clay".equals(path)
                || "soul_sand".equals(path) || "soul_soil".equals(path)
                || "snow_block".equals(path) || "mud".equals(path)) {
            SkillsManager.grantXp(player, SkillType.EXCAVATION, 1.2);
            tryLuckBonusDrop(level, player, pos, state);
        }
    }

    private static void tryLuckBonusDrop(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
        double chance = SkillsManager.get(player.getUUID()).getLuckDoubleDropChance();
        if (chance <= 0.0 || RNG.nextDouble() >= chance) return;
        List<ItemStack> drops = Block.getDrops(state, level, pos, null, player, player.getMainHandItem());
        if (!drops.isEmpty()) {
            ItemStack bonus = drops.get(0).copy();
            bonus.setCount(1);
            Block.popResource(level, pos, bonus);
        }
    }

    private static void fellConnectedLogs(ServerLevel level, ServerPlayer player, BlockPos origin) {
        IN_TREE_FELL.set(true);
        try {
            Queue<BlockPos> queue = new ArrayDeque<>();
            Set<BlockPos> visited = new HashSet<>();
            queue.add(origin);
            visited.add(origin);
            int broken = 0;
            while (!queue.isEmpty() && broken < 48) {
                BlockPos cur = queue.poll();
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = 0; dy <= 1; dy++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            BlockPos next = cur.offset(dx, dy, dz);
                            if (visited.add(next) && level.getBlockState(next).is(BlockTags.LOGS)) {
                                level.destroyBlock(next, true, player);
                                broken++;
                                queue.add(next);
                            }
                        }
                    }
                }
            }
        } finally {
            IN_TREE_FELL.remove();
        }
    }

    /**
     * 供 Chopt 連鎖砍樹模組相容掛鉤呼叫：每次 Chopt 砍倒或削減樹幹方塊時，
     * 依實際破壞的原木數量發放伐木經驗、幸運雙倍掉落加成，並配合連鎖伐木主動技加速砍倒整棵樹。
     */
    public static void onChoptLogsFelled(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, int count) {
        if (level == null || player == null || count <= 0) return;
        if (player.isCreative() || player.isSpectator()) return;

        SkillsManager.grantXp(player, SkillType.FORAGING, 4.0 * count);

        if (state != null) {
            double chance = SkillsManager.get(player.getUUID()).getLuckDoubleDropChance();
            if (chance > 0.0) {
                int bonusCount = 0;
                for (int i = 0; i < count; i++) {
                    if (RNG.nextDouble() < chance) {
                        bonusCount++;
                    }
                }
                if (bonusCount > 0) {
                    List<ItemStack> drops = Block.getDrops(state, level, pos, null, player, player.getMainHandItem());
                    if (!drops.isEmpty()) {
                        ItemStack bonus = drops.get(0).copy();
                        bonus.setCount(bonusCount);
                        Block.popResource(level, pos, bonus);
                    }
                }
            }
        }

        PlayerSkillData data = SkillsManager.get(player.getUUID());
        if (!IN_TREE_FELL.get() && System.currentTimeMillis() < data.treecapitatorUntilMs && pos != null) {
            fellConnectedLogs(level, player, pos);
        }
    }
}
