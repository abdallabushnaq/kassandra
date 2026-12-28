// sprints-overview/sprints-overview-renderer.ts
// Renders sprint lanes on a virtual timeline canvas.
//
// Copyright (C) 2025-2026 Abdalla Bushnaq – Apache License 2.0

import {ColorUtils} from '../ColorUtils.js';
import {SvgUtils} from '../SvgUtils.js';
import {DateUtils} from '../DateUtils.js';
import {AbstractRenderer} from '../AbstractRenderer.js';
import {CalendarSize} from '../CalendarSize.js';
import {Milestone} from '../Milestone.js';
import {Milestones} from '../Milestones.js';
import {SprintDto} from './dto/SprintDto.js';
import {LaneDto} from './dto/LaneDto.js';
import {SprintOverviewDto} from './dto/SprintOverviewDto.js';
import {HitArea} from './dto/HitArea.js';
import {AbstractChart} from '../AbstractChart.js';
import {FontMetrics} from '../FontMetrics.js';
import {FontSpec} from '../FontSpec.js';
import {LegendItem} from '../CaptionElement.js';
import {formatShortDate} from '../CalendarXAxes.js';
import {RenderLayer} from '../RenderLayer.js';

// ── Layout constants ───────────────────────────────────────────────────────────
const SPRINT_H = 36;
const SPRINT_PROGRESS_H = 4;
const SPRINT_LANE_GAP = 6;
const LANE_H = SPRINT_H + SPRINT_LANE_GAP;
const CORNER_RADIUS = 5;
const PADDING = 8;

export const DEFAULT_DW = 8;
export const MIN_DW = 1;
export const MAX_DW = 80;
export const ZOOM_STEP = 1.25;

/**
 * convert string date representative to Date
 * @param sprint
 */
function convertSprintDates(sprint: SprintDto): SprintDto {
    return {
        ...sprint,
        start: sprint.start ? new Date(sprint.start as any) : null,
        end: sprint.end ? new Date(sprint.end as any) : null,
    };
}

/** The same groups as in the side menu: a started sprint with a start in the future is still in planning. */
type SprintState = Pick<SprintDto, 'status' | 'needsAttention'> & { start?: Date | null };

interface SprintColors {
    background: number | null;
    border: number | null;
    text: number | null;
    progress: number | null;
}

export class SprintsOverviewRenderer extends AbstractRenderer {
    lanes: LaneDto[];
    chartStart: Date;
    chartEnd: Date;
    currentDate: Date;
    // totalDays: number;
    dayWidth: number;
    sprintHitAreas: HitArea[];
    zoomSettings: SprintOverviewDto['meta']['zoomSettings'];
    // 24-hour format
    readonly options24: Intl.DateTimeFormatOptions = {
        year: 'numeric',
        month: '2-digit',
        day: '2-digit',
        hour: '2-digit',
        minute: '2-digit',
        hour12: false
    };
    dateTimeFormat: Intl.DateTimeFormat = new Intl.DateTimeFormat('en-DE', this.options24);
    private static readonly nameFont = new FontSpec(FontSpec.SANS_SERIF, 12, '500');
    private static readonly detailFont = new FontSpec(FontSpec.SANS_SERIF, 10, FontSpec.PLAIN);
    private readonly nameFontMetrics = new FontMetrics(SprintsOverviewRenderer.nameFont);
    private readonly detailFontMetrics = new FontMetrics(SprintsOverviewRenderer.detailFont);

