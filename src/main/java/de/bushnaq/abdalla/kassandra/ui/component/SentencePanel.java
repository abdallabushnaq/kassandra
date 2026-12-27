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

package de.bushnaq.abdalla.kassandra.ui.component;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import de.bushnaq.abdalla.kassandra.ai.insights.SentenceWriter;
import de.bushnaq.abdalla.kassandra.service.insights.SprintSentence;
import de.bushnaq.abdalla.kassandra.ui.MainLayout;

import java.util.Collection;
import java.util.Optional;

/**
 * Shows the most important fact in one sentence. The reasons open with a click.
 */
public class SentencePanel extends Div {
    /** Identifier of the button that opens the agent. */
    public static final String ID_ASK     = "sentence-ask-button";
    public static final String ID_PANEL   = "sentence-panel";
    public static final String ID_REASONS = "sentence-reasons";
    public static final String ID_TEXT    = "sentence-text";
    /** Says who wrote the sentence. */
    public static final String ID_SOURCE  = "sentence-source";

    /**
     * Creates a panel with a sentence that was written earlier and does not change.
     *
     * @param text   the sentence
     * @param source when it was written
     */
    public SentencePanel(String text, String source) {
        setId(ID_PANEL);
        addClassName("sentence-panel");
        Paragraph sentence = new Paragraph(text);
        sentence.setId(ID_TEXT);
        sentence.addClassName("sentence-text");
        Div written = new Div(source);
        written.setId(ID_SOURCE);
        written.addClassName("sentence-soft");
        add(sentence, written);
    }

    /**
     * Creates the panel.
     *
     * @param sentence calculated sentence with its reasons
     * @param subject  name of the sprint in the sentence, or empty if it names none
     * @param people   names that a sentence of the AI must not contain
     * @param writer   lets the AI write the sentence
     */
    public SentencePanel(SprintSentence sentence, String subject, Collection<String> people, SentenceWriter writer) {
        setId(ID_PANEL);
        addClassName("sentence-panel");
        // Without a name in it, a sentence of the AI could not be checked
        Optional<String> written = subject.isEmpty() ? Optional.empty() : writer.find(sentence.text(), subject, people);
        Paragraph        text    = new Paragraph(written.orElse(sentence.text()));
        text.setId(ID_TEXT);
        text.addClassName("sentence-text");
        add(text);

        if (!sentence.reasons().isEmpty()) {
            Div reasons = new Div();
            reasons.addClassName("sentence-reasons");
            for (SprintSentence.Reason reason : sentence.reasons()) {
                Div title = new Div(reason.title());
                title.addClassName("sentence-reason-title");
                Div more = new Div(reason.text());
                more.addClassName("sentence-soft");
                reasons.add(new Div(title, more));
            }
            Details details = new Details("Why?", reasons);
            details.setId(ID_REASONS);
            add(details);
        }

        Div source = new Div(written.isPresent() ? "The AI wrote this sentence. Kassandra calculated the numbers."
                : "Kassandra calculated this from the plan and the logged work.");
        source.setId(ID_SOURCE);
        source.addClassName("sentence-soft");
        Button ask = new Button(subject.isEmpty() ? "Ask the agent" : "Ask about " + subject,
                event -> MainLayout.findParent(this).filter(MainLayout.class::isInstance).map(MainLayout.class::cast).ifPresent(MainLayout::openChat));
        ask.setId(ID_ASK);
        ask.addThemeVariants(ButtonVariant.LUMO_SMALL);
        Div footer = new Div(source, ask);
        footer.addClassName("sentence-footer");
        add(footer);
    }
}
