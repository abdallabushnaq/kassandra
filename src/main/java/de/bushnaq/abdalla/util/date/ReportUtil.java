/*
 *
 * Copyright (C) 2025-2025 Abdalla Bushnaq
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

package de.bushnaq.abdalla.util.date;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.LocalDateTime;

public class ReportUtil {
    private static final Logger logger                  = LoggerFactory.getLogger(ReportUtil.class);
    static               long   ONE_WORKING_DAY_MINUTES = 75 * 6;

    /**
     * Formats the current effort delay.
     *
     * @param start sprint start
     * @param now reporting timestamp
     * @param end planned sprint end
     * @param worked effort already spent
     * @param estimated total estimated effort
     * @param closed whether the sprint was explicitly closed
     * @param releaseDate actual release date for a closed sprint
     * @return formatted effort delay, or {@code NA} if it cannot be calculated
     */
    public static String calculateEffortDelayString(LocalDateTime start, LocalDateTime now, LocalDateTime end, Duration worked, Duration estimated,
                                                    boolean closed, LocalDateTime releaseDate) {
        if (calculateDelayFraction(start, now, end, worked, estimated, closed, releaseDate) == null) {
            return "NA";
        }
        return DateUtil.createWorkDayDurationString(calculateManDelay(start, now, end, worked, estimated, closed, releaseDate), false, true, false);
    }

    /**
     * Calculates working-time lateness after a sprint's planned end.
     *
     * @param plannedEnd  planned sprint end
     * @param releaseDate actual release date, or {@code null} if the sprint has not been released
     * @return positive delay after the planned end, zero for on-time or early completion, or {@code null} without a release date
     */
    public static Duration calculateCompletedSprintScheduleDelay(LocalDateTime plannedEnd, LocalDateTime releaseDate) {
        if (releaseDate == null) {
            return null;
        }
        int lateWorkingDays = DateUtil.calculateWorkingDaysIncluding(
                plannedEnd.toLocalDate().plusDays(1), releaseDate.toLocalDate());
        return Duration.ofMinutes((long) Math.max(0, lateWorkingDays) * ONE_WORKING_DAY_MINUTES);
    }

    /**
     * Calculates effort delay as a fraction of the total estimated effort.
     *
     * @param startDate sprint start
     * @param now reporting timestamp
     * @param endDate planned sprint end
     * @param worked effort already spent
     * @param estimated total estimated effort
     * @param closed whether the sprint was explicitly closed
     * @param releaseDate actual release date for a closed sprint
     * @return effort-delay fraction, or {@code null} if it cannot be calculated
     */
    public static Double calculateDelayFraction(LocalDateTime startDate, LocalDateTime now, LocalDateTime endDate, Duration worked, Duration estimated,
                                                boolean closed, LocalDateTime releaseDate) {
        if (startDate == null || now == null || endDate == null || worked == null || estimated == null || estimated.getSeconds() <= 0
                || (closed && releaseDate == null) || DateUtil.calculateWorkingDaysIncluding(startDate.toLocalDate(), endDate.toLocalDate()) == 0) {
            return null;
        }
        return (double) calculateManDelay(startDate, now, endDate, worked, estimated, closed, releaseDate).getSeconds() / (double) (estimated.getSeconds());
    }

    /**
     * Calculates observed effort per working day, stopping at the actual release for completed sprints.
     *
     * @param start
     * @param now
     * @param end
     * @param worked
     * @param remaining
     * @param closed whether the sprint was explicitly closed
     * @param releaseDate actual release date for a completed sprint
     * @return efficiency, or {@code null} when the observation period or worked effort is unavailable
     */
    public static Double calculateEfficiency(LocalDateTime start, LocalDateTime now, LocalDateTime end, Duration worked, Duration remaining,
                                             boolean closed, LocalDateTime releaseDate) {
        boolean completed = isCompleted(closed, remaining);
        if (completed && releaseDate == null) {
            return null;
        }
        LocalDateTime observedUntil = completed ? releaseDate : now;
        if (start == null || observedUntil == null || worked == null) {
            return null;
        }
        Duration duration = Duration.ofMinutes(DateUtil.calculateWorkingDaysIncluding(start.toLocalDate(), observedUntil.toLocalDate()) * ONE_WORKING_DAY_MINUTES);
        if (duration.isZero()) {
            return null;
        }
        return (double) worked.getSeconds() / duration.getSeconds();
    }

    public static double calculateExpectedProgress(LocalDateTime start, LocalDateTime now, LocalDateTime end) {
        //        logger.trace(String.format("start=%s now=%s end=%s", DateUtil.createDateString(start, DateUtil.sdfymdhm), DateUtil.createDateString(now, DateUtil.sdfymdhm), DateUtil.createDateString(end, DateUtil.sdfymdhm)));
        double   timeProgress   = 0;
        Duration sprintDuration = Duration.ofMinutes(DateUtil.calculateWorkingDaysIncluding(start.toLocalDate(), end.toLocalDate()) * ONE_WORKING_DAY_MINUTES);
        if (!sprintDuration.isZero()) {
            Duration timePast = Duration.ofMinutes(DateUtil.calculateWorkingDaysIncluding(start.toLocalDate(), now.toLocalDate()) * ONE_WORKING_DAY_MINUTES);

            if (now.isAfter(end)) {
                timeProgress = 1.0d;
            } else {
                timeProgress = (double) (timePast.getSeconds()) / (double) sprintDuration.getSeconds();
            }
        }
        return timeProgress;
    }

    /**
     * Calculates the expected progress at the reporting time.
     *
     * @param start
     * @param now
     * @param end
     * @param worked
     * @param originalEstimation
     * @param estimation
     * @param remaining
     * @return
     */
    public static double calculateExpectedProgress(LocalDateTime start, LocalDateTime now, LocalDateTime end, Duration worked, Duration originalEstimation,
                                                   Duration estimation, Duration remaining) {
        double   timeProgress   = 0;
        Duration sprintDuration = Duration.ofMinutes(DateUtil.calculateWorkingDaysIncluding(start.toLocalDate(), end.toLocalDate()) * ONE_WORKING_DAY_MINUTES);
        if (!sprintDuration.isZero() && remaining != null && !worked.isZero()) {
            Duration timePast = Duration.ofMinutes(DateUtil.calculateWorkingDaysIncluding(start.toLocalDate(), now.toLocalDate()) * ONE_WORKING_DAY_MINUTES);

            if (now.isAfter(end)) {
                timeProgress = 1.0d;
            } else {
                timeProgress = (double) (timePast.getSeconds()) / (double) sprintDuration.getSeconds();
            }
        }
        return timeProgress;
    }

    /**
     * Calculates the forecast delay as a fraction of the scheduled working days.
     *
     * @param start     sprint start
     * @param now       observation time
     * @param end       planned sprint end
     * @param worked    effort already spent
     * @param estimated total estimated effort
     * @return delay fraction, or {@code null} if a forecast cannot be calculated
     */
    public static Double calculateExtrapolatedScheduleDelayFraction(LocalDateTime start, LocalDateTime now, LocalDateTime end, Duration worked,
                                                                    Duration estimated) {
        if (Duration.between(start, end).isZero() || estimated == null) {
            return null;
        }
        return calculateReleaseScheduleDelayFraction(start, end, calculateReleaseDate(start, now, worked, estimated));
    }

    /**
     * Calculates the delay of an actual or forecast release as a fraction of the scheduled working days.
     *
     * @param start       sprint start
     * @param end         planned sprint end
     * @param releaseDate actual or forecast release date
     * @return delay fraction, or {@code null} if the release date or scheduled working days are unavailable
     */
    public static Double calculateReleaseScheduleDelayFraction(LocalDateTime start, LocalDateTime end, LocalDateTime releaseDate) {
        Integer delayDays = calculateScheduleDelayDays(start, end, releaseDate);
        if (delayDays == null) {
            return null;
        }
        int scheduledWorkingDays = DateUtil.calculateWorkingDaysIncluding(start.toLocalDate(), end.toLocalDate());
        return (double) delayDays / scheduledWorkingDays;
    }

    /**
     * Calculates the forecast delay only while a sprint is unfinished.
     *
     * @param start sprint start
     * @param end planned sprint end
     * @param releaseDate forecast release date
     * @param remaining remaining effort
     * @param closed whether the sprint was explicitly closed
     * @return forecast delay fraction, or {@code null} if unavailable or completed
     */
    public static Double calculateExtrapolatedScheduleDelayFraction(LocalDateTime start, LocalDateTime end, LocalDateTime releaseDate,
                                                                    Duration remaining, boolean closed) {
        return isCompleted(closed, remaining) ? null : calculateReleaseScheduleDelayFraction(start, end, releaseDate);
    }

    /**
     * Formats the forecast delay in working time.
     *
     * @param start     sprint start
     * @param now       observation time
     * @param end       planned sprint end
     * @param worked    effort already spent
     * @param estimated total estimated effort
     * @return formatted delay, or {@code null} if a forecast cannot be calculated
     */
    public static String calculateExtrapolatedScheduleDelayString(LocalDateTime start, LocalDateTime now, LocalDateTime end, Duration worked, Duration estimated) {
        if (Duration.between(start, end).isZero() || estimated == null) {
            return null;
        }
        return calculateReleaseScheduleDelayString(start, end, calculateReleaseDate(start, now, worked, estimated));
    }

    /**
     * Formats the delay of an actual or forecast release in working time.
     *
     * @param start       sprint start
     * @param end         planned sprint end
     * @param releaseDate actual or forecast release date
     * @return formatted delay, or {@code null} if the release date or scheduled working days are unavailable
     */
    public static String calculateReleaseScheduleDelayString(LocalDateTime start, LocalDateTime end, LocalDateTime releaseDate) {
        Integer delayDays = calculateScheduleDelayDays(start, end, releaseDate);
        if (delayDays == null) {
            return null;
        }
        return DateUtil.createWorkDayDurationString(Duration.ofMinutes(delayDays * ONE_WORKING_DAY_MINUTES), false, true, false);
    }

    /**
     * Formats the forecast delay only while a sprint is unfinished.
     *
     * @param start sprint start
     * @param end planned sprint end
     * @param releaseDate forecast release date
     * @param remaining remaining effort
     * @param closed whether the sprint was explicitly closed
     * @return formatted forecast delay, or {@code null} if unavailable or completed
     */
    public static String calculateExtrapolatedScheduleDelayString(LocalDateTime start, LocalDateTime end, LocalDateTime releaseDate,
                                                                   Duration remaining, boolean closed) {
        return isCompleted(closed, remaining) ? null : calculateReleaseScheduleDelayString(start, end, releaseDate);
    }

    private static boolean isCompleted(boolean closed, Duration remaining) {
        return closed || (remaining != null && remaining.isZero());
    }

    public static Duration calculateExtrapolatedTimeSpent(LocalDateTime start, LocalDateTime now, LocalDateTime end, Duration spent, Duration planned) {

        Duration duration               = Duration.between(start, end);
        Duration past                   = Duration.between(start, now);
        Duration extrapolcatedTimeSpent = Duration.ofSeconds(duration.getSeconds() * spent.getSeconds() / past.getSeconds());
        //        long extrapolcatedTimeSpent = (end - start) * spent / (now - start);
        //        String debug1 = DateUtil.createDurationString(extrapolcatedTimeSpent, false, true, true);
        return extrapolcatedTimeSpent;
    }

    /**
     * Calculates expected effort minus completed effort, using the release date when closed.
     *
     * @param start
     * @param now
     * @param end
     * @param worked
     * @param total total estimated effort
     * @param closed whether the sprint was explicitly closed
     * @param releaseDate actual release date for a closed sprint
     * @return effort delay, or {@code null} when the required data is unavailable
     */
    public static Duration calculateManDelay(LocalDateTime start, LocalDateTime now, LocalDateTime end, Duration worked, Duration total,
                                             boolean closed, LocalDateTime releaseDate) {
        if (start == null || now == null || end == null || worked == null || total == null || (closed && releaseDate == null)) {
            return null;
        }
        if (closed) {
            now = releaseDate;
        }
        long totalSprintWorkingDays = DateUtil.calculateWorkingDaysIncluding(start.toLocalDate(), end.toLocalDate());
        if (totalSprintWorkingDays != 0) {
            double timeProgress;
            if (now.isAfter(end) || total.minus(worked).isNegative() || total.minus(worked).isZero()) {
                timeProgress = 1.0d;
            } else {
                long workingDaysPast = DateUtil.calculateWorkingDaysIncluding(start.toLocalDate(), now.toLocalDate());
                timeProgress = ((double) (workingDaysPast)) / ((double) totalSprintWorkingDays);
            }
            Duration expectedWork = Duration.ofSeconds((long) (timeProgress * (total.getSeconds())));
            Duration manDaysDelay = expectedWork.minus(worked);
            return manDaysDelay;
        }
        return null;
    }

    /**
     * Hardened
     *
     * @param start
     * @param end
     * @param estimated
     * @return
     */
    public static Double calculateOptimalEfficiency(LocalDateTime start, LocalDateTime end, Duration estimated) {
        Duration duration = Duration.ofMinutes(DateUtil.calculateWorkingDaysIncluding(start.toLocalDate(), end.toLocalDate()) * ONE_WORKING_DAY_MINUTES);
        if (!duration.isZero() && estimated != null /*&& worked.longValue() != 0*/) {
            double efficiency = ((double) estimated.getSeconds()) / duration.getSeconds();
            return efficiency;
        }
        return 0d;
    }

    /**
     * Hardened
     *
     * @param worked
     * @param estimated
     * @return
     */
    public static double calculateProgress(Duration worked, Duration estimated) {
        if ((estimated == null) || (worked == null)) {
            return -1f;
        }
        //        if (worked.longValue() > (worked.longValue() + remaining.longValue())) {
        //            return 1.d;
        //        }
        return (double) worked.getSeconds() / (double) (estimated.getSeconds());
    }

    /**
     * Hardened
     *
     * @param start
     * @param now
     * @param worked
     * @param estimated
     * @return
     */
    public static LocalDateTime calculateReleaseDate(LocalDateTime start, LocalDateTime now, Duration worked, Duration estimated) {
        //        logger.trace(String.format("start=%s now=%s end=%s worked=%s remaining=%s", Util.createDateString(start, sdtf), Util.createDateString(now, sdtf), Util.createDateString(end, sdtf), Util.createDurationString(worked, false, true, true), Util.createDurationString(remaining, false, true, true)));
        if ((worked == null) || worked.isZero()) {
            return null;
        }
        LocalDateTime releaseDate = LocalDateTime.parse("1900-01-01T08:00:00");
        if (worked != null && estimated != null && !worked.isZero()) {
            long workingDaysSpent = DateUtil.calculateWorkingDaysIncluding(start.toLocalDate(), now.toLocalDate());
            //You spent workingDaysSpent to get worked done. Now how many days will you need to get remaining done?
            long expectedTotalWorkingDaysToSpend = (long) Math.ceil((((double) estimated.getSeconds()) * (workingDaysSpent)) / (worked.getSeconds()));
            //            logger.trace(String.format("total expected working days=%d", expectedTotalWorkingDaysToSpend));
            releaseDate = DateUtil.addNoneWorkingDays(start, expectedTotalWorkingDaysToSpend);
        } else {
        }
        return releaseDate;

    }

    private static Integer calculateScheduleDelayDays(LocalDateTime start, LocalDateTime end, LocalDateTime releaseDate) {
        if (releaseDate == null || DateUtil.calculateWorkingDaysIncluding(start.toLocalDate(), end.toLocalDate()) == 0) {
            return null;
        }
        return DateUtil.calculateWorkingDaysIncluding(end.toLocalDate().plusDays(1), releaseDate.toLocalDate());
    }

    public static Duration calculateTestCaseDelay(LocalDateTime start, LocalDateTime now, LocalDateTime end, Duration worked, Duration remaining) {
        long totalSprintWorkingDays = DateUtil.calculateWorkingDaysIncluding(start.toLocalDate(), end.toLocalDate());
        //        long duration = end - start;
        if (totalSprintWorkingDays != 0 && remaining != null) {
            double timeProgress;
            //            if(now < start)
            //                return  0;
            if (now.isAfter(end)) {
                timeProgress = 1.0d;
                //                long expectedWork = (long) timeProgress * (worked.longValue() + remaining.longValue());
                //                long manDaysDelay = expectedWork - worked.longValue();//in man days
                //                String delay = Util.createDurationString(manDaysDelay, false, true, false);
                //                return delay;
            } else {
                long workingDaysPast = DateUtil.calculateWorkingDaysIncluding(start.toLocalDate(), now.toLocalDate());
                timeProgress = ((double) (workingDaysPast)) / ((double) totalSprintWorkingDays);
            }
            Duration expectedWork = Duration.ofSeconds((long) (timeProgress * (worked.getSeconds() + remaining.getSeconds())));
            Duration manDaysDelay = expectedWork.minus(worked);
            return manDaysDelay;
        }
        return Duration.ZERO;
    }

    /**
     * Calculates the current schedule delay in working time.
     *
     * @param start sprint start
     * @param now reporting timestamp
     * @param end planned sprint end
     * @param worked effort already spent
     * @param originalEstimation original estimated effort
     * @param estimation current total estimated effort
     * @param remaining remaining effort
     * @param closed whether the sprint was explicitly closed
     * @param releaseDate actual release date for a completed sprint
     * @return current delay, or {@code null} if it cannot be calculated
     */
    public static Duration calculateWorkDaysMillisecondsDelay(LocalDateTime start, LocalDateTime now, LocalDateTime end, Duration worked,
                                                              Duration originalEstimation, Duration estimation, Duration remaining,
                                                              boolean closed, LocalDateTime releaseDate) {
        if (start == null || now == null || end == null) {
            return null;
        }
        if (isCompleted(closed, remaining)) {
            return calculateCompletedSprintScheduleDelay(end, releaseDate);
        }
        int sprintDays = DateUtil.calculateWorkingDaysIncluding(start.toLocalDate(), end.toLocalDate());
        if (sprintDays == 0) {
            return null;
        }
        if (now.isAfter(end)) {
            return calculateCompletedSprintScheduleDelay(end, now);
        }

        Duration sprintDuration = Duration.ofMinutes(sprintDays * ONE_WORKING_DAY_MINUTES);
        //        logger.info(DateUtil.createWorkDayDurationString(sprintDuration, false, true, false));
        if (!sprintDuration.isZero() && remaining != null && worked != null && worked.getSeconds() > 0) {
            int      daysSpent = DateUtil.calculateWorkingDaysIncluding(start.toLocalDate(), now.toLocalDate());
            if (daysSpent == 0) {
                return null;
            }
            Duration timePast  = Duration.ofMinutes(daysSpent * ONE_WORKING_DAY_MINUTES);
            double   workforce = ((double) worked.getSeconds()) / timePast.getSeconds();//how much work per working days duration

            double timeProgress = (double) timePast.getSeconds() / sprintDuration.getSeconds();
            Duration expectedWork = Duration.ofSeconds((long) (timeProgress * (worked.getSeconds() + remaining.getSeconds())));
            if (expectedWork.compareTo(remaining.plus(worked)) > 0) {
                logger.error("Exception!!!!!");
            }

            //            logger.trace(String.format("past working days=%d Efficency=%.1fPD timeProgress=%02.0f%% expectedwork=%s work=%s", timePast / ONE_WORKING_DAY_MILLIS, workforce, timeProgress * 100, Util.createDurationString(expectedWork, false, true, true), Util.createDurationString(worked, false, true, true)));
            Duration workDayMillisecondsDelay = Duration.ofSeconds((long) ((expectedWork.minus(worked).getSeconds() / workforce)));
            return workDayMillisecondsDelay;
        }
        return null;
    }

    /**
     * Calculates the status fraction for the current schedule delay.
     *
     * @param start sprint start
     * @param now reporting timestamp
     * @param end planned sprint end
     * @param worked effort already spent
     * @param originalEstimation original estimated effort
     * @param estimation current total estimated effort
     * @param remaining remaining effort
     * @param closed whether the sprint was explicitly closed
     * @param releaseDate actual release date for a completed sprint
     * @return delay fraction, or {@code null} if unavailable
     */
    public static Double calculateCurrentScheduleDelayFraction(LocalDateTime start, LocalDateTime now, LocalDateTime end, Duration worked,
                                                               Duration originalEstimation, Duration estimation, Duration remaining,
                                                               boolean closed, LocalDateTime releaseDate) {
        Duration delay = calculateWorkDaysMillisecondsDelay(start, now, end, worked, originalEstimation, estimation, remaining, closed, releaseDate);
        if (delay == null) {
            return null;
        }
        if (!isCompleted(closed, remaining) && !now.isAfter(end)) {
            return calculateDelayFraction(start, now, end, worked, estimation, closed, releaseDate);
        }
        long plannedDays = DateUtil.calculateWorkingDaysIncluding(start.toLocalDate(), end.toLocalDate());
        return plannedDays == 0 ? null : (double) delay.getSeconds() / (plannedDays * ONE_WORKING_DAY_MINUTES * 60);
    }

    public static String createPersonDayEfficiencyString(Double efficiency) {
        if (efficiency == null) {
            return "NA";
        } else {
            return String.format("%d%% Person", Math.round(efficiency.doubleValue() * 100));
        }

    }

    //    public static String createTestCaseEfficiencyString(Double efficiency) {
    //        if (efficiency == null) {
    //            return "";
    //        } else {
    //            return String.format("%d Test Cases", Math.round(efficiency.doubleValue() * Util.ONE_WORKING_DAY_MILLIS));
    //        }
    //
    //    }

}
