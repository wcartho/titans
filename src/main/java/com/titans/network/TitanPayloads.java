package com.titans.network;

import com.titans.TitansMod;
import com.titans.entity.TitanEntity;
import net.minecraft.network.FriendlyByteBuf;
import org.joml.Vector3f;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Client -> server messages. Movement itself rides vanilla's vehicle-move packets. */
public final class TitanPayloads {
    private TitanPayloads() {}

    /** Pilot held the disembark key long enough. */
    public record Disembark() implements CustomPacketPayload {
        public static final Disembark INSTANCE = new Disembark();
        public static final Type<Disembark> TYPE = new Type<>(Identifier.fromNamespaceAndPath(TitansMod.MODID, "disembark"));
        public static final StreamCodec<FriendlyByteBuf, Disembark> CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<Disembark> type() {
            return TYPE;
        }
    }

    /** Pilot dashed: server plays the thruster burst for everyone else nearby. */
    public record DashFx() implements CustomPacketPayload {
        public static final DashFx INSTANCE = new DashFx();
        public static final Type<DashFx> TYPE = new Type<>(Identifier.fromNamespaceAndPath(TitansMod.MODID, "dash_fx"));
        public static final StreamCodec<FriendlyByteBuf, DashFx> CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<DashFx> type() {
            return TYPE;
        }
    }

    /** Pilot's trigger state. Sent when it changes. */
    public record Trigger(boolean held) implements CustomPacketPayload {
        public static final Type<Trigger> TYPE = new Type<>(Identifier.fromNamespaceAndPath(TitansMod.MODID, "trigger"));
        public static final StreamCodec<FriendlyByteBuf, Trigger> CODEC =
                StreamCodec.of((buf, msg) -> buf.writeBoolean(msg.held), buf -> new Trigger(buf.readBoolean()));

        @Override
        public Type<Trigger> type() {
            return TYPE;
        }
    }

