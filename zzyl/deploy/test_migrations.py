"""只在临时目录或模拟 SQL 执行器中验证迁移边界。"""
import tempfile
import unittest
from pathlib import Path

from migrations import SCHEMA_QUERY, exercise_migrations, init_files, required_objects, verify_schema


class MigrationTests(unittest.TestCase):
    def test_compose_is_the_source_for_fresh_database(self):
        paths = init_files()
        self.assertEqual(["ry_20240629.sql", "quartz.sql"], [p.name for p in paths[:2]])
        numbers = [*range(3, 21), *range(24, 38), *range(39, 45)]
        self.assertEqual(numbers, [int(p.name[:2]) for p in paths[2:]])
        self.assertEqual(["43-care-plan-times.sql", "44-care-rotation.sql"], [p.name for p in paths[-2:]])
        markers = set().union(*required_objects(paths).values())
        self.assertEqual(65, sum(item.startswith("table:") for item in markers))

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
        from test_order_upgrade import SEED
        self.assertEqual(1, sum(sql.startswith(SEED) for db, sql in calls if db == "zzyl_upgrade"))
        self.assertEqual(2, sum("CALL ci_check_upgrade()" in sql for db, sql in calls if db == "zzyl_upgrade"))
        self.assertFalse(any("ci_check_upgrade" in sql for db, sql in calls if db == "zzyl"))
        for database in ("zzyl", "zzyl_upgrade"):
            self.assertEqual(1, calls.count((database, "SELECT NOT EXISTS (SELECT 1 FROM care_rotation)")))
        legacy = [sql for db, sql in calls if db == "zzyl_upgrade"]
        ddl = init_files()[-1].read_text()
        first, replay = [pos for pos, sql in enumerate(legacy) if sql == ddl]
        seed, = [pos for pos, sql in enumerate(legacy) if sql.strip().startswith("INSERT INTO care_rotation")]
        self.assertLess(first, seed)
        self.assertLess(seed, replay)
        self.assertTrue(any("FROM care_rotation" in sql and "operator_id" in sql for sql in legacy[replay + 1:]))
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
        for table in ("family_member", "nursing_project_plan", "care_rotation"):
            self.assertNotIn("from " + table, SCHEMA_QUERY.lower())

    def test_care_upgrade_requires_schedule_fields_and_complete_rotation_schema(self):
        requirements = required_objects(init_files())
        complete = set().union(*requirements.values())
        scripts = {
            "43-care-plan-times.sql": {
                "column:nursing_project_plan." + name for name in
                ("plan_id", "project_id", "execute_time", "execute_cycle", "execute_frequency")
            },
            "44-care-rotation.sql": {
                "table:care_rotation", "engine:care_rotation.innodb", "definition:care_rotation",
                "unique:care_rotation.primary(shift_no,base_user_id,day_no)",
                "unique:care_rotation.uk_rotation_day(day_no,user_id)",
                "check:care_rotation.ck_rotation_day", "check:care_rotation.ck_rotation_shift",
            } | {"column:care_rotation." + name for name in
                 ("shift_no", "base_user_id", "day_no", "user_id", "operator_id", "updated_at")},
        }
        for script, markers in scripts.items():
            self.assertFalse(markers - requirements.get(script, set()), script)
            for missing in markers:
                with self.subTest(missing=missing), self.assertRaisesRegex(ValueError, script):
                    verify_schema("\n".join(complete - {missing}))

    def test_handover_requires_a_versioned_notification_key(self):
        expected = set().union(*required_objects(init_files()).values())
        old = "unique:alert_delivery.uk_delivery_notice(alert_id,user_id,notify_type)"
        current = "unique:alert_delivery.uk_delivery_version(alert_id,user_id,notify_type,duty_version)"
        self.assertNotIn(old, expected)
        self.assertIn(current, expected)
        with self.assertRaisesRegex(ValueError, "39-alert-duty"):
            verify_schema("\n".join((expected - {current}) | {old}))
        with self.assertRaisesRegex(ValueError, "39-alert-duty"):
            verify_schema("\n".join(expected | {old}))

    def test_preflight_rejects_legacy_dates_or_partial_device_bindings(self):
        complete = set().union(*required_objects(init_files()).values())
        # 普通同名列不能替代存储生成列，外键必须指向本库对应的对象。
        targets = ["floor", "room", "bed", "elder"]
        complete.update("column:device.bound_" + target for target in targets)
        defects = {
            "11-residence-time.sql": [
                "datetime:check_in.start_date", "datetime:check_in.end_date",
                "datetime:check_in_config.fee_start_date", "datetime:check_in_config.fee_end_date",
                "datetime:contract.start_date", "datetime:contract.end_date",
            ],
            "17-iot-data.sql": [
                "datetime:device.binding_time", "version:device.binding_version",
                "unique:device_data.uk_report(iot_id,service_id,function_id,alarm_time)",
            ],
            "18-smart-bed.sql": [
                *["stored:device.bound_" + target for target in targets],
                *[f"foreign:device.bound_{target}->{target}.id" for target in targets],
            ],
        }
        for script, markers in defects.items():
            for missing in markers:
                with self.subTest(missing=missing):
                    with self.assertRaisesRegex(ValueError, script):
                        verify_schema("\n".join(complete - {missing}))
        self.assertIn("STORED GENERATED", SCHEMA_QUERY)
        self.assertIn("referenced_table_schema=database()", SCHEMA_QUERY)

    def test_increment_gates_use_constraints_and_permissions_instead_of_menu_numbers(self):
        expected = {
            "29": {"unique:alert_response.primary(alert_id)"},
            "30": {"column:reservation.completed_at", "column:reservation.family_name",
                   "permission:nursing:reservation:edit", "permission:nursing:reservation:complete"},
            "31": {"unique:care_reminder.primary(task_id,kind)", "column:care_task.pending_to_id"},
            "32": {"permission:nursing:care:manage", "job:careTaskJob.run"},
            "33": {"column:care_bill.confirmed_at", "permission:nursing:order:complete",
                   "permission:nursing:order:cancel", "permission:nursing:order:list"},
            "34": {"permission:nursing:insights:list", "permission:nursing:insights:summarize",
                   "permission:nursing:insights:operations"},
            "35": {"column:alert_delivery.acknowledged_at", "job:alertDeliveryTask.dispatch"},
            "36": {"permission:nursing:checkIn:sensitive"},
            "37": {"permission:nursing:checkIn:checkout", "unique:stay_change.primary(check_in_id,revision)"},
            "39": {"column:alert_data.owner_id", "permission:nursing:alertData:reassign"},
            "40": {"check:care_order.ck_care_order_service", "permission:nursing:order:start"},
            "41": {"permission:nursing:archive:list"},
            "42": {"permission:nursing:assistant:tasks", "permission:nursing:assistant:contracts"},
            "43": {"column:nursing_plan.plan_name", "column:nursing_project.name", "column:nursing_plan.sort_no",
                   "column:nursing_level.description", "column:nursing_level.plan_id", "column:nursing_project_plan.remark"},
            "44": {"unique:care_rotation.uk_rotation_day(day_no,user_id)", "check:care_rotation.ck_rotation_day"},
        }
        with tempfile.TemporaryDirectory() as folder:
            for number, required in expected.items():
                with self.subTest(migration=number):
                    script = Path(folder) / f"{number}-increment.sql"
                    script.touch()
                    self.assertFalse(required - required_objects([script])[script.name])
        self.assertNotIn("menu_id", SCHEMA_QUERY.lower())