    constructor(chart: AbstractChart, data: SprintOverviewDto, preRun: number, postRun: number) {
        const chartStart = new Date(data.meta.chartStart || Date.now());
        const chartEnd = new Date(data.meta.chartEnd || Date.now());
        const currentDate = new Date(data.meta.now);


        super(chart, preRun, postRun, data.meta.calendarAxesZoom);
        const milestonesList: Milestone[] = [
            new Milestone(currentDate, 'N', 'Now (current date)', false),
            new Milestone(DateUtils.getDayMidnight(chartStart), 'S', 'Start (Start of project)', false),
            new Milestone(DateUtils.getDayMidnight(chartEnd), 'E', 'End (End of project)', false),
        ];
        this.milestones = new Milestones(milestonesList, chartStart, chartEnd);
        this.milestones.calculate();


        this.lanes = (data.lanes || []).map(lane => ({
            ...lane,
            sprints: lane.sprints.map(convertSprintDates),
        }));
        this.chartStart = chartStart;
        this.chartEnd = chartEnd;
        this.currentDate = currentDate;
        this.zoomSettings = data.meta.zoomSettings;
        this.days = this.calculateMaxDays();
        // this.totalDays = DateUtils.calculateDayCount(chartStart, chartEnd);
        this.dayWidth = DEFAULT_DW;
        this.sprintHitAreas = [];
        this.init();
    }

    public init() {
        this.initSize(0, false, CalendarSize.YEARS, this.chartWidth);
    }

    override calculateChartWidth(): number {
        return (this.calendarXAxes.dayOfWeek.getWidth() ?? 0) * this.days;
    }

    // dayIndexToPixelX(dayIndex: number): number {
    //     return this.firstDayX + (dayIndex - this.scrollOffset + this.preRun) * this.dayWidth;
    // }

    override calculateDayWidth(): void {
        this.days = this.calculateMaxDays();
        this.calendarXAxes.dayOfWeek.setWidth(this.dayWidth);
        this.calendarXAxes.dayOfMonth.setWidth(this.dayWidth);
    }

    // override calculateDayWidth(): void {
    //     // no-op: day width is controlled by scroll/zoom state
    // }

    // renderWeekendStripes(baseY: number, baseHeight: number): SVGGElement {
    //     const g = SvgUtils.createGroup({class: 'weekend-stripes'});
    //     const containerWidth = this.containerWidth;
    //     const xAxesTheme = this.theme.xAxesTheme;
    //
    //     if (this.dayWidth >= 4) {
    //         const satColor = intToHex(xAxesTheme.dayOfweekSaturdayBgColor);
    //         const sunColor = intToHex(xAxesTheme.dayOfweekSundayBgColor);
    //         const firstDay = Math.max(0, Math.floor(this.scrollOffset) - 1);
    //         const lastDay = Math.min(this.totalDays - 1, firstDay + Math.ceil(containerWidth / this.dayWidth) + 2);
    //         for (let d = firstDay; d <= lastDay; d++) {
    //             const dow = new Date(this.chartStart.getTime() + d * MS).getDay();
    //             const xPos = this.dayIndexToPixelX(d);
    //             if (xPos + this.dayWidth < 0 || xPos > containerWidth) continue;
    //             const bgColor = dow === 6 ? satColor : dow === 0 ? sunColor : null;
    //             if (!bgColor) continue;
    //             g.appendChild(SvgUtils.createRect(xPos, baseY, this.dayWidth, baseHeight, {fill: bgColor}));
    //         }
    //     } else {
    //         const gridColor = intToHex(this.theme.ganttTheme.gridColor);
    //         const firstD = Math.max(0, Math.floor(this.scrollOffset));
    //         const lastD = Math.min(this.totalDays - 1, firstD + Math.ceil(containerWidth / this.dayWidth) + 8);
    //         for (let dd = firstD; dd <= lastD; dd++) {
    //             if (new Date(this.chartStart.getTime() + dd * MS).getDay() !== 1) continue;
    //             const xp = this.dayIndexToPixelX(dd);
    //             if (xp < 0 || xp > containerWidth) continue;
    //             g.appendChild(SvgUtils.createLine(xp, baseY, xp, baseY + baseHeight, {
    //                 stroke: gridColor, 'stroke-width': '1',
    //             }));
    //         }
    //     }
    //     return g;
    // }

