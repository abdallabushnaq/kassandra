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
public class DarkTheme extends Theme {
    public DarkTheme(StableDiffusionConfig stableDiffusionConfig) {
        super(ETheme.dark);

        Color basicTextColor   = new Color(0x9c9c9c);
        Color subtileTextColor = Color.lightGray;
        Color baseBgColor      = ColorUtil.colorFraction(ColorUtil.hexStringToColor(stableDiffusionConfig.getAvatarDarkBackgroundColor()), 1f);
        Color baseBorderColor  = ColorUtil.colorFraction(ColorUtil.hexStringToColor(stableDiffusionConfig.getAvatarDarkBackgroundColor()), 1.2f);

        //---------------------------------------------------------------------
        //-- ChartTheme
        //---------------------------------------------------------------------
        chartTheme.backgroundColor          = new Color(0x17191d);
        chartTheme.chartBorderColor         = baseBorderColor;
        chartTheme.captionTextColor         = new Color(0xeceef2);
        chartTheme.footerTextColor          = new Color(0x8f97a5);
        chartTheme.graphTextBackgroundColor = chartTheme.backgroundColor;
        chartTheme.surroundingSquareColor   = new Color(0xaaaaaa);
        chartTheme.dayOfweekSaturdayBgColor = new Color(0x1e2126);
        chartTheme.dayOfweekSundayBgColor   = new Color(0x1e2126);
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
        xAxesTheme.dayOfMonthBgColor          = ColorUtil.colorFraction(baseBgColor, 2);
        xAxesTheme.dayOfMonthBorderColor      = baseBorderColor;
        xAxesTheme.dayOfMonthTextColor        = new Color(0xa5acb8);
        xAxesTheme.dayOfMonthWeekendBgColor   = ColorUtil.colorFraction(baseBgColor, 1.5);
        xAxesTheme.dayOfMonthWeekendTextColor = new Color(0x8f97a5);
        //------------------------- Day of Week
        xAxesTheme.dayOfweekBgColor     = new Color(0x17191d);
        xAxesTheme.dayOfWeekBorderColor = baseBorderColor;
        xAxesTheme.dayOfWeekTextColor   = subtileTextColor;
//        xAxesTheme.dayOfweekSaturdayBgColor  = Color.lightGray;//ColorUtil.colorFraction(baseBgColor, 6.0);
//        xAxesTheme.dayOfweekSundayBgColor    = ColorUtil.colorFraction(baseBgColor, 6.0);
        xAxesTheme.dayOfWeekWeekendTextColor = subtileTextColor;
        //------------------------- Month
        xAxesTheme.monthBorderColor = baseBorderColor;
        xAxesTheme.monthTextColor   = new Color(0xa5acb8);
        //------------------------- Week
        xAxesTheme.weekBgColor     = ColorUtil.colorFraction(baseBgColor, 2);
        xAxesTheme.weekBorderColor = baseBorderColor;
        xAxesTheme.weekTextColor   = subtileTextColor;
        //------------------------- Year
        xAxesTheme.yearBgColor     = ColorUtil.colorFraction(baseBgColor, 2);
        xAxesTheme.yearBorderColor = baseBorderColor;
        xAxesTheme.yearTextColor   = subtileTextColor;
        //-------------------------
        xAxesTheme.futureEventColor   = Color.blue;
        xAxesTheme.milestoneFlagColor = Color.black;
        xAxesTheme.milestoneTextColor = Color.white;
        xAxesTheme.nowEventColor      = new Color(0xff7aa2);
        xAxesTheme.pastEventColor     = Color.lightGray;
        //---------------------------------------------------------------------

        //---------------------------------------------------------------------
        //-- GanttTheme
        //---------------------------------------------------------------------
        ganttTheme.relationColor           = new Color(0x8f97a5);
        ganttTheme.criticalRelationColor   = new Color(0xff9d80);
        ganttTheme.deliveryBufferBgColor   = new Color(0x8f97a5);
        ganttTheme.milestoneBgColor        = new Color(0xeceef2);
        ganttTheme.milestoneTextColor      = new Color(0xa5acb8);
        ganttTheme.storyColor              = new Color(0xeceef2);
        ganttTheme.storyTextColor          = new Color(0xeceef2);
        ganttTheme.taskTextColor           = new Color(0xa5acb8);
        ganttTheme.taskBorderColor         = new Color(0x34, 0x66, 0xed);
        ganttTheme.progressColor           = Color.blue;
        ganttTheme.taskTransparency        = 0xff;
        ganttTheme.taskWeekEndTransparency = 64;
        ganttTheme.idBgColor               = new Color(0x17191d);
//        ganttTheme.ganttIdErrorColor            = new Color(0xff, 0x0, 0x0, 0xff);
        ganttTheme.idTextColor = new Color(0x8f97a5);
//        ganttTheme.ganttIdTextErrorColor        = new Color(0xff, 0xff, 0xff, 0xff);
        ganttTheme.criticalTaskBorderColor = new Color(0xff9d80);
        ganttTheme.gridColor               = new Color(0x2e333b);
        //--DayStripeColors
        ganttTheme.outOfOfficeColor      = new Color(0x8f97a5);
        ganttTheme.holidayBgColor        = new Color(0x1e2126);
        ganttTheme.sickBgColor           = new Color(0x1e2126);
        ganttTheme.tripBgColor           = new Color(0x1e2126);
        ganttTheme.vacationBgColor       = new Color(0x1e2126);
        ganttTheme.taskTickLineColor     = new Color(183, 216, 240);
        ganttTheme.taskTickTextColor     = new Color(0, 0, 0, 127);
        ganttTheme.requestMilestoneColor = Color.RED/*new Color(0xa7, 0x00, 0x00)*/;
        //---------------------------------------------------------------------

        //---------------------------------------------------------------------
        //-- BurndownTheme
        //---------------------------------------------------------------------
        burndownTheme.delayEventColor = new Color(0xff9d80);
        int   i     = 0;
        int[] alpha = {0xff/*, 0x30*/};

        for (i = 0; i < PALETTE_SIZE; i++) {
            Color paletteColor = getPaletteColor(i);
            burndownTheme.burnDownColor[i] = new Color(paletteColor.getRed(), paletteColor.getGreen(), paletteColor.getBlue(), alpha[0]);
        }
        burndownTheme.tickTextColor      = new Color(0xa5acb8);
        burndownTheme.borderColor        = new Color(0xff, 0xcc, 0x00, 0x77);
        burndownTheme.optimaleGuideColor = new Color(0xeceef2);
        burndownTheme.plannedGuideColor  = new Color(0xeceef2);
        burndownTheme.ticksColor         = new Color(0x48505c);
        burndownTheme.inTimeColor        = new Color(0x6fcf9b);
        burndownTheme.watermarkColor     = new Color(0x10, 0x10, 0x10, 0x10);
        //---------------------------------------------------------------------

        //---------------------------------------------------------------------
        //-- SprintOverviewTheme
        //---------------------------------------------------------------------
        sprintOverviewTheme.createdSprintBorderColor = new Color(0x48505c);
        sprintOverviewTheme.attentionSprintBgColor   = new Color(0x3a2620);
        sprintOverviewTheme.attentionSprintColor     = new Color(0xff9d80);
        sprintOverviewTheme.createdSprintBgColor = new Color(0x17191d);
        sprintOverviewTheme.startedSprintBgColor = new Color(0x2e333c);
        sprintOverviewTheme.closedSprintBgColor  = new Color(0x1e2126);
        sprintOverviewTheme.sprintTextColor      = new Color(0xeceef2);
        sprintOverviewTheme.sprintDateTextColor  = new Color(0xa5acb8);
        sprintOverviewTheme.sprintProgressColor  = new Color(0xa5acb8);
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
