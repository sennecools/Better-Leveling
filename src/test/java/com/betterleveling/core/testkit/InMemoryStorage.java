package com.betterleveling.core.testkit;

import com.betterleveling.core.cosmetic.Loadout;
import com.betterleveling.core.cosmetic.OwnedCosmetic;
import com.betterleveling.core.daily.DailyDay;
import com.betterleveling.core.economy.CoinPurpose;
import com.betterleveling.core.economy.CoinTransaction;
import com.betterleveling.core.economy.CoinTxStatus;
import com.betterleveling.core.perk.PerkGrantRecord;
import com.betterleveling.core.progression.DailyXpTotals;
import com.betterleveling.core.progression.ProgressionRecord;
import com.betterleveling.core.progression.SourceTotal;
import com.betterleveling.core.progression.XpSource;
import com.betterleveling.core.storage.CoinTransactionRepository;
import com.betterleveling.core.storage.CosmeticRepository;
import com.betterleveling.core.storage.DailyRepository;
import com.betterleveling.core.storage.PerkGrantRepository;
import com.betterleveling.core.storage.ProgressionRepository;
import com.betterleveling.core.storage.QuestPayoutRepository;
import com.betterleveling.core.storage.Storage;
import com.betterleveling.core.storage.StorageException;
import com.betterleveling.core.storage.StorageState;
import com.betterleveling.core.storage.Tx;
import com.betterleveling.core.storage.TxWork;
import com.betterleveling.core.storage.XpLedgerRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/** Behaviourally equivalent in-memory Storage for pure-lane tests; must pass StorageContractTest. */
public final class InMemoryStorage implements Storage {

    private final Executor callbackExecutor;
    private final Clock clock;
    private Data committed = new Data();
    private StorageState state = StorageState.OPEN;
    private StorageException.Kind failNext;
    private int committedTransactions;

