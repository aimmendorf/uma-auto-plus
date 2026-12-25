# Changelog

All notable changes to **UMA Auto+** are documented in this file.

This project is a fork of [steve1316/uma-android-automation](https://github.com/steve1316/uma-android-automation). The fork baseline is upstream **v5.4.8**. For a summary of what this fork adds on top of that baseline, see [README.md](README.md).

New releases start with a one-line summary, then list what you need to do, what is new, changed and fixed, and preset updates, plus removals and known issues when there are any. The layout is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/).

---

## [Unreleased]

## [1.10.4] - 2026-12-25

Fewer interruptions, one retry for lost graded races, correct gold prices.

### Changed

- **Race retries:** a lost G1, G2 or G3 race that is not a career goal is retried once, with the daily free retry or an Alarm Clock you hold. The bot keeps the career's last retry (the last two in Trackblazer) for goals and the finale. Only careers that 1.10.4 starts, or joins before the debut, get this. When you hold no clock, this retry can cost 10 Carats, but only if your Alarm Clock Carat Policy covers the race: G1 only and G1 + Finale cover a lost G1, Always covers all three. The default, Never, spends nothing.
- **Keeping your clocks:** turn on Disable Race Retries (Racing Settings). If you turn it on during a career, held clocks are safe from the next career on. Presets and rotation no longer change it, but a preset may have turned it off before, so make sure it is on. With a preset, only the daily free retry is then used, and a goal race that still fails ends the career. To stop instead, turn off Complete Career on Failure after applying the preset (rotation turns it on again).
- **New stop, career end:** the bot stops if skills picked in an earlier attempt may still be selected on the Learn screen. Press Confirm to buy them or Reset to drop them, go back to the career's result screen, then press Start.
- **New stop, rotation:** if the bot reaches Final Confirmation without picking the trainee, go back to Trainee Select or Home and press Start.

### Fixed

- **Your own settings:** a Trainee Rotation no longer replaces them. After a rotation ends, or the app closes in the middle of one, your settings are as you left them. Settings a rotation replaced before this update have to be set again once.
- **Stuck turns:** a repeating turn gets one Rest before the bot gives up (not on a race day). Trackblazer recovers energy when mood recovery does not use the turn.
- **Skills:** gold prices now include the lower tiers you do not own. Before, thirteen golds were planned far too cheap (thanks to aimmendorf). A skill tap is repeated only after a check that it missed.
- **Skills before the finale:** with the Pre-Finals Plan on, the bot now also buys skills when turn 72 is a goal race, on the first finale turn. Before, it skipped that purchase and points could stay unspent. This also applies when you start the bot during the finale. To skip this purchase, turn the Pre-Finals Plan off.
- **Screens:** hung games, unreadable decks or career modes, slow skill evolutions and loading screens interrupt less.
- **Run queue:** if the app closes after the queue's last career has finished, the next Start no longer plays that career again, and a career with unreadable fans is not counted twice.
- **Planned races:** with Treat Planned Races as Mandatory on, the bot now scrolls through the race list for the planned race instead of checking only the first few rows. If it does not find the race, or cannot confirm that the race is selected, the log says so and the turn goes on. When two races of a turn share a course, like the Japanese Derby and the Japanese Oaks, it checks the fans so the planned one is entered. Akamatsu Sho and Begonia Sho also give the same fans, so it cannot tell those two apart.
- **Alarm Clock Carat Policy:** a change made while a trainee rotation queue runs now holds.

## [1.10.3] - 2026-12-21

A hotfix for the Agnes Tachyon event, whose "Research Gauge UP!" popup stopped Daily Races on 1.10.2, with presets for Daiichi Ruby and Symboli Kris S, skill plans that give priority to skills ready to evolve, and steadier Daily Races, Team Trials, Grand Concert and Grandmasters.

### New

- **Skills:** skill plans now give priority to gold skills marked "Ready to evolve!" (Buy Skills That Are Ready to Evolve in each plan, on by default), and Run Queue Settings adds Evolve Skills On Completion (on by default) to choose whether finished runs evolve skills or pick "Don't evolve" at career end. Runs that stop at the career end screen still leave evolution to you.

### Fixed

- **Events:** the Agnes Tachyon event's "Research Gauge UP!" popup is now closed with Next in Daily Races, Team Trials and the Daily Legend Race, plus a rewards dialog if one follows, so Daily Races no longer stop on it.
- **Daily modes:** Daily Races, Team Trials and the Daily Legend Race check on a fresh screen that Multi-Race, Items Selected and Runner Selection are really the dialog showing before they tap, and wait instead of tapping when another dialog covers it.
- **Grand Concert:** at career end the bot now spends leftover performance points on Lessons even when the career-end skill plan is off, retries a missed read, and closes a Lesson list that opens late.
- **Grandmasters:** in "A Change of Pace with the Goddesses" the bot now picks the fragment colour that fits the Fragments tree it is building, and it also absorbs Wisdom during summer camp. It tells an empty Fragments slot from one it cannot read, counts no slot as free while Wisdom Ready shows, and keeps the slots counted as filled through the turn it absorbs Divine Wisdom. From Year 2 on, a training with an x2 fragment badge gets a small tie-breaker bonus while two or more tree slots are free.
- **Stop before Finals:** after a resume shortly before Turn 72, the bot now counts the turns it played before it could read the date, so it still stops before the Finals.
- **Run Queue:** a cut-off read that keeps part of the first word of the Final Confirmation or Age Confirmation title is no longer taken for a plain Confirmation dialog.
- **Dialogs:** the bot leaves the game's "Do not show again" box unticked on the Rest, Recreation and Infirmary dialogs, so the game's own confirmation setting stays as you set it.

### Presets and game data

- **New presets:** Daiichi Ruby and Symboli Kris S each get a preset for all five scenarios, which makes 600 presets across 120 trainee cards.
- **Game data:** both trainees, their skills and goals, and 11 new skills.

## [1.10.2] - 2026-12-19

A hotfix that makes resumed careers, Stop at Date, skill buying and Grand Concert more reliable, stops the bot from buying an Alarm Clock when it should not, fixes Auto-Select in Legacy Select on phones that draw text slightly smaller, reads the support deck label more strictly, and adds a VirusTotal scan of every release's APKs.

### Added

- **Releases:** the APKs of each release are now scanned on VirusTotal after the build.

### Fixed

- **Resume:** when the bot resumes a career at Start, it now backs out of a confirmation dialog the game restored instead of committing the turn. A career resumed on the mid-career Skill List no longer loops on the discard dialog: the bot drops the picks you had not confirmed and backs out without buying anything, and if the queue still cannot get past that screen, it pauses with your career and queue progress kept. Between queued careers, an unfinished career on the Skill List pauses the queue as not finished instead of being backed out of.
- **Stop:** pressing Stop now always wins over skipping to the next queued career, stopping no longer interrupts the Discord summary, and a Stop or skip no longer starts a daily mode's follow-up step. A Stop pressed while the bot scans trainings or backs out of the Skill List takes effect without another tap.
- **Grand Concert:** the bot reads the date again after every training, race and concert, opens Lessons at most once per turn (also across Stop and Start), and keeps your stats current on every pre-debut turn.
- **Stop at Date:** Stop at Date and Stop before Finals still fire when a second date read on the same turn fails, and with several targets the earliest one wins, whatever order you entered them in. After you resume a career before its debut, a Stop at Date set inside pre-debut is no longer skipped: the bot stops at the first date it can read once it is sure the target has passed, which can be a turn after Debut Day.
- **Skills:** when buying skills, the bot taps Learn only on a freshly checked confirmation and treats a Learn tap that does not go through as failed. Skip also cancels a pending Learn.
- **Grand Concert:** a career is only treated as Grand Concert when the screen really shows it, so a career of another scenario is no longer played as one.
- **Grand Concert:** a Grand Concert screen the bot cannot handle now stops the run without counting the career as finished.
- **Run Queue:** a misread support deck label, such as a stray digit or bar next to the number, no longer starts a career on a guessed deck. With a Required Support Deck set, the bot also checks the deck again before it retries Start Career. Renamed decks still work.
- **Run Queue:** the bot never buys an Alarm Clock between queued careers, on the results screen or while skipping the opening cinematic, and Team Trials, Daily Races and other non-career runs never buy one or confirm a skill purchase. A queue restarted after a crash no longer plays the previous unfinished career under the next run's preset: the queue pauses, and pressing Start finishes that career under its own run. When taps stop working during a queued career and cannot be repaired, the queue report names that cause instead of a general error.
- **Legacy Select:** on phones that draw text slightly smaller, Auto-Select now works when the queue starts from the Home screen, and a Confirm Auto-Select dialog you open yourself while the bot waits on Legacy Select is confirmed instead of cancelled.

## [1.10.1] - 2026-12-13

A hotfix for Grandmasters careers you start by hand, which could be stopped on their first turns as Grand Concert, and for careers of another scenario, which the bot now recognizes more strictly. Queued careers with a renamed support deck no longer stop before Start Career.

### Changed

- **Scenarios:** with Grandmasters or Grand Concert selected, when the top of the screen stays covered at Start (for example by a notification), the bot now says so when it stops, instead of saying the career's scenario button was missing. The career is kept.

### Fixed

- **Grandmasters:** a career started by hand is no longer stopped on its first turns as a Grand Concert career, also when the bot's own notification still covers the top of the screen at Start.
- **Grandmasters:** a career resumed from turn 3 on is no longer stopped as a Grand Concert career when the Tree shows "Wisdom Ready" or the goal text is long.
- **Scenarios:** when the bot is set to URA Finale, Unity Cup or Trackblazer and finds a Grandmasters or Grand Concert career on screen, it now stops, also when a notification covers the top of the screen. With Grand Concert selected, a Grandmasters career under a heads-up card is no longer played as Grand Concert.
- **Run Queue:** queued careers no longer stop at Support Formation when the chosen deck has its own name. The bot now also reads the deck from the page dots under the cards, and still stops if it cannot confirm the deck.

## [1.10.0] - 2026-12-10

The bot now plays whole Grandmasters careers, from the first turn to the final race, with a Grandmasters preset for every trainee. Also steadier racing, with a restart when a race freezes, tighter Alarm Clock and retry limits, and a queue that keeps better count of finished careers.

### New

- **Grandmasters:** the bot now plays Grandmasters (Legacies Immortal) careers from start to finish. It reads the fragment slots and absorbs Divine Wisdom: Blue and Yellow as soon as they are ready, except on low-energy and race turns, and Red held when a special race is up to four turns away and absorbed on race day. It plays the Growth Race, WBC and SWBC special races and the final race, checks for injuries on the finale turns, answers the scenario's own events, and trains toward the scenario's stat caps (1500 Speed, 1400 Stamina, 1500 Power, 1300 Guts, 1300 Wit before inherited bonuses).
- **Grandmasters:** a lost special race or final follows your Alarm Clock and retry settings. The bot never buys an Alarm Clock your settings do not allow, counts every retry it uses, and when no retry is allowed it declines Try Again and carries on with the career. The "G1 + Finale" Alarm Clock option now also covers the Grandmasters final.
- **Run Queue:** each trainee in a rotation can now have its own Support Deck (Deck 1 to 10) and its own Preferred Borrow, a card or character name pinned ahead of the Smart Borrow list (only used when Smart Borrow is on). Leave them on the default to follow the queue setting.

### Changed

- **Racing:** Preferred Terrain and Preferred Race Distances moved from the Racing Plan page to Racing Settings and no longer need the Racing Plan. Standard racing and fan emergencies now pick matching races first. With a Preferred Terrain, an off-surface race is entered only when none match and the trainee has B+ aptitude on that surface. With Preferred Race Distances, off-distance voluntary races are skipped when none match, while required fan or trophy goals, goal race points, fan emergencies and Force Racing still fall back. Force Racing overrides the terrain lock when nothing else matches.
- **Racing:** Disable Race Retries now also stops Alarm Clock purchases with Carats. A Try Again dialog that does not match a race the bot saved is not retried: it is cancelled, or, with Disable Race Retries on and Complete Career on Failure off, the bot stops and leaves it open. Alarm Clock retry counts are saved before each tap, so a failed save or a restart no longer repeats an Alarm Clock retry already counted.
- **Run Queue:** a finished career is now counted once. A restart, a Stop or a killed app between the end of a career and the next run no longer credits the same career to two runs, and a run whose career did not finish stays pending. After the last run, the saved queue is cleared before the Daily Extras, so a kill there cannot resume a finished queue.
- **Run Queue:** Team Trials, Daily Races and other non-career runs no longer try to finish a career, and a career that just ended is finished and taken back to Home before a trainee rotation switches to the next non-career run.
- **Run Queue:** cold-started runs confirm that a career is running only from screens that show one, including Unity Cup showdown screens, and not from setup or unknown screens. A saved queue record no longer counts as a running career when the game is on a setup screen.
- **Run Queue:** with Stop Queue on Error off, a career run that still fails after its retry while its career is unfinished now pauses the queue instead of moving on to the next run while that career is still open. The queue report says the career is kept, and Start continues it. Runs that fail before a career starts, and daily tasks (also when resumed), still move on to the next run.

