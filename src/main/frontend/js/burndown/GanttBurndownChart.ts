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

import {AbstractChart} from '../AbstractChart.js';
import {Theme} from '../theme/Theme.js';
import {GanttRenderer} from '../gantt/GanttRenderer.js';
import {BurndownRenderer} from './BurndownRenderer.js';
import {CalendarSize} from '../CalendarSize.js';
import {DateUtils} from '../DateUtils.js';
import {GanttChartDto} from '../gantt/dto/GanttChartDto.js';
import {GanttBurndownChartDto} from './dto/GanttBurndownChartDto.js';

export class GanttBurndownChart extends AbstractChart {
    static readonly CHART_ID = 'gantt-burndown-chart';
    static readonly BURNDOWN_CHART_ID = 'burndown-chart';

    constructor(data: GanttBurndownChartDto, theme: Theme) {
        super('Work left per day',
            data.meta.copyright, data.meta.sprintName || '', '', '', GanttBurndownChart.CHART_ID, theme);
        this.addRenderer(new BurndownRenderer(this, data));
        const ganttData: GanttChartDto = {
            calendars: data.calendars || [],
            tasks: data.tasks || [],
            meta: {
                firstDayX: data.meta.firstDayX,
                chartStart: data.meta.chartStart,
                chartEnd: data.meta.chartEnd,
                copyright: data.meta.copyright,
                now: data.meta.now || undefined,
                sprintStart: data.meta.sprintStart,
                sprintEnd: data.meta.sprintEnd,
                sprintStatus: data.meta.sprintStatus || undefined,
                sprintName: data.meta.sprintName || undefined,
                preRun: data.meta.preRun,
                postRun: data.meta.postRun,
                theme: data.meta.theme,
                ganttZoom: data.meta.ganttZoom,
                calendarAxesZoom: data.meta.calendarAxesZoom,
                calendarSize: CalendarSize.MONTHS
            },
        };
        const gantt = new GanttRenderer(this, ganttData, data.meta.preRun || 0, data.meta.postRun || 0);
        gantt.showProgressBar = true;
        gantt.calendarXAxes.additionalBottomHeight = 8;
        // The user can scroll to the latest forecast of all days, so the range stays the same when the slider moves.
        for (const forecast of data.forecasts) {
            const lastDay = forecast.lastDay ? DateUtils.getDayMidnight(new Date(forecast.lastDay)) : null;
            if (lastDay && lastDay > gantt.milestones.lastMilestone!)
                gantt.milestones.lastMilestone = lastDay;
        }
        this.addRenderer(gantt);
    }

    updateViewState(dayWidth: number, scrollOffset: number, containerWidth: number, containerHeight: number): void {
        this.containerWidth = containerWidth;
        this.containerHeight = containerHeight;
        const burndown = this.renderers[0] as BurndownRenderer;
        this.captionElement.legend = burndown.getLegend();
        this.setChartWidth(containerWidth);

        burndown.dayWidth = dayWidth;
        burndown.calculateDayWidth();//TODO handle day width on LegacyAbstractRenderer level
        burndown.scrollOffset = scrollOffset;
        burndown.containerWidth = containerWidth;
        burndown.containerHeight = containerHeight;
        burndown.init();

        const gantt = this.renderers[1] as GanttRenderer;
        const progress = burndown.getReplayTaskProgress();
        for (const task of gantt.tasks) {
            const replayProgress = progress.get(String(task.id));
            if (replayProgress !== undefined)
                task.progress = replayProgress;
        }
        gantt.dayWidth = dayWidth;
        gantt.calculateDayWidth();//TODO handle day width on LegacyAbstractRenderer level
        gantt.scrollOffset = scrollOffset;
        gantt.containerWidth = containerWidth;
        gantt.containerHeight = containerHeight;
        gantt.init();

        const burndownHeight = burndown.calculateChartHeight();
        const ganttCalendarH = gantt.calendarXAxes.getHeight();
        const ganttTaskAreaH = gantt.tasks.length * (gantt.getTaskHeight() + 1);
        const ganttHeight = ganttCalendarH + ganttTaskAreaH;

        this.setChartHeight(burndownHeight + ganttHeight + this.captionElement.height + this.footerElement.height - 1);
        this.footerElement.y = burndownHeight + ganttHeight + this.captionElement.height;
    }

    override createReport(svg: SVGElement): void {
        const burndown = this.renderers[0] as BurndownRenderer;
        const gantt = this.renderers[1] as GanttRenderer;
        // svg.appendChild(SvgUtils.createRect(0, 0, this.chartWidth, this.chartHeight, {fill: '#f00000'}));
        // svg.appendChild(SvgUtils.createRect(0, this.captionElement.height, this.chartWidth, burndown.calculateChartHeight(), {fill: '#00f000'}));
        // svg.appendChild(SvgUtils.createRect(0, this.captionElement.height + burndown.calculateChartHeight(), this.chartWidth, gantt.calculateChartHeight(), {fill: '#0000f0'}));
        burndown.draw(svg, 0, this.captionElement.height);
        gantt.draw(svg, 0, this.captionElement.height + burndown.calculateChartHeight() + 1);
    }
}
