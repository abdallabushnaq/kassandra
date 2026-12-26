/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 *   Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.ai.insights;

import de.bushnaq.abdalla.kassandra.service.insights.QualityBoardUtil;
import de.bushnaq.abdalla.kassandra.service.insights.SprintSimulationBrief;
import de.bushnaq.abdalla.util.date.DateUtil;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * Turns server-computed sprint simulation evidence into a concise user-facing narrative.
 *
 * <p>The model receives only aggregate observations, not task names, user identities, or worklog details. The
 * simulation results remain authoritative; the narrative must not treat modeled comparisons as proof of causation.
 */
@Component
public class BurndownNarrativeGenerator {
    private static final String SIMULATION_INSTRUCTIONS = """
            Explain the supplied sprint simulations in concise, plain language for the project team.
            Distinguish the observed delay from each counterfactual replay and explain signed contributions carefully.
            Treat each replay as a modeled comparison, not proof of causation. The independent contributions can overlap
            and should not be added together. Task-day sums cover only tasks with comparable completion dates.
            The isolated-sprint replay does not establish that another sprint occupied a resource.
            Do not invent causes, values, names, or recommendations unsupported by the supplied data. Return only the
            explanation, using a short heading and a few concise paragraphs or bullets.
            """;

    @Autowired
    private ChatModel chatModel;

    /**
     * Formats simulation results and interpretation guidance for a conversational tool response.
     *
     * @param simulationBrief Quality Board sprint details and server-computed simulation metrics
     * @return instructions and evidence for the assistant to explain
     * @throws NullPointerException if the simulation brief is null
     */
    public static String describeSimulation(SprintSimulationBrief simulationBrief) {
        return SIMULATION_INSTRUCTIONS + "\n" + toSimulationEvidence(Objects.requireNonNull(simulationBrief, "simulationBrief"));
    }

    /**
     * Generates a narrative from the supplied sickness-free sprint simulation result.
     *
     * @param simulationBrief Quality Board sprint details and server-computed simulation metrics
     * @return model-generated narrative based only on the supplied simulation metrics
     * @throws IllegalStateException if the model response is absent or empty
     */
    public String generateWithSimulation(SprintSimulationBrief simulationBrief) {
        Objects.requireNonNull(simulationBrief, "simulationBrief");
        ChatResponse response = chatModel.call(new Prompt(List.of(new SystemMessage(SIMULATION_INSTRUCTIONS),
                new UserMessage(toSimulationEvidence(simulationBrief)))));
        String text = response.getResult() == null ? null : response.getResult().getOutput().getText();
        if (text == null || text.isBlank())
            throw new IllegalStateException("The burn-down simulation narrative model returned an empty response");
        return text.trim();
    }

