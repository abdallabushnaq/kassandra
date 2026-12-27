/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 *   Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.ui.view;

import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import de.bushnaq.abdalla.kassandra.ai.filter.AiFilterService;
import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.dto.Product;
import de.bushnaq.abdalla.kassandra.dto.ProductAclEntry;
import de.bushnaq.abdalla.kassandra.dto.UserGroup;
import de.bushnaq.abdalla.kassandra.rest.api.ProductAclApi;
import de.bushnaq.abdalla.kassandra.rest.api.ProductApi;
import de.bushnaq.abdalla.kassandra.rest.api.UserApi;
import de.bushnaq.abdalla.kassandra.rest.api.UserGroupApi;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.MenuSection;
import de.bushnaq.abdalla.kassandra.ui.component.EntityListPage;
import de.bushnaq.abdalla.kassandra.ui.component.HelpDrawer;
import de.bushnaq.abdalla.kassandra.ui.component.PageFilter;
import de.bushnaq.abdalla.kassandra.ui.dialog.ConfirmDialog;
import de.bushnaq.abdalla.kassandra.ui.dialog.UserGroupDialog;
import jakarta.annotation.security.RolesAllowed;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Route(value = "user-group-list", layout = MainLayout.class)
@PageTitle("Groups")
@RolesAllowed("ADMIN") // Only admins can access this view
public class UserGroupListView extends EntityListPage<UserGroup> {
    public static final String                CREATE_GROUP_BUTTON             = "create-user-group-button";
    /** Prefix of the number of products that a group has access to. */
    public static final String                GROUP_GRID_ACCESS_PREFIX        = "user-group-grid-access-";
    public static final String                GROUP_GRID                      = "user-group-grid";
    /** Prefix of the menu entry that deletes a group. */
    public static final String                GROUP_GRID_DELETE_BUTTON_PREFIX = "user-group-grid-delete-button-prefix-";
    /** Prefix of the menu entry that edits a group. */
    public static final String                GROUP_GRID_EDIT_BUTTON_PREFIX   = "user-group-grid-edit-button-prefix-";
    /** Prefix of the button that opens the menu of a group. */
    public static final String                GROUP_GRID_MENU_BUTTON_PREFIX   = "user-group-grid-menu-button-";
    public static final String                GROUP_GRID_NAME_PREFIX          = "user-group-grid-name-";
    public static final String                GROUP_LIST_PAGE_TITLE           = "user-group-list-page-title";
    /** Identifier of the page help button. */
    public static final String                HELP_BUTTON_ID                  = "user-group-help-button";
    public static final String                ROUTE                           = "user-group-list";
    private final       ProductAclApi         productAclApi;
    private final       ProductApi            productApi;
    /** Names of the products that each group has access to. */
    private final       Map<UUID, List<String>> products                      = new HashMap<>();
    private final       UserApi               userApi;
    private final       UserGroupApi          userGroupApi;

    public UserGroupListView(UserGroupApi userGroupApi, UserApi userApi, ProductApi productApi, ProductAclApi productAclApi, Clock clock,
                             AiFilterService aiFilterService) {
        super(clock, "Groups", new PageFilter<>("group", "groups",
                group -> group.getName() + " " + Objects.toString(group.getDescription(), "")));
        this.userGroupApi  = userGroupApi;
        this.userApi       = userApi;
        this.productApi    = productApi;
        this.productAclApi = productAclApi;
        createHeader(MenuSection.PEOPLE.getTitle(), GROUP_LIST_PAGE_TITLE, "Group", CREATE_GROUP_BUTTON, () -> openUserGroupDialog(null),
                aiFilterService, "UserGroup", new HelpDrawer("Groups", "help/user-group-list.md", true), HELP_BUTTON_ID);
    }

    private void confirmDelete(UserGroup group) {
        new ConfirmDialog("Confirm delete", "Are you sure you want to delete user group \"" + group.getName() + "\"?", "Delete", () -> {
            userGroupApi.deleteById(group.getId());
            refresh();
            Notification.show("User group deleted", 3000, Notification.Position.BOTTOM_END);
        }).open();
    }

    private static String count(int count, String singular, String plural) {
        return count == 0 ? "None" : count + " " + (count == 1 ? singular : plural);
    }

    private List<String> getProducts(UserGroup group) {
        return products.getOrDefault(group.getId(), List.of());
    }

    @Override
    protected void initGrid(Clock clock) {
        Grid<UserGroup> grid = getGrid();
        grid.setId(GROUP_GRID);
        styleTable(grid);
        grid.addItemClickListener(event -> openUserGroupDialog(event.getItem()));
        grid.addComponentColumn(group -> createName(null, GROUP_GRID_NAME_PREFIX + group.getName(), group.getName()))
                .setHeader("Name").setWidth("150px").setFlexGrow(2)
                .setComparator(Comparator.comparing(UserGroup::getName, String.CASE_INSENSITIVE_ORDER));
        grid.addColumn(UserGroup::getDescription).setHeader("Description").setSortable(true).setFlexGrow(3)
                .setTooltipGenerator(UserGroup::getDescription).setPartNameGenerator(group -> "soft");
        grid.addColumn(group -> count(group.getMemberCount(), "person", "people")).setHeader("Members").setWidth("130px").setFlexGrow(0)
                .setComparator(Comparator.comparingInt(UserGroup::getMemberCount));
        grid.addComponentColumn(group -> {
            Span access = new Span(count(getProducts(group).size(), "product", "products"));
            access.setId(GROUP_GRID_ACCESS_PREFIX + group.getName());
            return access;
        }).setHeader("Has access to").setWidth("150px").setFlexGrow(0)
                .setComparator(Comparator.comparingInt(group -> getProducts(group).size()))
                .setTooltipGenerator(group -> String.join(", ", getProducts(group)));
        addRowMenu(grid, GROUP_GRID_MENU_BUTTON_PREFIX, UserGroup::getName, (menu, group) -> {
            menu.addItem("Edit", GROUP_GRID_EDIT_BUTTON_PREFIX + group.getName(), () -> openUserGroupDialog(group));
            menu.addItem("Delete", GROUP_GRID_DELETE_BUTTON_PREFIX + group.getName(), () -> confirmDelete(group));
        });
    }

    @Override
    protected List<UserGroup> loadEntries() {
        products.clear();
        productApi.getAll().stream().filter(product -> !DefaultEntitiesInitializer.DEFAULT_NAME.equals(product.getName()))
                .sorted(Comparator.comparing(Product::getName, String.CASE_INSENSITIVE_ORDER))
                .forEach(product -> productAclApi.getAcl(product.getId()).stream().filter(ProductAclEntry::isGroupEntry)
                        .forEach(entry -> products.computeIfAbsent(entry.getGroupId(), id -> new ArrayList<>()).add(product.getName())));
        return userGroupApi.getAll().stream().sorted(Comparator.comparing(UserGroup::getName, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    private void openUserGroupDialog(UserGroup group) {
        UserGroupDialog dialog = new UserGroupDialog(group, userGroupApi, userApi);
        dialog.addOpenedChangeListener(event -> {
            if (!event.isOpened()) {
                refresh();
            }
        });
        dialog.open();
    }
}