### Fixed

- **Racing:** a race that freezes after Skip, with no controls coming back, is now restarted once per turn instead of waiting out its time limit. When the 210-second race limit runs out on a static venue scene, the bot restarts the game directly. Both checks ignore frames of another app in front, and they work on dark letterboxed race scenes, where the bot taps the picture centre. The restart allowance and Try Again retries are saved, so a restart does not reset them.
- **Racing:** when scrolling the race list drifts onto an empty page, the bot goes back to the last page with races it can enter instead of ending the search, and a failed upward swipe is retried once.
- **Racing:** Unity Cup showdown retries after a restart are bounded and escalate to the unknown-screen recovery instead of re-entering with fresh timers forever, and non-showdown mandatory races are kept.
- **Careers:** Skill Evolution with several skills now taps each skill's own selection, scrolls to cards cut off at the bottom of the screen, and falls back to "Don't evolve" per skill when one cannot be read, keeping choices already made.
- **Careers:** on a low-energy turn where the Choose Recreation Partner list has no outing to start, the bot now closes both the partner list and the Recreation window (retrying a missed tap, and also when the app restarts on that screen) and rests, instead of spending the turn on a Recreation with the trainee.
- **Run Queue:** between careers, a dialog with OK and Cancel the bot does not know is cancelled instead of tapping OK, and Purchase Daily Race Ticket and Purchase Alarm Clock dialogs are cancelled unless your settings allow the buy. While finishing a career back to Home, the bot never buys an Alarm Clock with Carats and does not tap through a Spark confirmation.
- **Run Queue:** the game's quit dialog is matched on "Exit this game" and "Close this application" as well, with fewer false matches, and Home is not mistaken for ready while a Date Changed or Notices banner, the title screen or an Uma Outing banner covers it.
- **Run Queue:** the Quick Mode choice you configured is applied after a cinematic skip too, instead of a blind Confirm on the game's remembered row.
- **Run Queue:** the support deck type counts are read for a 6-slot formation, a count badge without a readable digit counts as unread instead of zero, and the deck is checked again after the borrow picker.
- **Run Queue:** when a problem stops the queue, the log and the Discord alert now give the same reason and next step as the queue report on Home.
- **Grand Concert:** the main screen is recognised when an animated chibi covers the Races button.
- **Settings:** support event overrides saved under "Ancestors & Guides" carry over to the card's in-game name, "Progenitors and Guides".
- **App:** the Skill settings include a few skill icons that were missing from the app.

### Presets and game data

- **New presets:** every trainee now has a Grandmasters preset, which makes 590 presets across 118 trainee cards and all five scenarios. Each is derived from the trainee's URA Finale build, without its Racing Plan, with the Grandmasters stat caps as the most a target can ask for, Stamina targets of at least 625 (Mile), 850 (Medium) or 1050 (Long), Power at least 1200 for Sprint, Mile and Medium, Wisdom of the Sun and Wisdom of the Earth last in the skill plans, and distance locks or a different training distance for the few trainees whose goal races would otherwise put the special races on a weak distance.
- **Game data:** the Grandmasters events, including Those Who Ran Before and the WBC and SWBC invitations.

## [1.9.1] - 2026-12-03

The bot keeps up with the game's latest update: the post-career Skill Evolution screen and its "EVOLVED!" animation no longer stop the queue, and the 2nd Anniversary screens and the monthly Club ranking popup no longer trip it up. Also new presets for Twin Turbo, Mr. C.B. and Shinko Windy, steadier training and racing, and safer stops.

### New

- **Careers:** after a career ends, the bot now handles the game's Skill Evolution screen. For each skill it picks the first evolution on offer, or "Don't evolve" when it cannot read the options, confirms, and taps through the "EVOLVED!" animation that follows, instead of stopping the queue there.

### Changed

- **Rewards and Club:** Buy the Daily Sales selects every item as soon as the list opens instead of scrolling through it first, since Daily Sales items always cost Monies. It still buys nothing if the total cannot be read or is more than the Monies you hold.
- **Training:** when Speed's failure chance is over every limit, the bot now reads the other trainings before resting, so one within its limit (usually Wit) can still be trained. It rests only when none is, except before a long goal race as described below.
- **Training:** from the Classic year (in Unity Cup, from the Senior year), a trainee heading for a 3000m or longer goal race who is still short of the Stamina it needs now rests when tiredness puts Stamina training over the failure chance limit, instead of training something else, as long as the race is at least two turns away.
- **Training:** the 3200m goal Stamina floor now aims for 550 unless the trainee owns a distance- and surface-matching recovery skill (450 with one), ramps from half 20 turns out, and skips Trackblazer.
- **Skills:** "Track Surface for Skills" now defaults to "Auto (Trainee Surface)", matching the trainee's dominant surface so turf trainees skip Dirt skills during normal and default career-end Rank buying.
- **Racing:** the Alarm Clock policy text now explains that retries only come from Try Again, using the career budget on lost goal races and at most one retry otherwise.
- **Team Trials:** with the opponent setting on Bottom or Random, an opponent showing the "With Every Win!" bonus is picked instead. Top and Middle keep their row.
- **Grand Concert:** when buying a technique, the bot prefers one that keeps the next song affordable, and the "buy nothing before the concert" hold now applies on the concert turn instead of the turn before.
- **Errors:** Carat purchase and age check prompts (also in Daily Extras and Daily Legend Race), unplayable scenarios and Session Errors during a career now stop the bot with a clear reason and tap nothing. Between careers, with no career in progress, a Session Error is answered once with Title Screen as before; otherwise the bot stops.
- **Errors:** the game's Data Update prompt now stops the bot during careers, between runs, and in Daily Extras and Daily Legend Race, tapping nothing. Tap Title Screen in the game yourself, let the download finish, then press Start.
- **Run Queue:** when the bot gets stuck between careers on a screen it knows, the queue report now names that screen (such as the Skill Evolution dialog or the Sparks screen) instead of saying the game stopped responding, and it says so when the screen was not recognised.
- **Run Queue:** the report for Stop before Finals and Stop at Date gives the turn the bot actually stopped on, and names no turn when the date could not be read.
- **Settings:** Export leaves out every bundled reference table, scenario events included.
- **Settings:** Import preview hides Discord tokens and pairing codes and updates older backups before showing differences, so older files do not show false changes or expose secrets.

### Fixed

- **Training:** the failure chance is read from the selected training's own bubble, and a training whose failure chance cannot be read is skipped instead of taking another training's value.
- **Team Trials:** during the weekly tallying period, when Team Race is greyed out on two frames in a row, Team Trials ends for that run and the Legend Race and Daily Extras still follow, instead of the bot tapping the dead button until it stopped with an error.
- **Grand Concert:** songs are counted for the right concert cycle and Lessons visits get the right turn, also when a step moves the turn before the date is read, and a later date read corrects a no-buy mark that would have skipped the next visit.
- **Grand Concert:** buying a song mid-visit now updates the current concert cycle right away instead of keeping outdated turn counts.
- **Trackblazer:** conserving a Good-Luck Charm no longer blocks energy items, and high-failure trainings are rechecked before spending Megaphones or Ankle Weights when no charm is planned or one fails to apply.
- **Trackblazer:** item confirmation now verifies both taps before updating inventory, rejected training picks no longer wipe failure checks before a fallback training, and Reset Whistle picks also check skipped trainings.
- **Trackblazer:** duplicate items in the shop priority list no longer distort inventory limits.
- **Trackblazer:** the Megaphone and shop turn counters now advance only when the turn really advanced, and the Megaphone no longer loses an extra turn on the finale and mandatory race turns.
- **Trackblazer:** when item use is stopped for a turn, mood recovery falls back to the normal check instead of waiting for items that will not be used.
- **Run Queue:** between careers the bot no longer takes the Missions screens for Home, and it taps the Home tab to leave them and other menu screens with the bottom bar, such as Event Missions and the Veteran Roster. On an unrecognised screen it restarts the accessibility service unless it saw its own tap arrive.
- **Run Queue:** a stop the bot requests while it is still setting up a run is reported as that stop with its reason instead of as an unhandled exception.
- **Run Queue:** when a queued run cannot reach its career at all (navigation fails before a career starts), the queue now stops with that run still pending, so the next Start tries it again instead of counting it as an errored run and moving on. A stop before run 1 reads "before run 1".
- **Run Queue:** between careers, the game's quit dialog (for example after a Back press) is closed with Cancel instead of being read as a results screen whose OK button quits the game.
- **Run Queue:** when the game stays on its loading or Connecting screen for 10 minutes with no error, the queue now pauses at that run and says to close the game fully and open it again (or restart the emulator or device if it stays stuck), then press Start. Before, the bot waited another 10 minutes, went on to the next run and tapped the frozen screen until the queue stopped with an unrelated reason.
- **Run Queue:** a different queue no longer picks up the progress of a stopped one. A stopped or interrupted queue now resumes only with the settings it was started with. If you changed trainee, scenario, training, skill, racing or Run Queue settings (also through an import), Start begins a new queue at run 1, and the Home banner says so before you press it. A trainee rotation queue checks its Run Queue settings only. An app update installed by hand can have the same effect.
- **Rewards and Club:** Club item requests no longer fail when one letter of the item name's ending ("Winner's Sash" or "Racing Shoes") is misread on the confirm screen.
- **Rewards and Club:** the Shop button on Home is found on the 2nd Anniversary "Special Shop!" layout, which covers its "Shop" label.
- **Rewards and Club:** the monthly "Club ranking results" popup that shows on the first Club visit of a month is closed (never Rewards) instead of ending the Club step with "Club screen did not appear".
- **Profiles:** renaming the active profile keeps it selected and active.
- **Careers:** a game that froze on the main career screen is now restarted (still at most twice per run) instead of the bot looping or stopping with a request to rest in the game. On Android 14 and newer the bot can still only bring it to the front once. When the same turn keeps coming back without progress, the bot stops the queue with a reason that names the turn.
- **Careers:** Stop before Finals and Stop at Date are now also checked on mandatory race days (including Turn 72 goal races and the Unity Cup final), not only on the main screen, and only when the date was read cleanly on that turn. If the turn 72 date is never read, Stop before Finals fires at the finals instead. Resuming on or past the stop turn continues cleanly.
- **Careers:** scenario mismatch checks now run after resumed launches, launches starting past Scenario Select, and race-day re-entries, catching wrong-scenario careers before playing a turn.
- **Skills:** Optimize Skills and skill filters now require matching all chosen distance, style and surface preferences together, and skills whose buy tap the game refused are skipped during career-end replanning.
- **Skills:** In Adaptive mode, the career is no longer finished while a buyable skill row is unreadable, since finishing discards unspent skill points. One exception: a single unnamed row that stays unreadable in the same spot is logged and set aside, so some points may stay unspent. Unreadable skill points no longer end buying early as zero SP, and failed critical-race scans no longer loop on one turn.
- **Skills:** the bot waits briefly for the skill list to finish loading before buying, and its other checks no longer press the skill list's green Confirm button as if it were Next.
- **Skills:** a skill the game renamed ("1000% Output!" is now "10000000% OUTPUT!") is found under either name in skill plans and spark reads.
- **Racing:** a race planned as mandatory in the Racing Plan is now entered by name even with fan farming off or in the Junior Year, instead of the bot's usual pick (rival first, then prediction, then fans). If the planned race is not on the list, the bot skips racing that turn. Force Racing still comes first, and with fan farming off so does an unmet fan goal near its deadline. Races picked by the usual selection now show their real name and grade in the log instead of no name and OP, so the Alarm Clock options "G1 only" and "G1 + Twinkle Star Climax finale" can now also buy an Alarm Clock to retry such a G1 race when it is lost (default still Never).
- **Racing:** extra races now respect the G1 trophy gate (including in Grand Concert) and Trackblazer's Finals, Summer and locked-race guards, and Pre-OP or blank race filters no longer drop eligible races.
- **Racing:** mandatory planned races now verify which race row was actually tapped before recording its grade, fans and log line, preventing a mis-tapped G3 from triggering a G1-only Alarm Clock retry.
- **Racing:** Extra Race fan counts now reconcile stray digits against the current turn's race catalog, preferring the fewest changes so misread numbers no longer outscore higher-fan races.
- **Daily Races and Rewards:** Daily Races no longer stops on the login reward screens (such as the Anniversary Countdown and Login Bonus) when the daily reset comes during a run: it skips them and carries on, and so does Daily Extras on its way back to Home. When Collect All in Missions earns an outfit, the bot closes the "Obtain Outfit" popup, counts the tab as collected and goes on to the other tabs.
- **Run Queue:** Home and the "Delay Between Runs" text now say that the wait between two runs normally comes after the next career has started. To stop before the next career starts, use Stop after this career.
- **Run Queue:** in a trainee rotation queue, the settings list printed at the start of each run's log now shows that run's trainee preset and scenario instead of the settings on the Settings page.
- **Run Queue:** single-run stops now show their real stop reason (including recovery failures, loading stalls, finals and date stops and post-career Rewards and Club prompts) without showing rotation advice or hiding errors.
- **Run Queue:** switching between two outfits of the same character in a trainee rotation now updates the expected trainee name, and rotation launches verify the picked scenario matches the slot.
- **Run Queue:** when starting a career, the trainee search now reads the whole trainee list on large rosters instead of stopping after about 55 trainees, and says so when a list is too long to finish in one launch. If you own the trainee only in an outfit that has its own preset, the stop now says so and names that preset, instead of blaming name matching.
- **Settings:** partial loads and imports no longer alter default settings, rapid saves stay in order, and active preset labels, numeric profile names and pairing codes survive app restarts.

