# Resumed Scenario Test Fixtures

Cropped career main-screen captures used to verify resumed-career scenario detection and top-band Goal-card checks (no trainer-identifying data).

- `gc_summer_chibi_races_1.png`, `gc_summer_chibi_races_2.png`: Grand Concert summer career main screens where an animated chibi partially occludes the bottom-right Races button.
- `trackblazer_predebut_negative.png`: Trackblazer pre-debut career main screen used as a negative control for Grand Concert and Grandmasters probes.
- `gc_long_goal_top.png`: Top-band crop (540x210, half-scale of 1080x420) of a Grand Concert career screen with a long goal line ("Place top 3 in Takarazuka Kinen"), verifying single-try Goal-card white header detection and negative Grandmasters matching.
- `tb_long_goal_top.png`: Top-band crop (540x210, half-scale of 1080x420) of a Trackblazer career screen with a long goal line ("Win the Twinkle Star Climax series"), verifying single-try Goal-card white header detection and negative Grandmasters matching.
- `gm_turn1_banner_cover_top.png`: Top-band crop (1080x280) of a turn-1 Grandmasters career screen covered by the foreground service status notification banner, verifying covered-header detection and foreign-scenario stops under third-scenario settings.
- `gm_turn1_headsup_cover_top.png`: Top-band crop (1080x280) of a turn-1 Grandmasters career screen with a heads-up card covering the Goal badge while leaving the lower white Goal-card margin exposed, verifying that covered-badge frames stay header-covered and never confirm Grand Concert.
- `tb_result_pts_max_top.png`: Top-band crop (1080x280) of a Trackblazer screen showing the yellow Result Pts MAX gauge at (860, 182), verifying that header-clear clears on try 1 without waiting 7.5 seconds.
- `gm_turn1_upper_toast_cover_top.png`: Top-band crop (1080x280) of a turn-1 Grandmasters career screen where a status toast (interior masked solid dark grey at x=195..885, y=50..134) covers the upper-right clearance sample (880, 115) while leaving the Grandmasters coral header bar, coral Goal badge, warm sub-calendar, and lower-right Goal margin (860, 182) visible.
