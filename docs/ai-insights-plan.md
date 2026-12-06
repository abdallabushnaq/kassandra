# Ai Insights

You have 3 contributing factors to find the root cause of a sprint delay.
Use a mermaid pie chart to show which one is contributing how much to the total effort delay.
Use a mermaid pie chart to show which one is contributing how much to the total schedule delay.

Can you think of other mermaid charts that you can use to illustrate the current data to the user?

## New Direction

Create as many insights as possible using java, then ask the model to summarize it focusing on the most important
insights and describing it to someone missing context.

# Resource Bottleneck Detection and Evaluation

Let's write a service that detects impact of resources bottlenecks to a given sprint.
With resource bottlenecks, we mean that a resource cannot start to work on task B of sprint B because it is still
busy working on task A in sprint A.

We measure sprint impact by 2 different values:

1. Schedule-Delay caused by this factor (sum of delay of all tasks on the critical path).
2. Effort-Delay caused by this factor (sum of delay of all tasks).

It will need to replay all work simulating a scenario where the resource can start immediately. This will lead to a new
schedule, and we can compare the new schedule with the resource bottleneck schedule to find the delay caused by resource
bottleneck.

## How to Test

Take a look at SickLeaveImpactContributor.evaluateWithSimulation() is used by BurndownExplanationService to try to find
the root cause of a delay in a sprint.

SickLeaveSimulationIT tests accuracy of SickLeaveImpactContributor.evaluateWithSimulation().
SickLeaveSimulationIT restores 2 synthetic data snapshots.
A. sprints with 0% sick-leave-probability and 0% delay-probability.
B. sprints with 100% sick-leave-probability and 0% delay-probability.

Then we run our sick-leave simulation using db B. This tries to simulate what would have happened if nobody got sick.
Then we compare the replay with the reference sprint and expect both to have same effort delay and schedule delay.

We now want to add a new root cause finder: BottleneckImpactContributor. It will use the same approach as
SickLeaveImpactContributor but instead of sick-leave, it will use resource-bottleneck as the root cause.

We need a new RandomCase field that enabes/disables resource bottleneck simulation. This will be used to generate 2
different snapshots.

We need to adapt our worklog simulator to allow overrunning sprints to have an impact on next sprints.
Currently, we keep track of user workload in userWorkToday in BurnDownUtil, but only per sprint.
So, if a resource has to work longer on sprint A, but was planned to work immediately after that on sprint B, we
currently do not take this bottleneck into consideration in our simulation.
If we disable this mode, everything should work as before. All existing tests related to insights should still work.
If we enable this mode, we need to keep track of user workload across sprints.

`BottleneckImpactContributor` compares the original sprint with an isolated-sprint replay that retains its
calendars, workload, planned starts and within-sprint dependencies. It reports Quality Board metric differences
separately from working-day finish shifts summed across comparable completed tasks and critical tasks. Unfinished
tasks are counted as unavailable, so the task-day sums can be partial.

This replay does not inspect other sprints and cannot establish that external work caused a delay. Other reasons for
work starting late can also produce a difference. The independent sick-leave, overrun and isolated-sprint comparisons
can overlap and must not be added together. Synthetic worklog generation can enable shared daily capacity across
sprints with `RandomCase.resourceBottlenecks`; it remains disabled by default.

# Work Overrun Detection and Evaluation

Let's write a service that detects impact of work overrun to a given sprint.
With overrun, we mean that the max-effort-estimation for a task was still too optimistic and was exceeded causing
this task to delay. The delay will be propagated to all dependent tasks leading to a sprint delay.

We measure sprint impact by 2 different values:

1. Schedule-Delay caused by this factor (sum of delay of all tasks on the critical path).
2. Effort-Delay caused by this factor (sum of delay of all tasks).

It will need to replay all work using max maximum-estimated-effort (never more than the estimated maximum) and drop the
rest of the logged work. Instead, the same user can start working on the next task. This will lead to a new schedule and
we can compare the new schedule with the original schedule to find the delay caused by work overrun.

## How to Test

Take a look at SickLeaveImpactContributor.evaluateWithSimulation() is used by BurndownExplanationService to try to find
the root cause of a delay in a sprint.

SickLeaveSimulationIT tests accuracy of SickLeaveImpactContributor.evaluateWithSimulation().
SickLeaveSimulationIT restores 2 synthetic data snapshots.
A. sprints with 0% sick-leave-probability and 0% delay-probability.
B. sprints with 100% sick-leave-probability and 0% delay-probability.

Then we run our sick-leave simulation using db B. This tries to simulate what would have happened if nobody got sick.
Then we compare the replay with the reference sprint and expect both to have same effort delay and schedule delay.

