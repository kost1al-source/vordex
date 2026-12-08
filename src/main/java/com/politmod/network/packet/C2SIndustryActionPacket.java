package com.politmod.network.packet;

import com.politmod.data.ActionResult;
import com.politmod.data.CityResource;
import com.politmod.data.NationSavedData;
import com.politmod.data.ResourceProducer;
import com.politmod.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Handles resource producers, smelters, and City Warehouse deposit/withdraw/sell actions.
 */
public final class C2SIndustryActionPacket {
    public enum Action {
        UPGRADE_PRODUCER,
        UPGRADE_SMELTER,
        DEPOSIT_RESOURCE,
        DEPOSIT_ALL,
        WITHDRAW_RESOURCE,
        SELL_RESOURCE
    }

    private final Action action;
    private final ResourceProducer producer;
    private final CityResource resource;
    private final int value;

    private C2SIndustryActionPacket(Action action, ResourceProducer producer, CityResource resource, int value) {
        this.action = action;
        this.producer = producer;
        this.resource = resource;
        this.value = value;
    }

    public static C2SIndustryActionPacket upgradeProducer(ResourceProducer producer) {
        return new C2SIndustryActionPacket(Action.UPGRADE_PRODUCER, producer, CityResource.IRON_INGOT, 0);
    }

    public static C2SIndustryActionPacket upgradeSmelter(int slotIndex) {
        return new C2SIndustryActionPacket(Action.UPGRADE_SMELTER, ResourceProducer.IRON_MINE, CityResource.IRON_INGOT, slotIndex);
    }

    public static C2SIndustryActionPacket depositResource(CityResource resource, int amount) {
        return new C2SIndustryActionPacket(Action.DEPOSIT_RESOURCE, ResourceProducer.IRON_MINE, resource, amount);
    }

    public static C2SIndustryActionPacket depositAll() {
        return new C2SIndustryActionPacket(Action.DEPOSIT_ALL, ResourceProducer.IRON_MINE, CityResource.IRON_INGOT, 0);
    }

    public static C2SIndustryActionPacket withdrawResource(CityResource resource, int amount) {
        return new C2SIndustryActionPacket(Action.WITHDRAW_RESOURCE, ResourceProducer.IRON_MINE, resource, amount);
    }

    public static C2SIndustryActionPacket sellResource(CityResource resource, int amount) {
        return new C2SIndustryActionPacket(Action.SELL_RESOURCE, ResourceProducer.IRON_MINE, resource, amount);
    }

    public static void encode(C2SIndustryActionPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.action);
        buf.writeEnum(msg.producer);
        buf.writeEnum(msg.resource);
        buf.writeVarInt(msg.value);
    }

    public static C2SIndustryActionPacket decode(FriendlyByteBuf buf) {
        return new C2SIndustryActionPacket(
                buf.readEnum(Action.class),
                buf.readEnum(ResourceProducer.class),
                buf.readEnum(CityResource.class),
                buf.readVarInt()
        );
    }

    public static void handle(C2SIndustryActionPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) {
                return;
            }
            NationSavedData data = NationSavedData.get(player.getServer());
            ActionResult result = switch (msg.action) {
                case UPGRADE_PRODUCER -> data.upgradeProducer(player, msg.producer);
                case UPGRADE_SMELTER -> data.upgradeSmelter(player, msg.value);
                case DEPOSIT_RESOURCE -> data.depositResource(player, msg.resource, msg.value);
                case DEPOSIT_ALL -> data.depositAllResources(player);
                case WITHDRAW_RESOURCE -> data.withdrawResource(player, msg.resource, msg.value);
                case SELL_RESOURCE -> data.sellResource(player, msg.resource, msg.value);
            };
            ModNetwork.sendSync(player, result);
        });
        ctx.setPacketHandled(true);
    }
}
