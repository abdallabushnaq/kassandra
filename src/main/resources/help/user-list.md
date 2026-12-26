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

**Users** manages application users and planning information. It is restricted
to administrators. An application user record is not an account created at an
external identity provider.

Open a chapter for the task you need. **Expand all** opens every chapter;
**Collapse all** returns to the overview.

## Find users and compare them

![Filters](images/help/light/UserListView/filter-bar.png)

{{include:filter-bar}}

The **text** finds a user by every value that the table shows, for example the
name, the email or the place. You can also choose a role, a country or a work week.

{{include:sorting}}

![User table](images/help/light/UserListView/user-grid.png)

- **Works** is the part of the full working time that is planned for this person.
- **Place** decides which public holidays the person has.
- Works, Place and Work week show what is valid today. The complete history is on
  the pages for absences.
- The first and the last working day are in the dialog of the user.

## Create or update an application user

![Create user](images/help/light/UserListView/create-user-button.png)

Create opens the user form. Supply the required identity and planning fields,
then Save. Cancel discards unsaved changes. Creating this record does not
register credentials at the external identity provider.

![Menu of a user](images/help/light/UserListView/user-grid-menu-button-.png)

Click a row to change this user, or choose **Edit** in the menu with the three dots
at the end of the row. Check email as well as name when users have
similar names. Give **ADMIN** only to people who should administer the server;
the last administrator's role is protected.

Application roles and product grants are separate. A USER needs product access
through an explicit user/group grant; ADMIN provides broader server access.
Use the dedicated working-time pages for effective-dated scheduling history.

## Delete carefully

Choose **Delete** in the menu at the end of the row. Check the confirmation before deleting an application user. This is not a way
to revoke just one product grant, and it does not delete their external
identity-provider account. Inspect any error notification before retrying.
User administration is not replayed through planning undo/redo.

## Work with the AI assistant

The **speech bubble** in the top bar opens the shared assistant. Use an unambiguous user name or
email in requests and review the resulting changes. The service must be
configured and available, and actions use your access permissions.
Opening the pane alone does not edit users.

## Use the main menu and header

{{include:main-menu}}

{{include-admin:main-menu-admin}}

![Users help](images/help/light/UserListView/user-help-button.png)

The header's question mark opens this help. Your own profile and working-time
pages remain accessible through the account menu.
