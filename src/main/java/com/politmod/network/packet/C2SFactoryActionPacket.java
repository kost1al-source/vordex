package com.politmod.network.packet;

import com.politmod.data.ActionResult;
import com.politmod.data.FactoryKind;
import com.politmod.data.NationSavedData;
import com.politmod.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Sent from client when constructing factories, queuing production orders, cancelling orders, or claiming output.
 */
public final class C2SFactoryActionPacket {
    public enum Action {
        BUILD_FACTORY,
        QUEUE_ORDER,
        CANCEL_ORDER,
        CLAIM_OUTPUT,
        UI_HEARTBEAT,
        UI_CLOSE
    }

    private final Action action;
    private final FactoryKind factory;
    private final String entryId;
    private final int amount;
    private final boolean useTreasury;
    private final UUID orderId;

    public C2SFactoryActionPacket(Action action, FactoryKind factory, String entryId, int amount, boolean useTreasury, UUID orderId) {
        this.action = action;
        this.factory = factory;
        this.entryId = entryId == null ? "" : entryId;
        this.amount = amount;
        this.useTreasury = useTreasury;
        this.orderId = orderId == null ? new UUID(0L, 0L) : orderId;
    }

    public static C2SFactoryActionPacket buildFactory(FactoryKind factory) {
        return new C2SFactoryActionPacket(Action.BUILD_FACTORY, factory, "", 1, true, null);
    }

    public static C2SFactoryActionPacket queueOrder(FactoryKind factory, String entryId, int batchMultiplier, boolean useTreasury) {
        return new C2SFactoryActionPacket(Action.QUEUE_ORDER, factory, entryId, batchMultiplier, useTreasury, null);
    }

    public static C2SFactoryActionPacket cancelOrder(UUID orderId) {
        return new C2SFactoryActionPacket(Action.CANCEL_ORDER, FactoryKind.AMMO, "", 0, false, orderId);
    }

    public static C2SFactoryActionPacket claimOutput(FactoryKind factory, String entryId, int amount) {
        return new C2SFactoryActionPacket(Action.CLAIM_OUTPUT, factory, entryId, amount, false, null);
    }

    public static C2SFactoryActionPacket uiHeartbeat() {
        return new C2SFactoryActionPacket(Action.UI_HEARTBEAT, FactoryKind.AMMO, "", 0, false, null);
    }

    public static C2SFactoryActionPacket uiClose() {
        return new C2SFactoryActionPacket(Action.UI_CLOSE, FactoryKind.AMMO, "", 0, false, null);
    }

    public static void encode(C2SFactoryActionPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.action);
        buf.writeEnum(msg.factory);
        buf.writeUtf(msg.entryId, 160);
        buf.writeVarInt(msg.amount);
        buf.writeBoolean(msg.useTreasury);
        buf.writeUUID(msg.orderId);
    }

    public static C2SFactoryActionPacket decode(FriendlyByteBuf buf) {
        return new C2SFactoryActionPacket(
                buf.readEnum(Action.class),
                buf.readEnum(FactoryKind.class),
                buf.readUtf(160),
                buf.readVarInt(),
                buf.readBoolean(),
                buf.readUUID()
        );
    }

    public static void handle(C2SFactoryActionPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) {
                return;
            }
            if (msg.action == Action.UI_CLOSE) {
                ModNetwork.clearUiActive(player.getUUID());
                return;
            }
            ModNetwork.markUiActive(player.getUUID());
            if (msg.action == Action.UI_HEARTBEAT) {
                return;
            }

            NationSavedData data = NationSavedData.get(player.getServer());
            ActionResult result = switch (msg.action) {
                case BUILD_FACTORY -> data.buildFactory(player, msg.factory);
                case QUEUE_ORDER -> data.queueProduction(player, msg.factory, msg.entryId, msg.amount, msg.useTreasury);
                case CANCEL_ORDER -> data.cancelProduction(player, msg.orderId);
                case CLAIM_OUTPUT -> data.claimFactoryOutput(player, msg.factory, msg.entryId, msg.amount);
                default -> ActionResult.fail("politmod.msg.invalid_amount");
            };
            ModNetwork.sendSync(player, result);
        });
        ctx.setPacketHandled(true);
    }
}
