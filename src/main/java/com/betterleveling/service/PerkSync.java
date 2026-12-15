package com.betterleveling.service;

import com.betterleveling.core.perk.ChunkExtras;
import com.betterleveling.core.perk.ChunkPerkPort;
import com.betterleveling.core.perk.PerkGrantRecord;
import com.betterleveling.core.perk.PerkReconciler;
import com.betterleveling.core.perk.PerkReport;
import com.betterleveling.core.perk.PerkTargets;
import com.betterleveling.core.service.RuleSet;
import com.betterleveling.core.storage.Storage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** FTB Chunks perk reconciliation, main thread only; CONTRACTS.md 12.6. */
final class PerkSync {

    private static final Logger LOG = LoggerFactory.getLogger(PerkSync.class);

    private final Storage storage;
    private final ChunkPerkPort port;
    private final boolean enabled;
    private final Supplier<RuleSet> rules;
    private final BooleanSupplier stopped;
    private final Map<UUID, Job> jobs = new HashMap<>();

    private static final class Job {
        CompletableFuture<PerkReport> rerun;
    }

    private record Read(PerkTargets targets, Optional<PerkGrantRecord> grant) {
    }

    PerkSync(Storage storage, ChunkPerkPort port, boolean enabled, Supplier<RuleSet> rules, BooleanSupplier stopped) {
        this.storage = storage;
        this.port = port;
        this.enabled = enabled;
        this.rules = rules;
        this.stopped = stopped;
    }

    /** At most one run in flight per player; a request during flight joins one shared re-run. */
    CompletableFuture<PerkReport> sync(UUID player) {
        if (!enabled || stopped.getAsBoolean()) {
            return CompletableFuture.completedFuture(unavailable());
        }
        Job running = jobs.get(player);
        if (running != null) {
            if (running.rerun == null) {
                running.rerun = new CompletableFuture<>();
            }
            return running.rerun;
        }
        Job job = new Job();
        jobs.put(player, job);
        CompletableFuture<PerkReport> result = new CompletableFuture<>();
        run(player, job, result);
        return result;
    }

    private void run(UUID player, Job job, CompletableFuture<PerkReport> result) {
        once(player).whenComplete((report, error) -> {
            if (error != null) {
                LOG.error("Perk sync failed for {}", player, error);
                result.complete(failed(PerkTargets.NONE, Optional.empty()));
            } else {
                result.complete(report);
            }
            CompletableFuture<PerkReport> next = job.rerun;
            job.rerun = null;
            if (next == null) {
                jobs.remove(player);
            } else if (stopped.getAsBoolean()) {
                jobs.remove(player);
                next.complete(unavailable());
            } else {
                run(player, job, next);
            }
        });
    }

    private CompletableFuture<PerkReport> once(UUID player) {
        if (stopped.getAsBoolean()) {
            return CompletableFuture.completedFuture(unavailable());
        }
        Optional<ChunkExtras> read = port.read(player);
        RuleSet ruleSet = rules.get();
        if (read.isEmpty()) {
            return load(player, ruleSet).thenApply(r -> r == null ? unavailable()
                    : PerkReconciler.audit(player, r.targets(), r.grant(), Optional.empty()));
        }
        ChunkExtras actual = read.get();
        return storage.transaction("perk-plan", tx -> {
            Optional<PerkReconciler.Plan> plan = tx.progression().find(player).map(record -> {
                PerkTargets targets = ruleSet.progression().perkTargets(record.level());
                PerkReconciler.Plan p = PerkReconciler.plan(player, targets, tx.perkGrants().find(player), actual,
                        tx.now());
                tx.perkGrants().upsert(p.record());
                return p;
            });
            return plan.orElse(null);
        }).thenCompose(plan -> {
            if (plan == null) {
                return CompletableFuture.completedFuture(unavailable());
            }
            PerkTargets targets = plan.record().levelGrants();
            if (!plan.changed()) {
                return CompletableFuture.completedFuture(report(PerkReport.Status.IN_SYNC, plan, actual));
            }
            if (!stopped.getAsBoolean() && port.write(player, plan.write())) {
                return CompletableFuture.completedFuture(report(PerkReport.Status.APPLIED, plan, actual));
            }
            return storage.transaction("perk-revert", tx -> {
                tx.perkGrants().upsert(PerkReconciler.revert(plan.record(), actual, tx.now()));
                return report(PerkReport.Status.FAILED, plan, actual);
            }).exceptionally(e -> failed(targets, Optional.of(actual)));
        });
    }

    /** Audit without writing; CONTRACTS.md 12.6. */
    CompletableFuture<PerkReport> audit(UUID player) {
        if (!enabled || stopped.getAsBoolean()) {
            return CompletableFuture.completedFuture(unavailable());
        }
        Optional<ChunkExtras> actual = port.read(player);
        return load(player, rules.get())
                .thenApply(r -> r == null ? unavailable()
                        : PerkReconciler.audit(player, r.targets(), r.grant(), actual))
                .exceptionally(e -> {
                    LOG.error("Perk audit failed for {}", player, e);
                    return failed(PerkTargets.NONE, actual);
                });
    }

    private CompletableFuture<Read> load(UUID player, RuleSet ruleSet) {
        return storage.transaction("perk-read", tx -> tx.progression().find(player)
                .map(record -> new Read(ruleSet.progression().perkTargets(record.level()),
                        tx.perkGrants().find(player)))
                .orElse(null));
    }

    private static PerkReport report(PerkReport.Status status, PerkReconciler.Plan plan, ChunkExtras actual) {
        return new PerkReport(status, plan.record().levelGrants(), plan.record().adminExtras(), plan.write(),
                Optional.of(actual));
    }

    private static PerkReport unavailable() {
        return new PerkReport(PerkReport.Status.UNAVAILABLE, PerkTargets.NONE, ChunkExtras.ZERO, ChunkExtras.ZERO,
                Optional.empty());
    }

    private static PerkReport failed(PerkTargets targets, Optional<ChunkExtras> actual) {
        return new PerkReport(PerkReport.Status.FAILED, targets, ChunkExtras.ZERO, ChunkExtras.ZERO, actual);
    }
}
