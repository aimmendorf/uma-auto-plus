# Universal (Any Trainee) Custom Presets

Starting-template custom preset JSON files (`traineeName: ""`, schema v1) that apply cleanly to **any trainee** you select in-game.

| File | Scenario | Assumed Deck Shape | Stat Priority |
| --- | --- | --- | --- |
| [`grandmasters-universal-2spd-2wit-pg.json`](./grandmasters-universal-2spd-2wit-pg.json) | Grandmasters | 2 Speed (`Kitasan Black` / `Maruzensky` / `Matikanefukukitaru`) + 2 Wit (`Mejiro Ramonu` + `Fine Motion` / 2nd Wit) + `Haru Urara` Guts + `Progenitors and Guides` | `Speed > Wit > Guts > Power > Stamina` |

## Calibration Notes

- **Facility priority (`Speed > Wit > Guts > Power > Stamina`):** Informed by top Grandmasters runs using this 6-card deck shape (`2 Speed + 2 Wit + 1 Guts + 1 Group`), where clicks concentrate on **Wit (~18), Speed (~15–16), and Guts (~13)** while Power (~6–7 clicks) reaches `1200+` via Speed and Guts spillover. Placing Guts ahead of Power keeps the bot taking high-value Guts rainbows instead of off-card Power clicks.
- **Auto distance targets (`preferredDistanceOverride: "Auto"`):**
  - Sprint: `1500 / 500 / 1150 / 1050 / 1200`
  - Mile: `1500 / 600 / 1150 / 1050 / 1200`
  - Medium: `1500 / 750 / 1150 / 1050 / 1200`
  - Long: `1500 / 1000 / 1050 / 950 / 1150`
- **Adaptive skills:** Leaves skill plans blank with `optimize_skills`, `preferredRunningStyle: "inherit"`, `preferredTrackDistance: "inherit"`, `skipDoubleCircleUpgrades: true`, and `buyReadyToEvolve: true` so the purchaser adapts to whatever trainee and support hints appear.
- **Event overrides:** Includes energy-first special event overrides and support event picks for `Progenitors and Guides`, `Mejiro Ramonu`, `Kitasan Black`, `Maruzensky`, `Matikanefukukitaru`, `Fine Motion`, `Nakayama Festa`, and `Haru Urara`.
