// CalendarXAxes.ts
// The dates above or below a chart: one row with weeks, months or years, and a row with the days when there is space.
//
// Copyright (C) 2025-2026 Abdalla Bushnaq – Apache License 2.0

import {ColorUtils} from './ColorUtils.js';
import {SvgUtils} from './SvgUtils.js';
import {DateUtils} from './DateUtils.js';
import {CalendarElement} from './CalendarElement.js';
import {FontMetrics} from './FontMetrics.js';
import {FontSpec} from './FontSpec.js';
import {CalendarSize} from './CalendarSize.js';
import {RenderLayer} from './RenderLayer.js';
import type {IRenderer} from './IRenderer.js';
import type {CalendarAxesZoomSettings} from './CalendarAxesZoomSettings.js';

export const MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];

/** Width of a day on the screen from which each day has a line. The widest day has 32 pixels. */
const DAY_LINES_MIN_WIDTH = 28;

type LabelUnit = 'week' | 'month' | 'year';

export class CalendarXAxes {
    /** Space below the dates, used for the replay slider. */
    additionalBottomHeight = 0;
    parent: IRenderer;
    priRun: number;
    postRun: number;
    /** Names of weeks, months or years. */
    dates: CalendarElement;
    dayOfMonth: CalendarElement;
    /** Holds the width of a day. */
    dayOfWeek: CalendarElement;
    calendarAtBottom: boolean;
    calendarSize: CalendarSize;
    width: number;
    x: number;
    y = 0;
    private readonly todayFont = new FontSpec(FontSpec.SANS_SERIF, 12, '600');
    private readonly fontMetrics: FontMetrics;
    private readonly zoomSettings: CalendarAxesZoomSettings;

    constructor(parent: IRenderer, priRun: number, postRun: number, zoomSettings: CalendarAxesZoomSettings) {
        this.parent = parent;
        this.priRun = priRun;
        this.postRun = postRun;
        this.zoomSettings = zoomSettings;
        this.dates = new CalendarElement(new FontSpec(FontSpec.SANS_SERIF, 12, FontSpec.PLAIN), null, null, 24);
        this.dayOfMonth = new CalendarElement(new FontSpec(FontSpec.SANS_SERIF, 10, FontSpec.PLAIN), null, null, 16);
        this.dayOfWeek = new CalendarElement(new FontSpec(FontSpec.SANS_SERIF, 10, FontSpec.PLAIN), null, null, 0);
        this.fontMetrics = new FontMetrics(this.dates.getFont());
        this.calendarAtBottom = false;
        this.calendarSize = CalendarSize.YEARS;
        this.width = 0;
        this.x = 0;
    }

    /** Height of all rows. */
    getHeight(): number {
        if (!this.areDatesVisible())
            return this.additionalBottomHeight;
        return this.dates.getHeight() + (this.isDayOfMonthVisible() ? this.dayOfMonth.getHeight() : 0) + this.additionalBottomHeight;
    }

    /** Middle of the space below the dates. */
    getAdditionalY(): number {
        return this.y + this.getHeight() - this.additionalBottomHeight / 2;
    }

    drawCalendar(svgGroup: SVGElement, drawDays: boolean, viewportWidth: number): void {
        const firstDay = DateUtils.addDay(this.parent.milestones.firstMilestone!, -this.priRun);
        const lastDay = DateUtils.maxDate(this.parent.milestones.lastMilestone!,
            DateUtils.addDay(this.parent.milestones.firstMilestone!, this.parent.days - 1));
        if (drawDays) {
            for (const layer of [RenderLayer.BACKGROUND_AND_TEXT, RenderLayer.BORDERS]) {
                for (let day = new Date(firstDay); day <= lastDay; day = DateUtils.addDay(day, 1))
                    this.parent.drawDayBars(svgGroup, day, layer);
            }
        }
        if (this.areDatesVisible())
            this.drawDates(svgGroup, firstDay, lastDay, viewportWidth);
    }

    /** Draws the line for today through the chart, and its name if the dates are above the chart. */
    drawMilestones(svg: SVGElement): void {
        const today = this.parent.milestones.get('N');
        if (!today)
            return;
        const x = this.calculateDayX(today.time);
        const color = ColorUtils.intToHex(this.parent.theme.xAxesTheme.nowEventColor);
        const diagram = this.parent.diagram;
        const nameAbove = this.areDatesVisible() && !this.calendarAtBottom;
        svg.appendChild(SvgUtils.createLine(x, diagram.y - (nameAbove ? 3 : 0), x, diagram.y + diagram.height, {
            class: 'today-line', stroke: color, 'stroke-width': '1.5', 'pointer-events': 'none',
        }));
        if (nameAbove)
            svg.appendChild(SvgUtils.createText(x, this.dates.getY() + 15, 'Today', {
                class: 'today-label', fill: color, ...SvgUtils.createFontSpecAttribute(this.todayFont), 'text-anchor': 'middle',
            }));
    }

