<!--
Copyright (C) 2025-2026 Abdalla Bushnaq
Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
-->

**Quality Board** summarizes a sprint's planning and progress. Use it to inspect
the schedule and export information; use Backlog to change the underlying work.

Open a chapter for the task you need. **Expand all** opens every chapter;
**Collapse all** returns to the overview.

## Select and inspect a sprint

![Sprint selector](images/help/light/QualityBoard/sprint-selector.png)

Select the intended sprint and check the heading. Opening a row in Sprints
also brings you here. A selection refreshes the detail area and charts;
it does not modify the selected sprint.

Inspect the displayed sprint information alongside the chart. A missing start
date produces **No Sprint Data to Show**; an empty selection cannot produce a
schedule. Set up the sprint and its work before interpreting a missing forecast.

**Extrapolated Schedule Delay** compares the release date with the planned end,
counting working days after the end date. For a completed sprint it uses the
actual release date; otherwise it uses the forecast. It shows **NA** when no
release date or scheduled working days are available.

## Read the schedule and progress chart

### Understand the Quality Board values

This schematic uses an **illustrative example**, not the selected sprint. Its
horizontal axis counts working days; its vertical axis shows remaining effort in
person-days (pd). The blue line is the upper edge of the remaining-effort graph.
The grey dashed line is a conceptual constant-rate guide; the dotted red or green
line extrapolates the observed efficiency. The purple line marks the observation
day. Numbered measurements correspond to the descriptions below.

