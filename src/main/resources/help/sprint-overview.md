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

The **Overview** shows how one sprint is doing. Use the tab **Board** to record
work and the tab **Plan** to change the tasks.

Open a chapter for the task you need. **Expand all** opens every chapter; **Collapse all** returns to the overview.

## Read the most important fact

![The sentence about the sprint](images/help/light/SprintOverview/sentence-panel.png)

The sentence at the top says what matters most today, for example that the sprint
is behind its plan. Kassandra calculates it from the plan and the logged work.

- **Why?** opens up to three reasons: who has the open work, which task should have
  ended first, who with open work is away in the next days, and if the delivery
  buffer is used up.
- **Ask about ...** opens the agent, so you can ask more.

An administrator can let the AI write the sentence in its own words. It is the
setting **AI writes the daily sentence**. Kassandra still calculates all numbers
and checks them. Below the sentence you see who wrote it.

## See how the sprint is doing

![The four important numbers](images/help/light/SprintOverview/sprint-overview-key-numbers.png)

Open a sprint in the menu on the left, in the list of all sprints or with the
search. Four numbers show the most important facts:

- **Behind the plan** is the number of working days since the plan had the same
  work left. It says **Ahead of the plan** if the sprint is faster. For a finished
  sprint it shows how late or early the last work was.
- **Work left** is the remaining work of all tasks, and what the plan has left today.
- **Done** is the finished part of all work.
- **Planned end** is the last day of the plan. It only changes when somebody changes the plan. Below it is the forecast,
  see **How the forecast works**. If the delivery buffer is not enough, it says so. If there is no forecast, it says why.

A number in a warning color needs your attention.

A sprint gets its dates from its tasks. As long as it has none, the page only
shows a link to the plan.

## Find the open tasks

![Open tasks](images/help/light/SprintOverview/sprint-overview-open-tasks.png)

The table below the chart lists all tasks that are not done, in the order of the
plan. Choose the name of a task to open it.

## Close the sprint

![Close the sprint](images/help/light/SprintOverview/sprint-overview-close-sprint.png)

**Close sprint** asks where the open tasks go. The button has a strong color when all
tasks are done.

## Read the result of a closed sprint

![The four numbers of the result](images/help/light/SprintOverview/closed-sprint-numbers.png)

The sentence at the top was written when the sprint was closed. It does not change any
more. Four numbers show the result:

- **Ended** is the day of the last work, and the planned end.
- **Worked** compares the logged work with the estimates.
- **Done** is the finished part of the work, with the number of tasks and how many of them
  were added after the start.
- **Moved** counts the tasks that went to another sprint or to the backlog.

![Estimates and worked hours](images/help/light/SprintOverview/sprint-overview-estimates.png)

**How good were the estimates?** has one line for each story. The wide bar is the plan
from the minimum to the maximum estimate, the thin bar is the logged work. It has a
warning color if the story needed more than its maximum.

![Moved tasks](images/help/light/SprintOverview/sprint-overview-moved-tasks.png)

**Moved tasks** shows where the open tasks are now. Choose a name to open the task.

![Open the sprint again](images/help/light/SprintOverview/sprint-overview-reopen-sprint.png)

**Open again** makes the sprint a running one. The moved tasks stay where they are.

## Look at all numbers

![All numbers](images/help/light/SprintOverview/sprint-overview-all-numbers.png)

Open **All numbers and export** at the end of the page for the complete list.

The delays compare the sprint with its plan. The plan is the **lower guardrail** of the
burndown chart: the work that should be left on each day with the minimum estimates. It
knows vacations, holidays, part-time work and dependencies. Today counts when the working
day is over, at 16:30.

- **Current Effort Delay** is the work that is left minus the work the plan has left.
- **Current Schedule Delay** is the number of working days since the plan had the same work
  left. If more work is left than in the whole plan, it counts from the first day.
- **Buffer Used** shows where the sprint is between the two guardrails: 0% on the lower one,
  100% on the upper one. With more than 100% the delivery buffer is not enough.
