# Graph Report - exc-toplant--oda-panel  (2026-12-02)

## Corpus Check
- 26 files · ~14,150 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 14 file(s) not represented in the graph (top: .xml 6, .properties 2, (none) 1)

## Summary
- 382 nodes · 743 edges · 30 communities (13 shown, 17 thin omitted)
- Extraction: 96% EXTRACTED · 4% INFERRED · 0% AMBIGUOUS · INFERRED: 33 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `b6c2916a`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- MainActivity.java
- org.junit.Test
- Config
- EwsClient.java
- Ntlm
- .parse
- with
- CLAUDE.md
- release
- layout-check.mjs
- PanelServer
- Oda Paneli (Exchange 2019, Android tablet)
- SettingsActivity.java
- env
- steps
- screen-test
- on

## God Nodes (most connected - your core abstractions)
1. `CoreTest` - 28 edges
2. `MainActivity` - 21 edges
3. `Ews` - 20 edges
4. `SettingsActivity` - 19 edges
5. `Ntlm` - 19 edges
6. `with` - 18 edges
7. `EwsClient` - 17 edges
8. `Config` - 15 edges
9. `PanelServer` - 14 edges
10. `Meeting` - 13 edges

## Surprising Connections (you probably didn't know these)
- `MainActivity` --references--> `EwsClient`  [EXTRACTED]
  app/src/main/java/tr/com/tks/odapanel/MainActivity.java → core/src/main/java/tr/com/tks/odapanel/EwsClient.java
- `Room` --references--> `Meeting`  [EXTRACTED]
  server/src/main/java/tr/com/tks/odapanel/PanelServer.java → core/src/main/java/tr/com/tks/odapanel/Ews.java
- `PanelServer` --references--> `EwsClient`  [EXTRACTED]
  server/src/main/java/tr/com/tks/odapanel/PanelServer.java → core/src/main/java/tr/com/tks/odapanel/EwsClient.java
- `Room` --references--> `EwsSettings`  [EXTRACTED]
  server/src/main/java/tr/com/tks/odapanel/PanelServer.java → core/src/main/java/tr/com/tks/odapanel/EwsSettings.java
- `Config` --inherits--> `EwsSettings`  [EXTRACTED]
  app/src/main/java/tr/com/tks/odapanel/Config.java → core/src/main/java/tr/com/tks/odapanel/EwsSettings.java

## Import Cycles
- None detected.

## Communities (30 total, 17 thin omitted)

### Community 0 - "MainActivity.java"
Cohesion: 0.10
Nodes (3): MainActivity, Bridge, WebViewClient

### Community 1 - "org.junit.Test"
Cohesion: 0.09
Nodes (5): Ews, EwsException, Md4, PanelJson, CoreTest

### Community 2 - "Config"
Cohesion: 0.09
Nodes (3): BootReceiver, Config, InstallReceiver

### Community 4 - "EwsClient.java"
Cohesion: 0.10
Nodes (5): Meeting, EwsClient, AuthFailure, Failure, EwsSettings

### Community 7 - "with"
Cohesion: 0.12
Nodes (16): with, api-level, arch, distribution, fetch-depth, files, java-version, make_latest (+8 more)

### Community 9 - "release"
Cohesion: 0.18
Nodes (11): runs-on, jobs, check, release, name, permissions, contents, if (+3 more)

### Community 10 - "layout-check.mjs"
Cohesion: 0.15
Nodes (8): cur, D14, DATA, K14, many, now, require, SIZES

### Community 11 - "PanelServer"
Cohesion: 0.20
Nodes (3): PanelServer, Room, PanelServerTest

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
- **17 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `EwsClient` connect `EwsClient.java` to `MainActivity.java`, `SettingsActivity.java`, `PanelServer`?**
  _High betweenness centrality (0.104) - this node is a cross-community bridge._
- **Should `MainActivity.java` be split into smaller, more focused modules?**
  _Cohesion score 0.10384068278805121 - nodes in this community are weakly interconnected._
- **Why does `MainActivity` connect `MainActivity.java` to `SettingsActivity.java`, `MainActivity.java`, `EwsClient.java`?**
  _High betweenness centrality (0.078) - this node is a cross-community bridge._
- **Should `org.junit.Test` be split into smaller, more focused modules?**
  _Cohesion score 0.08853410740203194 - nodes in this community are weakly interconnected._
- **Why does `CoreTest` connect `org.junit.Test` to `CoreTest.java`, `Ntlm`, `.parse`?**
  _High betweenness centrality (0.049) - this node is a cross-community bridge._
- **Should `Config` be split into smaller, more focused modules?**
  _Cohesion score 0.0945945945945946 - nodes in this community are weakly interconnected._
- **Should `EwsClient.java` be split into smaller, more focused modules?**
  _Cohesion score 0.1028225806451613 - nodes in this community are weakly interconnected._