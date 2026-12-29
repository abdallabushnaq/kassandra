[![License](https://img.shields.io/github/license/kunterbunt2/project-hub)](https://github.com/kunterbunt2/project-hub/blob/main/LICENSE)
[![Tests](https://img.shields.io/github/actions/workflow/status/kunterbunt2/project-hub/maven-build.yml?label=tests)](https://github.com/kunterbunt2/project-hub/actions/workflows/maven-build.yml)
[![codecov](https://codecov.io/github/kunterbunt2/project-hub/branch/main/graph/badge.svg)](https://codecov.io/github/kunterbunt2/project-hub)

# kassandra

Tiny project management server.<br>
Project effort estimation and progress tracking and release date forecast open source server.

Presentations:

- [Kassandra presentation, December 2026](https://abdallabushnaq.github.io/kassandra/): interactive charts,
  min/max effort guardrails, the Kassandra Agent and the simulations that explain why a sprint is late.
- [Kassandra presentation, May 2026](https://abdallabushnaq.github.io/kassandra/presentation-2026-05.html): the
  background, including the API first design, the architecture and the tech stack.

## Try the demo

Run the self-contained Kassandra and Keycloak demo:

```bash
docker compose -f docker-compose.demo.yml up
```

Open [http://localhost:8080/ui/](http://localhost:8080/ui/) and sign in with **demo** / **demo**. The demo restores a
curated, disposable data snapshot on its first start and retains changes in its Docker volume. The public demo image is
pulled automatically; no GitHub Packages credentials are required.

The demo always shows the latest [release](https://github.com/abdallabushnaq/kassandra/releases). To make a release, set
the version in `pom.xml`, merge it to `main` and push a tag with the same number, for example `v0.1.0`. Then raise the
version in `pom.xml` for the next one.

## Architecture

Kassandra is **API first**: the Vaadin portal is a client of the same secured REST API that integrations and the AI
assistant use. This keeps the business capabilities available beyond the UI and makes every API operation independently
testable and reusable.

```mermaid
flowchart LR
    User([User]) --> Portal
    Portal -->|OIDC sign - in| IdP[Identity server<br/>Keycloak]
    IdP -->|access token| Portal

    subgraph Kassandra["Kassandra"]
        direction TB
        Portal[Vaadin UI portal]
        Backend[Backend<br/>Spring Boot REST API]
        Mcp[MCP server]
        Portal -->|secured REST API| Backend
        Backend --> Mcp
    end

    Backend -->|validates access token| IdP
    Backend <--> Database[(H2 database)]
    Backend -->|WebUI API| StableDiffusion[Stable Diffusion]
    Mcp -->|OpenAI - compatible API| LmStudio[LM Studio]
    Mcp -->|local CLI, optional| ClaudeCode[Claude Code]
    Backend -->|text - to - speech API| Chatterbox[Chatterbox]
    classDef user fill: #fef3c7, stroke: #d97706, color: #78350f
    classDef portal fill: #dbeafe, stroke: #2563eb, color: #1e3a8a
    classDef backend fill: #dcfce7, stroke: #16a34a, color: #14532d
    classDef mcp fill: #f3e8ff, stroke: #9333ea, color: #581c87
    classDef data fill: #fee2e2, stroke: #dc2626, color: #7f1d1d
    classDef external fill: #ffedd5, stroke: #ea580c, color: #7c2d12
    class User user
    class Portal portal
    class Backend backend
    class Mcp mcp
    class Database data
    class IdP external
    class StableDiffusion external
    class LmStudio external
    class Chatterbox external
    style Kassandra fill: #f8fafc, stroke: #475569, stroke-width: 3px, color: #0f172a

```

### AI assistant and MCP server

The MCP server is part of the Kassandra backend. It gives the language model a controlled set of project-management
tools, while those tools call Kassandra's own secured REST API rather than bypassing its authorization rules or
accessing the database directly. See the [MCP design](https://github.com/abdallabushnaq/kassandra/wiki/mcp-design) for
the detailed interaction flow.

# What makes Kassandra different?

1. Self-sufficient project planning and progress tracking in one tiny server.
2. Minimum and maximum effort estimation guardrail the project execution.
3. Release date forecast based on the open work, the pace of each person, holidays and absences.
   See [how the release forecast works](#how-the-release-forecast-works).

## How the release forecast works

Kassandra does not draw a straight line through the progress so far. It plays the open work of a sprint day by day,
until nothing is left. That day is the forecast.

![Burndown chart of a sprint with its forecast](src/main/resources/META-INF/resources/ui/images/help/light/SprintOverview/sprint-overview-gantt-burndown-container.png)

1. **Open work:** every task that is not done counts with its remaining estimate.
2. **Pace:** Kassandra learns from the logged work which part of the available time each person really works for this
   sprint. Three or more working days in a row without logged work do not count, because the person was probably away or
   had to wait. Without any logged work, Kassandra assumes the full available time.
3. **Play a day:** each person works on their own open tasks, in the order of the plan. A task has to wait until the
   tasks before it are finished. The work week, availability, public holidays, vacations and sick leave decide how much
   time a person has on that day.
4. **Repeat** with the next day until all tasks are finished.

The dashed line in the chart shows the open work of the whole team on each of these days. It is flat when nobody can
work, and it bends when a person has finished their tasks or comes back.

**Example:** Anna has 40 hours left and works 4 hours a day for the sprint. Ben has 8 hours left and works 8 hours a day.
Together they do 12 hours a day, so a straight line says that the 48 hours are done in 4 days. But Ben is finished after
the first day and Anna needs 10 days, so the forecast is 10 working days.

What the forecast does not do:

- It never gives a task to somebody else. That is a decision of the team.
- It does not correct estimates. If the remaining estimates are too low, the forecast is too early.
- It does not guess. If an open task has no person, or the end is more than about 300 working days away, there is no
  forecast, and Kassandra shows the reason.

The slider of the chart plays the sprint back. For each day it shows the forecast with what was known on that day, so a
sick leave does not change the forecast before it starts. The code is in
[ReleaseForecaster](src/main/java/de/bushnaq/abdalla/kassandra/report/forecast/ReleaseForecaster.java).

## Notice

- for the agent tests to run, you need to load ministral-3-8B with 20480 token context and a sed of 42.

## Server settings

Administrators manage runtime server settings from **Manage Settings** in the user menu. Kassandra stores those values
in
its database, validates each value against its documented type and limits, and applies supported AI and Stable Diffusion
settings immediately. Settings that require a Spring-managed client restart are labelled accordingly.

Database connection, server, and security bootstrap settings remain deployment-managed. Set
`KASSANDRA_SECURITY_ENCRYPTION_KEY` when storing a credential through the UI; it is the external AES-256 master key used
to encrypt persisted secrets, which are never returned to the browser after saving.

## features

tbd

[Requirements](https://github.com/kunterbunt2/project-hub/wiki/Requirements)

[Limitations](https://github.com/kunterbunt2/project-hub/wiki/Limitations)

[Design](https://github.com/kunterbunt2/project-hub/wiki/Design)

[entity-relationship-diagram](https://github.com/kunterbunt2/project-hub/wiki/entity-relationship-diagram)

# Roadmap

## Phase 1 (minimum viable specs)

1. ✅ Authentication via oidc
2. ✅ Product crud
3. ✅ Version crud
4. ✅ Feature crud
5. ✅ Sprint crud
6. ✅ User crud
7. ✅ User groups crud
8. ✅ Task crud
9. ✅ worklog crud
10. ✅ User availability time-frames
11. ✅ User location time-frames
12. ✅ User work week time-frames
13. ❌ Project work week time-frames (for tasks without a resource assigned)
14. ✅ National Holidays
15. ✅ vacations
16. ✅ sick leaves
17. ✅ Authorization, access control using user groups on project level.
18. ✅ Gantt chart
19. ✅ Automatic Gantt buffer calculation
20. ✅ Burn down chart
21. ✅ Close project Release Date.
22. ✅ Dialog should set curser to edit box
23. ✅ Dialog confirmation button should react to return
24. ✅ add dark avatar
25. ❌ show product, versions, features, in backlog
26. ❌ show product, versions, features, in quality-board
27. ✅ show Versions, Features, Sprints pages in menu
28. ✅ add about box.
29. ✅ optimize AbstractEntityGenrator avatar generation code.
30. ✅ data scenario simulation generator
    1. ✅ Simulator Write the use case as a Story in the project or product
    2. ✅ include closed and delayed sprints.

## Phase 2 (installable version)

1. ✅ alpha release (0.1.0) of minimum viable product.
2. ✅ docker container image.
3. ✅ first initialization.
4. ❌ server settings

## Phase 3 (optimizations)

1. ❌ test should not create default user with avatar to speed up test execution.
2. ❌ unit tests should turn off stable diffusion service to speed up tests execution.
3. ❌ run ui tests in browser full screen mode.
4. ❌ gantt chart generation with resource conflict visualization.
5. ❌ gantt chart resource leveling including other projects.
6. ❌ keep number of clicks to minimum for daily work of developer.
7. ❌ Audit logs
8. ❌ lock project.
9. ❌ give project managers ways to control schedule.
10. ❌ give project managers ways to control resource leveling.
11. ❌ Admin hub
12. ❌ Performance
13. ❌ Live updates to your inputs
14. ❌ Live response to your Input.
15. ✅ product page.
16. ❌ GDPR
17. ❌ undo
18. ❌ history
19. ❌ add aura theme
20. ❌ next level of ai agent capability
    1. ❌ list problematic sprints.
    2. ❌ determine reason for the problem (e.g. estimation, resource availability, etc.).
    3. ❌ suggest developers with capacity to help out.
    4. ❌ assign tasks to these developers.

# Kassandra Introduction Videos

- [Kassandra 0.0.1](https://www.youtube.com/playlist?list=PL1FdjPuGzg7LDRGZeP6uQAPet1_fZePGs): all videos, with the pages of version 0.0.1
- [Kassandra 0.1.0](https://www.youtube.com/playlist?list=PLBhbSBW2T9NI): the videos with the new pages. They are uploaded step by step

1. ✅ 01 Welcome to Kassandra Introduction Video
2. ✅ 02 Managing Users in Kassandra Introduction Video
3. ✅ 03 Managing User Groups in Kassandra Introduction Video
4. ✅ 04 User Profiles in Kassandra Introduction Video
5. ✅ 05 User Off Days Introduction Video
6. ✅ 06 User Locations Introduction Video
7. ✅ 07 User Availability Introduction Video
8. ✅ 08 Work Weeks in Kassandra Introduction Video
9. ✅ 09 Kassandra Products, Versions, Features and Sprints Introduction Video
10. ✅ 10 Stories and Tasks Introduction Video
11. ✅ 11 Rearranging Stories and Tasks Introduction Video
12. ✅ 12 Story and Task Relations Introduction Video
13. ✅ 13 Logging Work Introduction Video
14. ✅ 14 Kassandra Agent Introduction Video

# Screenshots

The [wiki](https://github.com/abdallabushnaq/kassandra/wiki) shows all pages and dialogs in light and dark.

![My work: what to do first, and why](https://raw.githubusercontent.com/wiki/abdallabushnaq/kassandra/light-screenshots/my-work.png)

![Overview of a sprint](https://raw.githubusercontent.com/wiki/abdallabushnaq/kassandra/light-screenshots/sprint-overview-delayed.png)

![Plan of a sprint](https://raw.githubusercontent.com/wiki/abdallabushnaq/kassandra/light-screenshots/sprint-plan.png)

![Board](https://raw.githubusercontent.com/wiki/abdallabushnaq/kassandra/light-screenshots/sprint-board.png)

![All sprints](https://raw.githubusercontent.com/wiki/abdallabushnaq/kassandra/light-screenshots/all-sprints-timeline.png)

![Products, versions, features and sprints](https://raw.githubusercontent.com/wiki/abdallabushnaq/kassandra/light-screenshots/products.png)

![Absences of the team](https://raw.githubusercontent.com/wiki/abdallabushnaq/kassandra/light-screenshots/absences.png)

![Personal page](https://raw.githubusercontent.com/wiki/abdallabushnaq/kassandra/light-screenshots/personal-page.png)

![Task](https://raw.githubusercontent.com/wiki/abdallabushnaq/kassandra/light-screenshots/task-dialog.png)

![Log work](https://raw.githubusercontent.com/wiki/abdallabushnaq/kassandra/light-screenshots/worklog-create-dialog.png)

# Design Philosophy

- As simple as possible, as complex as necessary.
- Backup the development with unit tests.
- Create data generators that can be used in unit tests.
- Written in Java + spring boot + Vaadin.
- Minimalistic project status tracking within one single server.
- Simple local database, but keep option to switch to other databases.

# What does this Project do a bit different?

1. API first. Everything is based on an api. Even the Ui is just a client of the API.
2. `EntityRelationshipDiagramTest` generates an
   [Entity Relationship Diagram](https://github.com/kunterbunt2/project-hub/wiki/entity-relationship-diagram).
   It writes to the sibling wiki directory by default; set `-Der.diagram.output=<path>` to choose another output.
   The CI-generated SVG is available in the `test-artifacts` workflow artifact.
3. GenerateScreenshots is an integration test that takes screenshots of every screen and dialog both in light and dark
   mode. All screenshots are stored in github.wiki.
   Example: [active sprints](https://github.com/kunterbunt2/project-hub/wiki/sprint-board).
4. The UI is tested using selenium,
5. All [introduction videos](https://www.youtube.com/playlist?list=PLBhbSBW2T9NI) are generated
   using selenium, chatterbox and ffmpeg. Audio output is captured and fed to the frame grabber.
6. Holidays are automatically generated based on the location of the user and the national holidays of that location.
   Example: [personal page](https://github.com/abdallabushnaq/kassandra/wiki/personal-page).
7. By simplifying some aspects of project management
   (see [Limitations](https://github.com/kunterbunt2/project-hub/wiki/Limitations)), we can automate many aspects.

# License

[Apache License, version 2.0](https://github.com/kunterbunt2/project-hub/blob/main/LICENSE)

# Future Ideas

- introduce AI summary for all projects.
- Projects can be locked for change, which will lock start/end dates and all milestones
- project priority can be changed by moving them within the list
- sprint priority can be changed by moving them within the list