    public InMemoryStorage(Executor callbackExecutor, Clock clock) {
        this.callbackExecutor = Objects.requireNonNull(callbackExecutor, "callbackExecutor");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Callbacks inline on the calling thread. */
    public static InMemoryStorage direct(Clock clock) {
        return new InMemoryStorage(Runnable::run, clock);
    }

    /** The next transaction is rejected (BUSY, UNAVAILABLE) or rolled back (FAILED, CONSTRAINT) without running. */
    public synchronized void failNextTransaction(StorageException.Kind kind) {
        this.failNext = Objects.requireNonNull(kind, "kind");
    }

    public synchronized int committedTransactions() {
        return committedTransactions;
    }

    @Override
    public <T> CompletableFuture<T> transaction(String operation, TxWork<T> work) {
        CompletableFuture<T> future = new CompletableFuture<>();
        T result;
        try {
            result = execute(operation, work);
        } catch (RuntimeException e) {
            callbackExecutor.execute(() -> future.completeExceptionally(e));
            return future;
        }
        callbackExecutor.execute(() -> future.complete(result));
        return future;
    }

    @Override
    public <T> T transactionBlocking(String operation, TxWork<T> work) {
        return execute(operation, work);
    }

    private synchronized <T> T execute(String operation, TxWork<T> work) {
        Objects.requireNonNull(operation, "operation");
        Objects.requireNonNull(work, "work");
        if (state != StorageState.OPEN) {
            throw new StorageException(StorageException.Kind.UNAVAILABLE, "storage not open: " + operation);
        }
        if (failNext != null) {
            StorageException.Kind kind = failNext;
            failNext = null;
            throw new StorageException(kind, "injected failure: " + operation);
        }
        MemoryTx tx = new MemoryTx(committed.copy(), clock.millis());
        T result = work.run(tx);
        if (!tx.rollbackOnly) {
            committed = tx.data;
            committedTransactions++;
            for (Runnable hook : tx.hooks) {
                hook.run();
            }
        }
        return result;
    }

    @Override
    public synchronized StorageState state() {
        return state;
    }

    @Override
    public synchronized boolean shutdown(Duration timeout) {
        state = StorageState.CLOSED;
        return true;
    }

    @Override
    public void close() {
        shutdown(Duration.ZERO);
    }

    private record LedgerKey(UUID player, LocalDate day, XpSource source) {
    }

    private record DayKey(UUID player, LocalDate day) {
    }

    private record QuestKey(UUID player, String questId) {
    }

    private static final class Data {
        final TreeMap<String, ProgressionRecord> progression = new TreeMap<>();
        final Map<LedgerKey, SourceTotal> ledger = new HashMap<>();
        final Map<QuestKey, LocalDate> quests = new HashMap<>();
        final Map<DayKey, DailyDay> dailies = new HashMap<>();
        final Map<UUID, Map<String, OwnedCosmetic>> owned = new HashMap<>();
        final Map<UUID, Loadout> loadouts = new HashMap<>();
        final Map<UUID, PerkGrantRecord> perks = new HashMap<>();
        final Map<String, CoinTransaction> coins = new LinkedHashMap<>();

        Data copy() {
            Data d = new Data();
            d.progression.putAll(progression);
            d.ledger.putAll(ledger);
            d.quests.putAll(quests);
            d.dailies.putAll(dailies);
            owned.forEach((k, v) -> d.owned.put(k, new HashMap<>(v)));
            d.loadouts.putAll(loadouts);
            d.perks.putAll(perks);
            d.coins.putAll(coins);
            return d;
        }

        void requirePlayer(UUID player) {
            if (!progression.containsKey(player.toString())) {
                throw new StorageException(StorageException.Kind.CONSTRAINT, "no player_progression row: " + player);
            }
        }
    }

    private static final class MemoryTx implements Tx {
        final Data data;
        final long now;
        final List<Runnable> hooks = new ArrayList<>();
        boolean rollbackOnly;

        MemoryTx(Data data, long now) {
            this.data = data;
            this.now = now;
        }

        @Override
        public long now() {
            return now;
        }

        @Override
        public void afterCommit(Runnable hook) {
            hooks.add(Objects.requireNonNull(hook, "hook"));
        }

        @Override
        public void setRollbackOnly() {
            rollbackOnly = true;
        }

        @Override
        public ProgressionRepository progression() {
            return new ProgressionRepository() {
                @Override
                public Optional<ProgressionRecord> find(UUID player) {
                    return Optional.ofNullable(data.progression.get(player.toString()));
                }

                @Override
                public List<ProgressionRecord> all() {
                    return List.copyOf(data.progression.values());
                }

                @Override
                public void upsert(ProgressionRecord record) {
                    data.progression.put(record.player().toString(), record);
                }
            };
        }

        @Override
        public XpLedgerRepository xpLedger() {
            return new XpLedgerRepository() {
                @Override
                public DailyXpTotals totals(UUID player, LocalDate day) {
                    EnumMap<XpSource, SourceTotal> map = new EnumMap<>(XpSource.class);
                    data.ledger.forEach((k, v) -> {
                        if (k.player().equals(player) && k.day().equals(day)) {
                            map.put(k.source(), v);
                        }
                    });
                    return new DailyXpTotals(day, map);
                }

                @Override
                public void add(UUID player, LocalDate day, XpSource source, long xp, int events) {
                    data.requirePlayer(player);
                    data.ledger.merge(new LedgerKey(player, day, source), SourceTotal.ZERO.plus(xp, events),
                            (a, b) -> a.plus(b.xp(), b.events()));
                }

                @Override
                public int loginStreak(UUID player, LocalDate today) {
                    List<LocalDate> days = data.ledger.entrySet().stream()
                            .filter(e -> e.getKey().player().equals(player)
                                    && e.getKey().source() == XpSource.LOGIN
                                    && e.getValue().events() > 0
                                    && !e.getKey().day().isAfter(today))
                            .map(e -> e.getKey().day())
                            .sorted(Comparator.reverseOrder())
                            .toList();
                    if (days.isEmpty() || days.getFirst().isBefore(today.minusDays(1))) {
                        return 0;
                    }
                    int streak = 0;
                    LocalDate expected = days.getFirst();
                    for (LocalDate day : days) {
                        if (!day.equals(expected)) {
                            break;
                        }
                        streak++;
                        expected = expected.minusDays(1);
                    }
                    return streak;
                }

                @Override
                public int deleteBefore(LocalDate cutoff) {
                    int before = data.ledger.size();
                    data.ledger.keySet().removeIf(k -> k.day().isBefore(cutoff));
                    return before - data.ledger.size();
                }
            };
        }

        @Override
        public QuestPayoutRepository questPayouts() {
            return new QuestPayoutRepository() {
                @Override
                public boolean insertIfAbsent(UUID player, String questId, int tier, long xp, LocalDate day,
                                              long paidAt) {
                    data.requirePlayer(player);
                    return data.quests.putIfAbsent(new QuestKey(player, questId), day) == null;
                }

                @Override
                public boolean exists(UUID player, String questId) {
                    return data.quests.containsKey(new QuestKey(player, questId));
                }
            };
        }

        @Override
        public DailyRepository dailies() {
            return new DailyRepository() {
                @Override
                public Optional<DailyDay> find(UUID player, LocalDate day) {
                    return Optional.ofNullable(data.dailies.get(new DayKey(player, day)));
                }

                @Override
                public void save(DailyDay day) {
                    data.requirePlayer(day.player());
                    data.dailies.put(new DayKey(day.player(), day.day()), day);
                }

                @Override
                public boolean delete(UUID player, LocalDate day) {
                    return data.dailies.remove(new DayKey(player, day)) != null;
                }

                @Override
                public int deleteBefore(LocalDate cutoff) {
                    int before = data.dailies.size();
                    data.dailies.keySet().removeIf(k -> k.day().isBefore(cutoff));
                    return before - data.dailies.size();
                }
            };
        }

        @Override
        public CosmeticRepository cosmetics() {
            return new CosmeticRepository() {
                @Override
                public List<OwnedCosmetic> owned(UUID player) {
                    return sorted(data.owned.getOrDefault(player, Map.of()));
                }

                @Override
                public Map<UUID, List<OwnedCosmetic>> allOwned() {
                    Map<UUID, List<OwnedCosmetic>> out = new HashMap<>();
                    data.owned.forEach((player, rows) -> {
                        if (!rows.isEmpty()) {
                            out.put(player, sorted(rows));
                        }
                    });
                    return out;
                }

                @Override
                public boolean grant(UUID player, OwnedCosmetic cosmetic) {
                    data.requirePlayer(player);
                    return data.owned.computeIfAbsent(player, p -> new HashMap<>())
                            .putIfAbsent(cosmetic.cosmeticId(), cosmetic) == null;
                }

                @Override
                public boolean revoke(UUID player, String cosmeticId) {
                    Map<String, OwnedCosmetic> rows = data.owned.get(player);
                    return rows != null && rows.remove(cosmeticId) != null;
                }

                @Override
                public Loadout loadout(UUID player) {
                    return data.loadouts.getOrDefault(player, Loadout.EMPTY);
                }

                @Override
                public Map<UUID, Loadout> allLoadouts() {
                    return Map.copyOf(data.loadouts);
                }

                @Override
                public void saveLoadout(UUID player, Loadout loadout) {
                    data.requirePlayer(player);
                    if (loadout.equals(Loadout.EMPTY)) {
                        data.loadouts.remove(player);
                    } else {
                        data.loadouts.put(player, loadout);
                    }
                }

                private List<OwnedCosmetic> sorted(Map<String, OwnedCosmetic> rows) {
                    List<OwnedCosmetic> list = new ArrayList<>(rows.values());
                    list.sort(Comparator.comparingLong(OwnedCosmetic::acquiredAt)
                            .thenComparing(OwnedCosmetic::cosmeticId));
                    return List.copyOf(list);
                }
            };
        }

        @Override
        public PerkGrantRepository perkGrants() {
            return new PerkGrantRepository() {
                @Override
                public Optional<PerkGrantRecord> find(UUID player) {
                    return Optional.ofNullable(data.perks.get(player));
                }

                @Override
                public void upsert(PerkGrantRecord record) {
                    data.requirePlayer(record.player());
                    data.perks.put(record.player(), record);
                }
            };
        }

        @Override
        public CoinTransactionRepository coinTransactions() {
            return new CoinTransactionRepository() {
                @Override
                public Optional<CoinTransaction> find(String key) {
                    return Optional.ofNullable(data.coins.get(key));
                }

                @Override
                public boolean insertIfAbsent(CoinTransaction transaction) {
                    data.requirePlayer(transaction.player());
                    return data.coins.putIfAbsent(transaction.key(), transaction) == null;
                }

                @Override
                public void update(CoinTransaction transaction) {
                    CoinTransaction existing = data.coins.get(transaction.key());
                    if (existing == null) {
                        throw new StorageException(StorageException.Kind.CONSTRAINT, "unknown key " + transaction.key());
                    }
                    data.coins.put(transaction.key(), new CoinTransaction(existing.key(), existing.player(),
                            existing.purpose(), existing.target(), existing.amount(), transaction.status(),
                            transaction.attempts(), existing.createdAt(), transaction.updatedAt()));
                }

                @Override
                public List<CoinTransaction> pending() {
                    return sorted(data.coins.values().stream()
                            .filter(t -> t.status() == CoinTxStatus.PENDING).toList());
                }

                @Override
                public List<CoinTransaction> byPlayer(UUID player, CoinPurpose purpose) {
                    return sorted(data.coins.values().stream()
                            .filter(t -> t.player().equals(player) && t.purpose() == purpose).toList());
                }

                private List<CoinTransaction> sorted(List<CoinTransaction> rows) {
                    List<CoinTransaction> list = new ArrayList<>(rows);
                    list.sort(Comparator.comparingLong(CoinTransaction::createdAt).thenComparing(CoinTransaction::key));
                    return List.copyOf(list);
                }
            };
        }
    }
}
