# How It Works

A comprehensive guide to the inner workings of the app. This document explains what the bot does at each step of a campaign, how it makes decisions, and how each scenario differs.

## Table of Contents

- [1. Architecture Overview](#1-architecture-overview)
- [2. The Turn System](#2-the-turn-system)
- [3. The Main Loop](#3-the-main-loop)
- [4. A Turn in Detail](#4-a-turn-in-detail)
- [5. Decision Engine](#5-decision-engine)
- [6. Training System](#6-training-system)
- [7. Racing System](#7-racing-system)
- [8. Training Events](#8-training-events)
- [9. Scenario: URA Finale](#9-scenario-ura-finale)
- [10. Scenario: Unity Cup](#10-scenario-unity-cup)
- [11. Scenario: Trackblazer](#11-scenario-trackblazer)
- [12. Scenario: Grand Concert](#12-scenario-grand-concert)
- [13. Scenario: Grandmasters](#13-scenario-grandmasters)
- [14. Skill Purchasing](#14-skill-purchasing)
- [15. Spark Reroll and the Selection Chooser](#15-spark-reroll-and-the-selection-chooser)
- [16. The Start Persistence Barrier](#16-the-start-persistence-barrier)
- [17. Career Launch: Build-Aware Launch, Smart Borrow, and Recovery](#17-career-launch-build-aware-launch-smart-borrow-and-recovery)

---

## 1. Architecture Overview

The bot is an Android app built with a **React Native** frontend (settings UI, message log) and a **Kotlin** backend (automation engine). It uses the [Android CV Automation Library](https://github.com/steve1316/android-cv-automation-library) framework to interact with the game.

**How it sees the screen:** A `MediaProjectionService` captures the device screen. The bot then uses **OpenCV template matching** (TM_CCOEFF_NORMED with multi-scale search) to detect buttons, icons, and dialogs, **OCR** (Google ML Kit + Tesseract) to read text like stat values, event names, and race names, and optionally **YOLOv8 object detection** (via ONNX Runtime) to detect training stat gain digits with higher accuracy than template matching.

**How it interacts:** An `AccessibilityService` performs tap and swipe gestures on the device.

**How it decides:** The bot runs a `process()` loop that is called repeatedly by the `Game` class. Each call handles one "tick" — detecting which screen the game is on and taking the appropriate action.

```mermaid
classDiagram
    class Campaign {
        +process() TaskResult?
        +handleMainScreen() Boolean
        +decideNextAction() MainScreenAction
        +executeAction() Boolean
    }
    Campaign <|-- UraFinale
    Campaign <|-- UnityCup
    Campaign <|-- Trackblazer
    Campaign <|-- GrandConcert
    Campaign <|-- Grandmasters
    Campaign *-- Racing
    Campaign *-- Training
    Campaign *-- TrainingEvent
    Campaign *-- SkillPlan
    Campaign *-- Trainee
```

The `Game` class instantiates the correct scenario subclass (`UraFinale`, `UnityCup`, `Trackblazer`, `GrandConcert`, or `Grandmasters`) based on the user's selection, then calls `process()` in a loop until the campaign ends or the bot is stopped. The selection is normalized first, so a scenario stored under any of its accepted spellings still dispatches to one subclass.

### Module map

Ownership and boundaries for the parts whose responsibility is not obvious from the filename. The
full directory listing is not reproduced here — read the tree from the repository, which is always
current.

| Module | Responsibility |
|---|---|
| `Game.kt` | Top-level orchestrator. Owns the `Campaign` instance and drives the tick loop |
| `Task.kt` | Bot lifecycle — start, stop, runtime cap |
| `Campaign.kt` | Abstract base class for one career. Owns `Trainee`, `Racing`, `Training`, `SkillPlan`, the date, deck validation, the mood floor, and dialog dispatch |
| `StartModule.kt` | The JavaScript ↔ Kotlin bridge (start/stop, accessibility status) **and** the run queue |
| `CareerLaunchNavigator.kt` | The between-career state machine: career summary → home → set up and start the next run. Distinct from the in-career loop |
| `bot/campaigns/Grandmasters.kt` | The Grandmasters scenario: fragments, Divine Wisdom and special races (see section 13) |
| `DialogHandler.kt` | Cross-cutting dialog dispatch for dialogs shared by all scenarios |
| `TrainingEventRecognizer.kt` | OCR plus a Jaro-Winkler matcher for event names |
| `components/` | Kotlin objects that wrap the template-match PNG assets. A component is the code-side handle for an image under `assets/images/components/` |
| `types/Trainee.kt` | Stats, aptitudes, mood, energy, conditions, and their OCR readers |
| `types/GameDate.kt` | Turn arithmetic and date OCR |
| `utils/CustomImageUtils.kt` | Bitmap helpers, OCR wrappers, scenario-aware support detection |
| `BuildAwareLaunchGate.kt` | The structural gate deciding whether a build-aware launch transaction may reach Start Career (see section 17) |
| `utils/FinalConfirmationProbes.kt` / `FinalConfirmationModeGate.kt` | Pixel read and flow decision for the Normal-Career-vs-Independent-Training mode gate before Start Career (see 17.5) |
| `ProductionHostScrollRecovery.kt` / `HostAdbInputTransport.kt` | The optional, bounded host-companion swipe recovery rung and its authenticated ADB transport (see 17.4) |

The frontend (`src/`) is a React Native settings and log UI. `src/context/BotStateContext.tsx` holds
the canonical `Settings` shape; `src/data/characterPresets.ts` holds the preset library. Kotlin reads
settings back through `SettingsHelper`, so a setting added on one side does nothing until it exists on
both.

---

## 2. The Turn System

A full campaign spans **75 turns** across 3 years plus a finale season (78 turns in Grandmasters):

| Year | Turns | Months |
|------|-------|--------|
| **Junior** | 1–24 | Pre-Debut (1–11), Debut Race (12), Post-Debut (13–24) |
| **Classic** | 25–48 | Regular (25–36), Summer (37–40), Regular (41–48) |
| **Senior** | 49–72 | Regular (49–60), Summer (61–64), Regular (65–72) |
| **Finale** | 73–75 | Qualifier (73), Semi-Final (74), Finals (75) |

Each year has 12 months with 2 phases each (Early and Late), totaling 24 turns per year. Months run from January through December.

Grandmasters has its own finale: turns 73-77 are training turns and turn 78 is one final race ([section 13](#13-scenario-grandmasters)). The finale row and chart show the other scenarios.

```mermaid
gantt
    title Campaign Timeline (75 Turns)
    dateFormat X
    axisFormat %s
    section Junior Year
    Pre-Debut (1-11)     :a1, 1, 11
    Debut Race (12)      :milestone, m1, 12, 12
    Post-Debut (13-24)   :a2, 13, 24
    section Classic Year
    Regular (25-36)      :a3, 25, 36
    Summer (37-40)       :crit, a4, 37, 40
    Regular (41-48)      :a5, 41, 48
    section Senior Year
    Regular (49-60)      :a6, 49, 60
    Summer (61-64)       :crit, a7, 61, 64
    Regular (65-72)      :a8, 65, 72
    section Finale
    Qualifier (73)       :crit, a9, 73, 73
    Semi-Final (74)      :crit, a10, 74, 74
    Finals (75)          :crit, a11, 75, 75
```

> [!NOTE]
> Sections highlighted in red are **special periods** where normal gameplay rules change: Summer is a training-only period for the bot, and Finale forces mandatory back-to-back races.

**Key periods:**
- **Pre-Debut (turns 1–11):** No races are available yet. The bot focuses on training and building relationships.
- **Summer (turns 37-40 and 61-64):** The bot trains instead of racing: racing requirements and extra races are skipped, unless the in-game race agenda is on with Skip Summer Training for Agenda.
- **Finale (turns 73-75, not Grandmasters):** Three mandatory back-to-back races. Injury and consecutive race checks are skipped.

**Date detection:** The bot reads the date string from the screen via OCR (e.g., "Classic Year Early Feb") and converts it to an internal turn number. During Pre-Debut, it reads a "turns remaining" countdown instead. During Finale, it detects the goal text or Trackblazer's "X/3" indicator. In Grandmasters it reads the "GM underway" label and the turns-left counter.

---

## 3. The Main Loop

Every tick of the bot calls `process()`, which checks the current screen and dispatches to the appropriate handler:

```mermaid
flowchart TD
    Start["process() called"] --> Dialogs{"Any dialogs\ndetected?"}
    Dialogs -->|Yes| HandleDialog["Handle dialog\n(close, confirm, etc.)"]
    HandleDialog --> Return["Return null\n(continue loop)"]
    Dialogs -->|No| MainScreen{"On the\nMain Screen?"}
    MainScreen -->|Yes| HandleMain["handleMainScreen()\n(full turn logic)"]
    HandleMain --> Return
    MainScreen -->|No| TrainingEvent{"Training Event\nscreen?"}
    TrainingEvent -->|Yes| HandleEvent["handleTrainingEvent()\n(select reward option)"]
    HandleEvent --> Return
    TrainingEvent -->|No| MandatoryRace{"Mandatory Race\nPrep screen?"}
    MandatoryRace -->|Yes| HandleMandatory["handleRaceEvents()\n(enter mandatory race)"]
    HandleMandatory --> Return
    MandatoryRace -->|No| RacingScreen{"Already on\nRacing screen?"}
    RacingScreen -->|Yes| HandleRace["handleStandaloneRace()\n(complete the race)"]
    HandleRace --> Return
    RacingScreen -->|No| EndScreen{"Career End\nscreen?"}
    EndScreen -->|Yes| FinalUpdate["Purchase career-end skills\nRead final fan count\nLog final stats"]
    FinalUpdate --> Complete["Return Success\n(career task ends)"]
    EndScreen -->|No| CampaignSpecific{"Campaign-specific\ncondition?"}
    CampaignSpecific -->|Yes| HandleCampaign["Handle scenario logic\n(e.g. Unity Cup race)"]
    HandleCampaign --> Return
    CampaignSpecific -->|No| Inheritance{"Inheritance\nevent?"}
    Inheritance -->|Yes| HandleInherit["Accept inheritance"]
    HandleInherit --> Return
    Inheritance -->|No| Misc["Perform misc checks\nor tap to progress"]
    Misc --> Return
```

**Key points:**
- **Dialogs are always checked first.** Any popup (confirmation, warning, tutorial) is handled before any other logic runs.
- **Main Screen handling** is where the core turn logic lives — stat updates, decision-making, and action execution all happen here.
- **Training Events** appear after a training or race completes and offer reward choices.
- **Campaign-specific conditions** (`checkCampaignSpecificConditions()`) allow each scenario to inject custom screen detection: URA Finale's Duel screen, Unity Cup's opponent selection screen, Grand Concert's concert-pending screen, or Grandmasters' special race day.
- If no known screen is detected, the bot escalates: it closes an unidentified dialog, nudges the screen, saves diagnostic captures, and stops the run after 25 consecutive unknown ticks.

> [!TIP]
> The main loop is designed to be **idempotent**: each call to `process()` handles exactly one screen transition. If the game is between screens or in an animation, the bot waits and re-checks on the next tick.

---

## 4. A Turn in Detail

When the bot detects it is on the Main Screen, `handleMainScreen()` orchestrates the full turn:

```mermaid
sequenceDiagram
    participant Bot as Campaign
    participant OCR as OCR Engine
    participant State as Game State

    Bot->>Bot: onBeforeMainScreenUpdate()
    Note over Bot: Scenario hook (e.g. Trackblazer shop check)

    Bot->>OCR: Read date string from screen
    OCR-->>Bot: "Classic Year Early Feb"
    Bot->>State: updateDate() → turn 27

    Note over Bot: Date changed → reset daily flags

    par 9 parallel OCR threads (5s timeout)
        Bot->>OCR: Read Speed stat
        Bot->>OCR: Read Stamina stat
        Bot->>OCR: Read Power stat
        Bot->>OCR: Read Guts stat
        Bot->>OCR: Read Wit stat
        Bot->>OCR: Read Skill Points
        Bot->>OCR: Read Mood
        Bot->>OCR: Read Energy
        Bot->>OCR: Check racing requirements
    end

    Bot->>Bot: Update aptitudes (first time only)
    Bot->>Bot: Update fan count (if needed)
    Bot->>Bot: performGlobalChecks()
    Bot->>Bot: onMainScreenEntry()
    Note over Bot: Scenario hook (e.g. Trackblazer item usage)
    Bot->>Bot: decideNextAction()
    Bot->>Bot: executeAction()
```

### 4.1 Parallel Turn-Start Updates

Every time the date changes, the bot reads the trainee's current state using **9 parallel OCR threads** coordinated by a `CountDownLatch` with a **5-second timeout**:

| Thread | Reads | Method |
|--------|-------|--------|
| 1–5 | Speed, Stamina, Power, Guts, Wit | `trainee.updateStats()` |
| 6 | Skill Points | `trainee.updateSkillPoints()` |
| 7 | Mood (icon-based detection) | `trainee.updateMood()` |
| 8 | Racing requirements (fans/trophies) | `racing.checkRacingRequirements()` |
| 9 | Energy (bar position) | `trainee.updateEnergy()` |

Thread 8 (racing requirements) is **skipped during summer** since no races are available, leaving 8 threads. The one exception is a user in-game race agenda with summer training skipped: that combination can still race in summer, so the thread stays. Logging output is temporarily disabled during parallel reads to avoid garbled messages, then re-enabled after all threads complete.

> [!WARNING]
> If any thread is still running after the 5-second wait, the bot continues silently with whatever data it managed to read. Values not yet updated keep their previous turn's value, and a late thread can still update them afterwards. The bound exists only to cap a hung thread; the whole set normally finishes in well under two seconds.

### 4.2 Global Checks

After stat updates, the bot performs several global checks that can stop or pause the campaign:

1. **Pre-Finals Skill Shopping (turn 72):** If the `preFinals` skill plan is enabled, the bot opens the skill shop once and purchases skills before entering the finale. When turn 72 is a goal race, it does this on the first finale turn instead.
2. **Adaptive skill triggers:** In Adaptive skill mode, a critical race one or two turns away, or an affordable planned skill, can open the skill screen before the threshold check (see section 14).
3. **Skill Point Threshold:** If skill points reach the configured threshold, the bot either runs the `skillPointCheck` skill plan or stops entirely.
4. **Stop Before Finals:** If `enableStopBeforeFinals` is on and the bot reaches turn 72, it stops so the user can take over for the finals.
5. **Stop at Date:** If the current date matches any user-configured stop dates, the bot stops.

In Grandmasters, items 1 and 4 still act on turn 72. The SWBC, five training turns and the final race are still ahead then.

### 4.3 Scenario Hooks

Each scenario can override these hooks to inject custom logic at specific points in the turn:

| Hook | When Called | Example Usage |
|------|-----------|---------------|
| `onBeforeMainScreenUpdate()` | Before date detection | Trackblazer: check if shop visit is needed. Grand Concert: open the Lesson shop and spend performance points |
| `onAfterTurnStartUpdates()` | After parallel OCR reads | Additional post-update logic |
| `onMainScreenEntry()` | Before decision-making | Trackblazer: use training items |
| `onScheduledRacePrepScreen()` | On the Race Prep screen before a scheduled or mandatory race | Trackblazer: use race items (hammers, glow sticks) |
| `handleRaceEventFallback()` | When a race attempt fails (e.g. consecutive race limit) | Trackblazer: back out and train instead (non-mandatory races only) |
| `resetDailyFlags()` | When date changes | Reset scenario-specific per-turn flags |
| `onTrainingFacilityAnalyzed()` | While each training is analyzed | Grandmasters: read the fragment badges |
| `onTrainingExecuted()` | When a training is committed | Grandmasters: add the fragment to the tracked slots |
| `grandmastersFragmentContext()` | While trainings are scored | Grandmasters: supply badges and free slots |
| `selectScenarioEventOptionOverride()` | After default event scoring | Grandmasters: pick a fragment colour |
| `handleScenarioTryAgain()` | When the Try Again dialog opens | Grandmasters: retry rules for scenario races |
| `handleStandaloneRace()` | When the bot is already on a race screen | Grandmasters: keep special race handling |
| `isScenarioHandledDialog()` | When the shared handler does not know a dialog | Grandmasters: keep Wisdom Acquired from being reported as unknown |
| `onCareerReenteredFromLobby()` | After a lobby re-entry or game reopen | Grand Concert and Grandmasters: clear same-turn scenario state |

The hooks above fire at points *within* a turn. Separately, a scenario subclass can override these
core `Campaign` members, which define the turn itself:

| Override | Purpose |
|---|---|
| `process()` | Called every tick from `Game`. Detects the current screen and dispatches |
| `handleMainScreen()` | Decides the next action while on the Home training screen |
| `handleRaceEvents(isScheduledRace)` | Scenario-specific race entry. Trackblazer, for example, restricts which prediction tiers it will enter |
| `handleDialogs(dialog, args)` | Dialog dispatch; cascades to `DialogHandler` for dialogs shared across scenarios |
| `checkCampaignSpecificConditions()` | Screen detection a scenario owns. Unity Cup: the opponent selection screen. Grand Concert: the concert-pending screen (its Complete Career screen is recognised by `checkEndScreen` instead, so the shared career-end path owns it). Grandmasters: the special race day screen, and a Wisdom Acquired dialog the dialog reader missed |
| `checkEndScreen()` | Career-end detection. The default matches the shared Complete Career button template; Grand Concert also accepts its own pixel probe, because the probe recognises the screen mid-fade before the template clears its confidence gate, and losing that race once stranded a career with every skill point unspent (2026-07-26) |
| `openCareerEndSkillScreen()` | How the career-end skill screen is reached. The default clicks the shared Learn button; Grand Concert drains leftover performance points first, then uses the Complete Career layout's own Skills button, because the shared template does not exist on that screen. A drain that never saw the Lessons list stays retryable rather than counting as done |
| `shouldRecoverMood(sourceBitmap)` | Mood-floor check, configurable through the `moodFloor` setting |
| `recoverMood(...)` / `performMoodRecovery(...)` | The mood-recovery action paths |
| `runDeckValidation()` | One-shot check at career start. Warns when preferred-distance or preferred-style aptitude is below the floor, then warns on prediction visibility when the best distance aptitude is below B. Informational — it does not block |

---

## 5. Decision Engine

The `decideNextAction()` method determines what the bot should do this turn. It follows a strict **priority waterfall** — the first matching condition wins:

```mermaid
flowchart TD
    Start["decideNextAction()"] --> A{"Mandatory Race?"}
    A -->|Yes| RACE["→ RACE"]
    A -->|No| B{"Racing popup\nencountered?"}
    B -->|Yes| RACE
    B -->|No| R{"Pinned recreation\nouting today?"}
    R -->|Yes| DATE["→ DATE"]
    R -->|No| S{"Scheduled Race?"}
    S -->|Yes| RACE
    S -->|No| C{"Force Racing\nenabled?"}
    C -->|Yes| RACE
    C -->|No| D{"Maiden race\nnot completed?"}
    D -->|Yes| RACE
    D -->|No| F{"Fan, Trophy, or goal-point\nrequirement active?"}
    F -->|Yes| RACE
    F -->|No| E{"Pre-Summer prep?\n(June Late, Classic/Senior)"}
    E -->|Yes| PreSummer{"Energy < 70%?"}
    PreSummer -->|Yes| REST["→ REST"]
    PreSummer -->|No| MoodCheck{"Mood < Great?"}
    MoodCheck -->|Yes| RECOVER["→ RECOVER_MOOD"]
    MoodCheck -->|No| WIT["→ TRAIN (forced Wit)"]
    E -->|No| G{"Injury detected?\n(skipped in Finale,\nGrandmasters: turn 78 only)"}
    G -->|Yes| NONE["→ NONE\n(injury handled internally)"]
    G -->|No| H{"Mood recovery\nneeded?"}
    H -->|Yes| RECOVER
    H -->|No| I{"Eligible for\nextra racing?"}
    I -->|Yes| RACE
    I -->|No| TRAIN["→ TRAIN"]
```

**Priority explanations:**

1. **Mandatory Race:** If the game shows a career-goal race ribbon, the bot must race. No choice here. A goal race day opens without the Main screen, so the bot reads the date from the race list before it looks the race up; the race name and grade it logs and acts on (Alarm Clock policy, graded race events) are that day's. If that read fails, it logs a warning and keeps the turn from the last Main screen. Finale days are dated on the Main screen before their race, so the race list date is not read there.
2. **Racing popup:** If a previous race selection triggered a popup that wasn't fully resolved, continue with racing.
3. **Pinned recreation outing:** A recreation turn pinned by the dating schedule. It sits between the two race checks deliberately: a mandatory career-goal race still outranks it, but it outranks a scheduled in-game agenda race. With the dating schedule off this is a settings-only check that costs nothing.
4. **Scheduled Race:** A race the user's in-game agenda has scheduled for this turn.
5. **Force Racing:** User setting that bypasses all other logic and forces racing every turn.
6. **Maiden Race:** The first race of the campaign must be completed before regular training resumes.
7. **Fan/Trophy/Goal-point Requirements:** If the game requires a minimum fan count, trophy count, or goal race points, the bot prioritizes racing to meet it. This deliberately outranks the pre-summer prep below, because the forced rest or mood turn would otherwise eat the very turn the requirement needed. If no race turns out to be available, the flags reset and the turn falls back to training.
8. **Pre-Summer Prep (June Late):** On the last turn before Summer training, the bot ensures energy is high (≥70%) and mood is Great. If energy is low, it rests. If mood is low, it recovers mood. If both are fine, it trains Wit (which recovers some energy in preparation for Summer Training).[^1] Controlled by Must Rest before Summer (`training.mustRestBeforeSummer`, on by default); skipped when a mandatory Racing Plan race falls on that turn or a fan emergency is active.
9. **Injury Check:** If an injury is detected, the bot handles it (usually by resting). This check is **skipped during Finale turns** since those races are mandatory. In Grandmasters it is skipped only on turn 78.
10. **Mood Recovery:** If mood is below the Mood Floor setting (`training.moodFloor`, default Good, so Normal or below), the bot recovers before training (bad mood penalizes training gains).
11. **Extra Racing:** If the bot is eligible for extra races (based on farming fans, racing plan, or smart racing logic), it races.
12. **Default: Train.** If nothing else applies, the bot trains.

[^1]: Wit is chosen as the "throwaway" training because it recovers some energy, helping the trainee enter Summer Training in better condition.

> [!NOTE]
> **Trackblazer override:** Trackblazer's `decideNextAction()` layers several hijacks over the base waterfall before delegating to it: summer training, finale training, a pinned recreation outing, the post-debut bond window, and a low-energy guard, and last of all **Irregular Training**: evaluating whether a high-value training opportunity exists that's worth skipping a race for. See [Section 11.6](#116-irregular-training) for details.

### 5.1 Outcome Measurement

Every career ends with a structured `[CAREER_END]` log line carrying an `outcome=` label: `COMPLETED` (reached the career-end screen with no confirmed force-end), `FORCE_END` (a lost goal race whose Try Again dialog the bot closed, `forceEndReason="MANDATORY_RACE_LOST"`, or a career-end screen reached at turn 72 or earlier, `forceEndReason="ENDED_BEFORE_FINALE"`; a lost URA finale race is recorded by the finale win count instead when race retries are on), or `INCOMPLETE` (a non-completion result: user stop, watchdog timeout, or unhandled exception). A separate `quality=` field splits `COMPLETED` by the finale results: `WIN`, `FINALE_LOST`, or `COMPLETED` when no URA-style finale was observed.

Alongside the log line, each career appends one JSON record to an on-device corpus (`files/outcomes/careers.jsonl`) carrying those fields plus the app version and a **config fingerprint** — a stable hash of the tunables that shape play (stat priorities and targets, racing flags, the racing-plan content, skill threshold, mood floor, and the Trackblazer overrides), snapshotted when the campaign is constructed so a rotation switch between runs cannot mislabel the record. A dev-side tool (`scripts/analyze-outcomes.mjs`, backed by `src/lib/outcomeAnalysis.ts`) reads the corpus — and harvests the older ledger lines out of pulled message logs — and reports per-trainee outcome distributions per config arm: how many full arcs versus early exits, fan and stat percentiles, and the turns each arm tends to die at. This is what lets a tuning change be measured across many runs instead of judged one at a time.

### 5.2 Decision Trace Records

Each main-screen turn's decision evidence is written a second time as a machine-readable `decision_trace` JSON line by `DecisionTrace` (`bot/DecisionTrace.kt`), alongside the `[DECISION]` Decision Report the same evidence renders for a human reading one run's log. This lets a turn be examined across many careers without parsing log prose.

Tracing is gated by `DecisionCorpusGate.factualCorpusEnabled()`: it records when the dedicated **Record Decision Data** setting is on (the default) or debug diagnostics are active (a debug build or Debug Mode enabled). The Decision Report itself stays strictly debug-only and is unaffected by Record Decision Data.

The record is written inside `DecisionTracer.emit()`, which runs *after* the turn's action has already executed. It observes the decision; it never participates in it. A serializer or disk-append failure is caught and warned, and the turn continues untouched -- it is not retried and no tap repeats. The same observed state produces the same action whether tracing is on, off, or broken.

Full field-level schema, versioning rules and an example record: [docs/CORPUS_COLLECTION.md](docs/CORPUS_COLLECTION.md).

### 5.3 Career State Records

`CareerState` (`bot/CareerState.kt`) is a second, separate telemetry stream that captures the coherent pre-decision world facts the engine sees, written as its own `career_state` record type. It is deliberately **not** the same thing as a decision trace: a decision-trace `state` block is the **turn-open** snapshot, while a career-state record is the immutable **pre-decision** snapshot taken later in the same turn, immediately before `decideNextAction()` runs. Race-cache buys, global-check skill purchases and item use can occur between those two boundaries, so the two snapshots are related but not identical, and neither is derivable from the other.

It rides the same `factualCorpusEnabled` gate as the decision trace and the same non-fatal, shadow-only policy: nothing in the gameplay path reads it, and a serialization or append failure is swallowed so a telemetry fault can never change a turn. Each record carries a per-career `seq` that joins it to the decision-trace record for the same turn; `career_finalize` remains the owner of the career outcome.

Full field-level schema and the `seq` join-key details: [docs/CORPUS_COLLECTION.md](docs/CORPUS_COLLECTION.md).

---

## 6. Training System

The training system analyzes all 5 training options (Speed, Stamina, Power, Guts, Wit), scores them, and selects the best one.

### 6.1 Training Analysis Pipeline

When `analyzeTrainings()` is called:

1. **Iterate all 5 stats:** For each stat, the bot clicks the corresponding training tab button.
2. **Stat gain detection per training:**
   - Main stat gain and sub-stat gains (detected via template matching or optionally **YOLO** — see below)
   - Failure chance percentage
   - Relationship bar colors (blue, green, orange) for support card characters present
   - Rainbow count (number of rainbow indicators)
   - Skill hints available
3. **Results are cached** for the current turn in `cachedAnalysisResults` to avoid re-reading if the training screen is visited multiple times.
4. **Filtering:** Trainings exceeding the maximum failure chance threshold (default 20%) are excluded, unless risky training mode or Good-Luck Charm overrides are active.

**YOLO Stat Detection:** When `enableYoloStatDetection` is enabled, stat gain digits are detected using a **YOLOv8 nano** model (`best.onnx`) instead of template matching. The model is trained to detect 11 classes (digits 0–9 and the '+' symbol) in small crops around each stat's gain number (130x50 in the training set; the runtime crop is sized from the live row). It runs via ONNX Runtime with a confidence threshold of 0.8 and IoU threshold of 0.45 for NMS. The `YoloDetector` is loaded once as a singleton and kept in memory. Both detection methods coexist; the setting controls which one is used at runtime. The YOLO training pipeline and model export tools live in the [yolo/](yolo/) directory.

### 6.2 Scoring Algorithm

From Classic Year onward each training option receives a weighted score from `calculateRawTrainingScore()`. During Pre-Debut and Junior Year the bot scores trainings by relationship-bar progress only (`scoreFriendshipTraining`) to build bonds; Unity Cup uses its own mode through Classic Year (10.4), and Grand Concert adds a point-income multiplier (section 12):

$$\text{Score} = \bigl(\text{StatEfficiency} \times w_{\text{stat}} + \text{Relationship} \times w_{\text{rel}} + \text{Misc} \times w_{\text{misc}}\bigr) \times \text{RainbowMultiplier}$$

| Component | Weight (with relationships) | Weight (without) | What It Measures |
|-----------|---------------------------|-------------------|-----------------|
| Stat Efficiency | 60% | 70% | How much the stat gain moves toward the target for the trainee's distance |
| Relationship | 10% | 0% | Support card relationship bar progress (blue = 2.5, green = 1.0, orange = 0.0) |
| Misc | 30% | 30% | Mood gain, bond progress, skill hints, and other bonuses |

**Rainbow Multiplier:**
- If rainbow training bonus is enabled: **2.0x**
- If rainbow training bonus is disabled but rainbows are present: **1.5x**
- No rainbows: **1.0x**

Rainbow training is heavily favored because it improves overall stat ratio balance. Applied only from Classic Year onward.

**Anticipatory rainbow bonus:** From Year 2 onward, a training that has no rainbow yet but shows at least one support bar heading toward maximum friendship (blue or green, past 10% fill) receives a smaller rainbow-style multiplier, scaled by how full those bars are and capped at 1.6x, well below a real rainbow. It nudges the bot toward a room that is one turn away from rainbowing instead of spending that turn elsewhere. Gated on the `enablePrioritizeNearMaxFriendship` setting (on by default).

> [!IMPORTANT]
> **Stat Cap Awareness:** If a stat is at or above the effective cap, training for that stat scores **0** and is skipped. The effective cap is the absolute cap less a 100-point buffer, less a reserve for the stats the remaining finale races will still award (15 per race, so 45 for any turn up to 72, shrinking to 0 by the last turn). The one exception is a **one-time rainbow allowance**: a stat can be trained past the buffer if it's a rainbow training and that stat hasn't used this allowance yet.

### 6.3 Special Training Modes

<details>
<summary><strong>Risky Training</strong></summary>

When enabled, the bot will accept trainings with higher failure chances if the stat gain is large enough:
- **Minimum stat gain:** Configurable (default 30)
- **Maximum failure chance:** Configurable (default 25%)

This overrides the normal failure chance filter for trainings that meet both thresholds.
</details>

<details>
<summary><strong>Rainbow Training Bonus</strong></summary>

When enabled, rainbow trainings receive a 2.0x score multiplier instead of 1.5x. This makes the bot more aggressively pursue rainbow training opportunities, which provide balanced stat gains across multiple categories.
</details>

<details>
<summary><strong>Train Wit During Finale</strong></summary>

During Finale turns (73–75), if the trainee's energy is too low for optimal training, the bot normally rests. With this setting enabled, it **trains Wit instead of resting**, since:
- Energy recovery is less valuable when only 1–3 turns remain
- Wit training typically has low failure chance
- On turn 75 (the final turn), resting is completely pointless, so Wit is always forced

In Grandmasters the setting covers turns 73-77, and Wit is always forced on turn 77.
</details>

<details>
<summary><strong>Skill Hint Prioritization</strong></summary>

When enabled, the bot adds bonus weight to trainings that offer skill hints, making it more likely to choose trainings where support cards are offering learnable skills.
</details>

### 6.4 Training Configuration Summary

| Setting | Default | Effect |
|---------|---------|--------|
| Stat Prioritization | Wit, Speed, Power, Stamina, Guts | Order determines scoring weight for stat gains |
| Training Blacklist | (empty) | Stats in this list are never selected |
| Max Failure Chance | 20% | Trainings above this are filtered out |
| Disable on Maxed Stat | true | Skip training for stats at/above buffer |
| Rainbow Training Bonus | true | 2.0x multiplier for rainbow trainings |
| Train Wit During Finale | false | Wit training instead of resting during finale |
| Risky Training | true | Accept higher failure for larger gains |

---

## 7. Racing System

The racing system handles race detection, selection, execution, and result processing.

### 7.1 Race Types

| Type | Detection | When |
|------|-----------|------|
| **Mandatory** | `IconRaceDayRibbon` or `IconGoalRibbon` | Game-forced races (Debut, Finale, goal races) |
| **Scheduled** | `LabelScheduledRace` | Races from the user's in-game agenda |
| **Extra** | Eligibility check | Fan farming, racing plan, or smart racing |
| **Maiden** | First race flag | Must be completed once before regular training |

### 7.2 Extra Race Eligibility

The bot determines if extra races should be run via `checkEligibilityToStartExtraRacingProcess()`:

- **Force Racing:** Always race if the setting is enabled.
- **Fan/Trophy Requirements:** Race to meet minimum thresholds shown on screen.
- **Racing Plan:** User-defined schedule of specific races to enter on specific turns.
- **In-Game Race Agenda:** Follows the agenda set within the game itself.
- **Fan Farming:** Enters races based on a configurable interval (`daysToRunExtraRaces`).
- **Smart Racing / Look-Ahead:** Checks upcoming turns for higher-quality races and may defer racing to a better opportunity.

> [!IMPORTANT]
> **Trackblazer** bypasses smart racing logic entirely and races as aggressively as possible, only stopping for summer, finals, or when the consecutive race limit is reached.

### 7.3 Race Selection

When the bot decides to race:

1. **Open the race list** and scan available races.
2. **Database lookup:** Each detected race name is matched against an internal race database keyed by turn number. The database contains grade, fan reward, surface, and distance information.
3. **Grade priority:** G1 > G2 > G3 > OP > Pre-OP. Higher-grade races are always preferred. The race path also reads each row's **prediction-icon tier** (`PredictionTier`: NONE / SINGLE / DOUBLE); double-star rows are preferred and single-star rows are admitted only as last-resort candidates (see [Section 11.7](#117-race-selection) for the Trackblazer tier gating).
4. **Filtering:** Races can be filtered by minimum fan threshold, preferred terrain, preferred grades, and preferred distances.
5. **Selection:** The highest-priority race that passes all filters is selected.

### 7.4 Race Execution

Once a race is selected:

1. **Strategy Selection:** The bot applies the Junior Year Race Strategy setting during Junior Year and the Original Race Strategy setting afterwards. Both default to Default, which keeps the strategy the game already has selected; Auto picks from the trainee's aptitudes, and Front, Pace, Late or End force one.
2. **Skip or Manual:** If the "skip" button is available, the bot skips the race animation. Otherwise, it watches and fast-forwards.
3. **Retries:** If a race is lost and retries are enabled, the bot can retry it. After a failed goal race the game opens its Try Again dialog by itself; after any other race below 1st the results screen shows a lit Try Again button beside Next. The bot presses that button once for each lost G1, G2 or G3 race that is not a career goal, as long as more than 1 of the career's retries is left (more than 2 in Trackblazer): the rest stay for goal races and the finale. Other grades, a goal race passed below 1st, and a race whose grade or goal status the bot could not tell, are not retried. A retry uses the daily free retry or an Alarm Clock you hold; with neither left, the game offers to buy one for 10 carats and `alarmClockPolicy` decides (`Never` by default; `GoalRaces` buys only to retry a lost goal race; the others go by the race's grade). A lost goal race may use the rest of the career's retry budget (3, or 5 in Trackblazer), because losing it ends the career; once a purchase is declined, the race is not retried again. Any other race gets at most 1 retry, and the bot never retries a race it won or a goal it passed. The retries left in a career are saved, and after a restart the bot takes the saved number up again on the next main screen. Until then only failed goal races are retried, with the full budget. When the bot does not know them, for example in a career you started by hand that is already past the debut, only failed goal races are retried. Each retry logs what it spends (the daily free retry or an Alarm Clock, and whether `alarmClockPolicy` buys one when none is held) and what this race's limit and the career's retry budget leave; a closed dialog, or a lit Try Again the bot leaves for Next, logs the rule that stopped the retry. With Disable Race Retries on, the button is pressed only when Allow Daily Free Race Retry is on too, and only the free retry is used.
4. **Complete Career on Failure:** Only read when Disable Race Retries is on. If a mandatory race is lost and no daily free retry is used, this setting makes the bot close the Try Again dialog and finish the career instead of stopping. With race retries on, the bot always closes the dialog once its retries run out, and a closed dialog on a goal race records the career as `FORCE_END`.

Grandmasters scenario races follow their own rule: losing one never ends the career ([13.6](#136-special-races)).

> [!CAUTION]
> With Disable Race Retries on, losing a mandatory race without `enableCompleteCareerOnFailure` will **stop the bot entirely**. If you want fully unattended runs with retries disabled, make sure this setting is enabled.

---

## 8. Training Events

Training events are popup screens that appear after training or racing, offering the player a choice between 2+ reward options.

### 8.1 Event Detection

1. The bot detects the training event screen via template matching (`IconTrainingEventHorseshoe`).
2. **OCR reads** the event title and the character or support card name.
3. **Fuzzy string matching** (Jaro-Winkler algorithm) compares the detected text against the event database to identify which event this is and what each option rewards.

### 8.2 Override System

The bot checks for overrides in this priority order:

| Priority | Override Type | Description |
|----------|--------------|-------------|
| 1 | **Special Event** | Preset choices for game-critical events (New Year's, Shrine Visit, etc.), editable in the training event settings. A character override for the same event takes precedence |
| 2 | **Character Event** | User-configured choice for a specific character's events |
| 3 | **Support Event** | User-configured choice for a specific support card's events |
| 4 | **Scenario Event** | User-configured choice for scenario-specific events |
| 5 | **Default Scoring** | Weighted algorithm (see below) |

If any override matches, its configured option is selected immediately without scoring.

### 8.3 Default Scoring

When no override applies, each option receives a weight score based on its rewards:

| Reward Type | Weight | Notes |
|-------------|--------|-------|
| "Can start dating" | +1000 | Extremely high priority — unlocks dating events |
| "Event chain ended" | -300 | Penalty — ending an event chain loses future rewards |
| "(Random)" | -10 | Small penalty for uncertain outcomes |
| "Randomly" | +50 | Mild bonus for partially random outcomes. A "Randomly either" option then counts what it is likely to give, since only one outcome happens: each outcome at the chance the event states ("or (~70%)"), the rest shared evenly by outcomes that state none, or a plain average when no chance is stated |
| Energy gain | value × multiplier | Multiplier scales with current energy[^2] (4x at <30%, 3x at <50%, 2x at <70%, 1x at <90%, 0x at ≥90%). If "Prioritize Energy" is enabled, the multiplier is 100x below 50% energy |
| Mood gain | 0-150 | Higher weight when mood is lower (Awful 150, Bad 120, Normal 100, Good 80, Great 0). Mood loss: -150 |
| Bond gain | +20 | Bond loss: -20 |
| Skill hint | +25 | Learning a new skill |
| Positive status | +25 | Gaining a beneficial condition |
| Negative status | -25 | Gaining a harmful condition |
| Stat gain (priority stat) | value + 10–50 bonus | Bonus based on stat priority rank (1st: +50, 2nd: +40, 3rd: +30, 4th: +20, 5th: +10) |
| Stat gain (other) | raw value | No priority bonus |
| All stats | value × 5 | Every stat gains the amount |
| Skill points | raw value | Direct skill point gains |

[^2]: The energy multiplier is intentionally aggressive — at low energy, even small energy gains receive high scores because training at low energy carries significant failure risk.

The option with the **highest total weight** is selected.

> [!TIP]
> You can override the bot's event choices for specific characters, support cards, or scenario events in the **Training Event Settings** page. Overrides take priority over the scoring algorithm, letting you force a specific option for events you know are better than what the bot would calculate.

---

## 9. Scenario: URA Finale

URA Finale is the **simplest scenario**. It uses the base `Campaign` logic almost unchanged, with three overrides:

- **`openFansDialog()`:** Uses a different button location (`ButtonHomeFansInfo` in the top half of the screen) to open the fans information panel.
- **`capturesFinaleWins`:** Set to `true`, so finale race results are recorded for the career outcome.
- **`checkCampaignSpecificConditions()`:** Dispatches the **URA Duel** handler, the one scenario screen URA Finale adds on top of the shared loop. It OCRs the header band for "Contest of", picks the trainee's highest stat to duel with, pages the option carousel until that stat is showing (capped at six taps, since the duel offers five stats plus energy), and confirms. It then re-reads the header: if the duel screen is still up, the confirm tap missed, and it hands back to unknown-screen recovery rather than reporting success and blinding the stall watchdog.

Everything else, decision logic, training, racing, events, and finale handling, uses the standard base implementation described in sections 3–8.

> [!TIP]
> If you're new to the bot, URA Finale is the best scenario to start with since its behavior is almost entirely described by the shared systems in sections 3-8 (only the URA Duel screen is scenario-specific).

**Finale behavior (turns 73–75):**
- All 3 finale races (Qualifier, Semi-Final, Finals) are **mandatory**.
- **Injury checks are skipped** during the finale since the races must be run regardless.
- **Consecutive race warnings** are automatically confirmed.
- If `trainWitDuringFinale` is enabled, the bot trains Wit instead of resting between finale races.
- If `enableStopBeforeFinals` is enabled, the bot stops at turn 72 so the user can manually handle skill purchases or other preparations.
- If the `preFinals` skill plan is enabled, the bot automatically purchases skills on turn 72 before entering the finale, or on the first finale turn when turn 72 is a goal race.

Grandmasters has a different finale ([section 13](#13-scenario-grandmasters)). There, injury checks are skipped only on turn 78, and `trainWitDuringFinale` covers turns 73-77. Stop Before Finals and the `preFinals` skill plan still act on turn 72, with the SWBC, five training turns and the final race ahead.

---

## 10. Scenario: Unity Cup

Unity Cup adds a unique opponent selection and race system on top of the base campaign.

### 10.1 Tutorial Handling

The first time a Training Event screen appears, the bot checks for the Unity Cup tutorial header (`IconUnityCupTutorialHeader`). If detected, it selects the second option to close it and sets a flag to skip this check on subsequent turns.

### 10.2 Opponent Selection

When a Unity Cup race is triggered, the bot enters an opponent selection screen with 3 opponents to choose from:

```mermaid
stateDiagram-v2
    [*] --> TapOpponent1
    TapOpponent1 --> AnalyzePredictions1: Confirmation dialog opens
    AnalyzePredictions1 --> RaceConfirmed: score ≥ 6 ✓
    AnalyzePredictions1 --> TapOpponent2: score < 6 ✗

    TapOpponent2 --> AnalyzePredictions2: Confirmation dialog opens
    AnalyzePredictions2 --> RaceConfirmed: score ≥ 6 ✓
    AnalyzePredictions2 --> TapOpponent3: score < 6 ✗

    TapOpponent3 --> AnalyzePredictions3: Confirmation dialog opens
    AnalyzePredictions3 --> RaceConfirmed: score ≥ 6 ✓
    AnalyzePredictions3 --> BestSoFar: score < 6 ✗

    BestSoFar --> RaceConfirmed: Race the highest-scoring opponent
    RaceConfirmed --> [*]
```

**How it works:**

1. The bot detects 3 opponent positions via `LabelUnityCupOpponentSelectionLaurel`.
2. Starting with Opponent 1, it taps the opponent and then the "Select Opponent" button.
3. A confirmation dialog opens showing race predictions. The bot counts both **double circles** (`IconDoubleCircle`) and **single circles** (`IconSingleCircle`) in the middle region of the screen, then scores the matchup as `doubles * 2 + singles`. This is a weighted score, not a raw circle count: two doubles plus two singles scores 6, the same as three doubles.
4. If the score reaches **6 or higher** → the matchup is favorable. The bot confirms the selection.
5. If it falls short → the bot closes the dialog and tries the next opponent, remembering the best score seen so far.
6. **Fallback:** If no opponent clears the bar, the bot races the **highest-scoring** opponent of the three.

> [!NOTE]
> Because the counts come from template matches, an implausible read (more than five circles across five slots) clamps the single-circle count and logs a warning, so a false-matching template cannot inflate a matchup into a confident win.

### 10.3 Race Execution

After selecting an opponent:

- The bot checks if the "See All Race Results" button is **locked** (via `checkDisabled()`).
  - **Locked:** The bot clicks "Watch Main Race" and runs the race manually with retries.
  - **Unlocked:** The bot clicks the skip button to instantly see results.
- The race sequence ends when `IconUnityCupRaceEndLogo` is detected, at which point the bot clicks "Next" to return to the main screen.
- **Finals race** (`ButtonUnityCupRaceFinal`): When racing Team Zenith in the finals, the bot sets `bIsFinals = true` which auto-confirms the opponent dialog without prediction analysis.

### 10.4 Training Scoring

Unity Cup uses a modified training scoring mode during Junior and Classic years that factors in the **Spirit Gauge** mechanic:

- **Spirit Burst Bonus:** +800 base + 400 per gauge ready to burst (so one ready gauge is worth 1200)
- **Facility Preference:** +200 for Speed/Wit facilities; conditional for Stamina/Power/Guts
- **Gauge Fill Bonus:** +300 base + 100 per fillable gauge, with +200 bonus in the early game
- **Relationship:** 1.5x scaled relationship score

From Senior Year onward, Unity Cup switches to the standard stat efficiency scoring described in [Section 6.2](#62-scoring-algorithm).

---

## 11. Scenario: Trackblazer

Trackblazer is the **most complex scenario**, adding a shop system, item management, consecutive race tracking, irregular training evaluation, and custom race selection.

### 11.1 Overview and Flow Differences

Trackblazer overrides the decision engine to add several scenario-specific checks before falling through to the base logic:

```mermaid
flowchart TD
    Start["Trackblazer\ndecideNextAction()"] --> Summer{"Is it\nSummer?"}
    Summer -->|Yes| TRAIN["→ TRAIN\n(Summer training)"]
    Summer -->|No| Finale{"Finale turns\n73-75?"}
    Finale -->|Yes| TRAIN2["→ TRAIN\n(Finale training)"]
    Finale -->|No| Recreation{"Pinned recreation\nouting today?"}
    Recreation -->|Yes| DATE["→ DATE"]
    Recreation -->|No| BondWindow{"Post-debut bond window?\n(Junior July, turns 13-14)"}
    BondWindow -->|Yes| TRAIN4["→ TRAIN\n(build support bonds)"]
    BondWindow -->|No| EnergyGuard{"Energy ≤ 10% AND\n3+ consecutive races\nAND no Charm?"}
    EnergyGuard -->|Yes| TryItem["Try a conserved\nenergy item"]
    TryItem -->|Recovered| Irregular
    TryItem -->|None left| REST["→ REST\n(avoid -30 stat penalty)"]
    EnergyGuard -->|No| Irregular{"Irregular Training\nenabled + not checked?"}
    Irregular -->|Yes| EvalTraining["Open training screen\nAnalyze all 5 trainings"]
    EvalTraining --> ValidFound{"High-value training\nfound?"}
    ValidFound -->|Yes| TRAIN3["→ TRAIN\n(irregular training)"]
    ValidFound -->|No| BackOut["Close training screen\nMark as checked"]
    BackOut --> BaseDecision["super.decideNextAction()\n(base priority waterfall)"]
    Irregular -->|No| BaseDecision
```

> [!IMPORTANT]
> **Key difference from base Campaign:** During Finale, Trackblazer **trains** instead of racing. The 3 finale races are still mandatory, but between them the bot prioritizes training over rest (unlike URA Finale which follows the standard logic).

**Race fallback behavior:** If a non-mandatory race attempt fails (e.g. the consecutive race limit is reached after selecting a race), Trackblazer backs out of the race dialogs and falls back to training for the turn instead of erroring out. Mandatory races are not affected — those always proceed normally.

**Race-commitment override:** A scheduled, mandatory, or goal-ribbon race this turn (checked by `isRaceCommitmentTurn()`, from the turn-start cached flags or a live ribbon read) outranks both the summer-training hijack and the low-energy rest guard shown above. On such a turn the summer branch defers to the base race flow instead of camp-training, and the low-energy guard returns RACE instead of REST: a skipped agenda race costs more than one camp training or the -30 low-energy penalty those branches exist to protect. (The flowchart does not draw these two override edges.)

**Post-debut bond window:** Rival Races unlock in Junior Early August, so the two turns right after the June debut (turns 13–14) have only OP-grade races available. Trackblazer trains through them instead, pushing support bonds toward orange before the graded calendar starts. Turn 15 is excluded, and a scheduled in-game agenda race still wins.

### 11.2 Shop System

The Trackblazer shop allows purchasing items with coins earned from races. The bot visits the shop periodically and buys items according to a priority list.

#### Shop Visit Triggers

- **After qualifying races:** When a race of the configured grade (default: G1, G2, G3) is completed and the shop check frequency counter is reached.
- **Shop check frequency:** Configurable (default 1, so every qualifying race). Raising it to N makes the bot visit the shop only every N turns after the first qualifying race. Every bundled Trackblazer preset also sets this to 1.
- **First-time check:** The bot performs an initial shop check the first time it has the opportunity.

#### Buying Priority List

Items are purchased in strict priority order. The bot buys the highest-priority affordable item first, then moves down the list:

| Tier | Items | Purpose |
|------|-------|---------|
| **1. Critical** | Good-Luck Charm, Master Cleat Hammer, Artisan Cleat Hammer, Glow Sticks, Royal Kale Juice, Grilled Carrots, Rich Hand Cream, Miracle Cure | Core race/training items + emergency heals |
| **2. Stats** | Speed/Stamina/Power/Guts/Wit Scrolls (+15), then Manuals (+7) | Direct stat boosts |
| **3. Energy + Mood** | Vita 65, Vita 40, Vita 20, Berry Sweet Cupcake, Plain Cupcake | Energy restoration + mood recovery |
| **4. Training Effects** | Empowering/Motivating Megaphone, Ankle Weights (top 3 stats), Coaching Megaphone, Reset Whistle | Training bonuses |
| **5. Bad Condition Heals** | Fluffy Pillow, Pocket Planner, Smart Scale, Aroma Diffuser, Practice Drills DVD | Heal negative statuses |
| **6. Training Facilities** | Training Applications (top 3 stats) | Facility level boosts |
| **7. Other Energy** | Energy Drink MAX | Additional energy item (excluded from buying by default) |
| **8. Good Conditions** | Pretty Mirror, Reporter's Binoculars, Master Practice Guide, Scholar's Hat | Positive status effects |

In Classic and Senior June (the month before summer camp) the list promotes the Empowering and Motivating Megaphones, the top-3 Ankle Weights, Reset Whistle, Royal Kale Juice and Plain Cupcake to right after Glow Sticks, ahead of the Scrolls.

**Inventory limits:** Most items are capped at 5 copies. Condition-related items (good/bad) are typically capped at 1 (except Rich Hand Cream and Miracle Cure at 5).

> [!WARNING]
> **OCR coin reading:** The bot reads the shop coin count via OCR. If OCR reads 0 coins (likely an OCR error), the bot enters a "force purchase" mode where it attempts purchases anyway. This prevents a misread from blocking all shop activity for the rest of the run.

### 11.3 Item Usage System

**Items are only available from turn 13 onward** (after Pre-Debut). The item dialog is not accessible before that point. All item usage described below is gated on `date.day >= 13`.

The bot opens the Training Items dialog when **any** of these conditions are met:

| Trigger Condition | Why |
|-------------------|-----|
| First inventory sync not yet performed | Need to scan the full item list to populate the internal inventory cache |
| Energy ≤ threshold (default 40%) and energy items exist | Low energy hurts training and race performance |
| Mood ≤ Normal and energy < 70% and cupcakes exist | Low mood penalizes training gains |
| Bad condition active and heal items exist | Bad conditions block certain actions |
| Stat items (Scrolls/Manuals/Notepads) exist | Direct stat gains — always used when available |
| Megaphone exists, none currently active, and a training is selected | Training bonus multiplier |
| Ankle Weights exist for the selected training stat | Training stat bonus |
| Good-Luck Charm exists, not used today, failure chance ≥ 20%, and a training is selected | Prevent training failure |

If **none** of these conditions are met and the inventory has already been synced, the bot skips opening the dialog entirely to save time.

Once the dialog is open, the bot scrolls through the full item list, performing **inventory sync** and **inline item usage** in a single pass. Each item encountered is evaluated against the rules below. If the cached inventory already accounts for every item of interest, the scan exits early.

> [!TIP]
> The single-pass design means the bot opens the Training Items dialog **at most once per turn** (plus once for race items if racing). After the first full scan, subsequent turns use the cached inventory to skip items that aren't needed, enabling early exit from the scroll loop.

#### Item Reference

Quick-use items are consumed the moment the bot sees them with their row enabled, including right after they are bought in the shop, before the buy dialog even closes; the game can disable a row (for example a stat item already at cap), in which case it is skipped instead. Held items are only used when their trigger condition holds, checked each time the Training Items dialog opens (or, for race items, on the Race Prep screen). Energy items and the Good-Luck Charm interact: see [Charm / Energy interaction](#good-luck-charm--energy-item-interaction) below.

| Item | Cost | Quick-use / Held | Cap | Trigger (when used) | Notes |
|------|------|-------------------|-----|----------------------|-------|
| Speed/Stamina/Power/Guts/Wit Notepad | 10 each | Quick-use | 5 each | On sight, if the stat isn't already at cap | Stat +3 each. Not in the default buy priority list; still used if owned |
| Speed/Stamina/Power/Guts/Wit Manual | 15 each | Quick-use | 5 each | Same as Notepad | Bought after Scrolls |
| Speed/Stamina/Power/Guts/Wit Scroll | 30 each | Quick-use | 5 each | Same as Notepad | Bought before Manuals: the top stat-item buy priority |
| Vita 20 | 35 | Held | 5 | Energy at or below the energy threshold (default 40%), no Charm in play this turn, and the greedy energy algorithm picks it | Skipped in favor of Royal Kale Juice at 20% energy or below when Kale Juice is available |
| Vita 40 | 55 | Held | 5 | Same as Vita 20 | |
| Vita 65 | 75 | Held | 5 | Same as Vita 20 | |
| Royal Kale Juice | 70 | Held | 5 | No Charm in play, the greedy algorithm picks it, and at least one mood-safety condition holds: energy at or below 20%, a Cupcake held, or mood already Awful | Sets energy to 100% and drops mood one level; a Vita item is used instead when it covers the gap without the mood cost |
| Energy Drink MAX | 30 | Held | 5 | Excluded from buying by default and by every bundled preset | If un-excluded: joins the greedy energy pool at gain 5, first in the conservation order |
| Energy Drink MAX EX | 50 | Held | 5 | Never; removed from every buy list | No usage path exists in code at all, so a copy obtained any other way sits unused |
| Plain Cupcake | 30 | Held | 5 | Mood ≤ Normal and energy < 70%, or as the same-pass offset right after Royal Kale Juice drops mood; the last cupcake is reserved for that offset otherwise | Mood +1. Held, not a blind quick-use item: bought and kept in inventory until this trigger fires. Preferred over Berry Sweet for the Kale offset because +1 exactly cancels Kale's -1 mood |
| Berry Sweet Cupcake | 55 | Held | 5 | Same as Plain Cupcake, used for ordinary mood recovery or when Plain is unavailable/reserved | Mood +2. Same held-item policy as Plain Cupcake |
| Yummy Cat Food | 10 | Quick-use | 5 | On sight, if owned | Not in the default buy priority list |
| Grilled Carrots | 40 | Quick-use | 5 | On sight | Tier 1 buy priority |
| Pretty Mirror / Reporter's Binoculars / Master Practice Guide | 150 each | Quick-use | 1 each | On sight, if the status isn't already active | Tier 8 (lowest) buy priority |
| Scholar's Hat | 280 | Quick-use | 1 | Same as above | Tier 8; most expensive shop item |
| Fluffy Pillow / Pocket Planner / Smart Scale / Aroma Diffuser / Practice Drills DVD | 15 each | Quick-use | 1 each | The item's specific negative status is currently active | Each heals one status only (Night Owl, Slacker, Slow Metabolism, Migraine, Practice Poor respectively); Tier 5 buy priority |
| Rich Hand Cream | 15 | Quick-use | 5 | Skin Outbreak is currently active | Tier 1; stockpiled up to 5 regardless of current status because Skin Outbreak blocks race entry |
| Miracle Cure | 40 | Quick-use | 5 | Any negative status is currently active | Tier 1; stockpiled up to 5 as general-purpose insurance |
| Speed/Stamina/Power/Guts/Wit Training Application | 150 each | Quick-use | 5 each | On sight, if the facility isn't already at max level | Only bought for the top 3 prioritized stats |
| Empowering Megaphone | 70 | Held | 5 | No megaphone active, a training selected, and it is the best tier that clears both the conservation gate and its own gain threshold | Training bonus +60% for 2 turns. Fires first whenever eligible; nothing outranks it |
| Motivating Megaphone | 55 | Held | 5 | Same as Empowering | Training bonus +40% for 3 turns. Held back if Empowering is also eligible |
| Coaching Megaphone | 40 | Held | 5 | Same as Empowering | Training bonus +20% for 4 turns. Excluded from buying by default; held back if Empowering or Motivating is also eligible |
| Speed/Stamina/Power/Guts Ankle Weights | 50 each | Held | 5 each | That stat's training is selected | Only bought for the top 3 prioritized stats; the +20% energy cost is not factored into the energy threshold check |
| Wit Ankle Weights | 50 | Held | 5 | Never; absent from both the buy list and the usage lookup | Dead-inventory trap: never bought, never used even if obtained another way |
| Good-Luck Charm | 40 | Held | 5 | A training selected, its failure chance at or above 20%, no Charm used yet today, and the conservation gate doesn't fire | Tier 1, top buy priority; skips all energy items for the turn once queued |
| Reset Whistle | 20 | Held | 5 | Turn 13 or later, not used yet today, no suitable training found, energy recovery isn't needed instead, and this isn't an irregular-training evaluation | Blocked below Normal mood once enough non-blacklisted trainings already show low main-stat gain (reshuffling can't recover from the mood penalty); otherwise re-runs the training analysis after use and forces the best remaining training if still nothing qualifies (default on) |
| Master Cleat Hammer | 40 | Held | 5 | G1 race, on the Race Prep screen (see 11.4) | Race bonus +35%. Tier 1; Finale conservation ladder in 11.4 |
| Artisan Cleat Hammer | 25 | Held | 5 | G2/G3 race, or G1 with no Master Hammer available, on the Race Prep screen | Race bonus +20%. Tier 1; Finale conservation ladder in 11.4 |
| Glow Sticks | 15 | Held | 5 | G1 race awarding 20,000 fans or more, on the Race Prep screen (fan requirement waived during Finale) | Fan gain +50%. Tier 1; Finale conservation ladder in 11.4 |

#### Special Interactions and Exceptions

<h4 id="good-luck-charm--energy-item-interaction">Good-Luck Charm / Energy Item Interaction</h4>

> **Caution:** When a Good-Luck Charm is being used (or will be used) this turn, all energy items (Vita 20/40/65 and Royal Kale Juice) are skipped.

The Charm sets training failure to 0%, making energy irrelevant to training success. Energy is deducted *after* training completes, so restoring it beforehand gives no benefit; using energy items would waste them. The bot treats a Charm as "being used" if one has already been queued this turn, or if one is available and the current training's failure chance is at or above 20% (meaning it *will* be queued when the scan reaches it).

**The greedy energy algorithm.** When multiple energy items are available, the bot reserves one unit of the lowest-tier item still owned (Energy Drink MAX first, then Vita 20, 40, 65) for emergency race recovery, sorts the rest by gain descending, and greedily takes items while simulated energy stays within a 110% soft cap. The 10-point overshoot is deliberate: it prefers Vita 65 + Vita 40 (105) over Vita 65 + Vita 20 (85) rather than leaving 15% on the table. Example: at 35% energy owning one each of Vita 65/40/20, the Vita 20 is reserved, so the pool is {65, 40}; 35 + 65 = 100 picks Vita 65, and 100 + 40 = 140 skips Vita 40.

**Megaphone tier selection.** The bot fires the best eligible tier, trying Empowering, then Motivating, then Coaching, and picking the first tier that is both owned and clears its own per-tier gain threshold (0 by default, configurable per tier). A lower tier fires only when every higher one is unowned or blocked by its threshold.

> [!IMPORTANT]
> **Conservation gate.** Megaphones and the Good-Luck Charm are both skipped when mood is **below Normal** *and* the selected training's main stat gain is **below the low-gain floor** (default 15, configurable). Both conditions must hold: a bad mood already suppresses gains, so a weak training under a bad mood is the worst turn to burn a limited item on.

**Reset Whistle.** After use: the bot confirms and closes the item dialog, the game reshuffles support cards across the 5 training facilities, and the bot re-runs the full training analysis. If `whistleForcesTraining` is enabled (default: true) and the re-analysis still finds nothing suitable, the bot forces the best available training even if it doesn't meet normal thresholds. A second item-usage pass then runs in case the new recommendation changes which items apply, such as different Ankle Weights.

### 11.4 Race Item Usage

The three race items, priced and gated in the item reference above, do not flow through the training item pass. They have their own usage flow that triggers on the **Race Prep screen** before a race begins, including mandatory Finale races (turns 73-75) and scheduled races via the `onScheduledRacePrepScreen()` hook.

**Finale conservation ladder** (Twinkle Star Climax, turns 73-75):

| Item | Turn 73 | Turn 74 | Turn 75 | Before turn 73 |
|------|---------|---------|---------|-----------------|
| Master Cleat Hammer | needs 3+ copies | needs 2+ | needs 1+ | needs more than 3 (hoard 3 for the climax) |
| Artisan Cleat Hammer | needs 2+ copies | any copy | any copy | any copy |
| Glow Sticks | needs 2+ copies | needs 2+ | any copy | any copy |

The Master Cleat Hammer ladder chains one hammer to each of the three climax races; pre-climax turns need more than 3 in reserve because the climax races have the highest stat return per hammer in the run. Artisan holds one back on turn 73 for the Semi-Final and Final. Glow Sticks holds one back through turns 73 and 74 for the Final; during all three Finale turns the standard 20,000-fan requirement for Glow Sticks is waived, so any G1 qualifies.

**When none of the three are used:** the race is OP or Pre-OP grade, a race item (`bUsedHammerToday`) was already used this turn, the turn is before 13, or no matching item is in inventory.

### 11.5 Consecutive Race System

Trackblazer tracks how many races the trainee has performed consecutively:

- **Counter:** Incremented after each race. Reset to 0 when the bot rests or recovers mood.
- **Warning at 3+:** After 3 consecutive races, the game shows a warning about potential stat penalties.
- **Energy guard at 3+:** At 0-1% energy with 3 or more consecutive races, the race is blocked only when Ignore Low Energy Racing Block (`racing.ignoreLowEnergyRacingBlock`) is off. It is on by default, so the race goes ahead. The earlier rest guard in `decideNextAction()` (energy at or below 10%) still applies.
- **Grade filtering at 3+:** When the counter is ≥ 3, the bot only accepts **G1, G2, or G3** races. Lower-grade races (OP, Pre-OP) are skipped to avoid wasting the consecutive race penalty on low-value races.
- **Hard limit (default 2):** The bot stops racing entirely when the consecutive count reaches the configured limit (plus 1), except when only one turn remains before the next goal race or it is Late December. With a limit of 2, the bot permits counts 0/1/2 (three races) and aborts at limit+1.
- **OCR tracking:** The bot reads the consecutive race count from the warning dialog via OCR to stay synchronized with the game.

> [!IMPORTANT]
> The counter resets to 0 when the bot **rests** or **recovers mood**, not after training. If the bot trains between races, the consecutive count continues to climb.

### 11.6 Irregular Training

Irregular Training is an optional feature that evaluates whether a high-value training opportunity is worth skipping a race for:

1. **When checked:** On non-mandatory, non-scheduled race days during Classic and Senior years. When energy is ≤ 10% with 3+ consecutive races and no Good-Luck Charm available, the bot first tries a conserved energy item for emergency recovery: if that lifts energy above 10%, it falls through to the normal flow and irregular training is still evaluated. Only when no conserved item is left, or recovery fails, does it rest to avoid the -30 stat penalty (see [11.1 flowchart](#111-overview-and-flow-differences)).
2. **Process:**
   - The bot opens the training screen and runs a full analysis of all 5 training options.
   - If a Good-Luck Charm is available, failure chance is ignored during evaluation.
   - The analysis uses an `isIrregularEvaluation = true` flag which applies a higher minimum stat gain threshold (configurable, default 30).
3. **If a valid training is found:** The bot closes the training screen, sets `bIsIrregularTraining = true`, and returns `TRAIN` — effectively "hijacking" a race turn for training.
4. **If no valid training is found:** The bot closes the training screen and falls through to the normal decision logic (which will likely result in racing).
5. **Once per turn:** The check is performed at most once per turn to prevent infinite loops.

> [!TIP]
> Irregular Training pairs well with the **Good-Luck Charm** — with a Charm in inventory, the bot can consider high-failure trainings during irregular evaluation that it would normally skip, unlocking more opportunities to "hijack" race turns.

### 11.7 Race Selection

Trackblazer uses a specialized race selection algorithm (`findSuitableTrackblazerRace()`) that scans the entire race list:

1. **Scan the full list:** Uses `ScrollList` to paginate through all available races across multiple pages.
2. **Identify candidates:** For each race, the bot reads the **prediction-icon tier** (`PredictionTier`: NONE / SINGLE / DOUBLE) via `findPredictionAnchors`/`mergePredictionAnchors`. Double-star rows (`IconRaceListPredictionDoubleStar`) are the primary candidates; single-star rows (`IconRaceListPredictionSingleStar`) are also detected but admitted only as last-resort candidates ranked below all double-star ones, gated by: (1) the fan-emergency policy (an unmet fan goal due within 6 turns sets `bFanEmergencyActive`, which forces racing and admits singles), (2) force-racing, (3) a Result-Pts / insufficient-goal shortfall (admits good-aptitude singles only), or (4) a tiered-maiden fallback in `selectMaidenRace` (a single-star maiden is entered only when the goal deadline is near and energy/slack permit). Outside those gates, single-star rows are detected for scoring and logging only and take a 0.5x penalty; the double-star-only entry gate stands. Rows with no prediction icon are not entered.
3. **For each double-star race:**
   - Extract the race name via OCR
   - Look up the race in the database by turn number
   - Check for **Rival status** via template matching (`LabelRivalRacer`)
   - Filter by grade based on the current consecutive race count (see [11.5](#115-consecutive-race-system))
4. **Selection priority:**
   - **Rival races first** (these offer bonus rewards)
   - Then by **prediction stars** (double before single)
   - Then by **grade:** G1 > G2 > G3 > OP > Pre-OP
   - Then by the larger **fan reward**
5. **Second pass:** After selecting the winner, the bot scrolls back through the list to find the winner's current screen position and taps it.
6. **Fallback:** If `ScrollList` creation fails, the bot falls back to single-page detection.

### 11.8 Scenario-specific tuning

Three deliberate deviations from the generic engine, all specific to this scenario:

- **Bonding priority in training.** Training rooms showing the scenario's support character carry an
  extra relationship-score weight, layered on top of the generic trainer-support bonus. This acts as
  a proxy for the scenario's point gain, because the relevant UI screen has no template asset yet.
  Implemented in `Training.kt`.
- **Excluded shop items.** `trackblazerExcludedItems` drops four items from buying by default, and
  every bundled preset keeps them excluded (most presets also exclude the Scrolls and Manuals of stats
  the build does not need): both Energy Drinks, Yummy Cat Food, and the Coaching Megaphone. This is an
  outright purchase block, not a reservation: an excluded item is never owned, so it is not being
  saved for the climax. The drinks go because they are the worst energy-per-coin in the shop (and the
  EX variant has no usage path at all); the Coaching Megaphone goes because its +20% training bonus
  over 4 turns is the weakest megaphone tier and burns a shop slot that a stat scroll converts
  directly into gains.
- **Shop check after every qualifying race** (`trackblazerShopCheckFrequency: 1`), unlike other
  scenarios which visit the shop rarely or not at all.

---

## 12. Scenario: Grand Concert

Grand Concert ("Brighter Together Our Grand Concert", community name "Grand Live") was added to
Global on 2026-07-22 22:00 UTC. This fork drives it end to end: the shared campaign loop handles
everything it handles in the other scenarios, and the scenario's own two systems (the Lesson shop
and the five concerts) are automated on top of that. The launch navigator pages the Scenario Select
carousel to Grand Concert's logo the same way it does for URA Finale, Unity Cup, and Trackblazer,
and the shared pre-career sequence (Legacy, Support Deck, the mandatory Quick Mode prompt) is
implemented for it identically to other scenarios (see the Quick Mode note below for its live-proof
status). From the first turn to the spark screen, a career runs unattended on a screen 1080 pixels
wide and at least 1920 tall.

**Canonical key and aliases.** The persistence key is `Grand Concert`. Six spellings normalize
onto it (`Grand Concert`, `Grand Live`, `Our Grand Concert`, and the three punctuation variants
of the rendered title), folded on letters and digits only, so casing and punctuation cannot
split one scenario into two. Normalization is applied on the Kotlin side at
`Game.scenario` (before dispatch, and therefore before the launch-identity comparison and every
log line) and on the React side in `src/lib/scenarioKey.ts`, which the launch-config hash and
the Home picker share. The two alias lists are mirrors and are pinned by tests on both sides.
The mirroring matters: a career persisted under one spelling and dispatched under another is
exactly the drift the Start persistence barrier exists to catch, and it would catch it as a
*mismatch abort* rather than doing the right thing.

**Caps.** Speed 1600, Guts 1500, Stamina/Power/Wit 1300, read straight off the Global screen
denominators rather than from a guide. These are the base: blue inheritance sparks raise them
per career (1641 Speed was observed on a linked run), so `getScenarioStatCap` returns the floor
and the stat reader's `maxOf(scenarioCap, manualCap)` rejection guard must never be tightened
onto it.

**Launch and queueing.** Grand Concert launches and queues like every other scenario: `handleScenarioSelect`
maps it onto its own logo template alongside URA Finale, Unity Cup, and Trackblazer, and `StartModule`
honors the user's stored run-queue, trainee-rotation, and TP-restore settings for it exactly as it
does elsewhere. One scenario-specific gate remains: Grand Concert needs a screen 1080 pixels wide and
at least 1920 tall. On any other size the launch is refused (`GRAND_CONCERT_SCREEN_UNSUPPORTED`) and
a running career stops, with the career kept in the game.

**What is automated.** Everything shared (date and turn reading, training scoring, the racing plan,
training events, skills, career end) plus both scenario systems:

- **The Lesson shop.** `onBeforeMainScreenUpdate` opens Lessons whenever the button is unlocked,
  reads the three-card offer, scores it, and runs a guarded spend loop. See the spend loop below.
- **The concerts.** All five (four Promo Concerts plus the Grand) run through `runConcertEscort`,
  a state machine over the pending screen, the start confirmation, playback, both result screens,
  the bonuses notice, the activated-bonuses panel, and the finale's on-stage interstitial.
- **The career-end drain.** Before the skill purchase, `openCareerEndSkillScreen`'s Grand Concert
  override spends leftover performance points through the Complete Career screen's own Lessons
  button, then opens the skill screen from that layout (the shared Learn-button template does not
  exist there and missed six times before this override was added). The list reader understands
  the career-end grey-out: the game dims a whole unaffordable card, header included, and a dim
  top card once made the reader report "the list did not open" while a Learnable card sat in
  slot 2 (2026-07-26, fixture `technique_list_career_end_dimmed`). Any of the three card headers
  now proves the list, dim tiers included, and a drain that never saw the list at all keeps its
  once-per-career flag unset so the bounded career-end entry retry gets a real second attempt.

The **manual handoff** (`GrandConcertHandoff`) survives as the safety net rather than the normal
path. A career now runs start to finish without it: on 2026-07-25 a Taiki Shuttle career reached
turn 75 (A+, estimated score 14176) and the career-end sequence drained four lessons with the
leftover points, spent 492 SP down to 26 on the `careerComplete` knapsack plan, took the finalize
gate's FINISH verdict, chose and confirmed the spark set, and walked the post-run screens back to
Home with zero input. None of the navigator's post-run states are scenario-gated, which is why that
tail comes for free. The handoff is a typed stop that is deliberately *not* an error: the game is
alive, so the
unknown-screen ladder's relaunch rung must not fire, no generic Confirm/Next/OK may be clicked, the
career is left exactly where it is, and Start reattaches to it afterwards with no additional TP.
Any escort state the machine does not recognise, any budget exhaustion, and any verification
mismatch route here instead of guessing.

**Theme and OCR.** The career screen paints its stat-table *label* row pink. The stat *value*
cells stay white with dark digits, which is why the shared grayscale stat OCR needed no change.
That is asserted by a fixture test (`grandConcertStatValueCellsAreLight`) rather than assumed,
so a future patch that does tint the cells fails a test instead of a career. The stat block itself
is located by a template match on the Skill Pts header, which no offline fixture can exercise;
live careers have since confirmed the anchor matches.

The scenario also restyles buttons the rest of the game shares, and the stock templates land just
under the match threshold rather than failing loudly. The five facility buttons scored 0.62 to 0.75
(the bot rested every turn until dedicated templates were cut), and the career screen's **Races**
button scores 0.707, which silently made every voluntary race impossible: maiden races, extra races,
and the fan-shortfall safety net all go through a click on it, while mandatory races enter via the
race-day ribbon and were therefore unaffected. That combination cost a career in the Classic year,
618 fans short of a fan-gated goal, while the safety net retried a race it could never enter.
`ButtonRacesGrandConcert` and the five `ButtonTraining*GrandConcert` templates are selected per
scenario in `Racing.racesButton` and `Training.trainingButtonsForScenario`.

**Quick Mode.** Career start now raises a mandatory "Quick Mode Settings" dialog with four
options. It is a general game feature rather than a Grand Concert one, but this is where the bot
first meets it. The dialog is recognised structurally (green title band, black backdrop, four
radio rows, wide green Confirm) and its current selection is read back from the radio colour,
which is what makes a verify-after-tap possible. The choice comes from a setting
(`scenarioOverrides.grandConcertQuickMode`, default `dont_use`) rather than a built-in default,
because the options change how much of the game the player sees. `QuickModePlanner` maps the setting
to an action and `handleQuickModePrompt` executes it: tap the configured row, verify the radio
actually moved before confirming, then confirm. A setting the planner cannot honor hands off before
the career starts, which costs nothing because no TP has been spent yet. The handler is implemented
for Grand Concert like every other scenario, but it remains live-unproven there: every Grand Concert
evidence career collected so far resumed an already-in-progress career rather than launching fresh
through Start Career, so none of them exercised this prompt.

**Decision engine.** `GrandConcertPolicy` scores an offer and picks what to buy. A song is valued on
its immediate mastery bonus, its concert bonus multiplied by the turns that remain *after* the bonus
activates (a bonus queued near the Grand is worth almost nothing), a per-type scarcity weight
(Vocal 1.30 on a Speed and Wit build, tuned for a deck running Light Hello), and a per-cycle deadline term that escalates as a concert
approaches. Two concert-protection rules run ahead of the plain greedy pick, both added after the
2026-07-26 songs-per-cycle measurement showed roughly two of five concerts missing the three-song
Great Success condition (one career entered its Grand finale with zero new songs).
`chooseSongFirst` buys any affordable, unscheduled song while the cycle is under the three-song
floor, score notwithstanding: under the floor, count beats quality. Above the floor it chases the
cycle's milestone target (`songTargetForCycle`, the 3-4-4-3-3 cadence toward 17 purchased songs
and the 16/18-song milestones), but the extra song is conditional: it must provably leave
`TECH_RESERVE_TOTAL` in the pool, so the songbook chase can never starve the next cycle's floor.
`spendVisit` also holds all purchases on the final turn before a concert once the floor is met:
a revealed song left unbought survives the concert and counts as the new cycle's first lesson
credit (song-saving), while any purchase would refresh the trio away, and un-revealed technique
progress resets at the concert regardless. And `chooseSpend`'s technique
reserve refuses a technique that would drop the total point balance below `TECH_RESERVE_TOTAL`
(70, sized from master.mdb's own song-cost table: square_type 4 songs run 42-68 total, median 44)
while any future concert remains, because the measured failure was techniques draining the pool a
cycle BEFORE the starved one. When the remembered song target's cost vector and the live balances
are both readable, the reserve upgrades to TYPE-AWARE: a technique may not spend a type below
what the next song still needs from it, while types the song does not cost stay freely spendable.
The total-only rule provably fails, and a live cycle showed how: 101 points held (above the 70
floor) with 69 of them Vocal, and both the next song and every gate technique were unaffordable
in the types that mattered (2026-07-27, two consecutive two-song cycles). Otherwise `chooseSpend` takes the best affordable card at or above
`SPEND_MIN_SCORE`; `chooseGateAdvance` is the fallback for a trio of junk techniques, buying the
cheapest one purely to force a restock so the song gate keeps moving, under a cost cap that widens
when the cycle's three-song floor is unmet and the concert is close (gate advances are exempt from
the reserve: they serve the songs it protects). At career end the model changes: costs go flat
(scarcity is meaningless on points that expire), compounding and concert terms collapse, the
reserve deactivates, and the stop line drops to 1, because anything with positive value beats
losing the points. Every concert entry logs the cycle's new-song count against the floor.

Its refusals are still the point: an unreadable card is never recommended, affordability is never
claimed against an unknown cost or an unknown balance, and a scoring tie yields no recommendation.

**Point-aware training.** The other half of the song economy is earned on the training screen, not
spent in the shop, and the 2026-07-26/27 telemetry showed the binding constraint was income: cycles
missed the floor because no affordable song was on offer, not because the chooser picked wrong. So
the training loop now reads the Performance Points panel off each facility's own analysis frame
(`GrandConcertTrainingReader`): the five balances once per turn, and per facility the "+N" gain
annotation, whose row position IS the granted type because the per-turn type assignment is random
(the facility badges rotate every turn; the probe layer detects the annotated rows by warm-gradient
fill plus the glyph's white outline, two-factor because warm background art alone has fooled a
single-hue test). The campaign contributes `GrandConcertPointContext`: the cheapest readable song
the shop last offered (remembered across turns; offers do not expire), the per-type deficit against
the balances, computed caps (200 base, +50 per concert on any success tier, never OCR'd), and the
cycle's song count, plus the career total measured against the 3-4-4-3-3 song cadence.
`calculateGrandConcertPointMultiplier` arms when the cycle is under its own floor OR when the
career total trails that cadence with a concert still to come, so income keeps chasing songs
through a cycle that already met its floor but is behind the 18-song total (the old floor-only
bias went silent there, which is where a real career's Senior training stopped converting to
songs). It boosts a facility by 4% per effective point its gain feeds into the deficit. Effective
means clamped to both the remaining deficit and the cap headroom, because income above a type's
cap is lost. The boost is deadline-shaped: an approaching concert amplifies it (x1.25 within four
turns, x1.5 within two). Every ceiling stays strictly below a real rainbow's 2.0x so point steering
never overrules a rainbow: a behind-floor cycle caps at +60% (or +80% within four turns of a
concert), and the total-only arm shares the +60% ceiling. A gain whose number resists OCR still contributes its pixel-read
type at a conservative assumed amount. Every recommendation turn logs a `[GC_POINTS]` line:
balances against caps, each facility's observed types and amounts, the deficit, whether the bias
armed and on which arm, and the career-song trajectory.

Every turn that actually trains a facility also logs a `[GC_PP_INCOME]` line, tagged to the
facility being trained: its own observed per-color "+N" gain (the training-attributable income),
the pre-training balances, the concert countdown, the cycle and career song counts, the current-
and next-song demand, and the rainbow and skill-hint counts for later correlation. The income is
the game's own per-facility award read off that facility's panel, not a before/after subtraction,
so an unrelated concert bonus or event reward cannot leak into it. There is no post-training
balance read to difference on this hook, so the record never states a `ppAfter` or a measured
delta it did not observe; an amount that would not read is kept as `?` and the record is marked
`ambiguous`, and a facility whose gain was wholly unread is marked `unknown` rather than a
fabricated zero. Each line also carries `seq`, the turn's per-career committed-action sequence (the
same monotonic seq the `decision_trace` and `career_state` streams stamp), which advances once per
committed training. `turn` alone is not a unique key: the Pre-Debut UI has no per-turn calendar date,
so every Pre-Debut training resolves to the same canonical turn (the Debut race turn) and those lines
share one `turn=`. Order and join committed records by `seq`, not `turn` alone; it is present whenever
the decision streams exist (Record Decision Data on, the default, or debug diagnostics active) and
omitted otherwise. Offline, joining these
records by `seq` reconstructs each color's income timeline against song demand across a cycle and lines
them up with the decision streams for the same action.

**Fan-vs-training deferral (live, fail-closed).** Grand Concert also carries a
fail-closed policy (`GrandConcertFanPolicy`) for the case where the game's fan requirement would
otherwise force racing on turns whose training income the song economy needs. When a fan
requirement is active, the campaign asks the policy whether this one turn can be safely deferred to
training; if so, a turn-local flag (`ignoreFanRequirement`) suppresses only the fan arm of the
later extra-race eligibility gate, while trophy, goal-points, forced, and any independent race
reason still race, and the next turn re-evaluates from scratch. The policy defers ONLY when it can
prove a deferred turn still leaves room to satisfy the requirement before its deadline. The native
runtime READS that proof material from committed data: a fan-facts reader (`GrandConcertFanFacts`,
parsed from the generated `gc_fan_runtime.json` asset) and a pure calculation
(`GrandConcertFanPressure`) resolve the active trainee, the next fan goal and its deadline, the next
mandatory-race entry gate, the fan deficit, the future race slots if training now, and a conservative
completed-race bound. That reader is reviewed and its calendar windows are corrected: the race-slot
count for a mandatory gate now ends at the turn BEFORE the gated race, because the gated race cannot
earn the fans needed to enter itself, while a fan goal's deadline turn is counted as usable in the
logged slot count (unproven against the game's check timing; the capacity check below drops it). Those
figures are logged every turn in `[GC_FAN]`.

The decision comes from a capacity floor (`GrandConcertFanPressure.capacityCheck`). Each usable turn
in a requirement's window (the raceable window minus Summer turns, where the racing requirement is
cleared, the trainee's goal race turns and fan-goal deadline turns) is worth the best calendar race
that turn times a place share by the trainee's worse of surface and distance aptitude: B or better
assumes 3rd place (25% of the face value), C 6th place (9%), D or worse nothing. Both shares are
multiplied by the Fan Bonus the debut proved (debut fans over the 700 a debut win pays, at least 1.0;
the debut must be won before any other race opens, so it measures the deck, not placement) and capped
at 2nd place (40%) and 5th place (10%). master.mdb `single_mode_fan_count` pays every fan set the same
curve by place. Walking the window in turn order, a race counts only once the fans projected so far
reach the highest entry fans for its grade and year (master.mdb `single_mode_program.need_fan_count`,
for example 25,000 for a Classic or Senior G1). A requirement has slack while the window's capacity
minus its two best turns covers the deficit; the two spare turns absorb a lost turn or a bad race.

The check runs every turn over every unmet goal and gate (a choice gate at its highest threshold),
not only the current one. When the current scope is met but a later requirement has no slack, the
requirement re-arms (`GrandConcertFanRequirement.rearm`) and `hasFanRequirement` is set exactly as
for an unmet current scope, so a met early goal no longer leaves a large later gate unchecked until a
few turns before it. The bot defers while every requirement has slack, whatever the concert pace, so
the turn trains and the user's racing settings and in-game agenda apply: for the rest of a deferred
turn every racing read sees the fan arm as off (`Racing.fanRequirementForcesRace`), so a race the
settings allow keeps the user's filters, racing plan, smart racing and consecutive-race warning.
A requirement without slack still defers when today offers no race the trainee places in (C or
better) but a later window turn does; otherwise it races, and the forced race takes the best aptitude tier before the higher face
value (`GrandConcertFanRaceSelector`: S, A and B are one tier, then C, D, E, F, G). Concerts do pay
fans, but no source gives the amount, so they are not counted. For an active requirement,
everything unknown still races (a met current scope stays off, as before): a
missing asset, an unmatched or ambiguous trainee, a fan read of 0 or 1 (a restart), unread
aptitudes, no race data, a requirement due now or overdue, and the case where the last two
races forced by fan pressure each paid less than the capacity assumed for their turn (measured from
the fan count re-read on the next turn), until one payout meets it. The
goal-deadline OCR (`determineTurnsRemainingBeforeNextGoal`) remains stood down for the scenario (it
returns -1) and is not consulted.

The committed data the deferral reads:

- **The fan-goal target and deadline.** The GameTora objective manifest carries no fan-count goal,
  but the game's own `master.mdb` does: `single_mode_route` maps a trainee to a route, and
  `single_mode_route_race` rows with `condition_type = 3` are fan-count goals whose
  `condition_value_1` is the fan target and `turn` is the deadline turn. A checked-in extractor
  (`scripts/extract-master-route-data.mjs`, read-only, deterministic, testable against a synthetic
  fixture) reads these and enriches each character in `character_objectives.json` with a `fanGoals`
  array. Grand-Concert applicability is decided by scenario-group membership: a goal applies iff its
  `single_mode_scenario_group` contains scenario id 3 (never a hardcoded group number). For Copano
  Rickey that is 3000 fans by turn 24, reconstructing the observed "Earn 3000 fans / 12 Turns to
  Reach Goal" exactly (turn 24 minus the debut turn 12). The deadline is a per-character turn
  (23-48 across the roster), NOT derived from the concert schedule, so its alignment with the first
  concert for Copano is a coincidence. The data ships, and the runtime reads it through
  `GrandConcertFanFacts`.
- **Conservative races-needed.** Every committed race now carries the full placement-to-fans payout
  curve (`fanPayoutsByPlace`, an order-sorted `{place, fans}` list) alongside the scalar first-place
  `fans`. Because every committed race lists all 18 finishing places and the game's maximum field
  size (`race.entry_num`) is 18, the minimum payout in a race's own curve is a proven conservative
  floor for a completed race (the worst finish it can produce is covered by the curve); the global
  minimum across the committed data is 7 fans. A tighter per-race floor would need each race's exact
  field size, which is not mappable from the current manifests (`race.entry_num` lives in
  `master.mdb` under a race-id namespace the GameTora races do not share), but it is unnecessary for
  the committed data. The race-entry fan gate for later mandatory races ships separately as
  `fansNeeded` (see below).

There are two distinct fan mechanisms, and they must never be conflated:

- **Fan goal** (`fanGoals`, from live master route data): reach X cumulative fans by deadline turn
  Y. This is the career-spanning target above.
- **Race-entry gate** (`fansNeeded`, now shipped on each `mandatoryRaces[].options[]`): you must
  already have at least X fans for the game to let you enter/proceed with THAT specific mandatory
  race. Its source is the GameTora `ura-objectives` race row `fans_needed`, cross-validated against
  master `single_mode_program.need_fan_count` (a direct instance-id join, no fuzzy matching). It sits
  beside the option's `fans`, which remains the race's fan REWARD: reward and requirement are
  separate numbers and are not interchangeable (Copano Rickey's Champions Cup rewards 10000 fans but
  gates entry at 12000). The 12000-fan entry wall a real Grand Concert career hit late in its run was
  this second mechanism, not the fan goal. The committed data now carries the gate for every
  mandatory-race option, and `GrandConcertFanPressure` uses it as the next mandatory-race entry gate.

The **raceable-slack calendar** (`GrandConcertRaceCalendar`) is corrected to the game's own
`single_mode_turn.race_entry_type` for the Grand Concert turn set: every career turn 12..72 is
race-entry legal, Summer (37-40, 61-64) and concert turns included, so the raceable window is
exactly 12..72. An earlier version wrongly excluded Summer; the game data disproves that. This is
base race-entry legality, not guaranteed free slack after mandatory actions, so the deferral leaves
out Summer turns (no fan race then) and the trainee's mandatory race turns. `GrandConcertFanPressure` applies the type-specific
window (a fan-goal deadline turn is counted, a mandatory-gate turn is not). Each turn
the fan question is asked logs a `[GC_FAN]` line with the resolved facts, their provenance, and the
decision. The generated `gc_fan_runtime.json` asset is guarded in CI: a root-data change that is not
regenerated fails the build.

**Fan-first forced-race choice (Grand Concert).** When a fan race is unavoidable, the choice of WHICH race to enter can still clear the requirement in fewer turns.
Pure Grand Concert fan pressure (no trophy or goal-race-points requirement active) takes a dedicated
branch that does NOT use the row prediction star as a safety gate: a live GC race list draws no
finish-prediction mark, and the yellow distance-aptitude star false-matches the single-star template,
so the row star is neither present nor trustworthy here. Instead the branch enumerates every visible
row from the universal fans-icon anchor, reads each race's identity by OCR (with a scoped O-for-0
distance-token fix so a misread "160Om" resolves as "1600m"), and looks it up in the turn-scoped race
database. It then ranks known-first, aptitude-first, fans-second: a trusted (known) fan value beats an
unknown one; among two known rows an aptitude-compatible race (surface and distance both at least B)
outranks a not-compatible one even at a lower face value, because an incompatible high-face race
finishes near the back and realizes almost none of its face fans while a compatible lower-face race
realizes far more; the larger face value decides only within one aptitude class; Rival only breaks a
remaining exact tie; the earliest row breaks any final tie. When no known row is aptitude-compatible
the order is exactly the prior fans-first behavior, so an all-incompatible page is never made worse. A
DB fan value is trusted only for a unique exact identity, so a fuzzy or ambiguous row carries an
unknown fan value and never mis-ranks. A required fan
race is never skipped over an absent star or an OCR miss: if rows exist but none resolves a
deterministic visible row is still chosen, and only a total row-detection failure cancels.
`GrandConcertFanRaceSelector` (pure, unit-tested) does the ranking; `[GC_FAN_RACE_INPUT]` records the
raw star counts (evidence only, ignored by the decision) and `[GC_FAN_RACE_SELECT]` records the
fan/aptitude inputs, the winner, and the reason. This applies to the already-visible page only; a
below-the-fold full-list scan is intentionally NOT wired yet (it needs multi-page device proof, and
the pure `GrandConcertFanRaceScanPlanner` groundwork stays disabled). Non-Grand-Concert racing keeps
its prediction-tier logic (Trackblazer, generic Standard Racing) and every mixed-requirement case
keeps the legacy selection unchanged.

**The spend loop.** `spendVisit` is greedy with a stop rule, and every purchase is transactional.
`attemptLearn` taps the card, reads the confirmation dialog, and commits **only** on
`EXACT_MATCH` against the card it intended; a Schedule dialog (the card was not actually
affordable), an unreadable dialog, or a title or kind mismatch all cancel instead. After each buy the
list is re-read and the balances checked against the cost. Purchases are bounded per visit and per
run, and a visit that bought nothing (or bought only a gate advance) blocks further visits on the
same turn, so a misbehaving scorer cannot drain a career.

**Data provenance.** Every seeded fact carries a `Provenance` label. The distinction is load
bearing here because the sources genuinely disagree: the Global client's own master database
(read from the Steam client install) says the fifth performance point type is **Composure** and
that an unaffordable lesson is "scheduled for later", while several Global guide sites say
"Mental" and "Reserve". The client data wins; the guide spellings are accepted on input only.
Song names come from the client too, and differ from pre-launch translations in almost every
case ("Run n' Run!", "Getaway! Fallin' Love", "Precious Treasure Box", "Girls' Legend U").

**Lesson and concert screen detection (read-only).** The full launch-night lesson flow is now
captured and pinned: the Lesson list (technique cards carry a green header, song cards a purple
one; affordability is read from the cost-strip brightness and the gold "Learnable!" marker), the
two confirmation dialogs (a red "Not enough performance points" band is what separates the
unaffordable Schedule dialog from the affordable Learn dialog), the Scheduling Complete
acknowledgement, and the Concert Info screen (concert index, Hype tier, songs learned, the three
concert-bonus panels with their before/after values, and the set list). The unlocked Lessons
button is detected in all four states -- `LOCKED` / `UNLOCKED` / `UNLOCKED_SCHEDULED` / `UNKNOWN`
-- with the pink "Scheduled" badge and the song-note marker read independently. The models
(`bot/GrandConcertLessons.kt`) keep the one distinction that matters: **scheduling is inert**
(spends nothing, applies no Mastery, queues no Concert Bonus, adds no hype, counts no song),
while learning is the only transition that applies effects, and a scheduled song is never counted
toward a concert's song target.

Only the spend loop presses Learn, after its verify-before-Learn check. A lesson Learn dialog carries
the skill list's "Confirmation" title and its Cancel and Learn buttons, so the shared dialog handler
tells them apart by the lesson dialog's technique or song pill and cancels a lesson dialog it meets.

**Titles are matched against a catalog, not trusted from OCR.** Song and technique effect text
garbles badly on the list (mastery and concert lines worse than titles), so identity comes from a
fuzzy match against a 23-song catalog and a technique-title table: exact fold, then a unique prefix
of at least eight characters, then a bounded edit distance. Global renamed most songs from their
pre-launch translations, and live OCR routinely returns "ldol" for "Idol" and "SIimming" for
"Slimming", which the fold absorbs. Stat techniques are additionally identified deterministically
from a single-type cost: the granting stat's primary token with tiers 10, 16, and 24 mapping to +5,
+8, and +12. Hint and energy costs are never cost-inferred, because they collide with those tiers.
Text parsing wins when it is unambiguous, then the title catalog, then the cost signature.

**Known open items.** The career-end drain occasionally reads the shop as absent and skips, which
costs nothing when the leftovers cannot afford the offer but is not understood yet. Cost and balance
cells are OCR'd at a threshold of 230, which erases the digits on the grey cost strip an unaffordable
card renders (measured: the saved threshold dump is solid black while the crop is legible), so those
cells get a second read at a lower cutoff.

---

## 13. Scenario: Grandmasters

The bot plays a Grandmasters (Legacies Immortal) career from the first turn to the final race. On top of the shared turn loop, it collects fragments, absorbs Divine Wisdom and runs the scenario's special races.

Turns 1-72 follow the usual calendar. Turns 73-77 are five more training turns with the Infirmary still open, and turn 78 is one final race.

Base stat caps are Speed 1500, Stamina 1400, Power 1500, Guts 1300 and Wit 1300. Blue Sparks can raise them for a career.

### 13.1 A Grandmasters turn

On a normal turn the bot looks at the fragment tree first, so an absorb can change what it does next.

```mermaid
flowchart TD
    Screen["Career screen"] --> Special{"Special race day?"}
    Special -->|Yes| RunSpecial["Run the special race"]
    Special -->|No| Ready{"Absorb a ready Wisdom?"}
    Ready -->|Yes| Absorb["Absorb, then re-read energy and mood"]
    Ready -->|No| Decide["Train, race or rest"]
    Absorb --> Decide
    Decide --> Collect["A training adds its fragment"]
```

### 13.2 Fragments and Wisdom

The tree has eight slots. A training gives one fragment, or two when it shows an x2 badge. Each fragment has a colour that belongs to a goddess:

| Colour | Goddess |
|---|---|
| Red | Darley Arabian |
| Blue | Godolphin Barb |
| Yellow | Byerley Turk |

A full tree gives one Wisdom. Slots 1 and 5 decide which:

| Slots 1 and 5 | Wisdom you get |
|---|---|
| Same colour | That colour |
| Different colours | Whichever of the two fills more of the eight slots |
| Different colours, equal count | The game picks. The bot reads the result from the screen |

### 13.3 When the bot absorbs

| Ready Wisdom | Absorbs | Waits |
|---|---|---|
| Blue or Yellow | As soon as it is ready | On race days, and when energy is below 35% |
| Red | Outside the turns under Waits, and on a goal or scheduled race day | On turns 20-23, 44-47, 68-71 and 74-77. It then absorbs the saved Wisdom on turn 24, 48, 72 or 78 |
| Colour unreadable | Not yet | Until the colour can be read |

### 13.4 Events

In **A Change of Pace with the Goddesses**, the bot picks the fragment colour when it can change your Wisdom:

| Next fragment lands in | On turns 41-47 and 65-71 | On other turns |
|---|---|---|
| Slot 1 | Red | Usual scoring |
| Slot 5 | Red | Same colour as slot 1 |
| Slots 6-8, slots 1 and 5 differ, count still open | Red if it is one of the two, otherwise the colour in the lead | The colour in the lead |

If the two colours are level in slots 6-8, the usual scoring breaks the tie. Every other case uses the usual event scoring.

In **Those Who Ran Before**, the bot chooses among goddesses at Insight Level 4 or higher: Darley first, then Byerley, then Godolphin. With none at that level, it takes Darley.

Your own event overrides win over both rules.

### 13.5 Training

Training is scored as described in [Training System](#6-training-system). From Classic Year, an x2 fragment adds 10% to that training's score when at least two slots are free. This mostly settles near-ties.

### 13.6 Special races

There are four scenario races. The first three have their own race day and open straight into Race Details:

| Race | When | Carats are spent only if **Alarm Clock Carat Policy** is |
|---|---|---|
| Growth Race | After turn 24 | `Always` |
| WBC | After turn 48 | `Always` |
| SWBC | After turn 72 | `Always` |
| Final race (30,000 fans) | Turn 78 | `G1 + Finale` or `Always` |

Losing one of them never ends the career. With retries on, the bot retries a race at most once, using the daily free retry or an Alarm Clock you hold. It needs one of the career's 3 retries, which all races share.

With no free retry and no clock held, the policy in the table decides whether the bot buys one. If it does not retry, it cancels and plays on.

With **Disable Race Retries** on, only the daily free retry can be used, and only with **Allow Daily Free Race Retry** on.

**Stop on Mandatory Races** and **Stop at Date** also act on special race days.

If the bot cannot open a special race four times in a row, it stops and keeps the career. A restart in the middle of a special race keeps this retry handling for up to 24 hours.

### 13.7 What you set

Grandmasters has no settings of its own. Pick the scenario on the Home page, or apply a preset.

Every trainee has a Grandmasters preset. [PRESETS_GUIDE.md](PRESETS_GUIDE.md#which-scenario) explains how they are built.

<details>
<summary>Implementation notes</summary>

| Part | Where |
|---|---|
| Scenario flow | `bot/campaigns/Grandmasters.kt` |
| Scenario key, aliases and base stat caps | `bot/GrandmastersScenario.kt` |
| Absorb rules | `bot/GrandmastersAbsorbPolicy.kt` |
| Screen reading, Wisdom colour and event rules | `utils/GrandmastersProbes.kt` |

- A career is recognised as Grandmasters by the Tree button, or by the top header when no other scenario's marker shows.
- Infirmary and Recreation use Grandmasters button templates.
- Each fragment slot reads as a colour, empty or unreadable. Training and event rules that need a slot count stay off when the read is unclear.
- Training's estimate of the finale bonus is 20 per stat for the single race on turn 78.
- The pending special race is stored in queue state under `gmPendingSpecialRace` and is tied to the trainee.
- Log tags: `[GRANDMASTERS] [ABSORB]` (with the deciding `rule=`), `[GRANDMASTERS] [FRAGMENTS]` and `[GRANDMASTERS] [PROGENITORS]`.

</details>

---

## 14. Skill Purchasing

Skill buying is driven by `SkillPlan.kt` and runs at defined checkpoints, not continuously. The
strategy is selected per checkpoint by the `SkillPlan.SpendingStrategy` enum:

| Strategy | Behaviour |
|---|---|
| `DEFAULT` / `OPTIMIZE_RANK` | Greedy sort by value-to-cost ratio |
| `OPTIMIZE_SKILLS` | Community-tier prioritised |
| `OPTIMIZE_KNAPSACK` | A grouped 0/1 knapsack dynamic program (`buildKnapsackGroups` plus `calculateOptimizeKnapsackPurchases`). Respects upgrade-chain mutual exclusion, so it never buys both a skill and its upgrade |

`OPTIMIZE_KNAPSACK` is the default for the `careerComplete` checkpoint across the shipped presets,
where the skill-point budget is large enough for a non-greedy strategy to pay off. Earlier checkpoints
(`skillPointCheck`, `preFinals`) stay on `OPTIMIZE_SKILLS`, because at a small budget the dynamic
program has nothing to optimise.

The chosen plan is logged as `[KNAPSACK] DP plan: N skills for X SP. Skills: ...`.

**A purchase is not complete until the confirmation screen is gone.** The on-screen skill-point counter
is a selection preview, not a balance: it drops as soon as a skill is ticked, so a buy is only counted
once the screen has closed and the balance is re-read.

### Adaptive threshold

The mid-career high-water threshold that opens the skill screen comes from one of two sources,
chosen by `skills.skillSpendMode`:

- **Manual** (default): `skills.skillPointCheck`, exactly as configured. This is the pre-adaptive
  behavior bit-for-bit — existing users see no change unless they opt in.
- **Adaptive**: a fixed table keyed by `skills.accountTier` — New 300, Developing 350,
  Established 600, Endgame 1000, with Auto currently resolving to Developing. Weak accounts spend
  earlier so mid-career races are not run skill-less; strong accounts hold for big
  knapsack-efficient buys. The tier is the user's own assessment of support/roster strength:
  the bot never reads Team Rank (the letter is a lifetime-accumulation number and a poor proxy
  for what the current deck can fund), does not inspect the support inventory, and does not
  learn or change the tier by itself.

Resolution happens once per career (`bot/AdaptiveSkillPolicy.kt`, logged as
`[SKILLS] Skill spend policy: ...`) and feeds the trigger policy in
`SkillCheckPolicy.kt` — finals-before-high-water ordering, the breakpoint stop when the plan is
disabled, careerComplete, the optimizer strategies, and presets are all untouched. Unknown
persisted values fall back to Manual + Auto. Presets must not set
`skillSpendMode` or `accountTier` — like the threshold, they are the user's global choice, and
account strength is a property of the account, not of a trainee profile.

### Objective-gated triggers

Presets may declare `skills.skillSpendObjective`: `rank` (default), `safe_completion`,
`sparks`, or `race_reward`. The field is **preset-owned** -- every preset apply stamps it
(absent → `rank`), so it can never leak from one preset to the next -- and it only gates the
two Adaptive-mode dynamic triggers. Manual mode ignores it, and a `rank` objective keeps both
triggers inert, which is why every unmigrated preset behaves exactly as before.

- **`CRITICAL_RACE`** (`safe_completion` / `race_reward`): fires when a critical race is 1–2
  turns away and at least 150 SP are banked, running the normal `skillPointCheck` plan before
  the race. Two sources, recorded per firing: `goal_ocr` -- the Main screen's mandatory-goal
  countdown and text, read fresh by Campaign each turn *before* the skill check (Racing's own
  goal read happens later in the turn and can go stale, so it is deliberately not consumed) and
  matched against the races table with exact normalized substring matching, longest name wins,
  no fuzzy guessing; and `racing_plan` -- the preset's own planned races. Objectives are read
  live rather than packaged because in-game events can redirect them mid-career. Both arms
  share one handled-turn key, so the same race can never fire twice; OCR failure, garbled text,
  fan/Result-Pt goals, and finals adjacency (day 71+) all fail inert. Finals stays strictly
  above it in precedence.
- **`PLANNED_SKILL_AFFORDABLE`** (everything except `rank`): fires when a skill from the
  preset's plan, previously **seen on a real skill-screen parse this career**, is affordable at
  its observed price (screen prices only fall as hint levels rise, so the bound is sound). No
  speculative opens: a Potential-gated skill that never appears never costs a screen open, and
  a skill that unlocks later becomes eligible after the next organic parse. A session that
  fires and buys nothing suppresses its evidence until a non-affordable parse refreshes it,
  and a further firing needs +120 SP over the last one -- the bounds on repeated opening.
- **`LONG_GOAL_RECOVERY`** (Manual and Adaptive, any objective; needs the `skillPointCheck`
  plan enabled): fires when a mandatory goal race of 3000m or longer is 1 to 2 turns away, at
  least 150 SP are banked, and no usable recovery is owned. The race comes from the
  goal-chain facts (`gc_fan_runtime.json`), not OCR, so it needs a trainee matched uniquely
  by name; it never fires in Trackblazer (which replaces the character goal races) or from
  day 71 on, and a choice turn counts its longest option. A white or gold recovery the
  resolved running style can activate counts as owned (inherited-unique recoveries too), read
  from tracked skills before opening the screen and again from the Obtained rows once it is
  open. The session buys at most one recovery and nothing else (no golds, inherited uniques,
  negatives or strategy tail): the first planned recovery in plan order that fits the budget
  (never an inherited unique), else the cheapest compatible observed recovery as in Recovery
  protection below, with the distance axis forced to Long. A completed session records the
  race's turn in the same handled-turn key as `CRITICAL_RACE`, so that race opens no second
  session; one that does not complete may retry the next turn inside the window.

Precedence: `SCENARIO_FINALS` > `LONG_GOAL_RECOVERY` > `CRITICAL_RACE` >
`PLANNED_SKILL_AFFORDABLE` > high-water; careerComplete and the debug harness keep their own
contexts, and the breakpoint stop remains exclusively the high-water plan-disabled behavior
(disabling that plan disables all three dynamic triggers with it).

Every `skill_spend` record (`policy: trigger-v4`; older versions stay readable) carries the
resolved `threshold`, `tier` (`manual` when no tier governs), `reason`, and `objective`;
CRITICAL_RACE and LONG_GOAL_RECOVERY records add `criticalRace`/`criticalRaceSource`/
`turnsUntilRace` (`goal_chain` for LONG_GOAL_RECOVERY), PLANNED_SKILL_AFFORDABLE records add
`plannedSkill`/`plannedSkillObservedPrice`, and v4 adds `strategyTailAllowed` (below). The
`trigger` field keeps recording what caused the spend itself.

### Planned-only spending (sparks objective)

A `sparks` objective changes what an Adaptive session may buy, never when it opens. The purchase
planner always runs its common phases first (negative skills if enabled, inherited uniques if
enabled, then the user plan with its chain substitution); with `sparks` under Adaptive mode the
strategy-specific tail that normally spends the remaining budget (`OPTIMIZE_SKILLS`,
`OPTIMIZE_RANK`, or the knapsack) is skipped at every mid-career spend session. Leftover SP is
accepted deliberately there: unplanned filler dilutes the white-spark pool a farming career
exists to build, and the points remain spendable later. There is no automatic recovery
exception -- a `sparks` preset must plan its own recovery skills.
Manual mode ignores the objective entirely and every other objective keeps the full tail, so
nothing changes outside Adaptive sparks careers. Each record carries the decision as
`strategyTailAllowed` (false exactly when the tail was skipped; absent when the session exited
before planning).

The one exception is CAREER_COMPLETE. At career end the trade-off inverts: the game discards
every unspent point at Finish, so refusing to spend protects nothing (a live sparks career
handed 716 points to the Finish click under pure planned-only). A sparks careerComplete session
therefore extends past the plan into a constrained fallback: the compatibility-filtered
knapsack, further restricted to exclude negatives and inherited uniques outright (their toggles
own those purchases in the common phase) and to honor the double-circle skip toggle, so only
profile-compatible skills enter -- wrong-distance, wrong-style, and wrong-surface candidates
never do. Sessions that ran the fallback carry `careerEndFallback: true` in their records.

### Career finalization guard

Adaptive careers verify the balance before the career is finished, and the decision is
evidence, never a fixed threshold. Every careerComplete session exports a finalization
evidence record: whether the candidate scan reached a confirmed end of the list (the scroll
pass's own end-of-list proof, described below), whether planning concluded (`committed` or `nothing_to_buy`),
whether purchase confirmation held up (the points-delta arbiter), the screen-verified
remaining balance, and a full classification of every candidate still purchasable - eligible
under the constrained career-end rules, or excluded under a recorded reason (`wrong_axes`,
`negative`, `inherited_unique`, `double_circle`, `unbuyable_dead_tap`), with the cheapest
eligible and cheapest affordable prices. The dead-tap reason is the strongest of them: the buy
was ATTEMPTED this session and the game refused it (the full tap-retry budget ran with zero SP
movement), which is what a scan-listed-but-already-owned row looks like - counting such a row
as spendable money stalled a queue on 2026-07-26. Campaign then evaluates: a balance is finishable only when the evidence is
complete, agrees with the independent Details re-read, and proves exhaustion - zero eligible
candidates left, or every eligible candidate priced above the balance. There is deliberately
no price-floor shortcut: the shipped data prices purchasable negatives at 40 (below the
mid-career "< 42 cannot afford" heuristic, which derives from the cheapest non-negative skill
at 70 under the deepest observed 40% hint discount) and never bounds discounts, so no
scan-free floor is provable (SkillDataFloorTest pins both facts). Adaptive careerComplete
sessions therefore always scan, even below that heuristic - the "below the cheapest eligible
candidate" proof replaces the floor for tiny balances. An affordable compatible candidate, an incomplete scan, a failed
parse or entry, an unverified confirmation, a missing session, or a stale balance is never
finishable: the first such verdict re-runs the careerComplete plan once through the existing
Learn-screen machinery, the second is terminal.

**Plan rounds.** The session's own spend loop is aligned with the guard by construction: after
each plan-and-buy round it runs the same remaining-candidate classifier the guard runs, and
while an affordable compatible candidate remains (dead-tapped rows excluded) it re-plans the
live budget and buys again, up to three rounds. One planning pass was not enough at career
end - the scan can list an already-owned skill as buyable, the DP then burns the budget slot
on that phantom, its taps die, and a single-plan session ended "satisfied" while a genuinely
purchasable skill sat unbought, which the guard then correctly refused to Finish over
(2026-07-26: phantom "Focus" planned at 98 SP over purchasable "Sympathy" at 63; the session
ended with 98 SP, and the guard's block stopped the queue). Each round strictly shrinks the
candidate pool (a verified purchase or a new dead-tap exclusion), so the loop converges, and a
round with neither ends the session rather than re-planning against a stuck screen.

**Scan completeness and the career-end budget.** A scroll pass reports one of four
terminations: `COMPLETE` (a positive end-of-list proof: the scrollbar thumb rests at the track
bottom on a frame that revealed no rows the previous frame had not already shown),
`TIMED_OUT_AT_BOTTOM_UNCONFIRMED`, `TIMED_OUT_PARTIAL`, or `FAILED`. Only `COMPLETE` counts as
a full read - a thumb sitting at the bottom is a hint, never evidence. Because a full
career-end Learn-list read costs roughly 61-62 seconds on the reference device, just past the
ordinary 60-second list budget, that one caller gets a dedicated 150-second budget
(`CAREER_END_SCAN_BUDGET_MS`); every other list keeps the default. A pass that reaches its
deadline in the same iteration that brought the thumb to the bottom is also granted exactly one
final verification iteration, so the deadline cannot preempt a proof that is one frame away.
The configured budget and the termination reason are logged with each skill-list scan.

**Authorization lifecycle.** The verdict is scoped to the exact career: it carries a career
token (outfit-bearing trainee identity, scenario, queue run, and a per-career nonce), the
verified balance, and its arming time. The identity is created only by
`CareerFinalizeGate.beginCareer(...)`, which the real career task's run loop calls when a run
starts - **object constructors never mutate the gate**. That rule is load-bearing: the
between-run navigator builds a throwaway `Game` (and therefore a `Campaign`) during its own
startup, so a constructor-side clear would erase the verdict the navigator is about to consume,
and the guard could never authorize a finish. The navigator captures the token it observes when
its finalization navigation starts and rejects any verdict that does not match it or is older
than 30 minutes (3x the between-run navigation deadline), so a verdict can never act across
queue runs, trainee or scenario switches, or a later arming; a process or service restart simply
loses the in-memory identity and verdict. In Adaptive mode a missing or unusable verdict REFUSES
Finish rather than clicking on faith; Manual mode never arms or checks anything. The verdict is
invalidated by exactly four explicit lifecycle events: the next real career start, any run
result other than COMPLETE (manual stop, abort, error, breakpoint, skipped run), the navigator
reaching Home, and the Finish click that consumes it.

On an approved verdict the navigator also OCRs the Complete Career dialog's own "Remaining
Skill Points" line as a consistency check - never as the source of truth: it blocks only when
two readable fresh captures both contradict the verified balance (the same two-read rule the
skill-point trigger uses against OCR ghosts), and an unreadable line proceeds on the verified
balance, which an approved verdict has already proven complete. On a blocked verdict the
navigator never clicks Complete Career or Finish: the transition fails with the exact
`UNSPENT_SKILL_POINTS` reason (verified balance, the cheapest affordable candidate when one
exists, or which stage was incomplete), the queue stops per its normal error semantics, and
the career is left untouched for the operator. Each finalization appends one
`type:"career_finalize"` record carrying the decision, reason, career token, retry flag, and
the full evidence fields, so every decision can be reconstructed from the corpus.

### Recovery protection

Adaptive careers whose preset declares `safe_completion` or `race_reward` with a resolved Long
preferred distance (Medium arms only under `safe_completion`) run a recovery-deficit check as a
fourth common phase, after negatives, inherited uniques, and the user plan, and before any
strategy tail. It never opens a session itself -- it only shapes purchases inside sessions the
existing triggers already opened, and it changes no precedence, threshold, or breakpoint
behavior. The deficit counts as satisfied by any compatible recovery that is owned (Obtained
rows on the current parse, event gifts included, or purchases tracked this career, inherited
uniques included) or that an earlier phase of the same session just bought; a planned recovery
that has never been observable (a Potential-gated `Cooldown`) deliberately does not satisfy it,
so a permanently absent gold can never block the fallback. When unsatisfied, the candidate set
is exactly what the live screen shows: purchasable white or gold recoveries (icon families
20021/20022; never inherited uniques, never the 20024 debuffs) that pass the same preference
gate as every strategy, and that either commit to a distance, style, or surface axis or sit on
the pinned general allow-list (the Corner/Straightaway Recovery pairs). Choice is
deterministic: white before gold, then the lowest live screen price, then skill ID. A candidate
that does not fit the remaining wave budget is skipped with a log and retried at the next real
session; no knapsack required-groups are involved (an unfit required group would wipe the whole
DP plan). `trigger-v4` records carry `recoveryRuleActive`/`recoveryRequired` whenever the gate
was evaluated and `recoverySkill`/`recoveryObservedPrice` only when an injection actually
bought something. The rule is armed in two cases only: an Adaptive career whose preferred distance and
objective allow injection (above), and a `LONG_GOAL_RECOVERY` session that reaches the injection
fallback (no recovery owned, none of the planned ones bought), which arms it in any mode and
objective. Outside these two cases, Manual careers and the `rank` and `sparks` objectives
never arm it.

Live status: the first armed profile (Grass Wonder (Saintly Jade Cleric) Unity Cup,
`safe_completion`, Long) completed a supervised career with the gate evaluated at five spend
sessions: `recoveryRuleActive=true` and `recoveryRequired=false` in every record, satisfied
once by the session's own planned selection (Deep Breaths in the working set while the plan
bought Cooldown) and otherwise by recoveries already owned from earlier planned purchases.
The injection-purchase arm has not fired live -- no shipped profile genuinely lacks a planned
or owned recovery -- so that arm's coverage remains the deterministic fixture suite.

### Evolved skills

Some gold skills show a "Ready to evolve!" ribbon on the skill list once the trainee meets their
evolution conditions (and an "Evolvable" ribbon after they are bought). Each skill plan has a
**Buy Skills That Are Ready to Evolve** toggle (on by default) that buys those unlearned gold skills
ahead of negative skills, inherited uniques, and the user's planned skills, still respecting the
plan's skill-point budget and upgrade chain tracking.

When the bot finishes a career and moves past the end screen (queued runs and runs finalized to
Home), `CareerLaunchNavigator` hands the post-career **Skill Evolution** dialog to
`bot/SkillEvolution.kt`. The **Evolve Skills On Completion** toggle in Run Queue Settings (on by
default) chooses whether it picks the first evolution option on each block (falling back to "Don't
evolve" per block if a card cannot be read, using both OCR and the `skill_dont_evolve` label
template) or selects "Don't evolve" for every skill when off. Runs that stop at the career end
screen still leave the evolution choice to the player.

## 15. Spark Reroll and the Selection Chooser

The career-end sparks flow lives in the between-run navigator (`CareerLaunchNavigator`), not
in Campaign: by the time the SPARKS screen appears the career task has already returned. The
spend half is the older feature: the opt-in `runQueue.enableSparkReroll` prices a 30 TP
redraw with `SparkRerollPolicy` (verified band odds; a 2/3-star blue is never re-gambled) and
completes the spend through the Confirm Reroll dialog, with the TP-restore ladder and the
session cap shared with the career-start restore.

Everything after the spend is the selection chooser. The game moves through four screens:
the "Sparks Rerolled" result (the redrawn set + Next), a "Spark Selection" intro dialog, a
two-page pager (page 1 "Rerolled Sparks", page 2 "Original Sparks", chevrons at the heading,
page dots under it, one wide Confirm), and a final "Confirmation" dialog whose green pill
names the set being kept ("You won't be able to change Sparks later."). Each is a dedicated
`LaunchScreenState`, detected by raw pixel probes (`utils/SparkScreenProbes.kt`) ahead of the
generic POST_RUN_RESULTS chain -- previously all four fell into that chain and were resolved
by blind Next/Confirm clicks, which kept whichever page the game showed first and recorded
nothing. Every probe coordinate and threshold is measured on the live 2026-07-08 capture set,
mirrored under `android/app/src/test/resources/fixtures/sparks` and pinned by replay tests
(`SparkScreenProbeFixtureTest`); the detection ordering itself is source-guarded.

Reading a set is a typed complete-list scan (the same completeness discipline as the skill
finalization scans): frames are parsed by bar color and star samples, OCR names ride along,
overlapping scroll frames merge by content (`SparkScrollMerge`, largest-overlap alignment so
rows can never silently duplicate), and the scan terminates as `COMPLETE_END_MARKER` (the
end-of-list marker inside a frame), `COMPLETE_NO_PROGRESS` (a swipe provably moved nothing),
or one of the partial terminations. Only a complete read may authorize the spend or feed the
choice; the old fixed six-row window (which truncated a live ten-row set and under-counted
the 3-star whites the pricing protects) is gone.

Two bounded retries protect that scan, because its failures were all single-frame transients.
A post-swipe frame is captured while the list is still rubber-banding off its bottom bumper,
so one row can straddle the crop grid and read as damaged-but-readable (a dropped leading
glyph, or one crop spanning two text lines); the exact-match stitch then finds no overlap at
all and the read comes back `ALIGNMENT_FAILED`. So a refused stitch now takes one fresh
capture at the same scroll position and retries the merge once (the merge rules themselves are
untouched: only the evidence gets a second chance), and a pager page whose first full read
came up short gets exactly one full re-read from the top. Both are hard-bounded at one, the
per-page budget lives on the reroll transaction so FSM re-entry cannot multiply it, and a
stitch that is still refused afterwards dumps both row lists so the disagreeing field is
recoverable.

Before either page is scored, each side is reconciled against its own earlier capture
(`SparkReadReconcile`). The pager's name OCR is measurably worse than the screens that precede
it: across the 15-career batch of 2026-08-05/06 all ten pager-side reads of the five reroll
careers disagreed with their earlier captures while all twenty earlier reads were clean, and the
damage was always a lost or corrupted LEADING glyph (`Speed` read as `peed`, `Sprint` as
`print`, `Late Surger` as `ate Surger`). Stars, kinds, row counts and row order agreed every
time. Because the comparison below resolves the blue target by exact name, one lost glyph
demoted a configured target to rank -1 and a career discarded a 17-star rerolled set holding
Speed 2-star and Sprint 2-star for a 9-star original.

The authority split is the safety property. The pager stays the sole authority for side
identity, page navigation and which page is confirmed -- it is the surface the Confirm tap lands
on. The earlier capture may repair CONTENT NAMES ONLY, and only where the two reads corroborate
each other structurally: same transaction, same side, both complete, equal row count and order,
and identical kind and stars at every index. Under those conditions the two reads describe the
same list row for row, so a name difference is by construction a misread on one side. Stat and
aptitude rows (closed vocabularies) are repaired where the earlier name resolves exactly and the
pager name does not. With the spark-name catalog, white and unique rows are repaired where the
earlier name resolves and the pager name lost or misread its first one or two characters or does
not resolve; without it, only where those characters were dropped. Names that both resolve to DIFFERENT valid entries are a contradiction rather than
a repair -- that breaks the same-set premise, so the whole side falls back to the pager read.
One case replaces more than names: a partial pager read whose every row matches the complete
earlier capture in order, kind and stars, with a compatible name, is scored as that earlier
capture (`EARLIER_CAPTURE`); the confirmation dialog is then checked against the earlier rows.
Each side records which read it was scored from (`PAGER_UNCHANGED`,
`PAGER_WITH_STRUCTURAL_NAME_REPAIR`, `EARLIER_CAPTURE`, or `PAGER_ONLY` with the refusal
reason), and every pager page is persisted raw as its own
`pager_original` / `pager_rerolled` corpus record before any repair exists, so a repair can
never hide what the pager actually saw.

The choice itself is `SparkKeepPolicy` (`bot/SparkChooser.kt`): a conservative lexicographic
comparison with no numeric weights. First a 3-star protection vector per side ([target blue,
desired pink, relevant white], where race sparks always count as relevant, skill whites only
when planned, and an unreadable 3-star white protects the ORIGINAL side only), then plain
integer tiers: target-blue stars (with target order breaking ties), matched pinks, uniques,
relevant whites, total stars. A tie keeps the original; a read still incomplete after
reconciliation, on either side, forces keep-original.

What that keep-original then requires is the part two overnight queues got wrong. It used to
demand that the short pager read still match the known set row for row, through the same
exact-match predicate that had just failed to stitch the read, so one transient misread ended
the queue (2026-07-22 at 4 of 8, 2026-08-04 at 3 of 11 with the pager standing on a verified
Original page showing exactly the right set). The rule now separates the two kinds of doubt.
Keeping the Original set is safe no matter how little was read, because it is the set the
career already earned and the 30 TP is spent either way; what would be unsafe is committing a
page whose IDENTITY is unproven, because that commits the rerolled set irreversibly. So an
incomplete evaluation degrades to keeping the Original once the page is identity-verified
(heading and dots on this pass, or a verified pager repaint) and the Confirm control is
actually locatable, and it is recorded as `decidedBy=incomplete_read, certain=false` with both
scan terminations, the retry and rescan counts, the identity evidence, and the row-level
comparison against the known set. That comparison is diagnostics only: `prefixAgreed=false`
is logged, never obeyed. A degraded commit also never falls back to the fixed Confirm
coordinate, since a page the bot could not read is the last place to guess where to press.
Identity failures stay fatal exactly as before. The decision itself is a pure seam
(`SparkSelectionPolicy`) that touches no bitmap and dispatches no gesture.

The pager page is never assumed: heading OCR and
the lit page dot must agree before anything acts on it. Page changes are dispatched as a
horizontal swipe across the pager's central content (`SparkPagerNav`), never as a tap on the
edge chevrons: the 2026-07-20 supervised run aimed two taps at the right chevron's own
measured pixels and the page never moved, while every mid-screen tap in the same minute
landed -- the thin outline is a poor dispatch target, and the floating overlay bubble rides
the same screen edge and can swallow edge taps. The swipe lanes stay clear of both edge
strips, the scrollbar, the header band, and the Confirm band, carry no vertical component
(which would scroll the list instead), and stay a central drag rather than an edge tap. After each swipe the page must re-prove itself from a fresh capture --
heading and dot both naming the target -- with exactly one retry on a provably-unchanged
page and an immediate block on anything unreadable or contradictory; the settle wait is
never proof. The final Confirm is pressed only after the confirmation pill names the chosen
side and the listed rows do not contradict it (one Cancel-and-retry, then a safe stop). A
stop here loses nothing: the game itself keeps the original set available until the final
confirmation.

There are **three** live pill variants on that Confirmation dialog, not two. Besides
`Original Sparks` and `Rerolled Sparks`, the ordinary keep confirmation that every no-reroll
career ends on carries a plain `Sparks` pill. It has its own state, `SPARKS_KEEP_CONFIRMATION`,
because it names no side and none of the winner-header logic applies to it: confirming it is
lossless (there is no second set), so it auto-confirms once a live transaction proves no 30 TP
was committed and the dialog's own list has been read completely -- that read is the kept
record, and it is cross-checked against the original read when one is complete. A plain pill
after a confirmed spend, a side-named pill on a career that never spent, an unreadable dialog
list, or a missing transaction all block instead. The first hardened build knew only the two
side names, classified this dialog as "not provably Original", and stopped a completed live
career with a message claiming the header named the rerolled set; it said `Sparks`.

The whole flow runs inside a `SparkRerollGate` transaction (`bot/SparkRerollGate.kt`),
modeled on the finalization gate but deliberately separate. It is created at the **career
attachment boundary** -- the point in `Game.start()` immediately before the career task is
dispatched -- and nowhere else (source-guarded). That is the first moment a real career is
proven: exactly one of "already on the training menu", "started on a career-end screen", or
"auto-navigation reported reaching the training menu" holds there, and misc tasks (Daily
Races, Team Trials) are excluded because they are not careers. Arming any earlier is wrong:
the queue run loop used to arm it before `Game.start()` ran the cold-start launch navigation,
whose legitimate pass across the game's Home screen then cleared the brand-new transaction as
stale, and a whole live career ran without one (2026-07-19). The Home clear is now phase-aware
as well, which independently defuses the same class of bug and the daily-reset lobby bounce
mid-career: only a post-spend or terminal transaction is destroyed at Home, because a
pre-spend transaction can authorize nothing destructive, while a post-spend one at Home is
genuinely stale. The transaction is token-bound to the exact career
(trainee|scenario|run|nonce), single-spend and single-confirmation by construction,
invalidated by any non-COMPLETE run result, an interrupted navigation, the next career
attachment, and a Home return once it has spent or finished, and stale after 30 minutes.

Spend-decline diagnostics report each prerequisite independently (`SparkSpendDiagnostics`)
with an explicit blocker precedence -- transaction, stats snapshot, scan attempted, scan
complete, layout -- so a log line can never claim a downstream stage failed when it was never
reached. The live decline that exposed the arming defect read "spark rows: unexpected layout,
scan: missing, transaction: missing"; only the last clause was true. A selection screen with no drivable transaction
(process restart, hand-played career) blocks instead of guessing; the one deliberate
asymmetry is a headerless fallback: a confirmation naming the ORIGINAL set with no
transaction falls through to the generic keep-original flow, because confirming the original
can never lose anything. On success the corpus gains the `rerolled` and `kept` sets plus one
`type:"spark_choice"` record (career token, transaction id, both score breakdowns, chosen
side, verified header, read completeness, spend facts); older sparks records keep their
schema untouched.

Live status: implemented against the capture set and fully replay-tested offline, with two
supervised careers behind it. The first (2026-07-19) never reached the chooser -- the
transaction had been destroyed by the launch-Home clear described above -- but proved the
fail-safes. The second (2026-07-20), on the corrected lifecycle, proved the spend path end
to end: the transaction survived the launch's Home pass, the original set was read
completely, the EV gate priced and spent exactly 30 TP through the verified Confirm Reroll
dialog, the rerolled set was read completely, and every dedicated state detected in order.
It then exposed the chevron-tap defect at the pager (two aimed taps, zero page changes) and
blocked exactly as designed: no Confirm, no Cancel, dialog preserved, records correct. That
defect is what the swipe navigation above replaces. Still unproven live: the swipe's actual
page change, winner scoring on live data, the verified-winner Confirm, the confirmation-pill
check, the kept and choice records on a spend career, and the no-spend keep confirmation --
all supervised territory for the next career.

## 16. The Start Persistence Barrier

Applying a preset on Home updates React state immediately (the preset row shows the new
trainee at once) but persists asynchronously: `saveSettings` batches every row through one
serialized SQLite write queue (`database.ts` `executeWithQueue`). Two properties of that path
made a resolved save promise a lie about durability -- the save methods swallow their errors
(catch-and-log, no rethrow), and the queue has no stall ceiling, so after a bot-service
session the writer has been seen to stop making progress. On 2026-07-20 a Super Creek apply's
row write did not land for ~2 minutes; Start read the still-stale Mejiro McQueen rows, the
wrong trainee launched, and the delayed write then flipped the live-read skill objective to
`sparks` mid-career. A plain `await saveSettings()` never caught it: the promise resolved, so
Start proceeded.

The fix has three enforced layers: a persistence barrier, cross-layer identity enforcement,
and a (still partial) run-configuration freeze.

**Layer 1 -- the persistence barrier** (`launchConfig.ts`, pure and dependency-injected). Every
preset apply bumps a monotonic `general.settingsRevision` (`bumpSettingsRevision`). Before
BotService starts, the Home Start path runs `flushAndVerifyLaunchConfig`:

1. **Flush** the pending write, bounded by an 8s timeout. A stall does NOT force-reset the shared
   write queue (the hung operation still owns the native transaction; a ROLLBACK under an
   in-flight statement could interleave a retry's transaction with the old writer). Instead it
   is *fail-closed*: `failStalledWriter` rejects every queued write and marks the writer stalled
   so new writes fail fast, and Start blocks with a retryable error until the writer recovers or
   the app restarts. `executeWithQueue` now rejects queued operations on any failure rather than
   abandoning their promises.
2. **Read back** the persisted rows in ONE atomic snapshot -- `loadSettingsRowsSnapshot`, a
   single `SELECT` returning the raw stored strings. One statement is one consistent SQLite
   snapshot, so a commit landing mid-read-back can never yield a mixed old-trainee/new-objective
   identity: the barrier observes the complete old config (and blocks) or the complete new one
   (and passes).
3. **Verify** the read-back identity against what the UI intends. The identity is the revision,
   the human-legible trainee/scenario/objective/mode/tier, and a stable FNV-1a hash over every
   launch-critical row. Coverage is by CATEGORY (`LAUNCH_CRITICAL_CATEGORIES` = general,
   training, trainingEvent, skills, racing, runQueue), not a hand-kept key list, so a new field
   in any of those categories is hashed automatically. Both sides are normalized through
   `storageForm` (the exact string SQLite persists) so a value held in memory as a parsed object
   and on disk as its JSON string compare equal instead of false-mismatching.

Start launches only on an exact match. Any stall, read failure, or mismatch blocks the launch,
keeps the game untouched, shows a retryable message, and preserves the selected preset -- never
a silent fallback. The Home button reads "Saving preset..." during an apply, and a single-flight
gate (`createSingleFlight`) makes Start re-entrant-safe: a double-press launches once, and a
Stop, preset change, or screen unmount during the barrier await cancels the launch even if
verification then passes. The structured diagnostics (`[SETTINGS] preset_apply_requested` /
`readback_verified`, `[START] launch_barrier_waiting` / `_passed` / `_blocked`) carry the
preset, trainee, revision, and hash. `settingsRevision` is a preset-apply nonce, not a global
settings version -- a manual single-field edit does not bump it; content equality is the hash's
job, and the two together make a stale launch impossible.

**Layer 2 -- cross-layer identity enforcement.** On a passed barrier, React hands the verified
revision and hash to Kotlin (`setVerifiedLaunchIdentity`) and only then calls `StartModule.start()`.
The bot session entry (`onStartEvent`) re-reads `settingsRevision` from SQLite and asks
`LaunchIdentityGate` for a verdict BEFORE it reads any run settings or touches the game: a
MISMATCH (a write landed in the time-of-check to time-of-use window) aborts the session with no
game interaction; PASS proceeds; a session with no handed-over identity (a non-UI entry) warns
and proceeds. The expectation is single-use, so a stale identity cannot validate a later session.
This is an enforced comparison, not a log line.

**Layer 3 -- run configuration, and the remaining live reads.** At the career-attachment boundary
in `Game.start()` (the same point the spark gate arms, gated `!isMiscTask`), `RunConfigSnapshot`
captures the launch-critical identity and logs `[CONFIG_DRIFT] [KOTLIN] loaded_run_config`.
Layers 1 and 2 guarantee that the configuration on disk at launch is exactly what the UI
verified, so the proven delayed-write mixture cannot recur. What is NOT yet done is freezing the
scattered live `SettingsHelper` readers against a mid-career write: `Campaign` reads
`skillSpendObjective` at construction, `AdaptiveSkillPolicy` reads mode/tier live, and
`CareerLaunchNavigator` reads the preferred axes and plan live. A genuine settings edit made
DURING an active career could still change such a live read -- the residual gap. Routing every
run-scoped reader through the immutable `RunConfigSnapshot` (a full frozen envelope) is the
documented follow-up; until then, run settings should not be edited mid-career.

---

## 17. Career Launch: Build-Aware Launch, Smart Borrow, and Recovery

The Support Formation screen's friend-slot borrow and the final Start Career press are the two most
consequential taps in a launch -- a wrong borrow or a wrong career mode cannot be undone without
losing TP. This section covers the production launch machinery that guards both, on top of the
Start Persistence Barrier in section 16.

### 17.1 Build-Aware Launch (opt-in, fails closed)

Behind `runQueue.enableBuildAwareLaunch` (default off; `RunQueueSettings`), a launch borrows and
starts through one transaction (`prepareBuildAwareLaunchToReady` in `CareerLaunchNavigator.kt`)
instead of the legacy borrow path:

1. **Fresh live re-locate.** The transaction opens the Borrow Card picker and re-resolves the
   pushed intent (`outcomes/smart_borrow_intent.json`, read via `SmartBorrowIntent.kt`) against the
   pool actually on screen right now, not whatever pool recommended the intent. A stale, changed,
   or ambiguous card cannot resolve here.
2. **Selection authority.** `canSelectLocatedBorrow` only authorizes a tap when the locator either
   completed a full traversal of the list, or ran out of its bounded scan budget with sufficient
   selection evidence (a known expected limit break on a healthy, non-stalled scan). A stalled
   traversal blocks as `BORROW_LOCATOR_STALLED` before any tap, because a stalled picker's row
   coordinates and limit-break reads are not trustworthy.
3. **Owned-deck integrity anchor.** The active support deck number is read before the borrow touches
   anything, and again after, so a launch cannot silently drift onto a different saved deck.
4. **Pre-tap revalidation and post-selection verification.** See 17.2 and 17.3.
5. **Gated Start Career.** `BuildAwareLaunchGate.canStartCareer` is the only path to the Start
   Career press; it requires the transaction state to be exactly `READY_TO_START_CAREER`. There is
   no legacy fallback -- a blocked transaction rolls any already-committed borrow back through the
   proven Remove path and fails the launch closed, so no career ever starts on an unverified or
   substituted borrow.

### 17.2 Pre-tap revalidation

Once the locator resolves a row, the picker is reopened and the intended card is selected by full
identity (character + title + limit break) with an immediate re-read: the selector re-reads each
row's limit-break pip on the current screen and taps a freshly re-read coordinate, not the
coordinate the locator saw earlier. This is what stops a tap from landing on a stale coordinate or
on a different copy of the same card at a different limit break -- the failure mode of the older
text-only match.

### 17.3 Post-selection verification

After the tap, `borrowPostSelectionValidationGate` checks that the friend slot actually committed
the intended card, that a fresh verifier ran (not a cached one), and that the screen returned to
Support Formation, before the transaction is allowed to proceed toward Start Career. Any gap here
blocks the launch with a named reason rather than assuming the tap landed.

### 17.4 Accessibility-first scroll/recovery, and the optional host companion rung

Scrolling the Borrow Card list during a real launch (`borrowWalker` in `CareerLaunchNavigator.kt`)
always tries Accessibility gesture dispatch first (`recoverGestureDispatch`, the same mechanism
`Game.kt`'s `gestureUtils` getter backs). That getter resolves the Accessibility Service fresh on
every access instead of caching it, so a mid-run service rebind (the emulator periodically drops
and re-grants Accessibility) is picked up immediately rather than dispatching gestures through a
dead instance. Only after that Accessibility budget is exhausted does the walker call `recoverHost`
(`recoverBorrowScrollWithHost`), which runs `executeProductionHostScrollRecovery`
(`ProductionHostScrollRecovery.kt`) for exactly one bounded swipe:

- The host companion is optional. With no companion paired, this rung is simply unavailable and the
  walker's block stands; there is still no legacy fallback.
- The connection is loopback-authenticated: `HostAdbInputTransport.kt` talks to the Windows helper
  over one `adb reverse` mapping, and every request carries the pairing secret.
- The one operation this rung may call is a bounded SWIPE. It cannot select a card, advance a
  launch, run a shell command, or change any setting.
- An `EXECUTED` transport result means only that the fixed ADB command exited successfully -- it is
  never treated as proof that anything moved. The rung takes an Android screen fingerprint before
  and after the swipe and classifies the result as `MOVED`, `NO_EFFECT`, or `UNCERTAIN`
  (`HostScrollRecoveryReport.moved` is `true` only when execution succeeded AND the Android-side
  fingerprint actually changed). Only `MOVED` returns control to the walker for a new locate pass.

The same rung backs the read-only Debug Settings swipe diagnostics (`debug-host-borrow-swipe-test`,
`debug-host-legacy-swipe-test`); see [`tools/host-companion/README.md`](tools/host-companion/README.md)
for pairing and the Windows-side helper.

### 17.5 Normal Career mode verification before Start Career

The Final Confirmation screen defaults to whichever mode (Normal Career or Independent Training)
was last started, so it can open on either tab. `FinalConfirmationModeGate.kt` requires a positive
read of `NORMAL_CAREER_VERIFIED` before the irreversible Start Career press -- "not Independent
Training" is not treated as equivalent to "Normal Career" verified. The mode is read as a pixel
classification (`FinalConfirmationProbes.kt`: the selected tab pill is solid green, the unselected
one near-white; no OCR, no template asset), the same approach as the Event Boost checkbox reader. If
the screen opens on Independent Training, the gate allows exactly one corrective tap to the Normal
Career tab followed by a fresh re-read; any other outcome fails closed rather than asking for a
second correction.
