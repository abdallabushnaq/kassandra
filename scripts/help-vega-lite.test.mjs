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

import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import test from 'node:test';
import {renderVegaLite} from '../src/main/frontend/help/help-vega-lite.ts';

const markdown = await readFile(new URL('../src/main/resources/help/quality-board.md', import.meta.url), 'utf8');
const source = markdown.match(/```vega-lite\s*\n([\s\S]*?)\n```/)?.[1];
assert.ok(source, 'Quality Board help must contain a Vega-Lite diagram');

test('renders all calculated Quality Board values in both themes', async () => {
  for (const dark of [false, true]) {
    const {svg, description} = await renderVegaLite(source, dark);
    assert.match(svg, /<svg/);
    assert.match(description, /eight Quality Board values/);
    for (const text of [
      'Current effort delay: 1 pd',
      'Current schedule delay: 1.25 days',
      'Extrapolated schedule delay: 3 days',
      'Effort estimate: 10 pd',
      'Extrapolated release: day 13',
      'Effort spent: 4 pd',
      'Remaining effort estimate: 6 pd',
      'Expected progress: 50%',
      'Planned end',
    ]) {
      assert.ok(svg.includes(text), text);
    }
    assert.ok(svg.includes(dark ? '#e6edf3' : '#263746'), 'theme text color');
  }
});

test('recalculates the example when the input values change', async () => {
  const spec = JSON.parse(source);
  spec.params.find((param) => param.name === 'spent').value = 5;
  const {svg} = await renderVegaLite(JSON.stringify(spec), false);
  for (const text of ['Current effort delay: 0 pd', 'Current schedule delay: 0 days',
    'Extrapolated schedule delay: 0 days', 'Extrapolated release: day 10',
    'Effort spent: 5 pd', 'Remaining effort estimate: 5 pd']) {
    assert.ok(svg.includes(text), text);
  }
  spec.params.find((param) => param.name === 'spent').value = 8;
  const early = await renderVegaLite(JSON.stringify(spec), false);
  assert.ok(early.svg.includes('Extrapolated schedule delay: 0 days'));
  assert.ok(early.svg.includes('Extrapolated release: day 7'));
  assert.ok(early.svg.includes('#168046'));
});

test('renders a general self-contained diagram', async () => {
  const spec = {
    title: 'Example',
    description: 'A point.',
    data: {values: [{x: 2}]},
    mark: 'point',
    encoding: {x: {field: 'x', type: 'quantitative'}},
  };
  assert.match((await renderVegaLite(JSON.stringify(spec), false)).svg, /<svg/);
});

test('rejects invalid and external-resource diagrams', async () => {
  await assert.rejects(renderVegaLite('{', false), SyntaxError);
  await assert.rejects(renderVegaLite('{"mark":"point"}', false), /title and description/);
  await assert.rejects(renderVegaLite('{"title":"","description":"text","mark":"point"}', false), /title and description/);
  for (const extra of [
    {data: {url: 'https://example.invalid/data.json'}},
    {encoding: {href: {value: 'https://example.invalid'}}},
    {mark: {type: 'point', fill: 'url(https://example.invalid/image.svg)'}},
    {mark: 'image'},
    {mark: {type: 'image'}},
  ]) {
    const spec = {title: 'Example', description: 'Example diagram', mark: 'point', ...extra};
    await assert.rejects(renderVegaLite(JSON.stringify(spec), false), /URLs, links, or image marks/);
  }
});
