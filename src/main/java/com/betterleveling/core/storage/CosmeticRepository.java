package com.betterleveling.core.storage;

import com.betterleveling.core.cosmetic.Loadout;
import com.betterleveling.core.cosmetic.OwnedCosmetic;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface CosmeticRepository {

    /** Ordered by acquiredAt, then cosmeticId. */
    List<OwnedCosmetic> owned(UUID player);

    /** Players without rows are absent; lists ordered as owned(). */
    Map<UUID, List<OwnedCosmetic>> allOwned();

    /** False when already owned; the existing row is kept. */
    boolean grant(UUID player, OwnedCosmetic cosmetic);

    boolean revoke(UUID player, String cosmeticId);

    /** Loadout.EMPTY when nothing stored. */
    Loadout loadout(UUID player);

    /** Players without stored rows are absent. */
    Map<UUID, Loadout> allLoadouts();

    /** Replaces equipped and toggle rows. */
    void saveLoadout(UUID player, Loadout loadout);
}
