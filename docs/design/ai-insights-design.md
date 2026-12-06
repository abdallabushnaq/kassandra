# AI sprint insights design

## Purpose

The selected-sprint insight explains the current state of a sprint and highlights modeled reasons its effort or
schedule delay could differ. Java calculates the evidence; the language model turns that evidence into an explanation
for someone who may not know the project. The model is not the scheduler and does not establish a root cause.

The three questions are:

| Contributor                                              | Counterfactual question                                                                             |
|----------------------------------------------------------|-----------------------------------------------------------------------------------------------------|
| [Sick leave](sick-leave-contributor-design.md)           | What would the sprint look like if recorded sick days were not absences?                            |
| [Overrun](overrun-contributor-design.md)                 | What if each eligible task needed no more than its maximum estimate?                                |
| [Cascading delay](cascading-delay-contributor-design.md) | What if the selected sprint could use its resources without modeled competition from other sprints? |

## Why the factors need a replay

The following illustrative schedule shows why an individual delay is not necessarily the sprint delay. Assume X,
Y and Z form a dependency chain and use the same person. A different person owns independent task P, and the sprint
finishes when both Z and P are complete. Red bars highlight the three kinds of disruption; `crit` is only a Mermaid
color here, not a calculated critical-path flag. Date ticks mark the start of each day, so a one-day bar ends at the
next day's tick. The weekend is shown on the axis, but no work takes place on it.

```mermaid
gantt
    title Interacting disruptions and a parallel task
    dateFormat YYYY-MM-DD
    axisFormat %a %d
    excludes weekends
    tickInterval 1day
    todayMarker off
    section Earlier sprint - same person
        Unplanned overrun blocks X: crit, ext, 2026-01-05, 1d
    section Selected sprint - X then Y then Z
        X work: x1, 2026-01-06, 1d
        Sick leave interrupts X: crit, sick1, 2026-01-07, 1d
        X resumes: x2, 2026-01-08, 1d
        Y within maximum: y1, 2026-01-09, 1d
        Y overrun: crit, y2, 2026-01-12, 1d
        Z work: z, 2026-01-13, 1d
    section Independent P - another person
        P planned work: p1, 2026-01-05, 1d
        Sick leave - five weekdays: crit, sick2, 2026-01-05, 5d
        P observed work: p2, 2026-01-12, 1d
```

In this example, the earlier sprint overruns into Monday, preventing X from starting; sickness then interrupts X,
and Y needs one day beyond its maximum. Each can affect the downstream chain. Meanwhile P moves from Monday 5 to
Monday 12, a delay of five working days, but still finishes before Z on Tuesday 13. Despite losing a week, P does not
move this example's sprint finish. If P instead finished on Wednesday 14, its branch would become the one determining
the finish: a previously noncritical task can become critical after a delay.

Counting the red bars cannot tell us the sprint-level effect. Dependencies, task starts, shared capacity, weekends,
slack and the timing of later work interact; removing one disruption may move work into a different constraint or
make another branch decisive. The simulator replays the available workload under each counterfactual and compares
the resulting metrics. For an ongoing sprint, the Quality Board schedule metric is progress-based, not simply the
finish date illustrated above.

The earlier sprint's overrun is known only because this is a constructed example. The isolated-sprint contributor
does not load that external bar and cannot infer that it caused X's observed gap. Nor do the three independent
replays partition this example's total delay into additive shares.

```mermaid
flowchart LR
    S["Selected sprint snapshot<br/>plan, worklogs, estimates, calendars"] --> O["Observed Quality Board metrics"]
    S --> A["Sickness-free replay"]
    S --> B["Maximum-capped replay"]
    S --> C["Isolated-sprint replay"]
    O --> D["SprintSimulationBrief"]
    A --> D
    B --> D
    C --> D
    D --> E["Evidence and interpretation guidance"]
    E --> F["LLM narrative"]
```

`SprintExplanationService.explainWithSimulation` evaluates the scenarios independently against the same loaded
sprint and reporting time. `WorklogReplaySimulator` performs the scheduling, and `AppliedReplay` temporarily applies
the results for measurement before restoring the original in-memory state, including on failure. Nothing is persisted
by the replay.

## How to read the comparisons

