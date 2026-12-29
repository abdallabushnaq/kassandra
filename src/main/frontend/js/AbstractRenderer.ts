// abstract-renderer.ts
// Base class for chart content renderers.
// Mirrors Java: LegacyAbstractRenderer
//
// Copyright (C) 2025-2026 Abdalla Bushnaq – Apache License 2.0

import {ColorUtils} from './ColorUtils.js';
import {SvgUtils} from './SvgUtils.js';
import {DateUtils} from './DateUtils.js';
import {CalendarXAxes} from './CalendarXAxes.js';
import {CalendarSize} from './CalendarSize.js';
import {GraphSquare} from './GraphSquare.js';
import {RenderLayer} from './RenderLayer.js';
import {Theme} from './theme/Theme.js';
import {Milestones} from './Milestones.js';
import type {IRenderer} from './IRenderer.js';
import {AbstractChart} from "./AbstractChart.js";
import {Milestone} from './Milestone.js';
import {GraphColorUtil} from "./GraphColorUtil.js";
import type {CalendarAxesZoomSettings} from './CalendarAxesZoomSettings.js';

export abstract class AbstractRenderer implements IRenderer {
    chart: AbstractChart;
    chartWidth: number;
    chartHeight: number;
    theme: Theme;
    milestones: Milestones = new Milestones();
    calendarXAxes: CalendarXAxes;
    days: number;
    firstDayX: number;
    scrollOffset: number;
    visualScale: number;
    preRun: number;
    postRun: number;
    diagram: GraphSquare;
    calendarAtBottom: boolean;
    /** Visible viewport width in pixels, externally driven by container size. */
    containerWidth: number;
    containerHeight: number;

    protected constructor(
        chart: AbstractChart,
        /*milestones: Milestones,*/
        preRun: number,
        postRun: number,
        calendarAxesZoom: CalendarAxesZoomSettings,
    ) {
        this.chart = chart;
        this.chartWidth = 0;
        this.chartHeight = 400;
        this.theme = chart.theme;
        // this.milestones = milestones;
        this.days = 3;
        this.firstDayX = 0;
        this.scrollOffset = 0;
        this.visualScale = 1.0;
        this.preRun = preRun;
        this.postRun = postRun;
        this.calendarAtBottom = false;
        this.diagram = new GraphSquare();
        this.calendarXAxes = new CalendarXAxes(this, preRun, postRun, calendarAxesZoom);
        this.containerWidth = 800;
        this.containerHeight = 600;
    }

    calculateChartHeight(): number {
        return this.chartHeight;
    }

    calculateChartWidth(): number {
        return this.chartWidth;
    }

    /** Abstract – draw chart content into the SVG. */
    draw(_svg: SVGElement, _x: number, _y: number): void { /* to be overridden */
    }

    drawMilestones(svg: SVGElement): void {
        this.calendarXAxes.drawMilestones(svg);
    }

    calculateDayX(date: Date): number {
        const firstMilestoneDay = this.milestones.firstMilestone!;
        const firstMilestoneX = this.firstDayX + this.calendarXAxes.dayOfWeek.getWidth() / 2;
        return firstMilestoneX + (DateUtils.calculateDays(firstMilestoneDay, date) - this.scrollOffset + this.calendarXAxes.priRun) * this.calendarXAxes.dayOfWeek.getWidth();
    }

    calculateX(date: Date, startTime: Date | null, secondsPerDay: number): number {
        if (startTime == null)
            return 0;
        const firstMilestoneDay = this.milestones.firstMilestone;
        const firstMilestoneX = this.firstDayX + this.calendarXAxes.dayOfWeek.getWidth() / 2;
        // const dayIndex = DateUtils.calculateDayIndex(datetimeStr, this.chartStart!);
        const workedToday = (date.getTime() - startTime.getTime()) / 1000;
        // const timeOfDayX = Math.floor(workedToday * this.legacyCalendarXAxes.dayOfWeek.getWidth() / secondsPerDay);
        // return this.dayIndexToPixelX(dayIndex) + timeOfDayX;
        const dayX = firstMilestoneX + (DateUtils.calculateDays(firstMilestoneDay, date) - this.scrollOffset + this.calendarXAxes.priRun) * this.calendarXAxes.dayOfWeek.getWidth();
        const timeOfDayX = Math.floor(((workedToday * this.calendarXAxes.dayOfWeek.getWidth()) / secondsPerDay));
        return dayX + timeOfDayX;

    }


