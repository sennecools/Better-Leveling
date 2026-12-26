package com.betterleveling.core.config;

import com.betterleveling.core.Checks;

import java.util.List;

/**
 * XP(L) = curveBase + curveLinear*L + floor(curveQuadraticPermille*L*L/1000) to go from level L to L+1.
 * Levels above the last star tier keep that tier.
 */
public record ProgressionConfig(int maxLevel, long curveBase, long curveLinear, long curveQuadraticPermille,
                                int levelsPerStar, List<StarTier> starTiers, List<LevelMilestone> milestones) {

    public ProgressionConfig {
        Checks.range(maxLevel, 2, 10_000, "maxLevel");
        Checks.positive(curveBase, "curveBase");
        Checks.nonNegative(curveLinear, "curveLinear");
        Checks.nonNegative(curveQuadraticPermille, "curveQuadraticPermille");
        Checks.range(levelsPerStar, 1, maxLevel, "levelsPerStar");
        starTiers = List.copyOf(starTiers);
        if (starTiers.isEmpty() || starTiers.size() > maxLevel / levelsPerStar + 1) {
            throw new IllegalArgumentException("starTiers must have 1 to maxLevel / levelsPerStar + 1 entries");
        }
        for (int i = 0; i < starTiers.size(); i++) {
            if (starTiers.get(i).star() != i) {
                throw new IllegalArgumentException("starTiers must be ordered 0..n, found " + starTiers.get(i).star());
            }
        }
        milestones = List.copyOf(milestones);
        int previous = 1;
        for (LevelMilestone m : milestones) {
            if (m.level() <= previous || m.level() > maxLevel) {
                throw new IllegalArgumentException("milestone levels must be strictly increasing in 2..maxLevel");
            }
            previous = m.level();
        }
    }

    public static ProgressionConfig defaults() {
        return new ProgressionConfig(100, 100, 12, 350, 10, DefaultContent.starTiers(), DefaultContent.milestones());
    }
}
