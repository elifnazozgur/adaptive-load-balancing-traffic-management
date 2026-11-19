# Dispatch and full-run performance evidence

Issue #90; SRS NFR-P1/NFR-P2 and Plan §11 AT-15/AT-16.

## Reproduce

Requires JDK 17+, Maven 3 and Python 3. Build the normal simulator first:

```sh
mvn clean verify
python3 tools/measure_runtime.py
```

The timing tool runs all five strategies separately with EQUAL, one million requests,
seed 42, polling and a 512 MiB heap. It checks that exactly one complete CSV row exists
for every timed process. Elapsed time includes JVM startup, simulation, metrics and
CSV output. The 60-second target is reported per strategy in `90-runtime.json`.

Build JMH only when measuring dispatch:

```sh
mvn -Pbenchmarks -DskipTests package
java -jar target/adaptive-load-balancer-0.1.0-SNAPSHOT-benchmarks.jar DispatchBenchmark -jvmArgs '-Xms128m -Xmx512m' -rf json -rff docs/evidence/90-jmh.json
```

JMH 1.37 measures `select()` with 50 immutable candidate views, one thread,
three 1-second warmups, five 1-second measurement iterations, and two fresh JVM forks
per strategy. Each trial creates its own strategy, seeded random stream and bus;
Adaptive receives latency samples before measurement. JMH consumes the returned
Optional. Health filtering, forwarding, event publication and fixture setup are
outside this microbenchmark. JMH's local parent/fork control socket is benchmark
infrastructure and is not opened by the simulation application.

## Machine and scope

Linux x86_64, AMD EPYC 9V74, OpenJDK 17.0.21+9; CPU quota 4 cores,
5 visible logical CPUs, memory limit 16 GiB. JVM heaps are limited to 512 MiB.
No other task was launched while the JMH measurement ran. This is a shared cloud
measurement, not a team-designated physical reference machine; repeat on that
machine before using these numbers as a hardware-independent performance guarantee.
The runtime and JMH measurements were sequential, not concurrent.

Machine/JVM details, individual full-run timings and complete JMH measurements,
including errors and confidence intervals, are in the adjacent JSON files.
The default Maven profile has no production dependencies; JMH and its source tree
are only enabled by `-Pbenchmarks`.

## Results on this machine

| Strategy | select mean (ns/op) | JMH error (ns/op) | 1M requests (s) | Targets |
|---|---:|---:|---:|---|
| ROUND_ROBIN | 3.079 | 0.163 | 1.036 | PASS |
| WEIGHTED_ROUND_ROBIN | 653.459 | 20.508 | 1.149 | PASS |
| LEAST_CONNECTIONS | 48.007 | 2.959 | 1.082 | PASS |
| RANDOM | 4.861 | 0.096 | 1.089 | PASS |
| ADAPTIVE | 444.829 | 26.200 | 1.053 | PASS |
