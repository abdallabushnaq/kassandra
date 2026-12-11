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
import com.vaadin.flow.component.avatar.Avatar;
import com.vaadin.flow.component.avatar.AvatarVariant;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.contextmenu.MenuItem;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.menubar.MenuBar;
import com.vaadin.flow.component.menubar.MenuBarVariant;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.splitlayout.SplitLayout;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.Tabs;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.server.menu.MenuConfiguration;
import com.vaadin.flow.server.menu.MenuEntry;
import com.vaadin.flow.shared.Registration;
import com.vaadin.flow.spring.security.AuthenticationContext;
import com.vaadin.flow.theme.lumo.Lumo;
import de.bushnaq.abdalla.kassandra.ai.lmstudio.LmStudioService;
import de.bushnaq.abdalla.kassandra.ai.mcp.AiAssistantService;
import de.bushnaq.abdalla.kassandra.config.KassandraProperties;
import de.bushnaq.abdalla.kassandra.dto.Product;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.rest.api.ProductApi;
import de.bushnaq.abdalla.kassandra.rest.api.UndoRedoApi;
import de.bushnaq.abdalla.kassandra.rest.api.UserApi;
import de.bushnaq.abdalla.kassandra.security.SecurityUtils;
import de.bushnaq.abdalla.kassandra.service.ServerSettingsCatalogue.Keys;
import de.bushnaq.abdalla.kassandra.service.ServerSettingsService;
import de.bushnaq.abdalla.kassandra.ui.component.*;
import de.bushnaq.abdalla.kassandra.ui.view.AboutView;
import de.bushnaq.abdalla.kassandra.ui.view.AuditLogView;
import de.bushnaq.abdalla.kassandra.ui.view.OidcProviderManagementView;
import de.bushnaq.abdalla.kassandra.ui.view.ServerSettingsView;
import jakarta.annotation.security.RolesAllowed;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.*;

