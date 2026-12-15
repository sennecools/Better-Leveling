package com.betterleveling.core.storage;

/** One open transaction on the DB thread; never escapes TxWork.run. */
public interface Tx {

    /** Clock millis captured once at BEGIN; use for every timestamp written in this transaction. */
    long now();

    /** Runs on the DB thread after COMMIT, in registration order; never after rollback. Hooks never do I/O. */
    void afterCommit(Runnable hook);

    /** Roll back instead of committing; the work's return value is still delivered. */
    void setRollbackOnly();

    ProgressionRepository progression();

    XpLedgerRepository xpLedger();

    QuestPayoutRepository questPayouts();

    DailyRepository dailies();

    CosmeticRepository cosmetics();

    PerkGrantRepository perkGrants();

    CoinTransactionRepository coinTransactions();
}
