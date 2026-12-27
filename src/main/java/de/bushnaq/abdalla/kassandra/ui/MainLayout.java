/*
 *
 * Copyright (C) 2025-2025 Abdalla Bushnaq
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

package de.bushnaq.abdalla.kassandra.ui;

import com.vaadin.flow.component.*;
import com.vaadin.flow.component.applayout.AppLayout;
import com.vaadin.flow.component.applayout.DrawerToggle;
import com.vaadin.flow.component.avatar.Avatar;
import com.vaadin.flow.component.avatar.AvatarVariant;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.contextmenu.MenuItem;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.NativeButton;
import com.vaadin.flow.component.html.Nav;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.menubar.MenuBar;
import com.vaadin.flow.component.menubar.MenuBarVariant;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.splitlayout.SplitLayout;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.Tabs;
import com.vaadin.flow.component.tabs.TabsVariant;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.RouteParameters;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.shared.Registration;
import com.vaadin.flow.theme.lumo.Lumo;
import de.bushnaq.abdalla.kassandra.ai.mcp.AiAssistantService;
import de.bushnaq.abdalla.kassandra.ParameterOptions;
import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.config.KassandraProperties;
import de.bushnaq.abdalla.kassandra.dto.Product;
import de.bushnaq.abdalla.kassandra.dto.SearchResult;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.rest.api.ProductApi;
import de.bushnaq.abdalla.kassandra.rest.api.SearchApi;
import de.bushnaq.abdalla.kassandra.rest.api.SprintApi;
import de.bushnaq.abdalla.kassandra.rest.api.UndoRedoApi;
import de.bushnaq.abdalla.kassandra.rest.api.UserApi;
import de.bushnaq.abdalla.kassandra.security.SecurityUtils;
import de.bushnaq.abdalla.kassandra.service.ServerSettingsCatalogue.Keys;
import de.bushnaq.abdalla.kassandra.service.ServerSettingsService;
import de.bushnaq.abdalla.kassandra.ui.component.*;
import de.bushnaq.abdalla.kassandra.service.SprintTimeService;
import de.bushnaq.abdalla.kassandra.ui.view.*;
import de.bushnaq.abdalla.kassandra.dto.Feature;
import de.bushnaq.abdalla.kassandra.dto.Version;
import jakarta.annotation.security.RolesAllowed;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.*;

@RolesAllowed({"ADMIN", "USER"})
//@JsModule("/tooltips.js")
@Slf4j
public final class MainLayout extends AppLayout implements BeforeEnterObserver {

    /**
     * Stable ID for the action-history toggle.
     */
    public static final String             ID_ACTION_HISTORY_BUTTON        = "main-layout-action-history-button";
    /**
     * Stable ID for the planning-history pane.
     */
    public static final String             ID_ACTION_HISTORY_PANE          = "main-layout-action-history-pane";
    /** Stable ID for the global AI assistant toggle. */
    public static final String             ID_AI_PANEL_BUTTON              = "main-layout-ai-panel-button";
    /** Prefix of the identifiers in the bar at the bottom of a phone. */
    public static final String             ID_BOTTOM_PREFIX                = "main-layout-bottom-";
    public static final String             ID_BREADCRUMBS                  = "main-layout-breadcrumbs";
    public static final String             ID_LOGO                         = "main-layout-logo";
    /** Stable ID for the drawer button that opens and closes the side menu. */
    public static final String             ID_MENU_TOGGLE                  = "main-layout-menu-toggle";
    /**
     * Stable ID for the side menu.
     */
    public static final String             ID_NAVIGATION                   = "main-layout-navigation";
    /** Prefix of the identifiers of the page tabs, followed by the route. */
    public static final String             ID_TAB_BASE                     = "main-layout-tab-";
    /** Stable ID for the button that opens the search. */
    public static final String             ID_SEARCH_BUTTON                = "main-layout-search-button";
    public static final String             ID_THEME_TOGGLE                 = "main-layout-theme-toggle";
    public static final String             ID_USER_MENU                    = "main-layout-user-menu";
    public static final String             ID_USER_MENU_ABOUT              = "main-layout-user-menu-about";
    public static final String             ID_USER_MENU_AUDIT              = "main-layout-user-menu-audit";
    public static final String             ID_USER_MENU_AVAILABILITY       = "main-layout-user-menu-availability";
    /**
     * Stable ID for the administrator's identity-provider menu entry.
     */
    public static final String             ID_USER_MENU_IDENTITY_PROVIDERS = "main-layout-user-menu-identity-providers";
    /** Stable ID for the administrator's assistant page. */
    public static final String             ID_USER_MENU_KASSANDRA          = "main-layout-user-menu-kassandra";
    public static final String             ID_USER_MENU_LOCATION           = "main-layout-user-menu-location";
    public static final String             ID_USER_MENU_LOGOUT             = "main-layout-user-menu-logout";
    public static final String             ID_USER_MENU_MANAGE_SETTINGS    = "main-layout-user-menu-manage-settings";
    public static final String             ID_USER_MENU_MANAGE_USERS       = "main-layout-user-menu-manage-users";
    public static final String             ID_USER_MENU_MANAGE_USER_GROUPS = "main-layout-user-menu-manage-user-groups";
    public static final String             ID_USER_MENU_MANAGE_WORK_WEEKS  = "main-layout-user-menu-manage-work-weeks";
    public static final String             ID_USER_MENU_OFF_DAYS           = "main-layout-user-menu-off-days";
    public static final String             ID_USER_MENU_VIEW_PROFILE       = "main-layout-user-menu-view-profile";
    public static final String             ID_USER_MENU_WORK_WEEK          = "main-layout-user-menu-work-week";
    private static final String            OPEN_PANEL                      = "top-bar-open";
    private final       Collection<UUID>   activeProductIds                = new LinkedHashSet<>();
    private final       Map<UUID, Product> activeProducts                  = new HashMap<>();
    /** The persistent assistant panel shared by routed views. */
    @Getter
    private final ChatAgentPanel              chatAgentPanel;
    private final Map<MenuSection, RouterLink> bottomLinks             = new EnumMap<>(MenuSection.class);
    private final Div                         chatPane;
    private final SplitLayout                 chatSplit;
    private final Div                         contentHost;
    private final ChatPanelSessionState       chatSessionState;
    private Button                            chatButton;
    @Getter
    private final Breadcrumbs                 breadcrumbs               = new Breadcrumbs();
    private       SplitLayout                 contentSplit;
    private       MenuSection                 currentSection;
    private       Class<? extends Component>   currentView;
    private       UUID                        currentSprintId;
    private       Class<? extends Component>  currentViewClass;
    private       String                      filterContext;
    private       Button                      historyButton;
    private       FilterBar<?>                filterBar;
    private final Div                         helpSlot                  = new Div();
    private final Div                         historyPane;
    private       boolean                     historyPaneOpen;
    private final Collection<UUID>            historyProductIds         = new LinkedHashSet<>();
    private final KassandraProperties         kassandraProperties;
    private       Image                       logoImage;
    private final ProductApi                  productApi;
    private       String                      routeContext;
    private       String                      routeParameterContext;
    private final SearchApi                   searchApi;
    private       SearchDialog                searchDialog;
    private final SideMenu                    sideMenu;
    private final SprintApi                   sprintApi;
    private final SprintTimeService           sprintTimeService;
    private final Map<MenuSection.Page, RouterLink> tabLinks            = new LinkedHashMap<>();
    private final TaskDialogOpener            taskDialogOpener;
    private final Tabs                        tabs                      = new Tabs();
    private       List<MenuSection.Page>      tabPages                  = List.of();
    private       String                      tabsUserEmail;
    private final ThemeSessionState           themeSessionState;
    private       Registration                themeChangedRegistration;
    private       ThemeToggle                 themeToggle;
    private final UndoHistoryPanel            undoHistoryPanel;
    private final UserApi                     userApi;
    private       Image                       userAvatarImage;
    private final Map<String, Optional<User>> usersByEmail              = new HashMap<>();
    private       String                      viewContext;

    MainLayout(ProductApi productApi, SprintApi sprintApi, SprintTimeService sprintTimeService, UserApi userApi, ThemeSessionState themeSessionState, UndoRedoApi undoRedoApi,
               KassandraProperties kassandraProperties,
               ServerSettingsService serverSettingsService, AiAssistantService aiAssistantService,
               ChatPanelSessionState chatSessionState, SearchApi searchApi, TaskDialogOpener taskDialogOpener) {
        this.searchApi             = searchApi;
        this.taskDialogOpener      = taskDialogOpener;
        this.productApi            = productApi;
        this.sprintApi             = sprintApi;
        this.sprintTimeService     = sprintTimeService;
        this.userApi               = userApi;
        this.kassandraProperties   = kassandraProperties;
        this.themeSessionState     = themeSessionState;
        this.undoHistoryPanel      = new UndoHistoryPanel(undoRedoApi, () -> historyProductIds,
                Integer.parseInt(serverSettingsService.value(Keys.UNDO_REDO_HISTORY_LIMIT)),
                this::closeHistoryDrawer,
                () -> UI.getCurrent().getPage().reload(),
                this::resolveProductAvatarUrl,
                this::resolveUserAvatarUrl,
                this::cacheUserAvatar);
        this.historyPane           = createHistoryPane();
        this.chatSessionState      = chatSessionState;
        this.chatAgentPanel        = new ChatAgentPanel(aiAssistantService, userApi, chatSessionState, serverSettingsService);
        this.chatAgentPanel.restoreOrStart("shared");
        this.chatPane = new Div(chatAgentPanel);
        this.chatPane.addClassName("chat-pane");
        this.chatPane.getStyle().set("height", "100%").set("overflow", "hidden").set("min-width", "0");
        this.contentHost = new Div();
        this.contentHost.setSizeFull();
        this.contentHost.addClassName("content-host");
        this.chatSplit = new SplitLayout(contentHost, chatPane);
        this.chatSplit.setSizeFull();
        setContent(chatSplit);
        UI.getCurrent().getPage().addJavaScript("/js/tooltips.js");
        setPrimarySection(Section.DRAWER);
        addClassName("main-layout"); // scope CSS to this layout
        sideMenu = new SideMenu(visibleSections(), SecurityUtils.getUserEmail());
        sideMenu.setId(ID_NAVIGATION);
        addToDrawer(createSideBar());
        addToNavbar(createTopBar());
        addToNavbar(true, createBottomBar());
        applyChatPaneState(chatSessionState.isPanelOpen());
        Shortcuts.addShortcutListener(this, this::openSearch, Key.KEY_K, KeyModifier.CONTROL);
        Shortcuts.addShortcutListener(this, this::openSearch, Key.KEY_K, KeyModifier.META);
    }

    /**
     * Initializes the current-page breadcrumb before views supply any contextual planning hierarchy.
     *
     * @param event the navigation event
     */
    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        chatAgentPanel.setOnAiReply(null);
        String email = SecurityUtils.getUserEmail();
        if (email != null && !SecurityUtils.GUEST.equals(email)) {
            cacheUserAvatar(email);
            chatAgentPanel.setCurrentUser(usersByEmail.get(email).orElse(null));
        } else {
            chatAgentPanel.setCurrentUser(null);
        }
        Class<? extends Component> view      = event.getNavigationTarget().asSubclass(Component.class);
        PageTitle                  pageTitle = view.getAnnotation(PageTitle.class);
        String                     title     = pageTitle == null ? view.getSimpleName() : pageTitle.value();
        if (!view.equals(currentViewClass)) {
            filterContext = null;
        }
        currentViewClass = view;
        routeContext     = "The user is viewing the " + title + " page.";
        routeParameterContext = null;
        Map<String, List<String>> parameters = event.getLocation().getQueryParameters().getParameters();
        if (!parameters.isEmpty()) {
            StringBuilder parameterContext = new StringBuilder(" Current screen parameters: ");
            parameters.forEach((name, values) -> {
                if (parameterContext.charAt(parameterContext.length() - 1) != ' ') {
                    parameterContext.append(", ");
                }
                parameterContext.append(name).append('=').append(String.join(",", values));
            });
            routeParameterContext = parameterContext.toString().trim() + ".";
        }
        viewContext = null;
        updateChatAgentContext();
        breadcrumbs.clear();
        breadcrumbs.addItem(title, view);
        updateNavigation(view, event.getRouteParameters().get("user-email").orElse(email));
    }

    private void cacheUserAvatar(String email) {
        if (email == null) {
            return;
        }
        usersByEmail.computeIfAbsent(email, key -> {
            try {
                return userApi.getByEmail(key);
            } catch (Exception e) {
                log.warn("Could not load user avatar for planning history: {}", key, e);
                return Optional.empty();
            }
        });
    }

    private void closeHistoryDrawer() {
        historyPane.getStyle().set("width", "0").set("min-width", "0").set("max-width", "0");
        contentSplit.setSplitterPosition(100);
        historyPaneOpen = false;
        historyButton.removeClassName(OPEN_PANEL);
        historyButton.getElement().setAttribute("aria-pressed", "false");
    }

    private Div createHistoryPane() {
        VerticalLayout drawer = new VerticalLayout(undoHistoryPanel);
        drawer.setPadding(false);
        drawer.setSpacing(false);
        drawer.setSizeFull();
        drawer.addClassName("planning-history-drawer");
        Div pane = new Div(drawer);
        pane.setId(ID_ACTION_HISTORY_PANE);
        pane.setSizeFull();
        pane.addClassName("planning-history-pane");
        pane.getStyle().set("width", "0").set("min-width", "0").set("overflow", "hidden");
        return pane;
    }

    private Image createLogo() {
        // Create the logo image component
        logoImage = new Image("images/logo.svg", "Kassandra Logo");
        logoImage.setHeight("24px");
        logoImage.setId(ID_LOGO);

        // Check initial theme and set appropriate logo
        UI      ui          = UI.getCurrent();
        boolean isDarkTheme = ui.getElement().getThemeList().contains(Lumo.DARK);
        updateLogoBasedOnTheme(isDarkTheme);

        return logoImage;
    }

    private Component createSideBar() {
        createLogo().addClassName("side-bar-logo");
        ThemeToggle toggle = createThemeToggle();
        toggle.addThemeVariants(ButtonVariant.LUMO_SMALL);
        Div user = new Div(createUserMenu(), toggle);
        user.addClassName("side-bar-user");
        Div sideBar = new Div(logoImage, createSearchButton(), sideMenu, user);
        sideBar.addClassName("side-bar");
        return sideBar;
    }

    private Component createSearchButton() {
        Span shortcut = new Span("Ctrl K");
        shortcut.addClassName("side-bar-search-key");
        Button button = new Button("Search or ask", VaadinIcon.SEARCH.create(), event -> openSearch());
        button.setSuffixComponent(shortcut);
        button.setId(ID_SEARCH_BUTTON);
        button.addClassName("side-bar-search");
        button.addThemeVariants(ButtonVariant.LUMO_SMALL);
        return button;
    }

    /**
     * Opens the search field on top of the page.
     */
    public void openSearch() {
        if (searchDialog != null && searchDialog.isOpened()) {
            return;
        }
        searchDialog = new SearchDialog(text -> searchApi.search(text, currentSprintId), this::openSearchResult, filterBar, text -> {
            openChat();
            chatAgentPanel.ask(text);
        });
        searchDialog.open();
    }

    private void openSearchResult(SearchResult result) {
        UI ui = UI.getCurrent();
        switch (result.type()) {
            case PRODUCT -> ui.navigate(ProductListView.class, QueryParameters.of("product", result.productId().toString()));
            case VERSION -> ui.navigate(ProductListView.class, QueryParameters.simple(Map.of(
                    "product", result.productId().toString(), "version", result.versionId().toString())));
            case FEATURE -> ui.navigate(SprintListView.class, QueryParameters.simple(Map.of(
                    "product", result.productId().toString(), "version", result.versionId().toString(),
                    "feature", result.featureId().toString())));
            case SPRINT -> ui.navigate(MenuSection.startPage(result.sprintStatus()),
                    QueryParameters.of("sprint", result.sprintId().toString()));
            case STORY, TASK, MILESTONE -> taskDialogOpener.open(result.sprintId(), result.id());
        }
    }

    private Component createTopBar() {
        breadcrumbs.setId(ID_BREADCRUMBS);
        Div path = new Div(breadcrumbs);
        path.addClassName("top-bar-path");
        DrawerToggle menuToggle = new DrawerToggle();
        menuToggle.setId(ID_MENU_TOGGLE);
        menuToggle.setAriaLabel("Open or close the menu");

        historyButton = createPanelButton(VaadinIcon.TIME_BACKWARD, "Undo history", ID_ACTION_HISTORY_BUTTON);
        historyButton.addClickListener(event -> toggleHistoryDrawer());
        chatButton = createPanelButton(VaadinIcon.COMMENT_ELLIPSIS_O, "Kassandra Agent", ID_AI_PANEL_BUTTON);
        chatButton.addClickListener(event -> {
            chatSessionState.setPanelOpen(!chatSessionState.isPanelOpen());
            applyChatPaneState(chatSessionState.isPanelOpen());
        });

        Div row = new Div(menuToggle, path, historyButton, helpSlot, chatButton);
        row.addClassName("top-bar-row");
        tabs.addClassName("top-bar-tabs");
        tabs.addThemeVariants(TabsVariant.LUMO_SMALL);
        Div topBar = new Div(row, tabs);
        topBar.addClassName("top-bar");
        topBar.getElement().setAttribute("data-page-header", "true");
        return topBar;
    }

    /**
     * Creates the bar at the bottom of a phone, see main-layout.css. There the menu is closed and the top is hard to reach.
     */
    private Component createBottomBar() {
        Nav bar = new Nav();
        bar.setAriaLabel("Main pages");
        bar.addClassName("bottom-bar");
        for (MenuSection section : List.of(MenuSection.MY_WORK, MenuSection.SPRINTS)) {
            RouterLink link = new RouterLink("", section.getPages().getFirst().view());
            link.setId(ID_BOTTOM_PREFIX + section.name().toLowerCase(Locale.ROOT));
            link.add(section.getIcon().create(), new Span(section == MenuSection.SPRINTS ? "Sprints" : section.getTitle()));
            link.getElement().addEventListener("click", event -> closeChat()); // on a phone it covers the page
            bottomLinks.put(section, link);
            bar.add(link);
        }
        bar.add(createBottomButton(VaadinIcon.SEARCH, "Search", this::openSearch),
                createBottomButton(VaadinIcon.COMMENT_ELLIPSIS_O, "Agent", chatButton::click));
        return bar;
    }

    private static NativeButton createBottomButton(VaadinIcon icon, String title, Runnable action) {
        NativeButton button = new NativeButton("", event -> action.run());
        button.setId(ID_BOTTOM_PREFIX + title.toLowerCase(Locale.ROOT));
        button.add(icon.create(), new Span(title));
        return button;
    }

    private void closeChat() {
        if (chatSessionState.isPanelOpen()) {
            chatSessionState.setPanelOpen(false);
            applyChatPaneState(false);
        }
    }

    private static Button createPanelButton(VaadinIcon icon, String title, String id) {
        Button button = new Button(icon.create());
        button.setId(id);
        button.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        button.setTooltipText(title);
        button.setAriaLabel(title);
        return button;
    }

    /**
     * Shows the tabs of the section of a page and marks the page in the menu.
     */
    private void updateNavigation(Class<? extends Component> view, String userEmail) {
        if (!MenuSection.isSprintPage(view)) {
            currentSprintId = null; // the pages of a sprint report it themselves
        }
        currentView    = view;
        currentSection = MenuSection.of(view).orElse(null);
        updateTabs(userEmail);
        bottomLinks.forEach((section, link) -> {
            if (section == currentSection) {
                link.getElement().setAttribute("aria-current", "page");
            } else {
                link.getElement().removeAttribute("aria-current");
            }
        });
        refreshSideMenu();
    }

    /**
     * A page that shows one sprint has the tabs of this sprint, all other pages have the tabs of their section.
     */
    private void updateTabs(String userEmail) {
        List<MenuSection.Page> pages = currentSection == null ? List.of()
                : currentSprintId != null ? MenuSection.SPRINT_PAGES : currentSection.getPages();
        if (!pages.equals(tabPages) || !Objects.equals(userEmail, tabsUserEmail)) {
            tabPages      = pages;
            tabsUserEmail = userEmail;
            createTabs();
        }
        tabLinks.forEach((page, link) -> {
            if (page.view().equals(currentView)) {
                tabs.setSelectedTab((Tab) link.getParent().orElseThrow());
            }
        });
        updateSprintLinks();
    }

    private void createTabs() {
        tabLinks.clear();
        tabs.removeAll();
        tabs.setVisible(tabPages.size() > 1); // one tab offers no choice
        for (MenuSection.Page page : tabPages) {
            if (page.view() == InsightsView.class && !kassandraProperties.getUi().getLegacyPrototypePages().isEnabled()) {
                continue;
            }
            RouterLink link = currentSection == MenuSection.ABSENCES
                    ? new RouterLink(page.title(), page.view(), new RouteParameters("user-email", tabsUserEmail))
                    : new RouterLink(page.title(), page.view());
            link.setId(ID_TAB_BASE + page.route());
            tabLinks.put(page, link);
            tabs.add(new Tab(link));
        }
    }

    private void updateSprintLinks() {
        tabLinks.forEach((page, link) -> {
            if (MenuSection.isSprintPage(page.view())) {
                String parameter = page.view() == ActiveSprints.class ? "sprints" : "sprint";
                link.setQueryParameters(currentSprintId == null ? QueryParameters.empty()
                        : QueryParameters.of(parameter, currentSprintId.toString()));
            }
        });
        sideMenu.setCurrent(currentSection, currentSprintId);
    }

    /**
     * Shows the path to a page of one sprint.
     *
     * @param product    product of the sprint
     * @param version    version of the sprint
     * @param feature    feature of the sprint
     * @param sprint     the sprint
     * @param page       name of the page
     * @param view       the page
     * @param parameters the parameters that the page needs
     */
    public void showSprintPath(Product product, Version version, Feature feature, Sprint sprint, String page,
                               Class<? extends Component> view, Map<String, String> parameters) {
        Map<String, String> params = new LinkedHashMap<>();
        breadcrumbs.clear();
        breadcrumbs.addItem("Products (" + product.getName() + ")", ProductListView.class);
        params.put("product", product.getId().toString());
        breadcrumbs.addItem("Versions (" + version.getName() + ")", ProductListView.class, Map.copyOf(params));
        params.put("version", version.getId().toString());
        breadcrumbs.addItem("Features (" + feature.getName() + ")", ProductListView.class, Map.copyOf(params));
        params.put("feature", feature.getId().toString());
        breadcrumbs.addItem("Sprints (" + sprint.getName() + ")", SprintListView.class, Map.copyOf(params));
        breadcrumbs.addItem(page, view, parameters);
    }

    /**
     * Tells the menu which sprint the current page shows.
     *
     * @param sprintId the sprint, or {@code null} if the page shows none or several
     */
    public void setCurrentSprint(UUID sprintId) {
        currentSprintId = sprintId;
        updateTabs(tabsUserEmail);
    }

    /**
     * Shows the help button of the current page in the top bar.
     *
     * @param helpButton the button of the page
     */
    public void setHelpButton(Component helpButton) {
        helpSlot.removeAll();
        helpSlot.add(helpButton);
    }

    private void refreshSideMenu() {
        try {
            List<Sprint> sprints = sprintApi.getAll().stream()
                    .filter(sprint -> !DefaultEntitiesInitializer.BACKLOG_SPRINT_NAME.equals(sprint.getName())).toList();
            sprintTimeService.refreshTimes(sprints);
            sideMenu.setSprints(sprints, ParameterOptions.getLocalNow());
            sideMenu.setCount(MenuSection.SPRINTS, sprints.size());
            sideMenu.setCount(MenuSection.PRODUCTS, productApi.getAll().stream()
                    .filter(product -> !DefaultEntitiesInitializer.DEFAULT_NAME.equals(product.getName())).count());
        } catch (Exception e) {
            log.warn("Could not load the sprints for the side menu", e);
        }
        sideMenu.setCurrent(currentSection, currentSprintId);
    }

    private static List<MenuSection> visibleSections() {
        return Arrays.stream(MenuSection.values())
                .filter(section -> section != MenuSection.PEOPLE || SecurityUtils.isAdmin()).toList();
    }

    /**
     * Creates a theme toggle button and adds a listener to update the logo when theme changes
     *
     * @return the theme toggle button
     */
    private ThemeToggle createThemeToggle() {
        themeToggle = new ThemeToggle(themeSessionState);
        themeToggle.setId(ID_THEME_TOGGLE);
        return themeToggle;
    }

    private Component createUserMenu() {
        final String userEmail = SecurityUtils.getUserEmail();

        User userFromDb = null;
        // Try to get user from database to check for avatar
        if (!userEmail.equals(SecurityUtils.GUEST)) {
            try {
                userFromDb = userApi.getByEmail(userEmail).get();
            } catch (Exception e) {
                // User not found or error, will use default avatar
                userFromDb = null;
            }
        }
        final User user = userFromDb;

        // Create avatar component
        Component avatarComponent;
        if (user != null) {
            // User has a custom avatar image - use URL-based loading
            userAvatarImage = new Image();
            userAvatarImage.setWidth("24px");
            userAvatarImage.setHeight("24px");
            userAvatarImage.getStyle()
                    .set("border-radius", "4px")
                    .set("margin-right", "var(--lumo-space-s)")
                    .set("object-fit", "cover");

            // Use REST API endpoint for avatar with hash-based caching; theme-aware
            boolean isDark = UI.getCurrent().getElement().getThemeList().contains(Lumo.DARK);
            userAvatarImage.setSrc(user.getAvatarUrl(isDark));
            avatarComponent = userAvatarImage;
        } else {
            userAvatarImage = null;
            // Use default avatar
            var avatar = new Avatar(userEmail);
            avatar.addThemeVariants(AvatarVariant.LUMO_XSMALL);
            avatar.setColorIndex(5);
            avatarComponent = avatar;
        }

        MenuBar userMenu = new MenuBar();
        userMenu.addThemeVariants(MenuBarVariant.LUMO_TERTIARY_INLINE);
        userMenu.setId(ID_USER_MENU);
        userMenu.getElement().setAttribute("aria-label", "User menu for " + userEmail);
        var userMenuItem = userMenu.addItem(avatarComponent);
        styleVisibleUserMenuItem(userMenuItem);
        userMenuItem.add(user == null ? userEmail : user.getName());

        var availabilityItem = userMenuItem.getSubMenu().addItem("Manage Availability", e -> navigateToAvailability(userEmail));
        styleVisibleUserMenuItem(availabilityItem);
        availabilityItem.setId(ID_USER_MENU_AVAILABILITY);

        var locationItem = userMenuItem.getSubMenu().addItem("Manage Location", e -> navigateToLocation(userEmail));
        styleVisibleUserMenuItem(locationItem);
        locationItem.setId(ID_USER_MENU_LOCATION);

        var offDaysItem = userMenuItem.getSubMenu().addItem("Manage Off Days", e -> navigateToOffDays(userEmail));
        styleVisibleUserMenuItem(offDaysItem);
        offDaysItem.setId(ID_USER_MENU_OFF_DAYS);

        var workWeekItem = userMenuItem.getSubMenu().addItem("Manage Work Week", e -> navigateToUserWorkWeek(userEmail));
        styleVisibleUserMenuItem(workWeekItem);
        workWeekItem.setId(ID_USER_MENU_WORK_WEEK);

        var viewProfileItem = userMenuItem.getSubMenu().addItem("View Profile", e -> navigateToProfile(userEmail));
        styleVisibleUserMenuItem(viewProfileItem);
        viewProfileItem.setId(ID_USER_MENU_VIEW_PROFILE);

        // Add "Manage User Groups" and "Manage Users" menu items for admins only
        if (SecurityUtils.isAdmin()) {
            userMenuItem.getSubMenu().addSeparator();

            var identityProvidersItem = userMenuItem.getSubMenu().addItem("Identity Providers",
                    e -> UI.getCurrent().navigate(OidcProviderManagementView.class));
            styleVisibleUserMenuItem(identityProvidersItem);
            identityProvidersItem.setId(ID_USER_MENU_IDENTITY_PROVIDERS);

            var manageUserGroupsItem = userMenuItem.getSubMenu().addItem("Manage User Groups", e -> navigateToUserGroups());
            styleVisibleUserMenuItem(manageUserGroupsItem);
            manageUserGroupsItem.setId(ID_USER_MENU_MANAGE_USER_GROUPS);

            var manageUsersItem = userMenuItem.getSubMenu().addItem("Manage Users", e -> navigateToUsers());
            styleVisibleUserMenuItem(manageUsersItem);
            manageUsersItem.setId(ID_USER_MENU_MANAGE_USERS);

            var manageWorkWeeksItem = userMenuItem.getSubMenu().addItem("Manage Work Weeks", e -> navigateToWorkWeeks());
            styleVisibleUserMenuItem(manageWorkWeeksItem);
            manageWorkWeeksItem.setId(ID_USER_MENU_MANAGE_WORK_WEEKS);

            var manageSettingsItem = userMenuItem.getSubMenu().addItem("Manage Settings", e -> UI.getCurrent().navigate(ServerSettingsView.class));
            styleVisibleUserMenuItem(manageSettingsItem);
            manageSettingsItem.setId(ID_USER_MENU_MANAGE_SETTINGS);

            var kassandraItem = userMenuItem.getSubMenu().addItem("Kassandra", e -> UI.getCurrent().navigate(Kassandra.class));
            styleVisibleUserMenuItem(kassandraItem);
            kassandraItem.setId(ID_USER_MENU_KASSANDRA);

            var auditItem = userMenuItem.getSubMenu().addItem("Audit", e -> UI.getCurrent().navigate(AuditLogView.class));
            styleVisibleUserMenuItem(auditItem);
            auditItem.setId(ID_USER_MENU_AUDIT);
        }

        if (SecurityUtils.isAdmin()) {
            userMenuItem.getSubMenu().addSeparator();
        }

        var aboutItem = userMenuItem.getSubMenu().addItem("About", e -> UI.getCurrent().navigate(AboutView.class));
        styleVisibleUserMenuItem(aboutItem);
        aboutItem.setId(ID_USER_MENU_ABOUT);

        var logoutItem = userMenuItem.getSubMenu().addItem("Logout", e -> logout());
        styleVisibleUserMenuItem(logoutItem);
        logoutItem.setId(ID_USER_MENU_LOGOUT);

        return userMenu;
    }

    /**
     * Finds this layout from a routed view, including when an intermediate layout component is present.
     *
     * @param component routed view or one of its child components
     * @return the enclosing main layout, when attached
     */
    public static Optional<Component> findParent(Component component) {
        Component parent = component.getParent().orElse(null);
        while (parent != null) {
            if (parent instanceof MainLayout) {
                return Optional.of(parent);
            }
            parent = parent.getParent().orElse(null);
        }
        return Optional.empty();
    }

    private void logout() {
        // Redirect to Spring Security's /logout endpoint so that the full logout filter chain runs,
        // including OidcClientInitiatedLogoutSuccessHandler, which calls Keycloak's end_session_endpoint
        // and invalidates the OIDC session.  A plain SecurityContextLogoutHandler only clears the local
        // Spring session; the Keycloak session stays alive and the user would be silently re-authenticated
        // the moment they visit the login page again.
        getUI().ifPresent(ui -> ui.getPage().setLocation("/logout"));
    }

    private void navigateToAvailability(String userEmail) {
        getUI().ifPresent(ui -> ui.navigate("availability/" + userEmail));
    }

    private void navigateToLocation(String userEmail) {
        getUI().ifPresent(ui -> ui.navigate("location/" + userEmail));
    }

    private void navigateToOffDays(String userEmail) {
        getUI().ifPresent(ui -> ui.navigate("offday/" + userEmail));
    }

    private void navigateToProfile(String userEmail) {
        getUI().ifPresent(ui -> ui.navigate("profile/" + userEmail));
    }

    private void navigateToUserGroups() {
        getUI().ifPresent(ui -> ui.navigate("user-group-list"));
    }

    private void navigateToUserWorkWeek(String userEmail) {
        getUI().ifPresent(ui -> ui.navigate("user-work-week/" + userEmail));
    }

    private void navigateToUsers() {
        getUI().ifPresent(ui -> ui.navigate("user-list"));
    }

    private void navigateToWorkWeeks() {
        getUI().ifPresent(ui -> ui.navigate("work-week-list"));
    }

    private void openHistoryDrawer() {
        undoHistoryPanel.refresh();
        historyPane.getStyle().set("width", "35%").set("min-width", "420px").set("max-width", "560px");
        contentSplit.setSplitterPosition(65);
        historyPaneOpen = true;
        historyButton.addClassName(OPEN_PANEL);
        historyButton.getElement().setAttribute("aria-pressed", "true");
        closeChat();
    }

    /**
     * Invalidates the global planning history after a planning change.
     */
    public void refreshUndoRedoToolbar() {
        undoHistoryPanel.refresh();
        refreshSideMenu();
    }

    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        themeChangedRegistration = ComponentUtil.addListener(attachEvent.getUI(), ThemeChangedEvent.class, event -> {
            boolean dark = attachEvent.getUI().getElement().getThemeList().contains(Lumo.DARK);
            updateLogoBasedOnTheme(dark);
            updateUserAvatarBasedOnTheme(dark);
            if (historyPaneOpen) {
                undoHistoryPanel.refresh();
            }
        });
    }

    @Override
    protected void onDetach(DetachEvent detachEvent) {
        if (themeChangedRegistration != null) {
            themeChangedRegistration.remove();
            themeChangedRegistration = null;
        }
        super.onDetach(detachEvent);
    }

    private String resolveProductAvatarUrl(UUID productId) {
        Product product = activeProducts.get(productId);
        if (product == null) {
            return null;
        }
        return product.getAvatarUrl(UI.getCurrent().getElement().getThemeList().contains(Lumo.DARK));
    }

    private String resolveUserAvatarUrl(String email) {
        Optional<User> user = usersByEmail.get(email);
        return user == null ? null
                : user.map(value -> value.getAvatarUrl(UI.getCurrent().getElement().getThemeList().contains(Lumo.DARK)))
                .orElse(null);
    }

    /**
     * Sets the product whose history is controlled by the global undo/redo buttons.
     *
     * @param productId active product ID, or {@code null} when the current view has no product context
     */
    public void setActiveProductId(UUID productId) {
        setActiveProductIds(productId == null ? java.util.List.of() : java.util.List.of(productId));
    }

    /**
     * Sets the products whose histories are controlled by the global undo/redo buttons.
     *
     * @param productIds active product IDs, or an empty collection when the current view has no product context
     */
    public void setActiveProductIds(Collection<UUID> productIds) {
        activeProductIds.clear();
        activeProductIds.addAll(productIds);
        setHistoryProductIds(productIds);
        productIds.forEach(productId -> {
            if (activeProducts.containsKey(productId)) {
                return;
            }
            try {
                activeProducts.put(productId, productApi.getById(productId));
            } catch (Exception e) {
                log.warn("Could not load product avatar for planning history: {}", productId, e);
            }
        });
    }

    /**
     * Sets context describing the currently applied filters on the page.
     *
     * @param context active filter context, or {@code null} when no filters are applied
     */
    public void setFilterContext(String context) {
        filterContext = context;
        updateChatAgentContext();
    }

    /**
     * Sets the products included in global action history without changing the active view context.
     *
     * @param productIds product IDs whose history should be displayed
     */
    public void setHistoryProductIds(Collection<UUID> productIds) {
        historyProductIds.clear();
        historyProductIds.addAll(productIds);
    }

    /**
     * Sets additional context describing the content and selection on the current page.
     *
     * @param context page-specific context, or {@code null} to retain only the route context
     */
    public void setViewContext(String context) {
        viewContext = context;
        updateChatAgentContext();
    }

    /**
     * Places routed view content beside the collapsible global planning-history pane.
     *
     * @param content routed view content
     */
    @Override
    public void showRouterLayoutContent(HasElement content) {
        helpSlot.removeAll(); // the header of the new page brings its own help button
        Component target = content == null ? null
                : content.getElement().getComponent()
                .orElseThrow(() -> new IllegalArgumentException("AppLayout content must be a Component"));
        filterBar = target instanceof FilterablePage page ? page.getFilterBar() : null;
        if (target != null) {
            target.getElement().getClassList().add("page-content");
        }
        if (target instanceof ServerSettingsView) {
            contentHost.removeAll();
            contentHost.add(target);
            return;
        }
        contentSplit = new SplitLayout(target, historyPane);
        contentSplit.setOrientation(SplitLayout.Orientation.HORIZONTAL);
        contentSplit.setSizeFull();
        contentSplit.getStyle().set("position", "relative").set("z-index", "1");
        closeHistoryDrawer();
        contentHost.removeAll();
        contentHost.add(contentSplit);
    }

    /**
     * Opens the shared assistant without replacing its current conversation.
     */
    public void openChat() {
        chatSessionState.setPanelOpen(true);
        applyChatPaneState(true);
    }

    private void applyChatPaneState(boolean open) {
        chatPane.getStyle().set("width", open ? "35%" : "0")
                .set("min-width", open ? "280px" : "0")
                .set("opacity", open ? "1" : "0");
        chatSplit.setSplitterPosition(open ? 65 : 100);
        chatSplit.setClassName("chat-split-open", open);
        chatButton.setClassName(OPEN_PANEL, open);
        chatButton.getElement().setAttribute("aria-pressed", String.valueOf(open));
        if (open && historyPaneOpen) {
            closeHistoryDrawer();
        }
    }

    private void styleVisibleUserMenuItem(MenuItem menuItem) {
        menuItem.getElement().getStyle()
                .set("margin", "1px")
                .set("padding", "1px")
                .set("font-weight", "600")
                .set("border-radius", "4px");
    }

    private void toggleHistoryDrawer() {
        if (historyPaneOpen) {
            closeHistoryDrawer();
        } else {
            openHistoryDrawer();
        }
    }

    private void updateChatAgentContext() {
        StringBuilder context = new StringBuilder();
        appendContext(context, routeContext);
        // Raw URL parameters may describe navigation state rather than what is visible; a view-supplied context wins.
        if (viewContext == null || viewContext.isBlank()) {
            appendContext(context, routeParameterContext);
        }
        appendContext(context, viewContext);
        appendContext(context, filterContext);
        chatAgentPanel.setViewContext(context.length() == 0 ? null : context.toString());
    }

    private static void appendContext(StringBuilder target, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        if (target.length() > 0) {
            target.append(' ');
        }
        target.append(value);
    }

    /**
     * Updates the logo source based on the theme
     *
     * @param isDarkTheme true if dark theme is active, false otherwise
     */
    private void updateLogoBasedOnTheme(boolean isDarkTheme) {
        if (logoImage != null) {
            if (isDarkTheme) {
                logoImage.setSrc("images/logo-dark.svg");
            } else {
                logoImage.setSrc("images/logo.svg");
            }
        }
    }

    /**
     * Updates the user-menu avatar source to the light or dark variant after a theme toggle.
     * No-op when no user is logged in or the user has no custom avatar.
     *
     * @param isDarkTheme true if dark theme is now active, false otherwise
     */
    private void updateUserAvatarBasedOnTheme(boolean isDarkTheme) {
        if (userAvatarImage == null) {
            return;
        }
        final String userEmail = SecurityUtils.getUserEmail();
        if (userEmail.equals(SecurityUtils.GUEST)) {
            return;
        }
        try {
            userApi.getByEmail(userEmail).ifPresent(u -> userAvatarImage.setSrc(u.getAvatarUrl(isDarkTheme)));
        } catch (Exception e) {
            log.debug("Could not refresh user avatar after theme toggle: {}", e.getMessage());
        }
    }
}
