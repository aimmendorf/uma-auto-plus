# Built-in Character Presets

UMA Auto+ ships a tuned settings profile for every trainee it supports, in every scenario. Pick a
trainee, hit Start, walk away. This guide explains what a preset changes, how to choose one, and
what to check when a run does not go the way you expected.

Building or editing a preset is a separate job: see [Preset authoring](docs/PRESET_AUTHORING.md).

## What a preset is

A preset is a complete, hand-tuned configuration for one trainee in one scenario: stat priorities
and targets, racing preferences and any curated race plan, skill plans for each buying checkpoint,
training-event picks, and the scenario-specific tuning that scenario needs.

Presets are per scenario, not per trainee. The same character trains differently in URA Finale than
she does in Trackblazer, so each scenario gets its own entry. Applying one sets the scenario at the
same time, so you never have to switch scenario separately.

## Applying a preset

Tap the trainee card on the Home page (or pick a scenario first from the center-button dropdown --
both orders work). The trainee picker opens. Expand a trainee, then tap **Apply** on the scenario
card you want.

A preset overwrites the settings it ships and leaves the rest of your configuration alone. In
particular, these survive a preset switch:

- **Debug Mode and your Discord bot token and user ID.** Presets never touch either.
- **Your skill-spend timing.** The threshold and on/off switch in Skill Settings are yours, not the
  preset's.
- **Your device and display settings, and your own stop points.** The Wait Delay and Dialog Wait
  Delay, the OCR confidence, automatic OCR retry and hidden OCR comparison results, the YOLO Stat
  Detection and Training Analysis Validation switches, the message log and overlay display settings,
  Stop Before Finals, Stop At Date and its dates, Stop On Mandatory Races, and the Crane Game attempt
  switch. A preset applied by hand or by a queue's trainee rotation
  leaves them as you set them, even if the preset lists a value for one of them.
- **Your support-card and scenario event picks.** These depend on your deck, not on the trainee, so
  a preset switch keeps them, except the few Trackblazer scenario events a preset tunes for its
  running style (for example a stat option instead of a hint for a skill that style cannot use).
  For those events the preset's pick replaces yours.
- **Your skill-spend mode and account tier.** Global choices, never preset-owned.
- **Disable Race Retries.** Whether retries may use Alarm Clocks and Carats is your choice. Presets still
  turn on Allow Daily Free Race Retry and Complete Career on Failure.

Everything else in a shipped category is replaced, not merged: if a preset ships a racing plan or a
stat target, its value wins.

Settings are saved immediately, so the bot reads the applied values without any extra step. A green
`Preset "<name>" applied` snackbar confirms it. The selection survives an app restart and a scenario
switch, so it does not quietly reset on you.

Two per-trainee values are re-stamped on every apply: the skill-spend objective and the mood floor.
That is deliberate, so a setting a previous trainee needed can never leak onto the next one.

## Choosing a preset

The picker gives you five signals per row.

**Search.** Type any part of a trainee or outfit name.

**Outfit text.** Each row shows the outfit the way the game titles the card, in brackets, such as
[Rouge Caroler]. Some original outfits have code-like titles, such as [MB-19890425]; that is the
real in-game title.

**Favorites.** Star a row and it pins to the top. Favorites are per outfit, so starring one card
does not star the character's other cards.

**Scenario chips.** Each row shows a chip for each of the five scenarios, colored by fit (an outlined chip means no preset for that scenario):

- Green: a good pick. The trainee's aptitudes suit the scenario. An alternate outfit shows the
  chip only when its own aptitudes and growth bonuses were rated; it does not inherit the
  original outfit's chips automatically.
- Yellow: a mismatch, with the reason spelled out. The preset exists and will run, but the
  aptitudes lock her out of races the scenario expects.
- Neutral: supported, no strong opinion either way.

The same advice appears as a banner on the Home page once a trainee is selected, and inline in the
rotation editor. Starting a known mismatch asks for confirmation first, so a doomed pairing never
launches by accident.

**Validated / Research badge.**

- **Validated**: at least one career on that preset has completed its full arc, start to finish.
- **Research**: the build comes from verified game data (aptitude grid, growth rates, goal chain,
  race calendar, event options), matched to the closest proven build for that archetype, but no
  full career has completed on it yet.

Research is not a warning. It means untested end to end, not badly built.

## Which scenario

Any trainee with a green chip for a scenario is a good pick for it. Beyond that:

- **URA Finale** is the most forgiving and the best-covered. Trainees with curated race plans, dirt
  specialists, and anything with an awkward goal chain generally run here.
- **Unity Cup** and **Trackblazer** run turf-dominant schedules. Trainees with poor turf aptitude
  carry a mismatch advisory for both.
- **Trackblazer** additionally scores on result points rather than a long goal chain, so it suits
  different trainees than URA does. Thin fan-gated Junior race pools are the common reason for a
  Trackblazer mismatch.
- **Grand Concert** presets exist for every trainee. They are derived from that trainee's URA Finale
  build (see below), so they inherit her training identity.
