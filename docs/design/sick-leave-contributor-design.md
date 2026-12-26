# Sick leave: sickness-free replay

## The question

An unplanned sick day can remove capacity from a task, push a successor later and change competition for shared
resources. But a sick day on a weekend, holiday, outside the period when work is eligible, or on work with enough
slack need not move the sprint's finish. Conversely, a shifted task can encounter another non-working day later.

The contributor asks: **how would the sprint's measured delays change if recorded sick days were not absences?**
This is a counterfactual scheduling estimate, not a judgment about people or proof that sickness alone caused a delay.

## Example

Assume one full-time person, full-day tasks and B dependent on A. A needs two working days and B needs one. A starts
Monday; the person is sick on Tuesday. Bars represent work, not the Quality Board delay values. Each tick marks the
start of a date: the resumed-work bar from Wednesday's tick to Thursday's tick represents Wednesday's work, not work
on Thursday. Mermaid's `crit` style highlights the sick day in red; it does not establish critical-path membership.

```mermaid
gantt
    title Observed work versus sickness-free replay
    dateFormat YYYY-MM-DD
    excludes weekends
    axisFormat %a %d
    tickInterval 1day
    todayMarker off
    section Observed
        A first day: a1, 2026-01-05, 1d
        Sick day: crit, sick, 2026-01-06, 1d
        A resumed: a2, 2026-01-07, 1d
        B observed: b1, 2026-01-08, 1d
    section Sickness-free replay
        A replay: a3, 2026-01-05, 2d
        B replay: b2, 2026-01-07, 1d
```

The absence moves both A and its dependent B in this illustration, although the final task moves only one working
day. With independent tasks, slack or a different calendar, the sprint-level result could be different or unchanged.
The current sick-leave contributor does **not** return accumulated task-day sums.

## How the replay works

1. Measure the observed sprint's effort and schedule delays at the reporting time.
2. Create temporary user calendars with the same work weeks and other absences, but without sick-day records.
   Keep the workload: chronological source worklog durations plus current remaining estimates.
3. Reset progress and replay from the sprint start up to the exclusive reporting date. On each eligible working
   day, observe planned starts, dependency completion, task-day limits and shared user capacity within the sprint.
   Source durations can be split and move to earlier dates; once recorded durations are exhausted, the replay works
   down remaining estimates with available capacity.
4. Apply the replay and sickness-free calendars temporarily, recalculate the same Quality Board metrics and
   restore the original task, calendar and sprint state. No worklogs or calendars are persisted.

Original overrun is not capped, and other leave is not removed. As with all three scenarios, no external sprint
worklogs reserve capacity in the replay. Thus moving an observed worklog does not independently prove a particular
sick day caused that move; the counterfactual also relies on the replay's assumptions about available work and
unrecorded interruptions.

## Why simulate instead of counting sick days?

Counting sick days assumes each absence affects eligible work and shifts the sprint by the same amount. Whether a
day matters depends on the person's calendar and workload, task starts, predecessor completion, competing work and
available slack. In particular, a delay on a critical path can move the sprint finish, while even a week's delay on
a parallel task can have **zero effect on the finish** if that task still finishes before the path determining
completion. If the delay consumes all its slack and pushes it beyond that path, the formerly noncritical task can
become critical and determine the new finish. A shifted task can also meet later absences or move across weekends.

The day-by-day replay applies these constraints to the sickness-free workload instead of treating every absence as
a fixed delay; its resulting metrics are then compared with those of the observed sprint. It replays all eligible
cost-impacting tasks, not just those originally marked critical. The sick-leave result compares sprint-level
Quality Board metrics; it does not explicitly calculate a new critical path or sum critical-task shifts. For ongoing
sprints, the reported schedule delay is measured against the plan rather than as a change in finish date. The replay remains
a simplified model, not an alternative history known to be true. The
[overview example](ai-insights-design.md#why-the-factors-need-a-replay) illustrates a delayed parallel task.

## Result and LLM summary

`SickLeaveSimulationImpact` contains the original and sickness-free Quality Board effort and schedule delays, their
signed **original minus sickness-free** differences and the detailed replay. A positive difference means the original
metric was higher; a negative one means the replay metric was higher. If either schedule value is unavailable, the
schedule difference is unavailable rather than zero.

`SickLeaveSummary` holds the same six aggregate duration values but not the replay worklogs. The formatted assistant
evidence presents the sickness-free values and signed differences alongside the observed Quality Board details;
the selected-sprint JSON includes the summary itself. No individual affected person, sick-day list or task-day sum is
provided by this contributor summary. The model should describe the comparison as an estimate and avoid claiming
that sick leave was the sole cause.

## How the idea is checked

`SickLeaveSimulationIT` compares a sickness-free replay with an independently generated no-sickness reference.
The following **illustrative** chart shows the idea rather than the exact tasks or dates of a fixture. The cutoff is
the start of Friday, so no Friday work is included. Both scenarios share one time axis, and each date tick marks the
beginning of that day.

**Observed snapshot: sick leave enabled.** A needs two days; Tuesday's absence interrupts it. Its successor B waits
until A has finished.

**Reference snapshot: no sick leave.** Generate the same plans and seed from the same clean database, without
the sick-day absence. A can use Tuesday and B can consequently use Wednesday.

```mermaid
gantt
    title Test input and independent reference
    dateFormat YYYY-MM-DD
    excludes weekends
    axisFormat %a %d
    tickInterval 1day
    todayMarker off
    section Observed
        A first day: a1, 2026-01-05, 1d
        Sick day: crit, s, 2026-01-06, 1d
        A resumed: a2, 2026-01-07, 1d
        B work: b1, 2026-01-08, 1d
    section Reference
        A work: a3, 2026-01-05, 2d
        B work: b2, 2026-01-07, 1d
```

The test generates the reference with zero sick-sprint probability, restores the initial database and generates the
observed snapshot with sick leave enabled for eligible sprints. Overrun generation is disabled in both. It then:

1. Runs the sickness-free replay on each observed sprint and matches tasks to the reference by stable key.
2. Compares replayed worklog dates and durations, worked and remaining effort, and effort and schedule delays with
   independently calculated reference values. It requires a worklog timing shift so the fixture exercises sickness.
3. Checks that the reported differences equal original minus replay, and writes reference, observed and replay
   diagnostics for inspection.

The reference provides a known answer under controlled synthetic assumptions; agreement does not prove that
individual real-world absences caused the observed differences.

See [AI sprint insights](ai-insights-design.md) for common metrics, LLM paths and why independent contributions
must not be added.
