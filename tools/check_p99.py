#!/usr/bin/env python3
"""Check all campaign P99 summaries using Decimal arithmetic and compare a prior revision."""
import argparse
import csv
import hashlib
import io
import json
import subprocess
from collections import defaultdict
from decimal import Decimal, localcontext
from pathlib import Path


def stats(values):
    with localcontext() as context:
        context.prec = 40
        samples = [Decimal(value) for value in values]
        mean = sum(samples) / len(samples)
        sd = (sum((value - mean) ** 2 for value in samples) / (len(samples) - 1)).sqrt()
        return {"n": len(samples), "mean": float(mean), "sd": float(sd)}


def load(manifest, read):
    rows = {}
    for name, digest in manifest["csv_sha256"].items():
        data = read(name)
        if hashlib.sha256(data).hexdigest() != digest:
            raise ValueError("CSV hash mismatch: " + name)
        path = Path(name)
        for row in csv.DictReader(io.StringIO(data.decode("utf-8"))):
            values = [Decimal(row[field]) for field in ("p50_ms", "p95_ms", "p99_ms")]
            if not all(value.is_finite() for value in values) or not 0 <= values[0] <= values[1] <= values[2]:
                raise ValueError("Invalid percentile ordering: " + str(row))
            key = (path.parent.name, path.name.split("_", 1)[1], row["strategy"], row["monitor"], row["seed"])
            if key in rows:
                raise ValueError("Duplicate campaign run: " + str(key))
            rows[key] = {**row, "file": path.name}
    if len(rows) != 650:
        raise ValueError("Expected all 650 campaign runs")
    return rows


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--campaign", type=Path, default=Path("results/campaign"))
    parser.add_argument("--charts", type=Path, default=Path("results/charts"))
    parser.add_argument("--baseline-commit", required=True)
    args = parser.parse_args()
    current_manifest = (args.campaign / "manifest.json").read_bytes()
    current = load(json.loads(current_manifest), lambda name: (args.campaign / name).read_bytes())
    commit = subprocess.check_output(["git", "rev-parse", "--verify", "--end-of-options", args.baseline_commit], text=True).strip()

    def prior_file(name):
        return subprocess.check_output(["git", "show", f"{commit}:results/campaign/{name}"])

    previous = load(json.loads(prior_file("manifest.json")), prior_file)
    if current.keys() != previous.keys():
        raise ValueError("Baseline and current campaign configurations differ")
    summary = json.loads((args.charts / "summary.json").read_text())
    if summary["source_manifest_sha256"] != hashlib.sha256(current_manifest).hexdigest():
        raise ValueError("Chart summary references another campaign")
    checked = 0
    for group, keys in [("base", ["scenario", "strategy", "monitor"]),
                        ("sweep", ["file", "strategy", "monitor"]),
                        ("grid", ["file", "strategy"])]:
        groups = defaultdict(list)
        for key, row in current.items():
            if key[0] == group:
                groups[tuple(row[field] for field in keys)].append(row["p99_ms"])
        summaries = {tuple(row[field] for field in keys): row["p99_ms"] for row in summary[group]}
        if groups.keys() != summaries.keys():
            raise ValueError("Missing or extra P99 summary groups: " + group)
        for key, values in groups.items():
            expected, actual = stats(values), summaries[key]
            if len(values) != 5 or actual["n"] != 5 or any(abs(expected[field] - actual[field]) > 1e-9 for field in ("mean", "sd")):
                raise ValueError("P99 summary mismatch: " + str(key))
            checked += 1
    comparison = []
    for scenario, strategy, monitor in sorted({(r["scenario"], r["strategy"], r["monitor"]) for k, r in current.items() if k[0] == "base"}):
        keys = [k for k, r in current.items() if k[0] == "base" and (r["scenario"], r["strategy"], r["monitor"]) == (scenario, strategy, monitor)]
        comparison.append({"scenario": scenario, "strategy": strategy, "monitor": monitor,
                           "previous_p99_ms": stats(previous[k]["p99_ms"] for k in keys),
                           "current_p99_ms": stats(current[k]["p99_ms"] for k in keys)})
    report = {"source_manifest_sha256": hashlib.sha256(current_manifest).hexdigest(),
              "baseline_commit": commit, "percentile_ordering_runs_checked": len(current),
              "p99_summary_groups_independently_checked": checked,
              "p99_changed_runs": {group: sum(current[k]["p99_ms"] != previous[k]["p99_ms"] for k in current if k[0] == group)
                                   for group in ("base", "sweep", "grid")},
              "statistics": "mean and sample SD of five per-run P99 values, not a pooled-request P99",
              "base_comparison": comparison}
    (args.charts / "p99-validation.json").write_text(json.dumps(report, indent=2) + "\n")
    print(f"PASS: 650 ordered percentile triples; {checked} independently checked P99 mean/sample-SD groups.")
    print("P99 changes versus baseline:", report["p99_changed_runs"])


if __name__ == "__main__":
    main()
