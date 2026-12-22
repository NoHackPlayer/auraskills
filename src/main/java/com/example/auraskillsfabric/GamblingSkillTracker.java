package com.example.auraskillsfabric;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 賭博與開箱技能追蹤器（接軌 RandomOreDrop 開箱/升級台/股票 與 GrandCasino 輪盤/百家樂/賽馬/老虎機/21點）：
 * 1. 玩家賭博或開箱「淨贏得金額」時，按贏得的淨利潤發放賭博技能經驗（節制曲線，避免升級太快）。
 * 2. Lv.1~100：每升 1 級 +0.1% 輸錢免損機率（Lv.100 達到 10.0% 上限）。
 * 3. 超過 10%（Lv.100）後：每升 5 級額外解鎖 +0.25% 淨贏分紅（上限 +5.0%）與實物／禮金里程碑獎勵。
 */
public final class GamblingSkillTracker {
    private static final ThreadLocal<Integer> INTERNAL_TX_SUPPRESS = ThreadLocal.withInitial(() -> 0);
    private static volatile MinecraftServer serverRef;

    private static final class WagerWindow {
        long startTick;
        long totalSpentCents;
        long totalWonCents;
        boolean settled;
    }

    private static final Map<UUID, WagerWindow> WINDOWS = new ConcurrentHashMap<>();

    private GamblingSkillTracker() {}

    public static void bindServer(MinecraftServer server) {
        serverRef = server;
    }

    public static void clear() {
        WINDOWS.clear();
    }

    public static boolean isInternalTxSuppressed() {
        return INTERNAL_TX_SUPPRESS.get() > 0;
    }

    private static void pushSuppress() {
        INTERNAL_TX_SUPPRESS.set(INTERNAL_TX_SUPPRESS.get() + 1);
    }

    private static void popSuppress() {
        int d = INTERNAL_TX_SUPPRESS.get();
        if (d <= 1) INTERNAL_TX_SUPPRESS.remove();
        else INTERNAL_TX_SUPPRESS.set(d - 1);
    }

    public static void onCoinsSpent(UUID uuid, long spentCents) {
        if (uuid == null || spentCents <= 0L || isInternalTxSuppressed()) return;
        MinecraftServer srv = serverRef;
        if (srv == null) return;
        ServerPlayer player = srv.getPlayerList().getPlayer(uuid);
        if (player == null || player.isCreative() || player.isSpectator()) return;

        if (isNonGamblingTransaction()) return;

        long nowTick = srv.getTickCount();
        WagerWindow win = WINDOWS.get(uuid);
        if (win == null || win.settled || (nowTick - win.startTick) > 600L) {
            win = new WagerWindow();
            win.startTick = nowTick;
            WINDOWS.put(uuid, win);
        }
        win.totalSpentCents += spentCents;
    }

    public static void onCoinsWon(UUID uuid, long wonCents) {
        if (uuid == null || wonCents <= 0L || isInternalTxSuppressed()) return;
        MinecraftServer srv = serverRef;
        if (srv == null) return;
        ServerPlayer player = srv.getPlayerList().getPlayer(uuid);
        if (player == null || player.isCreative() || player.isSpectator()) return;

        if (isNonGamblingTransaction()) return;

        WagerWindow win = WINDOWS.get(uuid);
        if (win != null && !win.settled) {
            win.totalWonCents += wonCents;
            long netWon = win.totalWonCents - win.totalSpentCents;
            if (netWon > 0L) {
                win.settled = true;
                settleNetWin(player, netWon);
            }
        } else {
            // 獨立派彩事件（例如賽馬開獎或延遲派彩）
            settleNetWin(player, wonCents);
        }
    }

