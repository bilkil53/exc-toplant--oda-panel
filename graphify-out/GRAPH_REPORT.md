# Graph Report - exc-toplant--oda-panel  (2026-11-30)

## Corpus Check
- 21 files · ~12,000 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 12 file(s) not represented in the graph (top: .xml 6, .properties 2, (none) 1)

## Summary
- 330 nodes · 621 edges · 18 communities (8 shown, 10 thin omitted)
- Extraction: 97% EXTRACTED · 3% INFERRED · 0% AMBIGUOUS · INFERRED: 18 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `c1082085`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- MainActivity.java
- CoreTest
- Config
- EwsClient.java
- Ntlm
- .parse
- with
- CLAUDE.md
- release
- layout-check.mjs
- Oda Paneli (Exchange 2019, Android tablet)
- SettingsActivity.java

## God Nodes (most connected - your core abstractions)
1. `CoreTest` - 28 edges
2. `MainActivity` - 20 edges
3. `Ews` - 20 edges
4. `Ntlm` - 19 edges
5. `with` - 18 edges
6. `Config` - 18 edges
7. `SettingsActivity` - 18 edges
8. `EwsClient` - 16 edges
9. `Meeting` - 12 edges
10. `env` - 11 edges

## Surprising Connections (you probably didn't know these)
- `MainActivity` --references--> `EwsClient`  [EXTRACTED]
  app/src/main/java/tr/com/tks/odapanel/MainActivity.java → app/src/main/java/tr/com/tks/odapanel/EwsClient.java

## Import Cycles
- None detected.

## Communities (18 total, 10 thin omitted)

### Community 0 - "MainActivity.java"
Cohesion: 0.13
Nodes (3): MainActivity, Bridge, WebViewClient

### Community 1 - "CoreTest"
Cohesion: 0.09
Nodes (6): Ews, EwsException, Meeting, Md4, PanelJson, CoreTest

### Community 2 - "Config"
Cohesion: 0.10
Nodes (3): BootReceiver, Config, InstallReceiver

### Community 4 - "EwsClient.java"
Cohesion: 0.10
Nodes (3): EwsClient, AuthFailure, Failure

### Community 7 - "with"
Cohesion: 0.08
Nodes (33): steps, GITHUB_TOKEN, K_AL, K_PW, KEY_ALIAS, KEY_PASSWORD, KEYSTORE_FILE, KEYSTORE_PASSWORD (+25 more)

### Community 9 - "release"
Cohesion: 0.09
Nodes (23): runs-on, jobs, check, release, screen-test, profile, name, on (+15 more)

### Community 10 - "layout-check.mjs"
Cohesion: 0.15
Nodes (8): cur, D14, DATA, K14, many, now, require, SIZES

### Community 14 - "Oda Paneli (Exchange 2019, Android tablet)"
Cohesion: 0.50
Nodes (3): Bilinen sınırlar, Derleme, Oda Paneli (Exchange 2019, Android tablet)

## Knowledge Gaps
- **10 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `EwsClient` connect `EwsClient.java` to `MainActivity.java`, `CoreTest`, `SettingsActivity.java`, `Ntlm`?**
  _High betweenness centrality (0.090) - this node is a cross-community bridge._
- **Should `MainActivity.java` be split into smaller, more focused modules?**
  _Cohesion score 0.13227513227513227 - nodes in this community are weakly interconnected._
- **Why does `MainActivity` connect `MainActivity.java` to `SettingsActivity.java`, `Ews.java`, `EwsClient.java`?**
  _High betweenness centrality (0.074) - this node is a cross-community bridge._
- **Should `CoreTest` be split into smaller, more focused modules?**
  _Cohesion score 0.08709273182957393 - nodes in this community are weakly interconnected._
- **Why does `Config` connect `Config` to `MainActivity.java`, `CoreTest`, `EwsClient.java`, `Ntlm`?**
  _High betweenness centrality (0.059) - this node is a cross-community bridge._
- **Should `Config` be split into smaller, more focused modules?**
  _Cohesion score 0.09841269841269841 - nodes in this community are weakly interconnected._
- **Should `Ews.java` be split into smaller, more focused modules?**
  _Cohesion score 0.06156156156156156 - nodes in this community are weakly interconnected._