- **Expected Progress** is the part of the work that the plan has finished.
- **Extrapolated Schedule Delay** compares the forecast release date with the planned end,
  in working days after the end. The forecast uses the pace of each person so far, not the
  dates of the plan. That is why a sprint can be behind its plan and still have a good forecast.

A negative delay means that the sprint is ahead of its plan. For a closed or finished
sprint, the current schedule delay is the time between the planned end and the last logged
work. Then there is no forecast and no used buffer, and the list shows **NA**. A sprint
without planned tasks is compared with a straight line from its start to its end.

## Read the schedule and progress chart

### Understand the values

This schematic uses an **illustrative example**, not the selected sprint. Its
horizontal axis counts working days; its vertical axis shows remaining effort in
person-days (pd). The blue line is the upper edge of the remaining-effort graph.
The grey dashed line is the plan, here a simple straight line; the dotted red
line is the forecast. It is flat on days on which nobody can work. The purple line marks the observation
day. Labels for measurements 1 and 2 are horizontal; measurements 3–8 are labeled
vertically in the chart.

```vega-lite
{
  "$schema": "https://vega.github.io/schema/vega-lite/v6.json",
  "name": "sprintOverviewValues",
  "description": "Illustrative burn-down schematic showing the remaining-effort history, progress guides, forecast, and measurements.",
  "title": "Values of a sprint: illustrative example",
  "usermeta": {
    "maintenanceDescriptions": {
      "parameters": {
        "totalEffort_pd": "Illustrative total effort estimate, in person-days.",
        "effortSpent_pd": "Illustrative effort already spent, in person-days.",
        "elapsed_x": "Illustrative elapsed working-day position.",
        "currentEffortDelay_x": "Horizontal coordinate of the current-effort-delay line; its label is 0.25 working days to the right.",
        "plannedEnd_x": "Illustrative planned sprint-end working-day position.",
        "totalEffortEstimate_x": "Horizontal coordinate of the total-effort estimate line; its label is 0.25 working days to the left.",
        "effortSpent_x": "Horizontal coordinate of the effort-spent line; its label is 0.25 working days to the left.",
        "remainingEffort_x": "Horizontal coordinate of the remaining-effort line; its label is 0.25 working days to the left.",
        "expectedProgress_x": "Horizontal coordinate of the expected-progress line; its label is 0.25 working days to the right."
      },
      "data": {
        "calculationRow": "Single row used to calculate the schematic values.",
        "illustrativeBurndownObservations": "Illustrative points tracing the upper edge of remaining effort.",
        "illustrativeForecast": "Illustrative points of the forecast, with two days on which nobody can work."
      },
      "axes": {
        "x": "Working-day position on the sprint schedule.",
        "y": "Remaining effort, measured in person-days."
      },
      "calculatedFields": {
        "remainingEffort_pd": "Effort estimate not yet spent.",
        "expectedProgress_fraction": "Elapsed share of the plan, capped at 100%.",
        "expectedEffort_pd": "Effort expected to be completed by the observation day.",
        "currentEffortDelay_pd": "Expected completed effort minus actual effort spent.",
        "currentScheduleDelay_days": "Working days since the plan had the same remaining effort.",
        "forecastRelease_x": "Forecast release, the day on which no work is left.",
        "extrapolatedScheduleDelay_days": "Working days forecast after the planned end, or zero if early.",
        "extrapolatedScheduleEnd_x": "Later of planned end and forecast release.",
        "constantRateRemainingEffort_pd": "Remaining effort on the constant-rate guide at the observation day.",
        "planReached_x": "Day on which the plan had the same remaining effort.",
        "currentEffortDelayMidpoint_y": "Vertical midpoint of the current effort-delay measurement.",
        "effortSpentMidpoint_y": "Vertical midpoint of the effort-spent measurement.",
        "remainingEffortMidpoint_y": "Vertical midpoint of the remaining-effort measurement.",
        "expectedProgressMidpoint_y": "Vertical midpoint of the expected-progress measurement.",
        "currentScheduleDelayLabel_x": "Horizontal position of the current-schedule-delay label, left of its line.",
        "extrapolatedScheduleDelayMidpoint_x": "Horizontal midpoint of the extrapolated schedule-delay measurement.",
        "extrapolatedScheduleDelayLabel_y": "Vertical position of the extrapolated schedule-delay label, 1.5 person-days above the lower-chart label position.",
        "extrapolatedSprintReleaseDateLabel_y": "Vertical position of the release-date label, one person-day above the lower-chart label position.",
        "lowerMeasurementLabel_y": "Offset above the horizontal axis for labels of lower-chart measurements.",
        "currentEffortDelayLabel_x": "Horizontal position of the current-effort-delay label, 0.25 working days right of its line."
      },
      "dataFields": {
        "observationDay_x": "Working-day x-coordinate of an illustrative burndown observation.",
        "sampleRemainingEffort_pd": "Remaining-effort y-coordinate of an illustrative burndown observation.",
        "forecastDay_x": "Working-day x-coordinate of an illustrative forecast point.",
        "forecastEffort_pd": "Remaining-effort y-coordinate of an illustrative forecast point."
      },
      "view": "Remove the outer border around the chart."
    }
  },
  "params": [
    {"name": "totalEffort_pd", "value": 10},
    {"name": "effortSpent_pd", "value": 4},
    {"name": "elapsed_x", "value": 5},
    {"name": "currentEffortDelay_x", "expr": "elapsed_x + 2"},
    {"name": "plannedEnd_x", "value": 10},
    {"name": "totalEffortEstimate_x", "value": 1},
    {"name": "effortSpent_x", "expr": "elapsed_x + 1"},
    {"name": "remainingEffort_x", "expr": "elapsed_x - 1"},
    {"name": "expectedProgress_x", "expr": "8"}
  ],
  "data": {"name": "calculationRow", "values": [{}]},
  "transform": [
    {"calculate": "totalEffort_pd - effortSpent_pd", "as": "remainingEffort_pd"},
    {"calculate": "min(elapsed_x / plannedEnd_x, 1)", "as": "expectedProgress_fraction"},
    {"calculate": "totalEffort_pd * datum.expectedProgress_fraction", "as": "expectedEffort_pd"},
    {"calculate": "datum.expectedEffort_pd - effortSpent_pd", "as": "currentEffortDelay_pd"},
    {"calculate": "plannedEnd_x * (totalEffort_pd - datum.remainingEffort_pd) / totalEffort_pd", "as": "planReached_x"},
    {"calculate": "elapsed_x - datum.planReached_x", "as": "currentScheduleDelay_days"},
    {"calculate": "13", "as": "forecastRelease_x"},
    {"calculate": "max(0, datum.forecastRelease_x - plannedEnd_x)", "as": "extrapolatedScheduleDelay_days"},
    {"calculate": "max(plannedEnd_x, datum.forecastRelease_x)", "as": "extrapolatedScheduleEnd_x"},
    {"calculate": "totalEffort_pd - datum.expectedEffort_pd", "as": "constantRateRemainingEffort_pd"}
  ],
  "width": 580,
  "height": 330,
  "encoding": {
    "x": {"type": "quantitative", "axis": {"title": "Working days elapsed", "tickMinStep": 1}},
    "y": {"type": "quantitative", "axis": {"title": "Remaining effort (person-days)"}}
  },
  "layer": [
        {
          "name": "constantRateGuide",
          "description": "Constant-rate guide from the initial estimate to zero at the planned end.",
          "mark": {"type": "rule", "description": "Constant-rate guide.", "stroke": "#82919c", "strokeWidth": 3, "strokeDash": [8, 5]},
          "encoding": {
            "x": {"datum": 0}, "x2": {"datum": {"expr": "plannedEnd_x"}},
            "y": {"datum": {"expr": "totalEffort_pd"}}, "y2": {"datum": 0}
          }
        },
        {
          "name": "forecastLine",
          "description": "Forecast from the remaining effort of today to zero, flat while nobody can work.",
          "data": {"name": "illustrativeForecast", "values": [
            {"forecastDay_x": 5, "forecastEffort_pd": 6},
            {"forecastDay_x": 8, "forecastEffort_pd": 3},
            {"forecastDay_x": 10, "forecastEffort_pd": 3},
            {"forecastDay_x": 13, "forecastEffort_pd": 0}
          ]},
          "mark": {"type": "line", "description": "Forecast line.", "stroke": "#c33c3c", "strokeWidth": 3, "strokeDash": [3, 5]},
          "encoding": {"x": {"field": "forecastDay_x"}, "y": {"field": "forecastEffort_pd"}}
        },
        {
          "name": "illustrativeRemainingEffortHistory",
          "description": "Illustrative remaining-effort observations over the elapsed working days.",
          "data": {"name": "illustrativeBurndownObservations", "values": [
            {"observationDay_x": 0, "sampleRemainingEffort_pd": 10},
            {"observationDay_x": 1, "sampleRemainingEffort_pd": 9.5},
            {"observationDay_x": 2, "sampleRemainingEffort_pd": 8.5},
            {"observationDay_x": 3, "sampleRemainingEffort_pd": 8},
            {"observationDay_x": 4, "sampleRemainingEffort_pd": 6.8},
            {"observationDay_x": 5, "sampleRemainingEffort_pd": 6}
          ]},
          "mark": {"type": "line", "description": "Upper edge of the observed remaining-effort graph.", "stroke": "#1973b8", "strokeWidth": 4, "point": true},
          "encoding": {"x": {"field": "observationDay_x"}, "y": {"field": "sampleRemainingEffort_pd"}}
        },
        {
          "name": "observationDayMarker",
          "description": "Observation-day marker separating past work from the forecast.",
          "mark": {"type": "rule", "description": "Vertical observation-day marker.", "stroke": "#ab4cc2", "strokeWidth": 2, "strokeDash": [5, 5]},
          "encoding": {
            "x": {"datum": {"expr": "elapsed_x"}},
            "y": {"datum": 0}, "y2": {"datum": {"expr": "totalEffort_pd"}}
          }
        },
        {
          "name": "currentEffortDelay",
          "description": "Current effort delay: the vertical difference between expected and remaining effort.",
          "mark": {"type": "rule", "description": "Current effort delay measurement.", "stroke": "#d08000", "strokeWidth": 1},
          "encoding": {
            "x": {"datum": {"expr": "currentEffortDelay_x"}},
            "y": {"field": "constantRateRemainingEffort_pd"}, "y2": {"field": "remainingEffort_pd", "type": "quantitative"}
          }
        },
        {
          "name": "currentScheduleDelay",
          "description": "Current schedule delay: the horizontal distance from the plan with the same remaining effort to today.",
          "mark": {"type": "rule", "description": "Current schedule delay measurement.", "stroke": "#d08000", "strokeWidth": 1},
          "encoding": {
            "x": {"field": "planReached_x"}, "x2": {"datum": {"expr": "elapsed_x"}},
            "y": {"field": "remainingEffort_pd"}
          }
        },
        {
          "name": "extrapolatedScheduleDelay",
          "description": "Extrapolated schedule delay, raised one person-day above the horizontal axis.",
          "mark": {"type": "rule", "description": "Extrapolated schedule delay measurement.", "stroke": "#d08000", "strokeWidth": 1},
          "encoding": {
            "x": {"datum": {"expr": "plannedEnd_x"}}, "x2": {"field": "extrapolatedScheduleEnd_x", "type": "quantitative"},
            "y": {"datum": 1}
          }
        },
        {
          "name": "totalEffortEstimate",
          "description": "Total effort estimate, shown as a vertical reference from zero to the initial estimate.",
          "mark": {"type": "rule", "description": "Total effort estimate measurement.", "stroke": "#d08000", "strokeWidth": 1},
          "encoding": {
            "x": {"datum": {"expr": "totalEffortEstimate_x"}},
            "y": {"datum": 0}, "y2": {"datum": {"expr": "totalEffort_pd"}}
          }
        },
        {
          "name": "effortSpent",
          "description": "Effort spent, shown from the initial estimate down to the remaining estimate.",
          "mark": {"type": "rule", "description": "Effort spent measurement.", "stroke": "#d08000", "strokeWidth": 1},
          "encoding": {
            "x": {"datum": {"expr": "effortSpent_x"}},
            "y": {"field": "remainingEffort_pd"}, "y2": {"datum": {"expr": "totalEffort_pd"}}
          }
        },
        {
          "name": "remainingEffort",
          "description": "Remaining effort estimate, shown from zero up to the current remaining effort.",
          "mark": {"type": "rule", "description": "Remaining effort estimate measurement.", "stroke": "#d08000", "strokeWidth": 1},
          "encoding": {
            "x": {"datum": {"expr": "remainingEffort_x"}},
            "y": {"datum": 0}, "y2": {"field": "remainingEffort_pd", "type": "quantitative"}
          }
        },
        {
          "name": "expectedProgress",
          "description": "Expected progress, shown from the constant-rate guide to the initial estimate.",
          "mark": {"type": "rule", "description": "Expected progress measurement.", "stroke": "#d08000", "strokeWidth": 1},
          "encoding": {
            "x": {"datum": {"expr": "expectedProgress_x"}},
            "y": {"field": "constantRateRemainingEffort_pd"}, "y2": {"datum": {"expr": "totalEffort_pd"}}
          }
        },
        {
          "name": "forecastReleaseMarker",
          "description": "Forecast release marker, colored red when later than planned and green otherwise.",
          "mark": {"type": "point", "description": "Forecast release marker.", "filled": true, "size": 80},
          "encoding": {
            "x": {"field": "forecastRelease_x"}, "y": {"datum": 0},
            "color": {"condition": {"test": "datum.extrapolatedScheduleDelay_days > 0", "value": "#c33c3c"}, "value": "#168046"}
          }
        },
        {
          "name": "plannedEndMarker",
          "description": "Tick marking the planned sprint end.",
          "mark": {"type": "tick", "description": "Planned sprint-end marker.", "color": "#82919c", "thickness": 2, "size": 14},
          "encoding": {"x": {"datum": {"expr": "plannedEnd_x"}}, "y": {"datum": 0}}
        },
        {
          "name": "plannedEndLabel",
          "description": "Text label for the sprint end date.",
          "mark": {"type": "text", "description": "Planned end annotation.", "fontSize": 12, "fontWeight": "bold", "dy": -18},
          "encoding": {
            "x": {"datum": {"expr": "plannedEnd_x"}}, "y": {"datum": 1},
            "text": {"value": "Sprint End Date"}
          }
        },
        {
          "name": "observationDayLabel",
          "description": "Text label for the observation day.",
          "mark": {"type": "text", "description": "Observation-day annotation.", "fontSize": 12, "fontWeight": "bold", "dy": -9},
          "encoding": {
            "x": {"datum": {"expr": "elapsed_x"}}, "y": {"datum": {"expr": "totalEffort_pd"}},
            "text": {"value": "Now"}
          }
        },
        {
          "name": "sprintOverviewMeasurementLabels",
          "description": "Direct labels for the measurements, including the current-effort-delay label.",
          "transform": [
            {"calculate": "currentEffortDelay_x + 0.25", "as": "currentEffortDelayLabel_x"},
            {"calculate": "(datum.remainingEffort_pd + datum.constantRateRemainingEffort_pd) / 2", "as": "currentEffortDelayMidpoint_y"},
            {"calculate": "(totalEffort_pd + datum.remainingEffort_pd) / 2", "as": "effortSpentMidpoint_y"},
            {"calculate": "datum.remainingEffort_pd / 2", "as": "remainingEffortMidpoint_y"},
            {"calculate": "(totalEffort_pd + datum.constantRateRemainingEffort_pd) / 2", "as": "expectedProgressMidpoint_y"},
            {"calculate": "datum.planReached_x - 0.15", "as": "currentScheduleDelayLabel_x"},
            {"calculate": "(plannedEnd_x + datum.extrapolatedScheduleEnd_x) / 2", "as": "extrapolatedScheduleDelayMidpoint_x"},
            {"calculate": "totalEffort_pd * 0.2", "as": "lowerMeasurementLabel_y"},
            {"calculate": "datum.lowerMeasurementLabel_y + 1.5", "as": "extrapolatedScheduleDelayLabel_y"},
            {"calculate": "datum.lowerMeasurementLabel_y + 1", "as": "extrapolatedSprintReleaseDateLabel_y"}
          ],
          "layer": [
            {"name": "currentEffortDelayLabel", "description": "Horizontal label for the current effort delay, placed 0.25 working days right of its measurement line.", "mark": {"type": "text", "description": "Current effort delay annotation.","angle": 270, "color": "#c27900", "fontSize": 11}, "encoding": {"x": {"field": "currentEffortDelayLabel_x"}, "y": {"field": "currentEffortDelayMidpoint_y"}, "text": {"value": "Current Effort Delay"}}},
            {"name": "currentScheduleDelayLabel", "description": "Horizontal label left of the current schedule-delay line.", "mark": {"type": "text", "description": "Current schedule-delay annotation.", "align": "right", "color": "#c27900", "fontSize": 11}, "encoding": {"x": {"field": "currentScheduleDelayLabel_x"}, "y": {"field": "remainingEffort_pd"}, "text": {"value": "Current Schedule Delay"}}},
            {"name": "extrapolatedScheduleDelayLabel", "description": "Vertical label 1.5 person-days above the lower-chart label position.", "mark": {"type": "text", "description": "Extrapolated schedule delay label.", "angle": 270, "align": "center", "color": "#c27900", "fontSize": 11}, "encoding": {"x": {"field": "extrapolatedScheduleDelayMidpoint_x"}, "y": {"field": "extrapolatedScheduleDelayLabel_y"}, "text": {"value": "Extrapolated Schedule Delay"}}},
            {"name": "totalEffortEstimateLabel", "description": "Vertical label 0.25 working days left of the total-effort estimate line.", "mark": {"type": "text", "description": "Effort estimate label.", "angle": 270, "align": "center", "color": "#c27900", "fontSize": 11}, "encoding": {"x": {"datum": {"expr": "totalEffortEstimate_x - 0.25"}}, "y": {"datum": {"expr": "totalEffort_pd / 2"}}, "text": {"value": "Effort Estimate"}}},
            {"name": "extrapolatedSprintReleaseDateLabel", "description": "Vertical label for the rounded extrapolated sprint release date, raised one person-day.", "mark": {"type": "text", "description": "Extrapolated sprint release date label.", "angle": 270, "align": "center", "color": "#c27900", "fontSize": 11, "dx": -8}, "encoding": {"x": {"field": "forecastRelease_x"}, "y": {"field": "extrapolatedSprintReleaseDateLabel_y"}, "text": {"value": "Extrapolated Sprint Release Date"}}},
            {"name": "effortSpentLabel", "description": "Vertical label 0.25 working days left of the effort-spent measurement.", "mark": {"type": "text", "description": "Effort spent label.", "angle": 270, "align": "center", "color": "#c27900", "fontSize": 11}, "encoding": {"x": {"datum": {"expr": "effortSpent_x + 0.25"}}, "y": {"field": "effortSpentMidpoint_y"}, "text": {"value": "Effort Spent"}}},
            {"name": "remainingEffortLabel", "description": "Vertical label 0.25 working days left of the remaining-effort measurement.", "mark": {"type": "text", "description": "Remaining effort label.", "angle": 270, "align": "center", "color": "#c27900", "fontSize": 11}, "encoding": {"x": {"datum": {"expr": "remainingEffort_x - 0.25"}}, "y": {"field": "remainingEffortMidpoint_y"}, "text": {"value": "Remaining Effort Estimate"}}},
            {"name": "expectedProgressLabel", "description": "Vertical label 0.25 working days right of the expected-progress measurement.", "mark": {"type": "text", "description": "Expected progress label.", "angle": 270, "align": "center", "color": "#c27900", "fontSize": 11}, "encoding": {"x": {"datum": {"expr": "expectedProgress_x + 0.25"}}, "y": {"field": "expectedProgressMidpoint_y"}, "text": {"value": "Expected Progress"}}}
          ]
        }
  ],
  "config": {"view": {"stroke": null}}
}
```

