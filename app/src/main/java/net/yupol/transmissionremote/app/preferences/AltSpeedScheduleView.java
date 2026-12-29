package net.yupol.transmissionremote.app.preferences;

import android.app.TimePickerDialog;
import android.content.Context;
import android.os.Bundle;
import android.os.Parcelable;
import android.text.format.DateFormat;
import android.util.AttributeSet;
import android.util.SparseArray;
import android.view.LayoutInflater;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ToggleButton;

import androidx.annotation.Nullable;

import net.yupol.transmissionremote.app.R;

import java.text.DateFormatSymbols;
import java.util.Calendar;
import java.util.Locale;

/**
 * Editor of the schedule which turns the alternative speed limits on and off.
 */
public class AltSpeedScheduleView extends LinearLayout {

    private static final String KEY_SUPER_STATE = "key_super_state";
    private static final String KEY_ENABLED = "key_enabled";
    private static final String KEY_BEGIN = "key_begin";
    private static final String KEY_END = "key_end";
    private static final String KEY_DAYS = "key_days";

    private static final int MINUTES_IN_HOUR = 60;

    private interface OnMinutesPickedListener {
        void onMinutesPicked(int minutes);
    }

    private final CheckBox enabledCheckbox;
    private final TextView fromLabel;
    private final TextView beginText;
    private final TextView toLabel;
    private final TextView endText;
    private final TextView hintText;
    private final ToggleButton[] dayButtons = new ToggleButton[AltSpeedDays.DAYS_IN_WEEK];
    private final int[] calendarDays = new int[AltSpeedDays.DAYS_IN_WEEK];

    @Nullable private TimePickerDialog timePicker;

    private boolean scheduleEnabled;
    private int beginMinutes;
    private int endMinutes;
    private int days;

    public AltSpeedScheduleView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
        LayoutInflater inflater = LayoutInflater.from(context);
        inflater.inflate(R.layout.alt_speed_schedule_view, this, true);

        enabledCheckbox = findViewById(R.id.schedule_enabled_checkbox);
        fromLabel = findViewById(R.id.schedule_from_label);
        beginText = findViewById(R.id.schedule_begin_text);
        toLabel = findViewById(R.id.schedule_to_label);
        endText = findViewById(R.id.schedule_end_text);
        hintText = findViewById(R.id.schedule_hint_text);

        enabledCheckbox.setOnCheckedChangeListener((button, isChecked) -> {
            scheduleEnabled = isChecked;
            updateUi();
        });
        beginText.setOnClickListener(v -> pickTime(beginMinutes, minutes -> beginMinutes = minutes));
        endText.setOnClickListener(v -> pickTime(endMinutes, minutes -> endMinutes = minutes));

        LinearLayout daysLayout = findViewById(R.id.schedule_days_layout);
        int firstDayOfWeek = Calendar.getInstance().getFirstDayOfWeek();
        DateFormatSymbols symbols = DateFormatSymbols.getInstance(Locale.getDefault());
        for (int i = 0; i < dayButtons.length; i++) {
            int calendarDay = AltSpeedDays.calendarDayAt(i, firstDayOfWeek);
            String shortName = symbols.getShortWeekdays()[calendarDay];
            ToggleButton button = (ToggleButton) inflater.inflate(R.layout.alt_speed_schedule_day, daysLayout, false);
            button.setTextOn(shortName);
            button.setTextOff(shortName);
            button.setContentDescription(symbols.getWeekdays()[calendarDay]);
            button.setOnCheckedChangeListener((v, isChecked) -> {
                days = AltSpeedDays.with(days, calendarDay, isChecked);
                updateUi();
            });
            daysLayout.addView(button);
            calendarDays[i] = calendarDay;
            dayButtons[i] = button;
        }

