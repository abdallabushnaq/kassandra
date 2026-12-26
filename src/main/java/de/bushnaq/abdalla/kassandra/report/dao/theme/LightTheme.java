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

package de.bushnaq.abdalla.kassandra.report.dao.theme;

import de.bushnaq.abdalla.kassandra.ai.stablediffusion.StableDiffusionConfig;
import de.bushnaq.abdalla.kassandra.report.dao.ETheme;
import de.bushnaq.abdalla.util.ColorUtil;
import org.springframework.stereotype.Component;

import java.awt.*;

@Component
public class LightTheme extends Theme {
    public LightTheme(StableDiffusionConfig stableDiffusionConfig) {
        super(ETheme.light);
        Color basicTextColor = Color.WHITE;
        Color baseBgColor    = ColorUtil.hexStringToColor(stableDiffusionConfig.getAvatarLightBackgroundColor());


        //---------------------------------------------------------------------
        //-- ChartTheme
        //---------------------------------------------------------------------
        chartTheme.backgroundColor          = new Color(0xffffff);
        chartTheme.chartBorderColor         = new Color(0xaaaaaa);
        chartTheme.captionTextColor         = new Color(0x1a1d23);
        chartTheme.footerTextColor          = new Color(0x6b7280);
        chartTheme.graphTextBackgroundColor = chartTheme.backgroundColor;
        chartTheme.surroundingSquareColor   = new Color(0xaaaaaa);
        chartTheme.dayOfweekSaturdayBgColor = new Color(0xf6f7f9);
        chartTheme.dayOfweekSundayBgColor   = new Color(0xf6f7f9);
        //---------------------------------------------------------------------


        //---------------------------------------------------------------------
        //-- CalendarTheme
        //---------------------------------------------------------------------
        calendarTheme.fillingDayTextColor = new Color(0xe2dbdb); // very Light gray for filling days before and after the days we are interested in
        calendarTheme.holidayBgColor      = new Color(183, 216, 240);  // Light blue
        calendarTheme.holidayTextColor    = new Color(123, 180, 200);  // Light blue
        calendarTheme.monthNameColor      = new Color(0xff6336);  // Red for month names
        calendarTheme.normalDayTextColor  = new Color(0x323232);  // almost black
        calendarTheme.sickBgColor         = new Color(0xfff2e8); // Light red
        calendarTheme.sickTextColor       = new Color(0xff6d5b); // Light red
        calendarTheme.todayBgColor        = new Color(0xff3a30);  // Red circle for today
        calendarTheme.todayTextColor      = Color.white;  // White text for today
        calendarTheme.tripBgColor         = new Color(183, 183, 183);// new Color(0xfffcea);  // Light yellow
        calendarTheme.tripTextColor       = new Color(64, 64, 64);//new Color(0xff931e);  // Light yellow
        calendarTheme.vacationBgColor     = new Color(183, 240, 216);  // Light green
        calendarTheme.vacationTextColor   = new Color(123, 200, 180);  // Light green
        calendarTheme.weekDayTextColor    = new Color(180, 180, 180);  // Light gray for weekends
        calendarTheme.weekendBgColor      = Color.WHITE;
        calendarTheme.weekendTextColor    = new Color(180, 180, 180);  // Light gray for weekends
        calendarTheme.yearTextColor       = new Color(80, 80, 80);  // Dark gray for year display
        //---------------------------------------------------------------------

        //---------------------------------------------------------------------
        //-- XAxesTheme
        //---------------------------------------------------------------------
        //-------------------------- Day of Month
        xAxesTheme.dayOfMonthBgColor          = new Color(0xababab);
        xAxesTheme.dayOfMonthBorderColor      = Color.WHITE;
        xAxesTheme.dayOfMonthTextColor        = new Color(0x5b6270);
        xAxesTheme.dayOfMonthWeekendBgColor   = new Color(0xd7d7d7);
        xAxesTheme.dayOfMonthWeekendTextColor = new Color(0x6b7280);
        //------------------------- Day of Week
        xAxesTheme.dayOfweekBgColor     = new Color(0xffffff);
        xAxesTheme.dayOfWeekBorderColor = Color.WHITE;
        xAxesTheme.dayOfWeekTextColor   = Color.BLACK;
//        xAxesTheme.dayOfweekSaturdayBgColor  = new Color(0xd7d7d7);
//        xAxesTheme.dayOfweekSundayBgColor    = new Color(0xd7d7d7);
        xAxesTheme.dayOfWeekWeekendTextColor = Color.BLACK;
        //------------------------- Month
        xAxesTheme.monthBorderColor = Color.WHITE;
        xAxesTheme.monthTextColor   = new Color(0x5b6270);
        //------------------------- Week
        xAxesTheme.weekBgColor     = new Color(0xababab);
        xAxesTheme.weekBorderColor = Color.WHITE;
        xAxesTheme.weekTextColor   = Color.WHITE;
        //------------------------- Year
        xAxesTheme.yearBgColor     = new Color(0xababab);
        xAxesTheme.yearBorderColor = Color.white;
        xAxesTheme.yearTextColor   = Color.WHITE;
        //-------------------------
        xAxesTheme.futureEventColor   = Color.blue;
        xAxesTheme.milestoneFlagColor = chartTheme.backgroundColor;
        xAxesTheme.milestoneTextColor = basicTextColor;
        xAxesTheme.nowEventColor      = new Color(0xcf2560);
        xAxesTheme.pastEventColor     = Color.lightGray;
        //---------------------------------------------------------------------

        //---------------------------------------------------------------------
        //-- GanttTheme
        //---------------------------------------------------------------------
        ganttTheme.relationColor           = new Color(0x6b7280);
        ganttTheme.criticalRelationColor   = new Color(0xb03a09);
        ganttTheme.deliveryBufferBgColor   = new Color(0x6b7280);
        ganttTheme.milestoneBgColor        = new Color(0x1a1d23);
        ganttTheme.milestoneTextColor      = new Color(0x5b6270);
        ganttTheme.storyColor              = new Color(0x1a1d23);
        ganttTheme.storyTextColor          = new Color(0x1a1d23);
        ganttTheme.taskTextColor           = new Color(0x5b6270);
        ganttTheme.taskBorderColor         = new Color(0x34, 0x66, 0xed);
        ganttTheme.progressColor           = Color.blue;
        ganttTheme.taskTransparency        = 0xff;
        ganttTheme.taskWeekEndTransparency = 64;
        ganttTheme.idBgColor               = new Color(0xffffff);
//        ganttTheme.ganttIdErrorColor            = new Color(0xff, 0x0, 0x0, 0xff);
        ganttTheme.idTextColor = new Color(0x6b7280);
//        ganttTheme.ganttIdTextErrorColor        = new Color(0xff, 0xff, 0xff, 0xff);
        ganttTheme.criticalTaskBorderColor = new Color(0xb03a09);
        ganttTheme.gridColor               = new Color(0xe4e7ec);
        //--DayStripeColors
        ganttTheme.outOfOfficeColor      = new Color(0x6b7280);
        ganttTheme.holidayBgColor        = new Color(0xf6f7f9);
        ganttTheme.sickBgColor           = new Color(0xf6f7f9);
        ganttTheme.tripBgColor           = new Color(0xf6f7f9);
        ganttTheme.vacationBgColor       = new Color(0xf6f7f9);
        ganttTheme.taskTickLineColor     = new Color(183, 216, 240);
        ganttTheme.taskTickTextColor     = new Color(0, 0, 0, 127);
        ganttTheme.requestMilestoneColor = Color.RED/*new Color(0xa7, 0x00, 0x00)*/;
        //---------------------------------------------------------------------


        //---------------------------------------------------------------------
        //-- BurndownTheme
        //---------------------------------------------------------------------
        burndownTheme.delayEventColor = new Color(0xb03a09);
        int   i     = 0;
        int[] alpha = {0xff/*, 0x30*/};

        for (i = 0; i < PALETTE_SIZE; i++) {
            Color paletteColor = getPaletteColor(i);
            burndownTheme.burnDownColor[i] = new Color(paletteColor.getRed(), paletteColor.getGreen(), paletteColor.getBlue(), alpha[0]);
        }
        burndownTheme.tickTextColor      = new Color(0x5b6270);
        burndownTheme.borderColor        = new Color(0xff, 0xcc, 0x00, 0x77);
        burndownTheme.optimaleGuideColor = new Color(0x1a1d23);
        burndownTheme.plannedGuideColor  = new Color(0x1a1d23);
        burndownTheme.ticksColor         = new Color(0xcfd4dc);
        burndownTheme.inTimeColor        = new Color(0x1b7345);
        burndownTheme.watermarkColor     = new Color(0x10, 0x10, 0x10, 0x10);
        //---------------------------------------------------------------------

        //---------------------------------------------------------------------
        //-- SprintOverviewTheme
        //---------------------------------------------------------------------
        sprintOverviewTheme.createdSprintBorderColor = new Color(0xcfd4dc);
        sprintOverviewTheme.attentionSprintBgColor   = new Color(0xfdeee6);
        sprintOverviewTheme.attentionSprintColor     = new Color(0xb03a09);
        sprintOverviewTheme.createdSprintBgColor = new Color(0xffffff);
        sprintOverviewTheme.startedSprintBgColor = new Color(0xe9ebf0);
        sprintOverviewTheme.closedSprintBgColor  = new Color(0xf6f7f9);
        sprintOverviewTheme.sprintTextColor      = new Color(0x1a1d23);
        sprintOverviewTheme.sprintDateTextColor  = new Color(0x5b6270);
        sprintOverviewTheme.sprintProgressColor  = new Color(0x5b6270);
        //---------------------------------------------------------------------


        // gray
//        Color basicBackgroundColor = new Color(0x7a7a7a);
//        Color basicBorderColor     = Color.WHITE;


//        dayOfMonthTextColor       = basicTextColor;
//        dayOfMonthBackgroundColor = basicBackgroundColor;

//        dayTextColor          = Color.BLACK;
//        dayBackgroundColor    = Color.WHITE;
//        dayDiagramBorderColor = new Color(0xf6f8ff);

//        delayClosedEventColor = new Color(255, 184, 184);
//        ticksBackgroundColor = chartBackgroundColor;

//        weekBackgroundColor = basicBackgroundColor;
//        weekTextColor       = basicTextColor;


//        int ps;//primary color
//        int pg;//primary color green
//        int ss;//secondary color
//        int sg;//secondary color green
//        int ts;//trinary color
//        int tg;//trinary color green


        //gray
        //        burnDownColor[i++] = new Color(0x0, 0x0, 0x0, 0xa1);
        //        burnDownColor[i++] = new Color(0x0, 0x0, 0x0, 0x51);
        //        burnDownColor[i++] = new Color(0x0, 0x0, 0x0, 0x21);


//        pastWorkDayRequestColor               = new Color(0x60, 0x00, 0xff, 0x40);
//        pastWeekendRequestColor               = new Color(0x60, 0x60, 0x60, 0x40);
//        futureWorkDayRequestColor             = new Color(0x00, 0x60, 0xff, 0x40);
//        futureWeekendRequestColor             = new Color(0x60, 0x60, 0x60, 0x40);

//        linkColor = new Color(0x23, 0x6a, 0x97);

//        bankHolidayColor = new Color(0xff, 0, 0, 0x80);
    }

//    private int generateColors(int ps, int pg, int ss, int sg, int ts, int tg, int i, int a) {
//        burndownTheme.burnDownColor[i++] = new Color(ps, sg, ts, a);
//        burndownTheme.burnDownColor[i++] = new Color(ts, pg, ss, a);
//        burndownTheme.burnDownColor[i++] = new Color(ss, tg, ps, a);
//        return i;
//    }
}
