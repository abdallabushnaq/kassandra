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

type Mermaid = typeof import('mermaid')['default'];
let mermaidPromise: Promise<Mermaid> | undefined;
let renderQueue: Promise<void> = Promise.resolve();
let diagramId = 0;

export function renderMermaid(
    source: string,
    dark: boolean,
    isCurrent: () => boolean,
    untrusted = false,
): Promise<string | undefined> {
    const result = renderQueue.then(async () => {
        if (!isCurrent()) return undefined;
        // Model output must not override site security or inject Mermaid configuration.
        if (untrusted && (/%%\s*\{/.test(source) || /^\s*---(?:\s*\r?\n|$)/.test(source))) {
            throw new Error('Mermaid configuration directives are not supported in assistant replies');
        }
        if (!mermaidPromise) {
            mermaidPromise = import('mermaid').then((module) => module.default);
        }
        const mermaid = await mermaidPromise;
        if (!isCurrent()) return undefined;
        mermaid.initialize({
            startOnLoad: false,
            securityLevel: 'strict',
            theme: dark ? 'dark' : 'default',
            suppressErrorRendering: true,
            flowchart: {htmlLabels: false},
            ...(untrusted ? {htmlLabels: false} : {}),
        });
        const id = `kassandra-mermaid-${++diagramId}`;
        try {
            const {svg} = await mermaid.render(id, source);
            return isCurrent() ? svg : undefined;
        } finally {
            document.getElementById(`d${id}`)?.remove();
        }
    });
    // A malformed diagram must not prevent later diagrams from rendering.
    renderQueue = result.then(() => undefined, () => undefined);
    return result;
}