    public static void tick(MinecraftServer server) {
        if (server == null || WINDOWS.isEmpty()) return;
        long nowTick = server.getTickCount();

        WINDOWS.entrySet().removeIf(entry -> {
            UUID uuid = entry.getKey();
            WagerWindow win = entry.getValue();
            if (win.settled) return true;

            if (nowTick - win.startTick < 40L) {
                return false;
            }

            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null) return true;

            long netDiff = win.totalWonCents - win.totalSpentCents;
            if (netDiff > 0L) {
                settleNetWin(player, netDiff);
            } else if (netDiff < 0L) {
                long lostCents = -netDiff;
                tryPreventLoss(player, lostCents);
                double wagerCoins = win.totalSpentCents / 100.0;
                if (wagerCoins >= 1.0) {
                    double playXp = Math.min(25.0, wagerCoins * 0.15);
                    if (playXp >= 0.5) {
                        SkillsManager.grantXp(player, SkillType.GAMBLING, playXp);
                    }
                }
            }
            return true;
        });
    }

    private static void settleNetWin(ServerPlayer player, long netWonCents) {
        double netWonCoins = netWonCents / 100.0;
        if (netWonCoins < 1.0) return;

        // 1. 超過 Lv.100（10%免損）後，每 5 級解鎖 +0.25% 淨贏分紅（最高 +5.0%，單次分紅上限 $500 防止異常巨額洗錢）
        PlayerSkillData data = SkillsManager.get(player.getUUID());
        double divRate = data.getGamblingWinDividendBonus();
        if (divRate > 0.0) {
            long bonusCents = Math.min(50_000L, Math.round(netWonCents * divRate));
            if (bonusCents >= 100L) {
                pushSuppress();
                try {
                    if (ModEconomyBridge.addCents(player.getUUID(), bonusCents)) {
                        String bonusStr = ModEconomyBridge.formatCents(bonusCents);
                        String pctStr = String.format(Locale.ROOT, "%.2f%%", divRate * 100.0);
                        player.sendSystemMessage(Component.literal(LangHelper.pick(player,
                                "§6[賭神分紅] §f高階賭博被動（§e+" + pctStr + "§f）額外獲得 §a+$" + bonusStr + " 金幣§f！",
                                "§6[赌神分红] §f高阶赌博被动（§e+" + pctStr + "§f）额外获得 §a+$" + bonusStr + " 金币§f！",
                                "§6[Gambler Dividend] §fPassive (§e+" + pctStr + "§f) bonus: §a+$" + bonusStr + " coins§f!"
                        )), true);
                    }
                } finally {
                    popSuppress();
                }
            }
        }

        // 2. 平衡經驗公式：每淨贏 2 金幣 = 1 XP（單次上限 200 XP），贏滿 1 金幣即保底 1 XP
        double rawXp = Math.min(200.0, Math.max(1.0, netWonCoins * 0.5));
        SkillsManager.grantXp(player, SkillType.GAMBLING, rawXp);
    }

    private static void tryPreventLoss(ServerPlayer player, long lostCents) {
        PlayerSkillData data = SkillsManager.get(player.getUUID());
        double chance = data.getGamblingLossRefundChance();
        if (chance <= 0.0) return;

        if (Math.random() < chance) {
            pushSuppress();
            try {
                boolean ok = ModEconomyBridge.addCents(player.getUUID(), lostCents);
                if (ok) {
                    String amtStr = ModEconomyBridge.formatCents(lostCents);
                    String pctStr = String.format(Locale.ROOT, "%.1f%%", chance * 100.0);
                    player.sendSystemMessage(Component.literal(LangHelper.pick(player,
                            "§a§l[賭博技能觸發] §f幸運女神眷顧！本次輸掉的 §e$" + amtStr + " 金幣 §f已全額退回帳戶，沒有真的輸錢！§7(當前免損機率 §b" + pctStr + "§7)",
                            "§a§l[赌博技能触发] §f幸运女神眷顾！本次输掉的 §e$" + amtStr + " 金币 §f已全额退回账户，没有真的输钱！§7(当前免损概率 §b" + pctStr + "§7)",
                            "§a§l[Gambling Skill] §fLucky break! Lost §e$" + amtStr + " coins §fwas refunded in full! §7(Chance: §b" + pctStr + "§7)"
                    )));
                    player.level().playSound(null, player.blockPosition(),
                            SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0F, 1.3F);
                }
            } finally {
                popSuppress();
            }
        }
    }

    private static boolean isNonGamblingTransaction() {
        StackTraceElement[] stack = Thread.currentThread().getStackTrace();
        for (StackTraceElement el : stack) {
            String cls = el.getClassName();
            String m = el.getMethodName();
            if (cls.contains("SimpleEcoState")
                    || cls.contains("WaystonesCompat")
                    || cls.contains("CoinItem")
                    || cls.contains("auraskillsfabric")) {
                return true;
            }
            if (cls.contains("ComputerActions") && (m.contains("deposit") || m.contains("withdraw") || m.contains("sell"))) {
                return true;
            }
        }
        return false;
    }
}
