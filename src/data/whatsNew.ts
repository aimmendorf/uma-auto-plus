/** One release's highlights for the "What's new" dialog: plain one-line sentences, in the order they are shown. */
export interface WhatsNewEntry {
    highlights: string[]
}

export const RELEASE_NOTES_BASE_URL = "https://github.com/lhceist41/uma-auto-plus/releases/tag/"

/**
 * Highlights by app version (the version name, for example "1.6.0"). A version without an entry shows
 * no dialog. To announce a new release, add its entry here.
 */
export const whatsNewEntries: Record<string, WhatsNewEntry> = {
    "1.10.4": {
        highlights: [
            "Fixed: a repeating turn gets one Rest before the bot gives up (not on a race day), a hung game is reopened more reliably, and a slow skill evolution screen stops the queue less often.",
            "Changed: in careers the bot starts from now on, a lost G1, G2 or G3 race that is not a career goal is retried once if the career has a retry to spare, with the free retry or an Alarm Clock you hold. Buying a clock for 10 Carats needs an Alarm Clock Carat Policy that covers the race (default: Never).",
            "Changed: presets and trainee rotation now leave Disable Race Retries as you set it. Turn it on to keep your Alarm Clocks. If you had it on before this update, make sure it is still on.",
            "Fixed: gold skill prices include lower tiers you do not own (thanks to aimmendorf), a skill tap is repeated only after a check that it missed, and with the Pre-Finals skill plan on the bot also buys skills on the first finale turn when turn 72 is a goal race.",
            "Fixed: if the app closes after the queue's last career has finished, the next Start no longer plays that career again.",
            "Changed: the bot stops when earlier skill picks may still be selected at career end.",
            "Fixed: with Treat Planned Races as Mandatory on, the bot scrolls through the race list for a planned race, a planned Japanese Derby no longer turns into the Oaks (same course, now told apart by fans), and the log says so if it does not find the race.",
            "Fixed: a trainee rotation no longer replaces your own settings, and an Alarm Clock Carat Policy change made while its queue runs now holds.",
        ],
    },
    "1.10.3": {
        highlights: [
            "Fixed: the Agnes Tachyon event's \"Research Gauge UP!\" popup is closed with Next in Daily Races, Team Trials and the Daily Legend Race, so Daily Races no longer stop on it.",
            "New: skill plans buy gold skills marked \"Ready to evolve!\" first, and a new Evolve Skills On Completion setting (on by default) lets you turn career-end evolution off.",
            "New: presets for Daiichi Ruby and Symboli Kris S in all five scenarios, 600 presets in all.",
            "Fixed: Daily Races, Team Trials and the Daily Legend Race check those dialogs on a fresh screen before tapping and wait when another dialog covers it.",
            "Fixed: Grandmasters picks the fragment colour in \"A Change of Pace with the Goddesses\" to fit its tree, absorbs Wisdom during summer camp, and tells empty Fragments slots from unreadable ones.",
        ],
    },
    "1.10.2": {
        highlights: [
            "Fixed: when the bot resumes a career at Start, it backs out of a restored dialog or the mid-career Skill List instead of committing the turn or looping, and Stop now always wins over skipping to the next queued career.",
            "Fixed: Grand Concert reads the exact date before it opens Lessons, opens Lessons at most once per turn (also across Stop and Start), keeps your stats current on pre-debut turns, and is only assumed when the screen really shows it.",
            "Fixed: the bot never buys an Alarm Clock between queued careers or in non-career runs, and after a crash the queue pauses on a still unfinished career, and pressing Start finishes it under its own run instead of playing it under the next preset.",
            "Fixed: a Stop at Date set inside pre-debut is no longer skipped after you resume a career before its debut: the bot stops at the first date it can read once the target has passed. With several targets the earliest wins.",
            "Fixed: when buying skills, the bot taps Learn only on a freshly checked confirmation and treats a Learn tap that does not go through as failed.",
            "Fixed: the support deck label is read more strictly, and a misread label no longer starts a career on a guessed deck.",
            "Fixed: Auto-Select in Legacy Select works on phones with smaller text when the queue starts from Home.",
            "New: release APKs are now scanned on VirusTotal.",
        ],
    },
    "1.10.1": {
        highlights: [
            "Fixed: a Grandmasters career you start by hand is no longer stopped on its first turns as Grand Concert, and resuming one with \"Wisdom Ready\" on the Tree no longer stops it either.",
            "Fixed: with URA Finale, Unity Cup or Trackblazer selected, a Grandmasters or Grand Concert career is now stopped, also when the top of the screen is covered.",
            "Fixed: with Grandmasters or Grand Concert selected, a stop now says when the top of the screen stayed covered, and the career is kept.",
            "Fixed: queued careers with a renamed support deck no longer stop before Start Career.",
        ],
    },
    "1.10.0": {
        highlights: [
            "The bot now plays whole Grandmasters careers, from the first turn to the final race: it reads the fragment slots, absorbs Divine Wisdom and plays the Growth Race, WBC and SWBC special races and the final.",
            "Every trainee has a Grandmasters preset, 590 presets in all, and a lost Grandmasters race follows your Alarm Clock and retry settings.",
            "A race that freezes after Skip is restarted instead of waiting out its time limit, and the race list search recovers when scrolling lands on an empty page.",
            "Preferred Terrain and Preferred Race Distances moved to Racing Settings, work without the Racing Plan, and standard racing now follows them.",
            "Safer Alarm Clock limits: Disable Race Retries also stops Alarm Clock purchases, and unexpected purchase dialogs between runs are cancelled.",
            "The queue counts a finished career once, even across restarts, runs that are not careers no longer try to finish one, and a career run that keeps failing pauses the queue with its career kept.",
            "A trainee rotation can give each trainee its own Support Deck and Preferred Borrow.",
        ],
    },
    "1.9.1": {
        highlights: [
            "The bot keeps up with the game's latest update: after a career it picks on the new Skill Evolution screen and taps through the \"EVOLVED!\" animation instead of stopping the queue, and it closes the monthly Club ranking popup.",
            "New presets for Twin Turbo, Mr. C.B. and Shinko Windy, with game data for game version 1.36.0.",
            "Before a goal race of 3000m or longer, a trainee short on Stamina rests when Stamina training is too risky instead of training something else, and a Speed training that is too risky no longer makes the bot rest before it has read the other trainings.",
            "A race planned as mandatory in the Racing Plan is entered by name even with fan farming off, and extra races respect the G1 trophy gate.",
            "Safer stops: Session Errors during a career, Carat purchase and age prompts, Data Update and unplayable scenarios stop the bot with a clear reason and tap nothing, and the queue report names the screen it got stuck on.",
            "A stopped queue resumes only with the settings it started with, and a run that cannot reach its career stays pending for the next Start.",
        ],
    },
    "1.9.0": {
        highlights: [
            "The bot now reads every screen at a fixed 1080-wide size and maps its taps back to the real screen, and finds labels when the game draws text slightly smaller. Grand Concert still needs a 1080-wide screen.",
            "Training gains are read more reliably: repeated digits, gold gains and small side gains are read whole, and a gain the bot cannot read is estimated on the low side. Spark rerolls compare two reads of the spark list first.",
            "Fewer stops after the daily reset, on slow screens between careers, and when Android says the game isn't responding.",
            "One or two turns before a goal race of 3000m or longer, the bot buys a recovery skill if the trainee owns none that suits their running style, and trains Stamina when it is too low, for trainees whose goal races it knows.",
            "New, off by default: Buy the Daily Sales in Settings, only when every item costs Monies. The progress notification now updates silently instead of popping up over the game every turn.",
            "Six new support cards, presets for Daitaku Helios and the new Mejiro Ryan and Ines Fujin outfits, and the four farming presets are removed.",
        ],
    },
    "1.8.0": {
        highlights: [
            "New, off by default: Daily Legend Race in Settings. After Daily Races or Team Trials it races your free daily Legend ticket once, on the legend you pick, and never buys a ticket.",
            "Rewards and Club also run after the last career of a run: Collect Missions and Presents and the Club item request, when they are on.",
            "A run queue started on the Club screen no longer stops: the bot taps Home once and goes on.",
            "The Club item request reads Winner's Sash counts more reliably: a name cut off at the front reads as unknown, two different counts for one sash keep the larger, and the two sashes you hold fewest of are read again before asking.",
            "Hokko Tarumae, three newly released outfits (Narita Brian, Satono Diamond, Kitasan Black), six support cards and updated skill rankings are in. The four trainees have presets for all four scenarios (research-graded).",
            "A race forced by a turn-start fans popup is kept for that turn, and tall 1080-wide phones find the fan and trophy goal counters at slightly smaller sizes.",
        ],
    },
    "1.7.5": {
        highlights: [
            "On long runs on MuMu the bot now frees its unused memory itself, because Android 12 stopped doing it.",
            'Team Trials taps past the "NEW HIGH SCORE!" banner and closes the "Story Unlocked" dialog instead of stopping, and passes the weekly class result screen. Daily Races waits for its results and reads an empty ticket counter correctly.',
            "Grand Concert skill points are saved for an offered gold skill, which is bought as soon as it is affordable, and spent before the Finals instead of staying unspent.",
            "New, off by default: Rewards and Club in Settings. After Daily Races or Team Trials the bot can collect Missions and Presents and make a Club item request (shoes, a Winner's Sash, or the sash you hold fewest of). It never donates.",
            "On 1080-wide phones that draw the game's text smaller, labels are now read at slightly smaller sizes. The log warns at Start when the screen capture is smaller than the screen, and Home warns when a 1080x1920 screen is not at 240 DPI.",
            "The story event's Event Home popup and the first-time New Scenario popup are closed, and the Trackblazer shop is waited for.",
        ],
    },
    "1.7.4": {
        highlights: [
            "Daily Races spends all your tickets in one multi-race, and Team Trials plays matches until your Race Points run out or your Max Matches Per Session is reached. Opponent To Pick has a Random choice.",
            "A frozen game is restarted in careers, Team Trials and Daily Races. On Android 14 and newer the bot can only bring the game back to the front.",
            "Grand Concert uses the Infirmary now, and when the concerts are behind schedule it trains instead of racing while enough race turns are left to earn the fans for the next goal.",
            "A Recreation date the bot cannot start is closed and it rests instead, so low energy no longer repeats the same turn.",
            "Careers log one plain line per race saying which race and why.",
            "Fewer false stops on healthy rests and outings, one tap per training tab, and better gain, stat and score reads.",
            "A stopped run queue resumes on the right slot and run, and Start works from Legacy Select or Support Formation. Share bug report on Home and Save to Phone in Settings make bug reports easy.",
            "The trainee scan reads the last roster row on tall phones. Zenno Rob Roy's URA Finale preset is validated, and several event and preset fixes are in.",
        ],
    },
    "1.7.3": {
        highlights: [
            "Zenno Rob Roy has presets for URA Finale, Unity Cup, Trackblazer and Grand Concert (research-based).",
            "More training events are recognized: those of Daiwa Scarlet's and Vodka's newest outfits, of the [Are You Merry?] Air Groove and [Glad Tidings] Narita Brian support cards, and of Sakura Laurel's support cards. Before, the bot took the first option for them.",
            "The bot no longer takes a trainee's other outfit when the game's name banner is read with a small slip. If the only outfit you own is another one, the run still stops before Start Career and tells you which preset to pick.",
        ],
    },
    "1.7.2": {
        highlights: [
            "Grand Concert plays on phones: on screens 1080 pixels wide and taller than 1920 the bot plays Grand Concert careers, finale included, and can reroll sparks at the end.",
            'The Grand Concert tutorial\'s "Are you sure?" question is answered, so the bot no longer reopens its menu over and over.',
            "The app's screens fit phones: pages, the menu and the Home log no longer hide behind the navigation bar, the last preset trainee and the Grand Concert Quick Mode option can be tapped, and the keyboard no longer covers the log search.",
            "The Alarm Clock option names are readable in dark mode, page titles and Settings buttons are no longer cut off, and the reset dialog in Settings shows its full text.",
            "A goal that needs a G1 race, or a race of G3 or Pre-OP grade or higher, now enters only races that count for it, and close to its deadline it also enters one marked with a single star instead of ending the career.",
            "Restore TP with Items, Allow Carats for TP Restore and Auto-Reroll Sparks show in Run Queue Settings without a run queue.",
        ],
    },
    "1.7.1": {
        highlights: [
            "Start no longer freezes on phones with Android 14 or newer.",
            "Careers run on phones now: on screens 1080 pixels wide and taller than 1920 the bot places its taps and reads correctly. Grand Concert needs 1080x1920 for now and stops before Start Career without spending TP on other sizes.",
            "A run on a phone that stops because Android stopped delivering the bot's taps now tells you to turn UMA Auto+ off and on again in Settings > Accessibility.",
            "The opening \"Would you like to skip this scene?\" question on a fresh game install is answered, and a cinematic that ends mid-tap no longer stops the run.",
            "A \"+4\" training gain is no longer read as \"+41\".",
            "The bot no longer buys a skill's upgrade while logging it as the negative (×) skill, and never fills rank spending with negative skills.",
            "Phone setup is easier: Android lists the accessibility service as UMA Auto+ (if you turned it on, it stays on), and the Home page and log say which screens work and warn when the floating button may cover what the bot reads.",
            "Dialogs, like this one, use the screen width instead of a narrow column.",
        ],
    },
}

/** The release notes page for a version. */
export const releaseNotesUrl = (version: string): string => `${RELEASE_NOTES_BASE_URL}v${version}`