```vega-lite
{
  "$schema": "https://vega.github.io/schema/vega-lite/v6.json",
  "description": "Illustrative burn-down schematic. Numbered measurements identify the eight Quality Board values described below.",
  "title": "Quality Board values: illustrative example",
  "params": [
    {"name": "total", "value": 10},
    {"name": "spent", "value": 4},
    {"name": "elapsed", "value": 5},
    {"name": "planned", "value": 10}
  ],
  "data": {"values": [{}]},
  "transform": [
    {"calculate": "total - spent", "as": "remaining"},
    {"calculate": "min(elapsed / planned, 1)", "as": "expectedProgress"},
    {"calculate": "total * datum.expectedProgress", "as": "expectedWork"},
    {"calculate": "datum.expectedWork - spent", "as": "effortDelay"},
    {"calculate": "spent / elapsed", "as": "efficiency"},
    {"calculate": "datum.effortDelay / datum.efficiency", "as": "scheduleDelay"},
    {"calculate": "total / datum.efficiency", "as": "crossing"},
    {"calculate": "ceil(datum.crossing)", "as": "release"},
    {"calculate": "max(0, datum.release - planned)", "as": "forecastDelay"},
    {"calculate": "max(planned, datum.release)", "as": "delayEnd"},
    {"calculate": "total - datum.expectedWork", "as": "guideNow"},
    {"calculate": "elapsed + datum.scheduleDelay", "as": "scheduleEnd"}
  ],
  "hconcat": [
    {
      "width": 580,
      "height": 330,
      "encoding": {
        "x": {"type": "quantitative", "axis": {"title": "Working days elapsed", "tickMinStep": 1}},
        "y": {"type": "quantitative", "axis": {"title": "Remaining effort (person-days)"}}
      },
      "layer": [
        {
          "mark": {"type": "rule", "stroke": "#82919c", "strokeWidth": 3, "strokeDash": [8, 5]},
          "encoding": {
            "x": {"datum": 0}, "x2": {"datum": {"expr": "planned"}},
            "y": {"datum": {"expr": "total"}}, "y2": {"datum": 0}
          }
        },
        {
          "mark": {"type": "rule", "strokeWidth": 3, "strokeDash": [3, 5]},
          "encoding": {
            "x": {"datum": 0}, "x2": {"field": "crossing", "type": "quantitative"},
            "y": {"datum": {"expr": "total"}}, "y2": {"datum": 0},
            "color": {"condition": {"test": "datum.forecastDelay > 0", "value": "#c33c3c"}, "value": "#168046"}
          }
        },
        {
          "data": {"values": [
            {"fraction": 0, "workFraction": 0}, {"fraction": 0.2, "workFraction": 0.125},
            {"fraction": 0.4, "workFraction": 0.375}, {"fraction": 0.6, "workFraction": 0.5},
            {"fraction": 0.8, "workFraction": 0.8}, {"fraction": 1, "workFraction": 1}
          ]},
          "transform": [
            {"calculate": "datum.fraction * elapsed", "as": "day"},
            {"calculate": "total - datum.workFraction * spent", "as": "effort"}
          ],
          "mark": {"type": "line", "stroke": "#1973b8", "strokeWidth": 4, "point": true},
          "encoding": {"x": {"field": "day"}, "y": {"field": "effort"}}
        },
        {
          "mark": {"type": "rule", "stroke": "#ab4cc2", "strokeWidth": 2, "strokeDash": [5, 5]},
          "encoding": {
            "x": {"datum": {"expr": "elapsed"}},
            "y": {"datum": 0}, "y2": {"datum": {"expr": "total"}}
          }
        },
        {
          "mark": {"type": "rule", "stroke": "#d08000", "strokeWidth": 2},
          "encoding": {
            "x": {"datum": {"expr": "elapsed"}},
            "y": {"field": "guideNow"}, "y2": {"field": "remaining", "type": "quantitative"}
          }
        },
        {
          "mark": {"type": "rule", "stroke": "#d08000", "strokeWidth": 2},
          "encoding": {
            "x": {"datum": {"expr": "elapsed"}}, "x2": {"field": "scheduleEnd", "type": "quantitative"},
            "y": {"field": "guideNow"}
          }
        },
        {
          "mark": {"type": "rule", "stroke": "#d08000", "strokeWidth": 2},
          "encoding": {
            "x": {"datum": {"expr": "planned"}}, "x2": {"field": "delayEnd", "type": "quantitative"},
            "y": {"datum": 0}
          }
        },
        {
          "mark": {"type": "rule", "stroke": "#d08000", "strokeWidth": 2},
          "encoding": {
            "x": {"datum": {"expr": "0.2"}},
            "y": {"datum": 0}, "y2": {"datum": {"expr": "total"}}
          }
        },
        {
          "mark": {"type": "rule", "stroke": "#d08000", "strokeWidth": 2},
          "encoding": {
            "x": {"datum": {"expr": "elapsed - 0.5"}},
            "y": {"field": "remaining"}, "y2": {"datum": {"expr": "total"}}
          }
        },
        {
          "mark": {"type": "rule", "stroke": "#d08000", "strokeWidth": 2},
          "encoding": {
            "x": {"datum": {"expr": "elapsed - 0.5"}},
            "y": {"datum": 0}, "y2": {"field": "remaining", "type": "quantitative"}
          }
        },
        {
          "mark": {"type": "rule", "stroke": "#d08000", "strokeWidth": 2},
          "encoding": {
            "x": {"datum": {"expr": "elapsed + 0.5"}},
            "y": {"field": "guideNow"}, "y2": {"datum": {"expr": "total"}}
          }
        },
        {
          "mark": {"type": "point", "filled": true, "size": 80},
          "encoding": {
            "x": {"field": "release"}, "y": {"datum": 0},
            "color": {"condition": {"test": "datum.forecastDelay > 0", "value": "#c33c3c"}, "value": "#168046"}
          }
        },
        {
          "mark": {"type": "tick", "color": "#82919c", "thickness": 2, "size": 14},
          "encoding": {"x": {"datum": {"expr": "planned"}}, "y": {"datum": 0}}
        },
        {
          "mark": {"type": "text", "fontSize": 12, "fontWeight": "bold", "dy": -18},
          "encoding": {
            "x": {"datum": {"expr": "planned"}}, "y": {"datum": 0},
            "text": {"value": "Planned end"}
          }
        },
        {
          "mark": {"type": "text", "fontSize": 12, "fontWeight": "bold", "dy": -9},
          "encoding": {
            "x": {"datum": {"expr": "elapsed"}}, "y": {"datum": {"expr": "total"}},
            "text": {"value": "Now"}
          }
        },
        {
          "mark": {"type": "text", "fontSize": 12, "fontWeight": "bold", "dy": -9},
          "encoding": {
            "x": {"field": "release"}, "y": {"datum": 0},
            "text": {"value": "Release"}
          }
        },
        {
          "transform": [
            {"calculate": "total * 0.04", "as": "nearStart"},
            {"calculate": "elapsed - 0.25", "as": "nearNow"},
            {"calculate": "elapsed + 0.25", "as": "afterNow"},
            {"calculate": "(datum.remaining + datum.guideNow) / 2", "as": "effortMid"},
            {"calculate": "(total + datum.remaining) / 2", "as": "spentMid"},
            {"calculate": "datum.remaining / 2", "as": "remainingMid"},
            {"calculate": "(total + datum.guideNow) / 2", "as": "expectedMid"},
            {"calculate": "(elapsed + datum.scheduleEnd) / 2", "as": "scheduleMid"},
            {"calculate": "(planned + datum.delayEnd) / 2", "as": "forecastMid"}
          ],
          "layer": [
            {"mark": {"type": "text", "color": "#c27900", "fontWeight": "bold"}, "encoding": {"x": {"field": "afterNow"}, "y": {"field": "effortMid"}, "text": {"value": "1"}}},
            {"mark": {"type": "text", "color": "#c27900", "fontWeight": "bold", "dy": -8}, "encoding": {"x": {"field": "scheduleMid"}, "y": {"field": "guideNow"}, "text": {"value": "2"}}},
            {"mark": {"type": "text", "color": "#c27900", "fontWeight": "bold", "dy": -8}, "encoding": {"x": {"field": "forecastMid"}, "y": {"datum": 0}, "text": {"value": "3"}}},
            {"mark": {"type": "text", "color": "#c27900", "fontWeight": "bold"}, "encoding": {"x": {"field": "nearStart"}, "y": {"datum": {"expr": "total / 2"}}, "text": {"value": "4"}}},
            {"mark": {"type": "text", "color": "#c27900", "fontWeight": "bold", "dy": -24}, "encoding": {"x": {"field": "release"}, "y": {"datum": 0}, "text": {"value": "5"}}},
            {"mark": {"type": "text", "color": "#c27900", "fontWeight": "bold"}, "encoding": {"x": {"field": "nearNow"}, "y": {"field": "spentMid"}, "text": {"value": "6"}}},
            {"mark": {"type": "text", "color": "#c27900", "fontWeight": "bold"}, "encoding": {"x": {"field": "nearNow"}, "y": {"field": "remainingMid"}, "text": {"value": "7"}}},
            {"mark": {"type": "text", "color": "#c27900", "fontWeight": "bold"}, "encoding": {"x": {"field": "afterNow"}, "y": {"field": "expectedMid"}, "text": {"value": "8"}}}
          ]
        }
      ]
    },
    {
      "width": 310,
      "height": 330,
      "transform": [
        {"calculate": "'1  Current effort delay: ' + format(datum.effortDelay, '.2~f') + ' pd'", "as": "a"},
        {"calculate": "'2  Current schedule delay: ' + format(datum.scheduleDelay, '.2~f') + ' days'", "as": "b"},
        {"calculate": "'3  Extrapolated schedule delay: ' + datum.forecastDelay + ' days'", "as": "c"},
        {"calculate": "'4  Effort estimate: ' + total + ' pd'", "as": "d"},
        {"calculate": "'5  Extrapolated release: day ' + datum.release", "as": "e"},
        {"calculate": "'6  Effort spent: ' + spent + ' pd'", "as": "f"},
        {"calculate": "'7  Remaining effort estimate: ' + datum.remaining + ' pd'", "as": "g"},
        {"calculate": "'8  Expected progress: ' + format(datum.expectedProgress, '.0%')", "as": "h"},
        {"fold": ["a", "b", "c", "d", "e", "f", "g", "h"]}
      ],
      "mark": {"type": "text", "align": "left", "fontSize": 12},
      "encoding": {
        "x": {"value": 0},
        "y": {"field": "key", "type": "ordinal", "sort": ["a", "b", "c", "d", "e", "f", "g", "h"], "axis": null},
        "text": {"field": "value"}
      }
    }
  ],
  "config": {"view": {"stroke": null}}
}
```

