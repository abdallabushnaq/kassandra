# Cascading delay: isolated-sprint replay

## The question

A person assigned to sprint B may still be busy with sprint A when B is ready to start. Work in B can begin later,
and its successors can also move. This is one possible cascading delay across sprints, but the selected sprint's
worklogs alone do not tell us why a gap occurred.

The contributor asks: **how would this sprint's measured delays change if its work were replayed in isolation, with
no capacity reserved for other sprints?** It does not inspect the other sprints or identify a blocking assignment.

## Example

The following is an illustrative schedule, not a measured result. Assume full-day tasks, one shared person, and B2
depends on B1. B1 and B2 are eligible from Monday; their planned starts do not otherwise block the replay. Sprint A
was planned to finish before Monday, but its task exceeded its maximum estimate and overran into Monday and Tuesday.
That unplanned extra work is red. In the isolated scenario it does not reserve the person's capacity. The external
bar explains this example and is **not input to the contributor**; in a real sprint the cause of the gap is unknown.

Each axis tick marks the **start** of a date. A one-day bar from Wednesday's tick to Thursday's tick represents
Wednesday's work, not work on Thursday. Mermaid's `crit` style makes the overrun red here; it does not assert that
the task is on a calculated critical path.

```mermaid
gantt
    title Observed versus isolated sprint B
    dateFormat YYYY-MM-DD
    excludes weekends
    axisFormat %a %d
    tickInterval 1day
    todayMarker off
    section Observed
        Sprint A unplanned overrun: crit, a, 2026-01-05, 2d
        B1 observed: b1, 2026-01-07, 2d
        B2 observed: b2, 2026-01-09, 1d
    section Isolated replay
        B1 replay: i1, 2026-01-05, 2d
        B2 replay: i2, 2026-01-07, 1d
```

B1 finishes two working days earlier in the replay; B2 also finishes two working days earlier because its predecessor
is ready earlier. Their sum is four task-days, even though B2, the last task in this example, finishes only two working
days earlier. Neither number is automatically the Quality Board's schedule-delay difference.

## How the replay works

1. Measure the selected sprint's original effort and schedule delays at the reporting time.
2. Reset its task progress for simulation. Keep each task's chronological worklog durations, its current remaining
   estimate, task ordering, planned start, original calendar, availability and dependencies.
3. Iterate from the sprint start to the **exclusive reporting date**. On each working day, schedule eligible
   cost-impacting tasks subject to predecessor completion, task-day limits and shared user capacity **within this
   sprint**. Worklog durations can be split and their dates move. After recorded work, available capacity works down
   the remaining estimate through the cutoff.
4. No other sprint's worklogs are loaded or capacity reserved. Sick leave, planned leave and overrun remain in the
   inputs. Apply the replay temporarily, recalculate the same Quality Board metrics, and restore the original state.

This is not merely subtracting known external work from a calendar: the source snapshot does not contain that
evidence. The replay assumes eligible work proceeds when modeled capacity is available. It can therefore close a
gap caused by a meeting, an interruption, a late decision or another unmodeled constraint just as it could close a
gap caused by another sprint. It cannot prove external contention or name the responsible sprint.

## Why simulate instead of subtracting a delay?

There is no single external-delay duration to subtract. Even if an external absence were known, the same lost day
may delay a critical predecessor, be absorbed by slack, or cause a different task to use a shared person's capacity.
Calendars, partial days, planned starts and dependencies determine which work can move and when. A day-by-day replay
reapplies these rules to all eligible work; it is a mathematical model too, but avoids assuming a fixed one-for-one
relationship between a gap and the sprint outcome.

## Result and LLM summary

`CascadingDelaySimulationImpact` includes original and isolated Quality Board effort and schedule delays, their
signed **original minus isolated** differences, a map of comparable task finish shifts, their all-task and original
critical-task sums, an unavailable-task count and the detailed replay. Positive differences mean the original
reported delay was larger; negative differences are retained. An unavailable schedule metric yields an unavailable
difference.

For a task shift, the contributor counts working dates on the **observed task calendar** between replay and observed
finish dates. A task is included only when both scenarios completed it and both finish dates and the calendar are
available. Thus the task-day sums can be partial and are not the sprint-level duration differences.

`CascadingDelaySummary`, included in the LLM's `SprintSimulationBrief`, contains isolated effort and schedule delays,
their signed differences, both task-day sums and the unavailable-task count. It omits the per-task map and replayed
worklogs. The model should describe an isolated-sprint comparison, not assert that another sprint caused it.

## How the idea is checked

`CascadingDelaySimulationIT` uses an independently generated reference as the expected answer. The following
**illustrative** chart shows its approach, not the exact dates or tasks of a particular test fixture. The cutoff is
the start of Friday: no Friday work is included. Both scenarios share one time axis; each date tick is the beginning
of that day and each full-day bar ends at the next day's tick.

**Observed snapshot: shared capacity enabled.** Sprint A's overrun uses the shared person on Monday and Tuesday.
Sprint B's B1 then takes Wednesday and Thursday; its successor B2 has no worklogs before the cutoff. The B2 bar
shows its one-day minimum remaining estimate, placed after the cutoff for illustration; it is not observed work or
a forecast of when the task will actually be done.

**Reference snapshot: shared capacity disabled.** Generate the same plans and seed from the same clean starting
database, but do not share capacity between sprints. A can still overrun: it simply does not reserve B's capacity.
B1 can therefore run on Monday and Tuesday and B2 can start on Wednesday.

```mermaid
gantt
    title Test input and independent reference
    dateFormat YYYY-MM-DD
    excludes weekends
    axisFormat %a %d
    tickInterval 1day
    todayMarker off
    section Observed
        A unplanned overrun: crit, a1, 2026-01-05, 2d
        B1 work: b1, 2026-01-07, 2d
        B2 minimum estimate - unstarted: active, b2, 2026-01-09, 1d
    section Reference
        A unplanned overrun: crit, a2, 2026-01-05, 2d
        B1 work: b3, 2026-01-05, 2d
        B2 minimum work: b4, 2026-01-07, 1d
```

In this example B2's minimum estimate is one day. In the observed snapshot B2 has not started, so the replay knows
only that minimum remaining estimate, not the task's eventual real workload. B2 may start earlier in the reference,
but the test explicitly makes its generated workload the same one-day minimum. Otherwise the generator might give
B2 a larger workload when it starts in the reference, and the test would compare a replay that cannot know that
future work with a reference that does. This adjustment is **test fixture alignment**, not a prediction that B2
will actually take one day. Since B2 has no observed finish, its finish shift is unavailable even if the replay
finishes it.

The test generates the contention snapshot first, records the keys of tasks with no worklogs, restores the clean
database and generates the reference with those keys fixed to their minimum estimates. It then:

1. Replays each observed sprint without external capacity competition.
2. Matches tasks by stable keys across the separately generated snapshots and compares replayed worklog dates and
   durations, worked and remaining effort, and sprint-level effort and schedule delays with the reference.
3. Checks the signed differences and comparable task-day sums, including the unavailable count, and requires at least
   one observed finish shift so the contention example is not vacuous. It also checks restoration of an unfinished
   task's original state.

The fixture enables generated overruns and disables sick leave; the comparison tests the isolated replay under
controlled assumptions, not attribution of a real-world gap to another sprint.

See [AI sprint insights](ai-insights-design.md) for the common metrics, LLM paths and non-additivity of scenarios.
