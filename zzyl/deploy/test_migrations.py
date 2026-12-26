"""只在临时目录或模拟 SQL 执行器中验证迁移边界。"""
import tempfile
import unittest
from pathlib import Path

from migrations import SCHEMA_QUERY, exercise_migrations, init_files, required_objects, verify_schema


class MigrationTests(unittest.TestCase):
    def test_compose_is_the_source_for_fresh_database(self):
        paths = init_files()
        self.assertEqual(["ry_20240629.sql", "quartz.sql"], [p.name for p in paths[:2]])
        self.assertTrue(any(p.name.startswith("28-") for p in paths))
        self.assertFalse(any(p.name[:2] in ("21", "22", "23") for p in paths))

    def test_missing_or_duplicate_mount_blocks_migrations(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            (root / "sql").mkdir()
            for path in init_files():
                (root / "sql" / path.name).touch()
            compose = Path(__file__).resolve().parents[1] / "compose.yaml"
            mount = "      - ./sql/99-new.sql:/docker-entrypoint-initdb.d/99-new.sql:ro\n"
            (root / "sql" / "99-new.sql").touch()
            for extra in ("", mount + mount):
                (root / "compose.yaml").write_text(compose.read_text() + extra)
                with self.assertRaises(ValueError):
                    init_files(root)

    def test_existing_database_never_receives_bootstrap_sql(self):
        calls = []
        def run(db, statement):
            calls.append(statement)
            return "1"
        with self.assertRaisesRegex(ValueError, "非空"):
            exercise_migrations(run)
        self.assertEqual(1, len(calls))
        self.assertIn("information_schema.tables", calls[0])

    def test_both_bootstraps_run_once_only_increments_are_replayed(self):
        calls = []
        def run(db, statement):
            calls.append((db, statement))
            if "count(*) from information_schema.tables" in statement:
                return "0"
            if statement == SCHEMA_QUERY:
                return "\n".join(set().union(*required_objects(init_files()).values()))
            return "1"
        exercise_migrations(run)
        for db in ("zzyl", "zzyl_upgrade"):
            for path in init_files():
                repeats = 2 if db == "zzyl_upgrade" and path.name[:2].isdigit() and int(path.name[:2]) >= 26 else 1
                self.assertEqual(repeats, calls.count((db, path.read_text())), path.name)

    def test_preflight_rejects_partial_schema_and_incompatible_indexes(self):
        expected = set().union(*required_objects(init_files()).values())
        verify_schema("\n".join(expected))
        for missing in ("table:sys_config", "column:alert_data.claimed_at", "device-time:3:3",
                        "unique:alert_data.uk_alert_period(alert_rule_id,revision,device_id,binding_version,elder_id,period_at,report_check_in_id)"):
            with self.subTest(missing=missing):
                self.assertIn(missing, expected)
                with self.assertRaises(ValueError):
                    verify_schema("\n".join(expected - {missing}))

    def test_preflight_is_read_only(self):
        for query in SCHEMA_QUERY.lower().strip().rstrip(";").split(";"):
            self.assertTrue(query.strip().startswith("select "))
        self.assertNotIn("from family_member", SCHEMA_QUERY.lower())
