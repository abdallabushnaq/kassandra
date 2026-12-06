cascading delays is actually not a root cause.
To find the root cause we need to follow the dependencies to other sprints to find the actual cause.
This might be:

1. sick-leave of the resource in another sprint.
2. Overrun task with underestimated effort in another sprint.
3. Unknown. The resource did not start the task burndown in-time, but we have no data why. Could be as simple as a
   unscheduled day-long meeting.

As an example, we find Task `T-1` in sprint London to have delay because the resource was busy working on Task `T-13` in
sprint Luna, which was delayed because the same resource was working on Task `T-10` also in Luna, which had a dependency
to Task `T-7` in sprint Gaya, but the resource on that task was on sick-leave for 4 days.

| Gaya       | Luna            | Luna            | London          |
|------------|-----------------|-----------------|-----------------|
| T-7        | T-10            | T-13            |                 |
| Sick-leave | cascading-delay | cascading-delay | cascading-delay |


