package com.betterleveling.daily;

import com.betterleveling.core.config.ChallengeTemplate;
import com.betterleveling.core.daily.ChallengeType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

/** Checks and matches challenge targets, which are "*" or a comma list of ids and #tags. */
final class ChallengeTargets {

    private static final String ANY = "*";
    private static final String SEPARATOR = ",";
    private static final Set<ChallengeType> REGISTRY_TYPES = Set.of(ChallengeType.CRAFT_ITEM,
            ChallengeType.OBTAIN_ITEM, ChallengeType.MINE_BLOCK, ChallengeType.KILL_MOB);

    private final TargetLookup targets;
    private final Consumer<String> warn;

    ChallengeTargets(TargetLookup targets, Consumer<String> warn) {
        this.targets = Objects.requireNonNull(targets, "targets");
        this.warn = Objects.requireNonNull(warn, "warn");
    }

    /** Drops unknown tokens, and templates left without any target. */
    List<ChallengeTemplate> filter(List<ChallengeTemplate> source) {
        Map<UnknownTarget, Set<String>> unknown = new LinkedHashMap<>();
        List<ChallengeTemplate> usable = new ArrayList<>();
        for (ChallengeTemplate template : source) {
            if (ANY.equals(template.target()) || !REGISTRY_TYPES.contains(template.type())) {
                usable.add(template);
                continue;
            }
            List<String> known = new ArrayList<>();
            for (String token : template.target().split(SEPARATOR)) {
                if (targets.resolve(template.type(), token).isEmpty()) {
                    unknown.computeIfAbsent(new UnknownTarget(template.type(), token), u -> new LinkedHashSet<>())
                            .add(template.id());
                } else {
                    known.add(token);
                }
            }
            if (!known.isEmpty()) {
                usable.add(withTarget(template, String.join(SEPARATOR, known)));
            }
        }
        unknown.forEach((target, templates) -> warn.accept("Ignoring unknown " + target.type() + " target "
                + target.token() + " in daily challenge " + String.join(", ", templates)));
        return List.copyOf(usable);
    }

    /** "*" matches every id; callers add restrictions such as hostile mobs only. */
    boolean matches(ChallengeType type, String target, String id) {
        if (ANY.equals(target)) {
            return true;
        }
        if (!REGISTRY_TYPES.contains(type)) {
            return target.equals(id);
        }
        return Stream.of(target.split(SEPARATOR)).anyMatch(token -> targets.resolve(type, token).contains(id));
    }

    private static ChallengeTemplate withTarget(ChallengeTemplate t, String target) {
        return new ChallengeTemplate(t.id(), t.type(), target, t.amount(), t.weight(), t.description(), t.tier(),
                t.minLevel(), t.maxLevel());
    }

    private record UnknownTarget(ChallengeType type, String token) {
    }
}
