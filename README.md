# Lead Manager

A JavaFX desktop application for managing sales leads.

## Features

| Feature | Description |
|---------|-------------|
| **CRUD** | Create, Read, Update, Delete sales leads stored in a MapDB local file |
| **Lead Discovery** | Pluggable `LeadFinder` interface; public Hacker News discussion search (Algolia), HN Jobs, and GitHub Trending. LinkedIn, YC, and Product Hunt HTML adapters report blocked/unrecognized pages; Wellfound explicitly reports unsupported discovery |
| **Discovery Review** | Configurable AI-build/revenue/development keyword groups, dated source evidence, candidate preview, and explicit selection before import |
| **Search and Filters** | Offline, case-insensitive multi-word search across lead details and notes, with status filtering and sortable results |
| **Duplicate-safe Import** | Reuses existing email/identity matching, preserves existing notes/status, and commits each reviewed batch atomically |
| **Groovy Scripting** | Write, run, highlight, and track custom lead-finder scripts in the built-in code editor |
| **Code Editor** | RichTextFX `CodeArea` with line numbers and Groovy syntax highlighting |
| **Graph Editor** | Visual node-graph builder for lead-finder pipelines with graph serialization and tracking support |
| **Lead Finder Tracking** | Persist Java, Groovy, and graph-based lead finder definitions alongside sales leads |

## Tech Stack

| Library | Purpose |
|---------|---------|
| JavaFX 21 | UI framework |
| MapDB 3 | Local file persistence |
| jsoup | HTML web scraping |
| Gson | Public search API JSON parsing |
| Apache Groovy 4 (JSR-223) | Runtime scripting |
| RichTextFX | Code editor component |
| JGraphT | Graph model for the pipeline editor |
| SLF4J + Logback | Logging |
| JUnit 5 | Testing |

## Build & Run

```bash
# Build
mvn clean package

# Run via JavaFX Maven plugin
mvn javafx:run
```

Requires JDK 21+.

## Finding AI-built products with revenue and development pain

In **Scraper**, select **Hacker News Discussions**. The initial query is `"lovable" "paying customers"`; try `"vibe coding" "revenue"`, `"lovable" "mrr"`, or `"cursor" "mrr"` as well. Quote phrases to avoid broad API matches. Discussion search covers the configured lookback (365 days by default), fetching at most three pages of 100 hits per run, ranked by the source's relevance rather than date. It is not an exhaustive search.

The optional signal filter requires a match in **each** of three keyword groups. Commas separate alternatives within a group; phrases are literal and case-insensitive with word boundaries. Revenue defaults to MRR, ARR, or paying customers rather than generic mentions of revenue. Disable the filter for broad listing discovery or edit the groups for another audience. Job listings and trending repositories rarely provide all three signals.

Select a candidate to read its source text, author, date, and evidence URL. Review whether the author actually owns the product, has paying customers, and still needs help. Select one or more rows (or **Select all**) and click **Import selected**. Discovery itself never writes leads; imports retain `NEW` status and skip existing normalized emails or exact name/company/website/phone identities without overwriting records. This conservative rule does not merge similar companies or different posts by the same founder.

Source failures are errors, not successful zero-result runs. HTML pages without recognized listings are reported as unrecognized/possibly blocked; only a valid API search with no hits is a successful empty search. Cancellation prevents publishing results and stops discussion pagination before another request, but an in-flight HTTP request may continue until its timeout.

### Live scenario check (2026-12-06)

The original sources returned 30 HN job listings and 11 trending repositories, neither establishing the requested founder profile. LinkedIn returned HTTP 429, Product Hunt HTTP 403, YC returned unrecognized markup, and Wellfound was a stub.

Using the added discussion adapter through the same `LeadFinder` contract, four quoted queries over the last 365 days returned:

| Query | Fetched hits | Unique signal matches within the run |
|-------|--------------|-------------------------------------|
| `"lovable" "paying customers"` | 2 | 1 |
| `"vibe coding" "revenue"` | 42 | 1 |
| `"lovable" "mrr"` | 3 | 0 |
| `"cursor" "mrr"` | 1 | 0 |

