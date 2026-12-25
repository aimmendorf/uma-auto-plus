# Troubleshooting

Common issues and how to fix them. If none of this helps, open an issue (see [Reporting a bug](#reporting-a-bug)) and **attach a log file**: that's the single most useful thing for diagnosing a stop.

## The bot stopped or got stuck

Most stops come down to one of the cases below.

### 1. Unsupported screen resolution

The bot supports screens **1080 pixels wide and at least 1920 tall**: 1080×1920 at 240 DPI, or a taller 1080-wide phone such as 1080×2316. Grand Concert works on these screens too, tested on one 1080×2316 phone. On any other width the bot warns that the screen is not supported. It reads those screens at 1080 wide and maps its taps back, and finished full careers on MuMu at 720×1280 and 1440×2560 at 240 DPI, but other phones are not tested, and Grand Concert still refuses to start on them. If your phone is not 1080 wide, switch its screen resolution to FHD+ (for example on Samsung: **Settings → Display → Screen resolution**), set your emulator to 1080×1920 (see the resolution steps in the [README](README.md#to-set-the-phones-resolution-to-1080p-faster-and-more-accurate)), or use the option `Start Basic Template Matching Test` under **Settings → Go to Debug Settings → Debug Tests** to find a working custom scale.

The advanced Veteran Roster Scan and Veteran Inspiration debug tests need exactly 1080×1920; taller screens do not work for them.

On a phone, the floating button must not sit over the goal banner at the top of the career screen or over the stats and buttons at the bottom. At Start the bot checks the button's saved position and logs an `[OVERLAY]` line when it may cover them: drag the button all the way up to the top edge, a little right of the middle.

### 2. The emulator killed the Accessibility service (MuMu)

MuMu — and some other emulators — silently disable the Accessibility service mid-run to save resources. When that happens, the bot's taps and swipes stop landing even though the screen still updates, so it looks "frozen" on a perfectly normal screen, or an overnight queue quietly dies.

The bot can heal this on its own, but only if it's allowed to re-enable the service. Grant the permission **once**:

```
adb shell pm grant com.lhceist41.uma_auto_plus android.permission.WRITE_SECURE_SETTINGS
```

Run it from a PC with `adb`, or from the device itself using **aShell You + Shizuku** (the same tools used for the resolution steps in the README). On MuMu, if `adb` is not recognized, open **Command Prompt** (type `cmd` in the Start menu, not PowerShell) and use MuMu's own copy in front of the command: `"C:\Program Files\Netease\MuMuPlayerGlobal-12.0\shell\adb.exe" -s 127.0.0.1:16384 shell pm grant com.lhceist41.uma_auto_plus android.permission.WRITE_SECURE_SETTINGS` (the folder name can differ by MuMu version; the port is in MuMu's settings). Without this grant, the bot can't recover when the emulator kills the service, and unattended runs will stop the first time it happens. Home shows whether the permission is granted.

MuMu can also leave the service switched on while the bot's taps silently stop landing. No fix from inside the app is known for that: when restarting the service changes nothing, the bot stops the queue and says its taps stopped having any effect. Restart MuMu (or the device), then press Start again.

> [!TIP]
> On MuMu, turning off background resource throttling and any "smart" power-saving makes the service death much rarer in the first place.

### 3. The trainee rotation can't find a trainee

If you use the run queue's trainee rotation and it stops with `Trainee '...' not found`, the bot scanned your roster and couldn't match the trainee you queued. Check that:

- You actually **own** that trainee — the rotation picks from your in-game roster, not from the preset list.
- The trainee's name in the rotation matches the in-game name.

### 4. "Nothing was started: each session needs a fresh Start in UMA Auto+"

Tapping the floating overlay button by itself cannot start a new automation session. If the log shows this line, the notification reads "Not started, and nothing was spent: this start did not come from the Start button in UMA Auto+", or the app otherwise refuses to resume after only tapping the overlay, open UMA Auto+ and press `Start` there first; the overlay button then finishes setting up automation on the training screen as usual.

### 5. "Not started, and nothing was spent"

UMA Auto+ can refuse a Start rather than risk a career on the wrong settings or a settings file it cannot trust. Either way, nothing is spent and no career is touched.

- **The start did not come from UMA Auto+.** If the notification says the start, or the rotation queue, did not come from the Start button in UMA Auto+, open UMA Auto+ and press Start there, then tap the overlay button.

- **The settings did not reach the bot.** If what the bot is about to use does not match what UMA Auto+ just checked when you pressed Start, it refuses instead of running on the mismatch. This refusal shows no dialog: the notification reads "Not started" and gives the reason, and the app's message log has the same line in red. Force stop UMA Auto+ (Android Settings, Apps, UMA Auto+, Force stop), reopen it, turn its accessibility service back on if it was switched off, then press Start again.
- **The settings file could not be verified.** If UMA Auto+ cannot safely use its saved settings file, it refuses the same way. If your device's storage is full, free some space first, then force stop and reopen UMA Auto+ as above. Reopening checks the file again and restores it from the last good backup if it is damaged; a damaged file is renamed and kept next to the current one (as `settings.db.corrupt-<time>`) rather than deleted, though reaching it needs a rooted device or a debug build, so it is not something most players can pull themselves. If this message keeps coming back, please report it as a bug with your usual log file attached (see [Reporting a bug](#reporting-a-bug)).

### 6. "The game ended its session", "the game stayed on a screen the bot does not know" or "the game kept showing its loading or Connecting screen"

When the game sits idle for a long time, for example overnight, it ends its session and shows a **Session Error** whose only button is Title Screen. Between runs, the bot taps Title Screen itself only when no career is in progress: you pressed Start with the game on its home screen and the queue was not resuming a career, or the previous career finished and the game got back to its home screen. It then taps through the title screen, closes the notices the game shows after logging in, and launches the career. It does this once per launch, and a second Session Error stops the queue. With a career in progress the queue stops with "the game ended its session and needs to go back to its title screen": tap Title Screen in the game, wait for its home screen, then press Start in UMA Auto+.

In the same no-career situation, if the bot cannot recognise the game's screen, it brings the game back to the front once (starting it again if it had closed) and starts the launch over. If the game still shows nothing the bot knows, the queue stops with "the game stayed on a screen the bot does not know, even after UMA Auto+ tried to reopen it": close the game fully (swipe it away in Recent apps), open it again, then press Start in UMA Auto+.

The title screen is recognised only on screens with a 16:9 or taller shape, such as 1080×1920, 1440×2560 or 1080×2316.

If the game stays on its loading or Connecting screen for 10 minutes during a queue run and shows no error, the queue pauses at that run with "the game kept showing its loading or Connecting screen for 10 minutes with no error". The bot taps nothing on that screen. Close the game fully (swipe it away in Recent apps) and open it again; if it stays stuck, restart the emulator or device. Then press Start in UMA Auto+ within 24 hours, with Run Queue on, the same number of runs and the same settings, to continue the queue at that run. If the loading screen sticks while the bot is getting to the next career, the queue stops with "the game kept showing its loading or Connecting screen, with no error, for longer than the bot waits for it"; do the same before you press Start again.

### 7. The game asked to download additional data

After a game patch the game can ask to download additional data. The bot taps **OK** (never Cancel) and waits, tapping nothing, for up to about 10 minutes for the download to finish, between runs and during a career. If the game instead forces a **Data Update** in the middle of a career (its only button is **Title Screen**), the bot stops safely without tapping anything. Tap **Title Screen**, let the game reload and any download finish, then press Start again. If the queue stops asking you to answer the game's data prompt, do the same: tap **OK** or **Title Screen**, let any download finish and press Start again. The stopped queue stays saved for 24 hours: **Start**, with Run Queue on, the same number of runs and the same settings, finishes the career in progress with its own trainee's settings and then goes on with the queue. To start over instead, tap **Discard** on Home.

### 8. The queue paused after a career, or you pressed Stop

If you used **Stop after this career** (on Home or on the dashboard), the bot finished that career and paused the queue on purpose: Home says "Queue paused after run 2/4" and the notification says you paused it. Press **Start** within 24 hours, with Run Queue on, the same number of runs and the same settings, to continue with the next run. If you apply another preset or change the scenario, a training, racing, skill, event or Run Queue setting, or a bot setting on the main Settings page such as **Stop at Date** or **Wait Delay**, the queue cannot be resumed: Home says so, and pressing **Start** begins a new queue at run 1. Changing the setting back first keeps the queue. With a trainee rotation only the Run Queue settings count. An app update can drop the saved queue too. An in-app update is refused while a paused queue is saved; resume or discard it on Home first.

If you press **Stop** while a career is playing, the queue keeps your place for 24 hours, counted from when that run last started. **Start**, with Run Queue on, the same number of runs and the same settings, finishes that career with its own trainee's settings and then goes on with the queue. To start over instead, tap **Discard** on Home. A Stop pressed while the bot is launching the next run counts as your Stop too: the queue is kept, and **Start** continues with that run. A Stop during the wait between two runs keeps the queue as well; the next career has normally started by then, and **Start** plays it from there. A Stop after the queue's last career has finished ends the queue.

Before a career it did not start itself plays its first turn, the bot checks the career screen. If the screen shows a Unity Cup, Trackblazer, Grand Concert or Grandmasters career and the run's settings are for another scenario, it stops and keeps the career: tap **Discard** on Home if a saved queue is shown there, then select a preset for that career's scenario (switch **Rotate Trainees** off first, or Start uses the rotation's preset again), or finish the career in the game. A URA Finale career has nothing on that screen to recognise it by, so the bot cannot catch one this way: before you press **Start** on a URA Finale career in progress, check that your preset is for URA Finale.

If the career in the game belongs to a trainee who is not in your rotation, the bot stops the same way and keeps the career, rather than finish it with another trainee's settings. The card reads "Queue paused" and "the trainee in the career was not the one the rotation expected", and asks you to check the rotation list, return the game to its home screen and press Start. Finish that career in the game yourself, or fix the rotation list, before you press Start. A changed rotation list starts a new queue at run 1.

If the game's daily reset (or another interruption) stops a finished career's Finish and the game is back within about half a minute, the bot stops without tapping anything and does not count that career as done. The card reads "Queue paused", "the game's daily reset or another interruption stopped the career's Finish. The career is kept, and Start finishes it." Press **Start** within 24 hours, with Run Queue on, the same number of runs and the same settings, and the bot finishes that career first. Finishing it by hand instead can make the queue play one career too many. With Run Queue off, the card reads "Career not finished" and Start does the same. If the game takes longer than about half a minute to come back, the bot may report the queue as finished ("Completed") while the career is still open in the game: open the game, and if the career is still there, press **Start** and the bot finishes it.

### 9. The bot misses a button near the game's left edge

Android's floating accessibility button (the "U+" bubble) can sit over the game's left edge. Drag it elsewhere, or switch the accessibility shortcut to a gesture.

## Grand Concert

The bot pages the Scenario Select carousel to Grand Concert like any other scenario, so it works with
the run queue, trainee rotation, and automatic TP restore the same as URA Finale, Unity Cup,
Trackblazer, or Grandmasters. Once the career is running, the scenario's own systems are automated on top of the shared
career loop: the lessons, all five concerts, and the career-end sequence, which spends leftover lesson
points, buys the career-end skills, handles the spark set, and walks the game back to the home screen
without you.

If the Lesson shop shows something it doesn't recognize mid-visit, it backs out to the career screen
without spending and tries again on a later turn; your career and queue are unaffected.

If a concert screen still isn't recognized after a few retries, the bot stops the run with the career
untouched, and the rest of the run queue stops with it, because the game holds only one career at a
time. It names the concert flow and how many attempts it made, not the exact screen. Handle that screen in the game and return to the career
screen, then press Start in UMA Auto+ and tap the overlay button to finish the same career. Nothing is
spent when that happens.

## Grandmasters

The bot plays Grandmasters with the run queue, trainee rotation, and automatic TP restore, like the
other scenarios. [How It Works](HOW_IT_WORKS.md#13-scenario-grandmasters) explains what it does in a
career.

**"... it could not enter the Grandmasters special race after several tries."** The career is kept.
Finish the special race in the game, then press Start in UMA Auto+ and tap the overlay button.

**"... the top of the screen stayed covered, so Grand Concert could not be told from Grandmasters."**
This also happens with Grand Concert selected. The career is kept. Clear any notification or overlay
at the top of the screen, then start the bot again.

**A lost Growth Race, WBC or SWBC was not retried with a new Alarm Clock.** For these three races the
bot buys a clock only when **Disable Race Retries** is off, **Alarm Clock Carat Policy** is **Always**
and the career has a retry left. **Always** spends 10 carats on every Alarm Clock prompt, in every
race. Losing one of them does not end the career.

## Skills aren't bought, or the wrong event option is picked

Apply a **preset** for the trainee you're running: on **Home**, tap **Select Trainee Preset...**, tap the trainee (and outfit), then tap **Apply** on the scenario you're running; applying a preset also sets the scenario. The presets carry the skill-purchase plans and, for most trainees, per-event choices; the rest use the automatic option reader. Without one, the bot falls back to generic scoring.

## The Racing Plan is missing information

Older saved defaults can lack information the bot needs, causing it to ignore the whole plan. Newly generated defaults include that information, but saved and imported plans are not automatically repaired. The default still contains all races and can have scheduling conflicts.

Before replacing an affected plan, use **Settings > Settings Management > Export Settings** and save a copy through the share dialog, or use **Save to Phone** next to it to keep the file in a folder you choose. Keep a record of the races and dates you want; importing the old export later will also restore its incomplete plan.

On **Racing Plan**, use **Clear** to remove the entire current selection, then pick the required races and dates again. Search, minimum fans, terrain, grade and distance filters limit the visible list; OP and Pre-OP races are excluded. If a wanted race is unavailable, keep your saved copy rather than substitute a different race. **Add All** replaces the entire plan with the currently filtered list, including new priorities; it does not append to your selection or restore the previous schedule. Review the resulting selections and plan check before use. Readable data can still have same-turn conflicts or consecutive-race warnings.

## Updating from inside the app

The **Update** button in the **Update Available** dialog downloads the new release for your device and hands it to Android's installer. Android then shows its own confirmation: tap **Install**. UMA Auto+ closes while it updates; open it again afterwards.

The first time, before anything is downloaded, the dialog asks you to allow UMA Auto+ to install apps: tap **Open settings**, turn on **Allow from this source** on Android's **Install unknown apps** screen, go back, and tap **Continue** in the dialog. If you denied it, open **Android Settings**, then **Apps**, then **UMA Auto+**, then **Install unknown apps** (on some devices it is under **Special app access**), turn it on, then tap **Update** again. You can also use **Open release page** to download the file in your browser instead.

The update is refused while the bot is running, while Start is armed (the overlay button is showing), or while an interrupted queue is saved. Press Stop first, or resume or discard the saved queue on Home.

## Watch your queue from your PC

The dashboard is part of the Remote Log Viewer, which is off by default. It only shows what the bot is doing, and it can be opened only on the device or from a computer connected to it over ADB. The steps are in [README.md](README.md#watch-your-queue-from-your-pc): turn on **Enable Remote Log Viewer** under **Settings**, **Debug Settings**, press **Start**, then open the dashboard and enter the access code shown on the Debug Settings page. On Windows with MuMu (releases from 1.7.0 on), download `UMA-Auto-Plus-Open-Dashboard.zip` from the [latest release](https://github.com/lhceist41/uma-auto-plus/releases/latest), extract it and double-click `open-dashboard.cmd`; it connects to MuMu, forwards the port and opens the page. Windows may warn that the script is a downloaded file: choose **Run**, or **More info** and then **Run anyway**. Otherwise follow the manual steps in the README. A plain `adb` is usually not recognized on Windows; MuMu's own copy is at `C:\Program Files\Netease\MuMuPlayerGlobal-12.0\shell\adb.exe` (the folder name can differ by MuMu version), so in PowerShell run `& "C:\Program Files\Netease\MuMuPlayerGlobal-12.0\shell\adb.exe" connect 127.0.0.1:16384` and then the same path with `-s 127.0.0.1:16384 forward tcp:9000 tcp:9000`, using the ADB port from MuMu's settings and your Server Port on both sides.

- **The page does not open.** The viewer runs only after Start is pressed and stops when you press Stop. Forward the port again after MuMu or the phone restarts, and use the same port on both sides. On MuMu, double-clicking `open-dashboard.cmd` again repeats the connect and forward steps. If it says `open-dashboard.ps1` is missing, extract the whole zip first. If it cannot connect, check the ADB port in MuMu's settings and run `.\open-dashboard.cmd -Endpoint 127.0.0.1:<ADB port>` from a Command Prompt in its folder.
- **The code is refused.** The code changes each time you press Start; enter the one shown now on the Debug Settings page.

## Reporting a bug

A useful report includes the bot's **logs**. The easiest way: on **Home**, tap **Share bug report** under the log. The app builds one zip file with the newest career logs, the current log, your settings (without your Discord token or ID), your app version and your device, then opens Android's share sheet. Choose Discord or any other app and add a line about what happened. To keep the file on your phone instead, tap **Save bug report to phone** and pick a folder such as Downloads. Both buttons are also at the top of the Settings page. The app sends nothing by itself.

If you prefer to pull the log from a PC instead, the bot writes one file per career to:

```
/storage/emulated/0/Android/data/com.lhceist41.uma_auto_plus/files/logs/
```

Pull the most recent file (named `<Trainee>_<timestamp>.txt`) and attach it to your issue. From a PC:

```
adb pull "/storage/emulated/0/Android/data/com.lhceist41.uma_auto_plus/files/logs/<filename>" .
```

Then open an issue with the log, your device/emulator and resolution, the scenario and preset you ran, and what you expected versus what happened.
