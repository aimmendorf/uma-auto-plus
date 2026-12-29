# Universal (Any Trainee) Custom Presets

Example custom preset JSON files (`traineeName: ""`, schema v1) that can be applied to **any trainee** you select in-game.

**Note:** This preset is a starting point to import and tune for your own support deck, not a tested build. Automated checks only verify that the JSON file format and keys are valid.

| File | Scenario | Assumed Deck Shape | Stat Priority |
| --- | --- | --- | --- |
| [`grandmasters-universal-2spd-2wit-pg.json`](./grandmasters-universal-2spd-2wit-pg.json) | Grandmasters | 2 Speed (`Kitasan Black` / `Maruzensky` / `Matikanefukukitaru`) + 2 Wit (`Mejiro Ramonu` + `Fine Motion` / 2nd Wit) + `Haru Urara` Guts + `Progenitors and Guides` | `Speed > Wit > Guts > Power > Stamina` |

## How to Import

1. Copy [`grandmasters-universal-2spd-2wit-pg.json`](./grandmasters-universal-2spd-2wit-pg.json) to your device.
2. Open the app, go to **Home**, tap the trainee preset row, and tap **Import**.
3. Pick the JSON file and tap **Confirm Import**, then open the new preset under **Custom** and tap **Apply**.

## Notes

- **Facility priority (`Speed > Wit > Guts > Power > Stamina`):** Tailored to the `2 Speed + 2 Wit + 1 Guts + 1 Group` deck shape, where training clicks focus on **Wit (~18), Speed (~15-16), and Guts (~13)** while Power (~6-7 clicks) climbs through Speed and Guts spillover. Placing Guts ahead of Power keeps the bot taking Guts rainbows instead of off-card Power clicks.
- **Auto distance targets (`preferredDistanceOverride: "Auto"`):**
  - Sprint: `1500 / 500 / 1150 / 1050 / 1200`
  - Mile: `1500 / 600 / 1150 / 1050 / 1200`
  - Medium: `1500 / 750 / 1150 / 1050 / 1200`
  - Long: `1500 / 1000 / 1050 / 950 / 1150`
- **Adaptive skills:** Leaves skill plans blank with `optimize_skills`, `preferredRunningStyle: "inherit"`, `preferredTrackDistance: "inherit"`, `skipDoubleCircleUpgrades: true`, and `buyReadyToEvolve: true` so the purchaser adapts to whatever trainee and support hints appear.
- **Player settings:** Applying this preset sets the mood floor to `Good`, like the built-in presets, and includes energy-first special event overrides. It leaves your dating schedule, manual stat cap, support card event picks, Trackblazer `ignoreLowEnergyRacingBlock`, Alarm Clocks, and device settings alone.
