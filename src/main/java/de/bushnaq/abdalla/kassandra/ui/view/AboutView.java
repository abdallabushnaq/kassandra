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

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.html.*;
import com.vaadin.flow.router.AfterNavigationEvent;
import com.vaadin.flow.router.AfterNavigationObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.shared.Registration;
import com.vaadin.flow.theme.lumo.Lumo;
import de.bushnaq.abdalla.kassandra.report.dao.ETheme;
import de.bushnaq.abdalla.kassandra.service.AboutBoxService;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;
import de.bushnaq.abdalla.kassandra.ui.component.HelpDrawer;
import de.bushnaq.abdalla.kassandra.ui.component.SmartHeader;
import de.bushnaq.abdalla.kassandra.ui.component.ThemeChangedEvent;
import de.bushnaq.abdalla.kassandra.ui.util.VaadinUtil;
import jakarta.annotation.security.PermitAll;

import java.time.Year;

@Route(value = AboutView.ROUTE, layout = MainLayout.class)
@PageTitle("About Kassandra")
@PermitAll
public class AboutView extends Main {
    /** Identifier of the page help button. */
    public static final String HELP_BUTTON_ID = "about-help-button";

    /**
     * Vaadin component ID for the page title.
     */
    public static final String ABOUT_PAGE_TITLE = "about-page-title";
    /**
     * Vaadin component ID for this view.
     */
    public static final String ABOUT_VIEW       = "about-view";
    /**
     * Identifier of the Apache license link.
     */
    public static final String LICENSE_LINK_ID = "about-license-link";
    /**
     * Identifier of the project repository link.
     */
    public static final String GITHUB_LINK_ID = "about-github-link";

    /**
     * Route path constant.
     */
    public static final String ROUTE = "about";

    private final AboutBoxService aboutBoxService;
    private final Image           bannerImage = new Image();
    private final Span            loadingText = new Span("Generating image…");
    private       int             imageRequest;
    private       Registration    themeChangedRegistration;

    /**
     * Constructs the About view; its themed image is loaded asynchronously on attach.
     *
     * @param aboutBoxService service that provides the cached SD image and version string
     */
    AboutView(AboutBoxService aboutBoxService) {
        this.aboutBoxService = aboutBoxService;
        setId(ABOUT_VIEW);

        addClassNames("list-page", "about-page");
        loadingText.addClassName("personal-soft");
        // Hidden until the background thread delivers the picture
        bannerImage.addClassName("about-picture");
        bannerImage.setAlt("");
        bannerImage.setVisible(false);

        int    startYear = 2025;
        int    endYear   = Year.now().getValue();
        Span   version   = new Span("Version " + aboutBoxService.getVersion());
        Span   copyright = new Span("© " + startYear + (startYear == endYear ? "" : "–" + endYear) + " Abdalla Bushnaq");
        Anchor licenseLink = new Anchor("https://www.apache.org/licenses/LICENSE-2.0", "Apache License 2.0");
        licenseLink.setId(LICENSE_LINK_ID);
        licenseLink.setTarget("_blank");
        Anchor githubLink = new Anchor("https://github.com/abdallabushnaq/kassandra", "GitHub");
        githubLink.setId(GITHUB_LINK_ID);
        githubLink.setTarget("_blank");
        Div facts = new Div(version, copyright, licenseLink, githubLink);
        facts.addClassName("about-facts");
        Div center = new Div(loadingText, bannerImage, facts);
        center.addClassName("about-content");

        HelpDrawer helpDrawer = new HelpDrawer("About", "help/about.md", true);
        SmartHeader header = new SmartHeader("Kassandra", ABOUT_PAGE_TITLE, null);
        header.setHelpButton(helpDrawer.createToggleButton(HELP_BUTTON_ID));
        add(header, center, helpDrawer);
    }

    private void loadImage(UI ui, ETheme theme) {
        int request = ++imageRequest;
        loadingText.setVisible(true);
        bannerImage.setVisible(false);
        new Thread(() -> {
            byte[] imageBytes = aboutBoxService.getOrGenerateImage(theme);
            ui.accessLater(() -> {
                // A theme change or navigation may have superseded this background load.
                if (!isAttached() || request != imageRequest) {
                    return;
                }
                loadingText.setVisible(false);
                String imageUrl = VaadinUtil.dataUriFromBytes(imageBytes);
                if (imageUrl != null) {
                    bannerImage.setSrc(imageUrl);
                    bannerImage.setVisible(true);
                }
                ui.push();
            }, null).run();
        }, "about-view-image-loader").start();
    }

    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        UI ui = attachEvent.getUI();
        themeChangedRegistration = ComponentUtil.addListener(ui, ThemeChangedEvent.class,
                event -> loadImage(ui, event.getNewTheme()));
        loadImage(ui, ui.getElement().getThemeList().contains(Lumo.DARK) ? ETheme.dark : ETheme.light);
    }

    @Override
    protected void onDetach(DetachEvent detachEvent) {
        if (themeChangedRegistration != null) {
            themeChangedRegistration.remove();
            themeChangedRegistration = null;
        }
        imageRequest++;
        super.onDetach(detachEvent);
    }

}