The current schedule delay is the distance to the plan at the same height: on the day where
the line starts, the plan had as much work left as the sprint has now.

Kassandra computes the effort estimate as effort spent plus the remaining
effort estimate. The forecast is always a whole working day. Extrapolated schedule delay counts
working days **after** the planned end, so an early release gives zero.
The real
plan follows the Gantt chart, so it is rarely a straight line.

### How the forecast works

Kassandra plays the rest of the sprint day by day, until no work is left:

1. Each person works on the **own open tasks**, in the order of the plan. A task starts when the tasks before it are finished.
2. A person only works on days on which the person **is there**. Vacation, sick leave, public holidays, the work week and
   part-time work count.
3. The **pace** comes from the logged work. Somebody who logs 60% of the available time goes on with 60%. Without logged
   work, the plan counts. Three or more days without logged work do not make the pace slower.
4. The remaining work is what people enter. The forecast does not correct estimates.

An example: three people work on a sprint. The first one gets sick for two weeks, and the others finish their tasks. Then the
forecast goes down, stays flat until the first person is back, and goes down again to the end.

Kassandra never gives a task to somebody else in the forecast. Who can take over a task is a decision for people.

There is **no forecast** if a task with open work has no person, or if the end is more than about 300 working days away. The
chart tells the reason. After a slow start, the forecast can be very late. It gets better with each day of logged work.

