"""用合成素材核对可选目录与时点修复的执行顺序。"""

import importlib.util
import tempfile
import unittest
from pathlib import Path


class PrepareCareTest(unittest.TestCase):
    def test_catalog_includes_plan_time_repair_after_seed_inserts(self):
        script = Path(__file__).with_name("prepare-care.py")
        spec = importlib.util.spec_from_file_location("prepare_care", script)
        catalog = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(catalog)

        with tempfile.TemporaryDirectory() as folder:
            catalog.SOURCE = Path(folder)
            catalog.DOCUMENTS = catalog.SOURCE / "unused"
            catalog.OUTPUT = catalog.SOURCE / "attachments"
            for category, names in catalog.FILES.values():
                source = catalog.SOURCE / category
                source.mkdir()
                for name in names.split():
                    (source / f"{name}@2x.png").write_bytes(b"\x89PNG\r\n\x1a\n" + name.encode())
            sql = catalog.prepare()

        scripts = script.parents[1] / "sql"
        seed = (scripts / "22-care-catalog.sql").read_text(encoding="utf-8")
        repair = (scripts / "43-care-plan-times.sql").read_text(encoding="utf-8")
        only_new = "JOIN care_plan added ON added.seq = p.sort_no AND added.name = p.plan_name"
        scoped = repair.replace("-- 导入时限定本批新增计划", only_new)
        self.assertEqual(1, sql.count(only_new))
        self.assertIn(seed.split("COMMIT;")[0], sql)
        self.assertLess(sql.index("INSERT INTO nursing_level"), sql.index(scoped))
        self.assertEqual(1, sql.count("COMMIT;"))
        self.assertLess(sql.index(scoped), sql.index("COMMIT;"))
