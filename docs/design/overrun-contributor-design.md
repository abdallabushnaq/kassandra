# Overrun: maximum-estimate replay

## The question

An estimate overrun occurs when the work needed for a task exceeds its maximum effort estimate. Extra work can
consume capacity that would otherwise be available for other tasks; successors can also wait longer. The amount
over the estimate is effort, however, not necessarily an equal change in sprint schedule delay.

The contributor asks: **how would the sprint's measured delays change if eligible tasks needed no more than their
maximum estimates?** This is a modeled alternative, not a claim that the actual work was unnecessary or avoidable.

## Example

Assume one full-time person, working one task per day, with B dependent on A. A has a two-day maximum estimate but
actually needs three days. The full-day bars show work, not the Quality Board delay values. Each tick marks the start
of a date: the bar from Wednesday's tick to Thursday's tick represents Wednesday's work, not work on Thursday.
Mermaid's `crit` style highlights the overrun in red; it does not establish critical-path membership.

```mermaid
gantt
    title Observed work versus maximum-capped replay
    dateFormat YYYY-MM-DD
    excludes weekends
    axisFormat %a %d
    tickInterval 1day
    todayMarker off
    section Observed
        A within maximum: a1, 2026-01-05, 2d
        A overrun: crit, a2, 2026-01-07, 1d
        B observed: b1, 2026-01-08, 1d
    section Maximum-capped replay
        A capped: a3, 2026-01-05, 2d
        B replay: b2, 2026-01-07, 1d
```

In this simplified example A and B each finish one working day earlier, giving two task-days of finish shifts. The
last task finishes one day earlier, not two. A different dependency graph, available capacity or calendar could
absorb or propagate the extra work differently.

## How the replay works

1. Measure the original sprint's effort and schedule delays at the reporting time.
2. For each eligible cost-impacting task, compute its known workload as chronological logged work plus its current
   remaining estimate. Cap that total at the task's maximum; never add work to reach the maximum. Keep the earliest
   worklog durations up to the cap, splitting the last retained duration if necessary; discard later excess from
   the counterfactual.
3. Reset progress and replay from the sprint start through the exclusive reporting date, respecting original
   calendars, planned starts, task ordering, dependencies, task-day limits and within-sprint user capacity. The
   scheduler can use freed capacity for other eligible work. Remaining estimates are worked down after the retained
   source worklogs.
4. Temporarily apply the resulting worklogs and task state, calculate the same Quality Board metrics, and restore
   the original sprint. The replay does not persist changes.

The cap applies to **logged plus remaining** effort, not just already observed work above the maximum. An unstarted
task's remaining estimate is all that is known; the replay cannot invent a future overrun. If no eligible workload
exceeds its maximum, the simulator returns the original worklogs and state unchanged instead of inventing an impact
by moving unrelated work. If an eligible task lacks a positive maximum, `SprintExplanationService` marks this
scenario unavailable and supplies a reason rather than reporting zero.

## Why simulate instead of subtracting the overrun?

Subtracting excess effort from the sprint's delay assumes that extra work lies on the relevant path and maps directly
to elapsed time. It may instead use slack, share capacity with another task, block a predecessor chain, cross a
weekend or interact with part-time availability. Replaying all tasks makes the knock-on effects follow the scheduling
rules. The simulation remains a model based on known work and current estimates, not an exact alternative history.

## Result and LLM summary

`OverrunSimulationImpact` contains the original and capped Quality Board effort and schedule delays, their signed
**original minus capped** differences, individual comparable task finish shifts, their all-task and original
critical-task sums, an unavailable-task count and the detailed replay. A positive difference means the original
metric was higher; a negative one means the replay metric was higher. Missing schedule values remain unavailable.

The task sums count signed working-date finish shifts on each observed task calendar, not hours of overrun and not
the change in sprint release date. Only cost-impacting tasks completed in both runs with the necessary finish dates
and calendar are comparable. If tasks are unavailable, the sums are partial.

`OverrunSummary` supplies the capped effort and schedule delays, both signed differences, the two task-day sums,
the unavailable-task count and, when needed, the reason the scenario is unavailable. The detailed replay and
individual task shifts are not in this aggregate. The LLM should explain the maximum-capped scenario without
claiming the difference proves causation.

## How the idea is checked

`OverrunSimulationIT` compares a replay with an independently generated maximum-capped reference. The following
**illustrative** chart shows the idea rather than the precise tasks or dates of a fixture. The cutoff is the start
of Thursday, so no Thursday work is included. Both scenarios share one time axis, and each date tick marks the
beginning of that day.

**Observed snapshot: overrun retained.** A's maximum is two days, but three days of work are logged. B depends on A
and has no worklogs before the cutoff. Its one-day bar shows the minimum remaining estimate, placed after the
cutoff for illustration; it is not observed work or a forecast of when B will actually be done.

**Reference snapshot: workload capped.** Starting from the same clean database, seed and plans, generate a
counterfactual where no task exceeds its maximum. A uses two days, leaving Wednesday for B.

```mermaid
gantt
    title Test input and independent reference
    dateFormat YYYY-MM-DD
    excludes weekends
    axisFormat %a %d
    tickInterval 1day
    todayMarker off
    section Observed
        A within maximum: a1, 2026-01-05, 2d
        A overrun: crit, a2, 2026-01-07, 1d
        B minimum estimate - unstarted: active, b1, 2026-01-08, 1d
    section Reference
        A capped: a3, 2026-01-05, 2d
        B minimum work: b2, 2026-01-07, 1d
```

Suppose B's minimum estimate is one day and its maximum is three. The observed B has not started, so the replay
only knows its one-day remaining estimate; it cannot know whether B will eventually need three days or even overrun.
Because B can start earlier in the reference, the test fixes its generated workload to that same one-day minimum,
not the unknown future workload. This makes the reference a fair comparison with the information available to the
replay; it does **not** assert that B's eventual real effort will be one day. B has no observed finish and therefore
cannot contribute a comparable task finish shift even if the replay completes it.

The test generates the observed snapshot first, finds cost-impacting tasks with no worklogs, restores the initial
database and generates the capped reference with those task keys fixed to their minimum estimates. Sick-leave
generation is disabled in both snapshots. It runs the contributor on the observed sprint, compares replayed effort
and schedule delays with independently recalculated reference metrics, and checks that each reported contribution
is original minus replay where available. It also writes original, reference and replay diagnostics to help inspect
a mismatch. This test checks the modeled comparison, not whether real overrun was avoidable.

See [AI sprint insights](ai-insights-design.md) for common metrics, LLM paths and why independent contributions
must not be added.
