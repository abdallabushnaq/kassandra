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

import type {Loader} from 'vega';
import type {TopLevelSpec} from 'vega-lite';

function assertSelfContained(value: unknown): void {
  if (typeof value === 'string' && /url\s*\(/i.test(value)) {
    throw new Error('Help diagrams cannot use URLs, links, or image marks.');
  } else if (Array.isArray(value)) {
    value.forEach(assertSelfContained);
  } else if (value !== null && typeof value === 'object') {
    for (const [key, child] of Object.entries(value)) {
      if (key === 'url' || key === 'href' ||
          (key === 'mark' && (child === 'image' ||
            (child !== null && typeof child === 'object' && 'type' in child && child.type === 'image')))) {
        throw new Error('Help diagrams cannot use URLs, links, or image marks.');
      }
      assertSelfContained(child);
    }
  }
}

export async function renderVegaLite(source: string, dark: boolean): Promise<{svg: string; description: string}> {
  const spec: TopLevelSpec = JSON.parse(source);
  const title = typeof spec?.title === 'string' ? spec.title :
      spec?.title && typeof spec.title === 'object' && 'text' in spec.title ? spec.title.text : null;
  if (!spec || typeof spec !== 'object' || Array.isArray(spec) ||
      typeof spec.description !== 'string' || !spec.description.trim() ||
      !(typeof title === 'string' && title.trim()) &&
      !(Array.isArray(title) && title.some((line) => typeof line === 'string' && line.trim()))) {
    throw new Error('A Vega-Lite help diagram requires a title and description.');
  }
  assertSelfContained(spec);

  const [vega, vegaLite] = await Promise.all([import('vega'), import('vega-lite')]);
  const text = dark ? '#e6edf3' : '#263746';
  const grid = dark ? '#44515d' : '#dfe6eb';
  const {spec: compiled} = vegaLite.compile(spec, {
    config: {
      background: 'transparent',
      axis: {labelColor: text, titleColor: text, domainColor: text, tickColor: text, gridColor: grid},
      legend: {labelColor: text, titleColor: text},
      title: {color: text, subtitleColor: text},
      text: {color: text},
    },
  });
  let blocked = false;
  const rejectResource = async (): Promise<never> => {
    blocked = true;
    throw new Error('External resources are not allowed in help diagrams.');
  };
  const loader: Loader = {
    load: rejectResource,
    sanitize: rejectResource,
    http: rejectResource,
    file: rejectResource,
  };
  const view = new vega.View(vega.parse(compiled), {renderer: 'none', loader});
  try {
    const svg = await view.toSVG();
    if (blocked) {
      throw new Error('External resources are not allowed in help diagrams.');
    }
    return {svg, description: spec.description};
  } finally {
    view.finalize();
  }
}
