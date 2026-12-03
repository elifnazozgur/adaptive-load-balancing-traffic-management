# Extensibility and security inspection

Issue #96; Plan §11 AT-18/AT-21, SRS NFR-M1 and Architecture §10.

## AT-18: PASS

The probe commit `ebe554f` added `DummyStrategy.java` and one `StrategyType.DUMMY`
factory registration: **two production files**, with no load-balancer, CLI or existing
strategy changes. Its CLI run completed all 100 requests successfully.
Commit `c99faaf` removed the temporary probe. The final source tree has the original
five strategies; the probe and removal remain visible in this PR's commit history.
The complete diff is saved in `96-dummy-strategy.patch` and the CLI report in
`96-extensibility.json`.

To repeat the probe without changing your working branch:

```sh
git worktree add --detach ../at18-probe ebe554f
cd ../at18-probe
mvn -Dmaven.test.skip=true package
java -jar target/adaptive-load-balancer.jar --scenario EQUAL --strategy DUMMY --requests 100 --seeds 1 --monitor POLLING --out results/at18
```

The old fixed-five-strategy tests are intentionally excluded during this temporary
addition; the end-to-end CLI verifies the extension. After removal, `mvn clean verify`
passes all 538 tests. `git diff 900b9e8 HEAD -- src/main/java` is empty.

## AT-21: Partial

`96-security.json` records the dependency versions and repository API observations.
The default simulator has no third-party runtime dependencies. JUnit, JMH, annotation
processor and explicitly configured Maven plugin versions are fixed; JMH is opt-in.
The two GitHub Actions use `@v4` tags, which are not immutable commit pins.

Linux runtime inspection covered all 50 scenario × strategy × monitor combinations
with seed 42. No production source references `java.net` or network-channel APIs,
and the syscall trace has no INET bind/connect/listen operations. The JVM does open
transient INET capability-probe sockets and Unix IPC sockets. The same network syscall
counts occur in the unrelated file-I/O program `96-JvmIoBaseline.java`; both complete
successfully. We therefore claim **no application network endpoints**, not literally
zero operating-system socket calls. Raw traces are retained for inspection. Normal
HotSpot implicit-null-check SIGSEGV signals in these traces are handled by the JVM;
the processes exit successfully.

Reproduce on Linux with JDK 17+, Maven and `strace` (ptrace permission required):

```sh
mvn clean verify
strace -f -e trace=network,close -o runtime.trace java -jar target/adaptive-load-balancer.jar --scenario ALL --strategy ALL --requests 500 --seeds 1 --monitor ALL --out results/at21
javac -d /tmp docs/evidence/96-JvmIoBaseline.java
strace -f -e trace=network,close -o baseline.trace java -cp /tmp JvmIoBaseline
```

GitHub reports `main.protected=false`. Branch protection is unavailable for this
private repository on its current GitHub plan. Before merging to `main`, the team
checks that the pull request has one teammate approval and all four
[CI builds](../../.github/workflows/ci.yml) pass (Linux and Windows with Java 17
and 21).

AT-21 is **Partial** for this delivery. The runtime and dependency evidence is
recorded above. The branch-protection criterion remains unmet because GitHub does
not enforce the merge checks on `main`.