### Presets and game data

- **New presets:** Twin Turbo (Turbo Engine! Full Throttle!) and Mr. C.B. (Clear Bliss) have research-graded presets for all four scenarios, which with Shinko Windy below makes 472 presets across 118 trainee cards. Twin Turbo runs as a turf Front Runner, and her URA Finale preset covers the fan goal on turn 29, the goal of three top-3 finishes in G3 or higher races by turn 57 and the Arima Kinen. Mr. C.B. runs as a turf End Closer and aims at the Classic Triple Crown races and the Takarazuka Kinen, Tenno Sho (Autumn), Japan Cup and Arima Kinen goals.
- **Game data:** updated to game version 1.36.0, with the new trainees' events, objectives and Grand Concert fan goals and the new skills, support cards and events.
- **Game data and new presets:** Shinko Windy (Wicked Punk) is in, so the bot knows her events, objectives and Grand Concert fan goals, and she has research-graded presets for all four scenarios. She runs as a dirt Mile Pace Chaser: her URA Finale preset races dirt from Junior on for the 3000 fans due at the start of her Classic year and aims at the four dirt Mile G1s her secret event asks for. Unity Cup and Trackblazer show a caution for her turf F aptitude.
- **3200m goal presets:** Eishin Flash, Inari One, Air Shakur and Biwa Hayahide (every card) now aim sparks at Speed and Stamina for Tenno Sho (Spring) in URA Finale, Unity Cup and Grand Concert.
- **3200m goal presets:** their URA Finale and Unity Cup presets (plus Biwa Hayahide in Grand Concert) also train Stamina second, and Inari One's Stamina target rises to 800.
- **Turf presets:** Inari One (both cards) no longer plans Dirt skills in Trackblazer, where character goal races do not run, keeping planned Dirt skills only in Turf presets that race Dirt.

## [1.9.0] - 2026-11-17

The bot reads every screen at a fixed size, so it can run at other screen sizes (Grand Concert still needs 1080 wide), with sturdier spark rerolls and training reads, fewer stops after the daily reset and on slow screens, smarter Grand Concert fan racing, optional Daily Sales buying, and presets for three new trainee cards.

### New

- **Rewards and Club:** new setting "Buy the Daily Sales", off by default. After Daily Races, Team Trials or your last career it buys every item only when all cost Monies, and nothing if a page was unread.
- **App:** if the app restarts after the bot was killed mid-session (low memory, a crash, a reboot), a notification says so at once instead of waiting until you open the app.
- **App:** after your third finished career the app asks once for a GitHub star; never while the bot runs.

### Changed

- **Phones and screens:** the bot now reads every screen at a fixed 1080-wide size and maps its taps back to the real resolution. 1080x1920 reads as before. Grand Concert still needs a 1080-wide screen.
- **Phones and screens:** if the game draws text smaller than MuMu at 240 DPI (such as at 480 DPI or on a Galaxy A13), more labels and buttons are found at slightly smaller sizes; MuMu at 240 DPI is unchanged.
- **App:** the progress notification now updates silently instead of popping up over the game every turn.
- **Skills:** one or two turns before a goal race of 3000m or longer, the bot buys one recovery skill if the trainee owns none that suits their running style, for trainees whose goal races it knows.
- **Training:** before a goal race of 3000m or longer, the bot trains Stamina when it is below what the race needs (300, or 450 from 3200m), from the second year (the third in Unity Cup), for trainees whose goal races it knows.
- **Sparks:** before spending 30 TP on a reroll the bot reads the spark list twice and keeps the original sparks if the reads differ; a name read differently or missing its first letters (such as "it" for Wit) no longer wastes a reroll.
- **Sparks:** a Turf spark no longer counts as a useful pink, so the bot stops keeping a weaker set or skipping a reroll for one; every turf runner already has Turf A.
- **Grand Concert:** while there is still time to earn the fans, the bot trains and follows your racing settings instead of racing for fans, so it no longer races from the first Junior turns.
- **Grand Concert:** when it must race for fans, it picks a race the trainee suits over one that only pays more on paper, and keeps watching later fan goals after an earlier one is met.

### Fixed

- **Training:** gains are read whole: repeated digits (+11, +22), both digits at 1080x1920 (+13, +15), small side gains (+3, +6), and gold gains whose bonus 8 looks like a 6 or that sit next to the trainee's art (+24, +25). A correct Power gain on Guts training is no longer raised.
- **Training:** a gain the bot still cannot read is estimated on the low side from the game's own gains instead of guessed 10 higher.
- **Training:** the failure chance is read after its bubble has finished sliding in, so a training is no longer judged on a half-drawn bubble.
- **Run queue:** fewer unexplained stops after a career or a trip through the menus ends (one hit even between two careers), and an error that stops the bot between careers is reported as one instead of "Queue was stopped during navigation".
- **Daily reset:** the bot no longer stops on the popups the game shows after it: between careers it closes the Daily Sale offer with Cancel and never opens the Shop.
- **Daily reset:** the Uma Outing Login Bonus and Gauge MAX popups are tapped through, also during Daily Races.
- **Errors:** a Session Verification Error is handled like a Session Error: between careers the bot can return to the title screen and carry on; in a career or the daily modes it stops with a clear reason.
- **Sparks:** race sparks such as Arima Kinen and Satsuki Sho, and scenario sparks, count as races instead of skills, so a 3-star race spark on the original set is no longer thrown away for a better blue.
- **Sparks:** a spark for a skill in your enabled skill plans counts as wanted when the skill has a ○ grade, such as Left-Handed ○.
- **Sparks:** skill, race and unique spark names that lose their first letter on the selection screen are repaired from the earlier read, so a planned skill spark still counts and kept sparks are recorded in full.
- **Sparks:** a career that ends with 11 or more sparks no longer stops the queue on Keep Sparks when the game ignores a swipe or the list has not settled yet.
- **Sparks:** the queue no longer stops when the game is slow to leave the spark selection screen; the bot waits.
- **Career start:** when the game is slow to leave Scenario Select, the bot waits for the next screen instead of pressing Next again or tapping the scenario arrow, so a busy PC no longer stops the queue.
- **Racing:** races are matched when the distance reads with an extra letter ("2000Om", seen on Nakayama, Fukushima and Morioka) or the race is drawn on another venue's course (a JBC race, a trainee's own Satsuki Sho, Tenno Sho or Takarazuka Kinen), and Ooi is spelled "Oi".
- **Rewards and Club:** after Club the bot waits up to 20 seconds for Home instead of stopping, closes the "It hasn't been 8 hours" notice and goes on with Presents, Missions and Daily Sales; Collect All taps every Missions tab and counts a "Rewards Collected" title.
- **Rewards and Club:** the Club item request is no longer skipped when the Queen Elizabeth II Cup Winner's Sash is read without its second "I".
- **Skills:** the skill list no longer mistakes a ◎ skill for its ○, and counts the ○ as owned when its ◎ shows.
- **Errors:** when the game asks for an update from the store the bot stops and taps nothing, and it no longer taps inside the button row of a dialog it does not know (that once opened the store).
- **Errors:** when Android shows its "isn't responding" dialog for the game, the bot presses Close app and relaunches instead of waiting; it never presses Wait, and a game that hangs on every launch still stops the run.
- **Grand Concert:** a resumed career whose scenario cannot be proven is stopped and kept instead of played, and the scenario search on Scenario Select is bounded, ending with a message to check for an update.
- **Career history:** the career-end fan count is read when the text reader splits its digits or misreads 0 and 1; a career whose end steps rerun after a restart or the daily reset is no longer counted twice, and unread skill points show as unknown, not 120.

### Presets and game data

- **Game data:** six new support cards and the skills now released on the global game are in, and skills and outfits the global game does not have yet are no longer offered.
- **New presets:** Daitaku Helios and the newly released Mejiro Ryan (Marguerite Latte) and Ines Fujin (Melt Your Heart) outfits, research-graded for all four scenarios (460 presets across 115 trainee cards).
- **Daitaku Helios** runs as a turf Mile Pace Chaser; her URA Finale preset races Mile and Sprint races in her first two years for the 15000 fans her Classic Mile Championship needs.
- **Mejiro Ryan (Marguerite Latte)** races and buys skills as a Pace Chaser, the card's own style.
- **Ines Fujin:** the base presets now plan her own card's skills (With All My Soul, Slipstream, Moxie) instead of those of her Melt Your Heart outfit.
- **Grand Concert presets:** Sprint, Mile and Medium trainees now aim Speed at the cap with Wit and Power close behind; stayers keep their URA weighting apart from a higher Wit target.
- **Mejiro McQueen:** all three outfits buy recovery skills before inherited unique skills mid-career, and train Stamina first in URA Finale, Unity Cup and Grand Concert. Frontline Elegance is now marked as a good fit for Unity Cup.
- **Skill plans:** the Sweep Tosho and Hishi Akebono presets, and the Sakura Bakushin O Trackblazer presets, now plan a top-rated skill from their own card that they left out, replacing their weakest plain skill.

### Removed

- **Presets:** the four farming presets (Legacy Farm, Blue Farm) are removed. Current settings keep working until you apply another preset; a queue row naming one asks for a new preset before it starts.

## [1.8.0] - 2026-10-29

### Highlights

- **New, off by default: Daily Legend Race.** In Settings, "Race the Daily Legend Race" races your free daily Legend ticket once after Daily Races or Team Trials, on the legend you pick under "Legend To Race" (default: the first legend that can still unlock a star). It never buys a ticket.
- **Rewards and Club also run after the last career of a run.** With "Collect Missions and Presents" or "Make the Club Item Request" on, the bot now does them after a run's final career too, not only after Daily Races or Team Trials. It still never donates.
- **A run queue started on the Club screen no longer stops.** The bot taps Home once and goes on to the CAREER button.
- **The Club item request is steadier.** A sash name cut off at the front is read as unknown, a sash read twice with different counts keeps the larger count, the two sashes you hold fewest of are read again before asking, and a stuck Item Request is reopened once.
- **Game update:** Hokko Tarumae, the released Narita Brian (Ravenous Wolf), Satono Diamond (Jade's Prosperity) and Kitasan Black (Crane's Ambition) outfits, six support cards and updated skill rankings are in, each trainee with research-graded presets for all four scenarios (452 presets across 112 trainee cards). Hokko Tarumae runs as a dirt Pace Chaser: her URA Finale preset races dirt from Junior on for the 5000 fans due in the Classic spring, and Unity Cup and Trackblazer show a caution for her turf G aptitude.
- **Also:** a race forced by a turn-start "not enough fans" popup is kept for that turn unless Grand Concert's fan rule defers it, and on tall 1080-wide phones the fan and trophy goal counters are found at slightly smaller sizes.

## [1.7.5] - 2026-10-23

### Highlights

- **Long runs keep going.** On MuMu (Android 12) the system stopped freeing the bot's unused memory on long runs. The bot now frees it itself; short peaks above 1 GB can still happen.
- **Team Trials and Daily Races stop less.** Team Trials taps past the "NEW HIGH SCORE!" banner, closes the "Story Unlocked" dialog (also in Daily Races and careers) and passes the weekly class result screen instead of stopping. Daily Races waits for its result screens and reads an empty ticket counter correctly.
- **Grand Concert skill points** are saved for an offered gold skill, bought as soon as it is affordable, and spent before the Finals instead of staying unspent, including when the gold was first held on turns 72 to 74.
- **New, off by default: Rewards and Club** in Settings. After Daily Races or Team Trials the bot can collect Missions and Presents and request a Club item: a kind of Racing Shoes, one Winner's Sash, or the Winner's Sash you hold the fewest of. It never donates or spends anything, and the fewest-held choice asks for nothing if a count cannot be read. A Winner's Sash list whose rows were all read counts as read even when one title was misread on a screen.
- **Phones:** on 1080-wide phones that draw the game's text smaller than MuMu, such as a Galaxy A13, labels are read again at slightly smaller sizes. The log warns at Start when the screen capture is smaller than the screen, and Home warns when a 1080x1920 screen is not at 240 DPI.
- **Also:** the story event's "Event Home" popup and the first-time "New Scenario" popup are closed, and the Trackblazer shop is waited for.

## [1.7.4] - 2026-10-12

### Highlights

