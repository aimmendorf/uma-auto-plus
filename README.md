# UMA Auto+: a training bot for Umamusume: Pretty Derby

[![Latest release](https://img.shields.io/github/v/release/lhceist41/uma-auto-plus?label=latest%20release&color=blue)](https://github.com/lhceist41/uma-auto-plus/releases/latest)
[![Changelog](https://img.shields.io/badge/changelog-CHANGELOG.md-informational)](CHANGELOG.md)
[![Discord](https://img.shields.io/badge/Discord-join%20the%20community-5865F2?logo=discord&logoColor=white)](https://discord.gg/JNhCDs4MSF)

<p align="center">
  <img src="docs/assets/uma-auto-plus-readme-loop.gif" alt="One Unity Cup career played by the bot, sped up: the turn counter and stats climb from the first turn to the career end, followed by screens from URA Finale, Unity Cup, Trackblazer, and Grand Concert." width="800">
</p>

A free, open-source hands-off training bot for Umamusume: Pretty Derby on Android and MuMu. Pick a trainee, press Start and walk away: it plays whole careers for you in all five scenarios, now including Grandmasters, and starts the next one by itself. Built on [steve1316/uma-android-automation](https://github.com/steve1316/uma-android-automation).

Website: https://lhceist41.github.io/uma-auto-plus/

Questions, help and career results: join the [UMA Auto+ Discord](https://discord.gg/JNhCDs4MSF).

If UMA Auto+ saves you time, a star on GitHub helps other players find it.

- Plays every turn for you in all five scenarios: URA Finale, Unity Cup, Trackblazer, Grand Concert and Grandmasters. Training, events, races and skills, from the first turn to the result screen.
- Grandmasters support, new in 1.10, plays from the first turn to the final race, with Wisdom absorbs, the Growth Race, WBC and SWBC.
- Decides every turn instead of following a script: for training it weighs stat gains toward the build's targets, failure risk, rainbows and support bonds, and it rests or recovers mood when energy or mood call for it; for races the grade, fans, surface, distance and the trainee's race prediction; for skills their value for the points; for events every option's rewards. The decision engine is steve1316's, with UMA Auto+'s own skill plan, race prediction reading and scenario play on top.
- Starts the next career itself (trainee, deck, borrowed card), queues 2 to 20 careers and can rotate trainees between runs.
- 600 built-in presets: every trainee card has a build for each scenario, and applying one sets its scenario too.
- Keeps going overnight: restarts a wedged game and rides out the daily reset and lost connections.
- Does your dailies too if you want them: Daily Races, Team Trials, Missions and Presents, the Club item request and the Daily Sales.
- Optional live dashboard to watch the queue from your PC's browser.
- Free: no ads, no account, no paid version, open source under the GPL v3. No Carats are spent by default. TP restore (Carats last) and buying Alarm Clocks stay off until you turn them on.

**Get started:** download the [latest release](https://github.com/lhceist41/uma-auto-plus/releases/latest), then follow the [setup steps](#instructions). Use at your own risk: read the [disclaimer](#disclaimer).

> [!IMPORTANT]
> **This is a personal fork.** All original credit goes to **steve1316** and the contributors of the upstream project. The core bot engine -- the screen reading, the training/racing/event logic, and the app itself -- is their work. This fork adds features and decision logic on top of it. If you are looking for the original project, please visit the [upstream repository](https://github.com/steve1316/uma-android-automation).

## What UMA Auto+ adds

- **Run queues.** Queue 2 to 20 careers. The bot walks back through the post-career menus and launches the next run itself. Between runs it can restore TP from Toughness 30, then Star Fruit, then Carats if you allow them, and it gives you a Skip Run button and a Stop after this career button. It stops with a clear message instead of looping when it meets a screen it cannot handle.
- **Trainee rotation.** Queue several trainees and the bot cycles through them, each run under her own preset, paging the Scenario Select carousel to that trainee's scenario between runs. Off by default.
- **Built-in presets.** 600 presets: 120 trainee cards, each with a build for all five career scenarios. A searchable picker shows per-scenario fit advice, a Validated or Research badge, and starred favorites. Applying a preset sets its scenario with it.
- **Overnight resilience.** During a career the bot restarts the game if it wedges, rides out the daily reset, and rides out a lost connection for up to 20 minutes, retrying with growing pauses, before giving up. Between queued runs it closes the game's notices, date-change and Follow Trainer dialogs, waits out the game's loading screen, and retries a lost connection too, though for less time (at most about 9 minutes) because launching the next career has a 10-minute limit. When no career is in progress (you pressed Start with the game on its home screen, or the previous career has finished), it also gets past a session error there by tapping Title Screen and then the title screen, and reopens the game once if it cannot recognise the screen; with a career in progress it stops the queue on a session error instead. It stops the queue on a Carat purchase screen rather than touch it. It also offers to resume an interrupted queue when you press Start in UMA Auto+ within 24 hours (with the same run count), re-entering the career that was in progress, plays a run that ended with an error once more before moving on, gives up on a stuck run after a time limit you set, and repairs its own Accessibility service when an emulator such as MuMu silently kills it mid-run. While it runs, the bot keeps the device screen on, so the screen timeout no longer stops it; pressing the power button or locking the device still does.
- **Safer career launches.** Start waits until your selected preset is confirmed saved before it launches, so the trainee shown on Home is the trainee that runs. The bot also warns at career start when a trainee's aptitudes or race predictions make a run unlikely to finish, and asks for confirmation before starting a known scenario mismatch. For the borrowed friend slot, steve1316's Career Setup also borrows from a favourites list and skips cards the game tags as Duplicate; UMA Auto+'s Smart Borrow additionally refuses a card of the trainee you are about to run, which the game marks with a red "! Trainee" badge instead of Duplicate and refuses at Start Career, and checks the formation before it presses Start Career.
- **Career-end spark reroll** (optional, 30 TP). Redraws a weak spark set and keeps the better of the two.
- **Career results history.** Each finished career records how it ended, the settings it ran under, an estimated overall rank, and the sparks it produced, so preset tuning can be measured across many runs.
- **Decision changes**, built on steve1316's scoring: a value-scored knapsack for skill buying, a choice of when mid-career skill buying happens (including an opt-in adaptive mode), single-star race prediction reading, Unity Cup opponent scoring that also counts single circles, and Trackblazer item and race tuning.
- **Grand Concert, our own way.** UMA Auto+ plays Grand Concert with its own implementation, lesson shop and all five concerts included, and ships a Grand Concert preset for every trainee. steve1316's app supports the scenario too, as Grand Live.
- **Grandmasters support.** Plays Grandmasters (Legacies Immortal) from the first turn to the final race, with fragment reading, Wisdom absorb, special races (Growth Race, WBC, SWBC), and a Grandmasters preset for every trainee.

For the version-by-version list, see the [CHANGELOG](CHANGELOG.md). For how any of it works internally, see [HOW_IT_WORKS.md](HOW_IT_WORKS.md).

### What is steve1316's

The core engine, without which none of the above exists, is steve1316's, built on his [`android-cv-automation-library`](https://github.com/steve1316/android-cv-automation-library):

- The `Game`/`Campaign` orchestration and the URA Finale, Unity Cup and Trackblazer scenario framework.
- The screen-recognition system and its full image library.
- The text reading (Google ML Kit and Tesseract) and the optional YOLOv8 stat-gain detector.
- The base training, racing and training-event scoring logic.
- The training-event recognizer that matches on-screen event names against the game database.
- The app itself, its architecture and the whole Settings UI, including the settings search, named training profiles, the Racing Plan and Stop at Date.
- The support-card dating schedule and the game-data scraper, ported from upstream.

steve1316's project keeps growing: it now plays Grand Concert (as Grand Live), sets up and chains careers by itself, clears the dailies, plans races with its Smart Race Solver and updates itself from inside the app. UMA Auto+ ports selected upstream changes by hand after review, so not every upstream feature is here. If you want the newest upstream features, use the [upstream app](https://github.com/steve1316/uma-android-automation). This fork extends that engine's decisions and wraps it in a hands-off distribution; it does not replace it.

| | |
|---|---|
| **Original repo** | [steve1316/uma-android-automation](https://github.com/steve1316/uma-android-automation) |
| **Original author** | [steve1316](https://github.com/steve1316) |
| **Fork base version** | v5.4.8 |

# Disclaimer

This project is purely for educational purposes to learn about Android automation and computer vision - basically a fun way to practice coding skills. Any usage is at your own risk. No one will be responsible for anything that happens to you or your own account except for yourself. Using third-party tools with the game can lead to item removal or account suspension under its terms of use.

# Requirements

- An Android device or emulator running Android 7.0 or newer.
- A supported screen: **1080 pixels wide and at least 1920 tall**, such as 1080x1920 or a 1080x2316 phone. All five scenarios (URA Finale, Unity Cup, Trackblazer, Grand Concert, Grandmasters) target these screens; taller screens have been tested on a 1080x2316 phone only. On any other width the Home page and the log warn that the screen is not supported. The bot reads those screens at 1080 wide and maps its taps back, and finished full careers on MuMu at 720x1280 and 1440x2560 at 240 DPI, but other phones are not tested, and Grand Concert still refuses to start on them. If your phone is not 1080 wide, switch its screen resolution to FHD+, for example on Samsung under `Settings` > `Display` > `Screen resolution`, or force the display down with the [resolution steps](#to-set-the-phones-resolution-to-1080p-faster-and-more-accurate) below. The `Basic Template Matching Test` under `Settings` > `Go to Debug Settings` > `Debug Tests` can find a working custom scale.
- On a phone, keep the floating button off the goal banner at the top of the career screen and off the stats and buttons at the bottom. At Start, the bot logs a warning when the button's saved position may cover them.
- Tested emulators are Bluestacks 5 (Pie 64-bit, other versions should work) and MuMu Player 12.0 (6.5.6.0) running an Android 12 guest, both on **x86_64**. Set either up as follows:
    - Portrait mode forced on always.
    - 4 CPU cores, 4 GB memory, 1080 x 1920 (width x height), 240 DPI.
    - Bluestacks only: update to the latest version to avoid Uma Musume crashing, and set the predefined profile under `Settings` > `Phone` to a modern high-end phone such as the Samsung Galaxy S22.

  The advanced Veteran Roster Scan and Veteran Inspiration debug tests need the resolution set exactly to 1080x1920; taller screens do not work for them.

> [!IMPORTANT]
> The in-game graphics need to be set to `Standard` instead of `Basic`.

> [!WARNING]
> If you change the display resolution while the overlay button is still active, you will need to restart the app for the change to take effect.

# Instructions

1. Download the `.apk` for your device's CPU from the [latest release](https://github.com/lhceist41/uma-auto-plus/releases/latest) and install it. Each release ships three builds: `arm64-v8a` for most phones and ARM emulators, `armeabi-v7a` for older 32-bit devices, and `x86_64` for the Windows emulators that run an x86 image. If you are not sure, try `arm64-v8a` first; installing the wrong one fails harmlessly. Later releases can be installed from inside the app (see [Updating from inside the app](TROUBLESHOOTING.md#updating-from-inside-the-app)). Download only from this repository's GitHub Releases. Compare the APK's SHA-256 with the value GitHub shows next to the file on the release page before you install.
2. Open the app and set up a run: pick a trainee preset from the Home page (this also sets her scenario), or choose a scenario yourself and configure training, racing and skill settings by hand.
3. Review your loaded settings on the Home page.
4. Tap `Start`. The run queue is on by default with 5 careers, so the button reads `Start Queue (5 runs)`. Each career costs TP; change the queue under Run Queue Settings. Up to three dialogs can come first:
   - **"Poor trainee/scenario fit"** appears only for a pairing known to be a bad match. Tap `Start anyway` if you want it regardless.
   - **"Before you start"** lists things that could cut a long run short or hide how it ended, such as `Restore TP with Items` being off, which it is by default. Read it, then tap `Start anyway`.
   - **"Start normal automation?"** asks you to confirm. Tap `Start normal automation`.

   The first time, you are also asked to enable the `Accessibility` service, grant `Overlay` permission and let the app skip battery optimization. Start does not continue until all three are allowed, so after each one return to the Home page and tap `Start` again. In the Accessibility dialog, `Go to Settings` opens the app's Debug Settings page; tap `Open Settings` there to reach Android's settings.

> [!NOTE]
> On Android 13 and newer, enabling the service can be blocked with "Restricted setting". Open `Settings`, `Apps`, `UMA Auto+`, tap the three dots at the top right, choose `Allow restricted settings`, then enable the service again.

> [!TIP]
> **Emulator users, especially MuMu: grant this permission once** so the bot can recover when the emulator silently kills the Accessibility service mid-run. Without it, unattended runs stop the first time that happens:
> ```
> adb shell pm grant com.lhceist41.uma_auto_plus android.permission.WRITE_SECURE_SETTINGS
> ```
> Run it from a PC with `adb`, or on-device with aShell You and Shizuku (the same tools as the resolution steps below). On MuMu, if `adb` is not recognized, use MuMu's own copy in front of the command, for example `"C:\Program Files\Netease\MuMuPlayerGlobal-12.0\shell\adb.exe" -s 127.0.0.1:16384 shell pm grant ...` (the folder name can differ by MuMu version; the port is in MuMu's settings).

5. Tapping `Start` then asks for screen-capture access (select `Entire screen` if prompted). A floating overlay button appears that you can drag around the screen.
6. Drag the button to the top right corner, above the goal banner, so it does not cover important UI.

> [!CAUTION]
> Placing the overlay button over important UI elements will interfere with the bot's ability to read the screen.

7. Put the game where you want the bot to pick up:
    - **On the game's Home screen**, with the run queue enabled (the default), the bot launches the career itself: trainee, deck, borrowed card and Start Career.
    - **On the main training menu** of a career already in progress (where Rest, Train, Buy Skills and Races are visible), the bot plays from there and never touches a setup screen.

> <img width="270" height="585" alt="Umamusume career main training screen showing the trainee, turn counter, energy bar, stats, and the Rest, Train, Buy Skills, and Races buttons, with the floating UMA Auto+ overlay button placed in the top-right corner" src="https://github.com/user-attachments/assets/05239856-878e-4e49-a325-db60013d7c75" />

8. Tap the overlay button to start automation.

> [!TIP]
> Use minimal or deactivated notifications so nothing covers the top of the screen while the bot reads it.

> [!TIP]
> Hitting stops, stuck screens, or "trainee not found"? See **[TROUBLESHOOTING.md](TROUBLESHOOTING.md)**.

# Before your first overnight queue

A single supervised career needs little setup. An unattended run queue is a bigger commitment, so check these first:

- **Accessibility service.** Must be enabled, and Start checks this before every launch. If MuMu or another emulator kills it mid-run, see [the Accessibility recovery steps](TROUBLESHOOTING.md#2-the-emulator-killed-the-accessibility-service-mumu), and grant the one-time repair permission described there so the bot can turn it back on itself.
- **Screen.** The bot keeps the screen on while it runs, so the screen timeout no longer matters. Pressing the power button or locking the device still stops the bot, so leave the device alone while a queue runs.
- **Notifications.** On Android 13 or newer, UMA Auto+ does not yet ask for notification permission at first launch (it is declared but not requested at runtime). If you do not see notifications from the app, check Android's app notification settings and enable them by hand.
- **Restore TP with Items** (Run Queue Settings). Off by default. With it off, a queue that runs out of TP stops before the next career, keeping the runs it already finished. Turn it on if you want an overnight queue to keep going through a TP shortfall. A separate "Allow Carats for TP Restore" toggle is on by default once you do; turn it off if you would rather the queue stop than spend Carats.
- **Reuse Last Launch Setup** (Run Queue Settings). On by default, and needed for the bot to launch a career by itself; if it is off, the bot stops at the support deck screen instead of starting the next run.
- **Discord alerts** (optional, Settings > Discord). Off by default. Turn this on if you want to hear about a stopped queue away from the device.

Start now checks several of these (Restore TP with Items, Reuse Last Launch Setup, the accessibility repair permission, notifications, and Discord alerts) before a run queue and warns if something looks likely to end a long run early. The warning never blocks you: you can choose to start anyway.

# Presets

A preset is a complete configuration for one trainee in one scenario: stat priorities and targets, racing preferences, skill plans, training-event picks, and the tuning that scenario needs. Tap the trainee card on the Home page to open the picker, expand a trainee, and apply the scenario card you want.

Applying a preset replaces the settings it ships and leaves the rest of your configuration alone, including your device timing, OCR, display and stop-point settings. [PRESETS_GUIDE.md](PRESETS_GUIDE.md) covers what a preset changes, how to read the picker's badges and advisories, and what to check when a run does not go the way you expected. Building or editing one is a separate job: see [docs/PRESET_AUTHORING.md](docs/PRESET_AUTHORING.md).

# What the bot changes on your account

- **Does it change my support deck?** It can, when it launches a career for you and **Auto-Fill Support Deck** is enabled (it is, by default). The bot presses the game's own Auto-Fill button, and the game rebuilds the deck with its own logic, which may **replace cards you placed yourself**, not just fill empty slots. On a queue this happens for every run. Turn Auto-Fill Support Deck off under Run Queue Settings to keep your hand-built deck exactly as you left it.
- **Can I set everything up myself?** Yes. Build your deck, pick your parents, start the career, then press Start in UMA Auto+ and tap the overlay button once you are on the training screen. The bot plays from there and never sees a setup screen.
- **What about the borrowed friend card?** The game forces that one: the borrow resets every career and Start Career silently does nothing while the slot is empty, so an unattended launch has to pick something. Smart Borrow (on by default) scrolls the borrow list and takes the best card it reaches from a curated list, skipping any card that would duplicate a character already in your deck and any card of the trainee you are about to run, since the game refuses both. It falls back to your strong friend card or the first valid row, verifies the formation before pressing Start Career, and stops with a clear message when no valid borrow exists. Follow trainers with strong cards to give it good options, or turn Smart Borrow off for the plain top-row pick.
- **Does it use my Alarm Clocks?** Yes, by default. If a career goal race fails, the bot retries it while the career has retries left. In careers it starts or joins before the debut, it also retries each lost G1, G2 or G3 race that is not a goal once, but keeps the career's last retry (the last two in Trackblazer) for goals and the finale. A retry uses the daily free retry or an Alarm Clock you hold. When you have neither, the bot buys a clock for 10 Carats only if Alarm Clock Carat Policy in Racing Settings covers that race (default: Never). To keep your clocks, turn on Disable Race Retries there. If you turn it on during a career, held clocks are safe from the next career on.
- **Is there a racing plan?** Yes: the Racing Plan from an earlier version of the upstream project (upstream has since moved to its Smart Race Solver, which this fork does not include), plus the smart-racing scheduler that fills fan gaps as the career runs. Most presets rely on that scheduler. Some ship a hand-built race schedule instead, for trainees whose viable race pool is too thin for dynamic scheduling: dirt specialists, near-empty Junior years, and hard fan checkpoints.

# Optional features

These are off unless you turn them on:

- **Career-end spark reroll.** Spends 30 TP once to redraw a weak spark set, then reads both sets on the game's selection screen and keeps the better one. Anything it cannot verify stops safely for you to finish by hand. It spends TP, so supervise it the first few times.
- **TP restore between runs.** When the game asks to restore TP mid-queue, restore from Toughness 30, then Star Fruit, then Carats, instead of ending the queue. Carats can be turned off in the Run Queue settings.
- **Event Boost.** Ticks "Event Boost (TP Usage x2)" before each career. Only worth it while a TP event is live.
- **Trainee rotation** in the run queue, described above.
- **Build-Aware Launch (advanced).** Verifies the live borrow list, deck and launch screen against what it intended to run before it spends TP, and refuses to start rather than guess. There is no fallback: if it cannot confirm the state, no career starts. It can pair with an optional [Windows companion](tools/host-companion/README.md) that adds one bounded list swipe as a last-resort recovery step and can never select a card or start a career.
- **Support-card dating schedule.** With a Group support card in the deck, takes recreation outings on the turns that advance the card's outing chain.
- **Remote Log Viewer** with a dashboard, for watching your queue and the bot's log from a browser on your PC over ADB (`adb forward`; see [Watch your queue from your PC](#watch-your-queue-from-your-pc)), **screen recording** for capturing a problem, and the **YOLOv8 stat-gain detector** for reading training gains with an on-device vision model instead of template matching.

**Record Decision Data** is on by default: the bot keeps a small per-turn record of its decisions so a career can be reviewed later. It is stored on your device only, nothing is uploaded, and it is independent of Debug Mode. Turn it off to minimize storage use.

# FAQ

- **Is there a bot for Umamusume?**
  Yes. UMA Auto+ is a free, open-source Android training bot for Umamusume: Pretty Derby. It plays full careers on its own (training, races, events, skill buying, and post-career screens) and can queue consecutive careers back to back.
- **Does it work on MuMu, BlueStacks, or a phone?**
  Yes. It runs directly on Android phones (Android 7.0 or newer, 1080px wide or FHD+ recommended) and on Windows PCs inside Android emulators, tested on MuMu Player 12 and BlueStacks 5 (x86_64, 1080x1920, 240 DPI, portrait mode).
- **Does UMA Auto+ work on PC or Steam?**
  Not on the Steam version. UMA Auto+ is an Android app, so on a PC you run it inside an Android emulator that has the game installed. It is tested on MuMu Player 12 and BlueStacks 5, with the x86_64 download, in portrait at 1080 x 1920 and 240 DPI.
- **How is UMA Auto+ different from the game's Independent Training?**
  Independent Training is the game's own auto mode. UMA Auto+ is a separate Android app that plays normal careers on screen in all five scenarios, with the trainee and build you pick, and can queue 2 to 20 careers. It starts careers in the Normal Career tab, not in Independent Training.
- **Does UMA Auto+ work on iOS?**
  No. UMA Auto+ is Android only: it needs Android 7.0 or newer, either on a phone or in an Android emulator on a PC.
- **Which scenarios does it play?**
  Five career scenarios: URA Finale, Unity Cup, Trackblazer, Grand Concert and Grandmasters, with built-in presets for every trainee across all five.
- **Is it free?**
  Yes. UMA Auto+ is completely free and open source under the GPL v3 license, with no paid tier or subscription.
- **How long does a career take?**
  One career takes roughly 40 minutes in URA Finale, 50 in Unity Cup, 70 in Trackblazer, an hour in Grand Concert and 45 in Grandmasters.
- **Can I get banned?**
  Using third-party automation tools is against the game's terms of use and can lead to item removal or account suspension. Use it at your own risk; there are no safety guarantees, and you are responsible for your own account.

# Documentation

| Document | What it covers |
|---|---|
| [TROUBLESHOOTING.md](TROUBLESHOOTING.md) | Stops, stuck screens, unsupported resolutions, and how to report a bug |
| [PRESETS_GUIDE.md](PRESETS_GUIDE.md) | What a preset changes, how to choose one, why some look unusual |
| [HOW_IT_WORKS.md](HOW_IT_WORKS.md) | The decision engine, training scoring, racing, items, and per-scenario logic |
| [CHANGELOG.md](CHANGELOG.md) | Version-by-version changes |
| [CONTRIBUTING.md](CONTRIBUTING.md) | What belongs in the repository, and the publication rules |

# Device setup extras

## To set the phone's resolution to 1080p (faster and more accurate)

> [!NOTE]
> This only works when downscaling. If your device's official resolution is lower than 1080p it will most likely not work.

1. Install the [**aShell You**](https://github.com/DP-Hridayan/aShellYou) app. This allows you to run adb commands locally on your Android device, but requires [**Shizuku**](https://github.com/RikkaApps/Shizuku).
2. Install [**Shizuku**](https://github.com/RikkaApps/Shizuku), then start it by following [these instructions](https://shizuku.rikka.app/guide/setup/#start-via-wireless-debugging).
3. With **Shizuku** started, you can then use **aShell You** to send the following adb commands:
   - **Change resolution to 1080p:** `wm size 1080x1920 && wm density 240`
   - **Revert to original:** `wm size reset && wm density reset`

    You can also bookmark the commands for your own convenience.

Alternatively, do the same from a computer:

1. Install [**adb**](https://developer.android.com/tools/releases/platform-tools). Add the platform-tools folder to `PATH` via the `Environment Variable` setting under `View advanced system settings` so the terminal knows the `adb` command. You may need to restart your computer for the change to be picked up. MuMu Player already includes an adb at `C:\Program Files\Netease\MuMuPlayerGlobal-12.0\shell\adb.exe` (the folder name can differ by MuMu version); on MuMu you can skip this step and put that full path in quotes wherever a step below says `adb`.
2. Open a new terminal (cmd, PowerShell, etc).
3. Plug in your Android device via USB. Executing `adb devices` will show your connected device when `Settings > Developer options > USB Debugging` is enabled. There may be a popup on the device asking you to allow the ADB connection. Wireless ADB is also available via `Settings > Developer options > Wireless debugging`.
4. Execute the following individually:
    - **Change resolution to 1080p:** `adb shell wm size 1080x1920` and `adb shell wm density 240`
    - **Revert changes:** `adb shell wm size reset` and `adb shell wm density reset`

> [!WARNING]
> If your home button disappears, reset the DPI back to default.

> [!TIP]
> Use 1.0 scaling and an 80% confidence threshold for best results in 1080p natively.

## Watch your queue from your PC

The Remote Log Viewer includes a dashboard: the run the queue is on, what the bot is doing, the career's date, stats, energy and mood, each run's result, and how the session ended. It is off by default and only shows what the bot is doing; its one control is **Stop after this career**, described below. It can be opened only on the device itself or from a computer connected to it over ADB, and only while Start is on.

1. In UMA Auto+, open **Settings**, then **Debug Settings**, and turn on **Enable Remote Log Viewer**. Note the **Server Port** (9000 by default).
2. Press **Start**. The access code appears under **Remote Log Viewer** on the Debug Settings page. It changes each time you press Start.
3. Connect your PC to the device:
   - **MuMu on Windows (releases from 1.7.0 on):** download `UMA-Auto-Plus-Open-Dashboard.zip` from the [latest release](https://github.com/lhceist41/uma-auto-plus/releases/latest), right-click it, choose **Extract All**, and double-click `open-dashboard.cmd` in the new folder. It finds MuMu's own adb, connects to MuMu's ADB port (`127.0.0.1:16384`), forwards your Server Port (9000) and opens the page, so you can skip step 4. Windows may warn that the script is a downloaded file: choose **Run**, or **More info** and then **Run anyway**. If your ADB port or Server Port is different, open a Command Prompt in the extracted folder and run `.\open-dashboard.cmd -Endpoint 127.0.0.1:<ADB port> -Port <Server Port>`. Add `-DryRun` to see what it would do without running anything.
   - **MuMu by hand, in PowerShell (any version):** find the ADB port in MuMu's settings (for example `16384`). A plain `adb` is usually not recognized on Windows, so use MuMu's own copy with its full path: `& "C:\Program Files\Netease\MuMuPlayerGlobal-12.0\shell\adb.exe" connect 127.0.0.1:16384` (the folder name can differ by MuMu version).
   - **Phone:** connect by USB with USB debugging on, or pair with Wireless debugging.
4. Skip this step if you used the helper. Otherwise forward the port, with your Server Port on both sides: with MuMu's copy in PowerShell, `& "C:\Program Files\Netease\MuMuPlayerGlobal-12.0\shell\adb.exe" -s 127.0.0.1:16384 forward tcp:9000 tcp:9000`; for a phone, `adb forward tcp:9000 tcp:9000`.
5. Open `http://localhost:9000` in your PC's browser (the helper does this for you) and enter the access code. **Full log** on the dashboard opens the log viewer.

**Stop after this career.** While a queue is playing a career and another run is still to come, both the dashboard and Home show a **Stop after this career** button. Confirm it and the bot finishes the career it is playing, including its end steps, then pauses the queue; press **Start** within 24 hours (with Run Queue on and the same number of runs) to continue with the next run. **Cancel stop** withdraws the request before that career ends. It is not offered between runs, in a single run or on the last run. A plain **Stop** in the middle of a career also keeps your place: **Start** within 24 hours finishes that career and continues the queue, and **Discard** on Home starts over.

## To view logs in real time

To report a bug, tap **Share bug report** under the log on Home: it packs your newest logs into one file for the share sheet, or **Save bug report to phone** keeps it in a folder you pick (see [TROUBLESHOOTING.md](TROUBLESHOOTING.md)). The bot also writes a log file per career, which you can pull from a PC. To watch live instead:

1. Install `Android Studio` and open any project so the `Logcat` console appears at the bottom.
2. Connect your device:
   - **USB:** enable `Developer Options` and `USB Debugging`, then connect by cable.
   - **Wireless:** enable `Wireless debugging` in Developer Options and pair with the code or QR.
   - **Emulators:** enable the emulator's ADB option (usually `127.0.0.1:5555`). If Android Studio still does not see it, run `adb connect 127.0.0.1:5555` from a terminal. `adb disconnect` first gives you a clean slate. On MuMu, use its own ADB port and its own adb (full path in [Watch your queue from your PC](#watch-your-queue-from-your-pc)).
3. Select your device in Logcat's device dropdown.
4. Filter with `package:com.lhceist41.uma_auto_plus [UAA]`, or just `[UAA]`.

# For developers

This project is a React Native frontend configured via Expo over a Kotlin and OpenCV backend.

1. Clone or download the repository.
2. The YOLOv8 model file `best.onnx` ships in `android/app/src/main/assets/`. Without it the YOLO stat detection feature does not work; template matching still functions as a fallback.
3. Run `yarn install` from the root directory to install frontend dependencies.
4. Run `yarn start` (or `npx expo start`) for the Metro server.
5. Format and lint with `yarn format` (`yarn format:tsx` runs Prettier over `**/*.tsx` only, so plain `.ts` files are not covered; `yarn format:kt` runs Ktlint against [android/.editorconfig](./android/.editorconfig)).
6. `yarn android` compiles and installs on a connected device. `yarn build` produces a release APK.

> [!NOTE]
> Do not run the React Native shell app directly from Android Studio. Always rely on the Expo Metro bundler for correct bridging.

# Technologies Used

1. [eng.traineddata from tessdata](https://github.com/tesseract-ocr/tessdata)
2. [MediaProjection - Used to obtain full screenshots](https://developer.android.com/reference/android/media/projection/MediaProjection)
3. [AccessibilityService - Used to dispatch gestures like tapping and scrolling](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService)
4. [OpenCV Android - Used to template match](https://opencv.org/releases/)
5. [Tesseract4Android - For performing OCR on the screen](https://github.com/adaptech-cz/Tesseract4Android)
6. [string-similarity - For comparing string similarities during text detection](https://github.com/rrice/java-string-similarity)
7. [React Native - Used as the frontend](https://reactnative.dev/)
8. [Expo - Modern modular frontend](https://expo.dev/)
9. [SQLite - Local settings database, through the Android framework](https://developer.android.com/reference/android/database/sqlite/SQLiteDatabase)
10. [Ktor - For the Remote Log Viewer](https://ktor.io/)
11. [YOLOv8 - Object detection](https://github.com/ultralytics/ultralytics)
12. [ONNX Runtime - Lightweight engine for executing the YOLOv8 model](https://onnxruntime.ai/)
13. The dashboard's fonts, bundled with their licences under the SIL Open Font License 1.1: [Barlow Condensed](https://github.com/jpt/barlow), [Plus Jakarta Sans](https://github.com/tokotype/PlusJakartaSans) and [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono)

# License

Licensed under the GNU General Public License v3.0. See [LICENSE](LICENSE).
