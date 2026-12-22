"""Tests for the skill scraper's release gating and cost handling.

Run from the repo root:

    python -m unittest discover -s scripts/data-scraper -p "test_*.py"

Every fixture here is invented. The tests drive SkillScraper.start() with the network calls replaced, so they
never touch GameTora and never write into src/data.
"""

import logging
import sqlite3
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parent))

import main  # noqa: E402


def make_skill(skill_id, name, cost=None, unreleased=None, iconid=10011, versions=None, **extra):
    """Builds one GameTora-shaped skill record. Omitting `cost` models a skill the shop never sells."""
    skill = {"id": skill_id, "name_en": name, "desc_en": f"{name} description", "iconid": iconid}
    if cost is not None:
        skill["cost"] = cost
    if unreleased is not None:
        skill["unreleased"] = unreleased
    if versions is not None:
        skill["versions"] = versions
    skill.update(extra)
    return skill


class ScrapeResult:
    """The data one patched SkillScraper run produced, plus the log records it emitted."""

    def __init__(self, data, records):
        self.data = data
        self.records = records

    def tier_warning_level(self, name):
        """The level the 'Skill Tier Unknown' line was logged at for `name`, or None if it was not logged."""
        for record in self.records:
            if record.getMessage() == f"Skill Tier Unknown: {name}":
                return record.levelno
        return None


def run_scraper(skills, tier_map=None, evaluation_points=None, master_db=None):
    """Runs SkillScraper.start() against `skills` with every network call and disk write patched out."""
    scraper = main.SkillScraper(master_db)
    with mock.patch.object(main, "fetch_gametora_manifest_data", return_value=skills), mock.patch.object(
        main.SkillScraper, "scrape_skill_evaluation_points", return_value=evaluation_points or {}
    ), mock.patch.object(main.SkillScraper, "scrape_skill_tier_list", return_value=tier_map or {}), mock.patch.object(
        main.SkillScraper, "save_data"
    ), mock.patch.object(main, "download_image"), mock.patch.object(main, "write_skill_icon_index"):
        # Swap the root logger's handlers for the capture handler so the assertions can read severities and the
        # run stays quiet on the console. Restored below whatever happens.
        logger = logging.getLogger()
        records = []
        previous_handlers = logger.handlers[:]
        previous_level = logger.level
        logger.handlers = [_Capture(records)]
        logger.setLevel(logging.DEBUG)
        try:
            scraper.start()
        finally:
            logger.handlers = previous_handlers
            logger.setLevel(previous_level)
    return ScrapeResult(scraper.data, records)


class _Capture(logging.Handler):
    def __init__(self, sink):
        super().__init__(level=logging.DEBUG)
        self.sink = sink

    def emit(self, record):
        self.sink.append(record)