    // renderVerticalGridLines(baseY: number, baseHeight: number): SVGGElement {
    //     const g = SvgUtils.createGroup({class: 'grid-lines'});
    //     if (this.dayWidth < 4) return g;
    //     const containerWidth = this.containerWidth;
    //     const gridColor = intToHex(this.theme.ganttTheme.gridColor);
    //     const firstDay = Math.max(0, Math.floor(this.scrollOffset) - 1);
    //     const lastDay = Math.min(this.totalDays, firstDay + Math.ceil(containerWidth / this.dayWidth) + 2);
    //     for (let d = firstDay; d <= lastDay; d++) {
    //         const xPos = this.dayIndexToPixelX(d);
    //         if (xPos < 0 || xPos > containerWidth) continue;
    //         g.appendChild(SvgUtils.createLine(xPos, baseY, xPos, baseY + baseHeight, {
    //             stroke: gridColor, 'stroke-width': '1',
    //         }));
    //     }
    //     return g;
    // }

    calculateLaneAreaHeight(): number {
        return this.lanes.length * LANE_H + 8;
    }

    override calculateChartHeight(): number {
        const calH = this.calendarXAxes ? this.calendarXAxes.getHeight() : 0;
        return calH + this.calculateLaneAreaHeight();
    }

    drawGraph(svg: SVGElement): void {
        this.sprintHitAreas = [];
        const g = SvgUtils.createGroup({class: 'sprints'});
        const containerWidth = this.containerWidth;

        this.lanes.forEach((lane, laneIndex) => {
            const laneY = this.diagram.y + laneIndex * LANE_H;
            const sprints = (lane.sprints || []).filter(sprint => sprint.start && sprint.end); // sorted by start

            sprints.forEach((sprint, index) => {
                if (!sprint.start || !sprint.end) return;
                // const startIdx = this.calculateDayIndex(sprint.start);
                // const endIdx = this.calculateDayIndex(sprint.end);
                const sprintX = this.calculateDayX(sprint.start);
                const sprintW = DateUtils.calculateDayCount(sprint.start, sprint.end) * this.dayWidth - 1;
                if (sprintX + sprintW < 0 || sprintX > containerWidth) return;

                this.sprintHitAreas.push({sprint, x: sprintX, y: laneY, width: sprintW, height: SPRINT_H});

                const colors = this.getSprintColors(sprint);
                const clipId = `sp${laneIndex}_${sprint.id}`;
                g.appendChild(SvgUtils.createClipPath(clipId, sprintX, laneY, sprintW, SPRINT_H));
                const rect = SvgUtils.createRect(sprintX + 0.5, laneY + 0.5, sprintW - 1, SPRINT_H - 1, {
                    class: 'sprint-body', style: 'cursor:pointer', 'data-sprint-id': String(sprint.id), fill: ColorUtils.intToHex(colors.background), stroke: ColorUtils.intToHex(colors.border), rx: CORNER_RADIUS,
                });
                rect.appendChild(SvgUtils.createTitle(this.buildSprintTooltip(sprint)));
                g.appendChild(rect);

                const progress = Math.max(0, Math.min(1, sprint.progress ?? 0));
                if (progress > 0 && sprint.status !== 'CLOSED' && this.showDetail(this.zoomSettings.renderSprintProgressAtDayWidth)) {
                    g.appendChild(SvgUtils.createRect(sprintX + 1, laneY + SPRINT_H - SPRINT_PROGRESS_H - 1, (sprintW - 2) * progress, SPRINT_PROGRESS_H, {
                        class: 'sprint-progress', fill: ColorUtils.intToHex(colors.progress), rx: SPRINT_PROGRESS_H / 2,
                    }));
                }

                const sprintName = sprint.name || '';
                const status = this.getStatusName(sprint);
                const statusWidth = this.detailFontMetrics.stringWidth(status);
                const showStatus = this.showDetail(this.zoomSettings.renderSprintStatusAtDayWidth) && !!status
                    && this.nameFontMetrics.stringWidth(sprintName) + statusWidth + PADDING * 3 <= sprintW;
                const startDate = formatShortDate(sprint.start);
                const endDate = formatShortDate(sprint.end);
                const datesFit = this.detailFontMetrics.stringWidth(startDate) + this.detailFontMetrics.stringWidth(endDate) + PADDING * 3 <= sprintW;
                const showStart = datesFit && this.showDetail(this.zoomSettings.renderSprintStartDateAtDayWidth);
                const showEnd = datesFit && this.showDetail(this.zoomSettings.renderSprintEndDateAtDayWidth);
                const text = (x: number, y: number, content: string, color: number | null, font: FontSpec, anchor: string): void => {
                    g.appendChild(SvgUtils.createText(x, y, content, {
                        fill: ColorUtils.intToHex(color), ...SvgUtils.createFontSpecAttribute(font), 'text-anchor': anchor,
                        'clip-path': `url(#${clipId})`, 'pointer-events': 'none',
                    }));
                };
                const next = sprints[index + 1];
                const nameWidth = this.nameFontMetrics.stringWidth(sprintName);
                const nameX = sprintX + sprintW + PADDING;
                const fits = nameWidth + 2 * PADDING <= sprintW;
                // A longer name is written next to its sprint, if no other sprint is there
                const outside = !fits && (!next?.start || nameX + nameWidth + PADDING <= this.calculateDayX(next.start));
                if (!outside) {
                    const name = this.shortenName(sprintName, sprintW - 2 * PADDING);
                    text(sprintX + PADDING, laneY + (showStart || showEnd ? 14 : 20), name, colors.text, SprintsOverviewRenderer.nameFont, 'start');
                } else {
                    // The name next to a short sprint also opens it
                    g.appendChild(SvgUtils.createText(nameX, laneY + SPRINT_H / 2 + 4, sprintName, {
                        class: 'sprint-name-outside', style: 'cursor:pointer', 'data-sprint-id': String(sprint.id),
                        fill: ColorUtils.intToHex(colors.text), ...SvgUtils.createFontSpecAttribute(SprintsOverviewRenderer.nameFont), 'text-anchor': 'start',
                    }));
                    this.sprintHitAreas.push({sprint, x: nameX, y: laneY, width: nameWidth, height: SPRINT_H});
                }
                const detailColor = this.theme.sprintOverviewTheme.sprintDateTextColor;
                if (showStatus)
                    text(sprintX + sprintW - PADDING, laneY + 14, status, detailColor, SprintsOverviewRenderer.detailFont, 'end');
                if (showStart)
                    text(sprintX + PADDING, laneY + 27, startDate, detailColor, SprintsOverviewRenderer.detailFont, 'start');
                if (showEnd)
                    text(sprintX + sprintW - PADDING, laneY + 27, endDate, detailColor, SprintsOverviewRenderer.detailFont, 'end');
            });
        });
        svg.appendChild(g);
    }

