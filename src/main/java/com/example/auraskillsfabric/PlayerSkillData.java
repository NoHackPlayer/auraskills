package com.example.auraskillsfabric;

import java.util.HashMap;
import java.util.Map;

public class PlayerSkillData {
    public Map<String, Integer> levels = new HashMap<>();
    public Map<String, Double> xp = new HashMap<>();
    public double mana = 20.0;
    public long xpBoostUntilMs = 0L;
    public Map<String, Long> cooldownUntilMs = new HashMap<>();
    public long treecapitatorUntilMs = 0L;
    public int lastFishStat = -1;
    public int lastEnchantStat = -1;

    public PlayerSkillData() {
        ensureDefaults();
    }

    public static int getMaxLevel(SkillType type) {
        return (type == SkillType.GAMBLING) ? 200 : 100;
    }

    public void ensureDefaults() {
        if (levels == null) levels = new HashMap<>();
        if (xp == null) xp = new HashMap<>();
        if (cooldownUntilMs == null) cooldownUntilMs = new HashMap<>();
        for (SkillType st : SkillType.values()) {
            levels.putIfAbsent(st.id, 0);
            xp.putIfAbsent(st.id, 0.0);
        }
        if (mana < 0.0) mana = 0.0;
    }

    public int getLevel(SkillType type) {
        ensureDefaults();
        int maxLv = getMaxLevel(type);
        return Math.max(0, Math.min(maxLv, levels.getOrDefault(type.id, 0)));
    }

    public void setLevel(SkillType type, int lv) {
        ensureDefaults();
        int maxLv = getMaxLevel(type);
        levels.put(type.id, Math.max(0, Math.min(maxLv, lv)));
    }

    public double getXp(SkillType type) {
        ensureDefaults();
        return Math.max(0.0, xp.getOrDefault(type.id, 0.0));
    }

    public void setXp(SkillType type, double val) {
        ensureDefaults();
        xp.put(type.id, Math.max(0.0, val));
    }

    public static double xpForNextLevel(int currentLevel) {
        int lv = Math.max(0, currentLevel);
        return Math.round(150.0 * Math.pow(lv + 1, 1.55));
    }

    /**
     * 賭博技能專用升級曲線（避免升級太快）：
     * - Lv.0..99：600 * (lv + 1)^1.65（每級 0.1% 輸錢免損，Lv.100 達到 10.0% 上限）
     * - Lv.100..199：每級約 1,200,000 + (lv - 100) * 60,000 XP，每 5 級領取一次平衡里程碑獎勵
     */
    public static double xpForNextLevel(SkillType type, int currentLevel) {
        if (type == SkillType.GAMBLING) {
            int lv = Math.max(0, currentLevel);
            if (lv >= 100) {
                return Math.round(1_200_000.0 + (lv - 100) * 60_000.0);
            }
            return Math.round(600.0 * Math.pow(lv + 1, 1.65));
        }
        return xpForNextLevel(currentLevel);
    }

    public double getStat(String statId) {
        double total = 0.0;
        for (SkillType st : SkillType.values()) {
            // 超過 100 級的額外等級不疊加基礎 RPG 屬性，防止後期屬性過強
            int lv = Math.min(100, getLevel(st));
            if (lv <= 0) continue;
            if (statId.equals(st.primaryStat)) {
                total += lv * 1.0;
            }
            if (statId.equals(st.secondaryStat)) {
                total += lv * 0.5;
            }
        }
        return total;
    }

    public double getMaxMana() {
        return 20.0 + getStat("wisdom") * 2.0;
    }

    public double getStrengthBonusDamage() {
        return Math.min(40.0, getStat("strength") * 0.15);
    }

    public double getHealthBonusHp() {
        return Math.min(40.0, getStat("health") * 0.4);
    }

    public double getSpeedBonusMultiplier() {
        return Math.min(0.45, getStat("speed") * 0.004);
    }

    public double getToughnessReduction() {
        return Math.min(0.45, getStat("toughness") * 0.0015);
    }

    public double getLuckDoubleDropChance() {
        return Math.min(0.45, getStat("luck") * 0.0015);
    }

    public double getWisdomXpBonus() {
        return getStat("wisdom") * 0.005;
    }

    public double getCritChance() {
        return Math.min(0.45, getStat("crit_chance") * 0.003);
    }

    public double getCritDamageMultiplier() {
        return 1.35 + getStat("crit_damage") * 0.006;
    }

    /**
     * 賭博技能輸錢免損機率：每升 1 級 +0.1%（0.001），Lv.100 達到 10.0% 上限後不再往上疊加
     */
    public double getGamblingLossRefundChance() {
        int lv = getLevel(SkillType.GAMBLING);
        return Math.min(0.10, lv * 0.001);
    }

    /**
     * 超過 10%（Lv.100）後，每升 5 個等級解鎖 +0.25% 贏錢額外分紅（上限 +5.0% 於 Lv.200），平衡不破格
     */
    public double getGamblingWinDividendBonus() {
        int lv = getLevel(SkillType.GAMBLING);
        if (lv <= 100) return 0.0;
        int tiers = (lv - 100) / 5;
        return Math.min(0.05, tiers * 0.0025);
    }

    public boolean isBoostActive() {
        return System.currentTimeMillis() < xpBoostUntilMs;
    }

    public int getBoostRemainingSec() {
        long rem = xpBoostUntilMs - System.currentTimeMillis();
        return rem > 0 ? (int) (rem / 1000L) : 0;
    }

    public int getCooldownRemainingSec(String abilityId) {
        long until = cooldownUntilMs.getOrDefault(abilityId, 0L);
        long rem = until - System.currentTimeMillis();
        return rem > 0 ? (int) ((rem + 999L) / 1000L) : 0;
    }
}