    /** Calculate X position for the middle of a given date. */
    calculateDayX(date: Date): number {
        if (!this.parent.milestones.firstMilestone)
            return 0;
        const firstMilestoneX = this.x + this.dayOfWeek.getWidth() / 2;
        return firstMilestoneX
            + (DateUtils.calculateDays(this.parent.milestones.firstMilestone, date) - this.parent.scrollOffset + this.priRun)
            * this.dayOfWeek.getWidth();
    }

    initPosition(x: number, y: number): void {
        this.x = x;
        this.y = y;
        this.dates.setY(y);
        this.dayOfMonth.setY(y + this.dates.getHeight() - 4);
    }

    initSize(width: number, dayWidth: number, calendarAtBottom: boolean, calendarSize: CalendarSize): void {
        this.calendarAtBottom = calendarAtBottom;
        this.width = width;
        this.dayOfWeek.setWidth(dayWidth);
        this.dayOfMonth.setWidth(dayWidth);
        this.calendarSize = calendarSize;
    }

    /** True if single days are wide enough for weekends, lines and the replay slider. */
    isDayBarsVisible(): boolean {
        return this.getEffectiveDayWidth() >= this.zoomSettings.dayOfWeekMinDayWidth;
    }

    /** True if the days are so wide that each one needs a line. */
    areDayLinesVisible(): boolean {
        return this.getEffectiveDayWidth() >= DAY_LINES_MIN_WIDTH;
    }

    isDayOfMonthVisible(): boolean {
        return this.getEffectiveDayWidth() >= this.zoomSettings.dayOfMonthMinDayWidth;
    }

    /** True for a day that starts a new week, month or year, depending on the zoom. */
    isLabelDay(date: Date): boolean {
        switch (this.getLabelUnit()) {
            case 'week':
                return date.getDay() === 1;
            case 'month':
                return date.getDate() === 1;
            default:
                return date.getDate() === 1 && date.getMonth() === 0;
        }
    }

    private areDatesVisible(): boolean {
        return this.calendarSize === CalendarSize.YEARS;
    }

    private getLabelUnit(): LabelUnit {
        const dayWidth = this.getEffectiveDayWidth();
        if (dayWidth >= this.zoomSettings.weekMinDayWidth)
            return 'week';
        return dayWidth >= this.zoomSettings.monthMinDayWidth ? 'month' : 'year';
    }

    private getEffectiveDayWidth(): number {
        return this.dayOfWeek.getWidth() * this.parent.visualScale;
    }

    private drawDates(svgGroup: SVGElement, firstDay: Date, lastDay: Date, viewportWidth: number): void {
        const theme = this.parent.theme.xAxesTheme;
        const unit = this.getLabelUnit();
        const dayWidth = this.dayOfWeek.getWidth();
        const today = this.calendarAtBottom ? null : this.parent.milestones.get('N');
        const todayX = today ? this.calculateDayX(today.time) : null;
        const todayWidth = this.fontMetrics.stringWidth('Today') + 16;
        let lastLabelEnd = Number.NEGATIVE_INFINITY;
        for (let day = new Date(firstDay); day <= lastDay; day = DateUtils.addDay(day, 1)) {
            const x = this.calculateDayX(day);
            if (SvgUtils.isClipped(x - 80, x + 80, viewportWidth))
                continue;
            if (this.isDayOfMonthVisible())
                svgGroup.appendChild(SvgUtils.createText(x, this.dayOfMonth.getY() + 10, String(day.getDate()), {
                    class: 'day-label',
                    fill: ColorUtils.intToHex(DateUtils.isWorkDay(day) ? theme.dayOfMonthTextColor : theme.dayOfMonthWeekendTextColor),
                    ...SvgUtils.createFontSpecAttribute(this.dayOfMonth.getFont()), 'text-anchor': 'middle',
                }));
            if (!this.isLabelDay(day))
                continue;
            const text = this.formatLabel(day, unit);
            const labelX = x - dayWidth / 2;
            const width = this.fontMetrics.stringWidth(text);
            // The name "Today" is more important than a date at the same place.
            const hidden = todayX !== null && labelX + width / 2 > todayX - todayWidth / 2 && labelX - width / 2 < todayX + todayWidth / 2;
            if (hidden || labelX - width / 2 < lastLabelEnd + 8)
                continue;
            lastLabelEnd = labelX + width / 2;
            svgGroup.appendChild(SvgUtils.createText(labelX, this.dates.getY() + 15, text, {
                class: 'date-label',
                fill: ColorUtils.intToHex(theme.monthTextColor),
                ...SvgUtils.createFontSpecAttribute(this.dates.getFont()), 'text-anchor': 'middle',
            }));
        }
    }

    private formatLabel(day: Date, unit: LabelUnit): string {
        if (unit === 'year')
            return String(day.getFullYear());
        if (unit === 'month')
            return day.getMonth() === 0 ? `January ${day.getFullYear()}` : MONTHS[day.getMonth()];
        return formatShortDate(day);
    }
}

/** For example "Feb 16". */
export function formatShortDate(day: Date): string {
    return `${MONTHS[day.getMonth()].substring(0, 3)} ${day.getDate()}`;
}
