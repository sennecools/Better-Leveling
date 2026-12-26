# Changelog

## 1.2.0

- Daily challenges come in three tiers with their own rewards. By default medium pays 50 XP and 7,500 minor units, hard
  90 XP and 15,000, and expert 160 XP and 30,000. The menus show the tier.
- The daily bonus pays 100 XP and 15,000 minor units by default.
- The default daily caps are 300 XP for challenges, 100 XP for the bonus and 650 XP for the global cap. Challenges and
  the bonus still do not count towards the global cap.
- Challenges can be limited to a level range. If too few fit a player's level, that player gets fewer that day.
- Challenge targets can be a list of item, block or entity IDs and `#tags`. Unknown entries are skipped with a warning.
- Rerolling a challenge keeps its tier and never gives one you already have. If nothing else fits, the reroll is not
  charged or counted.
- `/leveladmin resetdailies` is refused once any of the player's challenges today, including the bonus, has paid out.
- The default challenges are a larger set with bigger goals, and some only appear within a level range.
- More titles, badges, gradients, trails, messages and level-up effects, and cosmetic rewards at more levels.
- `maxLevel` can go past the last star tier, up to 10,000. Players then keep levelling after the last milestone and keep
  the last star.
- Existing configs keep their rewards, challenges and cosmetics. The README explains how to switch to the new defaults.

## 1.1.0

- Every player gets one free daily reroll; the default paid reroll price is lowered to 5,000 minor units.
- Unified `/today` menu with daily login claim and streak, remaining daily and level XP, the reset timer, and
  today's challenges and rerolls.
- Names in chat, name tags and the tab list no longer start with the level star; badges, titles and name gradients stay.

## 1.0.0

First release, for Minecraft 1.21.1 on NeoForge 21.1.234 or newer. Server-side only; vanilla clients can join.

### Added

- Levels 1–100 with star ranks, per-source and global daily XP caps, and anti-AFK and basic anti-farm checks.
- XP from logins, active play, mining, combat and daily challenges.
- Automatic daily challenges. The daily bonus offers up to 3 quests from your FTB Quests frontier; the first one
  completed pays. Without an available quest you get a generic bonus. All challenges share one reroll limit.
- Titles, badges, name gradients, trails, join, leave and death messages, and level-up effects.
- Level milestones with cosmetics, coins, extra claim and force-loaded chunks, and homes.
- Menus: `/level`, `/dailies`, `/wardrobe`. Admin commands: `/leveladmin` and `/betterleveling reload`.
- JSON configuration and per-world SQLite storage.
- Read-only API: `BetterLevelingAPI.getProgressionView(UUID)`.
- Optional support for SimpleEconomy, FTB Quests, FTB Chunks, FTB Essentials and Cobblemon.

### Known limitations

- English only.
- Join, leave and death messages appear next to the vanilla lines.
- Default mining blocks cannot be removed individually from the XP table.
- Chunks granted through FTB Chunks stay if Better Leveling is removed.
