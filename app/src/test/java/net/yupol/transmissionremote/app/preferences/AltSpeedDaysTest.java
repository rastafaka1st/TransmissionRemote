package net.yupol.transmissionremote.app.preferences;

import static com.google.common.truth.Truth.assertThat;

import org.junit.Test;

import java.util.Calendar;

public class AltSpeedDaysTest {

    @Test
    public void testMaskMatchesTransmissionDays() {
        assertThat(AltSpeedDays.with(0, Calendar.SUNDAY, true)).isEqualTo(1);
        assertThat(AltSpeedDays.with(0, Calendar.MONDAY, true)).isEqualTo(2);
        assertThat(AltSpeedDays.with(0, Calendar.SATURDAY, true)).isEqualTo(64);
    }

    @Test
    public void testRemoveDay() {
        int days = AltSpeedDays.with(127, Calendar.WEDNESDAY, false);
        assertThat(days).isEqualTo(127 - 8);
        assertThat(AltSpeedDays.contains(days, Calendar.WEDNESDAY)).isFalse();
        assertThat(AltSpeedDays.contains(days, Calendar.THURSDAY)).isTrue();
    }

    @Test
    public void testWeekStartsFromMonday() {
        assertThat(AltSpeedDays.calendarDayAt(0, Calendar.MONDAY)).isEqualTo(Calendar.MONDAY);
        assertThat(AltSpeedDays.calendarDayAt(5, Calendar.MONDAY)).isEqualTo(Calendar.SATURDAY);
        assertThat(AltSpeedDays.calendarDayAt(6, Calendar.MONDAY)).isEqualTo(Calendar.SUNDAY);
    }
}
