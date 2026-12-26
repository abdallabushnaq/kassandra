// theme/sprint-overview-theme.ts
// Mirrors Java: SprintOverviewTheme
//
// Copyright (C) 2025-2026 Abdalla Bushnaq – Apache License 2.0

export class SprintOverviewTheme {
    readonly createdSprintBgColor: number | null;
    readonly startedSprintBgColor: number | null;
    readonly closedSprintBgColor: number | null;
    /** Border of a sprint that is not started. */
    readonly createdSprintBorderColor: number | null;
    readonly attentionSprintBgColor: number | null;
    readonly attentionSprintColor: number | null;
    readonly sprintTextColor: number | null;
    readonly sprintDateTextColor: number | null;
    readonly sprintProgressColor: number | null;

    constructor(data: Record<string, number | null> = {}) {
        this.createdSprintBgColor = data['createdSprintBgColor'] ?? null;
        this.startedSprintBgColor = data['startedSprintBgColor'] ?? null;
        this.closedSprintBgColor = data['closedSprintBgColor'] ?? null;
        this.createdSprintBorderColor = data['createdSprintBorderColor'] ?? null;
        this.attentionSprintBgColor = data['attentionSprintBgColor'] ?? null;
        this.attentionSprintColor = data['attentionSprintColor'] ?? null;
        this.sprintTextColor = data['sprintTextColor'] ?? null;
        this.sprintDateTextColor = data['sprintDateTextColor'] ?? null;
        this.sprintProgressColor = data['sprintProgressColor'] ?? null;
    }
}
