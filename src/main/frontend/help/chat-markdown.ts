/*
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
 */

import {renderMermaid} from './mermaid-renderer.js';

class ChatMarkdownElement extends HTMLElement {
    private readonly sources = new Map<HTMLElement, string>();
    private contentObserver?: MutationObserver;
    private themeObserver?: MutationObserver;
    private generation = 0;
    private dark = false;
    private discoveryPending = false;

    static get observedAttributes(): string[] {
        return ['streaming'];
    }

    connectedCallback(): void {
        this.dark = this.isDark();
        this.contentObserver = new MutationObserver(() => this.scheduleDiscovery());
        this.contentObserver.observe(this, {childList: true, characterData: true, subtree: true});
        this.themeObserver = new MutationObserver(() => {
            const dark = this.isDark();
            if (dark !== this.dark) {
                this.dark = dark;
                this.renderDiagrams();
            }
        });
        this.themeObserver.observe(document.documentElement, {attributes: true, attributeFilter: ['theme']});
        this.themeObserver.observe(document.body, {attributes: true, attributeFilter: ['theme']});
        this.scheduleDiscovery();
        if (this.sources.size > 0) this.renderDiagrams();
    }

    disconnectedCallback(): void {
        this.contentObserver?.disconnect();
        this.themeObserver?.disconnect();
        this.generation++;
    }

    attributeChangedCallback(): void {
        if (this.hasAttribute('streaming')) {
            this.generation++;
            this.sources.clear();
        } else if (this.isConnected) {
            this.scheduleDiscovery();
        }
    }

    private isDark(): boolean {
        return document.body.matches('[theme~="dark"]') || document.documentElement.matches('[theme~="dark"]');
    }

    private scheduleDiscovery(): void {
        if (this.discoveryPending || this.hasAttribute('streaming')) return;
        this.discoveryPending = true;
        const markdown = this.querySelector<HTMLElement & { updateComplete?: Promise<unknown> }>('vaadin-markdown');
        void Promise.resolve(markdown?.updateComplete).then(() => {
            this.discoveryPending = false;
            if (this.isConnected) this.discoverDiagrams();
        });
    }

    private discoverDiagrams(): void {
        if (this.hasAttribute('streaming')) return;
        let changed = false;
        this.querySelectorAll<HTMLElement>('vaadin-markdown pre > code.language-mermaid').forEach((code) => {
            const pre = code.parentElement;
            const source = code.textContent || '';
            if (pre && this.sources.get(pre) !== source) {
                this.sources.set(pre, source);
                pre.classList.add('chat-diagram');
                changed = true;
            }
        });
        this.sources.forEach((_source, element) => {
            const code = element.querySelector(':scope > code');
            if (!this.contains(element) || (code && !code.matches('.language-mermaid, .chat-diagram-source'))) {
                this.sources.delete(element);
                changed = true;
            }
        });
        if (changed) this.renderDiagrams();
    }

    private renderDiagrams(): void {
        const generation = ++this.generation;
        if (this.hasAttribute('streaming')) return;
        const dark = this.dark;
        for (const [element, source] of this.sources) {
            const isCurrent = () => {
                const code = element.querySelector(':scope > code');
                return this.isConnected && generation === this.generation && this.contains(element)
                    && (!code || code.classList.contains('chat-diagram-source')
                        || (code.classList.contains('language-mermaid') && code.textContent === source));
            };
            void renderMermaid(source, dark, isCurrent, true).then((svg) => {
                if (svg === undefined || !isCurrent()) return;
                element.innerHTML = svg;
                element.classList.add('chat-diagram');
                element.classList.remove('chat-diagram-error');
                element.removeAttribute('role');
            }).catch((error: unknown) => {
                console.error('Unable to render assistant diagram', error);
                if (!isCurrent()) return;
                const notice = document.createElement('span');
                notice.textContent = 'This diagram could not be displayed. Source:\n';
                const code = document.createElement('code');
                code.classList.add('chat-diagram-source');
                code.textContent = source;
                element.replaceChildren(notice, code);
                element.classList.add('chat-diagram');
                element.classList.add('chat-diagram-error');
                element.setAttribute('role', 'alert');
            });
        }
    }
}

customElements.define('kassandra-chat-markdown', ChatMarkdownElement);
