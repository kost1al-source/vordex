package com.politmod.data;

import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

/**
 * Pending invitation sent to a player to join a nation.
 */
public record PendingInvite(
        UUID nationId,
        UUID targetPlayerId,
        UUID inviterId,
        String inviterName,
        long expiresAtMillis
) {
    public boolean isExpired(long nowMillis) {
        return nowMillis >= expiresAtMillis;
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("NationId", nationId);
        tag.putUUID("TargetPlayerId", targetPlayerId);
        tag.putUUID("InviterId", inviterId);
        tag.putString("InviterName", inviterName);
        tag.putLong("ExpiresAt", expiresAtMillis);
        return tag;
    }

    public static PendingInvite fromNbt(CompoundTag tag) {
        return new PendingInvite(
                tag.getUUID("NationId"),
                tag.getUUID("TargetPlayerId"),
                tag.getUUID("InviterId"),
                tag.getString("InviterName"),
                tag.getLong("ExpiresAt")
        );
    }
}
