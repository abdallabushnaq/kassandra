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

import {AbstractRenderer} from '../AbstractRenderer.js';
import {ColorUtils} from '../ColorUtils.js';
import {DateUtils} from '../DateUtils.js';
import {SvgUtils} from '../SvgUtils.js';
import {CalendarSize} from "../CalendarSize.js";
import {DayForecastDto, GanttBurndownChartDto} from './dto/GanttBurndownChartDto.js';
import {BurndownMetaDto} from './dto/BurndownMetaDto.js';
import {AbstractChart} from '../AbstractChart.js';
import {LegendItem} from '../CaptionElement.js';
import {formatShortDate, MONTHS} from '../CalendarXAxes.js';
import {FontMetrics} from '../FontMetrics.js';
import {FontSpec} from '../FontSpec.js';

// ── Constants (mirrors Java LegacyBurnDownRenderer static fields) ─────────────────
const ONE_WEEK = 7;
const SECONDS_PER_HOUR = 60 * 60;
/** Hours between two lines. The first one that gives at most MAX_TICKS lines is used. */
const TICK_HOURS = [1, 2, 5, 10, 20, 50, 100, 200, 500, 1000, 2000, 5000, 10000];
const MAX_TICKS = 6;
/** Right end of the hours when the start of the graph is scrolled out. */
const Y_AXIS_LABEL_MIN_X = 40;
/** Mirrors Java: public static final int Y_AXIS_WIDTH = 50; */
export const Y_AXIS_WIDTH = 50;
const SECONDS_PER_WORKING_DAY = 7.5 * 60 * 60;
const LINE_WIDTH = 2;
/** A line gets a border in the color of the page, so that it stands out from the colors of the people. */
const LINE_BORDER_WIDTH = 5;
/** Space above the highest value, for the names of the lines. */
const LABEL_HEIGHT = 24;
const AREA_OPACITY = 0.85;

let nextReplayClipId = 0;

export interface ActualInspectionPoint {
    date: Date;
    seconds: number;
    authorName: string;
    authorSeconds: number;
    x: number;
    y: number;
}

/**
 * Standard agile burn down chart, based on logged work in jira tickets of a
 * specific sprint.
 *
 * Mirrors Java: {@code LegacyBurnDownRenderer extends LegacyAbstractRenderer}.
 */
export class BurndownRenderer extends AbstractRenderer {
    readonly data: GanttBurndownChartDto;
    actualInspectionPoints: readonly ActualInspectionPoint[] = [];
    inspectionLayer: SVGGElement | null = null;

    // ── fields mirroring LegacyBurnDownRenderer.java ──────────────────────────────
    /**
     * Anchor date for {@code this.data}'s pre-computed per-day arrays (server-computed as
     * sprintStart - preRun in GanttBurndownChartService). Java has no equivalent field and always
     * indexes relative to {@code milestones.firstMilestone} directly; see the note in
     * {@link #createMilestones} and {@link #toArrayIndex} for why/how this is reconciled.
     */
    chartStart: Date;
    // totalDays: number;
    /** LocalDateTime now (the "N" milestone date, or null when hidden). */
    currentDate: Date | null;
    /** Day pixel width, externally driven by zoom (see gantt-burndown-bundle.ts). */
    dayWidth: number;
    /** max work per day, were every day has the amount of work planned at that day and all days before that */
    ganttWorkWithBufferPerDayAccumulated: number[] | null = null;
    /** min work per day, were every day has the amount of work planned at that day and all days before that */
    ganttWorkWithoutBufferPerDayAccumulated: number[] | null = null;
    private eBestWork: number;
    private readonly eWorstWork: number | null;
    private extrapolationColor!: number | null;
    private maxActualWorked: number;
    private maxWorked!: number;
    private replayDayIndex = 0;
    private replayStartDate!: Date;
    private replayEndDate!: Date;
    private replayInitialized = false;
    private hasReplayWorklogs = false;
    /** The forecast of the selected day. */
    private forecast: DayForecastDto | null = null;
    private accumulatedWorkPerDay: number[][] = [];
    private replayAuthorEstimates: number[] = [];
    private readonly replayTaskProgress = new Map<string, number>();
    private readonly replayClipId = `burndown-replay-clip-${nextReplayClipId++}`;
    private readonly sprintClosed: boolean;
    private readonly calendarSize: CalendarSize;
    private readonly labelFont = new FontSpec(FontSpec.SANS_SERIF, 12, '600');
    private readonly labelMetrics = new FontMetrics(this.labelFont);