    /** Ends a name with three dots if it is too long. The tooltip has the full name. */
    private shortenName(name: string, width: number): string {
        if (this.nameFontMetrics.stringWidth(name) <= width) return name;
        let length = name.length - 1;
        while (length > 0 && this.nameFontMetrics.stringWidth(name.substring(0, length) + '…') > width) length--;
        return length > 0 ? name.substring(0, length).trimEnd() + '…' : '';
    }

    /** Only a sprint that needs attention has a color. */
    private getSprintColors(sprint: SprintState): SprintColors {
        const theme = this.theme.sprintOverviewTheme;
        if (sprint.needsAttention)
            return {background: theme.attentionSprintBgColor, border: theme.attentionSprintColor, text: theme.attentionSprintColor, progress: theme.attentionSprintColor};
        switch (this.getShownStatus(sprint)) {
            case 'STARTED':
                return {background: theme.startedSprintBgColor, border: theme.startedSprintBgColor, text: theme.sprintTextColor, progress: theme.sprintProgressColor};
            case 'CLOSED':
                return {background: theme.closedSprintBgColor, border: theme.closedSprintBgColor, text: theme.sprintDateTextColor, progress: theme.sprintDateTextColor};
            default:
                return {background: theme.createdSprintBgColor, border: theme.createdSprintBorderColor, text: theme.sprintTextColor, progress: theme.sprintProgressColor};
        }
    }