The effort delay is expected work minus effort spent. The current schedule
delay divides that effort delay by the observed efficiency. The continuous
extrapolation reaches zero before the rounded working-day release marker when
the result is not a whole working day.

The board computes the effort estimate as effort spent plus the remaining
effort estimate. Expected progress and current delays use working-day counts;
the forecast is rounded to a working day. Extrapolated schedule delay counts
working days **after** the planned end, so an early release gives zero.
Missing data can make a forecast unavailable. The actual chart's planned guide
can follow the Gantt schedule rather than this schematic's straight guide.

![Combined chart](images/help/light/QualityBoard/quality-board-gantt-burndown-container.png)

Compare Gantt scheduling and burndown progress. Forecasts depend on the recorded
tasks, estimates, assignments, working calendars and worklogs; they are not a
guarantee of delivery dates.
Zoom in to reveal additional Gantt task and milestone details and dependency
lines; zooming out simplifies the task bars.

When weekdays are visible, drag the replay slider below them to show worklogs
through an earlier day. Gantt task progress, the remaining estimate and release
forecast are recalculated for that day. The earliest position is the day before
the first milestone. If no work has been logged yet, the chart shows the guide and
initial estimate scale without actual-work bars.
Use the arrow keys, Home or End when the slider is focused.

Hover over an author's actual-work dot in the burn-down plot to see the day's
total remaining work and the author's share. Overlapping dots list all authors
at that boundary. Values reflect recorded work through the end of the day (or
so far today) and use working weeks, days, hours and minutes. Forecasts and
future days are not inspected.