    constructor(chart: AbstractChart, data: GanttBurndownChartDto) {
        const meta = data.meta;
        // Java: super(dao) — LegacyAbstractRenderer(LegacyRenderDao) sets theme/chartWidth/chartHeight/milestones/
        // legacyCalendarXAxes. milestones starts empty here; createMilestones() (called below from
        // processingInit) populates it, mirroring LegacyBurnDownRenderer(LegacyRenderDao) -> processingInit(dao)
        // -> createMilestones(...).
        super(chart/*, new Milestones([])*/, meta.preRun || 0, meta.postRun || 0, meta.calendarAxesZoom);

        this.data = data;
        this.chartHeight = 360;
        // Java: init(dao) -> initSize(dao.firstDayX, true, dao.calendarSize) — LegacyBurnDownRenderer
        // always draws its own calendar at the BOTTOM of its plot area, so that it sits directly
        // above the Gantt chart's own (top) calendar when the two are stacked in LegacyGanttBurndownChart.
        this.calendarAtBottom = true;

        this.chartStart = DateUtils.getDayMidnight(new Date(meta.chartStart));
        // this.totalDays = this.calculateMaxDays();// meta.totalDays || DateUtils.calculateDayCount(this.chartStart, DateUtils.getDayMidnight(new Date(meta.chartEnd)));
        this.days = this.calculateMaxDays();
        this.currentDate = meta.now ? DateUtils.getDayMidnight(new Date(meta.now)) : null;
        this.dayWidth = 20;

        this.sprintClosed = meta.sprintClosed;
        this.ganttWorkWithoutBufferPerDayAccumulated = data.ganttGuideWithoutBuffer || null;
        this.ganttWorkWithBufferPerDayAccumulated = data.ganttGuideWithBuffer || null;
        // was the estimation in the gantt chart actually bigger than the current estimation?
        this.maxActualWorked = meta.maxWorkedSeconds;
        this.maxWorked = meta.maxWorkedSeconds;
        if (this.ganttWorkWithoutBufferPerDayAccumulated) {
            this.maxWorked = Math.max(this.maxWorked, this.ganttWorkWithoutBufferPerDayAccumulated[0]);
        }
        if (this.ganttWorkWithBufferPerDayAccumulated) {
            this.maxWorked = Math.max(this.maxWorked, this.ganttWorkWithBufferPerDayAccumulated[0]);
        }
        // this.maxWorked = meta.maxWorkedSeconds;
        this.eBestWork = meta.estimatedBestWorkSeconds;
        this.eWorstWork = null; // dao.estimatedWorstWork has no DTO equivalent yet
        this.calendarSize = data.meta.calendarSize;

        // Java: processingInit(dao) -> createMilestones(...) -> init(dao)
        this.processingInit(meta);
    }

    // ── LegacyAbstractRenderer overrides ───────────────────────────────────────────

    /**
     * Mirrors Java: calculateChartWidth().
     * The interactive chart's width is driven by the scrollable container instead of a fixed
     * days*dayWidth computation.
     */
    override calculateChartWidth(): number {
        return this.containerWidth;
    }

    /**
     * Mirrors Java: calculateDayWidth().
     * Day width is externally controlled by zoom (see gantt-burndown-bundle.ts) instead of being
     * derived from a fixed chartWidth.
     */
    override calculateDayWidth(): void {
        this.days = this.calculateMaxDays();
        this.calendarXAxes.dayOfWeek.setWidth(this.dayWidth);
        this.calendarXAxes.dayOfMonth.setWidth(this.dayWidth);
    }

    // override calculateChartHeight(): number {
    //     const calendarH = this.legacyCalendarXAxes.getHeight(this.dayWidth, this.milestones.list.length > 0);
    //     return calendarH + PLOT_HEIGHT;
    // }

    // ── Java: public void draw(ExtendedGraphics2D graphics2D, int x, int y) ──
    override draw(svg: SVGElement, x: number, y: number): void {
        this.actualInspectionPoints = [];
        this.inspectionLayer = null;
        // Java: init(dao) -> initSize(...) is called once during construction; here we redo the
        // size computation on every draw() because containerWidth/dayWidth can change between
        // renders (interactive zoom/pan/resize), unlike the static Java export.
        this.calculateDayWidth();
        this.chartWidth = this.calculateChartWidth();
        this.chartHeight = this.calculateChartHeight();
        // this.diagram.initSize(this.containerWidth, PLOT_HEIGHT);

        this.initPosition(this.firstDayX + x, y);
        this.drawCalendar(svg, true, this.containerWidth);
        this.createBurnDownChart(svg);
        this.drawMilestones(svg);
        const delay = this.drawDelay(svg);
        this.drawLabels(svg, delay);
        this.drawReplaySlider(svg);
    }

    // ── Java: protected void createMilestones(LocalDateTime start, LocalDateTime now, LocalDateTime end,

    // ── Java: public void init(LegacyRenderDao dao) ──
    public init(): void {
        this.calculateDayWidth();
        this.calendarXAxes.additionalBottomHeight = this.calendarXAxes.isDayBarsVisible() ? 20 : 0;
        // Java: initSize(dao.firstDayX, true, dao.calendarSize) — sizing happens per-draw() in this
        // interactive port instead (see draw()), since containerWidth/dayWidth can change on
        // zoom/pan/resize, unlike the static Java export.
        this.initSize(this.data.meta.firstDayX, true, this.calendarSize, this.containerWidth);
        if (!this.replayInitialized) {
            this.replayDayIndex = this.getReplayEndDayIndex();
            this.replayInitialized = true;
        }
        this.calculateReplay();
        const rMilestone = this.milestones.get('R');
        const eMilestone = this.milestones.get('E');
        if (rMilestone && eMilestone && rMilestone.time.getTime() > eMilestone.time.getTime()) {
            this.extrapolationColor = this.theme.burndownTheme.delayEventColor;
        } else {
            this.extrapolationColor = this.theme.burndownTheme.inTimeColor;
        }
    }

    // ── Java: private void processingInit(LegacyRenderDao dao) ──
    private processingInit(meta: BurndownMetaDto): void {
        this.createMilestonesFromMeta(meta);
        this.init();
    }