    /** A sprint that starts later is still in planning. */
    private getShownStatus(sprint: SprintState): SprintState['status'] {
        const planned = !!sprint.start && sprint.start > this.currentDate;
        return planned && sprint.status === 'STARTED' ? 'CREATED' : sprint.status;
    }

    private getStatusName(sprint: SprintState): string {
        switch (this.getShownStatus(sprint)) {
            case 'CREATED':
                return 'In planning';
            case 'STARTED':
                return 'Running';
            case 'CLOSED':
                return 'Closed';
            default:
                return '';
        }
    }

    getLegend(): LegendItem[] {
        const states: [string, SprintState][] = [
            ['Needs attention', {status: 'STARTED', needsAttention: true}],
            ['Running', {status: 'STARTED'}],
            ['In planning', {status: 'CREATED'}],
            ['Closed', {status: 'CLOSED'}],
        ];
        return states.map(([name, sprint]) => {
            const colors = this.getSprintColors(sprint);
            return {name, kind: 'sprint', color: colors.background, borderColor: sprint.status === 'STARTED' ? colors.progress : colors.border};
        });
    }

    private showDetail(threshold: number): boolean {
        return this.dayWidth * this.visualScale >= threshold;
    }

    // renderCurrentDateLine(chartHeight: number): SVGGElement {
    //     const g = SvgUtils.createGroup({class: 'now-line'});
    //     const containerWidth = this.containerWidth;
    //     const nowIdx = calculateDayIndex(this.currentDate, this.chartStart);
    //     const xPos = this.dayIndexToPixelX(nowIdx) + this.dayWidth / 2;
    //     if (xPos < 0 || xPos > containerWidth) return g;
    //     g.appendChild(SvgUtils.createLine(xPos, 0, xPos, chartHeight, {stroke: '#cc0000', 'stroke-width': '2'}));
    //     return g;
    // }

    buildSprintTooltip(sprint: SprintDto): string {
        let tooltip = sprint.name || '';
        if (sprint.key) tooltip += `\nKey: ${sprint.key}`;
        if (sprint.status) tooltip += `\nStatus: ${this.getStatusName(sprint)}`;
        if (sprint.start) tooltip += `\nStart: ${DateUtils.toLocalYMDHMString(sprint.start, this.dateTimeFormat)}`;
        if (sprint.end) tooltip += `\nEnd: ${DateUtils.toLocalYMDHMString(sprint.end, this.dateTimeFormat)}`;
        if (sprint.delay) tooltip += '\n(DELAYED)';
        return tooltip;
    }

    initPosition(x: number, y: number): void {
        this.firstDayX = x;
        this.calendarXAxes.initPosition(x, y);
        this.diagram.initPosition(x, y + this.calendarXAxes.getHeight());
    }

    override drawDayBars(g: SVGElement, currentDay: Date, layer: RenderLayer): void {
        super.drawDayBars(g, currentDay, layer);
        if (layer === RenderLayer.BORDERS)
            this.drawDateLine(g, currentDay, this.diagram.y, this.diagram.height);
    }

    drawCalendar(svg: SVGElement, drawDays: boolean, viewportWidth: number = this.diagram.width): void {
        this.calendarXAxes.drawCalendar(svg, drawDays, viewportWidth);
    }

    override draw(svg: SVGElement, x: number, y: number): void {
        this.initPosition(x, y);
        this.drawCalendar(svg, true);
        this.drawGraph(svg);
        this.drawMilestones(svg);
    }
}
