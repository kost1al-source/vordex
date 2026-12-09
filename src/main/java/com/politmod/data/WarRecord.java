package com.politmod.data;

import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

/**
 * Запись о войне/битве между двумя государствами с расписанием по времени (epoch seconds).
 */
public final class WarRecord {
    public enum Status {
        SCHEDULED,
        ACTIVE,
        FINISHED;

        public static Status fromName(String s) {
            for (Status st : values()) {
                if (st.name().equalsIgnoreCase(s)) return st;
            }
            return SCHEDULED;
        }
    }

    private final String id;
    private final UUID nationA;
    private final UUID nationB;
    private long battleStartEpochSec;
    private long battleEndEpochSec;
    private Status status;
    private String casusBelli;

    public WarRecord(String id, UUID nationA, UUID nationB, long battleStartEpochSec, long battleEndEpochSec, Status status, String casusBelli) {
        this.id = id;
        this.nationA = nationA;
        this.nationB = nationB;
        this.battleStartEpochSec = battleStartEpochSec;
        this.battleEndEpochSec = battleEndEpochSec;
        this.status = status;
        this.casusBelli = casusBelli != null ? casusBelli : "";
    }

    public String getId() { return id; }
    public UUID getNationA() { return nationA; }
    public UUID getNationB() { return nationB; }
    public long getBattleStartEpochSec() { return battleStartEpochSec; }
    public long getBattleEndEpochSec() { return battleEndEpochSec; }
    public Status getStatus() { return status; }
    public String getCasusBelli() { return casusBelli; }

    public void setSchedule(long startSec, long endSec, Status status) {
        this.battleStartEpochSec = startSec;
        this.battleEndEpochSec = endSec;
        this.status = status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public boolean involves(UUID nationId) {
        return nationId != null && (nationId.equals(nationA) || nationId.equals(nationB));
    }

    public boolean involvesBoth(UUID id1, UUID id2) {
        if (id1 == null || id2 == null || id1.equals(id2)) return false;
        return (id1.equals(nationA) && id2.equals(nationB)) || (id1.equals(nationB) && id2.equals(nationA));
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Id", id);
        tag.putUUID("NationA", nationA);
        tag.putUUID("NationB", nationB);
        tag.putLong("Start", battleStartEpochSec);
        tag.putLong("End", battleEndEpochSec);
        tag.putString("Status", status.name());
        tag.putString("CasusBelli", casusBelli);
        return tag;
    }

    public static WarRecord fromNbt(CompoundTag tag) {
        return new WarRecord(
                tag.getString("Id"),
                tag.getUUID("NationA"),
                tag.getUUID("NationB"),
                tag.getLong("Start"),
                tag.getLong("End"),
                Status.fromName(tag.getString("Status")),
                tag.getString("CasusBelli")
        );
    }
}