- **Daily Races and Team Trials play a whole session.** Daily Races spends all tickets in one multi-race. Team Trials plays until your Race Points run out or your Max Matches Per Session is reached.
- **A frozen game is restarted** in careers, Team Trials and Daily Races. On Android 14 and newer the bot can only bring it back to the front.
- **Grand Concert** uses the Infirmary now. When the concerts are behind schedule it trains instead of racing while enough race turns are left to earn the next fan goal.
- **A Recreation date the bot cannot start is closed and it rests instead,** so low energy no longer repeats the same turn.
- **Careers log one plain line per race** saying which race and why ("unread" when the name was not read), including the Grand Concert fan goal or gate behind a race.
- **Fewer false stops and better reads:** healthy rests and outings no longer stop a run, a training tab is tapped once, gains and stats keep their digits, the score estimate reads skill tiers like the game, and Oka Sho keeps its G1 grade.
- **Run queue and bug reports:** a stopped queue resumes on the right slot and run, and Start works from Legacy Select or Support Formation. **Share bug report** on Home zips logs, a device report and your settings without secrets, and **Save to Phone** in Settings keeps a file in a folder you pick.
- **Also:** the trainee scan reads the last roster row on tall phones, Zenno Rob Roy's URA Finale preset is validated, a few event and preset picks are fixed, and a race the 17:00 game reset sends back to Home is left cleanly.

## [1.7.3] - 2026-10-09

### Highlights

- **Zenno Rob Roy presets.** Zenno Rob Roy now has presets for URA Finale, Unity Cup, Trackblazer and Grand Concert. She is built as a Pace Chaser for Medium races. Her URA Finale preset races the Junior Medium calendar to reach the 5000 fans her career asks for early in the Classic year, and her last three goal races must be won. The presets are research-based and show the Research badge. The roster is now 436 presets across 108 trainee cards.
- **More training events are recognized:** those of Daiwa Scarlet's and Vodka's newest outfits, of the [Are You Merry?] Air Groove and [Glad Tidings] Narita Brian support cards, and of Sakura Laurel's support cards. Before, the bot took the first option for them.
- **Safer trainee pick.** The bot no longer takes a trainee's other outfit when the game's name banner is read with a small slip. If the only outfit you own is another one, the run still stops before Start Career and tells you which preset to pick.

## [1.7.2] - 2026-10-08

### Highlights

- **Grand Concert plays on phones.** On screens 1080 pixels wide and taller than 1920 the bot now plays Grand Concert careers, finale included, and can reroll sparks at the end.
- **Grand Concert tutorial:** the bot answers its "Are you sure?" question and moves on instead of reopening the menu over and over.
- **The app's screens fit phones.** Pages, the menu and the Home log no longer hide behind the navigation bar, the last preset trainee and the Grand Concert Quick Mode option can be tapped, and the keyboard no longer covers the log search. The Alarm Clock option names are readable in dark mode, page titles and the Settings buttons are no longer cut off, and the reset dialog in Settings shows its full text.
- **Racing:** a goal that needs a G1 race, or a race of G3 or Pre-OP grade or higher, now enters only races that count for it, and close to its deadline it also enters one marked with a single star instead of ending the career.
- **Restore TP with Items, Allow Carats for TP Restore and Auto-Reroll Sparks** are now visible in Run Queue Settings without a run queue. The bot already used them for single careers.

## [1.7.1] - 2026-10-07

### Highlights

- **Start no longer freezes on phones with Android 14 or newer.** Before, choosing "Entire screen" showed no floating button and Android reported the app as not responding.
- **Careers run on phones:** on screens 1080 pixels wide and taller than 1920 the bot now places its taps and reads correctly. On screens other than 1080x1920 the optional spark reroll is skipped and the bot keeps the first spark set.
- **Grand Concert needs 1080x1920 for now:** on any other screen size it stops before Start Career without spending TP.
- **Stuck taps on a phone:** a run that stops because Android stopped delivering the bot's taps now says to turn UMA Auto+ off and on again in Settings > Accessibility, instead of asking for an adb permission.
- **The opening "Would you like to skip this scene?" question is answered** (it appears on a fresh game install), and a cinematic that ends mid-tap no longer stops the run.
- **Training gains:** a "+4" is no longer read as "+41".
- **Skill buying:** the bot no longer buys a skill's upgrade while logging it as the negative (×) skill, and never fills rank spending with negative skills.
- **Easier phone setup:** Android lists the accessibility service as "UMA Auto+" (if you already turned it on, it stays on), the README explains the "Restricted setting" step for Android 13 and newer, the Home page, log and README say which screens work, and the log warns at Start when the floating button may cover the goal banner or the buttons at the bottom.
- **Dialogs use the screen width** instead of a narrow column, such as What's new.

## [1.7.0] - 2026-10-05

### Highlights

- **Grand Concert is fully supported:** no experimental label, and it runs unattended like the other scenarios.
- **Presets for every released Global trainee outfit,** in all four scenarios, shown the way the game titles them.
- **Sturdier queues:** Stop keeps your queue, the bot stops a career it can tell is of another trainee or scenario instead of playing it with the wrong settings, and a frozen game is restarted for you.
- **Smarter careers:** lost goal races are retried, hinted trainings no longer beat much better ones, and the last skill points buy the best skills.
- **Dashboard in one double-click** on MuMu for Windows, and it fits phone screens.

### What's new and changed

- **Grand Concert is fully supported:** no experimental label, and it runs unattended with queues, trainee rotation and TP restore.
- **Dashboard in one double-click on MuMu for Windows:** extract `UMA-Auto-Plus-Open-Dashboard.zip` and run `open-dashboard.cmd`; it also fits phone screens and shows a course map for every career scenario.
- **Presets for every released Global trainee outfit:** 107 trainee cards, all four scenarios, shown the way the game titles them, such as [Rouge Caroler]. If you own an outfit but not its base outfit, apply the outfit's own preset.
- **Aston Machan and Seeking the Pearl carry a Trackblazer caution:** few winnable races after Junior.
- **Presets race the style their skills are for:** several, including Oguri Cap, Tamamo Cross and Special Week, switch running style, and outfits plan their top-rated Potential skills.
- **Gold City's URA Finale presets train for her long goal races:** Gold City (Autumn Cosmos) and Gold City (Authentic / 1928) now aim for Long distance targets with more Stamina, a better chance at the 3200 m Tenno Sho (Spring) goal; their Grand Concert presets are unchanged.
- **A lost goal race gets more tries:** the bot retries it with free retries and Alarm Clocks while the career's retry budget lasts; the new Alarm Clock option **Goal races only** buys one only then (default still Never).
- **Skill hints no longer cost you big training turns:** a hinted training is taken only when it is at least 75% as good as the best one that turn.
- **A higher rating from the last skill points:** with most presets, they go to the skills that add the most rating.
- **Better training event choices** with Prioritize Energy Options on: energy is strongly preferred below 50% and weighed against other rewards above it.
- **Skill buying is more reliable:** six gold skills that could not be bought after their white version now can, double-circle upgrades are read correctly, and a buy that spends your last Skill Points counts.
- **A trainee the bot cannot start is skipped, and the queue says why:** in a rotation the run is skipped and the rotation goes on, while a queue without a rotation stops.
- **A frozen game is restarted for you,** up to twice per run; on Android 14 and newer the bot brings it to the front once, then asks you to close and reopen it.

### Fixed

- **Stop keeps your queue:** pressing Stop in the middle of a career or while the next run launches keeps it, and Start within 24 hours continues it; tap Discard on Home to start over.
- **Each queued run starts with its trainee's own settings:** it restores them if they are not in place, and opening UMA Auto+ during a queue no longer overwrites them.
- **A career that does not match the run is stopped and kept,** not played with the wrong settings: one of a trainee outside your rotation, or a Unity Cup, Trackblazer or Grand Concert career when the run is set up for another scenario.
- **A career the game did not finish is caught when the game comes back quickly:** the queue stops, keeps it and says Not finished, and Start finishes it; if the game takes longer than about half a minute, the report may still say Completed, and Start still finishes it.
- **Goal races are read on the right day,** so the bot names the right race and an Alarm Clock setting such as G1 only applies to G1 goal races.
- **A career that ends on a lost goal race shows as ended early** in the queue report, the dashboard and the career log.
- **Scenario help pages no longer trap a run:** the bot closes them, and a run that keeps flipping between two pages now stops instead of looping.

## [1.6.0] - 2026-09-29

### Highlights

- **Watch your queue from your PC** on a live dashboard.
- **Stop after this career:** the bot finishes its career, then pauses the queue.
- **Sturdier overnight queues:** stalls, errors and the Data Download prompt are handled.
- **Live progress** in the notification and a Last session card on Home.
- **Presets keep your timing, OCR, display and stop settings.**

> [!IMPORTANT]
> **What you need to do**
>
> - **Remote Log Viewer:** enter the access code shown in Debug Settings; it changes each time you press Start.
> - **In-app updates:** allow "Install unknown apps" when Android asks (1.6.0 itself installs from the release page).
> - **Trackblazer:** once, check Consecutive Races Limit and Max Retries per Race (Settings, Go to Scenario Overrides Settings); older presets could have left them high.

### What's new and changed

**Queue and runs**

- **Stop after this career** on Home or the dashboard pauses the queue; Start continues within 24 hours.
- **Errored runs are retried** once, and an interrupted queue **resumes for 24 hours**.
- **Session Errors, notices and connection errors** between runs no longer stop the queue.
- **The screen stays on** while the bot runs.
- **Start on the Training selection screen** now continues the career instead of tapping Skip.

