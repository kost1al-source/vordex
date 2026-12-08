package com.politmod.network.packet;

import com.politmod.data.ActionResult;
import com.politmod.data.NationBuilding;
import com.politmod.data.NationSavedData;
import com.politmod.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Sent from client to construct or upgrade a civilian or economy nation building.
 */
public final class C2SBuildingActionPacket {
    private final NationBuilding building;

    public C2SBuildingActionPacket(NationBuilding building) {
        this.building = building;
    }

    public static void encode(C2SBuildingActionPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.building);
    }

    public static C2SBuildingActionPacket decode(FriendlyByteBuf buf) {
        return new C2SBuildingActionPacket(buf.readEnum(NationBuilding.class));
    }

    public static void handle(C2SBuildingActionPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) {
                return;
            }
            NationSavedData data = NationSavedData.get(player.getServer());
            ActionResult result = data.upgradeBuilding(player, msg.building);
            ModNetwork.sendSync(player, result);
        });
        ctx.setPacketHandled(true);
    }
}
