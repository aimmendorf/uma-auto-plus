# Post-career overlay fixture provenance

Full-resolution (1080x1920) captures of post-career overlays that have no generic
Next/OK/Close/Confirm button and would otherwise fall through to UNKNOWN on the way back to Home.
Ground truth for the pixel probes in `utils/PostCareerScreenProbes.kt`.

| Fixture | Shows |
|---|---|
| event_points_rewards_summary.png | The event-period "REWARDS" points summary: big teal "REWARDS" title, the running event logo, two full-width lime section-header bars ("Event Points obtained" and "Progress"), the points tally, and the event-story progress row. A full-screen tap-to-advance overlay with no Next/OK/Close/Confirm button. |
| skill_evolution_cutin_now.png | The post-career "EVOLVED! <skill>" cut-in after confirming Skill Evolution: pink radiant backdrop, angled yellow "EVOLVED!" badge, tilted pink skill banner ("Entrance of the Centurial Overlord!"), and the pulsing "TAP" prompt faded out. |
| skill_evolution_cutin_tap.png | The same post-career "EVOLVED! <skill>" cut-in captured moments later with the bottom "TAP" prompt visible. |
| skill_evolution_two_top.png | Post-career Skill Evolution dialog with two evolvable skills before scrolling: block 1 ("Very Important Positioning") full card with left radio circle at x=59..132, and block 2 ("Speedy Santa") clipped at the bottom of the scroll viewport. |
| skill_evolution_two_scrolled.png | The same two-skill Skill Evolution dialog after scrolling down: block 1's "Don't evolve" radio selected at x=72..118, y=710, and block 2 ("Speedy Santa") fully visible at y=1204..1448. |
| skill_evolution_follow_up.png | The "Confirmation" dialog after Confirm on Skill Evolution ("Proceed with the selected evolutions?"), with two evolutions. |
| skill_evolution_cutin_sliding.png | First of two cut-ins, with the skill name still sliding across the banner. |
| skill_evolution_cutin_second.png | Second of the two cut-ins, with "TAP" fading in. |
| career_rank.png | The CAREER RANK screen that follows the cut-ins; a negative. |
| rewards_support_cards.png | The REWARDS page with support cards, points and items; a negative. |
| quit_game_dialog.png | The game's "Confirm Application Close" dialog ("Close application?" with Cancel and OK buttons) opened by Back on Home; used to verify OCR band coverage and ensure post-career probes ignore it. |

## Sources and color space

### `event_points_rewards_summary.png` (BGR -> RGB conversion)

This frame is the one the navigator gave up on: after a COMPLETE career it failed to recognize
this screen, logged five straight UNKNOWNs, and stopped the queue. The only capture that exists is
the bot's own failure camera image (`nav_failure_unknown_state_20260819_045953.png`, pulled from
the device temp dir). The event ended and the career was recovered by hand before the same frame
could be re-captured with `adb screencap`, so this saveBitmap frame is the only real evidence.

The failure camera (`saveBitmap`) writes OpenCV **BGR** byte order, so its PNGs have red and blue
swapped versus the device colorspace (this is the documented reason the sparks provenance warns
against using raw failure-camera PNGs as color-probe fixtures). This fixture was corrected by
swapping the red and blue channels, which is the exact and only transform between the two orders,
so its per-pixel RGB now matches what `Bitmap.getPixel` returns at runtime. The correctness of the
correction is self-checking: the raw BGR frame fails the probe and only the swapped frame passes,
which is exactly the runtime consistency the fixture test guarantees. Nothing in the visible game
UI was altered.

### `skill_evolution_cutin_now.png` and `skill_evolution_cutin_tap.png`

Both frames are direct 1080x1920 `adb screencap` PNG captures in true RGB taken when the navigator
halted with five straight UNKNOWNs after confirming Skill Evolution on game 1.36.0. No channel
conversion or editing was applied.

### `skill_evolution_two_top.png` and `skill_evolution_two_scrolled.png`

Direct 1080x1920 `adb screencap` PNG captures in true RGB of a post-career Skill Evolution dialog
with two evolvable skills on game 1.36.0, taken at the top of the list and after scrolling down.
No channel conversion or editing was applied.

### Two-evolution career end of 2026-12-21

`skill_evolution_follow_up.png`, `skill_evolution_cutin_sliding.png`, `skill_evolution_cutin_second.png`,
`career_rank.png` and `rewards_support_cards.png` are 1080x1920 emulator screen captures in true RGB of
one career end, re-encoded without the alpha channel (pixels unchanged). The small icon at the top is
the bot's own overlay button.

### `quit_game_dialog.png`

Direct 1080x1920 `adb screencap` PNG capture in true RGB of the Global game 1.36.0 close-app
confirmation dialog opened by a single Back press on Home, with the top-left Team Rank badge
blanked out. Title reads "Confirm Application Close", body reads "Close application?", with Cancel
(left) and OK (right) buttons below the OCR band.

No personally identifying information is present on these screens: the post-career event-rewards
and skill-evolution captures carry only game UI and characters (no cropping or redaction needed),
and `quit_game_dialog.png` has the top-left Team Rank badge blanked out.