    private createMilestonesFromMeta(meta: BurndownMetaDto) {
        const start = DateUtils.getDayMidnight(new Date(meta.sprintStart));
        const end = DateUtils.getDayMidnight(new Date(meta.sprintEnd));
        let now: Date | null = null;
        if (!this.isHideNow(now, end, meta.sprintClosed)) {
            now = meta.now ? DateUtils.getDayMidnight(new Date(meta.now)) : null;
        }
        const firstWorklog = meta.firstWorklogDate ? DateUtils.getDayMidnight(new Date(meta.firstWorklogDate)) : null;
        const lastWorklog = meta.lastWorklogDate ? DateUtils.getDayMidnight(new Date(meta.lastWorklogDate)) : null;
        const release = meta.releaseDate ? DateUtils.getDayMidnight(new Date(meta.releaseDate)) : null;
        this.createMilestones(start, now, end, firstWorklog, lastWorklog, release);
        this.replayStartDate = new Date(this.milestones.firstMilestone);
        this.replayEndDate = new Date(this.milestones.lastMilestone);
    }

    private getReplayEndDayIndex(): number {
        const last = this.currentDate && this.currentDate < this.replayEndDate ? this.currentDate : this.replayEndDate;
        return Math.max(0, DateUtils.calculateDays(this.milestones.firstMilestone, last));
    }

    /** Selects a day relative to the first milestone and recalculates the chart. */
    public setReplayDayIndex(dayIndex: number): boolean {
        const selected = Math.max(-1, Math.min(this.getReplayEndDayIndex(), Math.round(dayIndex)));
        if (selected === this.replayDayIndex)
            return false;
        this.replayDayIndex = selected;
        this.calculateReplay();
        return true;
    }

    /** Returns the task progress calculated from worklogs through the selected day. */
    public getReplayTaskProgress(): ReadonlyMap<string, number> {
        return this.replayTaskProgress;
    }

    private calculateReplay(): void {
        const selectedSlot = this.replayDayIndex + 1;
        const replayDate = DateUtils.addDay(this.milestones.firstMilestone, this.replayDayIndex);
        const remainingByUser = new Map<string, number>();
        const earlyWorkByAuthor = new Map<string, number>();
        let worked = 0;
        let remaining = 0;
        let lastWorklog: Date | null = null;
        this.replayTaskProgress.clear();
        for (const task of this.data.replayTasks) {
            let taskRemaining = task.initialEstimateSeconds;
            let taskWorked = 0;
            let lastEstimateTime = Number.NEGATIVE_INFINITY;
            for (const worklog of task.worklogs) {
                const timestamp = new Date(worklog.start);
                const date = DateUtils.getDayMidnight(timestamp);
                if (date > replayDate)
                    break;
                if (selectedSlot === 0 && worklog.authorId)
                    earlyWorkByAuthor.set(worklog.authorId, (earlyWorkByAuthor.get(worklog.authorId) ?? 0) + worklog.timeSpentSeconds);
                taskWorked += worklog.timeSpentSeconds;
                if (timestamp.getTime() > lastEstimateTime) {
                    taskRemaining = worklog.remainingEstimateSeconds ?? task.initialEstimateSeconds;
                    lastEstimateTime = timestamp.getTime();
                }
                if (!lastWorklog || date > lastWorklog)
                    lastWorklog = date;
            }
            const taskEstimate = taskWorked + taskRemaining;
            this.replayTaskProgress.set(task.taskId, taskEstimate === 0 ? 0 : taskWorked / taskEstimate);
            if (task.impactOnCost) {
                worked += taskWorked;
                remaining += taskRemaining;
                if (task.userId)
                    remainingByUser.set(task.userId, (remainingByUser.get(task.userId) ?? 0) + taskRemaining);
            }
        }
        this.hasReplayWorklogs = lastWorklog !== null;
        this.accumulatedWorkPerDay = this.data.authors.map(author => {
            let last = selectedSlot === 0 && author.userId ? earlyWorkByAuthor.get(author.userId) ?? 0 : 0;
            const accumulated: number[] = [last];
            let complete = true;
            // fill in empty parts of the days list
            for (let i = 1; i < author.workPerDay.length; i++) {
                if (i <= selectedSlot) {
                    if (complete && Number.isFinite(author.workPerDay[i]))
                        last += author.workPerDay[i];
                    else
                        complete = false;
                    accumulated[i] = complete ? last : Number.NaN;
                } else {
                    // ignore anything after the selected day
                    accumulated[i] = complete ? last : Number.NaN;
                }
            }
            return accumulated;
        });
        this.replayAuthorEstimates = this.data.authors.map((author, index) =>
            this.accumulatedWorkPerDay[index][selectedSlot] + (author.userId ? remainingByUser.get(author.userId) ?? 0 : 0));
        this.maxActualWorked = worked + remaining;
        this.eBestWork = this.maxActualWorked;
        this.maxWorked = this.maxActualWorked;
        if (this.ganttWorkWithoutBufferPerDayAccumulated)
            this.maxWorked = Math.max(this.maxWorked, this.ganttWorkWithoutBufferPerDayAccumulated[0]);
        if (this.ganttWorkWithBufferPerDayAccumulated)
            this.maxWorked = Math.max(this.maxWorked, this.ganttWorkWithBufferPerDayAccumulated[0]);

        this.forecast = this.data.forecasts[selectedSlot] ?? null;
        const release = this.forecast?.lastDay ? DateUtils.getDayMidnight(new Date(this.forecast.lastDay)) : null;
        this.milestones.remove('R');
        if (release)
            this.milestones.add(release, 'R', 'Release (Estimated release date)');
        this.milestones.calculate();
        // The daily series remains anchored to the original first milestone when the forecast moves.
        this.milestones.firstMilestone = this.replayStartDate;
        if (this.milestones.lastMilestone < this.replayEndDate)
            this.milestones.lastMilestone = this.replayEndDate;
    }