For each scenario, the contributor recalculates the Quality Board effort and schedule delay on the observed and
counterfactual states. The signed difference is **observed delay minus replay delay**: positive means the observed
metric was higher; negative means the replay metric was higher. An unavailable value is not zero.

Effort delay is the Quality Board's effort-based progress measure, not simply hours spent beyond an estimate.
Schedule delay is a separate sprint-level measure. The simulation measurement uses release-date lateness for a
completed or closed sprint and the progress-based Quality Board calculation for an ongoing sprint. A schedule
comparison can be unavailable. The formatted current schedule value in `QualityBoardUtil.SprintDetails` is produced
separately using the progress-based display calculation, so do not assume it is identical to the simulation's
completed-sprint measurement.

Overrun and cascading delay also report **task-days**: signed working-day differences between observed and replayed
completion dates, summed across comparable cost-impacting tasks, and separately across those on the *original*
critical path. These are accumulated task finish shifts, not sprint delay or a count of extra person-days worked.
Only tasks completed in both scenarios with the necessary dates and calendar are comparable; an unavailable-task
count makes clear when the sums are partial. Sick leave currently supplies sprint-level comparisons, not task-day sums.

The three differences are **not pieces of a total**. The replays start from the same observation, and their effects
can overlap: an overrun may interact with sickness, resource availability and downstream dependencies. Moreover,
all three replay the selected sprint in isolation, so a change can also reflect the scheduler's treatment of observed
gaps. Do not add the differences or convert them into percentages of total delay. They are modeled comparisons, not
proof that a factor caused the difference.

## Evidence sent to the model

`SprintSimulationBrief` combines formatted Quality Board details with three aggregate summaries. The full
contributor results also contain replayed per-task worklogs and, for overrun and cascading delay, individual finish
shifts; these details are not part of the aggregate simulation summaries.

There are two relevant presentation paths:

* **Sprint Summary in Insights:** `InsightsView` sends JSON containing a context label, sprint statistics, the
  simulation brief, and selected task facts such as task names, status, estimates and dates to
  `SprintInsightsGenerator.streamSprintSummary`. Its prompt asks the model to explain the status and interpret
  the modeled results and unavailable values.
* **Assistant simulation tool:** `SprintTools.explainSprintSimulation` returns
  `BurndownNarrativeGenerator.describeSimulation` to the assistant. This supplies formatted Quality Board details,
  aggregate scenario evidence and instructions to distinguish observed and modeled values, avoid unsupported
  claims, and not add overlapping contributions. The formatted evidence includes sprint, feature and version names,
  but not task names, user identities or individual worklogs. `generateWithSimulation` is another entry point that
  sends the same formatted evidence directly to a chat model.

The distinction matters for privacy: the aggregate simulation summaries omit task identities and worklogs, but the
selected-sprint Insights JSON **does include task names and task facts**. Neither should be described as a guarantee
that all project-identifying information is removed.

### Visualization caveat

`BurndownNarrativeGenerator` currently asks for pie charts of the three contributions even though its interpretation
instructions say the independent comparisons overlap. Those requests are in tension: a pie chart implies mutually
exclusive parts of a whole and can also misrepresent negative or unavailable values. Prefer a labeled comparison
table or separate signed bars per scenario; neither should imply that the bars add up to the sprint delay. This is a
documentation of the current prompt, not a claim that the prompt already prevents misleading charts.

## Boundaries and verification

The cutoff is the reporting date, excluded from replayed work; remaining estimates and observed worklogs are the
available workload, not knowledge of future actual work. The replay is a simplified schedule under its stated
assumptions, not a reconstruction of every interruption or a forecast guaranteed to occur. Read the underlying
Quality Board and Gantt data alongside the narrative.

The contributor integration tests compare replayed results with separately generated, seeded reference snapshots:
`SickLeaveSimulationIT`, `OverrunSimulationIT` and `CascadingDelaySimulationIT`. These validate the modeled scenarios
against controlled synthetic schedules; they do not prove causal attribution in real projects.

Implementation: `service/insights/SprintExplanationService`, `ContributorUtil`, `simulator/WorklogReplaySimulator`,
`ai/insights/BurndownNarrativeGenerator`, `ai/insights/SprintInsightsGenerator` and `ui/view/InsightsView`.
