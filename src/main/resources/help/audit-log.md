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

**Audit** is the administrator's read-only record of changes. It answers who
changed what and when; it does not reverse those changes.

Open a chapter for the task you need. **Expand all** opens every chapter;
**Collapse all** returns to the overview.

## Find changes

![Search](images/help/light/AuditLogView/audit-search-field.png)

Search for a name, an email address, an action or a date such as **2026-12-27**.

![Who](images/help/light/AuditLogView/audit-user-filter.png)

![Action](images/help/light/AuditLogView/audit-action-filter.png)

![From](images/help/light/AuditLogView/audit-from-filter.png)

![Before](images/help/light/AuditLogView/audit-to-filter.png)

You can also choose who made the change, the kind of change and the time. The list
changes at once. The times in the list are in **UTC**, those of the filters are in the
time zone of the server.

## See what was changed

![List of changes](images/help/light/AuditLogView/audit-grid.png)

Choose a row with **UPDATE** to see the old and the new values. Choose it again to close it.

![Details of a change](images/help/light/AuditLogView/audit-details-.png)

For a password or a key, the log only says **Secret changed**. The values are never
stored in the history.

The audit log cannot undo a change. For products, sprints and tasks, use **Undo history**.

## Move through the pages

![Page numbers](images/help/light/AuditLogView/audit-navigation.png)

Each page has 50 changes, the newest are on the first page. If there are more than ten
pages, enter a number in the field **Page** to go there directly.

## Use the main menu and header

{{include:main-menu}}

{{include-admin:main-menu-admin}}

![Audit help](images/help/light/AuditLogView/audit-help-button.png)

The question mark beside **Audit** opens this help. Audit access is restricted
to administrators.
