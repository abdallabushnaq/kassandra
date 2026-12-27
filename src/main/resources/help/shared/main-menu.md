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

### Navigate between planning pages

![Kassandra logo](images/help/light/MainLayout/main-layout-logo.png)

The **Kassandra logo** identifies the application; use the menu entries to navigate.

![Main navigation](images/help/light/MainLayout/{{audience}}/main-layout-navigation.png)

The **menu on the left side** has one entry for each area: **My work**, **All sprints**,
**Products** and **Absences**. Administrators also see **People**. After signing
in you start with **My work** if you have open tasks in a running sprint, and with
**All sprints** otherwise.

Below the entries you find the sprints that are not closed:

- **Needs attention**: the planned end has passed, or the sprint is far behind its plan
  or its forecast is far too late. Far means more than 20% of the length of the sprint.
  An administrator can change this limit in the server settings.
- **Running**: started and more or less on time. The bar shows how much work is done.
- **In planning**: not started yet, with the start date.

Choose a sprint to open it: a running sprint opens its Overview, a sprint
in planning opens its Plan.

The **three lines** at the upper left close and open the menu. On a narrow
screen the menu is closed until you open it. On a phone, a bar at the bottom also opens
**My work**, **Sprints**, the search and the agent.

### Search or ask

![Search field](images/help/light/MainLayout/main-layout-search-button.png)

**Search or ask** at the top of the menu, or **Ctrl K** on any page, opens the
search. For each text it offers three things:

![Search window](images/help/light/MainLayout/search-dialog-content.png)

- **Go to**: products, versions, features, sprints and tasks that you may see.
  The key of a task, for example KAS-28, opens exactly this task. The number
  alone lists the tasks with this number, the current product first.
- **Filter this page**: only the entries with this text. It also says how many
  they are. For a sentence, some lists offer to let the AI find the entries.
- **Ask the agent**: sends the text to the assistant.

The arrow keys move the mark, **Enter** opens the marked row and **Escape**
closes the window. A text that ends with a question mark goes to the agent.

### Use the tabs of an area

The **tabs at the top** switch between the pages of the current area.

![Overview tab](images/help/light/MainLayout/main-layout-tab-sprint-overview.png)

When a page shows one sprint, the tabs are **Overview**, **Board** and **Plan**
of this sprint. **Overview** shows how it is doing, **Board** is for the daily
work, and **Plan** is for its tasks and estimates. Choose **All sprints** in the
menu to leave the sprint.

Optional prototype pages can also appear when enabled by your administrator.

The **speech bubble** at the upper right opens the assistant on any page. Its
conversation continues as you navigate; the current page can supply additional context.

- Name the product, version or sprint you mean. Similar names can exist more than once.
- **Enter** sends the text, **Ctrl+Enter** starts a new line.
- The assistant can change data with your permissions, and does not always ask first.
  Check the result on the page. After an error, look at the data before you repeat a request.
- **Clear** starts a new conversation. It does not undo changes.
- Do not write passwords or keys into the chat.

**Products** shows all products with their versions, features and sprints, and who
may use them. Add new work there in the menu of the row it belongs to.

**All sprints** has three tabs:

![Timeline tab](images/help/light/MainLayout/main-layout-tab-all-sprints.png)

**Timeline** shows when the sprints run, and which of them need attention.

![List tab](images/help/light/MainLayout/main-layout-tab-sprint-list.png)

**List** is a table to compare, edit and delete sprints.

![Board tab](images/help/light/MainLayout/main-layout-tab-active-sprints.png)

**Board** shows the tasks of all running sprints. Use its filters and **Group by** to
choose the work you see.

![Planning breadcrumbs](images/help/light/MainLayout/main-layout-breadcrumbs.png)

The **breadcrumb links at the top** take you back through the planning
hierarchy, for example from Features to its version or product. The final entry
identifies the current page and is not a link. On pages with context selectors,
the breadcrumbs describe your navigation context, not every selected item.
Top-level pages, including pages opened from the user menu, show only their
current page name. They have no parent page; use the main navigation or user
menu to switch to another top-level page.

### Use the page header

Below the tabs, each page uses the same header layout.

![Shared page header](images/help/light/ProductListView/page-layout.png)

The **avatar or page icon and title** appear first. Search comes next, followed
by any other filters and the matching row count.

**Page actions are on the right**. The page's **Help (?)** button is above them,
in the top bar beside the history and the assistant.
The question mark beside a smart search field opens search examples instead.
On a narrow screen, filters wrap below the title and actions remain
right-aligned. Buttons that belong to a particular form, setting, or chart stay
with that content.

![Page header on a narrow screen](images/help/light/ProductListView/narrow/page-layout.png)

### Review history or change the theme

![Undo history toggle](images/help/light/MainLayout/main-layout-action-history-button.png)

The **backward-clock icon**, with tooltip **Undo history**, opens or closes
recorded planning changes alongside the page. History is available on supported
planning pages; return to **Products** to inspect changes across accessible
products. Check the history scope and replay preview before confirming.
Account and server settings are not recovered through planning history.

![Theme switcher](images/help/light/MainLayout/main-layout-theme-toggle.png)

The **half-light, half-dark circle** at the lower left, beside your name, switches between
light and dark themes. Its tooltip describes the theme you can switch to.
The preference is remembered in this browser; help screenshots follow the theme.

### Open your account menu

![Account menu button](images/help/light/MainLayout/{{audience}}/main-layout-user-menu.png)

Open the **menu with your picture and name at the lower left**. Its entries concern your
account or the server, not the table row you last selected.
The screenshots use demonstration accounts; your name, email and avatar can differ.

![Expanded account menu](images/help/light/MainLayout/{{audience}}/main-layout-user-menu-popup.png)

#### Personal page

![Personal page menu entry](images/help/light/MainLayout/main-layout-user-menu-view-profile.png)

Opens the page with your profile, absences, availability, work week and location.

#### About

![About menu entry](images/help/light/MainLayout/main-layout-user-menu-about.png)

View application and licence information, including the link to Kassandra's
source repository.

#### Logout

![Logout menu entry](images/help/light/MainLayout/main-layout-user-menu-logout.png)

Sign out of Kassandra. Save unfinished forms before signing out. Your identity
provider can retain its own sign-in session; signing in again may reuse that account.
