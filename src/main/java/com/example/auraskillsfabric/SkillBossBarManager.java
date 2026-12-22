package com.example.auraskillsfabric;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 玩家獲得技能經驗時，在畫面頂端顯示即時 Boss Bar 進度 UI，並在停止獲取經驗 4 秒後自動淡出清除。
 */
public final class SkillBossBarManager {
    private static final Map<UUID, BarHolder> PLAYER_BARS = new ConcurrentHashMap<>();
    private static final int DISPLAY_TICKS = 80; // 4 秒

    private static final class BarHolder {
        final ServerBossEvent bar;
        int ticksLeft;

        BarHolder(ServerBossEvent bar, int ticksLeft) {
            this.bar = bar;
            this.ticksLeft = ticksLeft;
        }
    }

    private SkillBossBarManager() {}

    private static BossEvent.BossBarColor colorForSkill(SkillType type) {
        return switch (type) {
            case FARMING, FORAGING -> BossEvent.BossBarColor.GREEN;
            case MINING, FISHING, AGILITY -> BossEvent.BossBarColor.BLUE;
            case FIGHTING, ARCHERY -> BossEvent.BossBarColor.RED;
            case ALCHEMY, ENCHANTING -> BossEvent.BossBarColor.PURPLE;
            case EXCAVATION, GAMBLING -> BossEvent.BossBarColor.YELLOW;
            case DEFENSE -> BossEvent.BossBarColor.WHITE;
        };
    }

    public static void showXpProgress(ServerPlayer player, SkillType type, int level, double curXp, double reqXp, double gainedXp) {
        if (player == null || type == null) return;
        double safeReq = Math.max(1.0, reqXp);
        int maxLv = PlayerSkillData.getMaxLevel(type);
        float progress = (level >= maxLv) ? 1.0F : (float) Math.max(0.0, Math.min(1.0, curXp / safeReq));
        int pct = Math.round(progress * 100.0F);

        MutableComponent title = Component.literal("§6§l[")
                .append(Component.translatable(type.langKey()).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
                .append(Component.literal(String.format(Locale.ROOT, " §fLv.%d§6§l] ", level)))
                .append(Component.literal(String.format(Locale.ROOT, "§a+%.1f XP ", gainedXp)))
                .append(Component.literal(level >= maxLv
                        ? "§d(MAX)"
                        : String.format(Locale.ROOT, "§7| §e%.0f / %.0f XP §b(%d%%)", curXp, safeReq, pct)));

        BossEvent.BossBarColor barColor = colorForSkill(type);
        UUID uuid = player.getUUID();
        PLAYER_BARS.compute(uuid, (k, existing) -> {
            if (existing == null) {
                ServerBossEvent bar = new ServerBossEvent(UUID.randomUUID(), title, barColor, BossEvent.BossBarOverlay.PROGRESS);
                bar.setProgress(progress);
                bar.addPlayer(player);
                return new BarHolder(bar, DISPLAY_TICKS);
            }
            existing.bar.setName(title);
            existing.bar.setColor(barColor);
            existing.bar.setOverlay(BossEvent.BossBarOverlay.PROGRESS);
            existing.bar.setProgress(progress);
            if (!existing.bar.getPlayers().contains(player)) {
                existing.bar.addPlayer(player);
            }
            existing.ticksLeft = DISPLAY_TICKS;
            return existing;
        });
    }

    public static void showLevelUpBanner(ServerPlayer player, SkillType type, int newLevel) {
        if (player == null || type == null) return;
        String prefix = LangHelper.pick(player, "§a§l▲ 技能升級！", "§a§l▲ 技能升级！", "§a§l▲ Skill Level Up! ");
        String suffix = LangHelper.pick(player,
                " §e升至 §f§lLv." + newLevel + " §7(詳情已發送至聊天室)",
                " §e升至 §f§lLv." + newLevel + " §7(详情已发送至聊天室)",
                " §e-> §f§lLv." + newLevel + " §7(Check chat for details)");
        MutableComponent title = Component.literal(prefix)
                .append(Component.translatable(type.langKey()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD))
                .append(Component.literal(suffix));

        UUID uuid = player.getUUID();
        PLAYER_BARS.compute(uuid, (k, existing) -> {
            if (existing == null) {
                ServerBossEvent bar = new ServerBossEvent(UUID.randomUUID(), title, BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.NOTCHED_10);
                bar.setProgress(1.0F);
                bar.addPlayer(player);
                return new BarHolder(bar, DISPLAY_TICKS + 40);
            }
            existing.bar.setName(title);
            existing.bar.setColor(BossEvent.BossBarColor.GREEN);
            existing.bar.setOverlay(BossEvent.BossBarOverlay.NOTCHED_10);
            existing.bar.setProgress(1.0F);
            if (!existing.bar.getPlayers().contains(player)) {
                existing.bar.addPlayer(player);
            }
            existing.ticksLeft = DISPLAY_TICKS + 40;
            return existing;
        });
    }

    public static void tick(MinecraftServer server) {
        if (PLAYER_BARS.isEmpty()) return;
        PLAYER_BARS.entrySet().removeIf(entry -> {
            BarHolder holder = entry.getValue();
            holder.ticksLeft--;
            if (holder.ticksLeft <= 0) {
                holder.bar.removeAllPlayers();
                return true;
            }
            return false;
        });
    }

    public static void removePlayer(UUID uuid) {
        if (uuid == null) return;
        BarHolder holder = PLAYER_BARS.remove(uuid);
        if (holder != null) {
            holder.bar.removeAllPlayers();
        }
    }

    public static void clearAll() {
        for (BarHolder holder : PLAYER_BARS.values()) {
            holder.bar.removeAllPlayers();
        }
        PLAYER_BARS.clear();
    }
}
