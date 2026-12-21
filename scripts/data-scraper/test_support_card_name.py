"""Tests for official Global support card naming and renamed event migration.

Run from the repo root:

    python -m unittest discover -s scripts/data-scraper -p "test_*.py"

Every fixture is invented; nothing here touches the network.
"""

import json
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parent))

import main  # noqa: E402


class SupportCardNameTest(unittest.TestCase):
    def test_support_card_name_prefers_official_global_name(self):
        self.assertEqual(
            main.support_card_name({"char_name": "Ancestors & Guides", "name_en_gl": "Progenitors and Guides"}),
            "Progenitors and Guides",
        )
        self.assertEqual(main.support_card_name({"char_name": "Maruzensky"}), "Maruzensky")
        self.assertEqual(main.support_card_name({"char_name": "Maruzensky", "name_en_gl": ""}), "Maruzensky")

    def test_move_renamed_events_merges_under_the_global_name(self):
        cards = [{"char_name": "Ancestors & Guides", "name_en_gl": "Progenitors and Guides"}, {"char_name": "Maruzensky"}]
        data = {
            "Ancestors & Guides": {"Event A": ["Old"], "Event B": ["Ancestors & Guides bond +5"]},
            "Progenitors and Guides": {"Event A": ["Curated"]},
            "Maruzensky": {"Event C": ["Speed +5"]},
        }
        main.move_renamed_events(data, cards)
        self.assertEqual(
            data,
            {
                "Progenitors and Guides": {"Event A": ["Curated"], "Event B": ["Progenitors and Guides bond +5"]},
                "Maruzensky": {"Event C": ["Speed +5"]},
            },
        )

    def test_move_renamed_events_keeps_a_name_another_card_still_uses(self):
        cards = [{"char_name": "Shared", "name_en_gl": "Official"}, {"char_name": "Shared"}]
        data = {"Shared": {"Event A": ["Speed +5"]}}
        main.move_renamed_events(data, cards)
        self.assertEqual(data, {"Shared": {"Event A": ["Speed +5"]}})

    def test_support_card_scraper_migrates_existing_events_and_uses_global_name(self):
        cards = [
            {
                "support_id": 30137,
                "char_id": 9901,
                "char_name": "Ancestors & Guides",
                "name_en_gl": "Progenitors and Guides",
                "url_name": "30137-ancestors",
                "release_en": "2025-01-01",
                "effects": [],
            }
        ]
        manifests = {
            "skills": [],
            "characters": [],
            "support-cards": cards,
            "status-effects": [],
            "races": [],
            "dict/te_names_by_id_en": {},
        }
        existing = {
            "Ancestors & Guides": {"Old Event": ["Ancestors & Guides bond +5"]},
        }
        with tempfile.TemporaryDirectory() as tmp:
            out_path = Path(tmp) / "supports.json"
            out_path.write_text(json.dumps(existing), encoding="utf-8")
            old_caches = (
                main._event_skill_names,
                main._event_char_names,
                main._event_status_names,
                main._event_race_names,
                main._event_event_names,
            )
            main._event_skill_names = None
            try:
                with mock.patch.object(main, "fetch_gametora_manifest_data", side_effect=lambda name: manifests[name]), mock.patch.object(
                    main, "fetch_gametora_event_data", return_value={}
                ):
                    scraper = main.SupportCardScraper()
                    scraper.output_filename = str(out_path)
                    scraper.start()
                    saved = json.loads(out_path.read_text(encoding="utf-8"))
                    self.assertEqual(main._event_char_names[9901], "Progenitors and Guides")
                    self.assertNotIn("Ancestors & Guides", saved)
                    self.assertEqual(saved["Progenitors and Guides"]["Old Event"], ["Progenitors and Guides bond +5"])
            finally:
                (
                    main._event_skill_names,
                    main._event_char_names,
                    main._event_status_names,
                    main._event_race_names,
                    main._event_event_names,
                ) = old_caches


if __name__ == "__main__":
    unittest.main()