class SkillCostRetentionTest(unittest.TestCase):
    def test_priced_global_skill_keeps_its_real_cost(self):
        """1. A skill with a real shop cost is retained at exactly that cost."""
        result = run_scraper([make_skill(900001, "Alpha Dash", cost=170)])
        self.assertIn("Alpha Dash", result.data)
        self.assertEqual(170, result.data["Alpha Dash"]["cost"])
        self.assertNotEqual(main.DEFAULT_SKILL_COST, result.data["Alpha Dash"]["cost"])

    def test_priced_skill_is_kept_even_when_flagged_unreleased(self):
        """2. Priced skills are not gated on the Global flag, which lags reality; behavior is unchanged."""
        result = run_scraper([make_skill(900002, "Bravo Burst", cost=110, unreleased=["en"])])
        self.assertIn("Bravo Burst", result.data)
        self.assertEqual(110, result.data["Bravo Burst"]["cost"])

    def test_costless_global_skill_is_retained_with_the_baseline_cost(self):
        """3. A shop-less skill Global has is kept, carrying the baseline metadata cost."""
        result = run_scraper([make_skill(900003, "Charlie Chant")])
        self.assertIn("Charlie Chant", result.data)
        self.assertEqual(main.DEFAULT_SKILL_COST, result.data["Charlie Chant"]["cost"])

    def test_costless_unreleased_skill_is_excluded(self):
        """4. A shop-less skill Global does not have yet stays out of the database."""
        result = run_scraper([make_skill(900004, "Delta Drift", unreleased=["en"])])
        self.assertNotIn("Delta Drift", result.data)

    def test_costless_skill_unreleased_on_other_servers_only_is_retained(self):
        """4b. Only the Global flag matters; other servers lagging is irrelevant."""
        result = run_scraper([make_skill(900005, "Echo Ember", unreleased=["ko", "zh_tw"])])
        self.assertIn("Echo Ember", result.data)
        self.assertEqual(main.DEFAULT_SKILL_COST, result.data["Echo Ember"]["cost"])

    def test_skill_without_english_name_is_excluded(self):
        """5. No English name means there is no key to store the record under."""
        result = run_scraper([{"id": 900006, "desc_en": "no name", "iconid": 10011, "cost": 90}])
        self.assertEqual({}, result.data)

    def test_tier_warning_severity_differs_for_purchasable_and_costless_skills(self):
        """6. Only a purchasable Global skill missing from the tier list is worth a warning."""
        result = run_scraper(
            [
                make_skill(900007, "Foxtrot Flash", cost=160),
                make_skill(900008, "Golf Gleam"),
                make_skill(900009, "Hotel Haze", cost=160, unreleased=["en"]),
            ]
        )
        self.assertEqual(logging.WARNING, result.tier_warning_level("Foxtrot Flash"))
        self.assertEqual(logging.DEBUG, result.tier_warning_level("Golf Gleam"))
        self.assertEqual(logging.DEBUG, result.tier_warning_level("Hotel Haze"))

    def test_negative_skill_never_warns_about_the_tier_list(self):
        """6b. Negative skills (icon id ending in 4) are never ranked, so a miss is not notable."""
        result = run_scraper([make_skill(900010, "India Inertia", cost=40, iconid=10014)])
        self.assertIsNone(result.tier_warning_level("India Inertia"))

    def test_upgrade_chain_stays_valid_when_a_costless_skill_participates(self):
        """7. A retained shop-less skill links into its chain exactly like a priced one.

        GameTora's convention: the lower id is the higher tier, and `versions` lists the other links only. Here the
        base tier is the shop-less one, so the chain only resolves if it was retained.
        """
        result = run_scraper(
            [
                make_skill(900011, "Juliet Jog Sharp", cost=100, versions=[900012]),
                make_skill(900012, "Juliet Jog", versions=[900011]),
            ]
        )
        self.assertIn("Juliet Jog Sharp", result.data)
        self.assertIn("Juliet Jog", result.data)
        self.assertEqual(main.DEFAULT_SKILL_COST, result.data["Juliet Jog"]["cost"])
        self.assertEqual(900011, result.data["Juliet Jog"]["upgrade"])
        self.assertEqual(900012, result.data["Juliet Jog Sharp"]["downgrade"])

    def test_chain_pointer_is_dropped_when_the_other_link_is_excluded(self):
        """7b. An excluded link never leaves a pointer to a skill that is not in the database."""
        result = run_scraper(
            [
                make_skill(900013, "Kilo Kick Sharp", cost=100, versions=[900014]),
                make_skill(900014, "Kilo Kick", unreleased=["en"], versions=[900013]),
            ]
        )
        self.assertIn("Kilo Kick Sharp", result.data)
        self.assertNotIn("Kilo Kick", result.data)
        self.assertIsNone(result.data["Kilo Kick Sharp"]["downgrade"])

    def test_output_is_identical_across_two_identical_runs(self):
        """8. The same input produces byte-identical sorted output every time."""
        skills = [
            make_skill(900017, "Zulu Zip", cost=180),
            make_skill(900015, "Lima Leap"),
            make_skill(900016, "Mike Mend", cost=70, unreleased=["ko"]),
        ]
        first = run_scraper(list(skills))
        second = run_scraper(list(skills))
        self.assertEqual(first.data, second.data)
        self.assertEqual(
            [key for key in sorted(first.data.keys())],
            [key for key in sorted(second.data.keys())],
        )
        import json

        self.assertEqual(
            json.dumps({k: first.data[k] for k in sorted(first.data)}, ensure_ascii=False, sort_keys=True),
            json.dumps({k: second.data[k] for k in sorted(second.data)}, ensure_ascii=False, sort_keys=True),
        )


