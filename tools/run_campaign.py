#!/usr/bin/env python3
"""Run and validate the complete UC-04 campaign (#97), optionally replaying every CSV."""
import argparse
import csv
import hashlib
import json
import math
import shutil
import subprocess
import tempfile
import time
from pathlib import Path

from measure_runtime import machine

SCENARIOS = {"EQUAL", "HETEROGENEOUS", "HOT_SPOT", "SERVER_FAILURE", "BURST"}
STRATEGIES = {"ROUND_ROBIN", "WEIGHTED_ROUND_ROBIN", "LEAST_CONNECTIONS", "RANDOM", "ADAPTIVE"}
MONITORS = {"POLLING", "HEARTBEAT"}
HEADER = ("scenario,strategy,monitor,seed,requests,avg_ms,p50_ms,p95_ms,p99_ms,throughput_rps,"
          "succeeded,failed,timed_out,rejected,availability_pct,fairness,detection_ms,recovery_ms,"
          "failed_before_detection,monitoring_msgs,share_S1,share_S2,share_S3").split(",")


def logical_name(path):
    return path.name.split("_", 1)[1]


def validate(group, directory, seeds, requests):
    files = sorted(directory.glob("*.csv"))
    expected_names = ({f"{s}.csv" for s in SCENARIOS} if group == "base" else
                      {f"SERVER_FAILURE_interval-{ms}ms.csv" for ms in (250, 500, 1000, 2000)}
                      if group == "sweep" else
                      {f"{s}_breaker-{b}_retry-{r}.csv" for s in ("SERVER_FAILURE", "BURST")
                       for b in ("on", "off") for r in ("on", "off")})
    if {logical_name(f) for f in files} != expected_names or len(files) != len(expected_names):
        raise ValueError(f"{group}: missing or unexpected scenario/variant CSVs")
    total = 0
    for path in files:
        raw = path.read_bytes()
        if b"\n" in raw.replace(b"\r\n", b""):
            raise ValueError(f"{path}: expected CRLF records")
        with path.open(encoding="utf-8", newline="") as f:
            reader = csv.DictReader(f)
            if reader.fieldnames != HEADER:
                raise ValueError(f"{path}: incorrect schema")
            rows = list(reader)
        monitors = {"POLLING"} if group == "grid" else MONITORS
        expected = {(strategy, monitor, seed) for strategy in STRATEGIES for monitor in monitors
                    for seed in range(42, 42 + seeds)}
        found = set()
        for row in rows:
            key = row["strategy"], row["monitor"], int(row["seed"])
            if key in found:
                raise ValueError(f"{path}: duplicate run {key}")
            found.add(key)
            if row["scenario"] not in SCENARIOS:
                raise ValueError(f"{path}: unknown scenario")
            if not logical_name(path).startswith(row["scenario"] + (".csv" if group == "base" else "_")):
                raise ValueError(f"{path}: row scenario does not match filename")
            if group == "sweep" and row["scenario"] != "SERVER_FAILURE":
                raise ValueError(f"{path}: sweep must use SERVER_FAILURE")
            count = int(row["requests"])
            if count != sum(int(row[k]) for k in ("succeeded", "failed", "timed_out", "rejected")):
                raise ValueError(f"{path}: outcomes do not sum to requests")
            if row["scenario"] not in {"SERVER_FAILURE", "BURST"} and count != requests:
                raise ValueError(f"{path}: wrong workload size")
            for name in HEADER[5:]:
                if row[name] and not math.isfinite(float(row[name])):
                    raise ValueError(f"{path}: non-finite {name}")
        if found != expected or len(rows) != len(expected):
            raise ValueError(f"{path}: missing or unexpected run combinations")
        total += len(rows)
    return total


def execute(root, java, jar, seeds, requests):
    commands = {
        "base": ["-jar", str(jar), "--scenario", "ALL", "--strategy", "ALL", "--monitor", "ALL",
                 "--requests", str(requests), "--seeds", str(seeds)],
        "sweep": ["-cp", str(jar), "com.bil482.loadbalancer.experiment.Experiments", "sweep", "--seeds", str(seeds)],
        "grid": ["-cp", str(jar), "com.bil482.loadbalancer.experiment.Experiments", "grid", "--seeds", str(seeds)],
    }
    counts = {}
    for group, args in commands.items():
        directory = root / group
        directory.mkdir(parents=True)
        command = [java, "-Xms128m", "-Xmx512m", "-Duser.timezone=Europe/Istanbul", *args, "--out", str(directory)]
        start = time.perf_counter()
        result = subprocess.run(command, capture_output=True, text=True, check=True)
        (directory / "console.txt").write_text(result.stdout, encoding="utf-8")
        if result.stderr or "FAILED run:" in result.stdout:
            raise RuntimeError(f"{group} failed: {result.stderr}\n{result.stdout}")
        counts[group] = validate(group, directory, seeds, requests)
        print(f"{group}: {counts[group]} complete runs in {time.perf_counter() - start:.2f} s", flush=True)
    return counts


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--java", default="java")
    p.add_argument("--jar", type=Path, default=Path("target/adaptive-load-balancer.jar"))
    p.add_argument("--out", type=Path, default=Path("results/campaign"))
    p.add_argument("--seeds", type=int, default=5)
    p.add_argument("--requests", type=int, default=100_000)
    p.add_argument("--verify-replay", action="store_true")
    args = p.parse_args()
    if not 1 <= args.seeds <= 1000 or not 1 <= args.requests <= 1_000_000:
        p.error("seeds must be 1..1000 and requests 1..1000000")
    if args.out.exists() and any(args.out.iterdir()):
        p.error("output directory must be new or empty; existing evidence is never overwritten")
    jar = args.jar.resolve(strict=True)
    with tempfile.TemporaryDirectory(prefix="campaign-") as tmp:
        first = Path(tmp) / "first"
        counts = execute(first, args.java, jar, args.seeds, args.requests)
        if args.verify_replay:
            second = Path(tmp) / "replay"
            execute(second, args.java, jar, args.seeds, args.requests)
            for group in counts:
                one = {logical_name(f): f.read_bytes() for f in (first / group).glob("*.csv")}
                two = {logical_name(f): f.read_bytes() for f in (second / group).glob("*.csv")}
                if one != two:
                    raise ValueError(f"{group}: replay CSV contents differ")
            print("All replayed CSVs are byte-identical (filenames may have different timestamps).", flush=True)
        manifest = {
            "source_commit": subprocess.check_output(["git", "rev-parse", "HEAD"], text=True).strip(),
            "production_source_tree": subprocess.check_output(["git", "rev-parse", "HEAD:src/main/java"], text=True).strip(),
            "jar_sha256": hashlib.sha256(jar.read_bytes()).hexdigest(), "machine": machine(args.java),
            "seeds": list(range(42, 42 + args.seeds)), "requests_for_nonfixed_scenarios": args.requests,
            "fixed_scenario_duration_seconds": 100, "timezone_for_filenames": "Europe/Istanbul",
            "monitor_start_phase": "fourth independent split stream; uniform [0, selected monitor interval)",
            "counts": counts, "total_runs": sum(counts.values()), "replay_byte_identical": args.verify_replay,
            "csv_sha256": {str(f.relative_to(first)): hashlib.sha256(f.read_bytes()).hexdigest()
                           for f in sorted(first.rglob("*.csv"))},
        }
        (first / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
        shutil.copytree(first, args.out, dirs_exist_ok=True)


if __name__ == "__main__":
    main()