    private drawReplaySlider(svg: SVGElement): void {
        if (!this.calendarXAxes.isDayBarsVisible())
            return;
        const endDay = this.getReplayEndDayIndex();
        const startX = this.calendarXAxes.calculateDayX(this.milestones.firstMilestone);
        const minX = this.calendarXAxes.priRun === 0 && startX >= this.diagram.x
            ? Math.min(startX, Math.max(startX - this.dayWidth, this.diagram.x + 6))
            : startX - this.dayWidth;
        const endX = startX + endDay * this.dayWidth;
        const selectedX = this.replayDayIndex < 0 ? minX : startX + this.replayDayIndex * this.dayWidth;
        const y = this.calendarXAxes.getAdditionalY();
        const slider = SvgUtils.createGroup({
            'data-replay-slider': '', 'data-start-x': startX, 'data-min-x': minX, 'data-day-width': this.dayWidth,
            'clip-path': `url(#${this.replayClipId})`,
            role: 'slider', tabindex: '0', 'aria-label': 'Burndown replay date',
            'aria-valuemin': -1, 'aria-valuemax': endDay, 'aria-valuenow': this.replayDayIndex,
            'aria-valuetext': DateUtils.createDateString(DateUtils.addDay(this.milestones.firstMilestone, this.replayDayIndex)),
        });
        svg.appendChild(SvgUtils.createClipPath(this.replayClipId, this.diagram.x, y - 10,
            this.containerWidth - this.diagram.x, 20));
        svg.appendChild(slider);
        slider.appendChild(SvgUtils.createLine(minX, y, endX, y, {
            stroke: ColorUtils.intToHex(this.theme.ganttTheme.gridColor), 'stroke-width': 4, 'pointer-events': 'stroke',
        }));
        slider.appendChild(SvgUtils.createCircle(selectedX, y, 6, {
            fill: ColorUtils.intToHex(this.theme.xAxesTheme.nowEventColor), 'pointer-events': 'all',
        }));
    }

    // ── Java: protected int calculateAuthorGraphHeight(Duration authorDelta, Duration authorEstimated, Duration sumEstimated) ──
    private calculateAuthorGraphHeight(authorDeltaSeconds: number, authorEstimatedSeconds: number, sumEstimatedSeconds: number): number {
        const maxAuthorGraphHeight = ((this.diagram.height - LABEL_HEIGHT) * authorEstimatedSeconds) / sumEstimatedSeconds;
        return ((authorEstimatedSeconds - authorDeltaSeconds) * maxAuthorGraphHeight) / authorEstimatedSeconds;
    }

    // ── Java: protected int calculateGraphHeight(Duration height) ──
    private calculateGraphHeight(seconds: number): number {
        return (seconds * (this.diagram.height - LABEL_HEIGHT)) / this.maxWorked;
    }

    // ── Java: protected boolean isPlannedBurnDownGuideAvailable() ──
    private isPlannedBurnDownGuideAvailable(): boolean {
        return this.ganttWorkWithoutBufferPerDayAccumulated != null;
    }

    // ── Java: private boolean isAbandonedProject() ──
    private isAbandonedProject(): boolean {
        return this.sprintClosed;
    }

    // ── Java: private Color generateBurnDownColor(Color color) ──
    // Kept for parity with Java; author.color is precomputed server-side to match the Gantt task fill color.

    // ── Java: protected boolean isHideNow(LocalDateTime now, LocalDateTime end, boolean completed) ──
    private isHideNow(now: Date | null, end: Date | null, completed: boolean): boolean {
        if (completed || this.isAbandonedProject()) {
            // We do not want to keep drawing the graph further and further to include the
            // current date, if it is closed.
            return end != null && now != null && now.getTime() > DateUtils.addDay(end, ONE_WEEK).getTime();
        }
        return false;
    }