    private static String toSimulationEvidence(SprintSimulationBrief brief) {
        QualityBoardUtil.SprintDetails details   = brief.sprintDetails();
        var                            sickLeave = brief.sickLeaveImpact();
        String evidence = """
                Quality Board sprint details:
                - Sprint name: %s
                - Sprint start date: %s
                - Total work days: %s
                - Remaining work days: %s
                - Current effort delay: %s
                - Effort spent: %s
                - Feature: %s
                - Sprint end date: %s
                - Expected progress: %s
                - Progress: %s
                - Current schedule delay: %s
                - Used part of the delivery buffer (more than 100%%: the buffer is not enough): %s
                - Effort estimate: %s
                - Version: %s
                - %s: %s
                - Optimal efficiency: %s
                - Efficiency: %s
                - Extrapolated schedule delay: %s
                - Remaining effort estimate: %s
                
                Sick-leave simulation:
                - Effort delay after sickness-free replay: %s
                - Schedule delay after sickness-free replay: %s
                - Signed sick-leave effort-delay contribution: %s
                - Signed sick-leave schedule-delay contribution: %s
                """.formatted(details.sprintName(), details.sprintStartDate(), details.totalWorkDays(),
                details.remainingWorkDays(), details.currentEffortDelay(), details.effortSpent(), details.featureName(),
                details.sprintEndDate(), details.expectedProgress(), details.progress(), details.currentScheduleDelay(), details.bufferUsed(),
                details.effortEstimate(), details.versionName(), details.releaseDateLabel(), details.releaseDate(),
                details.optimalEfficiency(), details.efficiency(), details.extrapolatedScheduleDelay(),
                details.remainingEffortEstimate(), workDayDuration(sickLeave.effortDelayWithoutSickLeave()),
                workDayDuration(sickLeave.scheduleDelayWithoutSickLeave()), workDayDuration(sickLeave.sickLeaveEffortDelay()),
                workDayDuration(sickLeave.sickLeaveScheduleDelay()));
        var overrun = brief.overrunImpact();
        if (overrun != null && overrun.unavailableReason() != null) {
            evidence += "\nOverrun simulation unavailable: " + overrun.unavailableReason() + "\n";
        } else if (overrun != null) {
            evidence += """
                    
                    Overrun simulation:
                    - Effort delay after maximum-capped replay: %s
                    - Schedule delay after maximum-capped replay: %s
                    - Signed overrun effort-delay contribution: %s
                    - Signed overrun schedule-delay contribution: %s
                    - Comparable task finish shifts: %d task-days
                    - Comparable critical-task finish shifts: %d task-days
                    - Tasks without comparable completion dates: %d
                    """.formatted(workDayDuration(overrun.effortDelayWithoutOverrun()),
                    workDayDuration(overrun.scheduleDelayWithoutOverrun()), workDayDuration(overrun.overrunEffortDelay()),
                    workDayDuration(overrun.overrunScheduleDelay()), overrun.taskEffortDelayDays(),
                    overrun.taskScheduleDelayDays(), overrun.unavailableTasks());
        }
        var cascadingDelay = brief.cascadingDelayImpact();
        if (cascadingDelay != null) {
            evidence += """
                    
                    Cascading Delays: isolated-sprint simulation (not proof of external contention):
                    - Effort delay after isolated replay: %s
                    - Schedule delay after isolated replay: %s
                    - Signed effort-delay difference: %s
                    - Signed schedule-delay difference: %s
                    - Comparable task finish shifts: %d task-days
                    - Comparable critical-task finish shifts: %d task-days
                    - Tasks without comparable completion dates: %d
                    """.formatted(workDayDuration(cascadingDelay.isolatedEffortDelay()),
                    workDayDuration(cascadingDelay.isolatedScheduleDelay()), workDayDuration(cascadingDelay.effortDelayDifference()),
                    workDayDuration(cascadingDelay.scheduleDelayDifference()), cascadingDelay.taskEffortDelayDays(),
                    cascadingDelay.taskScheduleDelayDays(), cascadingDelay.unavailableTasks());
        }
        String visualAid = """
                
                You have 3 contributing factors to find the root cause of a sprint delay.
                Each of them comes with effort-delay nad schedule-delay contribution.
                Use a mermaid chart to show which one is contributing how much to the total effort delay compared to the current sprint.
                Use a mermaid chart to show which one is contributing how much to the total schedule delay compared to the current sprint.
                
                Can you think of other mermaid charts that you can use to illustrate the current data to the user?
                Take your time and come up with a good mermaid chart that can help the user understand the data better.
                You can use a mermaid chart to show the current sprint progress compared to the expected progress.
                You can use a mermaid chart to show the current sprint efficiency compared to the optimal efficiency.
                You can use a mermaid chart to show the current sprint extrapolated schedule delay compared to the expected schedule delay.
                You can use a mermaid chart to show the current sprint remaining effort estimate compared to the expected remaining effort estimate.
                """;
        evidence += visualAid;

        return evidence;
    }

    private static String workDayDuration(Duration duration) {
        return duration == null ? "unavailable" : DateUtil.createWorkDayDurationString(duration);
    }

}
