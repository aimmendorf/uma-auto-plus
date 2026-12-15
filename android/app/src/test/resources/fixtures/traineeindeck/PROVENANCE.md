# Trainee-in-deck fixture provenance

Full-resolution (1080x1920) captures that pin the pixel probe in `utils/TraineeInDeckProbe.kt`.
Every other fixture PNG is a negative.

| Fixture | Shows |
|---|---|
| trainee_in_deck_slot2.png | The career-start Support Formation on Deck 7 with Agnes Tachyon as the trainee: slot 2 holds an Agnes Tachyon card and carries the red "! Trainee" tag; Start Career is greyed out. |
| trainee_in_deck_slot4.png | The same screen with Mihono Bourbon as the trainee: slot 4 carries the tag. |
| trainee_in_deck_before_borrow.png | The slot 2 case before the Friends card was borrowed (empty Friends slot): the tag is already shown. |
| support_formation_valid.png | The same Deck 7, including the same Agnes Tachyon card, with another trainee: no tag, Start Career enabled. |
| borrow_picker_duplicate_support.png | The Borrow Card picker with red "Duplicate Support" tags on its rows. |
| deck2_speed4_stamina2.png | The career-start Support Formation on Deck 2 with 3 Speed + 2 Stamina + borrowed Speed (legend reads Speed x4, Stamina x2). Top HUD band (`y = 0..225`) masked solid black to remove Team Rank badge, account number, TP/RP, money, Carats, and Menu; pixels below `y = 225` are unmodified from the live capture. |
| deck1_renamed_masked.png | The career-start Support Formation on Deck 1 custom-renamed `"fan farmin"` (3 Speed + 2 Power, empty Friends slot, active green page dot 1 of 10). Top HUD band (`y = 0..225`) masked solid black to remove Team Rank badge, account number, TP/RP, money, Carats, and Menu; pixels below `y = 225` are unmodified from the live capture. |
| deck7_tall_20x9_masked.png | A tall 20:9 phone capture (1080x2316) of the career-start Support Formation on Deck 7 (4 Speed + 1 Power, empty Friends slot, active green page dot 7 of 10, Start Career visible). Top HUD band (`y = 0..315`) masked solid black to remove Team Rank badge, account number, notification overlay, TP/RP, money, Carats, and Menu; pixels below `y = 315` are unmodified from the live capture. |
| deck9_scenario_link_glow_masked.png | A 16:9 capture (1080x1920) of the career-start Support Formation on Deck 9 (1 Speed + 1 Stamina + 2 Wit + 1 Friend Scenario Link card in slot 4, empty Friends slot, active green page dot 9 of 10). Slot 4 carries a pulsing mint-green Scenario Link glow that extends into the top edge of the legend strip. Top HUD band (`y = 0..225`) masked solid black to remove Team Rank badge, account number, TP/RP, money, Carats, and Menu; pixels below `y = 225` are unmodified from the live capture. |

## Source and colour

`adb screencap` captures from MuMu on 2026-09-28 (true RGB), re-encoded losslessly as RGBA with
identical pixels. The failure they document: with a required deck holding a card of the trainee's
own character, the bot pressed the disabled Start Career five times and then stopped with a reason
about an empty deck slot.

`deck2_speed4_stamina2.png` was captured on 2026-12-06 (1080x1920 RGBA) and masked over `y = 0..225`
(`sha256: 9f73068af259949848eaf97338716f561efcd9e9733fe14ad8c48c30f6eac2f5`). It documents the
`tesseract_digits` miss that reported `Speed=0, Stamina=2` on a 4-Speed / 2-Stamina deck and pins
`utils/SupportDeckTypeProbe.kt`.

`deck1_renamed_masked.png` is a 1080x1920 RGBA capture masked over `y = 0..225`
(`sha256: 057b664d06be07ce7d8546a4d92e75677e6b3823bdf15e446536e46e1960bd10`). It documents a
custom-renamed Deck 1 (`"fan farmin"`) where label OCR cannot match `Deck N` and pins the
fail-closed 10-dot page-indicator fallback in `utils/SupportDeckTypeProbe.kt` and
`SupportDeckSelector.kt`.

`deck7_tall_20x9_masked.png` is a 1080x2316 RGBA capture masked over `y = 0..315`
(`sha256: b8487a15306ac4a2e395888f9d04eaddcb8c4ed0cd186794483f8c63640a875a`). It documents a
real 20:9 phone Support Formation screen whose centered panel shifts vertically by the display
cutout inset and pins tall-screen formation gating, page-dot reading, and type-count reading in
`utils/SupportDeckTypeProbe.kt`.

`deck9_scenario_link_glow_masked.png` is a 1080x1920 RGBA capture converted to true RGB and
masked over `y = 0..225` (`sha256: 434f04b775ef7f2e9ddede64fed22034560d47638907f0d44804b1fa7955317d`).
It documents a 16:9 Support Formation Deck 9 screen where a bottom-row Scenario Link card's mint
outer glow extends onto the upper legend margin and pins the white legend bottom and side flank
formation gate in `utils/SupportDeckTypeProbe.kt`.
