import copy
import importlib.util
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location("inventory", ROOT / "scripts/inventory.py")
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)


class InventoryTests(unittest.TestCase):
    def setUp(self):
        self.data = module.read(ROOT / "examples/packages/PKG_CREDIT.txt")
        self.check = module.validator()

    def test_examples_and_transitive_impact(self):
        result = module.build(ROOT / "examples/packages", ROOT / "examples/sources")
        self.assertEqual(len(result["packages"]), 3)
        self.assertEqual(len(result["accesses"]), 1)
        self.assertEqual(module.affected(result, "DEMO.PKG_AUDIT"),
                         ["DEMO.PKG_AUDIT", "DEMO.PKG_CREDIT", "DEMO.PKG_ORDER"])
        result["dependencies"].append({"from": "DEMO.PKG_AUDIT", "to": "DEMO.PKG_ORDER", "resolution": "RESOLVED"})
        self.assertEqual(len(module.affected(result, "DEMO.PKG_AUDIT")), 3)

    def test_rejects_stale_source(self):
        self.data["sources"][0]["sha256"] = "0" * 64
        with self.assertRaisesRegex(ValueError, "Stale source"):
            module.validate(self.data, self.check, ROOT / "examples/sources")

    def test_rejects_dangling_reference(self):
        self.data["dependencies"][0]["findingIds"] = ["missing"]
        with self.assertRaisesRegex(ValueError, "Dangling"):
            module.validate(self.data, self.check)

    def test_rejects_bad_evidence_and_resolution(self):
        bad = copy.deepcopy(self.data)
        bad["findings"][0]["evidence"][0]["endLine"] = 999
        with self.assertRaisesRegex(ValueError, "range"):
            module.validate(bad, self.check)
        self.data["dependencies"][0]["resolution"] = "DYNAMIC"
        with self.assertRaisesRegex(ValueError, "resolution"):
            module.validate(self.data, self.check)

    def test_rejects_fabricated_excerpt(self):
        self.data["findings"][0]["evidence"][0]["excerpt"] = "not present"
        with self.assertRaisesRegex(ValueError, "excerpt"):
            module.validate(self.data, self.check, ROOT / "examples/sources")


if __name__ == "__main__":
    unittest.main()