    // ── Java: protected void createBurnDownChart() ──
    private createBurnDownChart(svg: SVGElement): void {
        const firstDay = this.milestones.firstMilestone!;
        const firstDayX = this.diagram.x + this.calendarXAxes.dayOfWeek.getWidth() / 2;
        const startMilestone = this.milestones.get('S')!;
        const startX = firstDayX + (DateUtils.calculateDays(firstDay, startMilestone.time) - this.scrollOffset + this.calendarXAxes.priRun) * this.dayWidth;

        if (this.maxWorked && this.maxWorked !== 0) {
            // y axis markings
            this.drawYAxes(svg, startX, this.maxWorked);

            if (this.data.authors.length !== 0 && this.hasReplayWorklogs) {
                this.drawBurnDown(svg, firstDay, firstDayX);
            }

            if (this.sprintClosed) {
                this.drawWatermark(svg, startX - this.dayWidth / 2 + 10, this.diagram.y + this.diagram.height - 20,
                    'CLOSED', this.theme.burndownTheme.watermarkColor);
            } else if (this.isAbandonedProject()) {
                this.drawWatermark(svg, startX - this.dayWidth / 2 + 10, this.diagram.y + this.diagram.height - 20,
                    'ABANDONED', this.theme.burndownTheme.watermarkColor);
            }
            // Optimal burn down rate

            if (this.isPlannedBurnDownGuideAvailable()) {
                this.drawPlannedBurnDownGuide(svg, firstDayX, this.ganttWorkWithoutBufferPerDayAccumulated!, 'min-effort-guide');
                this.drawPlannedBurnDownGuide(svg, firstDayX, this.ganttWorkWithBufferPerDayAccumulated!, 'max-effort-guide');
            } else {
                // ---linear guide
                this.drawOptimalBurnDownGuide(svg, firstDayX, this.eBestWork, 'min-effort-guide');
            }

            if (this.eWorstWork != null) {
                this.drawOptimalBurnDownGuide(svg, firstDayX, this.eWorstWork, 'max-effort-guide');
            }

            // forecast, one piece for each day
            this.drawForecastLine(svg);
            this.drawYAxisLabels(svg, startX, this.maxWorked);
        }

        this.inspectionLayer = SvgUtils.createGroup({class: 'burndown-inspection-layer', 'pointer-events': 'none'});
        svg.appendChild(this.inspectionLayer);

        // ---Maybe this is a test case ticket? (nothing to draw)
    }

    /** Names and colors of everything that is drawn. */
    getLegend(): LegendItem[] {
        const items: LegendItem[] = this.data.authors.map(author => ({
            name: author.userName || 'Unknown', kind: 'person', color: author.color,
        }));
        if (this.isPlannedBurnDownGuideAvailable())
            items.push({name: 'Guardrails', kind: 'lines', color: this.theme.burndownTheme.plannedGuideColor});
        if (this.forecast?.remainingSeconds.length)
            items.push({name: 'Forecast', kind: 'line', color: this.extrapolationColor});
        return items;
    }

    /**
     * Shows how many working days ago the plan had the same work left as the sprint has today.
     *
     * @returns the place of the text, so that other names can avoid it
     */
    private drawDelay(svg: SVGElement): { left: number; right: number; y: number } | null {
        const {delaySeconds, planReached, remainingSeconds} = this.data.meta;
        const today = this.milestones.get('N');
        const days = Math.round((delaySeconds ?? 0) / SECONDS_PER_WORKING_DAY);
        // The delay is only known for today, not for the earlier days of the slider.
        if (!today || !planReached || remainingSeconds == null || days < 1 || this.replayDayIndex !== this.getReplayEndDayIndex())
            return null;
        const reached = new Date(planReached);
        const part = (reached.getHours() * 60 + reached.getMinutes()) / (24 * 60);
        const x1 = this.calculateDayX(DateUtils.getDayMidnight(reached)) + (part - 0.5) * this.dayWidth;
        const x2 = this.calculateDayX(today.time);
        const y = this.diagram.y + this.diagram.height - this.calculateGraphHeight(remainingSeconds);
        const color = this.theme.burndownTheme.delayEventColor;
        const group = SvgUtils.createGroup({class: 'delay-line', 'pointer-events': 'none'});
        for (const [x, top, bottom] of [[x1, y - 5, y + 5], [x2, y - 5, y + 5]]) {
            group.appendChild(SvgUtils.createLine(x, top, x, bottom, {stroke: ColorUtils.intToHex(color), 'stroke-width': LINE_WIDTH}));
        }
        group.appendChild(SvgUtils.createLine(x1, y, x2, y, {
            stroke: ColorUtils.intToHex(this.theme.chartTheme.backgroundColor), 'stroke-width': LINE_BORDER_WIDTH,
        }));
        group.appendChild(SvgUtils.createLine(x1, y, x2, y, {stroke: ColorUtils.intToHex(color), 'stroke-width': LINE_WIDTH}));
        svg.appendChild(group);
        const text = `${days} ${days === 1 ? 'day' : 'days'} behind`;
        this.drawLabel(svg, x2 - 8, y - 7, text, color, 'end');
        return {left: x2 - 8 - this.labelMetrics.stringWidth(text), right: x2 - 8, y: y - 7};
    }

