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

package de.bushnaq.abdalla.kassandra.ui.util.selenium;

import com.sun.jna.Native;
import com.sun.jna.Platform;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.win32.StdCallLibrary;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;

import java.util.List;

/**
 * Brings the browser in front of all other windows. A recording shows the screen, so another window would hide the browser.
 */
public final class BrowserWindow {
    private static final int GA_ROOT                = 2;
    private static final int KEEP_SIZE_AND_POSITION = 0x43;// SWP_NOSIZE | SWP_NOMOVE | SWP_SHOWWINDOW

    private BrowserWindow() {
    }

    /**
     * Windows does not let a program take the focus while somebody works in another window, but it may move its window to the top.
     *
     * @throws IllegalStateException if another window still hides the browser
     */
    public static void bringToFront(WebDriver driver) throws InterruptedException {
        if (!Platform.isWindows()) {
            return;
        }
        User32  user32 = Native.load("user32", User32.class);
        Pointer window = find(driver, user32);
        user32.SetWindowPos(window, Pointer.createConstant(-1), 0, 0, 0, 0, KEEP_SIZE_AND_POSITION);// always on top
        user32.SetWindowPos(window, Pointer.createConstant(-2), 0, 0, 0, 0, KEEP_SIZE_AND_POSITION);// normal again, but in front
        user32.SetForegroundWindow(window);
        Thread.sleep(500);
        int[] box = new int[4];
        user32.GetWindowRect(window, box);
        long    x   = (box[0] + box[2]) / 2;
        long    y   = (box[1] + box[3]) / 2;
        Pointer top = user32.GetAncestor(user32.WindowFromPoint(y << 32 | x & 0xFFFFFFFFL), GA_ROOT);
        if (!window.equals(top)) {
            throw new IllegalStateException("Another window hides the browser, so the recording would not show it.");
        }
    }

    /** Finds the window by a title that no other window has. */
    private static Pointer find(WebDriver driver, User32 user32) throws InterruptedException {
        JavascriptExecutor script = (JavascriptExecutor) driver;
        String             title  = driver.getTitle();
        String             marker = "Kassandra recording " + ProcessHandle.current().pid();
        script.executeScript("document.title = arguments[0];", marker);
        try {
            for (int attempt = 0; attempt < 20; attempt++) {
                for (String browser : List.of(" - Google Chrome", " - Google Chrome for Testing", " - Chromium")) {
                    Pointer window = user32.FindWindowW(null, new WString(marker + browser));
                    if (window != null) {
                        return window;
                    }
                }
                Thread.sleep(100);
            }
            throw new IllegalStateException("The window of the browser was not found.");
        } finally {
            script.executeScript("document.title = arguments[0];", title);
        }
    }

    private interface User32 extends StdCallLibrary {
        Pointer FindWindowW(WString className, WString title);

        Pointer GetAncestor(Pointer window, int flags);

        boolean GetWindowRect(Pointer window, int[] box);

        boolean SetForegroundWindow(Pointer window);

        boolean SetWindowPos(Pointer window, Pointer after, int x, int y, int width, int height, int flags);

        Pointer WindowFromPoint(long point);
    }
}
