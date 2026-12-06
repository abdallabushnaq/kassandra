# Cascading Delays Insights: Proposed Design

**Status:** Implemented.

## Goal

Estimate how much a sprint's work may have been delayed because its resources were still working on other sprints.
For example, a developer was scheduled to start a task in sprint B on Monday, but an overrun in sprint A kept the
developer busy until Wednesday. The delayed start can also delay tasks that depend on the sprint B task.

The proposed implementation has two parts:

1. Generate synthetic worklogs that can reproduce cross-sprint resource contention.
2. Compare an observed sprint with a replay in which that sprint does not compete for resources with other sprints.

The replay is a counterfactual estimate, not a reconstruction of what necessarily happened. In particular, the
selected sprint alone does not establish whether another sprint actually occupied a resource.

## Existing behavior

`BurnDownUtil` generates worklogs for one sprint at a time. Its `userWorkToday` map prevents a user from exceeding
daily capacity within that sprint, but it is discarded before the next sprint is generated. Thus two sprints can
both use the same person's full capacity on the same day.

`SickLeaveImpactContributor.evaluateWithSimulation()` compares the selected sprint's Quality Board metrics with a
replay of its worklogs without sick leave. `WorklogReplaySimulator` retains worklog durations, task starts,
calendars, daily capacity and predecessor constraints while recalculating work dates. `AppliedReplay` temporarily
applies the replay to calculate the sprint metrics and restores the original state afterwards.

`OverrunImpactContributor` also reports working-day finish shifts summed across comparable tasks. These task-day
sums and the Quality Board metric differences are different measures and must not be presented as interchangeable.

## Worklog generation

### Configuration

Add a boolean `resourceContention` field to `RandomCase`, defaulting to `false`. Its builder and `copyBuilder()`
must preserve the value. The enabled setting must distinguish the generated snapshot name from the disabled one;
the disabled name should remain unchanged so existing cached snapshots and tests keep their current behavior.

Both settings use the same chronological traversal. When disabled, daily user capacity remains separate per sprint;
when enabled, it is shared across sprints. Preserve the existing random sequence and disabled-mode behavior.

### Chronological traversal

Generate work chronologically across all participating sprints, rather than completing one sprint's entire timeline
before processing the next:

1. Choose each sprint's overrun factor and initialize task effort in the same stable sprint and task order as the
   existing generator. Preserve the seeded random inputs across the enabled and disabled scenarios.
2. Starting with the earliest sprint start, iterate one day at a time through the existing exclusive `now` cutoff.
3. Use a single `userWorkToday` map across sprints for that day when enabled; otherwise use a separate map per
   sprint. Reset the maps on the next day.
4. Visit sprints by planned start, preserving their generated order when starts match, and retain the existing
   task order and predecessor rules within each sprint.
5. Apply each task's planned start, working calendar, task-day limit, assignee availability and remaining effort.
   Record only the work that fits the remaining user capacity.
6. Recalculate and persist each sprint and its buffered worklogs after generation.

If work in an earlier sprint overruns into the next sprint's planned period, it consumes the shared user's capacity
first; the later sprint can use the remainder or wait for another day. Shared capacity also applies when two
independently planned sprints overlap. That broader contention is intentional for the enabled simulation.

For example, suppose a user has 7.5 hours of capacity on Tuesday. If sprint A consumes 5 hours, an eligible task in
sprint B can consume at most the remaining 2.5 hours. If sprint A consumes the whole day, sprint B waits.

The scheduler must not rely on sprint generation order as a substitute for chronological iteration: an earlier
sprint's work may continue after a later sprint has started. It must also avoid changing plans, injecting extra
random draws, or leaking shared capacity into the disabled mode. Draw randomized workloads before the daily loop;
equal task traversal alone would not ensure matching random values if future draws depended on task eligibility.

## Isolated-sprint replay

### API and inputs

Introduce a Spring component with the same entry-point shape as the existing contributors:

```java
CascadingDelaySimulationImpact evaluateWithSimulation(Sprint sprint, LocalDateTime now)
```

The input is the already loaded selected sprint, including its tasks, worklogs, user calendars and dependencies.
`now` is the exclusive worklog replay cutoff and the reporting time for the Quality Board metrics. The contributor
does not load other sprints or persist changes.

Reuse or carefully extend the existing worklog replay machinery instead of duplicating its scheduling rules. The
new replay retains sickness and planned leave, keeps observed work and remaining estimates, and removes only *modeled
external-sprint capacity competition*. It continues to enforce competition among tasks within the selected
sprint, as well as planned task starts, predecessor completion and daily task and resource limits.

In practice, the existing replay already schedules the selected sprint in isolation. Expose that scenario
explicitly rather than mislabeling the applied worklogs as an overrun-free replay. Any shared replay API changes
must preserve the existing sick-leave and overrun behavior.

The replay follows this sequence:

1. Capture the original Quality Board delay metrics and the task states needed for comparison.
2. Replay the selected sprint from its planned starts through the cutoff, without reserving capacity for work on
   other sprints. Preserve source worklog durations and ordering, then use remaining estimates as the existing
   simulator does.
3. Temporarily apply the replay using the original calendars and recalculate the same Quality Board metrics.
4. Compare original and replayed results, then restore task, sprint, worklog and calendar state, including on failure.