    /** Names today, the planned end and the forecast directly in the chart. */
    private drawLabels(svg: SVGElement, delay: { left: number; right: number; y: number } | null): void {
        const today = this.milestones.get('N');
        const end = this.milestones.get('E');
        const release = this.milestones.get('R');
        if (today)
            this.drawLabel(svg, this.calculateDayX(today.time) + 6, this.diagram.y + 12,
                `Today, ${MONTHS[today.time.getMonth()]} ${today.time.getDate()}`, this.theme.xAxesTheme.nowEventColor, 'start');
        if (this.forecast?.problem)
            this.drawLabel(svg, this.containerWidth / this.visualScale - 12, this.diagram.y + 32, `No forecast: ${this.forecast.problem}`,
                this.theme.burndownTheme.delayEventColor, 'end');
        const bottom = this.diagram.y + this.diagram.height;
        const labels: { x: number; text: string; color: number | null }[] = [];
        if (end)
            labels.push({x: this.calculateDayX(end.time) + this.dayWidth / 2, text: `Planned end, ${formatShortDate(end.time)}`, color: this.theme.burndownTheme.tickTextColor});
        if (release)
            labels.push({x: this.calculateDayX(release.time) + this.dayWidth / 2, text: `Forecast, ${formatShortDate(release.time)}`, color: this.extrapolationColor});
        // The later date has the longer line, so that the names never cover each other.
        labels.sort((a, b) => a.x - b.x);
        const placed = labels.map((label, index) => {
            const width = this.labelMetrics.stringWidth(label.text);
            const left = label.x + width / 2 > this.containerWidth / this.visualScale;
            const anchor = left || index === 0 ? 'end' : 'middle';
            const x = label.x + (left ? 0 : 4);
            return {...label, textX: x, anchor, from: anchor === 'end' ? x - width : x - width / 2, to: anchor === 'end' ? x : x + width / 2};
        });
        // Both names move up when they would cover the text of the delay.
        const step = 20;
        let height = 44;
        while (delay && height < this.diagram.height - 60 && placed.some((label, index) =>
            label.from < delay.right + 6 && label.to > delay.left - 6 && Math.abs(bottom - height - index * step - 4 - delay.y) < 16))
            height += 4;
        placed.forEach((label, index) => {
            const top = bottom - height - index * step;
            svg.appendChild(SvgUtils.createLine(label.x, top, label.x, bottom, {
                stroke: ColorUtils.intToHex(label.color), 'stroke-width': 1,
            }));
            this.drawLabel(svg, label.textX, top - 4, label.text, label.color, label.anchor);
        });
    }

    private drawLabel(svg: SVGElement, x: number, y: number, text: string, color: number | null, anchor: string): void {
        svg.appendChild(SvgUtils.createText(x, y, text, {
            class: 'chart-label', fill: ColorUtils.intToHex(color), ...SvgUtils.createFontSpecAttribute(this.labelFont), 'text-anchor': anchor,
            stroke: ColorUtils.intToHex(this.theme.chartTheme.backgroundColor), 'stroke-width': 4, 'paint-order': 'stroke', 'stroke-linejoin': 'round',
        }));
    }

