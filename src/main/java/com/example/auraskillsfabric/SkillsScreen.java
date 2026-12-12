package com.example.auraskillsfabric;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;

public class SkillsScreen extends Screen {
    private static final String[] ABILITY_IDS = {"speed_mine", "treecapitator", "lightning_blade", "absorption"};
    private static final int[] ABILITY_COSTS = {25, 30, 30, 25};

    private SkillsNetwork.OpenSkillsPayload data;
    private int activeTab = 0;
    private String toastKey = "";
    private long toastUntilMs = 0L;

    public SkillsScreen(SkillsNetwork.OpenSkillsPayload data) {
        super(Component.translatable("ui.auraskillsfabric.title"));
        updateData(data);
    }

    public void updateData(SkillsNetwork.OpenSkillsPayload payload) {
        this.data = payload;
        if (payload != null && payload.toastKey() != null && !payload.toastKey().isEmpty()) {
            this.toastKey = payload.toastKey();
            this.toastUntilMs = System.currentTimeMillis() + 3500L;
        }
    }

    private void addClickZone(int x, int y, int w, int h, Runnable action) {
        this.addWidget(Button.builder(Component.empty(), b -> action.run()).bounds(x, y, w, h).build());
    }

    @Override
    protected void init() {
        super.init();
        int topH = 26;
        addClickZone(8, 4, 68, 18, () -> { activeTab = 0; rebuildWidgets(); });
        addClickZone(80, 4, 78, 18, () -> { activeTab = 1; rebuildWidgets(); });
        addClickZone(this.width - 24, 4, 18, 18, this::onClose);

        int footerY = this.height - 22;
        int panelX = Math.max(12, (this.width - 430) / 2);
        int panelW = Math.min(430, this.width - 24);

        if (activeTab == 0) {
            int btnY = footerY - 22;
            int bw = (panelW - 12) / 2;
            addClickZone(panelX, btnY, bw, 18, () ->
                    net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new SkillsNetwork.SkillsActionPayload("buy_boost", "")));
            addClickZone(panelX + bw + 12, btnY, bw, 18, () ->
                    net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new SkillsNetwork.SkillsActionPayload("buy_mana", "")));
        } else {
            int listY = topH + 104;
            for (int i = 0; i < ABILITY_IDS.length; i++) {
                final String abId = ABILITY_IDS[i];
                int ry = listY + i * 22;
                addClickZone(panelX + panelW - 56, ry + 2, 48, 16, () ->
                        net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new SkillsNetwork.SkillsActionPayload("cast_ability", abId)));
            }
        }
    }

    private void drawBorder(GuiGraphicsExtractor g, int x, int y, int w, int h, int col) {
        g.fill(x, y, x + w, y + 1, col);
        g.fill(x, y + h - 1, x + w, y + h, col);
        g.fill(x, y, x + 1, y + h, col);
        g.fill(x + w - 1, y, x + w, y + h, col);
    }

    private void drawTab(GuiGraphicsExtractor g, int x, int y, int w, int h, Component label, boolean active, int bgIdle, int bgAct) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF090C11);
        g.fill(x, y, x + w, y + h, active ? bgAct : bgIdle);
        g.fill(x, y, x + w, y + 1, active ? 0xFF60A5FA : 0xFF3A4659);
        g.fill(x, y, x + 1, y + h, active ? 0xFF4B83C3 : 0xFF2E3848);
        g.fill(x, y + h - 1, x + w, y + h, active ? 0xFF38BDF8 : 0xFF10141D);
        g.fill(x + w - 1, y, x + w, y + h, 0xFF10141D);
        g.centeredText(this.font, label, x + w / 2, y + 5, active ? 0xFFFFFFFF : 0xFF94A3B8);
    }

    private void drawButtonVisual(GuiGraphicsExtractor g, int x, int y, int w, int h, Component label, int bg, int bgHover, int border, int textCol, int mx, int my) {
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF090C11);
        g.fill(x, y, x + w, y + h, hov ? bgHover : bg);
        // Classic Minecraft 3D button bevel
        g.fill(x, y, x + w, y + 1, hov ? 0x88FFFFFF : 0x44FFFFFF);
        g.fill(x, y, x + 1, y + h, hov ? 0x55FFFFFF : 0x2AFFFFFF);
        g.fill(x, y + h - 1, x + w, y + h, 0x66000000);
        g.fill(x + w - 1, y, x + w, y + h, 0x66000000);
        g.centeredText(this.font, label, x + w / 2, y + (h - 8) / 2, textCol);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, 0xE60A0F1A);

        int topH = 26;
        g.fill(0, 0, this.width, topH, 0xFF121A26);
        g.fill(0, topH - 1, this.width, topH, 0xFF263345);

        drawTab(g, 8, 4, 68, 18, Component.translatable("ui.auraskillsfabric.tab_skills"), activeTab == 0, 0xFF121A26, 0xFF263345);
        drawTab(g, 80, 4, 78, 18, Component.translatable("ui.auraskillsfabric.tab_stats"), activeTab == 1, 0xFF121A26, 0xFF263345);

        if (data != null) {
            String mpStr = String.format("MP %d/%d", (int) Math.floor(data.mana()), (int) Math.round(data.maxMana()));
            int mpW = this.font.width(mpStr) + 12;
            int rightCursor = this.width - 28;
            if (data.economyLinked()) {
                String coinStr = "* " + ModEconomyBridge.formatCents(data.balanceCents()) + " Coins";
                int cw = this.font.width(coinStr) + 12;
                rightCursor -= cw;
                g.fill(rightCursor, 4, rightCursor + cw, 22, 0xFF1B2433);
                drawBorder(g, rightCursor, 4, cw, 18, 0xFF334155);
                g.text(this.font, Component.literal(coinStr), rightCursor + 6, 9, 0xFFFACC15, false);
                rightCursor -= 6;
            }
            rightCursor -= mpW;
            g.fill(rightCursor, 4, rightCursor + mpW, 22, 0xFF102438);
            drawBorder(g, rightCursor, 4, mpW, 18, 0xFF0284C7);
            g.text(this.font, Component.literal(mpStr), rightCursor + 6, 9, 0xFF38BDF8, false);
        }

        drawButtonVisual(g, this.width - 24, 4, 18, 18, Component.literal("X"), 0xFF232B3B, 0xFF9E2A2B, 0xFF475569, 0xFFFFFFFF, mouseX, mouseY);

        int panelX = Math.max(12, (this.width - 430) / 2);
        int panelW = Math.min(430, this.width - 24);
        int footerY = this.height - 22;

        if (activeTab == 0) {
            renderSkillsTab(g, panelX, topH + 6, panelW, footerY, mouseX, mouseY);
        } else {
            renderStatsTab(g, panelX, topH + 6, panelW, mouseX, mouseY);
        }

        g.fill(0, footerY, this.width, this.height, 0xFF0F1722);
        g.fill(0, footerY, this.width, footerY + 1, 0xFF233042);
        g.text(this.font, Component.translatable("ui.auraskillsfabric.footer_esc"), 8, footerY + 7, 0xFF94A3B8, false);

        if (!toastKey.isEmpty() && System.currentTimeMillis() < toastUntilMs) {
            g.centeredText(this.font, Component.translatable(toastKey), this.width / 2, footerY + 7, 0xFF4ADE80);
        } else if (data != null && data.boostSec() > 0) {
            int m = data.boostSec() / 60;
            int s = data.boostSec() % 60;
            g.centeredText(this.font, Component.literal("2x XP: " + m + "m " + s + "s"), this.width / 2, footerY + 7, 0xFF4ADE80);
        } else {
            g.centeredText(this.font, Component.translatable("ui.auraskillsfabric.footer_hint"), this.width / 2, footerY + 7, 0xFF64748B);
        }

        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    private void renderSkillsTab(GuiGraphicsExtractor g, int px, int py, int pw, int footerY, int mx, int my) {
        int totalLv = 0;
        if (data != null && data.levels() != null) {
            for (int lv : data.levels()) totalLv += lv;
        }
        String totStr = Component.translatable("ui.auraskillsfabric.total_lv", totalLv).getString();
        g.text(this.font, Component.literal(totStr), px, py, 0xFFCBD5E1, true);

        SkillType[] skills = SkillType.values();
        int cols = 3;
        int gapX = 6;
        int gapY = 4;
        int cardW = (pw - gapX * (cols - 1)) / cols;
        int gridTop = py + 13;
        int availH = Math.max(100, (footerY - 26) - gridTop);
        int rows = (skills.length + cols - 1) / cols;
        int cardH = Math.min(34, Math.max(25, (availH - gapY * (rows - 1)) / rows));

        for (int i = 0; i < skills.length; i++) {
            SkillType st = skills[i];
            int r = i / cols;
            int c = i % cols;
            int cx = px + c * (cardW + gapX);
            int cy = gridTop + r * (cardH + gapY);

            int lv = (data != null && i < data.levels().length) ? data.levels()[i] : 0;
            double xp = (data != null && i < data.xps().length) ? data.xps()[i] : 0.0;
            double req = PlayerSkillData.xpForNextLevel(st, lv);
            int maxLv = PlayerSkillData.getMaxLevel(st);
            double ratio = (lv >= maxLv) ? 1.0 : Math.max(0.0, Math.min(1.0, xp / Math.max(1.0, req)));

            g.fill(cx, cy, cx + cardW, cy + cardH, 0xFF141C29);
            g.fill(cx, cy, cx + 3, cy + cardH, st.accentColor);
            drawBorder(g, cx, cy, cardW, cardH, 0xFF253246);

            g.item(new ItemStack(st.icon), cx + 6, cy + (cardH - 16) / 2);

            int tx = cx + 25;
            g.text(this.font, Component.translatable(st.langKey()), tx, cy + 4, 0xFFFFFFFF, false);
            String lvTxt = "Lv." + lv;
            g.text(this.font, Component.literal(lvTxt), cx + cardW - this.font.width(lvTxt) - 5, cy + 4, st.accentColor, true);

            int barX = tx;
            int barY = cy + cardH - 11;
            int barW = cardW - 30;
            g.fill(barX, barY, barX + barW, barY + 4, 0xFF0B0F17);
            int fillW = (int) Math.round(barW * ratio);
            if (fillW > 0) {
                g.fill(barX, barY, barX + fillW, barY + 4, st.accentColor);
            }

            if (cardH >= 31) {
                String xpTxt = (lv >= maxLv) ? "MAX" : String.format("%d/%d XP", Math.round(xp), Math.round(req));
                g.text(this.font, Component.literal(xpTxt), barX, barY - 8, 0xFF94A3B8, false);
            }
        }

        int btnY = footerY - 22;
        int bw = (pw - 12) / 2;
        drawButtonVisual(g, px, btnY, bw, 18, Component.translatable("ui.auraskillsfabric.btn_buy_boost"),
                0xFF2A3B28, 0xFF365314, 0xFF4ADE80, 0xFFFFFFFF, mx, my);
        drawButtonVisual(g, px + bw + 12, btnY, bw, 18, Component.translatable("ui.auraskillsfabric.btn_buy_mana"),
                0xFF16324A, 0xFF0369A1, 0xFF38BDF8, 0xFFFFFFFF, mx, my);
    }

    private void renderStatsTab(GuiGraphicsExtractor g, int px, int py, int pw, int mx, int my) {
        PlayerSkillData sim = new PlayerSkillData();
        SkillType[] skills = SkillType.values();
        if (data != null && data.levels() != null) {
            for (int i = 0; i < Math.min(skills.length, data.levels().length); i++) {
                sim.setLevel(skills[i], data.levels()[i]);
            }
        }

        g.text(this.font, Component.translatable("ui.auraskillsfabric.stats_header"), px, py, 0xFFE2E8F0, true);

        String[] statKeys = {
                "stat.auraskillsfabric.strength",
                "stat.auraskillsfabric.health",
                "stat.auraskillsfabric.regeneration",
                "stat.auraskillsfabric.luck",
                "stat.auraskillsfabric.wisdom",
                "stat.auraskillsfabric.toughness",
                "stat.auraskillsfabric.crit",
                "stat.auraskillsfabric.speed",
                "stat.auraskillsfabric.loss_shield"
        };
        String[] statVals = {
                String.format(Locale.ROOT, "+%.1f DMG", sim.getStrengthBonusDamage()),
                String.format(Locale.ROOT, "+%.1f HP", sim.getHealthBonusHp()),
                String.format(Locale.ROOT, "%.1f pts", sim.getStat("regeneration")),
                String.format(Locale.ROOT, "%.1f%% 2x", sim.getLuckDoubleDropChance() * 100.0),
                String.format(Locale.ROOT, "+%.1f%% XP", sim.getWisdomXpBonus() * 100.0),
                String.format(Locale.ROOT, "-%.1f%% DMG", sim.getToughnessReduction() * 100.0),
                String.format(Locale.ROOT, "%.1f%% / %.0f%%", sim.getCritChance() * 100.0, sim.getCritDamageMultiplier() * 100.0),
                String.format(Locale.ROOT, "+%.1f%% SPD", sim.getSpeedBonusMultiplier() * 100.0),
                sim.getGamblingWinDividendBonus() > 0.0 ? String.format(Locale.ROOT, "%.1f%% / +%.2f%%", sim.getGamblingLossRefundChance() * 100.0, sim.getGamblingWinDividendBonus() * 100.0) : String.format(Locale.ROOT, "%.1f%% Refund", sim.getGamblingLossRefundChance() * 100.0)
        };

        int cols = 3;
        int colW = (pw - 12) / 3;
        for (int i = 0; i < statKeys.length; i++) {
            int r = i / cols;
            int c = i % cols;
            int sx = px + c * (colW + 6);
            int sy = py + 13 + r * 22;
            g.fill(sx, sy, sx + colW, sy + 19, 0xFF141C29);
            drawBorder(g, sx, sy, colW, 19, 0xFF233042);
            g.text(this.font, Component.translatable(statKeys[i]), sx + 5, sy + 6, 0xFFCBD5E1, false);
            g.text(this.font, Component.literal(statVals[i]), sx + colW - this.font.width(statVals[i]) - 5, sy + 6, 0xFF4ADE80, true);
        }

        int abHeaderY = py + 84;
        g.text(this.font, Component.translatable("ui.auraskillsfabric.abilities_header"), px, abHeaderY, 0xFFE2E8F0, true);

        int listY = abHeaderY + 14;
        for (int i = 0; i < ABILITY_IDS.length; i++) {
            String abId = ABILITY_IDS[i];
            int ry = listY + i * 22;
            g.fill(px, ry, px + pw, ry + 20, 0xFF141C29);
            drawBorder(g, px, ry, pw, 20, 0xFF253246);

            g.text(this.font, Component.translatable("ability.auraskillsfabric." + abId), px + 8, ry + 6, 0xFF38BDF8, true);
            g.text(this.font, Component.translatable("ability.auraskillsfabric." + abId + ".desc", ABILITY_COSTS[i]), px + 95, ry + 6, 0xFF94A3B8, false);

            int cd = (data != null && i < data.abilityCooldowns().length) ? data.abilityCooldowns()[i] : 0;
            Component btnLbl = (cd > 0) ? Component.literal(cd + "s") : Component.translatable("ui.auraskillsfabric.btn_cast");
            drawButtonVisual(g, px + pw - 56, ry + 2, 48, 16, btnLbl,
                    cd > 0 ? 0xFF3B1D24 : 0xFF16324A, 0xFF0284C7, cd > 0 ? 0xFFEF4444 : 0xFF38BDF8, 0xFFFFFFFF, mx, my);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