class MasterDbGateTest(unittest.TestCase):
    """With a master.mdb, a priced skill must exist in its skill_data (by id or gene id); without one nothing changes."""

    def make_db(self, ids):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        path = str(Path(folder.name) / "master.mdb")
        db = sqlite3.connect(path)
        db.execute("CREATE TABLE skill_data (id INTEGER PRIMARY KEY)")
        db.executemany("INSERT INTO skill_data (id) VALUES (?)", [(i,) for i in ids])
        db.commit()
        db.close()
        return path

    def test_priced_skill_missing_from_the_db_is_dropped_even_when_not_flagged_unreleased(self):
        skills = [make_skill(920001, "In Game", cost=120), make_skill(920002, "Japan Only", cost=130)]
        result = run_scraper(skills, master_db=self.make_db([920001]))
        self.assertIn("In Game", result.data)
        self.assertNotIn("Japan Only", result.data)

    def test_without_a_db_every_priced_skill_is_kept(self):
        skills = [make_skill(920001, "In Game", cost=120), make_skill(920002, "Japan Only", cost=130)]
        result = run_scraper(skills)
        self.assertIn("In Game", result.data)
        self.assertIn("Japan Only", result.data)

    def test_inherited_unique_is_kept_when_only_its_gene_id_is_in_the_db(self):
        unique = make_skill(920003, "Unique Dash", cost=200, gene_version={"id": 930003, "desc_en": "gene", "iconid": 20011, "cost": 200})
        result = run_scraper([unique], master_db=self.make_db([930003]))
        self.assertIn("Unique Dash", result.data)
        self.assertNotIn("Unique Dash", run_scraper([unique], master_db=self.make_db([920009])).data)

    def test_chain_pointer_to_a_dropped_skill_is_cleared(self):
        skills = [
            make_skill(920011, "Kept Sharp", cost=100, versions=[920012]),
            make_skill(920012, "Gone Sharp", cost=150, versions=[920011]),
        ]
        result = run_scraper(skills, master_db=self.make_db([920011]))
        self.assertNotIn("Gone Sharp", result.data)
        self.assertIsNone(result.data["Kept Sharp"]["downgrade"])
        self.assertIsNone(result.data["Kept Sharp"]["upgrade"])


