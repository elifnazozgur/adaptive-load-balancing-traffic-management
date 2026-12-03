#!/usr/bin/env python3
"""Render #100's scenario/sweep/grid figures from the verified #97 CSVs."""
import argparse
import csv
import hashlib
import json
import re
import statistics as st
from collections import defaultdict
from pathlib import Path

import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt

from run_campaign import validate

STRATEGIES = ["ROUND_ROBIN", "WEIGHTED_ROUND_ROBIN", "LEAST_CONNECTIONS", "RANDOM", "ADAPTIVE"]
SHORT = ["RR", "WRR", "LC", "RND", "ADP"]
MONITORS = ["POLLING", "HEARTBEAT"]
COLORS = ["#2471a3", "#d35400", "#27ae60", "#7d3c98"]
FIELDS = ["avg_ms", "p95_ms", "p99_ms", "throughput_rps", "availability_pct", "fairness",
          "rejected", "failed_before_detection", "share_S1", "share_S2", "share_S3"]


def stat(values):
    values = list(values)
    return {"n": len(values), "mean": st.mean(values), "sd": st.stdev(values) if len(values) > 1 else 0.0}


def read(directory):
    rows = []
    for f in sorted(directory.glob("*.csv")):
        with f.open(encoding="utf-8", newline="") as stream:
            for r in csv.DictReader(stream):
                r["file"] = f.name
                rows.append(r)
    return rows


def grouped(rows, keys, fields):
    groups = defaultdict(list)
    for r in rows:
        groups[tuple(r[k] for k in keys)].append(r)
    return [{**dict(zip(keys, key)), **{f: stat(float(r[f]) for r in values) for f in fields}}
            for key, values in sorted(groups.items())]


def validate_percentiles(rows):
    for row in rows:
        p50, p95, p99 = (float(row[field]) for field in ("p50_ms", "p95_ms", "p99_ms"))
        if not 0 <= p50 <= p95 <= p99:
            raise ValueError("Unordered latency percentiles: " + str(row))


def save(fig, out, name):
    fig.savefig(out / (name + ".png"), dpi=180, metadata={"Software": "plot_campaign.py"})
    svg = out / (name + ".svg")
    fig.savefig(svg, metadata={"Date": None, "Creator": "plot_campaign.py"})
    # Matplotlib puts insignificant trailing spaces in path records. Keep exported
    # vector diffs clean without changing the SVG geometry or text.
    svg.write_text("\n".join(line.rstrip() for line in svg.read_text().splitlines()) + "\n")
    plt.close(fig)


def scenarios(rows, out):
    for scenario in sorted({r["scenario"] for r in rows}):
        selected = [r for r in rows if r["scenario"] == scenario]
        fig = plt.figure(figsize=(15, 8), layout="constrained")
        layout = fig.add_gridspec(2, 3)
        axes = [fig.add_subplot(layout[0, i]) for i in range(3)]
        axes.append(fig.add_subplot(layout[1, 0]))
        fig.suptitle(scenario + " — mean ± sample SD across five seeds", fontsize=15)
        for ax, field, title in zip(axes, ["p95_ms", "p99_ms", "availability_pct", "fairness"],
                                   ["P95 successful latency (ms, log scale)",
                                    "P99 successful latency (ms, log scale)",
                                    "Availability (%)", "Capacity-normalized fairness"]):
            for m, monitor in enumerate(MONITORS):
                stats = [stat(float(r[field]) for r in selected if r["strategy"] == s and r["monitor"] == monitor)
                         for s in STRATEGIES]
                ax.bar([i + (m - 0.5) * 0.36 for i in range(5)], [x["mean"] for x in stats], 0.34,
                       yerr=[x["sd"] for x in stats], capsize=2, label=monitor, color=COLORS[m])
            ax.set_xticks(range(5), SHORT)
            ax.set_title(title)
            ax.grid(axis="y", alpha=0.2)
            ax.set_axisbelow(True)
            if field in ("p95_ms", "p99_ms"):
                ax.set_yscale("log")
                ax.legend(fontsize=8)
            else:
                ax.set_ylim(0, 105 if field == "availability_pct" else 1.05)
        ax = fig.add_subplot(layout[1, 1:])
        pairs = [(s, m) for s in STRATEGIES for m in MONITORS]
        bottoms = [0.0] * 10
        for i in range(3):
            vals = [st.mean(float(r[f"share_S{i+1}"]) for r in selected
                            if r["strategy"] == s and r["monitor"] == m) for s, m in pairs]
            ax.bar(range(10), vals, bottom=bottoms, color=COLORS[i], label=f"S{i+1}")
            bottoms = [a + b for a, b in zip(bottoms, vals)]
        ax.set_xticks(range(10), [s + "\n" + m[0] for s in SHORT for m in MONITORS], fontsize=8)
        ax.set_ylim(0, 108)
        ax.set_title("Backend-attributed final outcomes (%) — P/H = monitor")
        ax.legend(ncol=3, fontsize=8, loc="upper right")
        save(fig, out, scenario)


