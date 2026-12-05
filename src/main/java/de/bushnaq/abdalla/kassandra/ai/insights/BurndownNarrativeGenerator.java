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

import de.bushnaq.abdalla.kassandra.service.insights.BurndownEvidenceService.Comparison;
import de.bushnaq.abdalla.kassandra.service.insights.Evaluation;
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
import java.util.Locale;
import java.util.Objects;

/**
 * Turns server-computed burn-down and sick-leave evidence into a concise user-facing narrative.
 *
 * <p>The model receives only aggregate observations, not task names, user identities, or worklog details. The
 * deterministic evaluation remains authoritative; the narrative must not infer that observed sickness caused a chart
 * gap or claim that the gap has been quantified.
 */
@Component
public class BurndownNarrativeGenerator {
    private static final String INSTRUCTIONS            = """
            Explain the supplied sprint burn-down observations in concise, plain language for the project team.
            State when a chart comparison or other evidence is unavailable. Describe sick-leave impact as a simulation
            observation, not as proof that sickness caused a burn-down gap. Do not invent causes, values, names, or
            recommendations unsupported by the supplied data. Do not claim that any observation quantifies the gap.
            Return only the explanation, using a short heading and a few concise paragraphs or bullets.
            """;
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
     * Generates a narrative from the supplied deterministic sprint evaluation.
     *
     * @param evaluation server-computed chart, task, capacity, outlook, and sick-leave observations
     * @return model-generated narrative based only on the supplied observations
     * @throws IllegalStateException if the model response is absent or empty
     */
    @Deprecated
    public String generate(Evaluation evaluation) {
        Objects.requireNonNull(evaluation, "evaluation");
        ChatResponse response = chatModel.call(new Prompt(List.of(new SystemMessage(INSTRUCTIONS), new UserMessage(toEvidence(evaluation)))));
        String       text     = response.getResult() == null ? null : response.getResult().getOutput().getText();
        if (text == null || text.isBlank())
            throw new IllegalStateException("The burn-down narrative model returned an empty response");
        return text.trim();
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

    private static String hours(Comparison comparison, ComparisonValue value) {
        if (comparison == null)
            return "unavailable";
        long seconds = switch (value) {
            case ACTUAL -> comparison.actualRemainingSeconds();
            case GUIDE -> comparison.guideRemainingSeconds();
            case GAP -> comparison.gapSeconds();
        };
        return String.format(Locale.ROOT, "%.1f hours", seconds / 3600.0);
    }

    @Deprecated
    private static String toEvidence(Evaluation evaluation) {
        var        brief      = evaluation.brief();
        var        chart      = brief.chart();
        Comparison comparison = chart.comparison();
        var        capacity   = brief.capacity();
        var        outlook    = brief.outlook();
        var        sickLeave  = evaluation.sickLeaveImpact();
        return """
                Sprint burn-down evaluation:
                - Comparison through date: %s
                - Chart comparison coverage: %s
                - Actual remaining effort: %s
                - Recalculated guide remaining effort: %s
                - Actual-minus-guide gap: %s
                - Gap attribution status: %s
                - Task groups with review observations: %d
                - Dependency observation coverage: %s
                - Estimate observation coverage: %s
                - Sick-leave capacity overlap coverage: %s
                - Completed days with overlapping unplanned absences: %d
                - Release outlook direction: %s
                - Linear release date: %s
                - Remaining-work release date: %s
                - Sick days detected on critical-path work: %d
                - Simulated schedule delay: %d working days
                - Simulated effort delay: %d task-days
                """.formatted(chart.throughDate(), chart.coverage(), hours(comparison, ComparisonValue.ACTUAL),
                hours(comparison, ComparisonValue.GUIDE), hours(comparison, ComparisonValue.GAP),
                brief.gapAttribution(), brief.taskGroups().size(), brief.taskCoverage().dependencyCoverage(),
                brief.taskCoverage().estimateCoverage(), capacity.coverage(), capacity.overlaps().size(),
                outlook.direction(), outlook.linearRelease(), outlook.scheduledRelease(), sickLeave.sickDays().size(),
                sickLeave.scheduleDelayDays(), sickLeave.effortDelayDays());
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
                details.sprintEndDate(), details.expectedProgress(), details.progress(), details.currentScheduleDelay(),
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
        var bottleneck = brief.bottleneckImpact();
        if (bottleneck != null) {
            evidence += """
                    
                    Isolated-sprint simulation (not proof of external contention):
                    - Effort delay after isolated replay: %s
                    - Schedule delay after isolated replay: %s
                    - Signed effort-delay difference: %s
                    - Signed schedule-delay difference: %s
                    - Comparable task finish shifts: %d task-days
                    - Comparable critical-task finish shifts: %d task-days
                    - Tasks without comparable completion dates: %d
                    """.formatted(workDayDuration(bottleneck.isolatedEffortDelay()),
                    workDayDuration(bottleneck.isolatedScheduleDelay()), workDayDuration(bottleneck.effortDelayDifference()),
                    workDayDuration(bottleneck.scheduleDelayDifference()), bottleneck.taskEffortDelayDays(),
                    bottleneck.taskScheduleDelayDays(), bottleneck.unavailableTasks());
        }
        return evidence;
    }

    private static String workDayDuration(Duration duration) {
        return duration == null ? "unavailable" : DateUtil.createWorkDayDurationString(duration);
    }

    private enum ComparisonValue {
        ACTUAL,
        GUIDE,
        GAP
    }
}
