"""Validate package analyses and build a queryable inventory; no PL/SQL parser."""
import argparse
import hashlib
import json
from pathlib import Path
import sys

from jsonschema import Draft202012Validator, FormatChecker
from referencing import Registry, Resource

ROOT = Path(__file__).resolve().parents[1]


def read(path):
    return json.loads(Path(path).read_text(encoding="utf-8-sig"))


def validator():
    registry = Registry()
    for path in (ROOT / "schemas").glob("*.txt"):
        registry = registry.with_resource(path.name, Resource.from_contents(read(path)))
    return Draft202012Validator(read(ROOT / "schemas/package-analysis.schema.txt"),
                                registry=registry, format_checker=FormatChecker())


def unique(items, label):
    if len(items) != len(set(items)):
        raise ValueError(f"Duplicate {label}")


def validate(data, check, source_root=None):
    check.validate(data)
    sources = {s["id"]: s for s in data["sources"]}
    unique([s["id"] for s in data["sources"]], "source id")
    unique([f["id"] for f in data["findings"]], "finding id")
    unique([r["id"] for r in data["routines"]], "routine id")
    unique([d["id"] for d in data["dependencies"]], "dependency id")
    finding_ids = {f["id"] for f in data["findings"]}
    routine_ids = {r["id"] for r in data["routines"]}
    key = data["package"]["owner"] + "." + data["package"]["name"]
    texts = {}
    if source_root is not None:
        base = Path(source_root).resolve()
        for sid, src in sources.items():
            path = (base / src["path"]).resolve()
            if not path.is_relative_to(base):
                raise ValueError(f"Source outside root: {path}")
            raw = path.read_bytes()
            if hashlib.sha256(raw).hexdigest() != src["sha256"]:
                raise ValueError(f"Stale source hash: {path}")
            texts[sid] = raw.decode("utf-8-sig").splitlines()
            if len(texts[sid]) != src["lineCount"]:
                raise ValueError(f"Source line count mismatch: {path}")
    for finding in data["findings"]:
        if finding["routine"] is not None and finding["routine"] not in routine_ids:
            raise ValueError(f"Unknown routine: {finding['routine']}")
        if finding["confidence"] != "HIGH" and not finding["uncertainty"].strip():
            raise ValueError(f"Uncertainty required: {finding['id']}")
        for ev in finding["evidence"]:
            if ev["sourceId"] not in sources:
                raise ValueError(f"Unknown source: {ev['sourceId']}")
            if not 1 <= ev["startLine"] <= ev["endLine"] <= sources[ev["sourceId"]]["lineCount"]:
                raise ValueError(f"Invalid evidence range: {finding['id']}")
            if texts and ev["excerpt"] not in "\n".join(texts[ev["sourceId"]][ev["startLine"]-1:ev["endLine"]]):
                raise ValueError(f"Evidence excerpt mismatch: {finding['id']}")
    for item in data["routines"] + data["dependencies"]:
        if not set(item["findingIds"]) <= finding_ids:
            raise ValueError(f"Dangling finding reference: {item['id']}")
    for dep in data["dependencies"]:
        if dep["from"] != key:
            raise ValueError(f"Dependency from must be {key}")
        if (dep["resolution"] == "RESOLVED") != (dep["to"] is not None):
            raise ValueError(f"Inconsistent dependency resolution: {dep['id']}")
    return key


def build(folder, source_root=None):
    check = validator()
    packages, accesses, deps = {}, [], []
    for path in sorted(Path(folder).glob("*.txt")):
        data = read(path)
        key = validate(data, check, source_root)
        if key in packages:
            raise ValueError(f"Duplicate package: {key}")
        packages[key] = data
        for f in data["findings"]:
            if f["category"] in ("TABLE", "COLUMN"):
                accesses.append({"package": key, **f})
        deps.extend({"package": key, **d} for d in data["dependencies"])
    return {"schemaVersion": "1.0", "packages": list(packages.values()),
            "accesses": accesses, "dependencies": deps,
            "limitations": ["Impact uses resolved dependencies only; dynamic and runtime links may be missing.",
                            "Source bytes checked." if source_root else "Source hashes and excerpts were not checked against files."]}


def affected(inventory, target):
    seen = {target}
    while True:
        expanded = seen | {d["from"] for d in inventory["dependencies"]
                           if d["resolution"] == "RESOLVED" and d["to"] in seen}
        if expanded == seen:
            return sorted(seen)
        seen = expanded


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    subs = parser.add_subparsers(dest="command", required=True)
    for name in ("validate", "build"):
        sub = subs.add_parser(name)
        sub.add_argument("--input", type=Path, default=ROOT / "analysis/packages")
        sub.add_argument("--source-root", type=Path)
        if name == "build":
            sub.add_argument("--output", type=Path, default=ROOT / "analysis/inventory.txt")
    sub = subs.add_parser("affected")
    sub.add_argument("--inventory", type=Path, default=ROOT / "analysis/inventory.txt")
    sub.add_argument("--package", required=True, help="Canonical OWNER.PACKAGE or object identity")
    args = parser.parse_args()
    try:
        if args.command == "affected":
            print(json.dumps({"reviewCandidates": affected(read(args.inventory), args.package),
                              "limitations": "Resolved edges only; inspect unknown dependencies separately."}, indent=2))
            return
        result = build(args.input, args.source_root)
        if args.command == "build":
            args.output.parent.mkdir(parents=True, exist_ok=True)
            args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        print(f"Validated {len(result['packages'])} package(s).")
    except (ValueError, OSError, UnicodeError) as exc:
        parser.exit(1, f"Error: {exc}\n")
    except Exception as exc:
        # jsonschema validation errors carry a useful instance path.
        parser.exit(1, f"Validation failed: {exc}\n")


if __name__ == "__main__":
    main()
