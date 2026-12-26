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

package de.bushnaq.abdalla.kassandra.ui.view.util;

import org.openqa.selenium.By;
import de.bushnaq.abdalla.kassandra.ui.util.selenium.HumanizedSeleniumHandler;
import lombok.Getter;

import java.time.format.DateTimeFormatter;

import static org.junit.jupiter.api.Assertions.assertNotNull;

public abstract class AbstractViewTester {

    protected final DateTimeFormatter        dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    @Getter
    protected final int                      port;
    protected final HumanizedSeleniumHandler seleniumHandler;

    public AbstractViewTester(HumanizedSeleniumHandler seleniumHandler, int port) {
        this.seleniumHandler = seleniumHandler;
        this.port            = port;
    }

    protected void closeConfirmDialog(String button, String waitForElementId) {
        seleniumHandler.closeDialog(button);
        seleniumHandler.waitForElementToBeClickable(waitForElementId);
    }

    /**
     * Opens the menu at the end of a row and clicks one of its entries.
     *
     * @param menuPrefix  prefix of the button that opens the menu
     * @param entryPrefix prefix of the entry
     * @param rowName     name of the row
     */
    public void clickInRowMenu(String menuPrefix, String entryPrefix, String rowName) {
        seleniumHandler.click(menuPrefix + rowName);
        seleniumHandler.click(entryPrefix + rowName);
    }

    /**
     * Opens a row of a table with levels. An open row and a row without children stay as they are.
     *
     * @param namePrefix prefix of the name in the row
     * @param rowName    name of the row
     */
    public void expandRow(String namePrefix, String rowName) {
        seleniumHandler.waitForElementToBeClickable(namePrefix + rowName);
        if (Boolean.TRUE.equals(seleniumHandler.executeJavaScript(
                "const toggle = document.getElementById(arguments[0]).closest('vaadin-grid-tree-toggle'); return !toggle.expanded && !toggle.leaf;",
                namePrefix + rowName))) {
            seleniumHandler.click(namePrefix + rowName);
            seleniumHandler.waitUntil(driver -> Boolean.TRUE.equals(seleniumHandler.executeJavaScript(
                    "return document.getElementById(arguments[0]).closest('vaadin-grid-tree-toggle').expanded;", namePrefix + rowName)));
        }
    }

    /**
     * Checks that a row cannot be deleted: the entry in its menu is disabled.
     *
     * @param menuPrefix   prefix of the button that opens the menu
     * @param deletePrefix prefix of the entry
     * @param rowName      name of the row
     */
    public void verifyCannotDelete(String menuPrefix, String deletePrefix, String rowName) {
        seleniumHandler.click(menuPrefix + rowName);
        By delete = By.id(deletePrefix + rowName);
        seleniumHandler.waitForElementToBeVisible(delete);
        assertNotNull(seleniumHandler.findElement(delete).getAttribute("disabled"), "Delete must be disabled for " + rowName);
        seleniumHandler.closePopover(deletePrefix + rowName);
    }
}