- **Grandmasters** presets exist for every trainee too, each built from her URA Finale preset. What
  changes:
  - Stat targets stay within the Grandmasters caps (1500/1400/1500/1300/1300).
  - Stamina targets are at least 625 on Mile, 850 on Medium and 1050 on Long builds.
  - Power targets are at least 1200 on Sprint, Mile and Medium builds.
  - Skill plans end with Wisdom of the Sun, then Wisdom of the Earth.
  - The Racing Plan is off.
  - Some trainees are limited to certain distances, so scenario races do not land on a weak one.
  - Daiwa Scarlet trains Medium and Vodka trains Mile, to match their scenario races.

## Grand Concert presets are derived

Grand Concert differs from URA Finale in two ways a preset cares about: its stat caps and its own fan goals. So
nearly every Grand Concert preset is generated from that trainee's URA Finale build rather than
written out a second time (Taiki Shuttle's is an early hand-written exception). For a generated
entry, fixing the URA build fixes its Grand Concert twin automatically, instead of leaving a
hand-copied clone quietly stale.

One exception: Gold City's URA builds train Long for her 3200m Tenno Sho (Spring) goal, while her
Grand Concert twins stay pinned to her Mile targets.

Three things change in the derivation:

- The scenario is set, so applying the preset switches to Grand Concert with it.
- The stat targets for her own distance follow the scenario's rating, which scores every stat the
  same way. Sprint, Mile and Medium builds aim Speed at the 1600 cap with Wit and Power close behind
  (1600 Speed, at least 450 Stamina, 1250 Power, 300 Guts, 1300 Wit) and train in the order
  Speed, Wit, Power, Stamina, Guts. They keep a higher Stamina target where their URA build has one.
  Stayers keep their URA weighting and priority, Speed and Stamina included, and only raise Wit to
  1100. A stat target is a weight, not a ceiling: training scores a stat by how far behind its
  target it sits, so raising Speed on a stayer would pull training away from the Stamina her
  longest goal races need.
- Any curated race plan and any declared skill-spend objective are dropped, matching every other
  non-URA preset. A curated plan is tuned to the URA goal chain, and in mandatory-plan mode
  voluntary races happen only on planned turns, so a plan that does not fit the scenario cannot
  recover from a fan shortfall.

## Why some presets look unusual

A preset that reads oddly against a trainee's aptitude grid is usually right for a reason.

**A build that ignores the best aptitude letter.** Training follows the goal chain, not the grid.
Silence Suzuka is built Medium-primary despite her Mile A, because her goal chain is almost entirely
Medium. She is also locked to Front Runner, because her unique needs a clear lead to fire at all.

**A build that ignores the obvious running style.** Copano Rickey is a Pace Chaser: her unique and
her whole innate kit read the back half of the field, so a front build never triggers them.

**Stamina for Long goals.** A Long goal race (Kikuka Sho, Tenno Sho Spring, and friends) reached
short on stamina force-ends the career. Training scores each stat by how far behind its target it
sits, so the Stamina target does most of the work; the priority order adds weight mainly when stats
are about equally far along. Most stayers therefore list Speed first with Stamina close behind.
Trainees with the hardest Long chains, or that once reached a Long goal short on stamina, put
Stamina first.

**A curated race schedule instead of smart racing.** Most presets let the smart-racing scheduler
fill fan gaps dynamically. A trainee gets a hand-built schedule instead when her viable race pool is
too sparse for that to work: dirt specialists, trainees with a near-empty Junior year, and trainees
facing a hard fan checkpoint. Some of these schedules also include the races a trainee's secret
event asks her to win. When a preset runs a mandatory plan, voluntary races happen only on its
planned turns.

**Deliberately buying a negative skill.** A trainee who starts with a built-in stat debuff gets
negative-skill buying enabled, so the buy pass can clear it.

**Skills behind Potential levels.** Plans include each outfit's top-rated Potential skills, ranked
after the gold skills the preset already plans. The bot buys one whenever it is on offer in a career: once you
have raised that trainee's Potential to unlock it, or when a support card offers it. Skills for a
different running style, race distance, or track surface than the preset's are left out, except
Dirt skills in Turf presets that race Dirt in that scenario (through their race plan or character
goal races; Trackblazer has no character goal races).

## When a preset does not behave as expected

**The trainee I picked is not the one that ran.** Start waits until your selection is confirmed
saved before it launches, and blocks the launch with a message if it cannot confirm. If you see that
message, press Start again.

**A setting I changed got overwritten.** Applying a preset replaces the settings that preset ships.
Change it after applying, not before. The exceptions listed under "Applying a preset" are the only
values guaranteed to survive.

**Its race plan did not run.** Check that **Enable Racing Plan** and **Treat Planned Races as Mandatory**
are still on (Racing Settings, Go to Racing Plan Settings). The bot warns at career start when the live settings have drifted from what the
preset applied.

**Its event picks look wrong.** Support-card and scenario event picks are yours, not the preset's,
because they follow your deck. A preset ships the character's own event picks, plus, for most
Trackblazer presets, a few Trackblazer scenario events tuned for its running style. About a third of
trainees ship no character picks and use the automatic option reader in every scenario.

**It force-ended at a goal race.** Almost always stamina against a Long goal, or a fan or
result-point checkpoint the schedule could not reach in time. Check the trainee's advisory chip for
that scenario first: a yellow chip is the bot telling you in advance that the pairing is a bad fit.

**A preset I expected is not in the picker.** The picker lists one row per trainee and outfit.
Favorites pin to the top and the search box filters everything else; clear the search if a row seems
missing.