def sweep(rows, out):
    intervals = [0.25, 0.5, 1.0, 2.0]
    for r in rows:
        r["interval"] = int(re.search(r"interval-(\d+)ms", r["file"])[1]) / 1000
    fig, axes = plt.subplots(1, 2, figsize=(12, 4.5), layout="constrained")
    fig.suptitle("SERVER_FAILURE interval sweep — strategy-averaged per seed; mean ± sample SD")
    for m, monitor in enumerate(MONITORS):
        for ax, field in zip(axes, ("detection_ms", "message_rate")):
            stats = []
            for interval in intervals:
                chosen = [r for r in rows if r["monitor"] == monitor and r["interval"] == interval]
                per_seed = []
                for seed in sorted({r["seed"] for r in chosen}):
                    values = []
                    for r in chosen:
                        if r["seed"] != seed:
                            continue
                        if field == "detection_ms":
                            values.append(float(r[field]))
                        else:
                            # CSV throughput has two decimals; this duration/rate is approximate.
                            duration = max(100, int(r["succeeded"]) / float(r["throughput_rps"]))
                            values.append(int(r["monitoring_msgs"]) / duration)
                    per_seed.append(st.mean(values))
                stats.append(stat(per_seed))
            ax.errorbar(intervals, [s["mean"] for s in stats], yerr=[s["sd"] for s in stats],
                        marker="o", capsize=3, color=COLORS[m], label=monitor)
            ax.set_xticks(intervals)
            ax.set_xlabel("Monitor interval (s)")
            ax.grid(alpha=0.2)
            ax.legend()
    axes[0].set_ylabel("Detection time (ms)")
    axes[0].set_title("Independent seeded start phase in [0, interval)")
    axes[1].set_ylabel("Approx. monitoring messages / simulated second")
    axes[1].set_title("Rate inferred from rounded CSV throughput")
    save(fig, out, "monitoring-sweep")


def grid(rows, out):
    policies = [(b, r) for b in ("on", "off") for r in ("on", "off")]
    fig, axes = plt.subplots(2, 3, figsize=(15, 8), layout="constrained")
    fig.suptitle("Breaker/retry grid — POLLING; mean ± sample SD across five seeds")
    for row_index, scenario in enumerate(("SERVER_FAILURE", "BURST")):
        for col, metric in enumerate(("availability_pct", "unsuccessful", "failed_before_detection")):
            ax = axes[row_index, col]
            for p, (breaker, retry) in enumerate(policies):
                selected = [r for r in rows if r["scenario"] == scenario
                            and f"breaker-{breaker}_retry-{retry}" in r["file"]]
                stats = []
                for s in STRATEGIES:
                    samples = [r for r in selected if r["strategy"] == s]
                    values = [(int(r["failed"]) + int(r["timed_out"]) + int(r["rejected"]))
                              if metric == "unsuccessful" else float(r[metric]) for r in samples]
                    stats.append(stat(values))
                ax.bar([i + (p - 1.5) * 0.2 for i in range(5)], [s["mean"] for s in stats], 0.19,
                       yerr=[s["sd"] for s in stats], capsize=1.5, color=COLORS[p],
                       label=f"CB {breaker}, retry {retry}")
            ax.set_xticks(range(5), SHORT)
            ax.set_title(scenario + " — " + {"availability_pct": "availability (%)",
                         "unsuccessful": "unsuccessful requests", "failed_before_detection": "failed before detection"}[metric])
            ax.grid(axis="y", alpha=0.2)
            ax.set_axisbelow(True)
            if metric == "availability_pct":
                ax.set_ylim(0, 105)
            else:
                # Counts cannot be negative; numeric SD remains unmodified in summary.json.
                ax.set_ylim(bottom=0)
    axes[0, 0].legend(fontsize=7)
    save(fig, out, "breaker-retry-grid")


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--campaign", type=Path, default=Path("results/campaign"))
    p.add_argument("--out", type=Path, default=Path("results/charts"))
    args = p.parse_args()
    manifest = json.loads((args.campaign / "manifest.json").read_text())
    if manifest["total_runs"] != 650 or len(manifest["seeds"]) != 5:
        p.error("these figures require the full five-seed 650-run campaign")
    for name, digest in manifest["csv_sha256"].items():
        if hashlib.sha256((args.campaign / name).read_bytes()).hexdigest() != digest:
            raise ValueError("CSV hash mismatch: " + name)
    for group in ("base", "sweep", "grid"):
        validate(group, args.campaign / group, 5, manifest["requests_for_nonfixed_scenarios"])
    args.out.mkdir(parents=True, exist_ok=True)
    plt.rcParams.update({"font.family": "DejaVu Sans", "svg.hashsalt": "adaptive-load-balancer",
                         "axes.spines.top": False, "axes.spines.right": False, "font.size": 9})
    base, sweeps, grids = [read(args.campaign / g) for g in ("base", "sweep", "grid")]
    validate_percentiles(base + sweeps + grids)
    scenarios(base, args.out)
    sweep(sweeps, args.out)
    grid(grids, args.out)
    summary = {"source_manifest_sha256": hashlib.sha256((args.campaign / "manifest.json").read_bytes()).hexdigest(),
               "monitor_start_phase": manifest.get("monitor_start_phase", "unspecified"),
               "statistics": "mean and sample SD across five seeds; descriptive, not confidence intervals",
               "latency_percentiles": "per-run nearest-rank percentiles of successful requests; seed means are not pooled-request percentiles",
               "base": grouped(base, ["scenario", "strategy", "monitor"], FIELDS),
               "sweep": grouped(sweeps, ["file", "strategy", "monitor"], ["p95_ms", "p99_ms"]),
               "grid": grouped(grids, ["file", "strategy"], ["availability_pct", "failed", "timed_out",
                                                            "rejected", "failed_before_detection", "p95_ms", "p99_ms"])}
    (args.out / "summary.json").write_text(json.dumps(summary, indent=2) + "\n", encoding="utf-8")
    print("Verified 650 input rows; wrote seven PNG/SVG figure pairs and independent seed summaries.")


if __name__ == "__main__":
    main()
