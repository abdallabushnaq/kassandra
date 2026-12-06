# Ai Insights Plan

# Cascading Delay Root Cause

Cascading-Delays is actually not a root cause.
To find the root cause we need to follow the dependencies to other sprints to find the actual cause.
This might be:

1. sick-leave of the resource in another sprint.
2. Overrun task with underestimated effort in another sprint.
3. Unknown. The resource did not start the task burndown in-time, but we have no data why. Could be as simple as a
   unscheduled day-long meeting.

As an example, we find Task `T-1` in sprint `London` to have delay because the resource was busy working on Task `T-13`
in
sprint `Luna`, which was delayed because the same resource was working on Task `T-10` also in `Luna`, which had a
dependency
to Task `T-7` in sprint `Gaya`, but the resource on that task was on sick-leave for 4 days.

```mermaid
gantt
    title Test input and independent reference
    dateFormat YYYY-MM-DD
    excludes weekends
    axisFormat %a %d
    tickInterval 1day
    todayMarker off
    now: vert, cutoff, 2026-1-16, 0d
    section Gaya
        T-7: g1, 2026-01-05, 1d
    section Frankfurt
        T-10: f1, after g1, 1d
        T-13: f2, after f1, 1d
    section London
        T-1: a3, after f2, 2d
```

```mermaid
gantt
    title Test input and independent reference
    dateFormat YYYY-MM-DD
    excludes weekends
    axisFormat %a %d
    tickInterval 1day
    todayMarker off
    now: vert, cutoff, 2026-1-16, 0d
    section Gaya
        T-7: crit, g1, 2026-01-05, 5d
    section Frankfurt
        T-10: crit, f1, after g1, 1d
        T-13: crit, f2, after f1, 1d
    section London
        T-1: crit, a3, after f2, 2d
```

The cause of all these Cascading-Delays is actually the sick-leave of the resource in sprint `Gaya`. The other delays
are just a consequence of that root cause.

## How to Find the Root Cause

for every task in the sprint, we need to find the root cause of the delay. This can be done by following the
dependencies
to other sprints and checking the status of the tasks in those sprints. If a task is delayed because the resource was
busy with another task in another sprint, we need to check the status of that task and see if it was delayed because of
a sick-leave or an overrun task .
There is always the possibility of a unknown delay. This happens when a task is not started on time, but we have no data
why. It could be as simple as a unscheduled day-long meeting.

We then can group the root causes by task and cause and the amount of estimated delay and schedule delay.

## How to Test

TBD

# Add Overrun Cause Analysis

Currently, our overrun contributor can detect and measure delay contribution caused by overrunning tasks, that is tasks
which effort was underestimated.
There can be many reasons for an overrun, the 10 most common reasons are:

1. **Unrealistic estimates**: Tasks are scoped around best-case scenarios rather than real-world effort.
2. **Scope creep**: Extra features or requirements sneak in without adjusting the deadline or budget.
3. **Unclear requirements**: Ambiguous specs or shifting goals force teams to guess or redo work.
4. **Poor planning and sequencing**: Hidden dependencies and overlooked steps stall tasks mid-stream.
5. **Context switching**: Jumping between too many tasks or projects drains focus and slows execution.
6. **Communication gaps**: Missed updates, slow approvals, or unclear ownership leave tasks waiting.
7. **Rework and quality issues**: Bugs, oversights, or late feedback require repeating work that was thought done.
8. **Unplanned risks**: Technical snags, vendor delays, or external hiccups hit with no contingency plan.
9. **Weak progress tracking**: Delays go unnoticed until late, leaving little time or slack to recover.

We want to try to analyze the cause using developer comments as a base.
Every time a developer logs his work and he changes the effort estimation, he can add a comment why he is changing the
estimation.
We will list, group and then analyze these comments to find the root cause of the overrun. We will then be able to group
the root causes by task and cause and the amount of estimated delay and schedule delay.
An LLM will be used to group the comments to one of the 10 groups we listed above.
This will give the project manager a better understanding of the root causes of the overruns and help him to take
corrective actions.
These groups will be mapped to resources and tasks, so that the PM can ask detailed questions to the correct resource if
needed.

Example result

1. **Unrealistic estimates**: T-1, 1d effort delay, 1d schedule delay.
2. **Unclear requirements**: T-2, T-5, 5d effort delay, 3d schedule delay.
3. **Communication gaps**: T-2, T-10, 3d effort delay, 1d schedule delay.

```mermaid
pie
    title Effort Delay
    "Unrealistic estimates": 1
    "Unclear requirements": 5
    "Communication gaps": 3

```

```mermaid
pie
    title Effort Delay
    "Unrealistic estimates": 1
    "Unclear requirements": 3
    "Communication gaps": 1

```

```mermaid
xychart
    title "Effort Delay"
x-axis [Unrealistic estimates, Unclear requirements, Communication gaps]
y-axis "Effort Delay/PD" 0 --> 10
bar [1, 5, 3]
```

```mermaid
xychart
    title "Scheduled Delay"
x-axis [Unrealistic estimates, Unclear requirements, Communication gaps]
y-axis "Schedule Delay/PD" 0 --> 10
bar [1, 3, 1]
```
