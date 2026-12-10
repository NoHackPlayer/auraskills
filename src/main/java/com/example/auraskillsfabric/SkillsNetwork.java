package com.example.auraskillsfabric;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

public final class SkillsNetwork {
    private static final String[] ABILITY_ORDER = {"speed_mine", "treecapitator", "lightning_blade", "absorption"};

    private SkillsNetwork() {}

    public record OpenSkillsPayload(
            int[] levels,
            double[] xps,
            double mana,
            double maxMana,
            boolean economyLinked,
            long balanceCents,
            int boostSec,
            int[] abilityCooldowns,
            String toastKey
    ) implements CustomPacketPayload {
        public static final Type<OpenSkillsPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath("auraskillsfabric", "open_skills"));

        public static final StreamCodec<RegistryFriendlyByteBuf, OpenSkillsPayload> CODEC = StreamCodec.of(
                (buf, val) -> {
                    buf.writeVarInt(val.levels.length);
                    for (int lv : val.levels) buf.writeVarInt(lv);
                    for (double xp : val.xps) buf.writeDouble(xp);
                    buf.writeDouble(val.mana);
                    buf.writeDouble(val.maxMana);
                    buf.writeBoolean(val.economyLinked);
                    buf.writeLong(val.balanceCents);
                    buf.writeVarInt(val.boostSec);
                    buf.writeVarInt(val.abilityCooldowns.length);
                    for (int cd : val.abilityCooldowns) buf.writeVarInt(cd);
                    buf.writeUtf(val.toastKey == null ? "" : val.toastKey);
                },
                buf -> {
                    int n = buf.readVarInt();
                    int[] lvs = new int[n];
                    double[] xps = new double[n];
                    for (int i = 0; i < n; i++) lvs[i] = buf.readVarInt();
                    for (int i = 0; i < n; i++) xps[i] = buf.readDouble();
                    double mana = buf.readDouble();
                    double maxMana = buf.readDouble();
                    boolean eco = buf.readBoolean();
                    long bal = buf.readLong();
                    int boost = buf.readVarInt();
                    int cn = buf.readVarInt();
                    int[] cds = new int[cn];
                    for (int i = 0; i < cn; i++) cds[i] = buf.readVarInt();
                    String toast = buf.readUtf();
                    return new OpenSkillsPayload(lvs, xps, mana, maxMana, eco, bal, boost, cds, toast);
                }
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record SkillsActionPayload(String action, String arg) implements CustomPacketPayload {
        public static final Type<SkillsActionPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath("auraskillsfabric", "skills_action"));

        public static final StreamCodec<RegistryFriendlyByteBuf, SkillsActionPayload> CODEC = StreamCodec.of(
                (buf, val) -> {
                    buf.writeUtf(val.action == null ? "" : val.action);
                    buf.writeUtf(val.arg == null ? "" : val.arg);
                },
                buf -> new SkillsActionPayload(buf.readUtf(), buf.readUtf())
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static void registerCommon() {
        PayloadTypeRegistry.clientboundPlay().register(OpenSkillsPayload.TYPE, OpenSkillsPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(SkillsActionPayload.TYPE, SkillsActionPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(SkillsActionPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                if (player == null) return;
                String act = payload.action();
                String toast = "";
                if ("buy_boost".equals(act)) {
                    toast = SkillsManager.buyXpBoost(player);
                } else if ("buy_mana".equals(act)) {
                    toast = SkillsManager.buyManaRefill(player);
                } else if ("cast_ability".equals(act)) {
                    toast = SkillsManager.activateAbility(player, payload.arg());
                }
                sendSkillsScreen(player, toast);
            });
        });
    }

    public static void sendSkillsScreen(ServerPlayer player, String toastKey) {
        if (player == null) return;
        PlayerSkillData data = SkillsManager.get(player.getUUID());
        SkillType[] types = SkillType.values();
        int[] lvs = new int[types.length];
        double[] xps = new double[types.length];
        for (int i = 0; i < types.length; i++) {
            lvs[i] = data.getLevel(types[i]);
            xps[i] = data.getXp(types[i]);
        }
        int[] cds = new int[ABILITY_ORDER.length];
        for (int i = 0; i < ABILITY_ORDER.length; i++) {
            cds[i] = data.getCooldownRemainingSec(ABILITY_ORDER[i]);
        }
        boolean eco = ModEconomyBridge.isAvailable();
        long bal = eco ? ModEconomyBridge.getBalanceCents(player.getUUID()) : 0L;
        ServerPlayNetworking.send(player, new OpenSkillsPayload(
                lvs, xps, data.mana, data.getMaxMana(), eco, bal, data.getBoostRemainingSec(), cds, toastKey
        ));
    }
}
