/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.ui.component;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Tag;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.dependency.JsModule;
import com.vaadin.flow.component.dependency.NpmPackage;
import com.vaadin.flow.component.markdown.Markdown;
import lombok.Getter;

/**
 * Displays assistant Markdown and renders Mermaid diagrams after streaming.
 */
@Tag("kassandra-chat-markdown")
@JsModule("./help/chat-markdown.ts")
@CssImport("./help/chat-markdown.css")
@NpmPackage(value = "mermaid", version = "12.1.0")
public class ChatMarkdown extends Component {
    /**
     * The Markdown component retains the assistant response selector.
     */
    @Getter
    private final Markdown markdown;

    /**
     * Creates an assistant response.
     *
     * @param content   initial Markdown content
     * @param streaming whether the response is still streaming
     */
    public ChatMarkdown(String content, boolean streaming) {
        markdown = new Markdown(content);
        markdown.setLineBreaks(true);
        markdown.getStyle().set("overflow-x", "auto").set("overflow-wrap", "anywhere");
        if (streaming) {
            getElement().setAttribute("streaming", true);
        }
        getElement().appendChild(markdown.getElement());
    }

    /**
     * Enables diagram rendering once the streamed response is complete.
     */
    public void finishStreaming() {
        getElement().removeAttribute("streaming");
    }
}