We now want to add a new root cause finder: OverrunImpactContributor. It will use the same approach as
SickLeaveImpactContributor but instead of sick-leave, it will use work-overrun as the root cause. It will replay the
sprint using max maximum-estimated-effort and drop the rest of the logged work. Then we can compare the replay with the
maximum-capped reference sprint and expect both to have the same effort-delay and schedule-delay.

`OverrunImpactContributor` now compares the original sprint with a replay capped at each task's maximum, preserving
the original calendars and never adding effort beyond the observed work plus remaining estimate. The replay follows
the existing planned starts, task ordering, daily capacity and dependency rules; it is a counterfactual, not proof of
causation. The result separates Quality Board delay differences from working-day finish shifts summed across comparable
completed tasks (all tasks and critical tasks respectively). Unfinished tasks are reported as unavailable for those
sums.
The independent sick-leave and overrun contributions can overlap and should not be added together.

`OverrunSimulationIT` uses the same seeded overrun generation for both snapshots and caps the reference at the maximum.
Tasks without worklogs in the observed snapshot retain their minimum estimate in the reference: the real sprint has
no information about their eventual workload. This makes the comparison possible without inventing work.
Reports are written under `test-results/OverrunSimulationIT/<test-case>/<sprint>/`: each sprint has charts for the
reference, original and replay, paired task-summary CSVs, an impact JSON file, and a worklog comparison CSV for
every sprint user. User worklog files contain reference, simulation and original rows.

# Unplanned Sick-leave-Impact Detection and Evaluation

Let's write a service that detects impact of unplanned-sick-leave to a given sprint.
It will need to find the critical path (task.isCritical ()) and evaluate if the task-user-calendar has a sick-leave
record for any day of that task. This will delay the task by the number of days of sick-leave. The delay will be
propagated to all dependent tasks.
We measure sprint impact by 2 different values:

1. Schedule-Delay caused by this factor (sum of delay of all tasks on the critical path).
2. Effort-Delay caused by this factor (sum of delay of all tasks).

Let's use SnapshotLogGenerator.getSickDays to test if our detector found the correct days.
SprintInsightsGeneratorIT is using synthetic data from RandomCases with a sick-leave probability of 50% per sprint.
We could run the test with a probability of 0% to generate an alternative sprints that have no delay impact caused by
sick-leave.
This way we can test if our detection algorithm works correctly.

## Plan

write a test in SprintInsightsGeneratorIT that generates 2 different snapshots:

- One with 100% sick-leave probability and
- one with 0% sick-leave probability.

1. iterate over all sprints in the snapshot with the 100% probability.
2. calculate PrintImpact using the Sick-leave-Impact-Contributor.
3. test if our algorithm found all sick-leave days by comparing with SnapshotLogGenerator.getSickDays.
4. test if our algorithm calculated the impact correctly by comparing the results with the snapshot with 0% probability.

# History

SprintInsightsGenerator was a first try to generate insights from sprint data. We used the same data available to a
human project-manager on the QualityBoard view.
As input, we use List<SprintStatistics> and an elaborate prompt.
We are trying to give the AI model as much data as possible to analyze the sprint situation without overloading it with
data.
This try was not successful. Partly because we used a very small model (qwen3.8-27b) not capable of this kind of
thinking. But we are also not so sure about the whole approach. What is possible with a model of this small size?
The tests we run also lacked any actual meaning. How do we test such a feature? This needs to be solved too.

A human project-manager additionally to the QualityBoard panel can get more data from the charts.

1. check excessive unplanned overlapping sick leaves (resource drain) visible in the chart.
2. excessive tasks where actual work exceeded the maximum estimated work (underestimation) visible in the chart.
3. tasks that had to wait for their dependencies and therefore were delayed (domino effect) visible in the chart.
4. tasks that where not started in-time, because their resources where busy in other projects that where delayed
   (resource drain) visible in the chart.
5. The linear `Extrapolated Sprint Release Date` is overly optimistic in burn-down charts that have more resources
   burning down in teh beginning than in the end.
6. The linear `Extrapolated Sprint Release Date` is overly pessimistic in burn-down charts that have less resources
   burning down in the beginning than in the end.

We now want to try to use a little bit different strategy.

## Create as much insights as possible using java, then ask the model to summarize it focusing on the most important insights and describing it to someone missing context.

## Selected-sprint simulation

`SprintExplanationService.explainWithSimulation` combines Quality Board details with independent
sick-leave, overrun and isolated-sprint replay summaries. These modeled comparisons may overlap
and should not be added together or treated as proof of causation.

To debug streamed Insights requests, set
`logging.level.de.bushnaq.abdalla.kassandra.ai.insights.SprintInsightsGenerator=DEBUG`.
The log contains full prompts and responses, including partial responses on errors or cancellation,
and therefore can contain project data.