    /** Marks weekends, if single days are wide enough. Lines are drawn by {@link drawDateLine}. */
    drawDayBars(g: SVGElement, currentDay: Date, layer: RenderLayer): void {
        const dw = this.calendarXAxes.dayOfWeek.getWidth();
        const x = this.calculateDayX(currentDay) - dw / 2;
        if (layer === RenderLayer.BORDERS)
            this.drawDateLine(g, currentDay, this.diagram.y, this.diagram.height);
        if (layer !== RenderLayer.BACKGROUND_AND_TEXT || DateUtils.isWorkDay(currentDay) || !this.calendarXAxes.isDayBarsVisible()
            || SvgUtils.isClipped(x, x + dw, this.chart.containerWidth))
            return;
        g.appendChild(SvgUtils.createRect(x, this.diagram.y, dw, this.diagram.height, {
            fill: ColorUtils.intToHex(GraphColorUtil.getDayOfWeekBgColor(this.theme, currentDay)),
        }));
    }

    /**
     * Draws a line at the start of a day. Far away, only a new week, month or year has a line. In the middle, the marked
     * weekends are enough. Close up, each day has a line, because it is hard to see where a wide day starts and ends.
     */
    protected drawDateLine(g: SVGElement, currentDay: Date, y: number, height: number): void {
        const x = this.calculateDayX(currentDay) - this.calendarXAxes.dayOfWeek.getWidth() / 2;
        const hasLine = this.calendarXAxes.isDayBarsVisible() ? this.calendarXAxes.areDayLinesVisible() : this.calendarXAxes.isLabelDay(currentDay);
        if (!hasLine || SvgUtils.isClipped(x, x + 1, this.chart.containerWidth))
            return;
        g.appendChild(SvgUtils.createLine(x, y, x, y + height, {
            stroke: ColorUtils.intToHex(this.theme.ganttTheme.gridColor), 'vector-effect': 'non-scaling-stroke',
        }));
    }

    calculateDayWidth(): void {
        this.days = this.calculateMaxDays();
        this.calendarXAxes.dayOfWeek.setWidth(this.chartWidth / this.days);
    }

    /**
     * Mirrors Java: protected void initPosition(int x, int y).
     * Positions the calendar header and the diagram (plot area) either with the calendar
     * above the diagram (default) or below it (calendarAtBottom), matching the Java layout
     * exactly so combined charts (e.g. LegacyGanttBurndownChart) can stack a burndown plot with its
     * calendar drawn at the bottom directly above the Gantt chart's own calendar.
     */
    initPosition(x: number, y: number): void {
        this.firstDayX = x;
        if (this.calendarAtBottom) {
            this.calendarXAxes.initPosition(x, y);
            this.diagram.initPosition(x, y);
            this.calendarXAxes.initPosition(x, this.diagram.y + this.diagram.height + 1);
        } else {
            this.calendarXAxes.initPosition(x, y);
            this.diagram.initPosition(x, y + this.calendarXAxes.getHeight());
        }
    }

