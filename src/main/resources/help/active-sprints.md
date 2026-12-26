<!--
Copyright (C) 2025-2026 Abdalla Bushnaq
Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
-->

**Active Sprints** brings sprint work together for day-to-day progress tracking.
Use Backlog for detailed planning and this board for finding and updating work.

Open a chapter for the task you need. **Expand all** opens every chapter;
**Collapse all** returns to the overview.

## Choose the work shown on the board

![Search board](images/help/light/ActiveSprints/search-field.png)

Search narrows board work as you type. This is plain-text board search,
not the AI-powered entity-list filter.

![User selector](images/help/light/ActiveSprints/user-selector.png)

Select users to focus on their assigned work.

![Sprint selector](images/help/light/ActiveSprints/sprint-selector.png)

Select the sprints you want to follow. Check the selected sprints rather than
assuming the board always shows just one feature.

![Grouping](images/help/light/ActiveSprints/grouping-mode-selector.png)

The grouping selector changes how cards are arranged, not their ownership or
assignments. The viewing selections are represented in the URL.

![Reset board filters](images/help/light/ActiveSprints/clear-filters-button.png)

Clear filters resets search, user and sprint selections and restores grouping
by Features. It does not remove tasks or clear their assignees.

## Work with cards

![Sprint board](images/help/light/ActiveSprints/active-sprints-board.png)

Inspect status columns and card information to find the next work to do.
Filtering and grouping may hide or rearrange cards without changing them.

![Task card title](images/help/light/ActiveSprints/task-card-title-.png)

Open a task through its card to inspect or edit the available task information.
Use the card's offered worklog controls to record time on the intended task,
not on a similarly named task in another sprint.

Changes made through task and worklog actions affect saved planning data.
Inspect error notifications before retrying. Use Backlog when you need to
restructure a story or change dependencies rather than just track progress.

## Compare progress with the schedule

![Gantt and burndown](images/help/light/ActiveSprints/active-sprints-gantt-burndown-container.png)

Use the combined chart to compare planned timing with recorded progress.
Missing assignments, estimates or worklogs can affect the displayed forecast.
Zoom in to reveal additional Gantt task and milestone details and dependency
lines; zooming out simplifies the task bars.

To move around in the chart:

- **Alt + mouse wheel** zooms in and out.
- **Shift + mouse wheel** makes the days wider or narrower and keeps the text size.
- Scroll sideways, or drag the chart with the left mouse button, to see other days.

How to read the chart:

- Every color is one person, with the same color in both halves. The upper edge
  of all colors is the remaining work of the team, in hours.
- The two **guardrails** show how the remaining work should go down. The lower one
  follows the minimum estimates, the upper one adds the delivery buffer.
- The dashed **forecast** continues the average pace until no work is left. It is
  green if the forecast is not later than the planned end, otherwise red.
- The line **days behind** starts on the day on which the lower guardrail had the
  same work left as the sprint has today. It only shows if the sprint is at least
  one working day behind.
- The strong part of a task is finished, the pale part is open. Tasks with a
  border are on the critical path. A small letter marks a day on which the person
  is absent.

When the weekends are shaded, drag the replay slider below them to show worklogs
through an earlier day. Gantt task progress, the remaining estimate and release
forecast are recalculated for that day. The earliest position is the day before
the first milestone. If no work has been logged yet, the chart shows the guide and
initial estimate scale without actual-work bars.
Use the arrow keys, Home or End when the slider is focused.

Hover over a dot on an author's burn-down boundary to see that day's total
remaining work and the author's share. Overlapping dots list all authors at
that boundary. Values reflect recorded work through the end of the day (or so
far today) and use working weeks, days, hours and minutes. Forecasts and future
days are not inspected.

Click a task, story or milestone to inspect its details and highlight its direct
visible predecessor relations. These remain visible when zoomed out; indirect
and hidden resource dependencies are excluded from the inspection. Details dock
on the right and move below the chart in narrow windows. Panning and zooming retain the
selection. Click the chart background, press **Escape**, or use **Close** to clear
it. You can also focus a task and press **Enter** or **Space**. Inspection does not
change planning data and works in a separate chart window too.

![Open chart separately](images/help/light/ActiveSprints/open-active-sprints-gantt-burndown-chart-button.png)

The chart button opens a separate browser window. Allow popups if the window
does not appear. Opening or grouping a chart does not update tasks.

## Recover changes

![Planning history](images/help/light/MainLayout/main-layout-action-history-button.png)

{{include:undo-redo}}

History follows the products of the displayed sprints. When viewing several
products together, check the operation's product or return to Products to
locate the intended history.

## Use the main menu and header

{{include:main-menu}}

{{include-admin:main-menu-admin}}

![Active Sprints help](images/help/light/ActiveSprints/active-sprints-help-button.png)

The header's question mark opens this help. If a card is missing, clear filters
and check the selected sprints and product access before creating replacement work.
