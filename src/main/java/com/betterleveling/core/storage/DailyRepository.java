package com.betterleveling.core.storage;

import com.betterleveling.core.daily.DailyDay;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public interface DailyRepository {

    Optional<DailyDay> find(UUID player, LocalDate day);

    /** Replaces the day row and all its assignments. */
    void save(DailyDay day);

    boolean delete(UUID player, LocalDate day);

    /** Deletes days with day < cutoff (assignments cascade); returns days deleted. */
    int deleteBefore(LocalDate cutoff);
}