    initSize(x: number, calendarAtBottom: boolean, calendarSize: CalendarSize, containerWidth: number): void {
        this.calendarAtBottom = calendarAtBottom;
        this.calendarXAxes.calendarSize = calendarSize;
        this.calculateDayWidth();
        this.chartWidth = containerWidth;
        this.chartHeight = this.calculateChartHeight();
        this.firstDayX = x;
        // if (calendarAtBottom) {
        this.calendarXAxes.initSize(this.chartWidth, this.calendarXAxes.dayOfWeek.getWidth() ?? 0, calendarAtBottom, calendarSize,);
        this.diagram.initSize(this.chartWidth - x, this.chartHeight - this.calendarXAxes.getHeight(),);
        this.calendarXAxes.initSize(this.chartWidth, this.calendarXAxes.dayOfWeek.getWidth() ?? 0, calendarAtBottom, calendarSize,);
        // } else {
        //     this.legacyCalendarXAxes.initSize(this.chartWidth, this.legacyCalendarXAxes.dayOfWeek.getWidth() ?? 0, calendarAtBottom, calendarSize,);
        //     this.diagram.initSize(this.chartWidth - x, this.chartHeight - this.legacyCalendarXAxes.getHeight(),);
        //     this.legacyCalendarXAxes.initSize(this.chartWidth, this.legacyCalendarXAxes.dayOfWeek.getWidth() ?? 0, calendarAtBottom, calendarSize,);
        // }


        // if (calendarAtBottom) {
        //     legacyCalendarXAxes.initSize(chartWidth, legacyCalendarXAxes.dayOfWeek.getWidth(), calendarAtBottom, calendarSize);
        //     diagram.initSize(chartWidth - x, chartHeight - legacyCalendarXAxes.getHeight());
        //     legacyCalendarXAxes.initSize(chartWidth, legacyCalendarXAxes.dayOfWeek.getWidth(), calendarAtBottom, calendarSize);
        // } else {
        //     legacyCalendarXAxes.initSize(chartWidth, legacyCalendarXAxes.dayOfWeek.getWidth(), calendarAtBottom, calendarSize);
        //     diagram.initSize(chartWidth - x, chartHeight - legacyCalendarXAxes.getHeight());
        //     legacyCalendarXAxes.initSize(chartWidth, legacyCalendarXAxes.dayOfWeek.getWidth(), calendarAtBottom, calendarSize);
        // }

    }

    calculateMaxDays(): number {
        return DateUtils.calculateDays(this.milestones.firstMilestone!, this.milestones.lastMilestone!)
            + 1 + this.calendarXAxes.priRun + this.calendarXAxes.postRun;
    }

    protected createMilestones(start: Date | null, now: Date | null, end: Date | null, firstWorklog: Date | null,
                               lastWorklog: Date | null, release: Date | null): void {
        if (start != null) {
            this.milestones.addMilestone(new Milestone(start, 'S', 'Start (Start of project)'));
        }
        if (now != null) {
            this.milestones.addMilestone(new Milestone(now, 'N', 'Now (current date)'));
        }
        if (end != null) {
            this.milestones.addMilestone(new Milestone(end, 'E', 'End (End of project)'));
        }
        if (release != null) {
            this.milestones.addMilestone(new Milestone(release, 'R', 'Release (Estimated release date)'));
        }
        // if (firstWorklog != null && (start == null || firstWorklog.getTime() !== start.getTime())) {
        //     this.milestones.addMilestone(new Milestone(firstWorklog, 'F', 'First punch-in'));
        // }
        // if (lastWorklog != null && (end == null || lastWorklog.getTime() !== end.getTime())) {
        //     this.milestones.addMilestone(new Milestone(lastWorklog, 'L', 'Last punch-out'));
        // }
        this.milestones.calculate();

        // if (start)
        //     this.milestones.firstMilestone = start;
        // if (end)
        //     this.milestones.lastMilestone = end;
    }

    // protected calculateDayIndex(date: Date | null): number {
    //     if (date == null)
    //         return 0;
    //     const firstMilestoneDay = this.milestones.firstMilestone;
    //     return DateUtils.calculateDays(firstMilestoneDay, date);
    // }

    protected drawCalendar(g: SVGElement, drawDays: boolean = true, viewportWidth: number) {
        this.calendarXAxes.drawCalendar(g, drawDays, viewportWidth);
    }

    // protected calculateMaxDays(): number {
    //     return DateUtils.calculateDays(this.milestones.firstMilestone, this.milestones.lastMilestone) + 1 + this.legacyCalendarXAxes.priRun + this.legacyCalendarXAxes.postRun;
    // }


}
