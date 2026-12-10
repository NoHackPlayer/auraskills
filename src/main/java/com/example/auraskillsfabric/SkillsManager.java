package com.example.auraskillsfabric;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;

import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class SkillsManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type DATA_TYPE = new TypeToken<Map<String, PlayerSkillData>>() {}.getType();
    private static final Map<UUID, PlayerSkillData> PROFILES = new ConcurrentHashMap<>();

    private static final Identifier ATTR_STRENGTH = Identifier.fromNamespaceAndPath("auraskillsfabric", "strength_bonus");
    private static final Identifier ATTR_HEALTH = Identifier.fromNamespaceAndPath("auraskillsfabric", "health_bonus");
    private static final Identifier ATTR_SPEED = Identifier.fromNamespaceAndPath("auraskillsfabric", "speed_bonus");

    private static Path saveFile;
    private static volatile boolean dirty = false;

    private SkillsManager() {}

    public static synchronized void load(MinecraftServer server) {
        PROFILES.clear();
        if (server == null) return;
        saveFile = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("auraskills_fabric_v1.json");
        if (Files.exists(saveFile)) {
            try {
                String raw = Files.readString(saveFile, StandardCharsets.UTF_8);
                Map<String, PlayerSkillData> loaded = GSON.fromJson(raw, DATA_TYPE);
                if (loaded != null) {
                    loaded.forEach((k, v) -> {
                        try {
                            UUID uuid = UUID.fromString(k);
                            if (v != null) {
                                v.ensureDefaults();
                                PROFILES.put(uuid, v);
                            }
                        } catch (Exception ignored) {}
                    });
                }
            } catch (Exception ignored) {}
        }
        dirty = false;
    }

    public static synchronized void save() {
        if (saveFile == null) return;
        try {
            if (saveFile.getParent() != null) {
                Files.createDirectories(saveFile.getParent());
            }
            Map<String, PlayerSkillData> out = new LinkedHashMap<>();
            PROFILES.forEach((uuid, data) -> out.put(uuid.toString(), data));
            Files.writeString(saveFile, GSON.toJson(out), StandardCharsets.UTF_8);
            dirty = false;
        } catch (Exception ignored) {}
    }

    public static void saveIfDirty() {
        if (dirty) {
            save();
        }
    }

    public static PlayerSkillData get(UUID uuid) {
        return PROFILES.computeIfAbsent(uuid, k -> new PlayerSkillData());
    }

    public static void applyAttributes(ServerPlayer player) {
        if (player == null) return;
        PlayerSkillData data = get(player.getUUID());
        applyAttr(player.getAttribute(Attributes.ATTACK_DAMAGE), ATTR_STRENGTH, data.getStrengthBonusDamage(), AttributeModifier.Operation.ADD_VALUE);
        applyAttr(player.getAttribute(Attributes.MAX_HEALTH), ATTR_HEALTH, data.getHealthBonusHp(), AttributeModifier.Operation.ADD_VALUE);
        applyAttr(player.getAttribute(Attributes.MOVEMENT_SPEED), ATTR_SPEED, data.getSpeedBonusMultiplier(), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
    }

    private static void applyAttr(AttributeInstance inst, Identifier id, double val, AttributeModifier.Operation op) {
        if (inst == null) return;
        inst.removeModifier(id);
        if (val > 0.0001) {
            inst.addOrUpdateTransientModifier(new AttributeModifier(id, val, op));
        }
    }

    private static void giveOrDropItem(ServerPlayer player, ItemStack stack) {
        if (player == null || stack == null || stack.isEmpty()) return;
        ItemStack copy = stack.copy();
        if (!player.getInventory().add(copy) && !copy.isEmpty()) {
            net.minecraft.world.entity.item.ItemEntity dropEntity = new net.minecraft.world.entity.item.ItemEntity(
                    player.level(), player.getX(), player.getY() + 0.5, player.getZ(), copy
            );
            dropEntity.setPickUpDelay(0);
            player.level().addFreshEntity(dropEntity);
        }
    }

    private static Item resolveOptionalItem(String idStr, Item fallback) {
        Identifier id = Identifier.tryParse(idStr);
        if (id != null) {
            Item found = BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
            if (found != Items.AIR) return found;
        }
        return fallback;
    }

    public static void grantXp(ServerPlayer player, SkillType type, double baseXp) {
        grantXp(player, type, baseXp, true);
    }

    public static void grantXp(ServerPlayer player, SkillType type, double baseXp, boolean showBossBar) {
        if (player == null || type == null || baseXp <= 0.0) return;
        if (player.isCreative() || player.isSpectator()) return;

        PlayerSkillData data = get(player.getUUID());
        int maxLv = PlayerSkillData.getMaxLevel(type);
        int curLv = data.getLevel(type);
        if (curLv >= maxLv) return;

        double mult = 1.0 + data.getWisdomXpBonus();
        if (data.isBoostActive()) {
            mult *= 2.0;
        }
        double gained = baseXp * mult;
        double curXp = data.getXp(type) + gained;

        int newLv = curLv;
        boolean leveled = false;
        while (newLv < maxLv) {
            double req = PlayerSkillData.xpForNextLevel(type, newLv);
            if (curXp >= req) {
                curXp -= req;
                newLv++;
                leveled = true;
            } else {
                break;
            }
        }
        if (newLv >= maxLv) {
            curXp = 0.0;
        }

        data.setLevel(type, newLv);
        data.setXp(type, curXp);
        dirty = true;

        if (leveled) {
            applyAttributes(player);
            player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.9F, 1.15F);

            int effectiveCoinLv = Math.min(100, newLv);
            long coinReward = (effectiveCoinLv * 2L + 10L) * 100L;
            boolean paidCoins = ModEconomyBridge.addCents(player.getUUID(), coinReward);

            List<String> milestoneLines = new ArrayList<>();
            if (type == SkillType.GAMBLING && newLv > 100) {
                for (int lvStep = curLv + 1; lvStep <= newLv; lvStep++) {
                    if (lvStep > 100 && lvStep % 5 == 0) {
                        grantGamblingMilestoneReward(player, data, lvStep, milestoneLines);
                    }
                }
            }

            sendDetailedLevelUpChat(player, type, curLv, newLv, data, paidCoins ? coinReward : 0L, milestoneLines);
            SkillBossBarManager.showLevelUpBanner(player, type, newLv);
        } else if (showBossBar) {
            double reqNext = PlayerSkillData.xpForNextLevel(type, newLv);
            SkillBossBarManager.showXpProgress(player, type, newLv, curXp, reqNext, gained);
        }
    }

    /**
     * 超過 10% 免損上限（Lv.100）後，每 5 個等級發放一次平衡的里程碑獎勵（不過度 OP，兼顧實用與儀式感）：
     * - 永久被動：每 5 級 +0.25% 贏錢額外分紅（上限 +5.0% 於 Lv.200）
     * - 禮金與實用耗材（依 5 級階段輪替，直接發放至背包）
     */
    private static void grantGamblingMilestoneReward(ServerPlayer player, PlayerSkillData data, int milestoneLv, List<String> outLines) {
        int tier = (milestoneLv - 100) / 5; // 1 (Lv.105) .. 20 (Lv.200)
        double divPct = data.getGamblingWinDividendBonus() * 100.0;

        // 固定小額里程碑禮金：$2,500 金幣（平衡紅包，不造成通膨）
        long bonusCoinsCents = 250_000L;
        boolean paidBonus = ModEconomyBridge.addCents(player.getUUID(), bonusCoinsCents);

        int cycle = (tier - 1) % 4;
        String giftDesc;
        switch (cycle) {
            case 0 -> {
                // 階段 1 (Lv.105, 125, 145, 165, 185)：免費延長 20 分鐘雙倍經驗 + 金蘋果 x4
                long base = Math.max(System.currentTimeMillis(), data.xpBoostUntilMs);
                data.xpBoostUntilMs = base + 20 * 60_000L;
                giveOrDropItem(player, new ItemStack(Items.GOLDEN_APPLE, 4));
                giftDesc = "免費 20 分鐘雙倍技能經驗 ＋ 金蘋果 x4";
            }
            case 1 -> {
                // 階段 2 (Lv.110, 130, 150, 170, 190)：稀有礦物碎片小禮包（鎢碎片 x2 + 鈦碎片 x4，若未載入則發鑽石 x2）
                Item tungstenShard = resolveOptionalItem("randomoredrop:tungsten_shard", Items.AIR);
                Item titaniumShard = resolveOptionalItem("randomoredrop:titanium_shard", Items.AIR);
                if (tungstenShard != Items.AIR && titaniumShard != Items.AIR) {
                    giveOrDropItem(player, new ItemStack(tungstenShard, 2));
                    giveOrDropItem(player, new ItemStack(titaniumShard, 4));
                    giftDesc = "鎢礦碎片 x2 ＋ 鈦礦碎片 x4";
                } else {
                    giveOrDropItem(player, new ItemStack(Items.DIAMOND, 2));
                    giftDesc = "鑽石 x2";
                }
            }
            case 2 -> {
                // 階段 3 (Lv.115, 135, 155, 175, 195)：經驗之瓶 x16 ＋ 賭場特調香檳 x2（或金蘿蔔 x16）
                giveOrDropItem(player, new ItemStack(Items.EXPERIENCE_BOTTLE, 16));
                Item royalChampagne = resolveOptionalItem("grandcasino:drink_royal_champagne", Items.AIR);
                if (royalChampagne != Items.AIR) {
                    giveOrDropItem(player, new ItemStack(royalChampagne, 2));
                    giftDesc = "經驗之瓶 x16 ＋ 皇家香檳 x2";
                } else {
                    giveOrDropItem(player, new ItemStack(Items.GOLDEN_CARROT, 16));
                    giftDesc = "經驗之瓶 x16 ＋ 金蘿蔔 x16";
                }
            }
            default -> {
                // 階段 4 (Lv.120, 140, 160, 180, 200)：不死圖騰 x1 ＋ 獄髓碎片 x1
                giveOrDropItem(player, new ItemStack(Items.TOTEM_OF_UNDYING, 1));
                giveOrDropItem(player, new ItemStack(Items.NETHERITE_SCRAP, 1));
                giftDesc = "不死圖騰 x1 ＋ 獄髓碎片 x1";
            }
        }

        String coinPart = paidBonus ? " ＋ 禮金 $2,500 金幣" : "";
        outLines.add(String.format(Locale.ROOT,
                "§6★ [Lv.%d 每 5 級里程碑獎勵] §f贏錢額外分紅提升至 §a+%.2f%% §7(+0.25%%) §f｜禮包：§e%s%s",
                milestoneLv, divPct, giftDesc, coinPart));
    }

    /**
     * 升級時在聊天室對該玩家詳細通知本次升級所帶來的全部屬性與被動提升！
     */
    private static void sendDetailedLevelUpChat(ServerPlayer player, SkillType type, int oldLv, int newLv, PlayerSkillData data, long coinRewardCents, List<String> milestoneLines) {
        int maxLv = PlayerSkillData.getMaxLevel(type);
        player.sendSystemMessage(Component.literal("§6§l========================================"));
        MutableComponent header = Component.literal("§a§l▲ [技能升級] §f你的 ")
                .append(Component.translatable(type.langKey()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD))
                .append(Component.literal(" §f從 §7Lv." + oldLv + " §f升至 §e§lLv." + newLv + "§f！"));
        player.sendSystemMessage(header);

        List<String> upgrades = new ArrayList<>();
        if (type == SkillType.GAMBLING) {
            double shieldPct = data.getGamblingLossRefundChance() * 100.0;
            double divPct = data.getGamblingWinDividendBonus() * 100.0;
            double luckPct = data.getLuckDoubleDropChance() * 100.0;
            if (newLv <= 100) {
                upgrades.add(String.format(Locale.ROOT, "§d• 賭博輸錢免損機率：§a%.1f%% §7(每級 +0.1%%，Lv.100 滿 10.0%%)", shieldPct));
            } else {
                int nextMilestone = ((newLv / 5) + 1) * 5;
                upgrades.add(String.format(Locale.ROOT, "§d• 賭博輸錢免損機率：§a%.1f%% §7(已達 10.0%% 上限)", shieldPct));
                upgrades.add(String.format(Locale.ROOT, "§6• 賭神贏錢分紅：§a+%.2f%% §7(超過 10%% 後每 5 級 +0.25%%，下個獎勵在 Lv.%d)",
                        divPct, Math.min(maxLv, nextMilestone)));
            }
            upgrades.add(String.format(Locale.ROOT, "§e• 幸運雙倍掉落率：§a%.2f%%", luckPct));
        } else {
            addStatLine(upgrades, type.primaryStat, data);
            if (!type.secondaryStat.equals(type.primaryStat)) {
                addStatLine(upgrades, type.secondaryStat, data);
            }
        }

        for (String line : upgrades) {
            player.sendSystemMessage(Component.literal("  " + line));
        }

        for (String mLine : milestoneLines) {
            player.sendSystemMessage(Component.literal("  " + mLine));
        }

        if (coinRewardCents > 0L) {
            player.sendSystemMessage(Component.literal("  §6• 升級金幣獎勵：§e+$" + ModEconomyBridge.formatCents(coinRewardCents) + " 金幣"));
        }
        if (newLv < maxLv) {
            double nextReq = PlayerSkillData.xpForNextLevel(type, newLv);
            player.sendSystemMessage(Component.literal(String.format(Locale.ROOT, "  §7• 下一級所需經驗：%.0f XP", nextReq)));
        }
        player.sendSystemMessage(Component.literal("§6§l========================================"));
    }

    private static void addStatLine(List<String> out, String statId, PlayerSkillData data) {
        switch (statId) {
            case "strength" -> out.add(String.format(Locale.ROOT, "§c• 力量（近戰攻擊力）：§a+%.2f 點傷害", data.getStrengthBonusDamage()));
            case "health" -> out.add(String.format(Locale.ROOT, "§c• 生命（最大血量上限）：§a+%.1f HP", data.getHealthBonusHp()));
            case "regeneration" -> out.add(String.format(Locale.ROOT, "§a• 回復（自然回血效率）：§a%.1f 點", data.getStat("regeneration")));
            case "luck" -> out.add(String.format(Locale.ROOT, "§e• 幸運（雙倍掉落機率）：§a%.2f%%", data.getLuckDoubleDropChance() * 100.0));
            case "wisdom" -> out.add(String.format(Locale.ROOT, "§b• 智慧（全技能經驗加成）：§a+%.1f%% §7| §b魔力上限：§f%.0f MP", data.getWisdomXpBonus() * 100.0, data.getMaxMana()));
            case "toughness" -> out.add(String.format(Locale.ROOT, "§7• 堅韌（物理與魔法減傷）：§a-%.2f%% 受到傷害", data.getToughnessReduction() * 100.0));
            case "crit_chance" -> out.add(String.format(Locale.ROOT, "§6• 暴擊機率：§a%.1f%%", data.getCritChance() * 100.0));
            case "crit_damage" -> out.add(String.format(Locale.ROOT, "§6• 暴擊傷害倍率：§a%.0f%%", data.getCritDamageMultiplier() * 100.0));
            case "speed" -> out.add(String.format(Locale.ROOT, "§b• 敏捷（移動速度加成）：§a+%.1f%%", data.getSpeedBonusMultiplier() * 100.0));
            case "loss_shield" -> out.add(String.format(Locale.ROOT, "§d• 賭博輸錢免損機率：§a%.1f%%", data.getGamblingLossRefundChance() * 100.0));
            default -> {}
        }
    }

    public static String activateAbility(ServerPlayer player, String abilityId) {
        if (player == null || abilityId == null) return "";
        PlayerSkillData data = get(player.getUUID());
        int cd = data.getCooldownRemainingSec(abilityId);
        if (cd > 0) {
            player.sendSystemMessage(Component.translatable("msg.auraskillsfabric.ability_cd", cd).withStyle(ChatFormatting.RED));
            return "msg.auraskillsfabric.ability_cd";
        }

        double cost = switch (abilityId) {
            case "speed_mine" -> 25.0;
            case "treecapitator" -> 30.0;
            case "lightning_blade" -> 30.0;
            case "absorption" -> 25.0;
            default -> 0.0;
        };
        if (cost <= 0.0) return "";

        if (data.mana < cost) {
            player.sendSystemMessage(Component.translatable("msg.auraskillsfabric.no_mana", (int) cost, (int) Math.floor(data.mana)).withStyle(ChatFormatting.AQUA));
            return "msg.auraskillsfabric.no_mana";
        }

        data.mana -= cost;
        data.cooldownUntilMs.put(abilityId, System.currentTimeMillis() + 30_000L);
        dirty = true;

        int durTicks = 200; // 10 seconds
        switch (abilityId) {
            case "speed_mine" -> {
                int lv = data.getLevel(SkillType.MINING);
                player.addEffect(new MobEffectInstance(MobEffects.HASTE, durTicks + lv * 2, 1));
            }
            case "treecapitator" -> {
                int lv = data.getLevel(SkillType.FORAGING);
                data.treecapitatorUntilMs = System.currentTimeMillis() + 8000L + lv * 100L;
            }
            case "lightning_blade" -> {
                int lv = data.getLevel(SkillType.FIGHTING);
                player.addEffect(new MobEffectInstance(MobEffects.STRENGTH, durTicks + lv * 2, 1));
                player.addEffect(new MobEffectInstance(MobEffects.SPEED, durTicks + lv * 2, 0));
            }
            case "absorption" -> {
                int lv = data.getLevel(SkillType.DEFENSE);
                player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, durTicks + lv * 2, 1));
                player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, durTicks + lv * 2, 0));
            }
        }

        player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.2F);
        Component abName = Component.translatable("ability.auraskillsfabric." + abilityId);
        player.sendSystemMessage(Component.translatable("msg.auraskillsfabric.ability_used", abName).withStyle(ChatFormatting.AQUA));
        return "msg.auraskillsfabric.ability_used";
    }

    public static String buyXpBoost(ServerPlayer player) {
        if (!ModEconomyBridge.isAvailable()) {
            return "msg.auraskillsfabric.no_economy";
        }
        if (!ModEconomyBridge.spendCents(player.getUUID(), 120_000L)) {
            return "msg.auraskillsfabric.not_enough_coins";
        }
        PlayerSkillData data = get(player.getUUID());
        long base = Math.max(System.currentTimeMillis(), data.xpBoostUntilMs);
        data.xpBoostUntilMs = base + 600_000L;
        dirty = true;
        player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0F, 1.3F);
        return "msg.auraskillsfabric.boost_bought";
    }

    public static String buyManaRefill(ServerPlayer player) {
        PlayerSkillData data = get(player.getUUID());
        if (data.mana >= data.getMaxMana() - 0.5) {
            return "msg.auraskillsfabric.mana_full";
        }
        if (!ModEconomyBridge.isAvailable()) {
            return "msg.auraskillsfabric.no_economy";
        }
        if (!ModEconomyBridge.spendCents(player.getUUID(), 15_000L)) {
            return "msg.auraskillsfabric.not_enough_coins";
        }
        data.mana = data.getMaxMana();
        dirty = true;
        player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8F, 1.4F);
        return "msg.auraskillsfabric.mana_refilled";
    }
}
