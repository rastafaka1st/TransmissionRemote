package net.yupol.transmissionremote.app.preferences;

import java.util.Calendar;

/**
 * Days bit mask of the alternative speed schedule: Sunday is the lowest bit, Saturday is the highest.
 */
public class AltSpeedDays {

    public static final int DAYS_IN_WEEK = 7;

    private AltSpeedDays() {}

    /**
     * @param calendarDay day of week from {@link Calendar#SUNDAY} to {@link Calendar#SATURDAY}
     */
    public static boolean contains(int days, int calendarDay) {
        return (days & bit(calendarDay)) != 0;
    }

    public static int with(int days, int calendarDay, boolean selected) {
        return selected ? days | bit(calendarDay) : days & ~bit(calendarDay);
    }

    /**
     * @param position position in a week which starts from {@code firstDayOfWeek}, from 0 to 6
     * @return day of week from {@link Calendar#SUNDAY} to {@link Calendar#SATURDAY}
     */
    public static int calendarDayAt(int position, int firstDayOfWeek) {
        return (firstDayOfWeek - Calendar.SUNDAY + position) % DAYS_IN_WEEK + Calendar.SUNDAY;
    }

    private static int bit(int calendarDay) {
        return 1 << (calendarDay - Calendar.SUNDAY);
    }
}