        updateUi();
    }

    public void setSchedule(boolean enabled, int beginMinutes, int endMinutes, int days) {
        this.scheduleEnabled = enabled;
        this.beginMinutes = beginMinutes;
        this.endMinutes = endMinutes;
        this.days = days;
        updateUi();
    }

    public boolean isScheduleEnabled() {
        return scheduleEnabled;
    }

    public int getBeginMinutes() {
        return beginMinutes;
    }

    public int getEndMinutes() {
        return endMinutes;
    }

    public int getDays() {
        return days;
    }

    private void updateUi() {
        // Listeners only store the values which are already set here, so the nested calls are harmless
        enabledCheckbox.setChecked(scheduleEnabled);
        beginText.setText(formatTime(beginMinutes));
        endText.setText(formatTime(endMinutes));
        for (int i = 0; i < dayButtons.length; i++) {
            dayButtons[i].setChecked(AltSpeedDays.contains(days, calendarDays[i]));
            dayButtons[i].setEnabled(scheduleEnabled);
        }
        fromLabel.setEnabled(scheduleEnabled);
        beginText.setEnabled(scheduleEnabled);
        toLabel.setEnabled(scheduleEnabled);
        endText.setEnabled(scheduleEnabled);
        hintText.setVisibility(scheduleEnabled ? VISIBLE : GONE);
        hintText.setText(getHint());
    }

    private int getHint() {
        if (days == 0) return R.string.alt_speed_schedule_no_days;
        if (beginMinutes == endMinutes) return R.string.alt_speed_schedule_all_day;
        // Midnight is the end of the same day
        if (endMinutes < beginMinutes && endMinutes != 0) return R.string.alt_speed_schedule_next_day;
        return R.string.alt_speed_schedule_same_day;
    }

    private void pickTime(int currentMinutes, OnMinutesPickedListener listener) {
        dismissTimePicker();
        timePicker = new TimePickerDialog(getContext(), (view, hour, minute) -> {
            listener.onMinutesPicked(hour * MINUTES_IN_HOUR + minute);
            updateUi();
        }, currentMinutes / MINUTES_IN_HOUR, currentMinutes % MINUTES_IN_HOUR, DateFormat.is24HourFormat(getContext()));
        timePicker.show();
    }

    private void dismissTimePicker() {
        if (timePicker != null) {
            timePicker.dismiss();
            timePicker = null;
        }
    }

    private String formatTime(int minutes) {
        Calendar calendar = Calendar.getInstance();
        // Fixed date, so that a daylight saving change today can't shift the time
        calendar.set(2000, Calendar.JANUARY, 1, minutes / MINUTES_IN_HOUR, minutes % MINUTES_IN_HOUR, 0);
        return DateFormat.getTimeFormat(getContext()).format(calendar.getTime());
    }

    @Override
    protected void onDetachedFromWindow() {
        dismissTimePicker();
        super.onDetachedFromWindow();
    }

    @Override
    protected Parcelable onSaveInstanceState() {
        Bundle state = new Bundle();
        state.putParcelable(KEY_SUPER_STATE, super.onSaveInstanceState());
        state.putBoolean(KEY_ENABLED, scheduleEnabled);
        state.putInt(KEY_BEGIN, beginMinutes);
        state.putInt(KEY_END, endMinutes);
        state.putInt(KEY_DAYS, days);
        return state;
    }

    @Override
    protected void onRestoreInstanceState(Parcelable parcelable) {
        Bundle state = (Bundle) parcelable;
        super.onRestoreInstanceState(state.getParcelable(KEY_SUPER_STATE));
        setSchedule(state.getBoolean(KEY_ENABLED), state.getInt(KEY_BEGIN), state.getInt(KEY_END), state.getInt(KEY_DAYS));
    }

    // The view keeps the state itself. Day buttons share the same id, so they must not save their own.
    @Override
    protected void dispatchSaveInstanceState(SparseArray<Parcelable> container) {
        dispatchFreezeSelfOnly(container);
    }

    @Override
    protected void dispatchRestoreInstanceState(SparseArray<Parcelable> container) {
        dispatchThawSelfOnly(container);
    }
}
