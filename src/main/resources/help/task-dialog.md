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

Everything about one task in one place. What you can change is on the left. What Kassandra
calculates is on the right, together with the logged work.

Open a chapter for the task you need. **Expand all** opens every chapter;
**Collapse all** returns to the overview.

## Change the task

![Task name](images/help/light/TaskDialog/task-dialog-name.png)

![Assigned person](images/help/light/TaskDialog/task-dialog-person.png)

**Person** is who does the task. Only this person can log work on it.

![Minimum and maximum](images/help/light/TaskDialog/task-dialog-estimates.png)

**Minimum** is the least time you expect, **Maximum** the most. Write times such as
**3h 45m**. Days work too: **1d** is 7h 30m. The maximum can be empty.

![Notes](images/help/light/TaskDialog/task-dialog-notes.png)

In the notes, **Enter** starts a new line. In all other fields it saves the task.

A story has only a name and notes. Its times come from its tasks.

## Choose who sets the start

![Set the start by hand](images/help/light/TaskDialog/task-dialog-manual-scheduling.png)

Kassandra plans the start of each task. Choose **Set the start by hand** only if a task
has to start at a certain time, for example because of an appointment.

![Start](images/help/light/TaskDialog/task-dialog-start.png)

## Understand the calculated values

![Calculated values](images/help/light/TaskDialog/task-dialog-calculations.png)

- **Left** and **done** come from the logged work and what is left after it.
- **Planned** is the time from the planned start to the planned end.
- **Over the maximum** appears when the work done and the work left are more than the maximum.
- **Critical path** appears when a delay of this task delays the whole sprint.
- **Blocks** lists the tasks that wait for this one.

## Log work or correct it

![Log work](images/help/light/TaskDialog/task-dialog-log-work.png)

![Work log](images/help/light/TaskDialog/task-dialog-worklogs.png)

The last three entries are shown. The menu at the end of an entry changes or deletes it.
Only the person who logged the work and administrators have this menu.

Logged work is saved at once. **Cancel** in this window does not take it back.

## Read a task of a closed sprint

A closed sprint is a record. You can read its tasks and the logged work, but you cannot change
them. To change something, open the sprint again.

## Save or leave

![Save](images/help/light/TaskDialog/save-task-button.png)

**Save** saves the fields on the left and closes the window. If something is missing or
wrong, the window stays open and the message is next to the field.

![Cancel](images/help/light/TaskDialog/cancel-task-dialog-button.png)

**Cancel** and the **Escape** key close the window without saving the fields.