**No verified, currently actionable founder lead was established.** One match was [a vendor's promotional client story](https://news.ycombinator.com/item?id=47119286), describing a Lovable-built SaaS with paying customers and testing problems, but presenting those problems as already addressed. The other was general commentary about ARR metrics. Keyword co-occurrence is a screening aid, not proof of ownership, positive revenue, buying intent, or unresolved pain. No public candidates were imported and no outreach was performed.

Regression tests run offline by default. Reproduce the live, non-persisting probe explicitly:

```bash
mvn test -Dtest=LiveLeadDiscoveryTest -Dleadmanager.liveDiscovery=true
```

Results depend on the public index and date window and will change.

## Project Structure

```
src/main/java/com/talaatharb/leadmanager/
├── LeadManagerApplication.java     # JavaFX entry point
├── entity/SalesLead.java           # Domain entity
├── repository/LeadRepository.java  # MapDB CRUD
├── repository/LeadFinderRepository.java # Persisted lead finder definitions
├── scraper/
│   ├── LeadFinder.java             # Interface for all scrapers
│   ├── HackerNewsLeadFinder.java   # jsoup scraper
│   └── GithubTrendingLeadFinder.java
├── scripting/
│   ├── GroovyScriptRunner.java     # JSR-223 Groovy engine
│   └── GroovyLeadFinder.java       # Script-backed LeadFinder
├── tracking/LeadFinderTracker.java # Tracks Java, Groovy, and graph lead finders
├── graph/
│   ├── LeadFinderGraph.java        # JGraphT-backed pipeline graph
│   ├── LeadFinderGraphSerializer.java # Compact text serialization for graph lead finders
│   └── LeadFinderNode.java         # Graph node (SCRAPE/FILTER/ENRICH/SCRIPT/OUTPUT)
└── ui/
    ├── GroovySyntaxHighlighter.java # Groovy editor highlighter
    ├── controller/MainController.java
    └── view/
        ├── CodeEditorView.java     # RichTextFX editor pane
        └── GraphEditorView.java    # Node-graph editor pane
```

## Product Roadmap Plan

The ideas below keep Lead Manager as a local-first desktop application backed by local MapDB files. Network access should stay optional and limited to lead-discovery runs; day-to-day lead management should continue to work offline.

### Feature Opportunities

Delivered first: offline text/status filtering, bounded discussion search with editable signal groups, evidence review before import, and conservative duplicate-safe batch imports. Saved views, similarity-based merge, and persisted run history remain pending; the work below is not all implemented.

| Priority | Idea | Why it fits this app |
|----------|------|----------------------|
| High | Advanced lead search, filters, and saved views | The current table is strong for CRUD, but the next step is helping users work larger lead lists by status, source, company, and recency. |
| High | Duplicate detection and merge workflow | Scrapers, scripts, and manual entry can all create overlapping leads, so the app needs a local-first way to flag, compare, and merge duplicates safely. |
| High | Lead activity timeline | Notes exist today, but a dated timeline for status changes, contact attempts, and follow-up events would make the lead lifecycle much easier to manage. |
| High | Follow-up reminders and due dates | This complements the existing status model and keeps the app useful offline by surfacing the next actions directly from local data. |
| Medium | Import/export for CSV and JSON backups | This improves portability, recovery, and reporting while preserving the local database model as the source of truth. |
| Medium | Scraper run history and result review | The scraper tab already logs runs in-session; persisting run summaries would help users compare sources and audit what was added. |
| Medium | Configurable qualification fields | Add fields like industry, lead score, region, deal size, and tags so the app can support more sales workflows without changing its desktop nature. |
| Medium | Reusable scraper and script templates | The app already supports built-in scrapers and Groovy scripts, so template management would make custom lead-finding easier for non-developers. |
| Medium | Graph pipeline execution and scheduling | The graph editor currently tracks graph definitions; turning saved graphs into runnable pipelines would make that feature operational. |
| Low | Dashboard summaries | Simple local metrics such as leads by source, pipeline stage, and overdue follow-ups would help users prioritize work without adding cloud dependencies. |

### Major Architecture Improvements

| Issue | Recommended direction |
|-------|------------------------|
| The main controller still owns CRUD, tracking setup, and JavaFX orchestration. | Discovery filtering and duplicate-safe import now live in `LeadDiscoveryService`/`LeadSearch`; continue extracting other application workflows only as needed. |
| Lead data and lead-finder definitions are stored in separate repositories with duplicated persistence patterns. | Create a shared persistence module around the local MapDB files so storage concerns, transactions, backup logic, and schema evolution are handled consistently. |
| Background discovery and import share `BackgroundTaskService`, but durable run history and richer progress are missing. | Keep JavaFX task lifecycle in the UI, source/persistence operations in services, and add persisted diagnostics before scheduling more automation. |
| The graph editor is a visual skeleton, but the graph model is not yet connected to executable pipeline behavior. | Define a pipeline runtime contract that can execute graph nodes locally while keeping graph editing, graph storage, and graph execution as separate responsibilities. |
| HTML source adapters remain sensitive to external markup and access restrictions. | Shared HTTP configuration now honors timeouts/cookies/proxies and surfaces failures; prefer public supported APIs over browser automation or access workarounds. Keep qualification and import outside adapters. |
| The current domain model is centered on a single lead record plus free-form notes. | Expand the local domain model to include activities, reminders, tags, and import/export metadata while keeping everything stored in the same offline data directory. |
| User settings are implicit in code defaults. | Add a local settings layer for scraper defaults, storage location preferences, backup preferences, and UI defaults so behavior is configurable without editing code. |
| Local persistence currently has little visible support for migration, recovery, or inspection. | Add versioned storage metadata, backup/restore flows, and integrity checks to make the local database safer as the application grows. |

Lead imports now use a single transaction with rollback and serialized repository access. Lead storage uses file-channel I/O instead of memory mapping to avoid a Windows WAL file-lock problem observed during rollback testing. Existing database files and entity serialization remain compatible. Normal window shutdown also closes background work and repositories.

### Suggested Delivery Phases

1. **Strengthen daily lead management**
   - Add search, filtering, saved views, reminders, and activity history.
   - Add duplicate detection and merge workflows before expanding scraper usage.
2. **Make the local data layer safer and easier to operate**
   - Add import/export, backup/restore, storage metadata, and repository-level querying.
   - Introduce local settings so scraper and UI defaults are no longer hard-coded.
3. **Turn automation features into complete workflows**
   - Add persisted scraper run history, reusable script templates, and scheduled execution.
   - Move scraper and script execution to a structured background task model.
4. **Finish the graph-based pipeline concept**
   - Add graph validation, execution, dry-run support, and debugging traces.
   - Keep graph design, execution, and persistence as separate modules so the feature can evolve safely.
