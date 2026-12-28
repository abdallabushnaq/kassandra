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

**All sprints** shows the sprints of all products that you may see. A **sprint**
contains the stories and tasks planned for a feature. The page has three tabs:

- **Timeline** shows when the sprints run, and which of them need attention.
- **List** is a table to compare, edit and delete sprints.
- **Board** shows the tasks of all running sprints. It has its own help.

Open a chapter for the task you need. **Expand all** opens every chapter;
**Collapse all** returns to the overview.

## Read the most important fact

The sentence at the top says how many running sprints need attention, and which
one is the most urgent. It follows the filters. **Ask about ...** opens the agent.

## See what needs attention

![Timeline of the sprints](images/help/light/AllSprintsTimeline/sprints-overview-chart-container.png)

Only sprints that need attention have a color: their planned end has passed, or
they are far behind their plan. The side menu uses the same groups. The bar at
the bottom of a sprint shows how much of the work is done.

- **Click a sprint** to open it. A sprint in planning opens with its **Plan**, all
  others with their **Overview**.
- Click it with the **right mouse button** to choose the page.
- Drag the timeline to move it, and zoom with **Alt + mouse wheel**.

The name of a short sprint is next to its bar. A sprint without tasks has no dates. Its
name is below the timeline, with a link to its plan.

![Sprints that need attention](images/help/light/AllSprintsTimeline/attention-table.png)

The table below the timeline says **why** a sprint needs attention. Without such a
sprint, there is no table.

## Find sprints

Opened from the menu, the page shows the sprints of all features. Opened from a
feature, it starts with a filter for this feature.

![Filters of the sprints](images/help/light/AllSprintsList/filter-bar.png)

{{include:filter-bar}}

![Window to add a filter](images/help/light/AllSprintsList/filter-window.png)

- The **text** finds a sprint by its key, name, status, feature, version and product.
- **Products**, **Versions**, **Features** and **Status** show only the sprints with
  one of the chosen values.
- **Let the AI find them** is for a sentence such as "sprints that end in April".
  It takes some seconds and needs the AI service. If the service does not work,
  the filters stay as they were.

The filters change the timeline, the table below it and the list.

## Compare sprints in the list

{{include:sorting}}

Click a row to open the sprint. **Done** shows how much of the work is done.

![Menu of a sprint](images/help/light/AllSprintsList/sprint-grid-menu-button-.png)

The **three dots** at the end of a row open its menu:

- **Open the plan** opens the page to manage stories, tasks and what comes before them.
- **Edit** changes the name and the picture of the sprint.
- **Close sprint** asks where the open tasks go, and closes a running sprint.
- **Open again** makes a closed sprint a running one.
- **Delete** removes the sprint with its stories, tasks and work logs. The feature
  stays. Read the question carefully before you confirm it.

## Create a sprint

A sprint needs a product with a version and a feature. While something is missing, the page
tells what to do first.

![Create sprint](images/help/light/AllSprintsList/create-sprint-button.png)

A new sprint belongs to the feature that is chosen as filter. When none or several
features are chosen, the form asks for the feature. **Cancel** discards your input.

## Recover changes

![Planning history](images/help/light/MainLayout/main-layout-action-history-button.png)

{{include:undo-redo}}

History follows the navigation-context product, not all selected features'
products. Return to Products when you need another product's recorded changes.

## Work with the AI assistant

The **speech bubble** in the top bar toggles the shared assistant. It receives your navigation context, not a new
creation destination from the feature filter. Name the product, version,
feature and sprint when requesting changes. Available AI services and your
normal access permissions are required.

## Use the main menu and header

{{include:main-menu}}

{{include-admin:main-menu-admin}}

![Sprints help](images/help/light/AllSprintsList/sprint-help-button.png)

The question mark opens this help. If you miss a sprint, choose **Clear all** first:
a filter may hide it.
