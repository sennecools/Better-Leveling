package com.betterleveling.core.daily;

/** Persisted by name in daily_assignments.type; append only. */
public enum ChallengeType {
    CRAFT_ITEM(Requirement.NONE),
    OBTAIN_ITEM(Requirement.NONE),
    MINE_BLOCK(Requirement.NONE),
    KILL_MOB(Requirement.NONE),
    ACTIVE_TIME(Requirement.NONE),
    CATCH_POKEMON(Requirement.COBBLEMON),
    CATCH_TYPE(Requirement.COBBLEMON),
    DEFEAT_WILD(Requirement.COBBLEMON),
    DEFEAT_NPC(Requirement.COBBLEMON),
    EVOLVE_POKEMON(Requirement.COBBLEMON),
    HATCH_EGG(Requirement.COBBLEMON),
    COMPLETE_QUEST(Requirement.FTB_QUESTS);

    public enum Requirement {
        NONE,
        COBBLEMON,
        FTB_QUESTS
    }

    private final Requirement requirement;

    ChallengeType(Requirement requirement) {
        this.requirement = requirement;
    }

    public Requirement requirement() {
        return requirement;
    }
}