    /** Pilot pressed reload. */
    public record Reload() implements CustomPacketPayload {
        public static final Reload INSTANCE = new Reload();
        public static final Type<Reload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(TitansMod.MODID, "reload"));
        public static final StreamCodec<FriendlyByteBuf, Reload> CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<Reload> type() {
            return TYPE;
        }
    }

    /** Pilot used the shoulder missiles (0), sword (1), ejection handle (2), smoke (3), core (4), or raised (5) or dropped (6) the shield, or drew (7) or sheathed (8) the blade. */
    public record Special(byte which) implements CustomPacketPayload {
        public static final Type<Special> TYPE = new Type<>(Identifier.fromNamespaceAndPath(TitansMod.MODID, "special"));
        public static final StreamCodec<FriendlyByteBuf, Special> CODEC =
                StreamCodec.of((buf, msg) -> buf.writeByte(msg.which), buf -> new Special(buf.readByte()));

        @Override
        public Type<Special> type() {
            return TYPE;
        }
    }

    /** Server -> clients: where a round ended up. kind: 0 air, 1 block, 2 entity. */
    public record ShotFx(int titan, Vector3f hit, Vector3f normal, byte kind) implements CustomPacketPayload {
        public static final Type<ShotFx> TYPE = new Type<>(Identifier.fromNamespaceAndPath(TitansMod.MODID, "shot_fx"));
        public static final StreamCodec<FriendlyByteBuf, ShotFx> CODEC = StreamCodec.of(
                (buf, m) -> {
                    buf.writeVarInt(m.titan);
                    buf.writeVector3f(m.hit);
                    buf.writeVector3f(m.normal);
                    buf.writeByte(m.kind);
                },
                buf -> new ShotFx(buf.readVarInt(), buf.readVector3f(), buf.readVector3f(), buf.readByte()));

        @Override
        public Type<ShotFx> type() {
            return TYPE;
        }
    }

    /** Server -> pilot: a line over the radio, by its key in the language file. */
    public record Radio(String key) implements CustomPacketPayload {
        public static final Type<Radio> TYPE = new Type<>(Identifier.fromNamespaceAndPath(TitansMod.MODID, "radio"));
        public static final StreamCodec<FriendlyByteBuf, Radio> CODEC =
                StreamCodec.of((buf, msg) -> buf.writeUtf(msg.key, 40), buf -> new Radio(buf.readUtf(40)));

        @Override
        public Type<Radio> type() {
            return TYPE;
        }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToServer(Disembark.TYPE, Disembark.CODEC, TitanPayloads::handleDisembark);
        r.playToServer(DashFx.TYPE, DashFx.CODEC, TitanPayloads::handleDashFx);
        r.playToServer(Trigger.TYPE, Trigger.CODEC, TitanPayloads::handleTrigger);
        r.playToServer(Reload.TYPE, Reload.CODEC, TitanPayloads::handleReload);
        r.playToServer(Special.TYPE, Special.CODEC, TitanPayloads::handleSpecial);
        r.playToClient(ShotFx.TYPE, ShotFx.CODEC, com.titans.client.TitanShots::onShot);
        r.playToClient(Radio.TYPE, Radio.CODEC, (msg, ctx) -> com.titans.client.TitanScreenHud.radio(msg.key()));
    }

    private static void handleDisembark(Disembark msg, IPayloadContext ctx) {
        if (ctx.player() instanceof ServerPlayer player && player.getVehicle() instanceof TitanEntity titan) {
            if (titan.state() == com.titans.entity.TitanState.DOOMED) {
                titan.requestEject(player);
                return;
            }
            if (!titan.requestExit(player) && titan.canPilot()) {
                player.sendSystemMessage(Component.translatable("hud.titans.exit_unavailable"));
            }
        }
    }

    private static void handleTrigger(Trigger msg, IPayloadContext ctx) {
        if (ctx.player() instanceof ServerPlayer player && player.getVehicle() instanceof TitanEntity titan) {
            titan.pilotFireHeld = msg.held();
        }
    }

    private static void handleReload(Reload msg, IPayloadContext ctx) {
        if (ctx.player() instanceof ServerPlayer player && player.getVehicle() instanceof TitanEntity titan) {
            titan.pilotReloadQueued = true;
        }
    }

    private static void handleSpecial(Special msg, IPayloadContext ctx) {
        if (msg.which() == 9 && ctx.player() instanceof ServerPlayer caller) {
            // the next order for the Titan being driven, or for the nearest one of ours
            if (caller.getVehicle() instanceof TitanEntity driven) {
                driven.cycleOrders(caller);
                return;
            }
            TitanEntity nearest = null;
            for (TitanEntity t : caller.level().getEntitiesOfClass(TitanEntity.class, caller.getBoundingBox().inflate(96), t -> t.isAlive() && t.isOwnedBy(caller))) {
                if (nearest == null || t.distanceToSqr(caller) < nearest.distanceToSqr(caller)) {
                    nearest = t;
                }
            }
            if (nearest != null) {
                nearest.cycleOrders(caller);
            } else {
                caller.sendSystemMessage(Component.translatable("hud.titans.no_titan"), true);
            }
            return;
        }
        if (ctx.player() instanceof ServerPlayer player && player.getVehicle() instanceof TitanEntity titan) {
            if (msg.which() == 0) {
                titan.pilotSalvoQueued = true;
            } else if (msg.which() >= 3 && msg.which() <= 4) {
                titan.pilotKit(msg.which());
            } else if (msg.which() == 5 || msg.which() == 6) {
                titan.pilotShield(msg.which() == 5);
            } else if (msg.which() == 2) {
                titan.requestEject(player);
            } else if (msg.which() == 7 || msg.which() == 8) {
                titan.pilotBlade(msg.which() == 7);
            } else if (msg.which() == 1) {
                titan.pilotStrokeQueued = true;
            }
        }
    }

    private static void handleDashFx(DashFx msg, IPayloadContext ctx) {
        if (ctx.player() instanceof ServerPlayer player && player.getVehicle() instanceof TitanEntity titan && titan.canPilot()) {
            // exclude the pilot: they already heard it locally with zero latency
            titan.level().playSound(player, titan.getX(), titan.getY() + 3.0, titan.getZ(),
                    com.titans.weapon.TitanSounds.THRUSTER.get(), SoundSource.NEUTRAL, 2.2F, 1.0F);
        }
    }
}