    // ── Java: private void drawBurnDown(LocalDate firstDay, int firstDayX, Duration estimatedWork) ──
    private drawBurnDown(svg: SVGElement, firstDay: Date, firstDayX: number): void {
        // Java: if (context.parameters.detailed) { ... } — detailed is always true in practice (see
        // ParameterOptions.detailed: "should always be true, otherwise resources will not be shown
        // in burn down chart"), so the non-detailed (simple border-only) branch is not ported here.
        const group = SvgUtils.createGroup({class: 'burndown-actual-work'});

        const authors = this.data.authors; // Java: usersTotalContribution.getSortedKeyList() (pre-sorted server-side)

        const nMilestone = this.milestones.get('N');
        const nowTime = nMilestone ? nMilestone.time : (this.currentDate ?? this.milestones.lastMilestone!);
        const maxLastOrNow = nowTime.getTime() > this.milestones.lastMilestone!.getTime() ? nowTime : this.milestones.lastMilestone!;
        const minLastOrNow = nowTime.getTime() < this.milestones.lastMilestone!.getTime() ? nowTime : this.milestones.lastMilestone!;

        // graphHeight[dayIndex] = the accumulated stacked band height of all authors drawn so far
        const days = DateUtils.calculateDays(firstDay, maxLastOrNow) + 1;
        const firstDrawDayIndex = this.replayDayIndex < 0 ? -1 : 0;
        const graphOffset = -firstDrawDayIndex;
        const graphHeight = new Array<number>(days + 3 + graphOffset).fill(0);
        const remaining = new Array<number>(days + 3 + graphOffset).fill(0);
        const valid = new Array<boolean>(days + 3 + graphOffset).fill(true);
        const reportingDay = DateUtils.addDay(firstDay, this.replayDayIndex);
        const lastDayIndex = Math.min(DateUtils.calculateDays(firstDay, minLastOrNow),
            DateUtils.calculateDays(firstDay, reportingDay));
        const authorPoints = new Map<number, { authorName: string; authorSeconds: number; y: number }[]>();
        let renderedAuthors = 0;

        let authorIndex = 0;
        for (const author of authors) {
            const authorEstimatedWork = this.replayAuthorEstimates[authorIndex];
            if (authorEstimatedWork === 0) {
                authorIndex++;
                continue;
            }
            renderedAuthors++;
            const top: string[] = [];
            const bottom: string[] = [];

            let yesterdayX = 0, yesterdayY = 0, yesterdayY2 = 0;
            let lastX = 0, lastY = 0, lastY2 = 0;
            const nowDayIndex = DateUtils.calculateDays(firstDay, minLastOrNow);
            const maxDayIndex = Math.min(nowDayIndex, this.replayDayIndex);

            for (let dayIndex = firstDrawDayIndex; dayIndex <= maxDayIndex + 2; dayIndex++) {
                const x = firstDayX + (dayIndex - this.scrollOffset + this.calendarXAxes.priRun) * this.calendarXAxes.dayOfWeek.getWidth();
                const graphIndex = dayIndex + graphOffset;
                const seriesIndex = Math.max(0, dayIndex);
                let currentDayAuthorGraphHeight = 0;
                let y = 0;
                if (dayIndex <= maxDayIndex + 2) {
                    // const arrIndex = this.toArrayIndex(dayIndex);
                    currentDayAuthorGraphHeight = this.calculateAuthorGraphHeight(this.accumulatedWorkPerDay[authorIndex][seriesIndex], authorEstimatedWork, this.maxWorked);
                    if (Number.isFinite(this.accumulatedWorkPerDay[authorIndex][seriesIndex]))
                        remaining[graphIndex] += authorEstimatedWork - this.accumulatedWorkPerDay[authorIndex][seriesIndex];
                    else
                        valid[graphIndex] = false;
                    y = this.diagram.y + this.diagram.height - graphHeight[graphIndex] - currentDayAuthorGraphHeight;
                    const pointX = x - this.dayWidth / 2;
                    if (dayIndex >= (this.replayDayIndex < 0 ? 0 : 1) && dayIndex <= lastDayIndex + 1
                        && pointX >= this.diagram.x && pointX <= this.containerWidth
                        && Number.isFinite(this.accumulatedWorkPerDay[authorIndex][seriesIndex]) && Number.isFinite(y)) {
                        const points = authorPoints.get(dayIndex) ?? [];
                        points.push({
                            authorName: author.userName || 'Unknown',
                            authorSeconds: authorEstimatedWork - this.accumulatedWorkPerDay[authorIndex][seriesIndex],
                            y,
                        });
                        authorPoints.set(dayIndex, points);
                    }
                }

                if (x !== lastX) {
                    // ---a new day started, so we can draw the polygon of last day
                    if (yesterdayX !== 0 && lastX !== 0) {
                        if (!top.length) {
                            top.push(`${yesterdayX - this.dayWidth / 2},${yesterdayY}`);
                            bottom.push(`${yesterdayX - this.dayWidth / 2},${yesterdayY2}`);
                        }
                        if (Number.isFinite(lastY) && Number.isFinite(lastY2)) {
                            top.push(`${lastX - this.dayWidth / 2},${lastY}`);
                            bottom.push(`${lastX - this.dayWidth / 2},${lastY2}`);
                        }
                    }
                    yesterdayX = lastX;
                    yesterdayY = lastY;
                    yesterdayY2 = lastY2;
                }
                lastX = x;
                lastY = y;
                if (dayIndex <= maxDayIndex + 2) {
                    lastY2 = this.diagram.y + this.diagram.height - graphHeight[graphIndex];
                    graphHeight[graphIndex] += currentDayAuthorGraphHeight;
                }
            }
            if (top.length)
                group.appendChild(SvgUtils.createPolygon({
                    points: [...top, ...bottom.reverse()].join(' '),
                    fill: ColorUtils.intToHex(author.color), 'fill-opacity': AREA_OPACITY,
                    // A line in the color of the page separates people, also if two of them have the same color.
                    stroke: ColorUtils.intToHex(this.theme.chartTheme.backgroundColor), 'stroke-width': 1.5,
                }));
            authorIndex++;
        }

        svg.appendChild(group);
        if (renderedAuthors) {
            const points: ActualInspectionPoint[] = [];
            for (const [index, samples] of authorPoints) {
                const graphIndex = index + graphOffset;
                if (!valid[graphIndex] || !Number.isFinite(graphHeight[graphIndex]))
                    continue;
                const x = firstDayX + (index - this.scrollOffset + this.calendarXAxes.priRun) * this.dayWidth - this.dayWidth / 2;
                for (const sample of samples) {
                    points.push({
                        date: DateUtils.addDay(firstDay, index - 1),
                        seconds: remaining[graphIndex],
                        authorName: sample.authorName,
                        authorSeconds: sample.authorSeconds,
                        x,
                        y: sample.y,
                    });
                }
            }
            this.actualInspectionPoints = points;
        }
    }

    // ── Java: protected void drawOptimalBurnDownGuide(int firstDayX, Duration estimatedWork) ──
    private drawOptimalBurnDownGuide(svg: SVGElement, firstDayX: number, estimatedWork: number, className: string): void {
        const firstDay = this.milestones.get('S')!.time;
        const lastDay = this.milestones.get('E')!.time;
        const workingDays = DateUtils.calculateWorkingDaysIncluding(firstDay, lastDay);
        const workPerWorkingDay = estimatedWork / workingDays;

        let workingdays = 0;
        const lastX = firstDayX + (DateUtils.calculateDays(firstDay, firstDay) - this.scrollOffset + this.calendarXAxes.priRun) * this.calendarXAxes.dayOfWeek.getWidth() - this.calendarXAxes.dayOfWeek.getWidth() / 2 + 1;
        const lastY = this.diagram.y + this.diagram.height - this.calculateGraphHeight(estimatedWork);

        const points = [`${lastX},${lastY}`];
        for (let currentDay = new Date(firstDay); currentDay.getTime() <= lastDay.getTime(); currentDay = DateUtils.addDay(currentDay, 1)) {
            const daysX = firstDayX + (DateUtils.calculateDays(firstDay, currentDay) - this.scrollOffset + this.calendarXAxes.priRun) * this.calendarXAxes.dayOfWeek.getWidth() + this.calendarXAxes.dayOfWeek.getWidth() / 2 - 1;
            // const daysX = this.calculateX(currentDay, firstDay, SECONDS_PER_WORKING_DAY)
            const dow = currentDay.getDay();
            if (dow !== 6 && dow !== 0) workingdays++;
            const work = estimatedWork - workingdays * workPerWorkingDay;
            const y = this.diagram.y + this.diagram.height - this.calculateGraphHeight(work);
            points.push(`${daysX},${y}`);
        }
        this.drawGuide(svg, points, className);
    }

