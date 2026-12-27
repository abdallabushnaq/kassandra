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

Decided after the second round of drawings:

- A board for several sprints is a tab on the page All sprints.
- The search field always offers three things: go to something, filter this page, ask the agent. A key such as KAS-28 opens
  the task. A question mark at the end asks the agent.
- The undo history is a simple panel, not a tab. We do not put more design work into it, because
  [#22](https://github.com/abdallabushnaq/kassandra/issues/22) will change undo and redo.
- Page headers have no pictures. Lists keep the small product pictures.
- After the login, people with open tasks see My work and everybody else sees All sprints.
- Reading and logging work must be comfortable on a phone. Planning is made for a computer.

### A. Workspace

![Draft A: side menu, four important numbers, burndown chart and open tasks](look-and-feel/a-workspace.png)

### B. Timeline

![Draft B: timeline of all sprints, chart of one sprint and details of a task](look-and-feel/b-timeline.png)

### C. Forecast first

![Draft C: a sentence about the sprint, the chart, the reasons and the board](look-and-feel/c-forecast.png)

The drafts use the demo data of March 23, 2026. They are drawings, not finished pages.

## Screens

These drawings show the result of step 1. All of them exist in light and dark, here are two examples in dark. The numbers
of London are demo data. The other sprints, the maximum estimates, the access rights and the changes are partly examples.

### Plan a sprint

![Sprint in planning with hours per person and the backlog next to it](look-and-feel/screen-plan-sprint.png)

### Log work

![My work: the most urgent task first, worked hours of the last days](look-and-feel/screen-my-work.png)

![Dialog to log work](look-and-feel/screen-log-work.png)

![My work and Log work on a phone](look-and-feel/screen-phone.png)

### Monitor a sprint

![Overview with the daily sentence, four numbers and the burndown chart](look-and-feel/screen-overview.png)

![The same page in dark](look-and-feel/screen-overview-dark.png)

![Board grouped by story](look-and-feel/screen-board.png)

![The board in dark](look-and-feel/screen-board-dark.png)

![Plan with Gantt chart and tasks](look-and-feel/screen-plan.png)

### Close a sprint

![Dialog that asks where the open tasks go](look-and-feel/screen-close-sprint.png)

![Result of a closed sprint with estimates and worked hours](look-and-feel/screen-closed-sprint.png)

### All sprints and products

![Timeline of all sprints](look-and-feel/screen-all-sprints.png)

![Board for several sprints](look-and-feel/screen-all-sprints-board.png)

![Products with versions, features and sprints](look-and-feel/screen-products.png)

### People

![People with role, place and work week](look-and-feel/screen-people-users.png)

![Groups with their members and products](look-and-feel/screen-people-groups.png)

![Work weeks with days and hours](look-and-feel/screen-people-weeks.png)

### Personal page and absences

![Personal page with absences, availability, work week, location and the calendar of the year](look-and-feel/screen-personal.png)

![The personal page in dark](look-and-feel/screen-personal-dark.png)

![Dialog to edit the profile](look-and-feel/screen-profile.png)

![Absences of the team](look-and-feel/screen-absences.png)

### Dialog, search and panels

![Task dialog](look-and-feel/screen-task-dialog.png)

![Search field with the groups go to, filter and ask](look-and-feel/screen-search.png)

![Agent next to the overview](look-and-feel/screen-agent.png)

![Changes and undo next to the plan](look-and-feel/screen-changes.png)

![Help next to the products](look-and-feel/screen-help.png)

## Where the pages of today go

| Today | New place |
|---|---|
| Quality Board | Sprint page, tab Overview |
| Active Sprints | Sprint page, tab Board |
| Backlog | Sprint page, tab Plan |
| Undo history | A panel that opens on every page |
| Sprints | All sprints |
| Products, Versions, Features | Products, one page with levels |
| Users, Groups, Work weeks | People |
| Profile, Off-days, Availability, Location, own work week | Personal page, opened from the name at the bottom left |
| Insights, Kassandra | Removed, the agent answers these questions |
| New | My work, Absences of the team |

## Colors, fonts and spacing

All values are in `src/main/resources/META-INF/resources/css/theme.css`, for light and for dark mode.

- Colors are named by purpose, for example `--k-text`, `--k-side`, `--k-brand` and `--k-warning`. The variables of Vaadin
  Lumo get their values from them, so Vaadin components follow without extra rules.
- New code uses these variables or the Lumo variables. It does not contain fixed colors, because they do not work in both
  modes.
- Text has a contrast of at least 4.5 to 1.
- The font is Geist. Kassandra delivers it itself, so no page loads anything from another server.

## Charts

- The colors of the charts are in `LightTheme` and `DarkTheme`. They have the same values as `theme.css`.
- One quiet row shows the dates. It has weeks, months or years, depending on the zoom, and a row of days when there is room.
  "Today", the planned end and the forecast are named directly in the chart.
- The burndown has one area for each person and shows hours. The guardrails and the forecast have a border in the color of the
  page, so that they stand out from every color.
- The Gantt chart uses the same dates and the same colors of people. The finished part of a task has the full color, the open
  part is pale. Only tasks on the critical path have a border.
- In the sprint overview only sprints that need attention have a color. The rule is the same as in the side menu.
- `Theme` has 12 colors for people. The first six are easy to tell apart, also for color-blind people, in light and dark mode.
  New people get the next color, and everybody can change their color in the profile.
- Help for mouse and keyboard is in the help panel, not in the chart.
- A line with "N days behind" goes from the day on which the lower guardrail had the same work left to today. It only shows
  if the sprint is at least one day behind, and only while the slider is at its end.

## Side menu and page frame

- After signing in, people with open tasks in a running sprint see "My work", everybody else sees "All sprints". The page
  "About" is in the user menu.
- The menu has the entries My work, All sprints, Products, People (only for administrators) and Absences.
- Below are the sprints that are not closed. "Needs attention" means that the planned end has passed, or that the delay is
  more than 20% of the planned working days. This is the limit of the red delay on the old Quality Board, and administrators
  can change it in the server settings. It is used for the days behind the plan, the same number as on the page of the
  sprint, and for the forecast (decided on 2026-12-27).
- The pages of today stay until steps 7 to 15 replace them. They are tabs inside their menu entry, and the tabs keep the sprint.
- History, help and the agent are in the top bar of every page. Only one of history and agent is open.
- Short messages appear at the lower right, because the user menu is at the lower left.
- Page headers have no background pictures.
- The page header arranges itself by the width of the page, not by the width of the window.

Decided when the search and filter bar was built:

- The page itself has no search field. It shows the filters as labels, the button "+ Filter" and the number of visible
  entries. The text can be entered there or in the search window (Ctrl K).
- All words must be found, in any order. A key such as KAS-2 only finds this key, not KAS-20.
- A task has one key in the whole system, such as KAS-128: the prefix of its product and a number that counts in this
  product. The key stays the same when the task is moved to another sprint. The number alone lists the tasks of all
  products, first those of the current one.
- The AI only filters when the user chooses it. A link can contain such a sentence; then the page is shown first and
  filtered when the AI has answered.
- All sprints and its board use the new bar. The other pages follow with their own steps.

## Sprint page

- A page that shows one sprint has the tabs Overview, Board and Plan. All sprints keeps its own tabs.
- A sprint in planning opens with its Plan, all others with their Overview. The address of the old Quality Board still works.
- The Overview starts with four numbers: delay, work left, done and planned end. Then come the chart and the open tasks.
  All other numbers of the Quality Board and the exports are in a part that is closed at first.
- The delay is rounded like the line in the chart, so both always say the same.
- The Overview has no list to choose another sprint. The menu, All sprints and the search do this.

## Board

- The tab Board and the board for several sprints are the same page. It has no chart, because the Overview shows it.
- One row of titles counts the tasks of each column. One sprint is grouped by story at first, several sprints by sprint.
- A click on the card or on its clock logs work, a click on the name opens the task. The clock is only on the own open tasks.
- Logging work on a task in "To do" starts it. The dialog has the choice "The task is done" and points to it when nothing
  is left. The entry and the new status are one step for undo.
- A sprint in planning has a board, too. The board of a closed sprint only shows the result.

## Plan

- The tab Plan has replaced the Backlog page. Its address still works. The list to choose another sprint is gone,
  like on the Overview.
- The tasks without a sprint are next to the plan while the sprint is in planning, and closed below it later. They can
  move into a sprint of any product and then get a key of this product. Undo brings the old key back.
- Hours per person and the things to check are only shown in planning. They never block the start. The hours only count
  sprints that the user may see.
- The column After can be changed with a click, without Ctrl and without the edit mode.
- "Start sprint" has the strong color while the sprint is in planning, "Add" after that.
- Everybody who may change a sprint may start it, as before.

## All sprints

- The start page is the timeline. The list and the board for several sprints are its other tabs. The old address of the
  Sprints page opens the list.
- The three views use the same rule for "Needs attention" as the side menu. The table below the timeline tells the reason.
- Timeline and list have the same filters: product, version, feature, status and text. They change the timeline, too.
- The timeline only gets the sprints that the user may see. Before, it showed the names of all sprints.
- A click on the timeline opens the sprint. The internal backlog sprint is not shown, so all counts agree with the menu.
- The Plan is only a tab of one sprint. It is no longer a tab of All sprints.
- The board shows all running sprints at first, grouped by sprint. In the list, edit and delete are in the menu of a row.

## Daily sentence

- Kassandra calculates the most important fact of a sprint: first that the planned end has passed, then that it is behind
  its plan, else what is left until the end. This works without AI.
- The sentence never names a person. Only the reasons do, so they can be hidden when #24 limits who sees what.
- The reasons open with a click. They are facts about the plan and never blame anybody.
- The AI is off by default, because opening a page must not start a local model or use a subscription. When it is on, it
  only gets the calculated sentence. Its own sentence is shown if all numbers and dates are the same and no person is named.
- The AI is asked in the background, and only when the facts have changed. Until then the calculated sentence is shown.

## Lists

- All lists have one style: filters above the table, no internal identifiers, readable dates, and a menu with the actions
  at the end of each row.
- Products, versions, features and sprints are one table with levels. A click opens a level, or the sprint. The addresses of
  the former pages for versions and features open the right row of this table.
- A version, feature or sprint is added in the menu of the row it belongs to. A new sprint opens in its Plan.
- A filter keeps the way to each match and everything below it. The products page has no AI filter, because its table mixes
  four kinds of entries.
- "Access" shows what was chosen for the product. A group counts as one, because its members can change.
- People has the tabs Users, Groups and Work weeks. A click on a row opens its dialog.
- A section with one page has no tabs.

## Dialogs

- All dialogs have one layout (`FormDialog`): title, help and close at the top, the fields below each other, "Cancel" and
  the main button at the bottom right.
- Nothing is red when a dialog opens. The main button can always be clicked. If something is missing or wrong, the message
  is next to the field, and the first wrong field gets the cursor.
- Enter does the same as the main button, except in notes and comments, where it starts a new line. Escape closes.
- The task dialog has the fields on the left and the calculated values with the work log on the right. "Save" saves the
  fields and closes. Logged work is saved at once.
- A story shows the sum of its tasks and has no person, times or start of its own.
- "Full day" and "Half day" come from the work week and the availability of the person.
- What is left on a task comes from its last entry. Changing an older entry does not change it.
- Everybody can change the products they have access to. Only administrators see the groups with access. For everybody
  else, saving does not change these groups.

## My work

- The page shows the open tasks of all running sprints. Tasks that can be done now come first, and of these the one for which
  most other tasks wait. Then late tasks, the critical path, started tasks and the planned end decide.
- The reason below a task uses the same rules, so it always explains the order. It never names a person.
- "Log work" already contains the rest of the working day, but not more than what is left on the task. So a usual day needs
  two clicks: "Log work" and "Save".
- A past working day without work is marked. Weekends, holidays and absences are only shown if somebody worked on them.
- An absence is saved without the weekends in it. The page shows it as one entry again.
- On a phone, a bar at the bottom opens My work, Sprints, the search and the agent. The agent covers the whole page there.
- On a phone, every dialog covers the whole page and has a large main button.
- A sprint is running when it is started and its planned start has passed. The menu uses the same rule.
- Not part of this step: a lead enters an absence for somebody else. Who may do this depends on
  [#24](https://github.com/abdallabushnaq/kassandra/issues/24). Administrators can already do it.

## Personal page and absences

- One page has everything about a person. The addresses of the five former pages open it, too.
- Availability, work week and location have a history. "Change" adds an entry with its first day, so earlier sprints stay
  correct. An entry that must stay, for example the only location, has a disabled "Delete" that tells the reason.
- An absence is one row, although it is stored without the weekends and holidays in it. Editing and deleting work on the
  whole absence.
- "Absences" in the menu shows six weeks of the team. The sentence at the top names unplanned absences first, because the
  plan did not know them and the team has to catch up.
- Only the person and administrators see the reason of an absence. All others see "Away" or "Away, unplanned". The server
  removes the reason, so it is in no answer, chart or plan.
- Today only sick leave counts as unplanned, so colleagues can guess the reason. Better rules, and who else may see the
  reason, are part of [#24](https://github.com/abdallabushnaq/kassandra/issues/24).

## Admin pages

- Login, first setup and recovery share one card with the logo.
- The filters of the audit log work at once. Below the list are at most ten page numbers. With more pages, a field jumps
  to any of them.
- For a changed password or key, the audit log says "Secret changed". The values are never stored in the history.
- A login provider is added in a dialog. Deleting one asks first.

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
| 16. Close a sprint | [#44](https://github.com/abdallabushnaq/kassandra/issues/44) | Step 7 |
| 17. Finish | [#41](https://github.com/abdallabushnaq/kassandra/issues/41) | Steps 8, 9, 10, 12, 13, 14, 15, 16 |

Steps without an entry under "Needs" can start at any time.

Related tickets: [#15](https://github.com/abdallabushnaq/kassandra/issues/15) (delay from the guardrails) should be
done before the daily sentence.

## Walkthrough: one sprint from start to end

We test the design with one use case: plan a sprint, log work, monitor the progress, close the sprint. The first
walkthrough on 2026-12-25 found gaps in every step except monitoring. We then looked at other products, drew the missing
screens and played the case again.

At the end we also follow the introduction videos with the new pages: create users and groups, fill the calendars, create a
product with version, feature and sprint, plan it, log work and monitor it. Everything that the videos show must still be
possible.

### What other products do

| Topic | Other products | Kassandra |
|---|---|---|
| Plan | Jira and OpenProject show the backlog together with the sprints. Azure DevOps shows a bar with the capacity of each person | Both on the tab Plan. Holidays and absences are already known. Open work in other sprints is shown, too |
| Start | OpenProject blocks the start if the sprint has no dates or another sprint is active | "Start sprint" lists what is missing, but does not block |
| Log work | Jira subtracts the time from the remaining estimate. In OpenProject, logged time and remaining work are separate | Subtract, and let the user correct it |
| My work | Tempo offers to log time with one click. OpenProject shows logged and working hours per day | Most urgent task first, worked hours of the last days |
| Close | Jira and OpenProject ask where open tasks go. Linear always moves them to the next cycle | Ask, and suggest the next sprint |
| Result | OpenProject reports planned, added, completed and unfinished work, and does not change the report later | The same, plus a comparison of estimates and worked hours |
| AI | OpenProject has an MCP server and a text assistant. Status reports written by AI were announced, but we found no release | The agent explains the plan and can change it. The daily sentence uses calculated facts |

Sources: [Jira](https://confluence.atlassian.com/jirasoftware/completing-a-sprint-1688898629.html),
[Azure DevOps](https://learn.microsoft.com/en-us/azure/devops/boards/sprints/),
[Linear](https://linear.app/docs/use-cycles),
[Tempo](https://help.tempo.io/timesheets/latest/overview-of-my-work), OpenProject:
[sprints](https://www.openproject.org/docs/user-guide/backlogs-scrum/),
[reports](https://www.openproject.org/docs/user-guide/backlogs-scrum/sprint-reports/),
[my time](https://www.openproject.org/docs/user-guide/time-and-costs/my-time/),
[AI](https://www.openproject.org/ai/).

### The case, played with a team

A lead plans the sprint, three developers work on it, and not everything goes well.

| What happens | Works with the drawings? |
|---|---|
| The lead fills the sprint from the backlog | Yes. The bars show who has time, and who still has work in another sprint |
| The lead starts the sprint, but one task has no person | Yes. The page says so and marks the task |
| A developer logs work in the evening, on a phone | Yes. Two taps for a full day |
| A developer forgets to log a day | Yes. My work marks the day |
| A task needs more time than planned | Yes. The developer changes "Left after that", and the sprint shows the delay |
| Somebody is sick | Partly. "I am away" exists, but the lead must be able to enter it for others, too |
| An urgent task arrives | Yes. It is added to the running sprint and counted as "added after the start" |
| The lead returns after a week and asks what has changed | No. There is no such view yet |
| The end date passes and nobody closes the sprint | Yes. It stays under "Needs attention" |
| The sprint is closed with a task that is half done | Yes. The worked hours stay in the closed sprint, the rest continues in the next one |

### Rules that follow from it

1. The side menu has a group "In planning". A sprint opens on the tab Plan until it starts.
2. Logging work on a task in "To do" moves it to "In progress". Logging with nothing left offers to finish the task. This
   works since step 8.
3. "Close sprint" shows all open tasks, also those hidden by a filter, and asks where they go.
4. A closed sprint can be opened again. Its result is written once, when it is closed.
5. A closed sprint is a record. A half-finished task stays in it with its plan and its logged work, so its burndown chart
   does not change. The next sprint gets a new task with the same key that only has the work that is left, so its chart
   starts with the work that it really has. In the backlog, the task gets a new key.
6. When a closed sprint is opened again, the moved tasks stay where they are. Undo takes back the whole step.
7. Everybody who may work on a sprint may start and close it. [#24](https://github.com/abdallabushnaq/kassandra/issues/24)
   can change this later.
8. No role "manager" is needed: people with open tasks start on My work, everybody else on All sprints.

## Open questions

- How do we show what has changed since the last visit? The daily sentence could answer it.
- Does a sprint need a goal, one sentence written by the lead? Jira and OpenProject have it. The daily sentence could then
  say whether the goal is at risk.
