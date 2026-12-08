package com.politmod.data;

/**
 * Role hierarchy inside a nation.
 */
public enum NationRole {
    LEADER(3, "politmod.role.leader"),
    OFFICER(2, "politmod.role.officer"),
    CITIZEN(1, "politmod.role.citizen");

    private final int rank;
    private final String translationKey;

    NationRole(int rank, String translationKey) {
        this.rank = rank;
        this.translationKey = translationKey;
    }

    public int getRank() {
        return rank;
    }

    public String getTranslationKey() {
        return translationKey;
    }

    public boolean canInvite() {
        return rank >= OFFICER.rank;
    }

    public boolean canClaim() {
        return rank >= OFFICER.rank;
    }

    public boolean canManageRoles() {
        return this == LEADER;
    }

    public boolean canKick(NationRole targetRole) {
        return rank > targetRole.rank && rank >= OFFICER.rank;
    }

    public static NationRole fromName(String value) {
        for (NationRole role : values()) {
            if (role.name().equalsIgnoreCase(value)) {
                return role;
            }
        }
        return CITIZEN;
    }
}
