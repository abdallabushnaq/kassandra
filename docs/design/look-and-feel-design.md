# New look and feel

This document describes where we want to go with the UI of Kassandra and why. The progress is tracked in
[ticket #7](https://github.com/abdallabushnaq/kassandra/issues/7), with one ticket for each step.

## Why

The UI has grown page by page. Three problems stand out:

- **Too many colors compete.** Pink titles, blue links, red icons, green boxes and rainbow months all ask for attention.
- **The menu follows the database.** Products, Versions, Features and Sprints are separate pages, but one sprint is
  spread over Backlog, Active Sprints and Quality Board.
- **Everything looks equally important.** The Quality Board shows 18 numbers of the same size. Lists show long internal
  IDs in the best place.

## Decisions (2026-12-25)

We drew the sprint London in three looks and take the best part of each.

| Draft | What we take |
|---|---|
| A. Workspace | The base: calm and light, menu on the left, one page for each sprint |
| B. Timeline | The page "All sprints" with the timeline |
| C. Forecast first | One sentence at the top of a sprint that says what matters today |

- We stay with Vaadin. Most of the change is colors, fonts and page structure.
- Light and dark mode are equally important.
- Pink is mostly for the brand, the main button and "today".
- Search, filters and questions to the agent start from one field.
- The server calculates the facts for the daily sentence. The AI only writes it, and it also works without AI.

### A. Workspace

![Draft A: side menu, four important numbers, burndown chart and open tasks](look-and-feel/a-workspace.png)

### B. Timeline

![Draft B: timeline of all sprints, chart of one sprint and details of a task](look-and-feel/b-timeline.png)

### C. Forecast first

![Draft C: a sentence about the sprint, the chart, the reasons and the board](look-and-feel/c-forecast.png)

The drafts use the demo data of March 23, 2026. They are drawings, not finished pages.

## Where the pages of today go

| Today | New place |
|---|---|
| Quality Board | Sprint page, tab Overview |
| Active Sprints | Sprint page, tab Board |
| Backlog | Sprint page, tab Plan |
| Undo history | Sprint page, tab History |
| Sprints | All sprints |
| Products, Versions, Features | Products, one page with levels |
| Users, Groups, Work weeks | People |
| Availability, Off-days | Absences |
| Insights, Kassandra | Removed, the agent answers these questions |
| New | My work |

## Steps

Kassandra must work after every step. Each step also updates the tests, help texts and screenshots of the pages that it
changes.

| Step | Ticket | Needs |
|---|---|---|
| 1. Draw the missing screens | [#26](https://github.com/abdallabushnaq/kassandra/issues/26) |  |
| 2. Repair search | [#27](https://github.com/abdallabushnaq/kassandra/issues/27) |  |
| 3. Colors, fonts and spacing | [#28](https://github.com/abdallabushnaq/kassandra/issues/28) |  |
| 4. Side menu and page frame | [#29](https://github.com/abdallabushnaq/kassandra/issues/29) | Steps 1, 3 |
| 5. Charts | [#30](https://github.com/abdallabushnaq/kassandra/issues/30) | Steps 1, 3 |
| 6. One search and filter bar | [#31](https://github.com/abdallabushnaq/kassandra/issues/31) | Steps 1, 2, 3 |
| 7. Sprint page: Overview | [#32](https://github.com/abdallabushnaq/kassandra/issues/32) | Steps 4, 5, 6 |
| 8. Sprint page: Board | [#33](https://github.com/abdallabushnaq/kassandra/issues/33) | Step 7 |
| 9. Sprint page: Plan | [#34](https://github.com/abdallabushnaq/kassandra/issues/34) | Step 7 |
| 10. All sprints | [#35](https://github.com/abdallabushnaq/kassandra/issues/35) | Steps 4, 5, 6 |
| 11. Daily sentence | [#36](https://github.com/abdallabushnaq/kassandra/issues/36) | Step 7 |
| 12. Lists and products | [#37](https://github.com/abdallabushnaq/kassandra/issues/37) | Steps 4, 6 |
| 13. Dialogs | [#38](https://github.com/abdallabushnaq/kassandra/issues/38) | Steps 1, 3 |
| 14. My work | [#39](https://github.com/abdallabushnaq/kassandra/issues/39) | Steps 4, 6 |
| 15. Admin and personal pages | [#40](https://github.com/abdallabushnaq/kassandra/issues/40) | Step 4 |
| 16. Finish | [#41](https://github.com/abdallabushnaq/kassandra/issues/41) | Steps 8, 9, 10, 12, 13, 14, 15 |

Steps without an entry under "Needs" can start at any time.

Related tickets: [#15](https://github.com/abdallabushnaq/kassandra/issues/15) (delay from the guardrails) should be
done before the daily sentence.

## Open questions

- Active Sprints can show several sprints together. Where does this go?
- How does the search field decide between a search, a filter and a question?
- Which page do managers see after the login?
- Do we keep the pictures in the page header? The drafts do not have them.
- The undo history belongs to a product, not to a sprint. What does the tab History show? See
  [#22](https://github.com/abdallabushnaq/kassandra/issues/22).
- How well must Kassandra work on a phone?