    /**
     * Draw the burn down guide taken from the gantt chart.
     * Mirrors Java: private void drawPlannedBurnDownGuide(int firstDayX, BurnDownGuide guide)
     */
    private drawPlannedBurnDownGuide(svg: SVGElement, firstDayX: number, guide: number[], className: string): void {
        const points = guide.map((work, i) => {
            const x = firstDayX + (i - this.scrollOffset + this.calendarXAxes.priRun - 0.5) * this.dayWidth + 1;
            return `${x},${this.diagram.y + this.diagram.height - this.calculateGraphHeight(work)}`;
        });
        this.drawGuide(svg, points, className);
    }

    private drawGuide(svg: SVGElement, points: string[], className: string): void {
        const attributes = {points: points.join(' '), fill: 'none', 'stroke-linejoin': 'round'};
        svg.appendChild(SvgUtils.createPolyline({
            ...attributes, stroke: ColorUtils.intToHex(this.theme.chartTheme.backgroundColor), 'stroke-width': LINE_BORDER_WIDTH,
        }));
        svg.appendChild(SvgUtils.createPolyline({
            ...attributes, stroke: ColorUtils.intToHex(this.theme.burndownTheme.plannedGuideColor), 'stroke-width': LINE_WIDTH, class: className,
        }));
    }

    /** Draws the work that is left on each day until the forecast. The line is flat when nobody can work. */
    private drawForecastLine(svg: SVGElement): void {
        if (!this.forecast?.startDay || !this.forecast.remainingSeconds.length)
            return;
        const start = DateUtils.getDayMidnight(new Date(this.forecast.startDay));
        const points = this.forecast.remainingSeconds.map((seconds, index) => {
            const x = this.calculateDayX(DateUtils.addDay(start, index)) + this.dayWidth / 2;
            return `${x},${this.diagram.y + this.diagram.height - this.calculateGraphHeight(seconds)}`;
        }).join(' ');
        svg.appendChild(SvgUtils.createPolyline({
            points, fill: 'none', stroke: ColorUtils.intToHex(this.theme.chartTheme.backgroundColor), 'stroke-width': LINE_BORDER_WIDTH,
        }));
        svg.appendChild(SvgUtils.createPolyline({
            points, fill: 'none', stroke: ColorUtils.intToHex(this.extrapolationColor), 'stroke-width': LINE_WIDTH,
            'stroke-dasharray': '6 4', class: 'extrapolation-line',
        }));
    }

    // ── Java: private void drawWatermark(int x, int y, String watermark, Color watermarkColor) ──
    private drawWatermark(svg: SVGElement, x: number, y: number, watermark: string, watermarkColor: number | null): void {
        svg.appendChild(SvgUtils.createText(x, y, watermark, {
            fill: ColorUtils.intToHex(watermarkColor),
            'font-size': '48px', 'font-family': FontSpec.SANS_SERIF, 'font-weight': '600',
        }));
    }

    // ── Java: private void drawYAxes(int startX, Duration estimatedWork) ──
    private drawYAxes(svg: SVGElement, startX: number, estimatedWork: number): void {
        const axisX = startX - this.dayWidth / 2;
        for (const {hour, y} of this.calculateTicks(estimatedWork)) {
            svg.appendChild(SvgUtils.createLine(axisX, y, this.getChartEndX(), y, {
                stroke: ColorUtils.intToHex(hour === 0 ? this.theme.burndownTheme.ticksColor : this.theme.ganttTheme.gridColor),
                'vector-effect': 'non-scaling-stroke',
            }));
        }
    }

    /** Draws the hours left of the graph. They stay at the left edge when the start of the graph is scrolled out. */
    private drawYAxisLabels(svg: SVGElement, startX: number, estimatedWork: number): void {
        for (const {hour, y} of this.calculateTicks(estimatedWork)) {
            if (hour > 0)
                svg.appendChild(SvgUtils.createText(Math.max(startX - this.dayWidth / 2 - 8, Y_AXIS_LABEL_MIN_X), y + 4, `${hour}h`, {
                    fill: ColorUtils.intToHex(this.theme.burndownTheme.tickTextColor), class: 'y-axis-label',
                    'font-size': 12, 'font-family': FontSpec.SANS_SERIF, 'text-anchor': 'end',
                    stroke: ColorUtils.intToHex(this.theme.chartTheme.backgroundColor), 'stroke-width': 4, 'paint-order': 'stroke', 'stroke-linejoin': 'round',
                }));
        }
    }

    private calculateTicks(estimatedWork: number): { hour: number; y: number }[] {
        const bottom = this.diagram.y + this.diagram.height;
        const hours = estimatedWork / SECONDS_PER_HOUR;
        const step = TICK_HOURS.find(value => hours / value <= MAX_TICKS) ?? TICK_HOURS[TICK_HOURS.length - 1];
        const ticks = [];
        for (let hour = 0; hour <= hours; hour += step)
            ticks.push({hour, y: bottom - this.calculateGraphHeight(hour * SECONDS_PER_HOUR)});
        return ticks;
    }

    private getChartEndX(): number {
        return this.diagram.x + (this.days - this.scrollOffset) * this.dayWidth;
    }
}