class SkillChainOrderTest(unittest.TestCase):
    """Chains link negative -> white -> gold whatever the ids, as the game orders them."""

    @staticmethod
    def links(result, name):
        entry = result.data[name]
        return entry["upgrade"], entry["downgrade"]

    def test_inverted_pair_links_white_to_gold(self):
        """A gold with the higher id is still the upgrade of its white."""
        result = run_scraper(
            [
                make_skill(910001, "Pair White", cost=160, rarity=1, versions=[910002]),
                make_skill(910002, "Pair Gold", cost=272, rarity=2, iconid=10012, versions=[910001]),
            ]
        )
        self.assertEqual((910002, None), self.links(result, "Pair White"))
        self.assertEqual((None, 910001), self.links(result, "Pair Gold"))

    def test_pair_already_in_order_is_unchanged(self):
        result = run_scraper(
            [
                make_skill(910011, "Early Gold", cost=272, rarity=2, iconid=10012, versions=[910012]),
                make_skill(910012, "Early White", cost=160, rarity=1, versions=[910011]),
            ]
        )
        self.assertEqual((910011, None), self.links(result, "Early White"))
        self.assertEqual((None, 910012), self.links(result, "Early Gold"))

    def test_gold_above_double_circle_never_becomes_a_negative_prerequisite(self):
        result = run_scraper(
            [
                make_skill(910024, "Condition Double", cost=110, rarity=1, versions=[910025, 910026, 910027]),
                make_skill(910025, "Condition Circle", cost=90, rarity=1, versions=[910024, 910026, 910027]),
                make_skill(910026, "Condition Cross", cost=50, rarity=1, iconid=10014, versions=[910024, 910025, 910027]),
                make_skill(910027, "Condition Gold", cost=130, rarity=2, iconid=10012, versions=[910024, 910025, 910026]),
            ]
        )
        self.assertEqual((None, 910024), self.links(result, "Condition Gold"))
        self.assertEqual((910027, 910025), self.links(result, "Condition Double"))
        self.assertEqual((910024, 910026), self.links(result, "Condition Circle"))
        self.assertEqual((910025, None), self.links(result, "Condition Cross"))

    def test_purple_penalty_with_lowest_id_stays_at_bottom_of_chain(self):
        result = run_scraper(
            [
                make_skill(910020, "Condition Cross", cost=50, rarity=1, iconid=10034, versions=[910021, 910022, 910023]),
                make_skill(910021, "Condition Double", cost=110, rarity=1, versions=[910020, 910022, 910023]),
                make_skill(910022, "Condition Circle", cost=90, rarity=1, versions=[910020, 910021, 910023]),
                make_skill(910023, "Condition Gold", cost=130, rarity=2, iconid=10012, versions=[910020, 910021, 910022]),
            ]
        )
        self.assertEqual((None, 910021), self.links(result, "Condition Gold"))
        self.assertEqual((910023, 910022), self.links(result, "Condition Double"))
        self.assertEqual((910021, 910020), self.links(result, "Condition Circle"))
        self.assertEqual((910022, None), self.links(result, "Condition Cross"))

    def test_gold_at_the_highest_id_sits_above_both_whites(self):
        """The Refraction Arc shape: the game charges the unpaid whites with the gold."""
        result = run_scraper(
            [
                make_skill(910022, "Triad Circle", cost=100, rarity=1, versions=[910021, 910023]),
                make_skill(910021, "Triad Double", cost=110, rarity=1, versions=[910022, 910023]),
                make_skill(910023, "Triad Gold", cost=150, rarity=2, iconid=10012, versions=[910021, 910022]),
            ]
        )
        self.assertEqual((None, 910021), self.links(result, "Triad Gold"))
        self.assertEqual((910023, 910022), self.links(result, "Triad Double"))
        self.assertEqual((910021, None), self.links(result, "Triad Circle"))

    def test_triad_with_gold_at_the_lowest_id_keeps_id_order(self):
        """The Maestro of the Mud shape: the gold already has the lowest id."""
        result = run_scraper(
            [
                make_skill(910030, "Mud Gold", cost=130, rarity=2, iconid=10012, versions=[910031, 910032, 910033]),
                make_skill(910031, "Mud Double", cost=110, rarity=1, versions=[910030, 910032, 910033]),
                make_skill(910032, "Mud Circle", cost=90, rarity=1, versions=[910030, 910031, 910033]),
                make_skill(910033, "Mud Cross", cost=50, rarity=1, iconid=10014, versions=[910030, 910031, 910032]),
            ]
        )
        self.assertEqual((None, 910031), self.links(result, "Mud Gold"))
        self.assertEqual((910030, 910032), self.links(result, "Mud Double"))
        self.assertEqual((910031, 910033), self.links(result, "Mud Circle"))
        self.assertEqual((910032, None), self.links(result, "Mud Cross"))

    def test_cross_circle_gold_chain_is_unchanged(self):
        """Corner Adept style: a negative and one white under a gold is a plain chain, not a triad."""
        result = run_scraper(
            [
                make_skill(910040, "Adept Gold", cost=170, rarity=2, iconid=10012, versions=[910041, 910042]),
                make_skill(910041, "Adept Circle", cost=90, rarity=1, versions=[910040, 910042]),
                make_skill(910042, "Adept Cross", cost=50, rarity=1, iconid=10014, versions=[910040, 910041]),
            ]
        )
        self.assertEqual((None, 910041), self.links(result, "Adept Gold"))
        self.assertEqual((910040, 910042), self.links(result, "Adept Circle"))
        self.assertEqual((910041, None), self.links(result, "Adept Cross"))

    def test_chain_order_is_deterministic(self):
        skills = [
            make_skill(910051, "Stable White", cost=160, rarity=1, versions=[910052]),
            make_skill(910052, "Stable Gold", cost=272, rarity=2, iconid=10012, versions=[910051]),
        ]
        self.assertEqual(run_scraper(list(skills)).data, run_scraper(list(reversed(skills))).data)


class ExistsOnGlobalTest(unittest.TestCase):
    def test_accepts_both_field_spellings_and_defaults_to_released(self):
        self.assertTrue(main.exists_on_global({}))
        self.assertTrue(main.exists_on_global({"unreleased": []}))
        self.assertTrue(main.exists_on_global({"unreleased": ["ko", "zh_tw"]}))
        self.assertFalse(main.exists_on_global({"unreleased": ["en"]}))
        self.assertFalse(main.exists_on_global({"unreleased_servers": ["en"]}))
        self.assertTrue(main.exists_on_global({"unreleased": None}))


