# Changelog

## 1.4.0

- New wardrobe category **Chat color**: five text colors for your chat messages, unlocked at levels 20 to 80. It works
  without any client mod, on NeoForge and Fabric.
- New wardrobe category **Name plate**: five plates behind your name in chat, unlocked at levels 40 to 95. Players see
  plates with Better-UI 4.2.0 or newer, and the plain name without it. NeoForge only.
- Both are also unlocked for players who already passed the level. They get them the next time they join.
- If your config file has its own `cosmetics.catalog`, add the new entries to offer them. See
  [Updating from 1.3.0 or older](README.md#updating-from-130-or-older).
- With Better-UI 4.2.0 or newer a level-up is an animation above the crosshair that shows the new level and what you
  unlocked. Without it, the vanilla title types out "Level N" with the unlock below it.
- At a milestone, coins that the Better-UI reward card shows are not repeated above the hotbar.
- A level-up now also sends you the chat line "Name reached Level N". It follows the level-up title switch.
- Back up your config file and database before you update. Going back to 1.3.0 needs
  [a few steps](README.md#going-back-to-130), or Better Leveling does not start at all.

## 1.3.0

- With Better-UI 3.6.0 or newer you can choose which messages you get, under **Notifications** in its options. There is
  a switch for the level-up title, level-up sound and fireworks, XP and coins above the hotbar, unlocked cosmetics, the
  join, leave and death messages of players, completed challenges and the challenge bar. Everything is on until you
  turn it off.
- The matching switches in `/wardrobe` show and change the same choices. What you had turned off there stays off.
- With that Better-UI version, turning off level-up effects hides all level-up fireworks for you. Other players still
  see yours, unless you had already turned the effects off before this update.
- Cosmetics that you buy or get from staff are always confirmed in chat.

## 1.2.1

- Menu items can no longer be moved by other mods.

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
