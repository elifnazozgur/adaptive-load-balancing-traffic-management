# Cross-platform CSV parity

All 17 CSVs matched byte-for-byte across Linux, Windows, and macOS for the 1.0.0 release candidate at `4a92a35f6ae3b8a2a9fab3f40ac5308cf330a816`. Each runner completed 650 runs with seeds 42–46 and 100,000 configured requests for non-fixed scenarios. [GitHub Actions run](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/actions/runs/47158214336)

| Runner | Operating system | Architecture | JDK |
|---|---|---|---|
| Linux | `Linux-7.0.0-1020-azure-x86_64-with-glibc2.43` | `x86_64` | OpenJDK Runtime Environment Temurin-21.0.13.1+2 (build 21.0.13.1+2-LTS) |
| Windows | `Windows-2025Server-10.0.26100-SP0` | `AMD64` | OpenJDK Runtime Environment Temurin-21.0.13.1+2 (build 21.0.13.1+2-LTS) |
| macOS | `macOS-15.7.9-x86_64-i386-64bit` | `x86_64` | OpenJDK Runtime Environment Temurin-21.0.12.1+1 (build 21.0.12.1+1-LTS) |

## SHA-256 by scenario and variant

The comparison used each CSV's original bytes. The filename timestamp was removed from the lookup key. The workflow artifacts retain each runner's CSV files and manifest.

```text
bc60bbe1239483ec66a227a367d683d491a920355e3d528027258efdd8421ea9  base/BURST.csv
2d31c69df9eaedb28abc9ca12252fc12e36f6eaa4fcde61643a14d9e95114a48  base/EQUAL.csv
b1ea99997c9d1f90db03767658ad4a207377cd5924121d40e927e23cbccc74da  base/HETEROGENEOUS.csv
64f58113dafefe272cc3fb328380e79e37f4caef004f51989e9951c935100a13  base/HOT_SPOT.csv
7681d5297ab775b3b45b6c0776c1d5c437eb574d5ca2ce51594d7a6326b23b68  base/SERVER_FAILURE.csv
7c15cc5ab35f229b2e13c340c51ae5aa43e79f62a46b585e43468e07e55ae096  grid/BURST_breaker-off_retry-off.csv
2aad1914ebf7570fc9ccf193bf8ae61fcc37c43694cb99e9c38525fbf8694a9d  grid/BURST_breaker-off_retry-on.csv
7c15cc5ab35f229b2e13c340c51ae5aa43e79f62a46b585e43468e07e55ae096  grid/BURST_breaker-on_retry-off.csv
2aad1914ebf7570fc9ccf193bf8ae61fcc37c43694cb99e9c38525fbf8694a9d  grid/BURST_breaker-on_retry-on.csv
df19d545ed90c3b27873dc3c20e58f9c9eb51b3af250ccfc10880ca43b2ebdab  grid/SERVER_FAILURE_breaker-off_retry-off.csv
e4fd3b461ddbe709ddb0e43b05e428381f3d468cdda78046b4f8884d051633a9  grid/SERVER_FAILURE_breaker-off_retry-on.csv
d7df9e70f0ac487233f949484fc7403daf49f85a496cbef39decb2995a245496  grid/SERVER_FAILURE_breaker-on_retry-off.csv
9f57c98f57da59249ad7089f60918a3b7543544e764dcca37f5fae82768a35ff  grid/SERVER_FAILURE_breaker-on_retry-on.csv
14cedfd76b297be5ece4877447762ba62488f1ff1d5f7b8353a91204e469da22  sweep/SERVER_FAILURE_interval-1000ms.csv
06fefe6885990bb4272f1a965e5b7830f7efafd8084a9dd83dc19afbdb36dca4  sweep/SERVER_FAILURE_interval-2000ms.csv
def4b7aa2bdf69a1d0de3cd9ef070e96ac87b271329e3206c253f07652b690f7  sweep/SERVER_FAILURE_interval-250ms.csv
6dcf014b9d7e540d8896116ea431dee696dea964f33cb74a25ebce3b7abc256a  sweep/SERVER_FAILURE_interval-500ms.csv
```

The **CSV parity** workflow also accepts a release tag or commit as its manual input. This run verifies the candidate commit recorded above.
