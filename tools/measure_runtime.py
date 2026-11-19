#!/usr/bin/env python3
"""AT-15 / NFR-P1: time complete one-million-request EQUAL CLI processes."""
import argparse
import csv
import json
import os
import platform
import subprocess
import tempfile
import time
from pathlib import Path


def machine(java):
    version = subprocess.run([java, "-version"], capture_output=True, text=True, check=True)
    info = {"os": platform.platform(), "architecture": platform.machine(), "logical_cpus": os.cpu_count(),
            "java": (version.stderr or version.stdout).strip()}
    cpu = Path("/proc/cpuinfo")
    if cpu.exists():
        info["cpu_model"] = next((s.split(":", 1)[1].strip() for s in cpu.read_text().splitlines()
                                  if s.startswith("model name")), "unknown")
    for name in ("cpu.max", "memory.max"):
        p = Path("/sys/fs/cgroup") / name
        if p.exists():
            info[name] = p.read_text().strip()
    return info


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--java", default="java")
    p.add_argument("--jar", type=Path, default=Path("target/adaptive-load-balancer.jar"))
    p.add_argument("--out", type=Path, default=Path("docs/evidence/90-runtime.json"))
    args = p.parse_args()
    evidence = {"machine": machine(args.java), "request_count": 1_000_000, "limit_seconds": 60,
                "scope": "Whole CLI process, including JVM startup, simulation, metrics and CSV output",
                "runs": []}
    with tempfile.TemporaryDirectory(prefix="at15-") as tmp:
        for strategy in ("ROUND_ROBIN", "WEIGHTED_ROUND_ROBIN", "LEAST_CONNECTIONS", "RANDOM", "ADAPTIVE"):
            out = Path(tmp) / strategy
            command = [args.java, "-Xms128m", "-Xmx512m", "-jar", str(args.jar.resolve()), "--scenario", "EQUAL",
                       "--strategy", strategy, "--requests", "1000000", "--seeds", "1", "--monitor", "POLLING",
                       "--out", str(out)]
            start = time.perf_counter()
            result = subprocess.run(command, capture_output=True, text=True, check=True)
            elapsed = time.perf_counter() - start
            if "FAILED run:" in result.stdout:
                raise RuntimeError(result.stdout)
            files = list(out.glob("*.csv"))
            if len(files) != 1:
                raise RuntimeError("Expected exactly one experiment CSV")
            with files[0].open(newline="", encoding="utf-8") as f:
                rows = list(csv.DictReader(f))
            if len(rows) != 1 or int(rows[0]["requests"]) != 1_000_000:
                raise RuntimeError("Incomplete timing run")
            evidence["runs"].append({"strategy": strategy, "seed": 42, "monitor": "POLLING",
                                     "elapsed_seconds": elapsed, "meets_target": elapsed <= 60,
                                     "report": rows[0]})
            print(f"{strategy}: {elapsed:.3f} s", flush=True)
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(evidence, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
