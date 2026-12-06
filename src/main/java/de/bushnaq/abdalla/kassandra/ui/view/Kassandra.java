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

import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.*;
import com.vaadin.flow.theme.lumo.LumoUtility;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.ChatAgentPanel;
import de.bushnaq.abdalla.kassandra.ui.component.HelpDrawer;
import de.bushnaq.abdalla.kassandra.ui.component.SmartHeader;
import jakarta.annotation.security.RolesAllowed;
import lombok.extern.slf4j.Slf4j;

/**
 * AI Assistant View - Admin interface for interacting with the AI assistant
 */
@Route(value = "kassandra", layout = MainLayout.class)
@PageTitle("Kassandra")
@Menu(order = 10, icon = "vaadin:brain", title = "Kassandra")
@RolesAllowed("ADMIN")
@Slf4j
public class Kassandra extends VerticalLayout implements AfterNavigationObserver {
    /** Identifier of the page help button. */
    public static final String HELP_BUTTON_ID = "kassandra-help-button";

    // Re-exported for backwards compatibility with tests that reference Kassandra.AI_*
    public static final  String                AI_CLEAR_BUTTON  = ChatAgentPanel.AI_CLEAR_BUTTON;
    public static final  String                AI_LAST_RESPONSE = ChatAgentPanel.AI_LAST_RESPONSE;
    public static final  String                AI_QUERY_INPUT   = ChatAgentPanel.AI_QUERY_INPUT;
    public static final  String                AI_RESPONSE_AREA = ChatAgentPanel.AI_RESPONSE_AREA;
    public static final  String                AI_SUBMIT_BUTTON = ChatAgentPanel.AI_SUBMIT_BUTTON;
    public static final  String                AI_VIEW_TITLE    = "ai-view-title";

    public Kassandra() {
        setSizeFull();
        setPadding(false);
        setSpacing(false);
        addClassNames(LumoUtility.Background.BASE);

        HelpDrawer helpDrawer = new HelpDrawer("Kassandra", "help/kassandra.md", true);
        SmartHeader header = new SmartHeader("Kassandra", AI_VIEW_TITLE, VaadinIcon.LIGHTBULB.create());
        header.setHelpButton(helpDrawer.createToggleButton(HELP_BUTTON_ID));
        add(header, helpDrawer);

        // The global assistant is hosted by MainLayout.
        HorizontalLayout mainContent = new HorizontalLayout();
        mainContent.setSizeFull();
        mainContent.setSpacing(false);
        mainContent.setPadding(false);
        mainContent.setMinHeight("0");

        // Left panel - placeholder for future audit log
        VerticalLayout leftPanel = new VerticalLayout();
        leftPanel.setWidthFull();
        leftPanel.setHeightFull();
        leftPanel.setPadding(false);
        leftPanel.setSpacing(false);
        leftPanel.getStyle().set("padding", "4px");
        leftPanel.addClassNames(LumoUtility.Background.CONTRAST_5);

        H3 placeholderTitle = new H3("Audit Log");
        placeholderTitle.addClassNames(LumoUtility.TextColor.SECONDARY, LumoUtility.FontSize.SMALL);
        placeholderTitle.getStyle().set("margin", "0");
        Paragraph placeholder = new Paragraph("Audit log will be displayed here.");
        placeholder.addClassNames(LumoUtility.TextColor.SECONDARY, LumoUtility.FontSize.XSMALL);
        placeholder.getStyle().set("margin", "0");
        leftPanel.add(placeholderTitle, placeholder);

        mainContent.add(leftPanel);
        add(mainContent);
        expand(mainContent);
    }

    @Override
    public void afterNavigation(AfterNavigationEvent event) {
        MainLayout.findParent(this)
                .ifPresent(component -> {
                    if (component instanceof MainLayout mainLayout) {
                        mainLayout.openChat();
                        mainLayout.getBreadcrumbs().clear();
                        mainLayout.getBreadcrumbs().addItem("Kassandra", Kassandra.class);
                    }
                });

    }
}
