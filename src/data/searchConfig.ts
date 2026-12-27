/**
 * Static search registry containing all searchable settings items.
 * This is used to pre-populate the search index at app initialization
 * without rendering any components, avoiding the UI freeze caused by
 * the HeadlessRenderer approach.
 *
 * To add a new searchable item, add an entry here with the same `id`
 * as the `searchId` prop on the component. The `page` must match the
 * Stack.Screen name / SearchPageProvider `page` value.
 */

import { SearchOption } from "../context/SearchRegistryContext"

/** All searchable items across all settings pages. */
const searchConfig: SearchOption[] = [
    // ============================================================
    // Settings (SettingsMain)
    // ============================================================
    {
        id: "settings-popup-check",
        title: "Stop on Unexpected Popups",
        description: "Stops the bot when an unexpected popup with a Cancel button is detected (e.g. lack of fans or trophies). You will need to dismiss the popup and restart the bot manually.",
        page: "SettingsMain",
    },
    {
        id: "settings-stop-before-finals",
        title: "Stop before Finals",
        description: "Stops the bot on turn 72 so you can purchase skills before the final races.",
        page: "SettingsMain",
    },
    {
        id: "settings-stop-at-date",
        title: "Stop at Date",
        description: "Stops the bot on one or more specified dates. The bot will stop at the earliest matching date it reaches.",
        page: "SettingsMain",
    },
    {
        id: "settings-crane-game-attempt",
        title: "Enable Crane Game Attempt",
        description: "When enabled, the bot will attempt to complete the crane game, which spends nothing. On by default; turn it off to stop the run when it is detected instead.",
        page: "SettingsMain",
    },
    {
        id: "settings-dating-schedule",
        title: "Enable Support Card Dating Schedule",
        description:
            "Performs a recreation outing on the selected preset's pinned career turns to advance a Group support card's outing chain, holding the final outing for the Pure Passion turn where the preset times it.",
        page: "SettingsMain",
    },
    {
        id: "settings-dating-schedule-preset",
        title: "Dating Schedule Preset",
        description: "Pinned recreation turns for the equipped Group support card (Team Sirius, Heirs to the Throne).",
        page: "SettingsMain",
    },
    {
        id: "settings-dating-catch-up",
        title: "Catch Up Missed Outings",
        description: "If a pinned turn gets pre-empted (e.g. by a race), makes up the outing on the next available turn.",
        page: "SettingsMain",
    },
    {
        id: "settings-enable-settings-display",
        title: "Enable Settings Display in Message Log",
        description: "Shows current bot configuration settings at the top of the message log.",
        page: "SettingsMain",
    },
    {
        id: "settings-enable-message-id-display",
        title: "Enable Message ID Display",
        description: "Shows message IDs in the message log to help with debugging.",
        page: "SettingsMain",
    },
    {
        id: "settings-record-decision-data",
        title: "Record Decision Data",
        description: "Records lightweight decision data each turn, stored only on this device, so a career can be reviewed and improved later. Nothing is uploaded.",
        page: "SettingsMain",
    },
    {
        id: "settings-wait-delay",
        title: "Wait Delay",
        description: "Sets the delay between actions and imaging operations. Lowering this will make the bot run much faster.",
        page: "SettingsMain",
    },
    {
        id: "settings-dialog-wait-delay",
        title: "Dialog Wait Delay",
        description: "Sets the delay between clicking a button that opens a dialog and actually handling the dialog. Lowering this will make the bot run faster at an increased risk of the bot incorrectly handling dialogs that pop up.",
        page: "SettingsMain",
    },
    {
        id: "settings-overlay-button-size",
        title: "Overlay Button Size",
        description: "Sets the size of the floating overlay button in density-independent pixels (dp). Higher values make the button easier to tap.",
        page: "SettingsMain",
    },
    {
        id: "settings-daily-race-multi-race",
        title: "Turn Multi-Race On If Needed",
        description: "Daily Races always run every ticket in one multi-race. When this is on and the game shows Multi-Race off, the bot switches it on. When it is off, the bot leaves the switch alone and skips Daily Races if Multi-Race is off.",
        page: "SettingsMain",
    },
    {
        id: "settings-daily-race-target-race",
        title: "Target Race",
        description: "Which daily race to enter (Moonlight Sho or Jupiter Cup).",
        page: "SettingsMain",
    },
    {
        id: "settings-daily-race-difficulty",
        title: "Target Difficulty",
        description: "Which difficulty tier to race in Daily Races. Very Hard pays the most and costs the same ticket.",
        page: "SettingsMain",
    },
    {
        id: "settings-team-trials-opponent-pick",
        title: "Opponent To Pick",
        description: "Which of the three listed Team Trials opponents to fight. They are listed strongest first, so Bottom is the safest. Random picks one of the three at random each match.",
        page: "SettingsMain",
    },
    {
        id: "settings-team-trials-max-matches",
        title: "Max Matches Per Session",
        description: "Stops Team Trials after this many matches even if Race Points remain.",
        page: "SettingsMain",
    },
    {
        id: "settings-daily-legend-race",
        title: "Race the Daily Legend Race",
        description: "After Daily Races or Team Trials, races the Daily Legend Race once with the free ticket. Never buys a ticket.",
        page: "SettingsMain",
    },
    {
        id: "settings-daily-legend-race-legend",
        title: "Legend To Race",
        description: "Which legend to race while it can still unlock a star, or the first legend in the grid that still can.",
        page: "SettingsMain",
    },
    {
        id: "settings-collect-daily-rewards",
        title: "Collect Missions and Presents",
        description: "After Daily Races, Team Trials or the last career, taps Collect All in the present box and on every Missions tab.",
        page: "SettingsMain",
    },
    {
        id: "settings-club-item-request",
        title: "Make the Club Item Request",
        description: "After Daily Races, Team Trials or the last career, asks Club members for an item. Never donates.",
        page: "SettingsMain",
    },
    {
        id: "settings-club-request-item",
        title: "Item To Request",
        description: "Which shoes or Winner's Sash to ask the Club for, or the Winner's Sash you hold fewest of.",
        page: "SettingsMain",
    },
    {
        id: "settings-buy-daily-sales",
        title: "Buy the Daily Sales",
        description: "After Daily Races, Team Trials or the last career, buys every Daily Sales item for Monies when the Shop shows the Daily badge.",
        page: "SettingsMain",
    },
    {
        id: "settings-management-title",
        title: "Settings Management",
        description: "Import, export or save your settings to a file, and share a bug report.",
        page: "SettingsMain",
    },

    // ============================================================
    // Training Settings
    // ============================================================
    {
        id: "training-settings-profile-selector",
        title: "Profile Selector",
        description: "Profiles constitute only the Training settings and stat targets.",
        page: "TrainingSettings",
    },
    {
        id: "training-blacklist",
        title: "Blacklist",
        description: "Select which stats to exclude from training. These stats will be skipped during training sessions.",
        page: "TrainingSettings",
    },
    {
        id: "training-prioritization",
        title: "Prioritization",
        description: "Select the priority order of the stats. The stats will be trained in the order they are selected. If none are selected, then the default order will be used.",
        page: "TrainingSettings",
    },
    {
        id: "disable-training-on-maxed-stats",
        title: "Disable Training on Maxed Stats",
        description: "When enabled, training will be skipped for stats that have reached their maximum value.",
        page: "TrainingSettings",
    },
    {
        id: "manual-stat-cap",
        title: "Manual Stat Cap",
        description:
            "Floor for the per-stat cap and OCR sanity ceiling. The bot uses the higher of this value and the scenario's own cap (URA 1400; Unity Cup 1300, Wit 1800; Trackblazer 1200, Stamina 1900, Wit 1500) to decide when a stat is maxed and to reject impossible stat reads.",
        page: "TrainingSettings",
    },
    {
        id: "maximum-failure-chance",
        title: "Set Maximum Failure Chance",
        description: "Set the maximum acceptable failure chance for training sessions. Training with higher failure rates will be avoided.",
        page: "TrainingSettings",
    },
    {
        id: "enable-riskier-training",
        title: "Enable Riskier Training",
        description: "When enabled, trainings with high main stat gains will use a separate, higher maximum failure chance threshold.",
        page: "TrainingSettings",
    },
    {
        id: "risky-training-min-stat-gain",
        title: "Minimum Main Stat Gain Threshold",
        description: "When a training's main stat gain meets or exceeds this value, it will be considered for risky training.",
        page: "TrainingSettings",
        parentId: "enable-riskier-training",
    },
    {
        id: "risky-training-max-failure-chance",
        title: "Risky Training Maximum Failure Chance",
        description: "Set the maximum acceptable failure chance for risky training sessions with high main stat gains.",
        page: "TrainingSettings",
        parentId: "enable-riskier-training",
    },
    {
        id: "focus-on-sparks",
        title: "Focus on Sparks",
        description: "Select which stats should receive priority to get to at least 600 to get the best chance to receive 3* sparks.",
        page: "TrainingSettings",
    },
    {
        id: "enable-prioritize-skill-hints",
        title: "Prioritize Skill Hints",
        description:
            "When enabled, the bot picks a training that shows a skill hint if it scores at least 75% as high as the best training that turn, in every year. Hints still respect the failure-chance and energy limits and your training blacklist: a blacklisted stat is never trained even when it shows a hint.",
        page: "TrainingSettings",
    },
    {
        id: "enable-training-level-weighting",
        title: "Weight Score by Training Level",
        description:
            "When enabled (Year 2+), the bot reads each training's level (1-5) via OCR and boosts the score for trainings whose stat sits in the top 3 of your Stat Prioritization list. OCR is skipped during Pre-Debut, Junior, and Summer.",
        page: "TrainingSettings",
    },
    {
        id: "enable-deck-concentration-check",
        title: "Warn on Spread Support Deck",
        description:
            "At career start the bot reads your support-deck composition and logs a [DECK] warning if your build's core stat type has too few cards. Advisory only; the run continues. URA uses the floor, Unity Cup floor-1, Trackblazer skipped.",
        page: "TrainingSettings",
    },
    {
        id: "deck-concentration-card-floor",
        title: "Minimum Core-Type Support Cards",
        description: "Warn if the build's core stat type has fewer than this many support cards. 4 matches the meta 4-5 build-type rainbow-stacking shell.",
        page: "TrainingSettings",
        parentId: "enable-deck-concentration-check",
    },
    {
        id: "must-rest-before-summer",
        title: "Must Rest before Summer",
        description: "Forces the bot to rest during June Late Phase in Classic and Senior Years to ensure enough energy for Summer Training in July.",
        page: "TrainingSettings",
    },
    {
        id: "train-wit-during-finale",
        title: "Train Wit During Finale",
        description: "When enabled, the bot will train Wit during URA finale turns (73, 74, 75) instead of recovering energy or mood, even if the failure chance is high.",
        page: "TrainingSettings",
    },
    {
        id: "enable-rainbow-training-bonus",
        title: "Enable Rainbow Training Bonus",
        description:
            "When enabled (Year 2+), rainbow trainings receive a significant bonus to their score, making them more likely to be selected. This is highly dependent on device configuration and may result in false positives.",
        page: "TrainingSettings",
    },
    {
        id: "prioritize-near-max-friendship",
        title: "Prioritize Near-Max Friendship Bars",
        description:
            "When enabled (Year 2+), trainings without a rainbow get up to a 1.6x score boost based on how full their friendship bars are, anticipating the rainbow they are about to unlock. Always stays below the real rainbow bonus so an actual rainbow wins.",
        page: "TrainingSettings",
    },
    {
        id: "enable-training-analysis-validation",
        title: "Enable Training Analysis Validation",
        description:
            "When enabled, the bot will validate the current selected stat during training analysis. This helps prevent the bot from accidentally training a stat during analysis at the cost of a significant increase in scenario completion time.",
        page: "TrainingSettings",
    },
    {
        id: "enable-yolo-stat-detection",
        title: "Enable YOLO Stat Detection",
        description: "When enabled, the bot will use a custom YOLOv8 model for high-precision stat gain detection. This replaces the standard OCR/Template matching for stat gains.",
        page: "TrainingSettings",
    },
    {
        id: "preferred-distance-override",
        title: "Preferred Distance Override",
        description: "Set the preferred race distance for training targets.",
        page: "TrainingSettings",
    },
    {
        id: "mood-floor",
        title: "Mood Floor",
        description:
            "The mood condition the bot keeps the trainee at or above: Normal, Good, or Great. When her mood drops below the floor, the bot spends a turn on recreation instead of training. Default is Good.",
        page: "TrainingSettings",
    },
    {
        id: "stat-targets-by-distance",
        title: "Stat Targets by Distance",
        description:
            "Set target values for each stat based on race distance. These stat targets are derived from past Champion Meetings. The bot will prioritize training stats that are below these targets.",
        page: "TrainingSettings",
    },

    // ============================================================
    // Training Event Settings
    // ============================================================
    {
        id: "prioritize-energy-options",
        title: "Prioritize Energy Options",
        description:
            "When enabled, the bot strongly prefers training event choices that give energy while the trainee is below 50% energy. Above that, energy is weighed against the other rewards, so a larger stat or skill point gain wins.",
        page: "TrainingEventSettings",
    },
    {
        id: "training-event-option-overrides",
        title: "Training Event Option Overrides",
        description:
            "Force the bot to select a specific option for character or support training events. Search through all available events and select which option to use. This overrides the normal stat prioritization logic.",
        page: "TrainingEventSettings",
    },
    {
        id: "special-event-overrides",
        title: "Special Event Overrides",
        description: "Override the bot's normal stat prioritization for specific training events. These settings bypass the standard weight calculation system.",
        page: "TrainingEventSettings",
    },
    {
        id: "ocr-recognition-settings",
        title: "OCR Recognition Settings",
        description: "Configure settings for detecting and recognizing Training Event titles using OCR. These settings only affect the Training Event recognition process.",
        page: "TrainingEventSettings",
    },
    {
        id: "automatic-ocr-retry-training",
        title: "Enable Automatic OCR Retry for Training Events",
        description: "When enabled, the bot will automatically retry OCR detection if the initial attempt for a training event title fails or has low confidence.",
        page: "TrainingEventSettings",
        parentId: "ocr-recognition-settings",
    },
    {
        id: "ocr-confidence-training",
        title: "OCR Confidence for Training Events",
        description: "The minimum confidence level required for a Training Event title to be considered a match.",
        page: "TrainingEventSettings",
        parentId: "ocr-recognition-settings",
    },
    {
        id: "hide-ocr-comparison-results-training",
        title: "Hide OCR String Comparison Results",
        description: "If enabled, the bot will suppress detailed logging of individual string similarity scores during training event detection to keep the logs cleaner.",
        page: "TrainingEventSettings",
        parentId: "ocr-recognition-settings",
    },

    // ============================================================
    // OCR Settings
    // ============================================================
    {
        id: "ocr-threshold",
        title: "OCR Threshold",
        description:
            "Adjust the threshold for OCR text detection. Higher values make text detection more strict, lower values make it more lenient. Note: This setting does not affect high-precision features like Stat Detection or Training Failure Chance detection.",
        page: "DebugSettings",
    },

    // ============================================================
    // Racing Settings
    // ============================================================
    {
        id: "enable-farming-fans",
        title: "Enable Farming Fans",
        description: "When enabled, the bot will start running extra races to gain fans.",
        page: "RacingSettings",
    },
    {
        id: "days-to-run-extra-races",
        title: "Days to Run Extra Races",
        description: "Controls when extra races can be run using modulo arithmetic.",
        page: "RacingSettings",
    },
    {
        id: "ignore-consecutive-race-warning",
        title: "Ignore Consecutive Race Warning",
        description: "When enabled, the bot will ignore the warning popup about consecutive races and continue racing.",
        page: "RacingSettings",
    },
    {
        id: "ignore-low-energy-racing-block",
        title: "Ignore Low Energy Racing Block",
        description: "When enabled, the Trackblazer bot will not block racing when energy is critically low with consecutive races.",
        page: "RacingSettings",
    },
    {
        id: "disable-race-retries",
        title: "Disable Race Retries",
        description: "When enabled, the bot does not retry lost races, and it stops when a mandatory race fails.",
        page: "RacingSettings",
    },
    {
        id: "enable-free-race-retry",
        title: "Allow Daily Free Race Retry",
        description: "When enabled, the bot retries a failed mandatory race, or a lost G1, G2 or G3 race once, only if the daily free race retry is available.",
        page: "RacingSettings",
        parentId: "disable-race-retries",
    },
    {
        id: "alarm-clock-policy",
        title: "Alarm Clock Carat Policy",
        description:
            "When a race retry has no free retry or Alarm Clock left, the game offers to buy an Alarm Clock for 10 carats. This decides whether the bot buys one: never, only for a lost career goal race, or by the race's grade.",
        page: "RacingSettings",
    },
    {
        id: "enable-complete-career-on-failure",
        title: "Complete Career on Failure",
        description:
            "Only applies when Disable Race Retries is on. When enabled, a failed mandatory race ends the career and the bot goes on to the career completion screen instead of stopping at the Try Again dialog. With race retries on, the bot always does this once its retries run out.",
        page: "RacingSettings",
        parentId: "disable-race-retries",
    },
    {
        id: "enable-stop-on-mandatory-races",
        title: "Stop on Mandatory Races",
        description: "When enabled, the bot will automatically stop when it encounters a mandatory race, allowing you to manually handle them.",
        page: "RacingSettings",
    },
    {
        id: "junior-year-race-strategy",
        title: "Junior Year Race Strategy",
        description: "The race strategy to use for all races during Junior Year.",
        page: "RacingSettings",
    },
    {
        id: "original-race-strategy",
        title: "Original Race Strategy",
        description: "The race strategy to reset to after Junior Year. The bot will use this strategy for races in Year 2 and beyond.",
        page: "RacingSettings",
    },
    {
        id: "enable-force-racing",
        title: "Force Racing",
        description: "When enabled, the bot will skip all training, rest, and mood recovery activities and focus exclusively on racing every day.",
        page: "RacingSettings",
    },
    {
        id: "enable-user-in-game-race-agenda",
        title: "Enable User In-Game Race Agenda",
        description:
            "When enabled, the bot will load your selected in-game race agenda instead of using the racing plan settings. Note that this will disable the farming fans and racing plan settings.",
        page: "RacingSettings",
    },
    {
        id: "user-in-game-race-agenda",
        title: "Select User In-Game Race Agenda",
        description: "The in-game race agenda to use when 'Enable User In-Game Race Agenda' is enabled.",
        page: "RacingSettings",
        parentId: "enable-user-in-game-race-agenda",
    },
    {
        id: "custom-agenda-title",
        title: "Custom Agenda Title",
        description: "If you renamed your agenda in-game, enter the custom title here. Leave blank to use the selected agenda name above.",
        page: "RacingSettings",
        parentId: "enable-user-in-game-race-agenda",
    },
    {
        id: "limit-races-to-in-game-agenda",
        title: "Limit Extra Races to Agenda",
        description:
            "When enabled, the bot will override the racing behavior of any scenario such that it will not run any extra races except for the ones scheduled by the selected user's in-game racing agenda.",
        page: "RacingSettings",
        parentId: "enable-user-in-game-race-agenda",
    },
    {
        id: "skip-summer-training-for-agenda",
        title: "Skip Summer Training for Agenda",
        description:
            "When enabled, the bot will perform scheduled races from the in-game racing agenda during Summer instead of prioritizing Summer training. Note that this requires 'Enable User In-Game Race Agenda' to be enabled.",
        page: "RacingSettings",
        parentId: "enable-user-in-game-race-agenda",
    },
    {
        id: "preferred-terrain",
        title: "Preferred Terrain",
        description:
            "Prefer Turf or Dirt when picking extra and fan races. Standard racing and fan emergencies choose matching races first and fall back to an off-surface race only if none match and the trainee has B+ aptitude on that surface (Force Racing overrides the lock if nothing else matches). Racing Plan skips racing on a check turn if no race matches the filters; once on the race screen (or in a fan emergency), it prefers matching terrain and falls back to B+ aptitude-qualified races when none match.",
        page: "RacingSettings",
    },
    {
        id: "preferred-race-distances",
        title: "Preferred Race Distances",
        description:
            "Prefer specific race distances for extra and fan races. Standard racing chooses matching distances first, skips off-distance voluntary races when none match, and falls back for required fan or trophy goals, goal race points requirements, fan emergencies, or Force Racing. Racing Plan skips racing on a check turn if no race matches the filters; once on the race screen, it prefers matching distances and falls back to B+ aptitude-qualified races when none match (and in fan emergencies).",
        page: "RacingSettings",
    },

    // ============================================================
    // Racing Plan Settings
    // ============================================================
    {
        id: "enable-racing-plan",
        title: "Enable Racing Plan (Beta)",
        description: "When enabled, the bot will use smart race planning to optimize race selection.",
        page: "RacingPlanSettings",
    },
    {
        id: "enable-mandatory-racing-plan",
        title: "Treat Planned Races as Mandatory",
        description:
            "When enabled, the bot will prioritize the specific planned race that matches the current turn number, bypassing opportunity cost analysis. Note that it will only run the races if the racer's aptitudes are double predictions (both terrain and distance must be B or greater).",
        page: "RacingPlanSettings",
        parentId: "enable-racing-plan",
    },
    {
        id: "minimum-fans-threshold",
        title: "Minimum Fans Threshold",
        description: "Bot will prioritize races with at least this many fans.",
        page: "RacingPlanSettings",
        parentId: "enable-racing-plan",
    },
    {
        id: "look-ahead-days",
        title: "Look-Ahead Days",
        description: "Number of days to look ahead when making smart racing decisions.",
        page: "RacingPlanSettings",
        parentId: "enable-racing-plan",
    },
    {
        id: "smart-racing-check-interval",
        title: "Smart Racing Check Interval",
        description: "Interval in seconds between smart racing checks.",
        page: "RacingPlanSettings",
        parentId: "enable-racing-plan",
    },
    {
        id: "minimum-quality-threshold",
        title: "Minimum Quality Threshold",
        description:
            'The core "Quality Floor" for a race today. If the best race available right now scores below this value, the bot will choose to wait for a future opportunity instead (even if the future looks worse).',
        page: "RacingPlanSettings",
        parentId: "enable-racing-plan",
    },
    {
        id: "time-decay-factor",
        title: "Time Decay Factor",
        description: 'A multiplier applied to future race scores to account for the risk of waiting. Lower values make the bot more "impatient" by discounting future rewards more heavily.',
        page: "RacingPlanSettings",
        parentId: "enable-racing-plan",
    },
    {
        id: "improvement-threshold",
        title: "Improvement Threshold",
        description: 'The "Surplus Value" required to justify waiting. The bot will only wait if a discounted future race scores at least this many points higher than the best race today.',
        page: "RacingPlanSettings",
        parentId: "enable-racing-plan",
    },
    {
        id: "preferred-race-grades",
        title: "Preferred Race Grades",
        description: "Select which race grades the bot should prioritize.",
        page: "RacingPlanSettings",
        parentId: "enable-racing-plan",
    },
    {
        id: "planned-races",
        title: "Planned Races",
        description: "Select which races the bot should prioritize using opportunity cost analysis.",
        page: "RacingPlanSettings",
        parentId: "enable-racing-plan",
    },

    // ============================================================
    // Skill Settings
    // ============================================================
    {
        id: "skill-spend-mode",
        title: "Skill Spend Mode",
        description: "Manual uses the configured Skill Point threshold (the current behavior). Adaptive derives the mid-career threshold from your account-strength tier instead.",
        page: "SkillSettings",
    },
    {
        id: "account-strength",
        title: "Account Strength",
        description: "How developed the account's supports and roster are, for Adaptive skill spending: Auto, New, Developing, Established, or Endgame. Support quality matters more than Team Rank.",
        page: "SkillSettings",
        parentId: "skill-spend-mode",
    },
    {
        id: "skill-point-check",
        title: "Spend Skill Points",
        description: "When the bot spends skill points mid-career: a preset (0 / 350 / 700 / 1200 SP), a custom threshold, or Career end to save them all for the Pre-Finals and end-of-career buys.",
        page: "SkillSettings",
    },
    {
        id: "skill-plan-running-style",
        title: "Running Style for Skills",
        description: "Dictates which skills are considered for purchase based on the preferred running style.",
        page: "SkillSettings",
    },
    {
        id: "preferred-track-surface",
        title: "Track Surface for Skills",
        description: "Controls which track-surface skills can be bought (Auto matches the trainee's dominant surface).",
        page: "SkillSettings",
    },
    {
        id: "preferred-track-distance",
        title: "Track Distance for Skills",
        description: "Dictates which skills are considered for purchase based on the track distance.",
        page: "SkillSettings",
    },
    {
        id: "preferred-course-rotation",
        title: "Turn Direction (Course Filter)",
        description: "Filters right-handed vs. left-handed skills based on the target racecourse direction.",
        page: "SkillSettings",
    },
    {
        id: "preferred-season",
        title: "Season (Course Filter)",
        description: "Filters season-specific skills (Spring, Summer, Fall, or Winter) for target events.",
        page: "SkillSettings",
    },
    {
        id: "preferred-ground-condition",
        title: "Track Condition (Course Filter)",
        description: "Filters Firm vs. Good/Soft/Heavy track-condition skills for target events.",
        page: "SkillSettings",
    },
    {
        id: "preferred-weather",
        title: "Weather (Course Filter)",
        description: "Filters Sunny, Cloudy, Rainy, or Snowy weather skills for target events.",
        page: "SkillSettings",
    },
    {
        id: "preferred-distance-standard",
        title: "Standard Distance (Course Filter)",
        description: "Filters Standard (400m multiples) vs. Non-Standard distance skills.",
        page: "SkillSettings",
    },
    {
        id: "preferred-track-id",
        title: "Racecourse (Course Filter)",
        description: "Filters racecourse-specific skills (Kyoto, Nakayama, Tokyo, Hanshin, etc.).",
        page: "SkillSettings",
    },
    {
        id: "skip-double-circle-upgrades",
        title: "Skip ◎ Skill Upgrades",
        description: "Buy only the ○ version of a skill and skip its ◎ upgrade, spreading the same skill points across more distinct skills.",
        page: "SkillSettings",
    },
    {
        id: "career-end-buy-any-skill",
        title: "Buy Any Skill at Career End",
        description: "With the Rank objective, spend the career's last skill points on the skills that add the most to the rating, even ones the trainee's running style or track surface can never use.",
        page: "SkillSettings",
    },

    // ============================================================
    // Skill Plan Settings - Skill Point Check
    // ============================================================
    {
        id: "enable-skill-plan-skillPointCheck",
        title: "Enable Skill Point Check Plan (Beta)",
        description: "When enabled, the bot will attempt to purchase skills based on the following configuration.",
        page: "SkillPlanSettingsSkillPointCheck",
    },
    {
        id: "enable-buy-inherited-unique-skills-SkillPlanSettingsSkillPointCheck",
        title: "Purchase All Inherited Unique Skills",
        description: "When enabled, the bot will attempt to purchase all inherited unique skills regardless of their evaluated rating or community tier list rating.",
        page: "SkillPlanSettingsSkillPointCheck",
        parentId: "enable-skill-plan-skillPointCheck",
    },
    {
        id: "enable-buy-negative-skills-SkillPlanSettingsSkillPointCheck",
        title: "Purchase All Negative Skills",
        description: "When enabled, the bot will attempt to purchase all negative skills (i.e. Firm Conditions ×).",
        page: "SkillPlanSettingsSkillPointCheck",
        parentId: "enable-skill-plan-skillPointCheck",
    },
    {
        id: "buy-ready-to-evolve-SkillPlanSettingsSkillPointCheck",
        title: "Buy Skills That Are Ready to Evolve",
        description: 'Buy gold skills marked "Ready to evolve!" before other skills, so they can evolve when the career ends.',
        page: "SkillPlanSettingsSkillPointCheck",
        parentId: "enable-skill-plan-skillPointCheck",
    },
    {
        id: "show-selected-skills-SkillPlanSettingsSkillPointCheck",
        title: "Show Only Selected Skills",
        description: "Filters the Planned Skills list below to show only the skills currently added to this plan.",
        page: "SkillPlanSettingsSkillPointCheck",
        parentId: "enable-skill-plan-skillPointCheck",
    },

    // ============================================================
    // Skill Plan Settings - Pre-Finals
    // ============================================================
    {
        id: "enable-skill-plan-preFinals",
        title: "Enable Pre-Finals Plan (Beta)",
        description: "When enabled, the bot will attempt to purchase skills based on the following configuration.",
        page: "SkillPlanSettingsPreFinals",
    },
    {
        id: "enable-buy-inherited-unique-skills-SkillPlanSettingsPreFinals",
        title: "Purchase All Inherited Unique Skills",
        description: "When enabled, the bot will attempt to purchase all inherited unique skills regardless of their evaluated rating or community tier list rating.",
        page: "SkillPlanSettingsPreFinals",
        parentId: "enable-skill-plan-preFinals",
    },
    {
        id: "enable-buy-negative-skills-SkillPlanSettingsPreFinals",
        title: "Purchase All Negative Skills",
        description: "When enabled, the bot will attempt to purchase all negative skills (i.e. Firm Conditions ×).",
        page: "SkillPlanSettingsPreFinals",
        parentId: "enable-skill-plan-preFinals",
    },
    {
        id: "buy-ready-to-evolve-SkillPlanSettingsPreFinals",
        title: "Buy Skills That Are Ready to Evolve",
        description: 'Buy gold skills marked "Ready to evolve!" before other skills, so they can evolve when the career ends.',
        page: "SkillPlanSettingsPreFinals",
        parentId: "enable-skill-plan-preFinals",
    },
    {
        id: "show-selected-skills-SkillPlanSettingsPreFinals",
        title: "Show Only Selected Skills",
        description: "Filters the Planned Skills list below to show only the skills currently added to this plan.",
        page: "SkillPlanSettingsPreFinals",
        parentId: "enable-skill-plan-preFinals",
    },

    // ============================================================
    // Skill Plan Settings - Career Complete
    // ============================================================
    {
        id: "enable-skill-plan-careerComplete",
        title: "Enable Career Complete Plan (Beta)",
        description: "When enabled, the bot will attempt to purchase skills based on the following configuration.",
        page: "SkillPlanSettingsCareerComplete",
    },
    {
        id: "enable-buy-inherited-unique-skills-SkillPlanSettingsCareerComplete",
        title: "Purchase All Inherited Unique Skills",
        description: "When enabled, the bot will attempt to purchase all inherited unique skills regardless of their evaluated rating or community tier list rating.",
        page: "SkillPlanSettingsCareerComplete",
        parentId: "enable-skill-plan-careerComplete",
    },
    {
        id: "enable-buy-negative-skills-SkillPlanSettingsCareerComplete",
        title: "Purchase All Negative Skills",
        description: "When enabled, the bot will attempt to purchase all negative skills (i.e. Firm Conditions ×).",
        page: "SkillPlanSettingsCareerComplete",
        parentId: "enable-skill-plan-careerComplete",
    },
    {
        id: "buy-ready-to-evolve-SkillPlanSettingsCareerComplete",
        title: "Buy Skills That Are Ready to Evolve",
        description: 'Buy gold skills marked "Ready to evolve!" before other skills, so they can evolve when the career ends.',
        page: "SkillPlanSettingsCareerComplete",
        parentId: "enable-skill-plan-careerComplete",
    },
    {
        id: "show-selected-skills-SkillPlanSettingsCareerComplete",
        title: "Show Only Selected Skills",
        description: "Filters the Planned Skills list below to show only the skills currently added to this plan.",
        page: "SkillPlanSettingsCareerComplete",
        parentId: "enable-skill-plan-careerComplete",
    },

    // ============================================================
    // Scenario Overrides Settings
    // ============================================================
    {
        id: "grand-concert-quick-mode",
        title: "Quick Mode",
        description: "Which option the bot picks on the Quick Mode Settings dialog when a career starts (applies across all scenarios).",
        page: "ScenarioOverridesSettings",
    },
    {
        id: "trackblazer-consecutive-races-limit",
        title: "Trackblazer Consecutive Races Limit",
        description: "Sets the maximum number of consecutive races the bot is allowed to run in the Trackblazer scenario before stopping.",
        page: "ScenarioOverridesSettings",
    },
    {
        id: "trackblazer-energy-threshold",
        title: "Trackblazer Energy Threshold",
        description: "Sets the energy threshold below which the bot will use energy recovery items in the Trackblazer scenario.",
        page: "ScenarioOverridesSettings",
    },
    {
        id: "trackblazer-shop-check-grades",
        title: "Trackblazer Shop Check Grades",
        description: "Select which race grades should trigger a shop check after the race in the Trackblazer scenario.",
        page: "ScenarioOverridesSettings",
    },
    {
        id: "trackblazer-min-stat-gain-for-charm",
        title: "Trackblazer Min Main Stat Gain for Good-Luck Charm",
        description: "Sets the minimum main stat gain required to justify using a Good-Luck Charm during training in the Trackblazer scenario.",
        page: "ScenarioOverridesSettings",
    },
    {
        id: "trackblazer-low-main-stat-gain-item-floor",
        title: "Trackblazer Low Main Stat Gain Item Floor",
        description:
            "When mood is BAD or AWFUL, refuse to use Reset Whistle, Good-Luck Charm, or Megaphone if main-stat gain is below this floor. Prevents wasting items on structurally low-return turns where the mood multiplier caps the stat gains.",
        page: "ScenarioOverridesSettings",
    },
    {
        id: "trackblazer-skip-empowering-megaphone-below-gain",
        title: "Trackblazer Skip Empowering Megaphone Below Main Stat Gain",
        description:
            "Hold the Empowering Megaphone (+60% for 2 turns) unless the selected training's main-stat gain meets this threshold. 0 = always allowed. Reserve the strongest tier for high-gain turns like summer camp.",
        page: "ScenarioOverridesSettings",
    },
    {
        id: "trackblazer-skip-motivating-megaphone-below-gain",
        title: "Trackblazer Skip Motivating Megaphone Below Main Stat Gain",
        description:
            "Hold the Motivating Megaphone (+40% for 3 turns) unless the selected training's main-stat gain meets this threshold. 0 = always allowed. A blocked higher tier falls through to a lower one.",
        page: "ScenarioOverridesSettings",
    },
    {
        id: "trackblazer-skip-coaching-megaphone-below-gain",
        title: "Trackblazer Skip Coaching Megaphone Below Main Stat Gain",
        description:
            "Hold the Coaching Megaphone (+20% for 4 turns) unless the selected training's main-stat gain meets this threshold. 0 = always allowed. Leave low for an opening-burst style, or raise it to conserve coins for the summer shop.",
        page: "ScenarioOverridesSettings",
    },
    {
        id: "trackblazer-whistle-forces-training",
        title: "Trackblazer Reset Whistle Forces Training",
        description:
            "Whether or not using a Reset Whistle means it can ignore the failure chance thresholds in the Training Settings page. If enabled, the bot will pick the best available training after usage even if it's risky.",
        page: "ScenarioOverridesSettings",
    },
    {
        id: "trackblazer-enable-irregular-training",
        title: "Trackblazer Enable Irregular Training",
        description: "When enabled, the bot will check for highly profitable training sessions before opting for extra races.",
        page: "ScenarioOverridesSettings",
    },
    {
        id: "trackblazer-irregular-training-min-stat-gain",
        title: "Trackblazer Irregular Training Minimum Stat Gain",
        description: "Sets the minimum main stat gain required to skip racing and perform Irregular Training instead.",
        page: "ScenarioOverridesSettings",
    },
    {
        id: "trackblazer-excluded-items",
        title: "Trackblazer Items to Exclude from Shop",
        description: "Select items that the bot will never purchase from the shop in the Trackblazer scenario.",
        page: "ScenarioOverridesSettings",
    },
    {
        id: "trackblazer-shop-check-frequency",
        title: "Trackblazer Shop Check Frequency",
        description: "Sets the frequency of shop checks after races in the Trackblazer scenario. 1 = every race, 2 = 1 day after, 3 = 2 days after, etc.",
        page: "ScenarioOverridesSettings",
    },

    // ============================================================
    // Debug Settings
    // ============================================================
    {
        id: "enable-debug-mode",
        title: "Enable Debug Mode",
        description: "Allows debugging messages in the log and test images to be created in the /temp/ folder.",
        page: "DebugSettings",
    },
    {
        id: "template-match-confidence",
        title: "Adjust Confidence for Template Matching",
        description:
            "Sets the minimum confidence level for template matching with 1080p as the baseline. Consider lowering this to something like 0.7 or 70% at lower resolutions. Making it too low will cause the bot to match on too many things as false positives.",
        page: "DebugSettings",
    },
    {
        id: "template-match-custom-scale",
        title: "Set the Custom Image Scale for Template Matching",
        description:
            "Manually set the scale to do template matching. The Basic Template Matching Test can help find your recommended scale. Making it too low or too high will cause the bot to match on too little or too many things as false positives.",
        page: "DebugSettings",
    },
    {
        id: "enable-screen-recording",
        title: "Enable Screen Recording",
        description:
            "Records the screen while the bot is running. The mp4 file will be saved to the /recordings folder of the app's data directory. Note that performance and battery life may be impacted while recording.",
        page: "DebugSettings",
    },
    {
        id: "recording-bit-rate",
        title: "Recording Quality (Bit Rate)",
        description: "Sets the video bit rate for screen recording. Higher values produce better quality but larger file sizes.",
        page: "DebugSettings",
        parentId: "enable-screen-recording",
    },
    {
        id: "recording-frame-rate",
        title: "Recording Frame Rate",
        description: "Sets the frame rate for screen recording.",
        page: "DebugSettings",
        parentId: "enable-screen-recording",
    },
    {
        id: "recording-resolution-scale",
        title: "Recording Resolution Scale",
        description: "Scales the recording resolution. Lower values produce smaller file sizes but lower quality. 1.0 = full resolution, 0.5 = half resolution.",
        page: "DebugSettings",
        parentId: "enable-screen-recording",
    },
    {
        id: "settings-enable-remote-log-viewer",
        title: "Enable Remote Log Viewer",
        description:
            "Starts a dashboard and log viewer on this device when the bot runs, to watch your queue from your PC. It can be opened only on this device, or on a computer connected to it over ADB. On Windows with MuMu, download the Open Dashboard zip from the latest release and double-click open-dashboard.cmd; otherwise run the adb forward command shown on this page, then open the localhost address in your browser.",
        page: "DebugSettings",
    },
    {
        id: "settings-remote-log-viewer-port",
        title: "Remote Log Viewer Port",
        description: "Port number for the log stream server. Change only if the default conflicts with another service.",
        page: "DebugSettings",
        parentId: "settings-enable-remote-log-viewer",
    },
    {
        id: "debug-tesseract-reinit",
        title: "Re-create Tesseract Every Few Turns",
        description: "Memory test, off by default. Re-creates the Tesseract text readers between career turns to check whether they keep growing in memory over a long queue.",
        page: "DebugSettings",
    },
    {
        id: "debug-tesseract-reinit-turns",
        title: "Turns Between Tesseract Re-creations",
        description: "How many career turns pass between two Tesseract re-creations.",
        page: "DebugSettings",
        parentId: "debug-tesseract-reinit",
    },
    {
        id: "debug-accessibility-service-check",
        title: "Accessibility Service Check",
        description: "The Accessibility Service allows the bot to perform clicks and gestures on your behalf. Check the current registration and initialization status here.",
        page: "DebugSettings",
    },
    {
        id: "host-input-mode",
        title: "Input Mode",
        description:
            "Keeps normal operation accessibility-only, or enables the optional paired Windows helper for the bounded host swipe diagnostics and as a last-resort list-scroll recovery after Accessibility fails during a normal launch.",
        page: "DebugSettings",
    },
    {
        id: "host-input-pairing-code",
        title: "Host Input Pairing Code",
        description: "Stores the secret pairing code printed after the Windows helper validates one ADB target.",
        page: "DebugSettings",
    },
    {
        id: "debug-stop-before-borrow-tap",
        title: "Stop Before Borrow Tap",
        description: "Stops a normal launch after a fresh Borrow Card row is accepted and before it is tapped. Off by default.",
        page: "DebugSettings",
    },
    {
        id: "debug-stop-after-borrow-selection-verified",
        title: "Stop After Borrow Selection Verification",
        description: "Stops after a real Borrow selection is freshly verified as committed and before Start Career. Off by default.",
        page: "DebugSettings",
    },
    {
        id: "debug-swallow-borrow-accessibility-scroll",
        title: "Swallow Borrow Accessibility Scroll",
        description: "Validation-only fault that suppresses production Borrow-list Accessibility swipes without enabling host input. Off by default.",
        page: "DebugSettings",
    },
    {
        id: "debug-inject-build-aware-borrow-mid-list-stall",
        title: "Inject Build-Aware Borrow Mid-List Stall",
        description: "Validation-only fault that injects one deterministic mid-list Accessibility dead-dispatch into the build-aware Smart Borrow locate walker to exercise the recovery ladder and host-recovery rung. Off by default.",
        page: "DebugSettings",
    },
    {
        id: "debug-host-borrow-swipe-test",
        title: "Start Host Borrow List Swipe Test",
        description: "Sends one bounded host swipe only from a recognized Borrow Card list, verifies movement from a fresh Android capture, and stops without selecting anything.",
        page: "DebugSettings",
    },
    {
        id: "debug-host-legacy-swipe-test",
        title: "Start Host Legacy Sparks Swipe Test",
        description: "Sends one bounded host swipe only from a recognized Legacy Sparks list, verifies movement from a fresh Android capture, and stops without continuing the launch.",
        page: "DebugSettings",
    },
    {
        id: "debug-template-matching-test",
        title: "Start Basic Template Matching Test",
        description:
            "Disables normal bot operations and starts the template match test. Only on the Home screen and will check if it can find certain essential buttons on the screen. It will also output what scale it had the most success with.",
        page: "DebugSettings",
    },
    {
        id: "debug-single-training-ocr-test",
        title: "Start Single Training OCR Test",
        description:
            "Disables normal bot operations and starts the single training OCR test. Only on the Training screen and tests the current training on display for stat gains and failure chances.",
        page: "DebugSettings",
    },
    {
        id: "debug-comprehensive-training-ocr-test",
        title: "Start Comprehensive Training OCR Test",
        description: "Disables normal bot operations and starts the comprehensive training OCR test. Only on the Training screen and tests all 5 trainings for their stat gains and failure chances.",
        page: "DebugSettings",
    },
    {
        id: "debug-race-list-detection-test",
        title: "Start Race List Detection Test",
        description:
            "Disables normal bot operations and starts the Race List detection test. Only on the Race List screen and tests detecting the races with double star predictions currently on display.",
        page: "DebugSettings",
    },
    {
        id: "debug-main-screen-update-test",
        title: "Start Main Screen Update Test",
        description: "Disables normal bot operations and starts the Main Screen update test. This test will go through all Main Screen updates and then print the Trainee information.",
        page: "DebugSettings",
    },
    {
        id: "debug-skill-list-buy-test",
        title: "Start Skill List Buy Test",
        description:
            "Processes the list of skills in the Skills screen, reads all skills in the list, logs a summary and then logs another summary of which skills it will buy to bring down the current Skill Points as close to zero as possible and then it will stop there without actually doing the buying.",
        page: "DebugSettings",
    },
    {
        id: "debug-scrollbar-detection-test",
        title: "Start Scrollbar Detection Test",
        description:
            "Disables normal bot operations and starts the Scrollbar detection test. Detects the scrollbar on the current screen and attempts to scroll it up and down to verify functionality.",
        page: "DebugSettings",
    },
    {
        id: "debug-rainbow-detection-test",
        title: "Start Rainbow Detection Test",
        description:
            "Disables normal bot operations and starts the Rainbow detection test. Run it while the game shows the Training screen: it detects the rainbow glow ring on each support face circle, logs the per-support hue metrics and the derived rainbow count, and saves an annotated crop for calibration.",
        page: "DebugSettings",
    },
    {
        id: "debug-veteran-roster-read-test",
        title: "Start Veteran Roster Read Test",
        description:
            "Disables normal bot operations and starts the read-only Veteran Roster calibration test. Park the game on the Veteran Roster list or an open Umamusume Details dialog: it logs every field it can read (name, outfit, rank, Rating, stats, aptitudes, Career Info block) without tapping, swiping, or changing tabs.",
        page: "DebugSettings",
    },
    {
        id: "debug-veteran-roster-scan-test",
        title: "Start Veteran Roster Scan",
        description:
            "Disables normal bot operations and enumerates the whole Veteran roster read-only. Park the game on the Veteran Roster list with Filters: OFF: it opens the first card and walks the roster with the detail dialog's next chevron, recording each Veteran's identity fields. Nothing is transferred, favorited, or edited.",
        page: "DebugSettings",
    },
    {
        id: "veteran-roster-scan-limit",
        title: "Veteran Roster Scan Limit",
        description: "How many Veterans the read-only roster scan reads before it stops. Set 0 to walk the entire roster.",
        page: "DebugSettings",
    },
    {
        id: "veteran-roster-scan-evidence",
        title: "Veteran Roster Scan Evidence",
        description:
            "Saves a small PNG crop of every Veteran roster field that could not be read, alongside the scan file, so an unreadable stat or outfit can be diagnosed without scanning the roster again. Fields that read cleanly save nothing.",
        page: "DebugSettings",
    },
    {
        id: "debug-veteran-inspiration-read-test",
        title: "Start Veteran Inspiration Read Test",
        description:
            "Disables normal bot operations and reads one Veteran's Inspiration panel read-only. Park the game on an open Umamusume Details dialog: it selects the Inspiration tab, scrolls the Sparks and Legacy Origin list, and logs every factor name, colour and star count. Nothing is tapped or saved.",
        page: "DebugSettings",
    },
    {
        id: "debug-veteran-inspiration-scan-test",
        title: "Start Veteran Inspiration Capture",
        description:
            "Disables normal bot operations and records each Veteran's inherited factors read-only. Park the game on the Veteran Roster list with Filters: OFF: it walks the roster with the detail dialog's next chevron and captures every Veteran's own Sparks plus both Legacy Origin ancestors. Nothing is transferred, favorited, or edited.",
        page: "DebugSettings",
    },
    {
        id: "veteran-inspiration-scan-limit",
        title: "Veteran Inspiration Capture Limit",
        description: "How many Veterans the read-only Inspiration capture reads before it stops. Set 0 to walk the entire roster.",
        page: "DebugSettings",
    },
    {
        id: "veteran-inspiration-scan-start-index",
        title: "Veteran Inspiration Capture Start Index",
        description: "Resumes a stopped Inspiration capture: the walk advances past this many Veterans before it starts capturing, so a long crawl can continue after an interruption. Set 0 to start from the first Veteran.",
        page: "DebugSettings",
    },
    {
        id: "debug-veteran-protection-scan-test",
        title: "Start Veteran Protection Probe",
        description:
            "Disables normal bot operations and checks which Veterans are protected from release read-only. Park the game on the Veteran Roster list with Filters: OFF: it opens Display Settings > Filter and reads whether any Veteran is favorited or has a memo using the game's greyed-out Apply button, without applying a filter, then leaves through Cancel. Nothing is transferred, favorited, memoed, or edited.",
        page: "DebugSettings",
    },
    {
        id: "debug-game-restart-test",
        title: "Start Game Restart Test",
        description:
            "Disables normal bot operations and checks the stuck-game restart on a healthy game: checks that the bot's own taps reach a small window of its own, then sends the game Home, asks Android to close it, launches it fresh and waits for its title screen. Closes the game once and taps nothing in it; a career in progress resumes on the next normal start.",
        page: "DebugSettings",
    },
    {
        id: "debug-trackblazer-race-selection-test",
        title: "Start Trackblazer Race Selection Test",
        description:
            "Disables normal bot operations and starts the Trackblazer race selection test. Navigates to the Race List if on the Main Screen and identifies the best race to run, including Rivals.",
        page: "DebugSettings",
    },
    {
        id: "debug-trackblazer-inventory-sync-test",
        title: "Start Trackblazer Inventory Sync Test",
        description:
            "Disables normal bot operations and starts the Trackblazer inventory sync test. Opens the Training Items dialog if on the Main Screen and logs inventory contents and quick-use intentions.",
        page: "DebugSettings",
    },
    {
        id: "debug-trackblazer-buy-items-test",
        title: "Start Trackblazer Buy Items Test",
        description:
            "Disables normal bot operations and starts the Trackblazer buy items test. Opens the Shop if on the Main Screen and logs shop contents and purchase intentions without actually buying anything.",
        page: "DebugSettings",
    },
    {
        id: "debug-trainee-select-test",
        title: "Start Trainee Select Test",
        description:
            "Read-only rotation calibration. Park the game on the Trainee Select screen, then start the bot: it logs what the header detector and the outfit/name banner OCR read, the match score against the current rotation target, and the computed grid tap targets, without tapping anything.",
        page: "DebugSettings",
    },
    {
        id: "debug-deck-stat-read-test",
        title: "Start Deck Stat Read Test",
        description:
            "Read-only calibration. Park the game on the deck-selection screen (the one with Start Career! and Perks), then start the bot: it logs the support-card count it reads for each stat type and the build's core stat, without tapping anything.",
        page: "DebugSettings",
    },
    {
        id: "debug-deck-number-read-test",
        title: "Start Deck Number Read Test",
        description:
            "Read-only calibration for the Required Support Deck feature. Park the game on the career-start Support Formation screen (the one with the Deck N label and left/right deck arrows), then start the bot: it logs the raw OCR and parsed deck number without tapping anything.",
        page: "DebugSettings",
    },
    {
        id: "debug-support-deck-rehearsal-test",
        title: "Start Support Deck Rehearsal Test",
        description:
            "Rehearses the Required Support Deck selector on the real career-start Support Formation screen. Moves the saved-deck arrows with the production selector, reads each Deck N, and verifies the exact target deck. Never presses Start Career and spends no TP.",
        page: "DebugSettings",
    },
    {
        id: "debug-smart-borrow-rehearsal-test",
        title: "Start Smart Borrow Rehearsal Test",
        description:
            "Exercises the production Smart Borrow flow (open the friend slot, pick a card, replace a duplicate or trainee-conflict borrow) and the exact post-borrow deck verification. Never presses Start Career and spends no TP.",
        page: "DebugSettings",
    },
    {
        id: "debug-smart-borrow-locate-test",
        title: "Start Smart Borrow Locate Rehearsal",
        description:
            "Read-only: reads the pushed borrow intent and finds which live Borrow Card row it resolves to, then reports it. Opens the picker, reads the rows, matches the recommended card, closes the picker, and taps no card. Never presses Start Career, spends nothing.",
        page: "DebugSettings",
    },
    {
        id: "debug-borrow-remove-probe-test",
        title: "Start Borrow Remove Probe",
        description:
            "Probes whether the picker's Remove control clears a borrowed card back to an empty Friends slot. This is the only one of these diagnostics that changes anything (it removes a throwaway card you placed first); it spends nothing and never presses Start Career.",
        page: "DebugSettings",
    },
    {
        id: "debug-smart-borrow-select-rollback-test",
        title: "Start Smart Borrow Select + Rollback Rehearsal",
        description:
            "Reads the pushed borrow intent, taps the located Borrow Card row, verifies the committed Friends slot is that card, then taps Remove and confirms the slot went empty, repeating the cycle once. Never presses Start Career, spends nothing.",
        page: "DebugSettings",
    },
    {
        id: "debug-build-aware-launch-gate-test",
        title: "Start Build-Aware Launch Gate Dry-Run",
        description:
            "Runs the production build-aware launch transaction to the final pre-launch gate, then deliberately does not press Start Career. Fails closed (no legacy fallback) if the pushed intent is missing, stale, or unverified. Spends nothing.",
        page: "DebugSettings",
    },
    {
        id: "debug-borrow-pool-scan-test",
        title: "Start Borrow Pool Scan",
        description:
            "Read-only census of the cards you can borrow right now. Opens the Borrow Card picker, reads every visible row (name, rarity, level, limit-break, provenance, redacted owner), pages the list, and closes the picker. Taps no card, spends nothing.",
        page: "DebugSettings",
    },
    {
        id: "borrow-pool-scan-limit",
        title: "Borrow Pool Scan Limit",
        description:
            "How many distinct borrow cards the Borrow Pool Scan census reads before it stops. Set 0 to read the whole visible pool. A small value reads only the first screen, which is the safe way to confirm the reader before committing to the full list.",
        page: "DebugSettings",
        parentId: "debug-borrow-pool-scan-test",
    },
    {
        id: "borrow-pool-scan-evidence",
        title: "Borrow Pool Scan Evidence",
        description: "Logs each borrow row's raw per-field reads (name, rarity, level, limit-break pip count, provenance) so the row geometry can be calibrated without rescanning. Leave off for normal use.",
        page: "DebugSettings",
        parentId: "debug-borrow-pool-scan-test",
    },

    // ============================================================
    // Run Queue Settings
    // ============================================================
    {
        id: "run-queue-enable",
        title: "Enable Run Queue",
        description:
            "Queue multiple consecutive runs of the same scenario with the same settings. After each run completes, the bot navigates back to the career start and begins the next run automatically.",
        page: "RunQueueSettings",
    },
    {
        id: "run-queue-total-runs",
        title: "Number of Runs",
        description: "Total number of runs to perform in the queue. Each run uses the same scenario and settings.",
        page: "RunQueueSettings",
        parentId: "run-queue-enable",
    },
    {
        id: "run-queue-delay",
        title: "Delay Between Runs",
        description: "Seconds to pause between runs. In a career queue the next career has normally started by then, so this only lets the game settle. To stop before the next career starts, use Stop after this career.",
        page: "RunQueueSettings",
        parentId: "run-queue-enable",
    },
    {
        id: "run-queue-max-runtime",
        title: "Max Runtime Per Run",
        description:
            "Per-run safety timeout in minutes. If a single run takes longer than this it ends with a timeout result. Default 180 (3 hours) is comfortable for any scenario; raise it if you run on a very slow device.",
        page: "RunQueueSettings",
        parentId: "run-queue-enable",
    },
    {
        id: "run-queue-stop-on-error",
        title: "Stop Queue on Error",
        description:
            "When enabled, the queue stops if any run ends in an error or timeout. When disabled (recommended), the queue moves on to the next run if a run fails before starting a career (or during a daily task). Either way, the queue stops if a run reaches a breakpoint, needs you to finish a screen by hand, ends with its career still unfinished, cannot get back to career start, or cannot recover the game.",
        page: "RunQueueSettings",
        parentId: "run-queue-enable",
    },
    {
        id: "run-queue-reuse-setup",
        title: "Reuse Last Launch Setup",
        description:
            "Keep the game's last trainee, support deck and scenario setup when the bot launches the next career. Needed whenever the bot launches careers itself (run queues, rotation, starting from the game's Home screen). With this off, the bot stops at the support deck screen instead of starting a career.",
        page: "RunQueueSettings",
        parentId: "run-queue-enable",
    },
    {
        id: "run-queue-auto-fill-supports",
        title: "Auto-Fill Support Deck",
        description:
            "When enabled, clicks the game's own Auto-Fill button on the support deck screen before each career starts. The game then rebuilds the deck with its own logic, which may replace cards you placed yourself as well as fill empty slots, including the friend (borrow) slot. The bot borrows a card itself only if the friend slot is still empty after Auto-Fill, or if the friend card is a duplicate or the trainee's own character (replacing those needs Smart Borrow on). With Smart Borrow off it takes a recognised preferred friend card if one is visible, otherwise the first card in the Borrow list that is not a duplicate or the trainee's own character. Disable this to keep your hand-built deck exactly as you left it.",
        page: "RunQueueSettings",
        parentId: "run-queue-enable",
    },
    {
        id: "run-queue-support-deck-index",
        title: "Required Support Deck",
        description:
            "Require a specific saved support formation (Deck 1-10) at career start. The bot selects and verifies that deck on the Support Formation screen before and after the friend borrow, refusing to start (no TP spent) if it cannot, and suppresses Auto-Fill. 0 = off.",
        page: "RunQueueSettings",
        parentId: "run-queue-enable",
    },
    {
        id: "run-queue-tp-restore-items",
        title: "Restore TP with Items",
        description:
            "When the game asks to restore TP before a career starts (single runs and queued runs) or for a spark reroll, restore it and continue: Toughness 30 first, then Star Fruit, then Carats if allowed below, each filling TP with the game's Max button (a single + tap if Max is not found). If Carats are not allowed and the items run out, the restore is declined: a spark reroll is skipped, and a career start stops the run or queue and says why. At most 10 restores per bot session, or twice the number of queued runs plus 2 if that is more.",
        page: "RunQueueSettings",
    },
    {
        id: "run-queue-tp-restore-carats",
        title: "Allow Carats for TP Restore",
        description:
            "Carats are premium currency (they can be bought with real money). On by default: when Toughness 30 and Star Fruit have run out, the bot restores TP with Carats, filling with the Max button like the items, so the run or queue keeps going. Carat restores count toward the same per-session limit. Turn this off to stop instead: a career start stops the run or queue and says why, and a spark reroll is skipped.",
        page: "RunQueueSettings",
        parentId: "run-queue-tp-restore-items",
    },
    {
        id: "run-queue-spark-reroll",
        title: "Auto-Reroll Sparks (30 TP)",
        description:
            "On the career-end Sparks screen, spend 30 TP to redraw the spark set once when it prices below a fresh roll. Reads both sets on the game's selection screen and keeps the better one, verifying which set is named before committing; if it cannot verify the selection it stops safely. Experimental: supervise the first spends. This spends TP.",
        page: "RunQueueSettings",
    },
    {
        id: "run-queue-evolve-skills",
        title: "Evolve Skills On Completion",
        description:
            "Evolve skills in the post-career Skill Evolution dialog when the bot finishes a career (queues and runs finalized to Home). Turn off to pick Don't evolve for every skill instead. Runs that stop at the career end screen still leave evolution to you.",
        page: "RunQueueSettings",
    },
    {
        id: "run-queue-event-boost",
        title: "Tick Event Boost (TP Usage x2)",
        description:
            "On the Start Career screen, tick 'Event Boost (TP Usage x2)' so each career earns double event rewards. The TP cost also doubles. Only worth it while a TP event is running.",
        page: "RunQueueSettings",
        parentId: "run-queue-enable",
    },
    {
        id: "run-queue-legacy-include-guests",
        title: "Include Guests in Legacy Auto-Select",
        description:
            "On the Confirm Auto-Select legacy screen, tick 'Include Guests' so Auto-Select may borrow a guest (rental) parent. Borrowing a guest costs monies. Off by default - Auto-Select then uses only your owned umas.",
        page: "RunQueueSettings",
        parentId: "run-queue-enable",
    },
    {
        id: "run-queue-lineage-capture",
        title: "Capture Lineage Data",
        description:
            "After Auto-Select fills the legacy slots, briefly open the Legacy Select Sparks view and record the six ancestors (both parents and all four grandparents) with their inherited factors as data for later analysis. Off by default. Observational only: it never changes the selected parents and never blocks a career.",
        page: "RunQueueSettings",
        parentId: "run-queue-enable",
    },
    {
        id: "run-queue-trainee-rotation",
        title: "Rotate Trainees",
        description:
            "Instead of repeating one trainee, cycle through a list, switching every N runs. Each trainee plays under her own preset. The bot picks and verifies the trainee in-game at each switch; if the on-screen name does not match the target it stops rather than run the wrong career.",
        page: "RunQueueSettings",
        parentId: "run-queue-enable",
    },
    {
        id: "run-queue-switch-every",
        title: "Switch Every N Runs",
        description: "How many consecutive careers each trainee plays before the queue switches to the next. With 3 trainees and a value of 3, a 9-run queue plays 3 careers each.",
        page: "RunQueueSettings",
        parentId: "run-queue-trainee-rotation",
    },
    {
        id: "run-queue-smart-borrow",
        title: "Smart Borrow",
        description:
            "When the bot fills the empty friend slot before a career (queued or single run), scrolls down through the Borrow Card list and borrows the best card it finds from a curated list of great picks, skipping duplicates of your own deck.",
        page: "RunQueueSettings",
    },
    {
        id: "run-queue-build-aware-launch",
        title: "Build-Aware Launch (advanced)",
        description:
            "Advanced. When on, a career launch borrows and starts through the build-aware launch transaction: it re-scans the live borrow pool for freshness, selects and verifies the exact card named by a pushed build-aware intent, checks the owned deck is unchanged, and presses Start Career only when everything verifies. If no fresh valid intent is available, the launch is blocked and no career starts.",
        page: "RunQueueSettings",
    },

    // ============================================================
    // Discord Settings
    // ============================================================
    {
        id: "enableDiscordNotifications",
        title: "Enable Discord Notifications",
        description: "When enabled, the Discord bot will send a DM notification when it stops, including the run status and any error messages.",
        page: "DiscordSettings",
    },
    {
        id: "discordBotToken",
        title: "Discord Bot Token",
        description: "The token generated from the Discord Developer Portal. Your Discord bot must share a server with you.",
        page: "DiscordSettings",
        parentId: "enableDiscordNotifications",
    },
    {
        id: "discordUserID",
        title: "Discord User ID",
        description: "Your Discord user ID. Enable Developer Mode in Discord settings, then click your name and select 'Copy User ID'.",
        page: "DiscordSettings",
        parentId: "enableDiscordNotifications",
    },
]

export default searchConfig
