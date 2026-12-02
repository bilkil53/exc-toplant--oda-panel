# Graph Report - exc-toplant--oda-panel  (2026-12-02)

## Corpus Check
- 23 files · ~12,102 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 13 file(s) not represented in the graph (top: .xml 6, (none) 2, .properties 2)

## Summary
- 340 nodes · 622 edges · 31 communities (12 shown, 19 thin omitted)
- Extraction: 97% EXTRACTED · 3% INFERRED · 0% AMBIGUOUS · INFERRED: 18 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `70b847c6`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- MainActivity.java
- org.junit.Test
- Config
- Ews
- EwsClient.java
- Ntlm
- .parse
- with
- CLAUDE.md
- release
- layout-check.mjs
- Oda Paneli (Exchange 2019, Android tablet)
- SettingsActivity.java
- env
- steps
- screen-test
- on

## God Nodes (most connected - your core abstractions)
1. `CoreTest` - 28 edges
2. `MainActivity` - 20 edges
3. `Ews` - 20 edges
4. `Ntlm` - 19 edges
5. `with` - 18 edges
6. `SettingsActivity` - 18 edges
7. `EwsClient` - 16 edges
8. `Config` - 14 edges
9. `Meeting` - 12 edges
10. `env` - 11 edges

## Surprising Connections (you probably didn't know these)
- `Config` --inherits--> `EwsSettings`  [EXTRACTED]
  app/src/main/java/tr/com/tks/odapanel/Config.java → core/src/main/java/tr/com/tks/odapanel/EwsSettings.java
- `MainActivity` --references--> `EwsClient`  [EXTRACTED]
  app/src/main/java/tr/com/tks/odapanel/MainActivity.java → core/src/main/java/tr/com/tks/odapanel/EwsClient.java

## Import Cycles
- None detected.

## Communities (31 total, 19 thin omitted)

### Community 0 - "MainActivity.java"
Cohesion: 0.08
Nodes (3): MainActivity, Bridge, WebViewClient

### Community 1 - "org.junit.Test"
Cohesion: 0.13
Nodes (4): Meeting, Md4, PanelJson, CoreTest

### Community 2 - "Config"
Cohesion: 0.10
Nodes (3): BootReceiver, Config, InstallReceiver

### Community 4 - "EwsClient.java"
Cohesion: 0.10
Nodes (4): EwsClient, AuthFailure, Failure, EwsSettings

### Community 7 - "with"
Cohesion: 0.12
Nodes (16): with, api-level, arch, distribution, fetch-depth, files, java-version, make_latest (+8 more)

### Community 9 - "release"
Cohesion: 0.18
Nodes (11): runs-on, jobs, check, release, name, permissions, contents, if (+3 more)

### Community 10 - "layout-check.mjs"
Cohesion: 0.15
Nodes (8): cur, D14, DATA, K14, many, now, require, SIZES

### Community 14 - "Oda Paneli (Exchange 2019, Android tablet)"
Cohesion: 0.50
Nodes (3): Bilinen sınırlar, Derleme, Oda Paneli (Exchange 2019, Android tablet)

### Community 21 - "env"
Cohesion: 0.20
Nodes (10): GITHUB_TOKEN, K_AL, K_PW, KEY_ALIAS, KEY_PASSWORD, KEYSTORE_FILE, KEYSTORE_PASSWORD, KS_B64 (+2 more)

### Community 23 - "steps"
Cohesion: 0.52
Nodes (7): steps, steps, steps, if, name, run, uses

### Community 24 - "screen-test"
Cohesion: 0.29
Nodes (7): screen-test, profile, needs, runs-on, strategy, fail-fast, matrix

### Community 25 - "on"
Cohesion: 0.40
Nodes (5): on, pull_request, push, workflow_dispatch, branches

## Knowledge Gaps
- **19 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `EwsClient` connect `EwsClient.java` to `MainActivity.java`, `SettingsActivity.java`?**
  _High betweenness centrality (0.094) - this node is a cross-community bridge._
- **Should `MainActivity.java` be split into smaller, more focused modules?**
  _Cohesion score 0.08013937282229965 - nodes in this community are weakly interconnected._
- **Why does `MainActivity` connect `MainActivity.java` to `SettingsActivity.java`, `EwsClient.java`?**
  _High betweenness centrality (0.072) - this node is a cross-community bridge._
- **Should `org.junit.Test` be split into smaller, more focused modules?**
  _Cohesion score 0.13109243697478992 - nodes in this community are weakly interconnected._
- **Why does `CoreTest` connect `org.junit.Test` to `Ntlm`, `Ews.java`, `.parse`?**
  _High betweenness centrality (0.057) - this node is a cross-community bridge._
- **Should `Config` be split into smaller, more focused modules?**
  _Cohesion score 0.09841269841269841 - nodes in this community are weakly interconnected._
- **Should `EwsClient.java` be split into smaller, more focused modules?**
  _Cohesion score 0.0967741935483871 - nodes in this community are weakly interconnected._