### Use the chart

![Combined chart](images/help/light/SprintOverview/sprint-overview-gantt-burndown-container.png)

Compare Gantt scheduling and burndown progress. Forecasts depend on the recorded
tasks, estimates, assignments, working calendars and worklogs; they are not a
guarantee of delivery dates.
Zoom in to reveal additional Gantt task and milestone details and dependency
lines; zooming out simplifies the task bars.

To move around in the chart:

- **Alt + mouse wheel** zooms in and out.
- **Shift + mouse wheel** makes the days wider or narrower and keeps the text size.
- Scroll sideways, or drag the chart with the left mouse button, to see other days.

How to read the chart:

- Every color is one person, with the same color in both halves. The upper edge
  of all colors is the remaining work of the team, in hours.
- The two **guardrails** show how the remaining work should go down. The lower one
  follows the minimum estimates, the upper one adds the delivery buffer.
- The dashed **forecast** shows how much work is left on each coming day. It is flat when nobody can work. It is
  green if the forecast is not later than the planned end, otherwise red.
- The line **days behind** starts on the day on which the lower guardrail had the
  same work left as the sprint has today. It only shows if the sprint is at least
  one working day behind.
- The strong part of a task is finished, the pale part is open. Tasks with a
  border are on the critical path. A small letter marks a day on which the person
  is absent.

