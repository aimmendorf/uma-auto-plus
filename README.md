<p align="center">
  <img src="docs/assets/uma-auto-plus-readme-header.webp" alt="UMA Auto+: Grandmasters, out now. Dark letters on turf green." width="880">
</p>

# UMA Auto+: a training bot for Umamusume: Pretty Derby

[![Latest release](https://img.shields.io/github/v/release/lhceist41/uma-auto-plus?label=latest%20release&color=blue)](https://github.com/lhceist41/uma-auto-plus/releases/latest)
[![Changelog](https://img.shields.io/badge/changelog-CHANGELOG.md-informational)](CHANGELOG.md)
[![Discord](https://img.shields.io/badge/Discord-join%20the%20community-5865F2?logo=discord&logoColor=white)](https://discord.gg/JNhCDs4MSF)

<p align="center">
  <img src="docs/assets/uma-auto-plus-readme-loop.gif" alt="One Grandmasters career played by the bot, sped up: the turn counter and stats climb from the first turn to the career end, followed by one screen from each scenario: URA Finale, Unity Cup, Trackblazer, Grand Concert and Grandmasters." width="880">
</p>

A free, open-source hands-off training bot for Umamusume: Pretty Derby on Android and MuMu. Pick a trainee, press Start and walk away. It plays whole careers in all five scenarios and starts the next one by itself.

**[Download](https://github.com/lhceist41/uma-auto-plus/releases/latest)** · **[Set it up](#instructions)** · **[Fix a problem](TROUBLESHOOTING.md)** · **[Ask on Discord](https://discord.gg/JNhCDs4MSF)** · **[Website](https://lhceist41.github.io/uma-auto-plus/)**

Built on [steve1316's uma-android-automation](https://github.com/steve1316/uma-android-automation), which provides the core engine ([credits](#credits)).

> [!WARNING]
> Using a bot can lead to item removal or account suspension under the game's terms of use. You use UMA Auto+ at your own risk ([disclaimer](#disclaimer)).

## What it does

| It ... | In detail |
|---|---|
| **Plays the whole career** | Training, events, races and skills, from the first turn to the result screen |
| **Knows five scenarios** | URA Finale, Unity Cup, Trackblazer, Grand Concert and Grandmasters |
| **Brings the builds** | 600 presets: 120 trainee cards, each with a build for every scenario |
| **Runs a queue** | 2 to 20 careers in a row, with one trainee or several in turn |
| **Keeps going overnight** | Gets past the daily reset and lost connections, and restarts a frozen game (up to Android 13) |
| **Does your dailies** | Optional, after the last career: Missions and Presents, the Club item request, Daily Sales |
| **Shows its progress** | Optional: a live dashboard in your PC's browser |

<p align="center">
  <img src="docs/assets/readme-grandmasters-career.webp" alt="Three screens from one Grandmasters career played by the bot: the training menu with Wisdom Ready, the Insight Tree, and 1st place in the Grandmasters race." width="830">
</p>

It is free, with no ads, no account and no paid version.

### What it spends

| | By default |
|---|---|
| **TP** | Every career costs TP. When TP runs out, the queue stops before the next career |
| **Carats** | None. Restoring TP (items first, Carats last) and buying Alarm Clocks are off until you turn them on |
| **Alarm Clocks you hold** | Used to retry lost races. [You can turn this off](#what-the-bot-changes-on-your-account) |

### How it decides

| Choice | What the bot weighs |
|---|---|
| **Training** | Stat gains toward your build's targets, failure risk, rainbows, support bonds |
| **Rest or mood** | Current energy and mood |
| **Races** | Grade, fans, surface, distance and the game's own race prediction |
| **Skills** | What each skill is worth for its points |
| **Events** | The rewards of every option |

[How It Works](HOW_IT_WORKS.md) has the details.

<details>
<summary><b>What happens when something goes wrong at night?</b></summary>

| Problem | What the bot does |
|---|---|
| The game freezes in a career | Restarts it. On Android 14 or newer it can only bring the game back to the front; if it stays frozen, the queue stops and asks you to close and reopen it |
| The connection drops in a career | Retries for up to 20 minutes |
| The connection drops between careers | Retries for up to about 9 minutes |
| The daily reset, notices or a loading screen | Gets past them in most cases and goes on |
| A session error with no career in progress | Goes back in through the title screen, once per launch. A second session error stops the queue |
| A session error during a career | Stops the queue |
| A screen that sells Carats | Stops the queue and does not touch it |
| A run ends with an error | Plays that run once more, at most two such repeats per Start. If its career is still unfinished after that, the queue stops and keeps it |
| A run is stuck | Gives up after the time limit you set (3 hours by default) |
| The emulator switches off the Accessibility service | Switches it back on, if you gave it [the permission](#4-allow-what-android-asks) |

After an interruption, **Start** goes on with the queue if the last run began less than 24 hours ago and your settings and the number of runs are the same. [Troubleshooting](TROUBLESHOOTING.md) explains each case.

</details>

## Requirements

| You need | Details |
|---|---|
| **Android** | 7.0 or newer, on a phone or in an emulator |
| **Screen** | 1080 pixels wide and at least 1920 tall, for all five scenarios (URA Finale, Unity Cup, Trackblazer, Grand Concert, Grandmasters). Taller screens are tested on one 1080x2316 phone |
| **Game graphics** | `Standard`, not `Basic` |
| **Emulator** (on a PC) | MuMu Player 12 or BlueStacks 5, both x86_64 |

<details>
<summary><b>Emulator settings</b></summary>

- Portrait mode, always forced on
- 1080 x 1920 (width x height) at 240 DPI
- 4 CPU cores and 4 GB of memory
- BlueStacks only: update to the latest version, or the game can crash. Under `Settings` > `Phone`, pick a modern high-end phone such as the Samsung Galaxy S22

Tested versions: MuMu Player 12.0 (6.5.6.0) with Android 12, and BlueStacks 5 Pie 64-bit. Other BlueStacks versions should work.

</details>

<details>
<summary><b>My screen is not 1080 pixels wide</b></summary>

1. **Phone:** switch the resolution to FHD+. On Samsung this is under `Settings` > `Display` > `Screen resolution`.
2. **No such setting?** Force it with the [resolution steps](#to-set-the-phones-resolution-to-1080p-faster-and-more-accurate).
3. **Restart UMA Auto+** if the floating button was showing while you changed the resolution.

Without the change, the app warns you and still tries. Full careers finished on MuMu at 720x1280 and 1440x2560 (240 DPI). Other phones are not tested, and Grand Concert does not start. The option `Start Basic Template Matching Test` under `Settings` > `Go to Debug Settings` > `Debug Tests` can find a custom scale that works. Open the training menu of a career before you start it.

</details>

## Instructions

### 1. Install the app

Download the file for your device from the [latest release](https://github.com/lhceist41/uma-auto-plus/releases/latest), under **Assets**, and open it. On a PC, drag the file into the MuMu or BlueStacks window. If a phone blocks the install, tap **Settings** on that message, allow it, and open the file again.

| Your device | File |
|---|---|
| Most phones, ARM emulators | `arm64-v8a` |
| Windows emulators with an x86 image, such as MuMu and BlueStacks | `x86_64` |
| Older 32-bit devices | `armeabi-v7a` |

Not sure? On a phone, try `arm64-v8a` first. If Android refuses it, take `armeabi-v7a`. On MuMu take `x86_64`: the phone file can install there too, but it runs slower.

> [!IMPORTANT]
> Download only from this repository's releases. Before you install, compare the file's SHA-256 with the one GitHub shows next to it.

Later versions [install from inside the app](TROUBLESHOOTING.md#updating-from-inside-the-app).

### 2. Pick a trainee

Open UMA Auto+. On **Home**, tap **Select Trainee Preset...**, pick a trainee you own in the game, then tap **Apply** on the scenario you want. The preset sets the scenario and the build. You can also choose a scenario and set up training, racing and skills yourself.

<img src="docs/assets/readme-preset-picker.webp" alt="The Select Trainee list in UMA Auto+, with a label for each of the five scenarios beside every trainee." width="450">

Then check the settings shown on Home.

### 3. Press Start

The button shows how many careers it plays in a row: **Start Queue (5 runs)** by default, 3 in this picture. You change the number in **Run Queue Settings**.

<img src="docs/assets/readme-app-home.webp" alt="The top of the UMA Auto+ Home page: the green Start Queue button and the chosen trainee preset." width="540">

The app can ask up to three things first:

| Message | What to do |
|---|---|
| **Poor trainee/scenario fit** | Shows only for a known bad match. Pick another preset, or tap **Start anyway** |
| **Before you start** | Lists what could end a long queue early, such as **Restore TP with Items** being off. Read it, then tap **Start anyway** |
| **Start normal automation?** | Tap **Start normal automation** |

### 4. Allow what Android asks

The first time, the app needs three permissions. After each one, go back to **Home** and press **Start** again.

| Permission | How |
|---|---|
| **Accessibility** (the bot's taps and swipes) | Tap **Go to Settings**, then **Open Settings**, and switch UMA Auto+ on |
| **Overlay** (the floating button) | Allow it for UMA Auto+ |
| **Battery** (keeps the app running) | Let UMA Auto+ skip battery optimization |

Then Android asks to capture the screen. Choose **Entire screen** if it offers a choice. After that, the floating button appears.

> [!NOTE]
> **Android 13 or newer says "Restricted setting"?** Open `Settings`, `Apps`, `UMA Auto+`, tap the three dots at the top right and choose `Allow restricted settings`. Then switch the service on again.

**On an emulator, do one more thing before a long queue.** Emulators, MuMu above all, can switch off the Accessibility service in the middle of a run, and the queue then stops. [One command](TROUBLESHOOTING.md#2-the-emulator-killed-the-accessibility-service-mumu) lets the bot switch it back on. You need it only once.

### 5. Place the button and go

1. Drag the floating button **all the way up to the top edge, a little right of the middle**. While you drag, the app shows a box there; it goes away once the button is inside. Keep the date, goal and energy at the top, the **Full Stats** button and everything from the stats down free, because the bot reads or taps them.
2. In the game, set the graphics to `Standard`. Then open one of these screens:

   | Screen | What the bot does |
   |---|---|
   | **The game's Home screen** | Starts a career itself: trainee, parents (the game's Auto-Select), deck, borrowed card, Start Career (needs **Reuse Last Launch Setup**, which is on by default) |
   | **The training menu of a career** (Rest, Training, Skills, Races) | Plays on from there |

3. Tap the floating button. You can walk away now. To stop, tap it again or press **Stop** on **Home**. In a queue, **Skip Run** on **Home** ends only the current run: its career stays in the game, and the next run plays it on.

<img src="docs/assets/readme-floating-button.webp" alt="A career screen. The floating button sits at the very top edge, a little right of the middle, marked Put it here. The date, goal and energy at the top and everything from the stats down are marked Keep free." width="270">

> [!TIP]
> Mute notifications while the bot plays, so nothing covers the top of the screen.

**It stops, hangs or cannot find your trainee?** See [Troubleshooting](TROUBLESHOOTING.md).

## Credits

UMA Auto+ is a personal fork. All original credit goes to [steve1316](https://github.com/steve1316) and the contributors of [uma-android-automation](https://github.com/steve1316/uma-android-automation). Without their engine, nothing here would exist.

| | From steve1316 | Added by UMA Auto+ |
|---|---|---|
| **Playing a career** | Screen and text reading, the scoring of training, races and events, and the framework for URA Finale, Unity Cup and Trackblazer | A skill plan that finds the best set for your points, single-star race predictions, finer Unity Cup opponent scoring, Trackblazer tuning, its own Grand Concert and its own Grandmasters |
| **Around a career** | Support-card dating schedule | Run queue, trainee rotation, overnight recovery, safer career launches, spark reroll |
| **The app** | The app itself, its Settings screens, training profiles, Racing Plan, Stop at Date | 600 presets with a picker, career results history |

steve1316's app keeps growing. It now plays Grand Concert (as Grand Live) and Grandmasters, chains careers, clears dailies and has its own race solver. UMA Auto+ takes over selected changes by hand, so it does not have everything. For the newest upstream features, use the [upstream app](https://github.com/steve1316/uma-android-automation). This fork started from version 5.4.8.

If UMA Auto+ saves you time, a star on GitHub helps other players find it.

## Before your first overnight queue

A single supervised career needs little setup. An unattended run queue is a bigger commitment, so check these first:

- **Accessibility service.** Must be enabled, and Start checks this before every launch. If MuMu or another emulator kills it mid-run, see [the Accessibility recovery steps](TROUBLESHOOTING.md#2-the-emulator-killed-the-accessibility-service-mumu), and grant the one-time repair permission described there so the bot can turn it back on itself.
- **Screen.** The bot keeps the screen on while it runs, so the screen timeout no longer matters. Pressing the power button or locking the device still stops the bot, so leave the device alone while a queue runs.
- **Notifications.** On Android 13 or newer, UMA Auto+ does not yet ask for notification permission at first launch (it is declared but not requested at runtime). If you do not see notifications from the app, check Android's app notification settings and enable them by hand.
- **Restore TP with Items** (Run Queue Settings). Off by default. With it off, a queue that runs out of TP stops before the next career, keeping the runs it already finished. Turn it on if you want an overnight queue to keep going through a TP shortfall. A separate "Allow Carats for TP Restore" toggle is on by default once you do; turn it off if you would rather the queue stop than spend Carats.
- **Reuse Last Launch Setup** (Run Queue Settings). On by default, and needed for the bot to launch a career by itself; if it is off, the bot stops at the support deck screen instead of starting the next run.
- **Discord alerts** (optional, Settings > Discord). Off by default. Turn this on if you want to hear about a stopped queue away from the device.

Start now checks several of these (Restore TP with Items, Reuse Last Launch Setup, the accessibility repair permission, notifications, and Discord alerts) before a run queue and warns if something looks likely to end a long run early. The warning never blocks you: you can choose to start anyway.

## Presets

A preset is a complete configuration for one trainee in one scenario: stat priorities and targets, racing preferences, skill plans, training-event picks, and the tuning that scenario needs. Tap the trainee card on the Home page to open the picker, expand a trainee, and apply the scenario card you want.

Applying a preset replaces the settings it ships and leaves the rest of your configuration alone, including your device timing, OCR, display and stop-point settings. [PRESETS_GUIDE.md](PRESETS_GUIDE.md) covers what a preset changes, how to read the picker's badges and advisories, and what to check when a run does not go the way you expected. Building or editing one is a separate job: see [docs/PRESET_AUTHORING.md](docs/PRESET_AUTHORING.md).

## What the bot changes on your account

- **Does it change my support deck?** It can, when it launches a career for you and **Auto-Fill Support Deck** is enabled (it is, by default). The bot presses the game's own Auto-Fill button, and the game rebuilds the deck with its own logic, which may **replace cards you placed yourself**, not just fill empty slots. On a queue this happens for every run. Turn Auto-Fill Support Deck off under Run Queue Settings to keep your hand-built deck exactly as you left it.
- **Can I set everything up myself?** Yes. Build your deck, pick your parents, start the career, then press Start in UMA Auto+ and tap the overlay button once you are on the training screen. The bot plays from there and never sees a setup screen.
- **What about the borrowed friend card?** The game forces that one: the borrow resets every career and Start Career silently does nothing while the slot is empty, so an unattended launch has to pick something. Smart Borrow (on by default) scrolls the borrow list and takes the best card it reaches from a curated list, skipping any card that would duplicate a character already in your deck and any card of the trainee you are about to run, since the game refuses both. It falls back to your strong friend card or the first valid row, verifies the formation before pressing Start Career, and stops with a clear message when no valid borrow exists. Follow trainers with strong cards to give it good options, or turn Smart Borrow off for the plain top-row pick.
- **Does it use my Alarm Clocks?** Yes, by default. If a career goal race fails, the bot retries it while the career has retries left. In careers it starts or joins before the debut, it also retries each lost G1, G2 or G3 race that is not a goal once, but keeps the career's last retry (the last two in Trackblazer) for goals and the finale. A retry uses the daily free retry or an Alarm Clock you hold. When you have neither, the bot buys a clock for 10 Carats only if Alarm Clock Carat Policy in Racing Settings covers that race (default: Never). To keep your clocks, turn on Disable Race Retries there. If you turn it on during a career, held clocks are safe from the next career on.
- **Is there a racing plan?** Yes: the Racing Plan from an earlier version of the upstream project (upstream has since moved to its Smart Race Solver, which this fork does not include), plus the smart-racing scheduler that fills fan gaps as the career runs. Most presets rely on that scheduler. Some ship a hand-built race schedule instead, for trainees whose viable race pool is too thin for dynamic scheduling: dirt specialists, near-empty Junior years, and hard fan checkpoints.

## Optional features

These are off unless you turn them on:

- **Career-end spark reroll.** Spends 30 TP once to redraw a weak spark set, then reads both sets on the game's selection screen and keeps the better one. Anything it cannot verify stops safely for you to finish by hand. It spends TP, so supervise it the first few times.
- **TP restore between runs.** When the game asks to restore TP mid-queue, restore from Toughness 30, then Star Fruit, then Carats, instead of ending the queue. Carats can be turned off in the Run Queue settings.
- **Event Boost.** Ticks "Event Boost (TP Usage x2)" before each career. Only worth it while a TP event is live.
- **Trainee rotation** in the run queue. Queue several trainees and the bot plays them in turn, each with its own preset.
- **Build-Aware Launch (advanced).** Verifies the live borrow list, deck and launch screen against what it intended to run before it spends TP, and refuses to start rather than guess. There is no fallback: if it cannot confirm the state, no career starts. It can pair with an optional [Windows companion](tools/host-companion/README.md) that adds one bounded list swipe as a last-resort recovery step and can never select a card or start a career.
- **Support-card dating schedule.** With a Group support card in the deck, takes recreation outings on the turns that advance the card's outing chain.
- **Remote Log Viewer** with a dashboard, for watching your queue and the bot's log from a browser on your PC over ADB (`adb forward`; see [Watch your queue from your PC](#watch-your-queue-from-your-pc)), **screen recording** for capturing a problem, and the **YOLOv8 stat-gain detector** for reading training gains with an on-device vision model instead of template matching.

**Record Decision Data** is on by default: the bot keeps a small per-turn record of its decisions so a career can be reviewed later. It is stored on your device only, nothing is uploaded, and it is independent of Debug Mode. Turn it off to minimize storage use.

## FAQ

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

## Documentation

| Document | What it covers |
|---|---|
| [TROUBLESHOOTING.md](TROUBLESHOOTING.md) | Stops, stuck screens, unsupported resolutions, and how to report a bug |
| [PRESETS_GUIDE.md](PRESETS_GUIDE.md) | What a preset changes, how to choose one, why some look unusual |
| [HOW_IT_WORKS.md](HOW_IT_WORKS.md) | The decision engine, training scoring, racing, items, and per-scenario logic |
| [CHANGELOG.md](CHANGELOG.md) | Version-by-version changes |
| [CONTRIBUTING.md](CONTRIBUTING.md) | What belongs in the repository, and the publication rules |

## Device setup extras

### To set the phone's resolution to 1080p (faster and more accurate)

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

### Watch your queue from your PC

The Remote Log Viewer includes a dashboard: the run the queue is on, what the bot is doing, the career's date, stats, energy and mood, each run's result, and how the session ended. It is off by default and only shows what the bot is doing; its one control is **Stop after this career**, described below. It can be opened only on the device itself or from a computer connected to it over ADB, and only while Start is on.

1. In UMA Auto+, open **Settings**, then **Debug Settings**, and turn on **Enable Remote Log Viewer**. Note the **Server Port** (9000 by default).
2. Press **Start**. The access code appears under **Remote Log Viewer** on the Debug Settings page. It changes each time you press Start.
3. Connect your PC to the device:
   - **MuMu on Windows:** download `UMA-Auto-Plus-Open-Dashboard.zip` from the [latest release](https://github.com/lhceist41/uma-auto-plus/releases/latest), right-click it, choose **Extract All**, and double-click `open-dashboard.cmd` in the new folder. It finds MuMu's own adb, connects to MuMu's ADB port (`127.0.0.1:16384`), forwards your Server Port (9000) and opens the page, so you can skip step 4. Windows may warn that the script is a downloaded file: choose **Run**, or **More info** and then **Run anyway**. If your ADB port or Server Port is different, open a Command Prompt in the extracted folder and run `.\open-dashboard.cmd -Endpoint 127.0.0.1:<ADB port> -Port <Server Port>`. Add `-DryRun` to see what it would do without running anything.
   - **MuMu by hand, in PowerShell (any version):** find the ADB port in MuMu's settings (for example `16384`). A plain `adb` is usually not recognized on Windows, so use MuMu's own copy with its full path: `& "C:\Program Files\Netease\MuMuPlayerGlobal-12.0\shell\adb.exe" connect 127.0.0.1:16384` (the folder name can differ by MuMu version).
   - **Phone:** connect by USB with USB debugging on, or pair with Wireless debugging.
4. Skip this step if you used the helper. Otherwise forward the port, with your Server Port on both sides: with MuMu's copy in PowerShell, `& "C:\Program Files\Netease\MuMuPlayerGlobal-12.0\shell\adb.exe" -s 127.0.0.1:16384 forward tcp:9000 tcp:9000`; for a phone, `adb forward tcp:9000 tcp:9000`.
5. Open `http://localhost:9000` in your PC's browser (the helper does this for you) and enter the access code. **Full log** on the dashboard opens the log viewer.

**Stop after this career.** While a queue is playing a career and another run is still to come, both the dashboard and Home show a **Stop after this career** button. Confirm it and the bot finishes the career it is playing, including its end steps, then pauses the queue; press **Start** within 24 hours to continue with the next run. **Cancel stop** withdraws the request before that career ends. It is not offered between runs, in a single run or on the last run. A plain **Stop** in the middle of a career also keeps your place: **Start** within 24 hours finishes that career and continues the queue, and **Discard** on Home starts over. Both need Run Queue on, the same number of runs and the same settings ([details](TROUBLESHOOTING.md#8-the-queue-paused-after-a-career-or-you-pressed-stop)).

### To view logs in real time

To report a bug, tap **Share bug report** under the log on Home: it packs your newest logs into one file for the share sheet, or **Save bug report to phone** keeps it in a folder you pick (see [TROUBLESHOOTING.md](TROUBLESHOOTING.md)). The bot also writes a log file per career, which you can pull from a PC. To watch live instead:

1. Install `Android Studio` and open any project so the `Logcat` console appears at the bottom.
2. Connect your device:
   - **USB:** enable `Developer Options` and `USB Debugging`, then connect by cable.
   - **Wireless:** enable `Wireless debugging` in Developer Options and pair with the code or QR.
   - **Emulators:** enable the emulator's ADB option (usually `127.0.0.1:5555`). If Android Studio still does not see it, run `adb connect 127.0.0.1:5555` from a terminal. `adb disconnect` first gives you a clean slate. On MuMu, use its own ADB port and its own adb (full path in [Watch your queue from your PC](#watch-your-queue-from-your-pc)).
3. Select your device in Logcat's device dropdown.
4. Filter with `package:com.lhceist41.uma_auto_plus [UAA]`, or just `[UAA]`.

## For developers

This project is a React Native frontend configured via Expo over a Kotlin and OpenCV backend.

1. Clone or download the repository.
2. The YOLOv8 model file `best.onnx` ships in `android/app/src/main/assets/`. Without it the YOLO stat detection feature does not work; template matching still functions as a fallback.
3. Run `yarn install` from the root directory to install frontend dependencies.
4. Run `yarn start` (or `npx expo start`) for the Metro server.
5. Format and lint with `yarn format` (`yarn format:tsx` runs Prettier over `**/*.tsx` only, so plain `.ts` files are not covered; `yarn format:kt` runs Ktlint against [android/.editorconfig](./android/.editorconfig)).
6. `yarn android` compiles and installs on a connected device. `yarn build` produces a release APK.

> [!NOTE]
> Do not run the React Native shell app directly from Android Studio. Always rely on the Expo Metro bundler for correct bridging.

## Technologies Used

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

## Disclaimer

This project is purely for educational purposes to learn about Android automation and computer vision - basically a fun way to practice coding skills. Any usage is at your own risk. No one will be responsible for anything that happens to you or your own account except for yourself. Using third-party tools with the game can lead to item removal or account suspension under its terms of use.

## License

Licensed under the GNU General Public License v3.0. See [LICENSE](LICENSE).
