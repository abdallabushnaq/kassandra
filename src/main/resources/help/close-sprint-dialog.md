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

Close a sprint when its work is done or its time is over. Kassandra asks where the
open tasks go, so that no task is lost.

Open a chapter for the task you need. **Expand all** opens every chapter;
**Collapse all** returns to the overview.

## Check the open tasks

![Open tasks](images/help/light/CloseSprintDialog/close-sprint-open-tasks.png)

The list shows **all** open tasks of the sprint, also those that a filter of the page
hides. A story without tasks is listed, too. A task that has no work left is set to done.

## Choose where the open tasks go

![Choices for the open tasks](images/help/light/CloseSprintDialog/close-sprint-target-field.png)

- The **next sprint** is suggested. It is a sprint of the same product that has not
  started yet.
- **Backlog** keeps the tasks for later. They get a new key there.
- **Another sprint** lets you choose any sprint of this product that is not closed.

The hours that were worked stay in the closed sprint. The other sprint only gets the
work that is left, with the same key, person and notes. So both sprints have a correct
burndown chart.

## Close the sprint

![Close the sprint](images/help/light/CloseSprintDialog/confirm-close-sprint-button.png)

![Cancel](images/help/light/CloseSprintDialog/cancel-close-sprint-button.png)

**Close sprint** moves the tasks and writes the result. You find it in the **Overview** of
the sprint. **Cancel** changes nothing.

**Undo** takes back the whole step, with all moved tasks. You can also open the sprint
again later. Then the moved tasks stay where they are.