When the weekends are shaded, drag the replay slider below them to show worklogs
through an earlier day. So you can play back what the team has seen, day by day. Gantt task progress and the remaining
estimate change to that day. The forecast is the one of that evening: a sick leave that came later is not in it. Two things
are always as today: the person of each task, and the list of the tasks. The earliest position is the day before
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

![Separate chart window](images/help/light/SprintOverview/open-gantt-burndown-chart-button.png)

Open the chart in another window for a larger view. If no window appears,
check browser popup permissions.

## Export sprint information

![JSON export](images/help/light/SprintOverview/sprint-overview-export-json.png)

Use **JSON** for structured sprint data.

![XML export](images/help/light/SprintOverview/sprint-overview-export-xml.png)

Use **XML** for the supported XML sprint export.

![Spreadsheet export](images/help/light/SprintOverview/sprint-overview-export-xlsx.png)

Use **XLSX** for the Gantt/burndown spreadsheet export. Check the selected sprint
before downloading. Exports download information; they do not change server data.
Treat exported planning data according to your team's sharing rules.

## Use the main menu and header

{{include:main-menu}}

{{include-admin:main-menu-admin}}

![Overview help](images/help/light/SprintOverview/sprint-overview-help-button.png)

The question mark at the upper right opens this help. Use the tab **Plan** to
correct the plan, or the tab **Board** to record day-to-day progress.
