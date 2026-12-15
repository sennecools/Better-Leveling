package com.betterleveling.storage;

import com.betterleveling.core.storage.CoinTransactionRepository;
import com.betterleveling.core.storage.CosmeticRepository;
import com.betterleveling.core.storage.DailyRepository;
import com.betterleveling.core.storage.PerkGrantRepository;
import com.betterleveling.core.storage.ProgressionRepository;
import com.betterleveling.core.storage.QuestPayoutRepository;
import com.betterleveling.core.storage.Tx;
import com.betterleveling.core.storage.XpLedgerRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** One BEGIN IMMEDIATE transaction on the DB thread; unusable once the work returns. */
final class SqliteTx implements Tx {

    private final Sql sql;
    private final long now;
    private final List<Runnable> hooks = new ArrayList<>();
    private boolean rollbackOnly;
    private boolean open = true;

    SqliteTx(Sql sql, long now) {
        this.sql = sql;
        this.now = now;
    }

    Sql sql() {
        if (!open) {
            throw new IllegalStateException("transaction already finished");
        }
        return sql;
    }

    void finish() {
        open = false;
    }

    boolean rollbackOnly() {
        return rollbackOnly;
    }

    List<Runnable> hooks() {
        return hooks;
    }

    @Override
    public long now() {
        return now;
    }

    @Override
    public void afterCommit(Runnable hook) {
        Objects.requireNonNull(hook, "hook");
        sql();
        hooks.add(hook);
    }

    @Override
    public void setRollbackOnly() {
        sql();
        rollbackOnly = true;
    }

    @Override
    public ProgressionRepository progression() {
        return new SqliteProgressionRepository(this);
    }

    @Override
    public XpLedgerRepository xpLedger() {
        return new SqliteXpLedgerRepository(this);
    }

    @Override
    public QuestPayoutRepository questPayouts() {
        return new SqliteQuestPayoutRepository(this);
    }

    @Override
    public DailyRepository dailies() {
        return new SqliteDailyRepository(this);
    }

    @Override
    public CosmeticRepository cosmetics() {
        return new SqliteCosmeticRepository(this);
    }

    @Override
    public PerkGrantRepository perkGrants() {
        return new SqlitePerkGrantRepository(this);
    }

    @Override
    public CoinTransactionRepository coinTransactions() {
        return new SqliteCoinTransactionRepository(this);
    }
}