Select a task, story or milestone to show its details and highlight its direct
visible predecessor relations. Indirect and hidden resource dependencies are
excluded from the inspection; direct arrows remain visible even when zoomed out.
The details panel appears on the right, or below the chart in narrow windows. Panning and zooming preserve
selection. Clear it with **Close**, **Escape**, or a click on the chart background.
Keyboard users can focus a task and press **Enter** or **Space**. This read-only
inspection is also available in a separate chart window.

![Separate chart window](images/help/light/QualityBoard/open-gantt-burndown-chart-button.png)

Open the chart in another window for a larger view. If no window appears,
check browser popup permissions. Switch sprint in the main page to inspect
different work.

## Export sprint information

![JSON export](images/help/light/QualityBoard/quality-board-export-json.png)

Use **JSON** for structured sprint data.

![XML export](images/help/light/QualityBoard/quality-board-export-xml.png)

Use **XML** for the supported XML sprint export.

![Spreadsheet export](images/help/light/QualityBoard/quality-board-export-xlsx.png)

Use **XLSX** for the Gantt/burndown spreadsheet export. Check the selected sprint
before downloading. Exports download information; they do not change server data.
Treat exported planning data according to your team's sharing rules.

## Use the main menu and header

{{include:main-menu}}

{{include-admin:main-menu-admin}}

![Quality Board help](images/help/light/QualityBoard/quality-board-help-button.png)

The question mark next to the sprint selector opens this help and remains
available when the sprint has no chart data. Use **Backlog** to correct the plan,
or **Active Sprints** to record day-to-day progress.
