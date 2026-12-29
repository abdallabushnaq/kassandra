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

const markdown = await readFile(new URL('../src/main/resources/help/sprint-overview.md', import.meta.url), 'utf8');
const source = markdown.match(/```vega-lite\s*\n([\s\S]*?)\n```/)?.[1];
assert.ok(source, 'The help of the sprint overview must contain a Vega-Lite diagram');

test('renders all values of the sprint in both themes', async () => {
  for (const dark of [false, true]) {
    const {svg, description} = await renderVegaLite(source, dark);
    assert.match(svg, /<svg/);
    assert.match(description, /burn-down schematic/);
    for (const text of ['Current Effort Delay', 'Current Schedule Delay', 'Extrapolated Schedule Delay', 'Effort Estimate',
      'Extrapolated Sprint Release Date', 'Effort Spent', 'Remaining Effort Estimate', 'Expected Progress', 'Sprint End Date']) {
      assert.ok(svg.includes(`>${text}<`), text);
    }
    assert.ok(svg.includes(dark ? '#e6edf3' : '#263746'), 'theme text color');
    assert.ok(svg.includes('#c33c3c'), 'the forecast is later than the plan');
  }
});

test('the forecast starts with the work of today and ends on the release day', () => {
  const spec = JSON.parse(source);
  const value = (name) => spec.params.find((param) => param.name === name).value;
  const points = spec.layer.find((layer) => layer.name === 'forecastLine').data.values;
  assert.deepEqual(points[0], {forecastDay_x: value('elapsed_x'), forecastEffort_pd: value('totalEffort_pd') - value('effortSpent_pd')});
  const release = Number(spec.transform.find((step) => step.as === 'forecastRelease_x').calculate);
  assert.deepEqual(points.at(-1), {forecastDay_x: release, forecastEffort_pd: 0});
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