**Dashboard** ([setup](https://github.com/lhceist41/uma-auto-plus/blob/main/README.md#watch-your-queue-from-your-pc))

- **Live view** of the run, stats and each run's result.
- **One-click helper** for MuMu on Windows.
- **Private:** the log viewer and dashboard now need an access code, so other apps can no longer read your log.

**Home and notifications**

- **The notification** shows queue progress and how a session really ended.
- **A Last session card** on Home says what happened and what to do next.
- **Update inside the app:** tap Update to install.
- **New look:** new app icon, notification icon and dashboard logo.

**Presets** ([guide](https://github.com/lhceist41/uma-auto-plus/blob/main/PRESETS_GUIDE.md))

- **Your settings are kept** when you apply a preset: timing, OCR, display and stop points.
- **Trackblazer presets** pick the stat option where a skill hint is useless; other presets no longer touch Trackblazer settings.
- **New data:** outfit names for 18 more trainees and support cards up to the 2026-09-28 patch.

**Settings**

- **Sliders:** Trackblazer's Consecutive Races Limit now goes down to 2, and the stat-target sliders go up to 2000.

### Fixed

- **Start** is no longer refused after Import or Reset Settings.
- **Stop in the notification** now stops the bot.
- **Skip stays fast:** your fast Skip is no longer switched to slow, and when the game resets Skip to Off the bot switches it back to fast.
- **Home** no longer shows Start while the bot is armed after its screen is re-created.
- **Resuming a career in progress** now works even when the game opens on a GOAL COMPLETE screen.
- **A frozen game** is reported plainly: the bot asks you to close and reopen it, instead of claiming it was restarted.
- **Opening UMA Auto+** while a run is active no longer taps into the app; the bot waits until you switch back to the game.
- **Deck check:** the bot stops before Start Career if a deck holds a card of the trainee's own character, and says which slot.
- **Trackblazer items:** Megaphones, Ankle Weights, Reset Whistles and Charms are now used from the Training screen.
- **Stat reading:** a stat misread early in a career no longer stays wrong, and an untrusted final stat shows as unknown.
- **Resuming onto an event** lets the bot pick your preset's option instead of tapping one by accident.

### Known limitations

- **Game data updates:** if the game forces a data update in the middle of a career, the bot stops safely: tap Title Screen, then press Start, which begins a new queue from run 1. Any download screens after it are not yet recognised.
- **Newest support cards:** their training events use the first option for now.
- **Overlay stop button:** the notification may briefly say "Completed successfully".


## [1.5.0] - 2026-09-26

<details>
<summary>Release notes for 1.5.0</summary>

### Added

- Presets for **Wonder Acute** and **Nakayama Festa** in all four scenarios. Wonder Acute is built as a dirt Pace Chaser: her URA Finale preset races the Junior dirt calendar to reach the 5000-fan goal her career asks for early in the Classic year, and she carries a turf-aptitude caution for Unity Cup and Trackblazer. Nakayama Festa is built as a Late Surger for Medium races, and because her kit has no recovery skill, her skill plans include Be Still and A Small Breather. Both are research-graded, and skills that need a higher Potential level stay out of their plans for now. The roster is now 300 presets across 74 trainee cards.

- A plan check on the Racing Plan page. Before a career starts it reports what your planned races look like to the bot: races it does not recognise, races planned on a turn they do not run on, more than one race booked on the same turn, and races planned back to back that the bot may not be allowed to run. It also tells you when a saved plan is missing information the bot needs, including older saved defaults. It is read-only and never blocks saving or starting a career, and it does not promise a race will be entered: aptitude, fans and energy are still decided during the career.

- **Record Decision Data**, a new setting on the Settings page, on by default. The bot keeps a small per-turn record of the decisions it made so a career can be reviewed and improved later. It is stored on your device only and nothing is uploaded, it is independent of Debug Mode (turning it on does not turn on the heavy debug diagnostics), and you can switch it off to keep storage use down.

- Start now warns about setup that can end a long run early: a multi-run queue with Restore TP with Items off, Reuse Last Launch Setup off, the accessibility self-repair permission not granted, a screen timeout under 30 minutes, and notifications turned off for the app. The warnings never block: choose Start anyway to continue. When Discord alerts are off, a tip about them is shown alongside the warnings. Diagnostics skip these warnings.

### Changed

- Allow Carats for TP Restore, a new Run Queue setting under Restore TP with Items, on by default. As before, once Toughness 30 and Star Fruit run out the bot keeps the queue going by filling TP with Carats. Turn it off to spend no Carats: a career start then ends the queue with a message saying why, and a spark reroll is skipped. The Restore TP with Items description now states the real per-session limit: 10 restores, or twice the number of queued runs plus 2 if that is more.
- A lost connection mid-career is now ridden out for up to 20 minutes, retrying with growing pauses, instead of giving up after a quick burst of errors or retrying forever. If it does not come back, the run ends as a connection error rather than an unexplained failure, and Download Error now retries the same way. The bot never taps Title Screen on these dialogs. A loading screen that never clears now ends the run after 10 minutes instead of hanging it.
- The preset documentation is split in two: `PRESETS_GUIDE.md` now covers what a preset does, how to pick one, and what to check when a run does not go the way you expected, while building or editing a preset moved to `docs/PRESET_AUTHORING.md`.
- Home now distinguishes waiting for the overlay from the bot actually running. The interrupted-queue notice refreshes automatically instead of only on app launch, and its Resume button is replaced with a Discard action plus a warning when your current queue settings would not actually resume the saved run.
- The queue-progress banner on Home is more truthful: a resumed queue counts the runs finished across the whole queue instead of only this app launch, a stopped queue is reported separately from a completed one, a breakpoint or trainee mismatch shows its own reason inline, and a failure says which run it reached without exposing raw internal error text.

### Fixed

- Settings import now reports whether it actually succeeded, partly succeeded, or failed, and the preview screen states that your saved profiles will be replaced before you confirm. A failed profile import can no longer leave you with none, and if a profile was selected before the import, the first profile in the file is selected afterwards instead of none.
- Newly generated default Racing Plans include the turn information the bot needs to read them. Race selection, order and priorities are unchanged, so scheduling conflicts can still appear. Existing saved and imported plans are preserved; see [Racing Plan recovery](TROUBLESHOOTING.md#the-racing-plan-is-missing-information) for older incomplete plans.
- Stopping the bot from the floating overlay button during the pause between queued runs now ends the queue properly, instead of leaving Home stuck on "Waiting..." for a queue that had already stopped.
- Settings changed after your first Start in an app session could silently fail to reach the bot, or be lost entirely if the app was closed before you started again: the app and the bot each opened their own copy of the settings database in the same process, and the two could drift apart without warning. This has been happening since version 1.3.0. The app and the bot now share a single settings database connection, so a changed setting always reaches the bot and survives closing the app.
- Before every Start, the bot now double-checks that the settings it is about to use are the exact ones UMA Auto+ just verified, and refuses to start rather than run on the wrong ones. Nothing is spent when this happens: force stop and reopen UMA Auto+ (re-enabling its accessibility service if it was switched off), then press Start again.
- If UMA Auto+ ever finds its settings file damaged or unreadable, it now refuses to start instead of risking a run on bad data, and says nothing was spent. The next time you open the app, it checks the file again and restores your settings from the last good backup if it is still damaged; a damaged file is kept next to the current one rather than deleted.

</details>

## [1.4.0] - 2026-08-28

<details>
<summary>Release notes for 1.4.0</summary>

### Added

- **Grand Concert plays itself, start to finish.** The new career scenario ("Brighter Together Our Grand Concert") is automated end to end: training, races, training events and skill buying work the way they do in the other scenarios, with the scenario's stat caps (Speed 1600, Guts 1500, the rest 1300, plus whatever your inheritance sparks add on top), and all five concerts including the Grand finale run without you. Every tap is still gated on recognising the exact screen it belongs to: if the scenario shows something the bot does not know, it stops safely with the career intact and pressing Start resumes the same career.

- **The Lesson shop is automated, and it buys for the result you want.** The bot opens Lessons on its own and spends performance points on the offered songs and techniques. It secures the three new songs each concert cycle needs for its best result, chases the fuller songbook that unlocks the special version of the finale when the points provably allow it, and buys energy techniques when energy is low so a turn is not lost to resting. While a cycle is still short of its songs, training also leans toward the facilities that earn the point types the next song is missing, without overriding a clearly better training. Points left over at the end of a career are spent through Lessons before the skill screen opens, instead of expiring.

- **Grand Concert works with run queues, trainee rotation and automatic TP restore.** The queue pages the scenario carousel to Grand Concert itself, launches each career, and finishes a career it resumes on before starting the next. Every trainee in the roster has a Grand Concert preset derived from her own proven URA build, which takes the roster to 292 presets.

- **Adaptive skill spending (opt-in).** A new Skill Spend Mode on the Skill Settings page: Manual (the default, exactly the previous behavior, your configured threshold keeps governing) or Adaptive, which picks the mid-career threshold from an account-strength tier instead: New 300, Developing 350, Established 600, Endgame 1000, with Auto currently using Developing. Presets can also declare what a career is for, which arms extra spending: buying before a mandatory or planned race that is one or two turns away, buying a planned skill as soon as it is affordable, buying a recovery skill for a safety-focused build that has none, and holding a farming career to its planned skills mid-career while still spending everything at career end, where the game would otherwise discard it. In Adaptive mode the bot also checks the remaining skill points before finishing a career: a leftover is accepted only when nothing useful, affordable and compatible is left, and otherwise it retries the purchase pass once and then stops safely with the career open so you can spend the points yourself. Every preset that declares no objective, and Manual mode everywhere, is unchanged.

- **The spark auto-reroll now chooses between the original and the rerolled set.** After the 30 TP spend the game shows both sets and asks which to keep, and the bot used to keep whichever page the game showed first. It now reads both sets in full, scores them against the trainee's build, keeps any 3-star worth protecting, and pages over to the winner. A tie or an uncertain read keeps the original, and a final confirmation that does not name the chosen set cancels and stops safely rather than confirming. The run history records both sets, the kept set, and why the choice fell that way.

- **Two new trainees.** **Copano Rickey**, the game's third pure dirt trainee, with a URA profile built to farm Kashiwa Kinen Winner's Sashes: a curated dirt agenda that stops racing after the Classic year so she arrives at the sash race rested, built as a Pace Chaser to match her unique and her innate kit. Her Unity Cup and Trackblazer presets ship with the same Turf F caution advisory Haru Urara and Smart Falcon carry. **Grass Wonder (Saintly Jade Cleric)** joins as a second Grass Wonder outfit with her own presets: same aptitudes and goal chain as the base card, but training that leans Stamina and Wit and skill plans that buy her own recovery line. With two owned outfits of one character the trainee picker shows two Grass Wonder rows, and the bot selects by the exact outfit banner in-game, so neither set of presets can launch the other card.

- **Build-Aware Launch (advanced, opt-in, off by default).** A Run Queue option that verifies the live Borrow list, deck and launch screen against what it intended to run before it spends TP, and refuses to start rather than guess when it cannot confirm that state. It ships alongside an optional Windows companion app, also off by default, that can perform one bounded Borrow-list swipe as a last-resort recovery step; the phone always verifies whether the list actually moved, and the companion can never select a card, advance a launch or start a career. The default hands-off launch behavior is unchanged unless you turn this on.

### Fixed

- **Smart Borrow handles long Borrow lists properly.** A swallowed page swipe is no longer mistaken for the bottom of the list and is retried with a stronger drag, both passes over the list now cover the same ground including rows the game greys out, the chosen card is re-checked at its current position immediately before the tap, and a card that has genuinely moved out of reach by the time the list reopens is replaced with the best card currently on offer instead of stopping the launch. Smart Borrow also no longer borrows a support card of the very trainee you are launching, which the game refuses and which used to cost the whole queued run.

- **Career launch is faster and safer.** The roster's page swipe is now verified by comparing the screen before and after, so a swallowed swipe is retried instead of rescanning rows the bot already read: a trainee switch that could take up to 90 seconds is much quicker, and a scan now remembers where every trainee it saw is sitting. Before the irreversible Start Career tap the bot confirms Normal Career mode is selected rather than trusting whichever tab the game had open last. And Start now waits until your selected preset is actually saved to storage before it launches, so the trainee shown on Home is the trainee that starts.

- **Grand Concert careers no longer stop or lose points at the Complete Career screen.** The end-of-career Lessons drain now recognises the greyed-out cards the game shows there, so leftover performance points are spent instead of expiring; the Complete Career screen is recognised the moment it appears rather than losing a timing race; and career-end skill buying re-plans onto skills it can actually buy when the game refuses a listed one, instead of retrying it until the queue stalls. Points that genuinely cannot buy anything are handed back at Finish with the reason recorded.

- **Your training-event picks are applied.** The race-result events (Victory!, Solid Showing, Defeat) let you choose which option to take, and that pick never actually worked: the bot matched a one-option copy of the event and fell back to Option 1 at every race. It now counts the option rows actually on screen before deciding which event it is looking at, so a two-option race result uses the real two-option data and your pick, and the log shows the rewards for the grade of race just run. Per-trainee event picks from a preset now also win over the shared default for the same event, instead of being ignored. And the Acupuncture event no longer bounces between its own two screens: the follow-up screen is recognised and declined once, which ends the event cleanly.

- **Mood Floor is a visible setting, and a strict floor no longer sticks to later trainees.** Mood Floor is the mood the bot keeps a trainee at or above, spending a turn on recreation when she drops below it. A couple of trainees need a strict floor; everyone else runs on the normal Good floor, but the strict value used to be applied by those presets and then never cleared, so every later trainee kept burning turns holding a mood she did not need. Picking any preset now sets the floor that trainee actually calls for, and the floor appears on the Training page as a Normal / Good / Great picker (Good is the default) so you can see and override it.

- **Every career's spark record is now complete.** The sparks screen only shows its first rows, so a career with more sparks than fit recorded a truncated list; the list is now scrolled to its end before recording, whether or not the auto-reroll is enabled. Careers where the reroll spent no longer lose their spark records, and a career that did not reroll no longer stops on the ordinary "Keep this set of Sparks?" dialog waiting for a manual Confirm.

- **The daily reset no longer strands the bot on another app.** When the game restarts at the daily reset or crashes mid-run, the relaunch used to be able to close the game without reopening it, leaving the bot tapping on whatever was behind it, and a queue would then start its next run on that dead screen. The relaunch is gentle now, it retries if the game does not come back, and a game that genuinely cannot be recovered pauses the queue with a clear message. Your career is saved every turn, so nothing is lost.

- **Bundled game data is repaired and refreshed.** The entire new dirt race schedule was missing (Kashiwa Kinen, Teio Sho, M.C. Nambu Hai, Tokyo Daishoten and the rest, 26 races, along with the Kawasaki, Funabashi and Morioka racecourses); skills that a scenario or an event grants rather than sells are now included, so reading a trainee's own skill list is complete; skill tier data is restored after the community source restructured its page; race-result training events now show which finishing position each reward line applies to; and the rest of the bundled data is brought up to date with the current Global release. Separately, settings search now reaches every settings page it points at, including Run Queue, Discord and Scenario Overrides.

</details>

---

## [1.3.8] - 2026-07-13

<details>
<summary>Release notes for 1.3.8</summary>

### Added

- **Career records are much richer.** Every career now gets an estimated overall rank, the same kind of grade the game shows (B+, A, S...), computed from the trainee's actual stats, skills, aptitudes and unique skill level and recorded next to the career's result. It mirrors a well-known community calculator, so treat it as an estimate rather than the game's exact number. The run history also records whether a URA Finale career actually won its finale rather than only reaching it, and the full set of sparks each career kept. (The rank estimate comes from the upstream project.)
- **18 more trainees, closing the Global roster gaps**: Admire Vega, Agnes Digital, Air Shakur, Bamboo Memory, Curren Chan, Eishin Flash, Fine Motion, Fuji Kiseki, Hishi Akebono, Inari One, Ines Fujin, Mejiro Ardan, Mejiro Bright, Narita Brian, Rice Shower, Sakura Chiyono O, Satono Diamond and Yaeno Muteki, taking the roster to 210 presets across 70 entries and covering every trainee released on Global. Inari One joins the dirt roster as an End Closer, Ines Fujin is Front Runner-locked, the thin-Junior sprinters carry Trackblazer avoid advisories, and the goal-sparse or fan-gated bodies ship curated racing plans.
- **Legacy Farm presets** for Daiwa Scarlet, El Condor Pasa and Air Groove (URA Finale only): parent-farming editions of their regular builds that race a G1-dense agenda, for breeding careers where G1 wins and high core stats decide the spark quality. The agendas are spaced to stay inside the consecutive-race limit, and the picker marks them as farming builds rather than badge chasers. If you add one to a run-queue rotation, pick it from the rotation editor as usual.
- **Smart Borrow.** When the queue fills the empty friend slot it now scrolls the Borrow Card list and borrows the best card it finds from a curated list of strong picks (Kitasan Black first), instead of settling for whatever sits in the top row. Follow trainers with strong cards to give it good options. Cards the game marks as duplicates are skipped, and one that lands in the slot anyway is swapped for the next-best pick instead of walking into a disabled Start Career. On by default; turn it off under Run Queue Settings to keep the old top-row behavior.
- **Support-card dating schedule** (from the upstream project, off by default). With a Group support card equipped (Team Sirius, Heirs to the Throne), the bot takes its recreation outings on the career turns that advance the card's outing chain and holds the final outing so the training buff lands where you want it. It reads the card's progress counter off the screen, so it stays on track after restarts and manual dates, catches up missed outings on the next free turn, and drops the schedule if the window has passed. Career-goal races always come first, and ordinary mood recovery goes on dates with the trainee while the schedule is active so a scheduled outing is never wasted.

### Changed

- Switching trainees between queued careers is much faster. The bot remembers where each trainee sits in the roster grid and jumps straight to her cell, verifying the name before advancing exactly as before; only a changed roster falls back to the old cell-by-cell scan. A measured switch went from about 90 seconds to about 30.
- The final career of a queue now finishes properly instead of stopping on the Complete Career screen. The sparks screen and its auto-reroll, the results dialogs and the veteran registration all happen after that screen, so the last career of every queue used to skip them silently.
- The parent-farming presets now watch all five stats for the late-career spark rescue, not just the build's core two, because the blue spark's stat is drawn at random from all five and a stat that finishes too low can never roll a 3-star. Re-apply the preset, or re-pick it in the rotation editor, for this to take effect on an existing setup.

### Fixed

- **Races your account has never run before no longer stall the bot.** The game only offers the instant "View Results" skip for a race you have already run once; a brand-new race has to be watched live, and the bot used to give up partway through and get stuck. It now watches a first-time race through to its results screen, recognises the race lineup screen when resuming a career interrupted mid-race, and closes the "TROPHY WON!" popup straight away instead of staring at it. This bit the parent-farming builds hardest, since their dense calendars enter races the account has never seen.
- **Sprint races are visible to the race picker again.** The distance setting stores "Short" while the race data used "Sprint", so the race filter and the racing-plan browser silently dropped every Sprint race from their pools. Both sides now normalize the token; stored settings and presets keep their existing "Short" value, so nothing needs migrating.
- **The spark auto-reroll finally works.** The bot did not recognise the "Reroll Sparks" button, so it clicked past it on every career since the feature shipped. The button is detected now, the reroll's spend button is cut from the live game so the confirmation can actually be clicked, the decision is priced from the real spark odds instead of a threshold no career ever reached, and a short TP balance is restored with the same items used at career start rather than silently keeping the first set. The first actual spend is still worth watching.
- **Overnight queues survive a lot more.** A brief connection outage no longer ends a run: after the quick retries the bot holds for three minutes and tries once more, and the career is server-saved the whole time. The TP recovery popup can no longer wedge the between-run navigator, and a restore only counts once the popup has actually closed. A native memory leak in the stat-gain reader that made training analysis slower the longer a session ran is plugged. And if the bot is ever stuck on a screen it cannot recognise or advance, it now restarts the game and resumes the career in progress instead of ending the run.
- **A career now always runs on the right trainee's settings.** A rotation knocked out of sync used to be repaired while the wrong trainee's stat priorities, racing plan, event picks and skill plan stayed in force for the rest of the career; everything is reloaded from the correct preset now, and every rotation career states at career start whether it is running the settings its slot intended. Starting a single career with the queue off also verifies the Trainee Select screen against the preset you applied instead of accepting whoever the game preselected, and stops with a clear message rather than ever launching the wrong trainee. Separately, the game's daily reset dumping you back to the main lobby mid-career is recognised: the bot re-enters the career in progress instead of flailing and skipping ahead in the queue.
- **Training reads are sturdier.** Failure chances that read as impossible values are rejected and re-read instead of being "corrected" into a plausible wrong number, the five facilities sanity-check each other against the trainee's energy, aptitude letters on the stat screen are compared in full instead of taken on the first close match, and rainbow trainings are detected from the actual glow around the support portraits instead of inferred from friendship bars. Stale analysis from a turn that ended in a race or a rest no longer carries into the next turn. Stats pushed past the scenario cap by inherited blue sparks are trained into and recorded correctly. (Several of these come from the upstream project.)

</details>

## [1.3.7] - 2026-07-09

<details>
<summary>Release notes for 1.3.7</summary>

A roster and control pass on top of the July-patch adaptation from 1.3.6: the full community S-tier preset list -- 156 presets across 52 entries -- reachable through a new searchable trainee picker with favorites and cross-scenario run queues, a control for when the bot spends skill points, smarter Unity Cup opponent selection, handling for URA Finale's new duel screen, and a set of reliability fixes.

### Added

- A searchable trainee picker replacing both preset dropdowns (Home and the rotation editor): one row per character/outfit with colored avatars, per-scenario recommendation chips, a badge showing whether a build has been proven in real completed runs or is still research-based, and a build summary per scenario card. Applying a preset now sets its scenario together with its settings, and the Home card remembers the applied preset across app restarts.
- Favorites: star a trainee in the picker and she pins to a Favorites section on top. Stored outside the settings database, so favorites survive preset switches and profile changes.
- Cross-scenario run queues. Rotation entries can mix URA Finale, Unity Cup, and Trackblazer; between runs the bot now recognizes the Scenario Select carousel and swipes it to each run's scenario before confirming (it learned the screen's header and all three scenario logos).
- Presets for the six most-requested top-tier cards: Kitasan Black, Nishino Flower, Seiun Sky, Maruzensky (Hot☆Summer Night), Oguri Cap, and Oguri Cap (Ashen Miracle). Built from verified per-card aptitude and objective data with racing plans checked against the race database; research-graded, and the picker's badge says so.
- The rest of the community S-tier list: 17 more cards taking the roster to 156 presets across 52 entries. Ten new characters -- Silence Suzuka, Manhattan Cafe, Narita Taishin, Tamamo Cross, Mejiro Dober, Special Week, Smart Falcon, Meisho Doto, Tokai Teio, T.M. Opera O (New Year, Same Radiance!) -- plus alternate outfits for Special Week, Tokai Teio, Seiun Sky, Mayano Top Gun, Gold Ship, King Halo, and Taiki Shuttle. Built the same way as the first batch, with the same research badge. Smart Falcon is the second dirt specialist after Haru Urara, with a hand-built dirt race plan that starts early enough to clear his turn-25 two-win goal. Narita Taishin is the roster's first End Closer. Silence Suzuka runs Front (her unique needs a clear lead) and Medium-first despite her Mile aptitude, because her goals are almost all Medium races. Trackblazer warnings ship for the characters whose early-career race pool there is too thin (Manhattan Cafe, Tamamo Cross, Meisho Doto, both Teio cards) and for Smart Falcon's weak turf grade.
- A control for when the bot buys skills mid-career: preset chips (0, 350, 700, 1200) or a typed threshold, or "Career end" to hold everything for the Pre-Finals and end-of-career buys the way the upstream project does. Under Skill Settings.
- URA Finale's new Happy Meek stat-contest screen (added in the July patch) is handled: the bot reads which stat is being contested, pages to the trainee's strongest one, and confirms. Keep an eye on the first one it plays through.

### Changed

- Training gains that land a stat above 1200 are scored at half weight, matching the July rebalance rule that halves stat effectiveness past 1200 -- training points stop chasing soft-capped stats that race calculations discount anyway.
- The center button now says what pressing it does -- Stop while running, Start Queue (N runs) with the queue enabled, Start with the scenario otherwise -- instead of doubling as a scenario label. Daily Races and Team Trials are hidden from its dropdown for now; the career-preset flow owns the Home screen.
- Unity Cup picks its showdown opponent by reading the prediction circles on the confirmation screen -- the best-predicted matchup when none is a confident win, double circles weighted over single -- instead of always taking the middle card.
- Starting a run whose trainee/scenario pairing is a known mismatch (say a Turf-G trainee in a turf-heavy scenario) now asks for confirmation before launching, for the single applied preset or any rotation slot, and the rotation editor flags each mismatched slot with a banner. You can still start it, just not by accident.

### Fixed

- The between-run queue no longer stalls at Scenario Select. The bot now swipes the scenario carousel directly instead of trying to tap the little pulsing arrow, which it couldn't spot reliably enough -- a queue could die one screen short of switching scenarios.
- The between-run queue no longer dies on the post-career Umamusume Details summary card. Its big Close button is hard for the bot to spot, so the card is now recognized by its title text and dismissed.
- The Trackblazer scenario is recognized again on Scenario Select after the game recolored its "Start of the Climax" logo from red to blue. The bot was still looking for the old colors, so Trackblazer rotations could never confirm the scenario.
- A full Veteran Umamusume roster no longer loops the run queue. When the "Veteran Umamusume Max" popup blocks a career start (the roster is at its cap, e.g. 260/260), the queue now stops immediately with a clear reason -- transfer or release a veteran, then restart -- instead of bouncing on the popup for two minutes and bailing with a generic no-progress message.
- Your skill-point spend threshold and on/off choice now stick across preset and rotation switches. Every preset ships a shared 350 threshold that used to silently overwrite whatever you set in Skill Settings; the merge now preserves your value the way it already preserves per-event overrides.
- The bot no longer mistakes the persistent green Skip toggle -- which also sits on the main, skill, and race-day screens -- for an event cutscene, a mix-up that had been nudging playback to a slower speed and wasting time in Unity Cup.
- A Unity Cup Team Showdown no longer times out mid-showdown and kills the career. Since the July patch added result animations, a full showdown -- opponent select, the five-race simulation, then the results and standings -- runs right around thirty seconds even when skipping, but the bot's internal time budget for it was thirty seconds exactly. It gave up one tick before the final Next button appeared and left the career stranded on the standings screen until the bot stopped the run. The budget is now two minutes, so a showdown always plays through to the end.
- Per-career log files keep writing during long unattended queue runs. On a multi-hour session the detailed per-career log could quietly stop being saved; the bot now writes it at the end of every career, so a complete log is always there to look at afterwards.
- The consecutive-race warning is confirmed handled correctly -- the bot declines a third straight race at critically low energy to avoid the stat penalty -- and a misleading internal log line that made the dialog look unhandled no longer fires.
- A career resumed on a race-day screen is recognized as already in-career instead of being misread as a between-run transition.
- The navigation drawer's swipe-to-open gesture works again on Android; the app root was missing its gesture-handler wrapper.
- The Quick Mode Settings popup is handled again, so the bot can pick "Shorten all events" like it's supposed to.

</details>

## [1.3.6] - 2026-07-05

<details>
<summary>Release notes for 1.3.6</summary>

The July 2026 game update (the Global 2nd-anniversary rebalance) raised stat caps, added new screens, and changed the training math. This release adapts to all of it and ships a large reliability pass on top: sturdier unattended queues, a run of screen-reading fixes, stamina tuning for the long-distance trainees, and a new results history that records how every career actually ended.

### Added

- Per-scenario stat caps matching the July rebalance: URA 1400, Unity Cup 1300 (Wit 1800), Trackblazer 1200 (Stamina 1900, Wit 1500). The bot now believes legitimate stat values past the old flat 1200 limit, so a real high stat is no longer thrown away as a misread.
- A results history. Every career now saves a compact record of how it ended -- completed, force-ended, or cut short -- together with which settings it ran under, and a bundled tool turns a batch of them into a per-trainee results table: how many full careers versus early exits, and where each preset tends to fail. Preset tuning can now be judged across many runs instead of one run at a time.
- Career-end spark reroll, opt-in and off by default (under Run Queue). When enabled, the bot spends 30 TP once to redraw a career's sparks if the trainee's core stat is high enough for good odds and no 3-star target spark rolled. (As shipped here the redraw was kept without comparing the two sets; choosing the better set arrived with the spark selection support in a later update.) Keep an eye on the first use.
- Star Fruit and Carats fallbacks for the TP restore step. When a queue runs out of TP and the primary restore item is gone, it now falls through to Star Fruit, then to a max Carats refill, so a long unattended queue no longer stops on the first depleted item.
- Mandatory races now retry toward 1st place (bounded by the free retry count), and training anticipates rainbows from bars close to maximum friendship, favouring a room that is about to turn rainbow.
- Extra diagnostics behind the Debug Mode setting: the bot can save what it saw and explain each turn's decision in the log, which makes misreads and questionable choices much easier to report and fix.

### Changed

- Stamina-first tuning for the long-distance trainees. Mayano Top Gun, Tosen Jordan, and Symboli Rudolf were reaching their Kikuka Sho and Tenno Sho (Spring) goal races short on stamina and force-ending; their URA and Unity Cup presets now train Stamina first. Winning Ticket is no longer recommended for Trackblazer -- her Junior-year aptitudes make the Result-Points checkpoint unreliable.
- Trackblazer no longer rests or camp-trains through a race commitment, and the skill buy pass now stops as soon as its plan is spent instead of scrolling the full list a second time.
- Mood recovery now targets the mood floor configured in settings instead of a fixed one.
- Character, support, and skill event data synced with upstream, and the "Victory!" event text updated for the patch.

### Fixed

- Your settings could be wiped back to defaults if the app was backgrounded during a slow launch; saving now waits until they have finished loading. Presets and internal queue state no longer leak into each other's saves.
- A queued rotation interrupted by a game update or restart now resyncs onto whoever is actually on screen instead of stopping, and rotation name-matching no longer confuses trainees that share a first name or an alternate outfit.
- The Notices dialog that appears at the in-game daily reset (which had killed an overnight run) is now closed with its wide list-style close button.
- When screen capture or the accessibility service dies mid-run, the bot now says so clearly instead of wedging silently -- and it repairs the accessibility service itself and keeps the device awake per run, so long queues survive this far more often.
- The bot now reads race grades in every scenario -- a leftover internal switch had turned that off outside Trackblazer, which left the alarm-clock race policies blind on URA and Unity Cup.
- A run of screen-reading fixes: misread rank letters are recovered, the View Results button, the restyled Legacy Select screen, and a chibi Start Career variant are recognized again, skill upgrade chains are priced at what the screen actually shows, and stubborn reads get a few retries instead of one attempt.
- The per-race retry limit now applies on every retry path, and manual stops and skipped runs are labelled correctly in the end-of-run summary.

</details>

---

## [1.3.5] - 2026-06-24

<details>
<summary>Release notes for 1.3.5</summary>

A Trackblazer tuning knob plus a skill-matching fix. Megaphone use can now be gated per tier so the strong megaphones are saved for high-gain turns, and inherited unique skills are no longer skipped at the end-of-career buy.

### Added

- Per-tier megaphone thresholds for Trackblazer (under Scenario Overrides). Each megaphone tier -- Empowering (+60%), Motivating (+40%), Coaching (+20%) -- now has its own minimum main-stat gain below which the bot holds it, and a blocked tier falls through to a weaker one. Off by default (all thresholds 0), so existing runs are unchanged; raise the Empowering and Motivating floors to reserve those tiers for the highest-value turns such as summer camp.

### Fixed

- Inherited unique skills are no longer skipped when buying at career end. Skill names ending in the ★ marker sometimes failed to match their database entry on a shortcut path, so the bot never bought them; the shortcut now matches names the same way as everywhere else.

</details>

---

## [1.3.4] - 2026-06-24

<details>
<summary>Release notes for 1.3.4</summary>

Two accuracy fixes plus an opt-in Trackblazer training mode. The end-of-career summary now records the real final stats, a corrupted stat reading can no longer stick, and an experimental irregular-training option is available for Trackblazer (off by default).

### Added

- An opt-in irregular-training mode for Trackblazer (off by default, under Scenario Overrides). On a free Classic or Senior turn it can train instead of running a voluntary race when the training is clearly strong, when its gain also feeds a secondary goal (a rainbow, a skill hint, an unfinished bond, or a side-stat breakpoint), or when a critical stat needs rescuing. It never touches mandatory or scheduled races. Experimental: its benefit over plain racing is not yet proven, so it stays off by default.

### Fixed

- The end-of-career summary now records the true final stats and fan count. The bot was silently failing to open the post-finale Details screen on every run, so it had been logging the pre-finale values -- roughly 40 per stat and tens of thousands of fans short of the real result.
- A garbled stat reading can no longer lock a bad value in -- the bot keeps the last good value instead -- and impossible stat values are rejected even on a fresh install.

</details>

---

## [1.3.3] - 2026-06-22

<details>
<summary>Release notes for 1.3.3</summary>

A reliability patch plus two new trainees. The bot now skips through the result and event screens it used to churn on, the post-Auto-Fill "Follow Trainer" prompt no longer stalls a queue, a short scrollable list can no longer crash the tap picker, and "Prioritize Skill Hints" now plays by the same rules as every other training.

### New

- Presets for Biwa Hayahide and Mejiro Ryan (the roster is now 29 trainees across 87 presets).

### Fixed

- The bot now advances result and event screens -- goal-complete, race results, hint and achievement popups, and day-end event dialogue -- by pressing their Skip or Next button, instead of churning through several unknown-screen recovery cycles before stumbling past.
- The "Follow Trainer" prompt that appears when Auto-Fill borrows a card from someone you have not raced is dismissed by default, so it no longer stalls a queued run.
- A short scrollable list (such as the post-purchase "choose how many to use" screen) could crash the bot; it cannot any more.
- "Prioritize Skill Hints" no longer trains a hinted stat at any failure chance or with no energy, and no longer overrides the training blacklist. A skill hint now only wins among trainings that already pass the same failure-rate, energy, and blacklist gates as every other training, and that prioritization now applies in every year.

</details>

---

## [1.3.2] - 2026-06-20

<details>
<summary>Release notes for 1.3.2</summary>

A reliability and diagnostics patch on top of 1.3.1. Overnight queues that crossed midnight could stall on the real-world date-rollover popup; the shop and long scrollable lists each had an edge case that could mislead the bot; and the end of a career now writes a single structured outcome line so a run's result is legible at a glance. Plus a new skill-buying option and a log-viewer fix.

Validated with a 3-career unattended Trackblazer queue that completed end to end.

### Added

- A single summary line written to the log at the end of every career, recording the result, scenario, the turn it ended on, fans, final stats, and skill points. The game shows the same end screen for a clean finish and an early force-end, so the turn number is the tell -- a full career ends near the scenario's last turn, a force-end ends early. Makes a run's outcome readable at a glance and easy to share in a bug report.
- An option to skip double-circle (◎) skill upgrades, spreading skill points across more single-circle (○) skills instead of spending them topping a few up to ◎. Off by default.

### Fixed

- Overnight runs that cross midnight no longer stall on the real-world date-rollover popup; its OK button is now dismissed and the run continues.
- The shop is no longer reported open until the items screen is confirmed visible, so an intercepting unlock or discount dialog can't make the bot buy against the wrong screen.
- An edge case in list scrolling that could cut off part of a long list (shop, skills, races) is handled cleanly now.
- A popup the bot can't clear now ends the run cleanly after a few retries instead of spinning until the whole queue gets killed.
- The Remote Log Viewer's Compact toggle now re-renders the lines already on screen instead of only affecting new ones.

</details>

---

## [1.3.1] - 2026-06-20

<details>
<summary>Release notes for 1.3.1</summary>

A focused stability patch. The bot was stalling on in-career story and support-card event cutscenes -- the "tap to continue" screens with a Skip pill that play before an event's choices appear. Both the between-run launcher and the in-career loop mistook these for other screens and gave up, ending the run (sometimes seconds after Start). They are now recognized and tapped through to the choices, so events that used to stop an unattended queue just resolve and the career continues.

Validated with a 6-career unattended overnight queue that completed end to end.

### Fixed

- In-career story and support-card event intro cutscenes are now tapped through to their choices instead of being misread as an unknown screen and stalling the run until the bot gave up.
- The between-run launcher no longer mistakes an in-career "tap to continue" cutscene for the Quick Mode prompt and loops on it until it times out; these screens are simply tapped through, while the real Quick Mode prompt is still handled as before.

</details>

---

## [1.3.0] - 2026-06-18

<details>
<summary>Release notes for 1.3.0</summary>

The headline feature: the bot can now grind a whole **rotation of different trainees** unattended -- queue several, and it cycles through them, training each under her own preset. Set it before bed, wake up to a stack of finished careers. On top of that, a near-complete preset overhaul (now 81 builds across 27 characters), a smarter skill-buying strategy, and two solid months of reliability work hardening every loop that was quietly killing overnight runs.

### Highlights

- **Trainee rotation.** Point the run queue at several different trainees and it plays each one in turn under her own settings, switching automatically between careers. The selector finds the right trainee on your roster by name, survives a mid-career app restart without resuming the wrong one, and refuses to start the wrong umamusume rather than guess. Off by default.
- **81 presets across 27 characters** (was 51 across 17). Added the June banner trainees -- Sweep Tosho, Mihono Bourbon, Mejiro Palmer, El Condor Pasa (Kukulkan Warrior), Tosen Jordan, Super Creek, Matikanetannhauser -- and Symboli Rudolf (Emperor's Path), then rebuilt stat priorities, spark targets, stat caps, and character event picks across every preset. Goal-sparse trainees now ship curated racing plans so they don't starve between objectives.
- **Smarter skill buying.** The new Optimize Knapsack strategy works out the best combination of skills your points can buy -- including how upgrade chains exclude each other -- instead of just grabbing the best-looking skill first, and the buy pass now verifies each purchase actually went through instead of trusting the on-screen point counter.
- **Junior fan-gate breakthrough.** The bot reads single-star race predictions and forces fan-goal races when a checkpoint is at risk, so Medium/Long trainees that used to force-end at the 3,000-fan Junior wall now clear it. Trackblazer fights for its Result-Points checkpoints the same way.
- **The unglamorous half: reliability.** Two months of fixes for everything that was quietly killing overnight runs: crashes while reading the screen, emulators silently disabling the bot's taps mid-run (it now heals itself), settings corruption, a rare freeze that disabled the bot's own recovery, career-end screens it could wedge on, and a pre-release audit that closed a batch of rare crashes.
- **x86_64 build.** Added an x86_64 APK split so it runs at native speed on emulators like MuMu instead of under ARM translation.

### Added

- Trainee rotation in the run queue (off by default): per-trainee presets, roster name-matching, and resume-safe career boundaries.
- Symboli Rudolf (Emperor's Path) and seven June-banner trainees, bringing the preset library to 81.
- The Optimize Knapsack skill-buying strategy: the best combination of skills for your points, not just the best-looking skill first.
- An x86_64 version of the APK, so emulators like MuMu run the bot at native speed.
- Single-star race-prediction reading and fan-goal / Result-Point race forcing for at-risk checkpoints.
- Per-career warning when live racing settings drift from the applied preset.
- Support-deck advisory that warns at career start when the deck is spread too thin.

### Fixed

- Crashes when the bot tried to read two parts of the screen at once.
- Emulators silently disabling the bot's taps mid-run -- the bot now notices and re-enables its own accessibility service.
- Saved settings ballooning in size or getting corrupted during long rotation queues.
- A rare freeze that also disabled the very recovery meant to fix freezes.
- Getting stuck leaving the skill screen at career end, and queue stops being reported with the wrong reason.
- A batch of rare crashes found in a pre-release audit.
- Consecutive-race warnings no longer suppress or wrongly abort a race the bot actually wants to enter.

### Changed

- Replaced the binary alarm-clock toggle with a four-way carat-spending policy (Never / G1 only / G1 + Finale / Always).
- The log viewer now only accepts connections from your own computer.
- Updated the underlying engine and refreshed the bundled game data.

---

## 1.2.5 - 2026-04-22

A pile of stability fixes for stuff that was silently sabotaging runs, plus some real speed wins. Fourteen bugs squashed across the bot loop, settings, and UI, and the bot is noticeably faster on the hot path.

### Highlights

- **Recreation dates no longer get permanently turned off mid-run.** One bad screenshot of the recreation icon used to flip a flag that never got reset, so the bot would stop checking for dates for the rest of the career. They're huge mood and energy bombs, so missing them silently was costing entire runs. Re-checked every turn now.
- **Miracle Cure and Rich Hand Cream stockpile actually works.** Was meant to keep up to 5 of each because Trackblazer races so much, but the inventory check bailed out the moment you owned even one. Now actually stockpiles up to 5.
- **Trophy-requirement race selection picks the right G1.** When filtering down to G1-only races for a Trophy goal, the bot was reading the wrong race's grade and fan count whenever the chosen G1 wasn't first on screen. Now picks the actual race.
- **No more 10-second per-turn stalls.** When the bot couldn't cleanly read the stat-table header (any UI flicker), it was burning a full 10 seconds waiting for a thread that would never finish. Fixed at the source. Big win for smooth turn pacing.
- **Mood recovery no longer loops forever.** If the Recreation buttons briefly weren't visible during a mood recovery attempt, the bot would keep retrying the same broken screenshot forever. Now bails cleanly and falls through to other actions.
- **Picking a character preset no longer wipes your custom event picks.** Switching characters used to nuke your 22 default support card picks and 31 Trackblazer scenario picks. They survive preset switches now.
- **Bot is faster on the hot path.** Four per-turn savings: lazy screenshot capture in the decision loop (skipped on race days and a few other fast paths), removed a redundant 1-second wait after skill-hint training, halved the worst-case turn-start stall ceiling from 10s to 5s, and trimmed back-button settling from 1s to 0.5s.

### Reliability fixes

- **Cancelled "already complete" recreation date no longer eats your monthly budget.** The recreation counter was ticking up even on no-op cancels. Now only ticks when you actually use a date.
- **Pre-finals skill purchase has a 3-attempt retry cap.** If the skill list fails to open on day 72, the bot used to click Skills on the wrong screen forever. Now caps at 3 tries and moves on.
- **Trackblazer consecutive-race-warning abort navigates back properly.** Used to leave the bot stranded on the race list with no way to recover. Now backs out cleanly like the other Trackblazer aborts already did.
- **Maiden race dialog-failure abort navigates back too.** Same fix on the race confirmation screen.
- **Race-popup flag no longer forces RACE turn after turn.** When the game showed "goal not reached" or "insufficient fans", the bot would correctly try to race next turn. But if that race attempt found nothing suitable, the flag stayed set and the bot would keep trying to race every single turn after. Fixed.
- **Training analysis no longer mixes up two different evaluation modes.** The bot remembers its training analysis to avoid re-scanning the same turn twice, and that memory now resets when it should.
- **A garbled "Skill points" reward reading no longer crashes the turn.** A bad read on a skill-points event reward used to kill the event handling. Now falls back safely.
- **Default options for "Solid Showing" and "Don't Overdo It!" match the consensus pick.** Defaults said Option 2 (worse: random energy hit, mood damage with no recovery), but every character preset picks Option 1. New users now get Option 1 out of the box.

### Speed wins

- **Fewer screenshots per decision.** The bot was taking a screenshot at the start of every decision even when it didn't need one. Saves a slice of time on most turns, which adds up across a Trackblazer career.
- **Removed redundant 1-second wait after skill-hint training tap.** Pure dead time stacked on top of work the tap function was already doing. About 1 second saved per skill-hint training turn.
- **Halved the worst-case turn-start stall from 10s to 5s.** The turn-start reads finish in under 2 seconds on a healthy device, so the old 10-second safety ceiling was overkill.
- **Back-button settling wait from 1s to 0.5s** in the misc-checks recovery path. Back-navigation is almost always a pure UI transition with nothing to wait for.

---

## 1.2.0 - 2026-04-17

A reliability and content release. The bot survives long queues on MuMu, handles the Trackblazer Racing Carnival end to end, is no longer blinded by the game's UI colour refresh, and is measurably faster on every loop tick. Every built-in character preset was rebuilt, and fresh installs now ship with skill buying enabled and a strong starting build for every character.

### Added

- **Racing Carnival support.** The bot navigates the new Legacy Select screen with its green Auto-Select button and handles the redesigned Confirm Auto-Select dialog, ticking both the new "Prioritize Carnival Bonus Sparks" checkbox and the existing "Include Guests" checkbox before confirming. It works whether the carnival event is running or not.
- **Auto-resume after a crash.** If the bot is killed mid-queue by a force-stop, an out-of-memory kill or the system, the next time you start it the queue picks up where it left off instead of starting over.
- **Skill buying is on by default.** Fresh installs buy skills with the Optimize Skills strategy and buy inherited unique skills, with a meta-aligned priority list per character. The mid-career buy triggers at 1200 skill points, which lands late in the Senior year.
- **Smarter energy and item handling in Trackblazer.** The bot reserves one of its lowest-tier energy items so it can rescue itself when consecutive races push energy critically low, instead of being forced to Rest with the items unspent; it holds a cupcake to offset Royal Kale Juice's mood penalty if that gets bought; and it ignores the consecutive-race safety limit in Late December, where mandatory races force long chains anyway. (From the upstream project.)

### Changed

- **Every character preset rebuilt** -- all 17 characters across Trackblazer, Unity Cup and URA Finale, 51 presets in total. Each got distances, styles and surfaces matched to its real aptitudes, per-character stat targets, a full skill priority list, character-specific event picks so story events no longer fall back to defaults, and Trackblazer shop blacklists so coins are not spent on stat scrolls the character does not need. The notable corrections: Grass Wonder moves from Medium to Long (Medium was a B-rank distance for her), King Halo from Mile to Sprint (her only A-rank distance), Vodka from Mile to Medium to match her Medium-heavy career schedule, Gold City (Autumn Cosmos) and Air Groove from Pace Chaser to Late Surger to match what their uniques actually trigger on, and Agnes Tachyon's plan now carries her own unique instead of another trainee's.
- **The bot is noticeably faster.** It shares one screen capture across checks that used to take four, looks for the common between-run screens before the rare ones, stops scanning the bottom half of the screen for popup titles and the top half for buttons that only ever appear at the bottom, and no longer over-waits before reading the shop's coin counter. Most visible between runs, where the post-run dialogs now fly by.
- **The game's UI colour refresh is handled.** Several screen banners changed from yellow-green to teal/mint, including the Skill Points header, the Start Career button and the Auto-Select button. The bot recognises the new colours, and accepts both variants of the Skill Points label so a future recolour does not break it again.

### Fixed

- **Long queues no longer die on MuMu.** The app now tells Android it is doing important work and is given more memory, it restarts itself within seconds if it genuinely freezes, and a small per-screen-check memory leak that added up over multi-hour sessions is plugged. Combined with auto-resume, a 10-run queue left going overnight should be found near its end rather than stopped on run 2.
- **The race-prep screen no longer hangs forever.** The bot used to loop on the pre-race screen when it could not spot the View Results button; it recognises the button's current look and falls back to the Race button. A race that failed to complete is also no longer counted as a finished race, which used to cascade into a wrong consecutive-race count and eventually kill the queue.
- **Skill purchases no longer abort silently.** Pre-finals and career-complete buying both refused to run because the skill purchase screen was misread, leaving 1000+ points unspent each time. The screen check and the skill-point reading are more tolerant now, and the bot backs out of the skill screen instead of looping on Confirm when it lingers.
- **A pile of smaller stalls and misfires.** The freeze recovery no longer trips on legitimately slow loading screens or popup chains; between-run navigation no longer spends minutes flip-flopping between two readings before noticing it is stuck; a seasonal "Event Underway!" banner can no longer trick the CAREER tap into the wrong place; the stray second tap after Start Career, which could land on the cinematic, is gone; a cupcake used at Normal mood no longer throws its mood gain away; a maiden race is retried the same day after a transient failure instead of being marked done; and the app no longer crashes within seconds of being reopened after a crash.
- **Distance preference no longer defaults wrong on aptitude ties.** Characters with two A-rank distances were trained for the first one even when their preset asked for the other. All 51 presets now lock in the distance their build intends.

---

## 1.1.0 - 2026-04-14

### Added
- **Configurable per-run time limit.** A new `Max Runtime Per Run` slider in **Run Queue Settings** controls how long a single career may take before the bot gives up on it. Range 30–360 minutes, default **180**. It used to be fixed at 90 minutes, which was too tight for Unity Cup / URA Finale runs on slower devices.
- **The mid-run skill buy gives up gracefully.** If the skill screen fails to open three times in a row, the bot logs a warning and moves on with the career instead of retrying forever.
- **Better maiden race retries.** A hiccup during a maiden race attempt no longer counts as "already checked today" -- the bot tries again next turn. A genuinely completed check still counts.
- **Irregular training fails safe.** If the Training button can't be clicked while evaluating irregular training in Trackblazer, the bot logs it and carries on with its normal decision - instead of looping forever on a button that isn't there.
- The between-run navigation learned to recognize two more screens (the Auto-Fill button and the support deck screen).

### Changed
- **Queues keep going past a failed run by default.** Fresh installs now continue the queue past a failed or timed-out run instead of aborting everything on the first problem. Existing installs keep their saved choice.
- **Between-run navigation hardened.** The CAREER button is found three different ways, the Skip Off button is tapped at its measured position, the deck screen is identified more reliably, and Auto-Fill can no longer be clicked in a loop.
- The CAREER button on the home screen is recognized more reliably.

### Fixed
- **Mood-recovery deadlock at career start.** When the trainee needed mood recovery on the very first turn, the bot could loop forever wanting to recover but never being allowed to. It now trains once first, then recovers mood on the next turn.
- The skill-buy retry loop described above.
- Maiden Race never retrying a transient failure within the same day.
- Trackblazer looping when the Training button failed to click.

### Documentation
- Added this CHANGELOG.md with full history from the fork baseline forward.
- Release notes on GitHub are now generated from this changelog automatically, so the two always match.

---

## 1.0.2 - 2026-04-14

### Changed
- **Release builds hardened for public distribution.** Releases are now always properly signed (a build that can't be signed fails instead of shipping wrong), and only release-appropriate network rules ship in the release APK.

### Fixed
- It is no longer possible to accidentally publish an unsigned or debug-signed release build.

---

## 1.0.1 - 2026-04-13

### Fixed
- **Crash on first launch.** The icon library the app used could crash it the very first time it opened; every icon was swapped to a different library that doesn't.
- Corrected several default values in Run Queue Settings and related pages.

---

## 1.0.0 - 2026-04-13

### Added
- **Rebrand to UMA Auto+** - new app name, package identity (`com.lhceist41.uma_auto_plus` so it can live side-by-side with the upstream app), app icon, and splash.
- Version numbering reset to `1.0.0` for the first proper branded release.
- In-app update checker that polls the GitHub releases feed and surfaces new versions inside the app.

### Changed
- Queue defaults: `totalRuns` 2 → 5, `autoFillSupports` false → true, to reflect the common multi-run workflow.
- Built-in character presets: 51 presets (17 characters × 3 scenarios), picked from a filter-by-scenario menu on the Home page.

---

## 5.5.1 - 2026-04-13

### Added
- **Crash resilience for the multi-run queue.** Queue progress is saved continuously, so if the app crashes mid-queue you're told about it on the next launch and can pick up where it left off. Logging load during long runs was also reduced.

### Fixed
- Long automation runs no longer overload the app's UI, which in testing was the root cause of the mid-run crashes.

---

## 5.5.0 - 2026-04-13

### Added
- **First public GitHub release** of the fork.
- **Multi-run queue.** Queue 2–20 consecutive career runs of the same scenario. Between runs, the bot walks itself from the career-complete screen back through home, scenario select, deck setup, and confirmation into the next career -- no input needed.
- **Queue progress UI.** Home page shows the current run number, total runs, and a skip-current-run button while a queued session is active. Interrupted queues are detected on next launch and the user is offered to resume.
- **Start the bot from anywhere.** If you start it from the home screen, scenario select, or deck setup instead of the training menu, it finds its own way to the training menu first.
- **Run Queue Settings page** with controls for: total runs, delay between runs, stop-on-error behaviour, reuse-last-launch-setup, and auto-fill support deck.
- **Automatic releases.** Every release is built, signed, and published to GitHub automatically.

### Changed
- README updated to clearly credit the upstream project and link back to steve1316/uma-android-automation.

</details>

---

[1.7.4]: https://github.com/lhceist41/uma-auto-plus/compare/v1.7.3...v1.7.4
[1.7.3]: https://github.com/lhceist41/uma-auto-plus/compare/v1.7.2...v1.7.3
[1.7.2]: https://github.com/lhceist41/uma-auto-plus/compare/v1.7.1...v1.7.2
[1.7.1]: https://github.com/lhceist41/uma-auto-plus/compare/v1.7.0...v1.7.1
[1.7.0]: https://github.com/lhceist41/uma-auto-plus/compare/v1.6.0...v1.7.0
[1.6.0]: https://github.com/lhceist41/uma-auto-plus/compare/v1.5.0...v1.6.0
[1.5.0]: https://github.com/lhceist41/uma-auto-plus/compare/v1.4.0...v1.5.0
[1.4.0]: https://github.com/lhceist41/uma-auto-plus/compare/v1.3.8...v1.4.0
[1.3.8]: https://github.com/lhceist41/uma-auto-plus/releases/tag/v1.3.8
[1.3.7]: https://github.com/lhceist41/uma-auto-plus/releases/tag/v1.3.7
[1.3.6]: https://github.com/lhceist41/uma-auto-plus/releases/tag/v1.3.6
[1.3.5]: https://github.com/lhceist41/uma-auto-plus/releases/tag/v1.3.5
[1.3.4]: https://github.com/lhceist41/uma-auto-plus/releases/tag/v1.3.4
[1.3.3]: https://github.com/lhceist41/uma-auto-plus/releases/tag/v1.3.3
[1.3.2]: https://github.com/lhceist41/uma-auto-plus/releases/tag/v1.3.2
[1.3.1]: https://github.com/lhceist41/uma-auto-plus/releases/tag/v1.3.1
[1.3.0]: https://github.com/lhceist41/uma-auto-plus/releases/tag/v1.3.0
[Unreleased]: https://github.com/lhceist41/uma-auto-plus/compare/v1.10.4...main
[1.10.4]: https://github.com/lhceist41/uma-auto-plus/compare/v1.10.3...v1.10.4
[1.10.3]: https://github.com/lhceist41/uma-auto-plus/compare/v1.10.2...v1.10.3
[1.10.2]: https://github.com/lhceist41/uma-auto-plus/compare/v1.10.1...v1.10.2
[1.10.1]: https://github.com/lhceist41/uma-auto-plus/compare/v1.10.0...v1.10.1
[1.10.0]: https://github.com/lhceist41/uma-auto-plus/compare/v1.9.1...v1.10.0
[1.9.1]: https://github.com/lhceist41/uma-auto-plus/compare/v1.9.0...v1.9.1
[1.9.0]: https://github.com/lhceist41/uma-auto-plus/compare/v1.8.0...v1.9.0
[1.8.0]: https://github.com/lhceist41/uma-auto-plus/compare/v1.7.5...v1.8.0
[1.7.5]: https://github.com/lhceist41/uma-auto-plus/compare/v1.7.4...v1.7.5
