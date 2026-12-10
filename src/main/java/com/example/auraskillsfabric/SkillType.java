package com.example.auraskillsfabric;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

public enum SkillType {
    FARMING("farming", Items.WHEAT, 0xFF4ADE80, "health", "regeneration"),
    FORAGING("foraging", Items.OAK_LOG, 0xFF86EFAC, "strength", "toughness"),
    MINING("mining", Items.DIAMOND_PICKAXE, 0xFF38BDF8, "luck", "toughness"),
    FISHING("fishing", Items.FISHING_ROD, 0xFF60A5FA, "luck", "wisdom"),
    EXCAVATION("excavation", Items.DIAMOND_SHOVEL, 0xFFFBBF24, "luck", "speed"),
    ARCHERY("archery", Items.BOW, 0xFFF97316, "crit_chance", "speed"),
    DEFENSE("defense", Items.SHIELD, 0xFF94A3B8, "toughness", "health"),
    FIGHTING("fighting", Items.DIAMOND_SWORD, 0xFFF87171, "strength", "crit_damage"),
    AGILITY("agility", Items.FEATHER, 0xFF2DD4BF, "speed", "regeneration"),
    ALCHEMY("alchemy", Items.BREWING_STAND, 0xFFC084FC, "wisdom", "regeneration"),
    ENCHANTING("enchanting", Items.ENCHANTING_TABLE, 0xFFA78BFA, "wisdom", "crit_chance"),
    GAMBLING("gambling", Items.GOLD_INGOT, 0xFFFFC145, "loss_shield", "luck");

    public final String id;
    public final Item icon;
    public final int accentColor;
    public final String primaryStat;
    public final String secondaryStat;

    SkillType(String id, Item icon, int accentColor, String primaryStat, String secondaryStat) {
        this.id = id;
        this.icon = icon;
        this.accentColor = accentColor;
        this.primaryStat = primaryStat;
        this.secondaryStat = secondaryStat;
    }

    public String langKey() {
        return "skill.auraskillsfabric." + this.id;
    }

    public static SkillType fromId(String id) {
        if (id == null) return null;
        for (SkillType s : values()) {
            if (s.id.equalsIgnoreCase(id)) return s;
        }
        return null;
    }
}