import static com.vaadin.flow.theme.lumo.LumoUtility.Margin;
import static com.vaadin.flow.theme.lumo.LumoUtility.Width;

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
    public static final String             ID_BREADCRUMBS                  = "main-layout-breadcrumbs";
    public static final String             ID_LOGO                         = "main-layout-logo";
    /**
     * Stable ID for the shared planning navigation.
     */
    public static final String             ID_NAVIGATION                   = "main-layout-navigation";
    public static final String             ID_TAB_BASE                     = "main-layout-tab-";
    //    public static final String           ID_TAB_USERS                 = "main-layout-tab-users";
    public static final String             ID_THEME_TOGGLE                 = "main-layout-theme-toggle";
    public static final String             ID_USER_MENU                    = "main-layout-user-menu";
    public static final String             ID_USER_MENU_ABOUT              = "main-layout-user-menu-about";
    public static final String             ID_USER_MENU_AUDIT              = "main-layout-user-menu-audit";
    public static final String             ID_USER_MENU_AVAILABILITY       = "main-layout-user-menu-availability";
    /**
     * Stable ID for the administrator's identity-provider menu entry.
     */
    public static final String             ID_USER_MENU_IDENTITY_PROVIDERS = "main-layout-user-menu-identity-providers";
    public static final String             ID_USER_MENU_LOCATION           = "main-layout-user-menu-location";
    public static final String             ID_USER_MENU_LOGOUT             = "main-layout-user-menu-logout";
    public static final String             ID_USER_MENU_MANAGE_SETTINGS    = "main-layout-user-menu-manage-settings";
    public static final String             ID_USER_MENU_MANAGE_USERS       = "main-layout-user-menu-manage-users";
    public static final String             ID_USER_MENU_MANAGE_USER_GROUPS = "main-layout-user-menu-manage-user-groups";
    public static final String             ID_USER_MENU_MANAGE_WORK_WEEKS  = "main-layout-user-menu-manage-work-weeks";
    public static final String             ID_USER_MENU_OFF_DAYS           = "main-layout-user-menu-off-days";
    public static final String             ID_USER_MENU_VIEW_PROFILE       = "main-layout-user-menu-view-profile";
    public static final String             ID_USER_MENU_WORK_WEEK          = "main-layout-user-menu-work-week";
    private final       Collection<UUID>   activeProductIds                = new LinkedHashSet<>();
    private final       Map<UUID, Product> activeProducts                  = new HashMap<>();
    AuthenticationContext authenticationContext;
    private final Div                         breadcrumbContainer;
    /** The persistent assistant panel shared by routed views. */
    @Getter
    private final ChatAgentPanel              chatAgentPanel;
    private final Div                         chatPane;
    private final SplitLayout                 chatSplit;
    private final Div                         contentHost;
    private final ChatPanelSessionState       chatSessionState;
    private Button                            chatButton;
    @Getter
    private final Breadcrumbs                 breadcrumbs               = new Breadcrumbs();
    private       SplitLayout                 contentSplit;
    private       Class<? extends Component>  currentViewClass;
    private       String                      darkHeaderBackgroundUrl;
    private       String                      filterContext;
    private       Button                      historyButton;
    private final Div                         historyPane;
    private       boolean                     historyPaneOpen;
    private final Collection<UUID>            historyProductIds         = new LinkedHashSet<>();
    private final KassandraProperties         kassandraProperties;
    private       String                      lightHeaderBackgroundUrl;
    private       Image                       logoImage;
    private final HorizontalLayout            navbarLayout;
    private final Div                         pageHeaderBackground;
    private final ProductApi                  productApi;
    private       String                      routeContext;
    private       String                      routeParameterContext;
    private final Map<Tab, String>            tabToPathMap              = new HashMap<>();
    private       Tabs                        tabs;
    private final ThemeSessionState           themeSessionState;
    private       Registration                themeChangedRegistration;
    private       ThemeToggle                 themeToggle;
    private final UndoHistoryPanel            undoHistoryPanel;
    private       boolean                     updatingTabFromNavigation = false;
    private final UserApi                     userApi;
    private       Image                       userAvatarImage;
    private       MenuBar                     userMenu;
    private final Map<String, Optional<User>> usersByEmail              = new HashMap<>();
    private       String                      viewContext;

    MainLayout(ProductApi productApi, UserApi userApi, ThemeSessionState themeSessionState, UndoRedoApi undoRedoApi,
               KassandraProperties kassandraProperties,
               ServerSettingsService serverSettingsService, AiAssistantService aiAssistantService,
               ChatPanelSessionState chatSessionState, LmStudioService lmStudioService) {
        this.authenticationContext = authenticationContext;
        this.productApi            = productApi;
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
        this.chatAgentPanel        = new ChatAgentPanel(aiAssistantService, userApi, chatSessionState, serverSettingsService, lmStudioService);
        this.chatAgentPanel.restoreOrStart("shared");
        this.chatPane = new Div(chatAgentPanel);
        this.chatPane.getStyle().set("height", "100%").set("overflow", "hidden").set("min-width", "0");
        this.contentHost = new Div();
        this.contentHost.setSizeFull();
        this.chatSplit = new SplitLayout(contentHost, chatPane);
        this.chatSplit.setSizeFull();
        setContent(chatSplit);
        UI.getCurrent().getPage().addJavaScript("/js/tooltips.js");
        setPrimarySection(Section.NAVBAR);
        addClassName("main-layout"); // scope CSS to this layout

        // Create main navigation bar components
        navbarLayout         = createNavBar();
        applyChatPaneState(chatSessionState.isPanelOpen());
        breadcrumbContainer  = createBreadcrumbs();
        pageHeaderBackground = createHeaderBackground();

        var navAndBreadcrumbs = new VerticalLayout();
        navAndBreadcrumbs.getElement().setAttribute("data-page-header", "true");
        navAndBreadcrumbs.setPadding(false);
        navAndBreadcrumbs.setSpacing(false);
        navAndBreadcrumbs.setMargin(false);
        navAndBreadcrumbs.getStyle()
                .set("position", "relative")
                .set("overflow", "visible")
                .set("background-color", "transparent");

        pageHeaderBackground.getStyle()
                .set("position", "absolute")
                .set("z-index", "0")
                .set("left", "0")
                .set("top", "0")
                .set("right", "0")
                .set("bottom", "0")
                .set("width", "100%")
                .set("pointer-events", "none")
                .set("border-radius", "0");

        navAndBreadcrumbs.add(pageHeaderBackground, navbarLayout, breadcrumbContainer);
        navAndBreadcrumbs.getStyle().set("position", "relative").set("z-index", "0");
        applyTopChromeAppearance();

        // Add the combined layout to the navbar area
        addToNavbar(true, navAndBreadcrumbs);
        // Remove margins from navbar layout and apply padding to the container instead
//        navAndBreadcrumbs.getStyle().set("padding-left", "var(--lumo-space-xs)");
//        navAndBreadcrumbs.getStyle().set("padding-right", "var(--lumo-space-xs)");
//        navAndBreadcrumbs.getStyle().set("padding-bottom", "var(--lumo-space-xs)");
        // Remove these lines that are causing the overflow
        this.getStyle().set("padding-left", "var(--lumo-space-xs)");
        this.getStyle().set("padding-right", "var(--lumo-space-xs)");
    }

    private void applyHeaderBackground() {
        if (pageHeaderBackground == null) {
            return;
        }
        boolean dark          = UI.getCurrent() != null && UI.getCurrent().getElement().getThemeList().contains(Lumo.DARK);
        String  backgroundUrl = dark ? darkHeaderBackgroundUrl : lightHeaderBackgroundUrl;
        log.info("Applying header background: theme={}, backgroundUrl={}, darkHeaderBackgroundUrl={}, lightHeaderBackgroundUrl={}",
                dark ? "dark" : "light", backgroundUrl, darkHeaderBackgroundUrl, lightHeaderBackgroundUrl);
        setHeaderTextColor(dark ? "dark" : "light");
        if (backgroundUrl == null || backgroundUrl.isBlank()) {
            pageHeaderBackground.setVisible(false);
            pageHeaderBackground.getStyle().remove("background-image");
            pageHeaderBackground.getStyle().remove("filter");
            applyTopChromeAppearance();
            return;
        }
        pageHeaderBackground.setVisible(true);
        String overlay = dark ? "" : "linear-gradient(rgba(255, 255, 255, 0.75), rgba(255, 255, 255, 0.75)), ";
        pageHeaderBackground.getStyle().set("background-image", overlay + "url('" + backgroundUrl + "')");
        pageHeaderBackground.getStyle().set("filter", dark ? "brightness(0.3) saturate(0.2)" : "brightness(0.7) saturate(0.2)");
        applyTopChromeAppearance();
    }

    private void applyTopChromeAppearance() {
        if (navbarLayout == null || breadcrumbContainer == null) {
            return;
        }
        boolean dark            = UI.getCurrent() != null && UI.getCurrent().getElement().getThemeList().contains(Lumo.DARK);
        boolean hasImage        = pageHeaderBackground.isVisible();
        String  glassColor      = dark ? "rgba(0, 0, 0, 50%)" : "rgba(255, 255, 255, 50%)";
        String  glassBackground = hasImage ? "var(--header-glass-background, " + glassColor + ")" : "transparent";
        String  chromeBackground = hasImage ? (dark ? "rgba(255, 255, 255, 0.2)" : "rgba(255, 255, 255, 0.4)") : "transparent";
        String  textColor       = dark ? "rgba(255, 255, 255, 0.96)" : "rgba(17, 17, 17, 0.92)";

        // apply background style to menu text
        for (int i = 0; i < tabs.getTabCount(); i++) {
            Tab tab = tabs.getTabAt(i);
            if (tab != null) {
                tab.getElement().getChild(0).getStyle().set("background-color", glassBackground);
            }
        }
        themeToggle.getStyle().set("background-color", glassBackground);
        historyButton.getStyle().set("background-color", glassBackground);
        userMenu.getStyle().set("background-color", glassBackground);
        if (hasImage) {
            userMenu.removeClassName("header-without-image");
        } else {
            userMenu.addClassName("header-without-image");
        }
        breadcrumbs.setBackgroundColor(glassBackground);
        breadcrumbs.getStyle().set("background-color", chromeBackground);

        navbarLayout.getStyle()
                .set("position", "relative")
                .set("z-index", "2")
                .set("background-color", chromeBackground)
//                .set("background-color", "var(--header-glass-background, " + glassBackground + ")")
//                .set("backdrop-filter", "blur(2px)")
                .set("border-radius", "0")
                .set("box-shadow", "none")
                .set("color", "var(--header-text-color, " + textColor + ")")
                .set("--lumo-body-text-color", "var(--header-text-color, " + textColor + ")")
                .set("--lumo-primary-text-color", "var(--header-text-color, " + textColor + ")")
                .set("--lumo-secondary-text-color", "var(--header-text-color, " + textColor + ")")
                .set("--lumo-contrast-color", "var(--header-text-color, " + textColor + ")")
                .set("--lumo-primary-contrast-color", "var(--header-text-color, " + textColor + ")");
        breadcrumbContainer.getStyle()
                .set("position", "relative")
                .set("z-index", "2")
//                .set("background-color", "var(--header-glass-background, " + glassBackground + ")")
//                .set("backdrop-filter", "blur(2px)")
                .set("border-radius", "0")
                .set("box-shadow", "none")
                .set("color", "var(--header-text-color, " + textColor + ")")
                .set("--lumo-body-text-color", "var(--header-text-color, " + textColor + ")")
                .set("--lumo-primary-text-color", "var(--header-text-color, " + textColor + ")")
                .set("--lumo-secondary-text-color", "var(--header-text-color, " + textColor + ")")
                .set("--lumo-contrast-color", "var(--header-text-color, " + textColor + ")")
                .set("--lumo-primary-contrast-color", "var(--header-text-color, " + textColor + ")");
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
        setHeaderBackgroundUrls(null, null);
        setBreadcrumbsVisible(true);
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
        final String pathToMatch = event.getLocation().getPath();
        updatingTabFromNavigation = true;
        try {
            tabToPathMap.forEach((tab, path) -> {
                if (("/" + pathToMatch).equals(path)) {
                    tabs.setSelectedTab(tab);
                }
            });
        } finally {
            updatingTabFromNavigation = false;
        }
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

    /**
     * Deselects all navigation tabs.
     * Called by views that do not correspond to a top-level menu entry (e.g. {@link de.bushnaq.abdalla.kassandra.ui.view.AboutView}).
     */
    public void clearTabSelection() {
        tabs.setSelectedTab(null);
    }

    private void closeHistoryDrawer() {
        historyPane.getStyle().set("width", "0").set("min-width", "0").set("max-width", "0");
        contentSplit.setSplitterPosition(100);
        historyPaneOpen = false;
    }

    private Div createBreadcrumbs() {
        breadcrumbs.setId(ID_BREADCRUMBS);
        Div breadcrumbContainer = new Div(breadcrumbs);
//        breadcrumbContainer.addClassNames(
//                Padding.Horizontal.MEDIUM,
//                Padding.Vertical.XSMALL,
//                Width.FULL
//        );
        breadcrumbContainer.addClassNames(Width.FULL);
        breadcrumbContainer.getStyle()
                .set("background-color", "transparent")
                .set("padding", "0")
                .set("margin", "0");
        return breadcrumbContainer;
    }

    private Div createHeaderBackground() {
        Div banner = new Div();
        banner.setId("main-layout-header-background");
        banner.addClassNames(Width.FULL);
        banner.getStyle()
                .set("background-repeat", "no-repeat")
                .set("background-position", "center")
                .set("background-size", "cover")
                .set("border-radius", "0")
                .set("overflow", "hidden")
                .set("box-sizing", "border-box")
                .set("display", "block");
        banner.setVisible(false);
        return banner;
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

    private HorizontalLayout createNavBar() {
        HorizontalLayout navbarLayout = new HorizontalLayout();
        navbarLayout.setWidthFull();
        navbarLayout.setJustifyContentMode(FlexComponent.JustifyContentMode.BETWEEN);
        navbarLayout.setAlignItems(FlexComponent.Alignment.CENTER);
        navbarLayout.addClassName("navbar-custom");

        // Add logo and app name to the left
        Image logoLayout = createLogo();

        // Add navigation tabs to the center
        tabs = createTabs();
        tabs.addClassNames(Margin.Horizontal.XSMALL);

        // Create theme toggle and register theme change listener
        ThemeToggle themeToggle = createThemeToggle();
        themeToggle.addThemeVariants(ButtonVariant.LUMO_SMALL);

        // Add user menu to the right
        Component userMenu = createUserMenu();

        historyButton = new Button(VaadinIcon.TIME_BACKWARD.create(), event -> toggleHistoryDrawer());
        historyButton.setId(ID_ACTION_HISTORY_BUTTON);
        historyButton.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        historyButton.setTooltipText("Undo history");
        historyButton.getStyle()
                .set("background-color", "transparent")
                .set("border-radius", "0")
                .set("box-shadow", "none")
                .set("backdrop-filter", "none");
        chatButton = new Button("AI", event -> {
            chatSessionState.setPanelOpen(!chatSessionState.isPanelOpen());
            applyChatPaneState(chatSessionState.isPanelOpen());
        });
        chatButton.setId(ID_AI_PANEL_BUTTON);
        chatButton.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        chatButton.setTooltipText("AI Assistant");
        navbarLayout.add(logoLayout, tabs, historyButton, chatButton, themeToggle, userMenu);
        navbarLayout.expand(tabs);
        return navbarLayout;
    }

    private Tab createTab(MenuEntry menuEntry) {
        Tab tab = new Tab();
        tab.getStyle().set("background-color", "transparent");

        if (menuEntry.icon() != null) {
            Icon icon = new Icon(menuEntry.icon());
            icon.setSize("var(--lumo-icon-size-xs)");
            icon.getStyle().setMarginRight("4px");

            Span label = new Span(menuEntry.title());
            label.getStyle()
                    .set("font-size", "var(--lumo-font-size-xs)")
                    .set("margin", "1px")
                    .set("padding", "1px")
                    .set("font-weight", "600")
                    .set("border-radius", "4px");

            HorizontalLayout tabLayout = new HorizontalLayout(icon, label);
            tabLayout.setId(ID_TAB_BASE + menuEntry.path().replaceFirst("^/", ""));
            tabLayout.setSpacing(false);
            tabLayout.setAlignItems(FlexComponent.Alignment.CENTER);

            tab.add(tabLayout);
        } else {
            Span label = new Span(menuEntry.title());
            label.setId(ID_TAB_BASE + menuEntry.path().replaceFirst("^/", ""));
            tab.add(label);
        }
//        tab.setId(menuEntry.title().substring(1));

        return tab;
    }

    private Tabs createTabs() {
        var tabs = new Tabs();
        tabs.setId(ID_NAVIGATION);
        tabs.setOrientation(Tabs.Orientation.HORIZONTAL);

        // Create tabs from menu configuration
        MenuConfiguration.getMenuEntries().stream().filter(this::isVisibleMenuEntry).forEach(entry -> {
            Tab tab = createTab(entry);
            tab.setId(entry.path());
            tabs.add(tab);
            tabToPathMap.put(tab, entry.path());
        });

        // Handle tab selection changes
        tabs.addSelectedChangeListener(event -> {
            if (updatingTabFromNavigation) {
                return; // triggered by beforeEnter — don't navigate again
            }
            Tab selectedTab = event.getSelectedTab();
            if (selectedTab != null) {
                String path = tabToPathMap.get(selectedTab);
                if (path != null) {
                    log.info("Navigating to path '{}' from tab '{}'", path, selectedTab.getId().orElse("unknown"));
                    getUI().ifPresent(ui -> ui.navigate(path));
                }
            }
        });

        return tabs;
    }

    /**
     * Creates a theme toggle button and adds a listener to update the logo when theme changes
     *
     * @return the theme toggle button
     */
    private ThemeToggle createThemeToggle() {
        themeToggle = new ThemeToggle(themeSessionState);
        themeToggle.setId(ID_THEME_TOGGLE);
        themeToggle.getStyle()
                .set("background-color", "transparent")
                .set("border-radius", "0")
                .set("box-shadow", "none")
                .set("backdrop-filter", "none");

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

        userMenu = new MenuBar();
        userMenu.addThemeVariants(MenuBarVariant.LUMO_TERTIARY_INLINE);
        userMenu.addClassNames(Margin.Right.MEDIUM);
        userMenu.setId(ID_USER_MENU);
        userMenu.getElement().setAttribute("aria-label", "User menu for " + userEmail);
        userMenu.getStyle()
                .set("background-color", "transparent")
                .set("box-shadow", "none")
                .set("backdrop-filter", "none")
                .set("padding", "1px")
                .set("border-radius", "6px")
                .set("font-weight", "600");

        var userMenuItem = userMenu.addItem(avatarComponent);
        styleVisibleUserMenuItem(userMenuItem);
        userMenuItem.add(userEmail);
//        userMenuItem.setId(ID_USER_MENU_ITEM);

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

    /**
     * Gets the tab ID constant for a given menu title.
     * This allows proper identification of tabs in UI tests.
     *
     * @param title the menu title
     * @return the tab ID constant, or null if not found
     */
    private String getTabIdForTitle(String title) {
        return ID_TAB_BASE + title.toLowerCase();
    }

    private boolean isVisibleMenuEntry(MenuEntry entry) {
        if (kassandraProperties.getUi().getLegacyPrototypePages().isEnabled()) {
            return true;
        }
        return !"/insights".equals(entry.path());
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
    }

    /**
     * Invalidates the global planning history after a planning change.
     */
    public void refreshUndoRedoToolbar() {
        undoHistoryPanel.refresh();
    }

    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        themeChangedRegistration = ComponentUtil.addListener(attachEvent.getUI(), ThemeChangedEvent.class, event -> {
            boolean dark = attachEvent.getUI().getElement().getThemeList().contains(Lumo.DARK);
            updateLogoBasedOnTheme(dark);
            updateUserAvatarBasedOnTheme(dark);
            applyHeaderBackground();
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
     * Shows or hides the breadcrumb bar below the main navigation.
     * Navigation restores the bar so every application view shows its current location.
     *
     * @param visible {@code true} to show the bar, {@code false} to hide it
     */
    public void setBreadcrumbsVisible(boolean visible) {
        if (breadcrumbContainer != null) {
            breadcrumbContainer.setVisible(visible);
        }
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
     * Sets the themed hero background shown directly below the breadcrumbs.
     *
     * @param lightUrl URL for the light theme image, or {@code null} to clear it
     * @param darkUrl  URL for the dark theme image, or {@code null} to clear it
     */
    public void setHeaderBackgroundUrls(String lightUrl, String darkUrl) {
        lightHeaderBackgroundUrl = lightUrl;
        darkHeaderBackgroundUrl  = darkUrl;
        applyHeaderBackground();
    }

    /**
     * Updates the logo and avatar to match the legacy image-based contrast calculation.
     *
     * @param contrastTheme the resolved header contrast theme
     * @deprecated Header contrast now follows the active application theme.
     */
    @ClientCallable
    @Deprecated
    public void setHeaderImageContrastTheme(String contrastTheme) {
        boolean isDarkTheme = "dark".equalsIgnoreCase(contrastTheme);
        updateLogoBasedOnTheme(isDarkTheme);
        updateUserAvatarBasedOnTheme(isDarkTheme);
    }

    private void setHeaderTextColor(String themeName) {
        for (Component component : Arrays.asList(navbarLayout, breadcrumbContainer, themeToggle, historyButton, userMenu)) {
            if (component != null) {
                var themes = component.getElement().getThemeList();
                themes.remove("light");
                themes.remove(Lumo.DARK);
                themes.add(themeName);
            }
        }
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
        Component target = content == null ? null
                : content.getElement().getComponent()
                .orElseThrow(() -> new IllegalArgumentException("AppLayout content must be a Component"));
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
        if (open) {
            chatButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        } else {
            chatButton.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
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
     * @deprecated Header contrast now follows the active application theme.
     */
    @Deprecated
    private void updateHeaderTextColorFromImage(String backgroundUrl) {
        if (getElement() == null || backgroundUrl == null || backgroundUrl.isBlank()) {
            return;
        }
        String script = """
                                                                const host = this;
                                                                const img = new Image();
                                                                img.crossOrigin = 'anonymous';
                                                                img.onload = function() {
                                                                  const canvas = document.createElement('canvas');
                                                                  const size = 24;
                                                                  canvas.width = size;
                                                                  canvas.height = size;
                                                                  const ctx = canvas.getContext('2d');
                                                                  ctx.drawImage(img, 0, 0, size, size);
                                                                  const data = ctx.getImageData(0, 0, size, size).data;
                                                                  let total = 0;
                                                                  let count = 0;
                                                                  for (let i = 0; i < data.length; i += 4) {
                                                                    total += data[i] * 0.299 + data[i + 1] * 0.587 + data[i + 2] * 0.114;
                                                                    count++;
                                                                  }
                                                                  const brightness = total / count;
                                                                  const isDarkHeader = brightness <= 160;
                                                                  const contrastTheme = isDarkHeader ? 'dark' : 'light';
                                                                  const panelColor = isDarkHeader ? 'rgba(15, 15, 15, 0.14)' : 'rgba(255, 255, 255, 0.18)';
                
                /*                                                  host.style.setProperty('--header-glass-background', panelColor);*/
                
                                                                  const themeTargets = [
                                                                    document.getElementById('main-layout-logo'),
                                                                    document.getElementById('main-layout-theme-toggle'),
                                                                    document.getElementById('main-layout-action-history-button'),
                                                                    document.getElementById('main-layout-user-menu'),
                                                                    document.getElementById('main-layout-breadcrumbs')
                
                                                                  ];
                
                                                                  themeTargets.forEach((element) => {
                                                                    if (!element) {
                                                                      return;
                                                                    }
                                                                    element.setAttribute('theme', contrastTheme);
                /*                                                    element.style.setProperty('background-color', 'transparent', 'important');*/
                /*                                                    element.style.setProperty('--header-glass-background', panelColor);*/
                                                                  });
                
                                                                  const tabs = host.querySelectorAll('vaadin-tab');
                                                                  tabs.forEach((element) => {
                                                                    element.setAttribute('theme', contrastTheme);
                                                                  });
                
                                                                  const logo = document.getElementById('main-layout-logo');
                                                                  if (logo) {
                                                                    logo.src = isDarkHeader ? '/ui/images/logo-dark.svg' : '/ui/images/logo.svg';
                                                                  }
                
                                                                  if (host.$server && host.$server.setHeaderImageContrastTheme) {
                                                                    host.$server.setHeaderImageContrastTheme(contrastTheme);
                                                                  }
                
                                                                  console.log('header image brightness', {
                                                                    url: $0,
                                                                    brightness,
                                                                    threshold: 160,
                                                                    isDarkHeader,
                                                                    contrastTheme,
                                                                    panelColor,
                                                                    bodyTheme: document.body.getAttribute('theme') || document.documentElement.getAttribute('theme'),
                                                                    host: host.tagName
                                                                  });
                                                                };
                                                                img.onerror = function(event) {
                                                                  console.warn('header image failed to load', { url: $0, event });
                                                                };
                                                                img.src = $0;
                """;
        getElement().executeJs(script, backgroundUrl);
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
