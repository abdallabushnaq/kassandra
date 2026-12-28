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

A **product** is the starting point for planning and tracking a body of work.
This page shows all products with their versions, features and sprints in one
table. You see only products you have access to; administrators see all products.

Open a chapter for the task you need. Use **Expand all** to read or search the
whole page, and **Collapse all** to return to the chapter overview.

## Organize work by product

```mermaid
flowchart TD
    accTitle: Product planning hierarchy
    accDescr: A product contains versions. Each version contains features. Each feature contains sprints.
    P["Product: Jupiter"] -->|contains| V["Version: 1.0.0"]
    V -->|contains| F["Feature: Config server"]
    F -->|contains| S["Sprint: Minimum Viable Product"]
```

A product can have multiple **versions**, each version multiple **features**, and
each feature multiple **sprints**. Stories, tasks and their worklogs belong to
the work planned inside those sprints.

A **version** groups the features of one release. A feature groups related work
within one version and contains the sprints used to plan that work.

## Find an entry and open it

![Filters](images/help/light/Products/filter-bar.png)

{{include:filter-bar}}

The **text** finds products, versions, features and sprints by their name. **Status
of the sprints** finds sprints, for example all running ones. The way to an entry
that matches stays visible, and everything below it.

### Open the levels

![Table of products](images/help/light/Products/product-grid.png)

Click a product, a version or a feature to open or close its row. Click a
**sprint** to open it.

**Work** counts the sprints of an entry. For a sprint it shows the hours that are
left, or the start if the sprint is in planning. **Changed** is the last change of
the entry or of anything below it.

## Create, edit and delete entries

### Follow the first steps

As long as there is no sprint, the page explains the next step below the table and offers a
button for it: first the product, then a version, a feature and a sprint.

### Start a new product

![Create product button](images/help/light/Products/create-product-button.png)

Use **+ Product** for a separate body of work. If you are planning another release
of an existing product, add a **version** to that product instead.

Choose a required, unique product name and any collaborators, then **Save**.
The dialog's own **Help** explains access settings and optional images.

### Add a version, feature or sprint

![Menu of a row](images/help/light/Products/product-grid-menu-button-.png)

Open the menu with the three dots at the end of the row and choose **Add a
version**, **Add a feature** or **Add a sprint**. The new entry belongs to the row
where you added it. Its name must be unique there. A new sprint opens in its plan,
so that you can add its tasks.

**Show its sprints as a list** in the menu of a feature opens the list of sprints
with only the sprints of this feature.

### Change an entry

Choose **Edit** in the menu of the row. Renaming does not move the work below it.
**Save** applies your changes; **Cancel** discards them.

### Remove an entry and its work

**Delete removes the entry and everything below it: versions, features, sprints,
stories, tasks and worklogs.** Other entries stay. It is not a way to hide one row
or to revoke one person's access. Check the name in the confirmation before
proceeding.

## Manage who can use a product

![Access to a product](images/help/light/Products/product-grid-access-.png)

Access is managed at the **product level** and also governs its versions,
features and sprints. Choose **Edit** in the menu of the product to change it. The
creator receives access automatically; administrators can use every product.

**Access** shows the people and groups that you chose, or **Everyone** if the group
of all users has access. A group counts as one, regardless of its members.

Removing a person does not remove access they still have through a group or as an
administrator. Removing yourself can make the product disappear from your list.

## Recover changes

![Product history button](images/help/light/MainLayout/main-layout-action-history-button.png)

{{include:undo-redo}}

On Products, history includes your accessible products rather than one selected
product. Check each operation's product and affected work before confirming a replay.

## Use the main menu and header

{{include:main-menu}}

{{include-admin:main-menu-admin}}

![Products page help button](images/help/light/Products/product-help-button.png)

The page's **question-mark icon** opens this help.

## Ask the assistant for help with your work

The **speech bubble** in the top bar opens or closes the shared assistant. You can ask
about products or request changes; it operates with your access permissions.
Name the product, version or feature you mean when several have similar names.
The assistant needs configured, available AI services.

## If an entry is missing

Choose **Clear all** first. If a product is still absent, ask a collaborator
or administrator to check your access. If the entry was deleted, check the
recorded history rather than creating a replacement.