Because this input does not include other sprints' worklogs, the replay cannot identify which sprint occupied a
person or prove that any occupation occurred. It may also move work earlier when the observed gap had another
cause, such as an unrecorded interruption. The result is therefore an **isolated-sprint counterfactual**, not a
confirmed attribution of cascading delays to external contention. A future evidence-based detector would need appropriately authorized,
cross-sprint allocation and worklog data; it is not part of this proposal.

### Results and units

`CascadingDelaySimulationImpact` should carry the replay result and two separately labeled sets of comparisons:

| Result                                  | Calculation                                         | Meaning                                                             |
|-----------------------------------------|-----------------------------------------------------|---------------------------------------------------------------------|
| Quality Board effort-delay difference   | Original effort delay minus replay effort delay     | Change in the existing sprint-level effort-delay metric             |
| Quality Board schedule-delay difference | Original schedule delay minus replay schedule delay | Change in the existing sprint-level schedule-delay metric           |
| Task effort-delay sum                   | Sum of comparable task finish shifts                | Accumulated working-day shifts across cost-impacting tasks          |
| Task schedule-delay sum                 | Sum of comparable critical-task finish shifts       | Accumulated working-day shifts across critical cost-impacting tasks |

The Quality Board calculations retain the existing completed-versus-ongoing sprint rules. They are reported in
`Duration`; a schedule value can be unavailable if the existing formula cannot calculate it.

For each comparable task, calculate the signed number of working days between the replayed final worklog date and
the original final worklog date, using the task's effective calendar. A positive shift means the original task
finished later. Preserve negative results rather than silently clamping them. Determine critical membership from
the original sprint, not from a recalculated counterfactual critical path.

For example, if two completed tasks finished respectively two and three working days later in the original run,
the task effort-delay sum is five task-days. If only the first task was critical, the task schedule-delay sum is
two task-days. Neither number necessarily equals the shift in the sprint release date.

### Unfinished tasks

A last worklog is a finish date only when the task has no remaining effort. Compare finish shifts only when the
original and replay both completed the task and both finish dates and the task calendar are available. Otherwise,
increment an unavailable-task count and omit that task from the sums. The returned sums are explicitly **partial**
when the count is nonzero; they must not be displayed as the total for all tasks.

For example, if a task is unfinished in the original sprint but finished on Monday in the replay, its original
finish date is unknown. Assigning a zero shift would incorrectly suggest that the task had no delay. Its unfinished
work still participates in the replay and in the sprint-level Quality Board comparison where that comparison is
available.

## Integration and presentation

`SprintExplanationService.explainWithSimulation()` will call the new contributor independently from the existing
sick-leave and overrun simulations. Add an aggregate cascading-delay summary to `SprintSimulationBrief`, and include it
in the `BurndownNarrativeGenerator` evidence and selected-sprint summary used by `InsightsView`.

The summary must identify this as an isolated-sprint scenario and include unavailable coverage. It must not claim
that a specific external sprint caused the measured shift. Sick leave, overrun and contention scenarios can
interact, so their independent differences can overlap and must not be summed as a breakdown of total delay.

Changes to AI evidence should preserve the existing privacy boundary: no additional sprint names, user identities
or other cross-project information are loaded or sent to the model.

## Validation

Add a `CascadingDelaySimulationIT` following the paired-snapshot approach in `SickLeaveSimulationIT`:

1. Restore the same clean database before each scenario.
2. Generate a reference with `resourceContention=false` and an observed scenario with it enabled. Use the same
   seed, plans, sickness settings, overrun settings and cutoff.
3. Ensure the fixture includes a real earlier-sprint overrun that overlaps a later sprint's work for the same
   user. Assert that the enabled scenario actually changes work timing; otherwise a passing comparison could be
   vacuous.
4. Compare task identities by stable keys, not generated IDs. Compare the observed sprint's replay with the
   reference worklogs, task states and Quality Board effort and schedule delays. Check the original-minus-replay
   differences and the task-day sums separately.
5. Generate diagnostics comparable to the existing simulation tests when a mismatch needs investigation.

The reference and observed snapshots must represent the same task workloads. For tasks not yet started in the
observed snapshot, a future overrun may not be observable from stored worklogs and remaining estimates; the
fixture must avoid requiring the replay to invent that information. Where completion or input data is not
comparable, test the unavailable result explicitly rather than asserting equality.

Add focused coverage for shared users across sprints, partial-day capacity, non-overlapping users, dependencies,
working and non-working days, completed and unfinished tasks, deterministic ordering, and restoration after replay.
Run existing insight and worklog-generator tests to verify that disabled mode, sick-leave replay and overrun replay
retain their behavior.

## Limitations

- The counterfactual assumes the selected sprint can use available capacity as soon as its plan and dependencies
  permit. It does not distinguish external contention from other reasons that observed work started late.
- Replayed remaining estimates are current estimates, not knowledge of future actual work. An unstarted task's
  eventual workload cannot be recovered from an observed snapshot alone.
- The task-day sums require comparable completions and can be partial. Quality Board differences describe different
  sprint-level metrics; neither set proves causation.
- No historical cross-sprint allocation evidence, identification of a blocking sprint, or causal attribution is
  proposed here.
