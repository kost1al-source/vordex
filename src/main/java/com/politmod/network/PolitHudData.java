package com.politmod.network;

import com.politmod.data.NationRole;
import net.minecraft.network.FriendlyByteBuf;

import javax.annotation.Nullable;

/**
 * Lightweight right-side HUD sidebar snapshot synced on login, chunk changes, and state mutations.
 */
public record PolitHudData(
        long playerCoins,
        boolean hasNation,
        String nationName,
        String nationTag,
        int nationColor,
        NationRole role,
        long treasury,
        int claimCount,
        int maxClaims,
        boolean inClaimedTerritory,
        String territoryTag,
        String territoryName,
        int territoryColor
) {
    public static final PolitHudData EMPTY = new PolitHudData(
            0L, false, "", "", 0xD4A843, NationRole.CITIZEN, 0L, 0, 0,
            false, "", "", 0
    );

    public void write(FriendlyByteBuf buf) {
        buf.writeVarLong(playerCoins);
        buf.writeBoolean(hasNation);
        if (hasNation) {
            buf.writeUtf(nationName, 64);
            buf.writeUtf(nationTag, 16);
            buf.writeInt(nationColor);
            buf.writeEnum(role);
            buf.writeVarLong(treasury);
            buf.writeVarInt(claimCount);
            buf.writeVarInt(maxClaims);
        }
        buf.writeBoolean(inClaimedTerritory);
        if (inClaimedTerritory) {
            buf.writeUtf(territoryTag, 16);
            buf.writeUtf(territoryName, 64);
            buf.writeInt(territoryColor);
        }
    }

    public static PolitHudData read(FriendlyByteBuf buf) {
        long coins = buf.readVarLong();
        boolean hasNation = buf.readBoolean();
        String nName = "";
        String nTag = "";
        int nColor = 0xD4A843;
        NationRole role = NationRole.CITIZEN;
        long treasury = 0L;
        int claims = 0;
        int maxClaims = 0;
        if (hasNation) {
            nName = buf.readUtf(64);
            nTag = buf.readUtf(16);
            nColor = buf.readInt();
            role = buf.readEnum(NationRole.class);
            treasury = buf.readVarLong();
            claims = buf.readVarInt();
            maxClaims = buf.readVarInt();
        }
        boolean inTerr = buf.readBoolean();
        String tTag = "";
        String tName = "";
        int tColor = 0;
        if (inTerr) {
            tTag = buf.readUtf(16);
            tName = buf.readUtf(64);
            tColor = buf.readInt();
        }
        return new PolitHudData(coins, hasNation, nName, nTag, nColor, role, treasury, claims, maxClaims, inTerr, tTag, tName, tColor);
    }

    @Nullable
    public String formattedNation() {
        return hasNation ? "[" + nationTag + "] " + nationName : null;
    }
}
