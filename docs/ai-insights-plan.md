# Ai Insights Plan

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

# How to Find the Root Cause

for every task in the sprint, we need to find the root cause of the delay. This can be done by following the
dependencies
to other sprints and checking the status of the tasks in those sprints. If a task is delayed because the resource was
busy with another task in another sprint, we need to check the status of that task and see if it was delayed because of
a sick-leave or an overrun task .
There is always the possibility of a unknown delay. This happens when a task is not started on time, but we have no data
why. It could be as simple as a unscheduled day-long meeting.

We then can group the root causes by task and cause and the amount of estimated delay and schedule delay.