class SkillNameCollisionTest(unittest.TestCase):
    """The file is keyed by English name, so two skills sharing a name cannot both be kept.

    Each fixture pairs the colliding skills with a chain partner whose `versions` names one of them, so the tests also
    prove no upgrade/downgrade link is left pointing at an id that is not in the file.
    """

    # A Global skill and its higher tier, as GameTora lists them: `versions` names the other ids in the chain.
    GLOBAL = make_skill(900201, "Pinch", cost=160, versions=[900200])
    GLOBAL_UPGRADE = make_skill(900200, "Pinch Master", cost=180, versions=[900201])
    # A same-named skill Global does not have yet, with its own higher tier.
    ABSENT = make_skill(900301, "Pinch", cost=190, unreleased=["en"], versions=[900300])
    ABSENT_UPGRADE = make_skill(900300, "Pinch Crown", cost=200, unreleased=["en"], versions=[900301])

    def collision_warnings(self, result):
        return [r.getMessage() for r in result.records if r.levelno == logging.WARNING and "Skill name collision" in r.getMessage()]

    def test_global_first_keeps_global_and_skips_the_absent_skill(self):
        result = run_scraper([self.GLOBAL, self.GLOBAL_UPGRADE, self.ABSENT, self.ABSENT_UPGRADE])

        self.assertEqual(900201, result.data["Pinch"]["id"])
        self.assertEqual(900201, result.data["Pinch Master"]["downgrade"])
        # The skipped id must not survive as a chain target.
        self.assertIsNone(result.data["Pinch Crown"]["downgrade"])
        self.assertEqual(1, len(self.collision_warnings(result)))

    def test_absent_first_is_replaced_by_the_global_skill(self):
        result = run_scraper([self.ABSENT, self.ABSENT_UPGRADE, self.GLOBAL, self.GLOBAL_UPGRADE])

        self.assertEqual(900201, result.data["Pinch"]["id"])
        self.assertEqual(900201, result.data["Pinch Master"]["downgrade"])
        # The replaced id is dropped from the chain lookup, so its old partner no longer points at it.
        self.assertIsNone(result.data["Pinch Crown"]["downgrade"])
        self.assertEqual(1, len(self.collision_warnings(result)))

    def test_two_global_skills_keep_the_last_one_with_a_warning(self):
        first = make_skill(900401, "Twin Step", cost=100, versions=[900400])
        partner = make_skill(900400, "Twin Step Plus", cost=150, versions=[900401])
        second = make_skill(900402, "Twin Step", cost=120)

        result = run_scraper([first, partner, second])

        self.assertEqual(900402, result.data["Twin Step"]["id"])
        self.assertIsNone(result.data["Twin Step Plus"]["downgrade"])
        self.assertEqual(1, len(self.collision_warnings(result)))

    def test_shop_skill_first_is_kept_over_granted_skill(self):
        shop = make_skill(210062, "Glittering Star", cost=100, versions=[210061])
        partner = make_skill(210061, "Radiant Star", cost=180, versions=[210062])
        granted = make_skill(100502211, "Glittering Star", cost=None)

        result = run_scraper([shop, partner, granted])

        self.assertEqual(210062, result.data["Glittering Star"]["id"])
        self.assertEqual(100, result.data["Glittering Star"]["cost"])
        self.assertEqual(210062, result.data["Radiant Star"]["downgrade"])
        self.assertEqual(1, len(self.collision_warnings(result)))

    def test_granted_skill_first_is_replaced_by_shop_skill(self):
        shop = make_skill(210062, "Glittering Star", cost=100, versions=[210061])
        partner = make_skill(210061, "Radiant Star", cost=180, versions=[210062])
        granted = make_skill(100502211, "Glittering Star", cost=None)

        result = run_scraper([granted, shop, partner])

        self.assertEqual(210062, result.data["Glittering Star"]["id"])
        self.assertEqual(100, result.data["Glittering Star"]["cost"])
        self.assertEqual(210062, result.data["Radiant Star"]["downgrade"])
        self.assertEqual(1, len(self.collision_warnings(result)))


if __name__ == "__main__":
    unittest.main()
