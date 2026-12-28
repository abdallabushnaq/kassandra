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

The **Plan** shows the schedule and the tasks of a sprint. Use it to collect the work,
to estimate it, to give it to people and to start the sprint. It is a tab of each sprint.

Open a chapter for the task you need. **Expand all** opens every chapter;
**Collapse all** returns to the overview.

## Prepare and start a sprint

![Things to check before the start](images/help/light/SprintPlan/plan-check.png)

While a sprint is in planning, the page tells which tasks have no person or no
estimate. **Show only these tasks** hides all others. You can start the sprint anyway.

![Hours per person](images/help/light/SprintPlan/plan-hours.png)

**Hours per person** compares the planned hours with the hours that this person can work
until the end of the sprint. Holidays and absences are subtracted. Open work in
other sprints is shown, too, but only for sprints that you may see.

![Start the sprint](images/help/light/SprintPlan/start-sprint-button.png)

**Start sprint** changes the sprint from planning to running. Now people can see it on
the board of the running sprints.

Kassandra calculates the **dates** when you change the plan, and all pages show the same
dates. The start also calculates them once more. After that, the planned end only changes when somebody
changes the plan. Logged work moves the forecast, but not the planned end.

While a sprint is in planning, time can pass, or somebody can get new days off. Then the page
tells that the dates are not up to date. **Update dates** calculates them again.

To **close** a running sprint, use the button with the three dots, or the button in its
Overview. Kassandra asks where the open tasks go. The tasks of a closed sprint cannot be
changed, but you can open the sprint again.

## Find tasks

![Filters of the plan](images/help/light/SprintPlan/filter-bar.png)

{{include:filter-bar}}

- The **text** finds a task by its key, name, description, story and person.
- **People** shows only the work of these people.
- **To check** shows only tasks without a person or an estimate.

A story stays visible when one of its tasks matches. The filters also work for the
tasks without a sprint.

![More actions](images/help/light/SprintPlan/more-button.png)

The button with the three dots opens or closes **all stories**, closes the sprint, and opens
the chart in its own window. A click on the arrow of a story opens or closes only this story.

## Add and arrange work

A plan without tasks explains how to begin. Add a **story** first, then its tasks. The chart
and the dates appear with the first one.

![Add a task, a story or a milestone](images/help/light/SprintPlan/add-button.png)

**Add** offers three kinds of work. The new one is added at the end and is saved at once.

- A **task** has an estimate and a person. It belongs to the story above it.
- A **story** is a container for tasks. Its estimate is the sum of its tasks.
- A **milestone** is a date, for example the start of the sprint.

![Tasks of the sprint](images/help/light/SprintPlan/sprint-plan-task-grid.png)

**Drag a task** to another place or into another story. The tasks of a story move with it.

Click the name of a task or story to select it. **Copy** it with **Ctrl C** and add the
copy with **Ctrl V**. The arrow of a story opens and closes it.

![Menu of a task](images/help/light/SprintPlan/task-grid-menu-.png)

The button with the three dots in a row moves the task to the backlog, or deletes it.
A deleted story also deletes its tasks. **Undo** brings them back.

## Use the backlog

![Tasks without a sprint](images/help/light/SprintPlan/plan-backlog.png)

The **backlog** contains the tasks without a sprint. It is next to the plan while the
sprint is in planning. Later it is closed below the plan; click its name to open it.

Drag a task into the plan, or press **plus** to add it at the end. Drag it back to
take it out of the plan.

A task that moves between the backlog and a sprint can get a **new key**, because each
product counts its own tasks. **Undo** brings the old key back.

## Change tasks and what comes before them

![Edit all tasks](images/help/light/SprintPlan/edit-tasks-button.png)

**Edit all** lets you change names, estimates, people and dates directly in the table.
Write an estimate with weeks, days, hours and minutes, for example **8h** or **1d 4h**. A day
has 7.5 hours, and a week has 5 days.

![Save the changes](images/help/light/SprintPlan/save-tasks-button.png)

![Cancel the changes](images/help/light/SprintPlan/cancel-tasks-button.png)

**Save** keeps all changes in one step. **Cancel** forgets them.

The column **After** shows what must be finished before a task can start. Click it to
choose these tasks. You can also hold **Ctrl** and drag a task onto the task that comes
first. The same again removes the connection.

The column **Start** shows when a task starts. Kassandra calculates it. Only a milestone
can have a fixed date.

## Read the chart

![Chart of the plan](images/help/light/SprintPlan/sprint-plan-gantt-chart-container.png)

The chart shows when each task is planned. Kassandra uses the estimates, the order, the
working hours and the absences of the people. If a date is not what you expect, check these.

To move around in the chart:

- **Alt + mouse wheel** zooms in and out.
- **Shift + mouse wheel** makes the days wider or narrower and keeps the text size.
- Scroll sideways, or drag the chart with the left mouse button, to see other days.

Click a task, story or milestone to inspect its details and highlight its direct
visible predecessor relations. Those relations stay visible at every zoom level;
indirect and hidden resource dependencies are excluded from the inspection.
Details appear on the right, or below the chart in narrow windows. Selection
survives panning and zooming. Click the chart background, press **Escape**, or use
**Close** to clear it. Keyboard users can focus a task and press **Enter** or
**Space**. Inspection is read-only and also works in a separate chart window.

## Recover changes

![Planning history](images/help/light/MainLayout/main-layout-action-history-button.png)

{{include:undo-redo}}

Use the selected work's product context, or return to Products for broader
history. History replays recorded planning changes, not unsaved field input.

## Use the main menu and header

{{include:main-menu}}

{{include-admin:main-menu-admin}}

![Help for the plan](images/help/light/SprintPlan/sprint-plan-help-button.png)

The question mark opens this help. Your filters and changes stay as they are.
