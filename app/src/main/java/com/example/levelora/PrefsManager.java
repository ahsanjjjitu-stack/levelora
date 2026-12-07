package com.example.levelora;

import android.content.Context;
import android.content.SharedPreferences;

public class PrefsManager {

    private static final String PREF_NAME = "levelora";

    private static final String KEY_SOUND = "sound";
    private static final String KEY_VIBRATION = "vibration";
    private static final String KEY_UNIT = "unit";
    private static final String KEY_CALIBRATED = "calibrated";
    private static final String KEY_CAL_X = "cal_x";
    private static final String KEY_CAL_Y = "cal_y";

    public static final String UNIT_DEG = "DEG";
    public static final String UNIT_PCT = "PCT";
    public static final String UNIT_MM_M = "MM_M";

    private final SharedPreferences prefs;

    public PrefsManager(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    // ---------------- Sound ----------------

    public boolean isSoundEnabled() {
        return prefs.getBoolean(KEY_SOUND, true);
    }

    public void setSoundEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_SOUND, enabled).apply();
    }

    // ---------------- Vibration ----------------

    public boolean isVibrationEnabled() {
        return prefs.getBoolean(KEY_VIBRATION, true);
    }

    public void setVibrationEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_VIBRATION, enabled).apply();
    }

    // ---------------- Measurement Unit ----------------

    public String getUnit() {
        String unit = prefs.getString(KEY_UNIT, UNIT_DEG);
        if (UNIT_PCT.equals(unit) || UNIT_MM_M.equals(unit)) {
            return unit;
        }
        return UNIT_DEG;
    }

    public void setUnit(String unit) {
        if (!UNIT_DEG.equals(unit) && !UNIT_PCT.equals(unit) && !UNIT_MM_M.equals(unit)) {
            unit = UNIT_DEG;
        }
        prefs.edit().putString(KEY_UNIT, unit).apply();
    }

    // ---------------- Calibration ----------------

    public boolean isCalibrated() {
        return prefs.getBoolean(KEY_CALIBRATED, false);
    }

    public float getCalX() {
        return prefs.getFloat(KEY_CAL_X, 0f);
    }

    public float getCalY() {
        return prefs.getFloat(KEY_CAL_Y, 0f);
    }

    public void saveCalibration(float offsetX, float offsetY) {
        prefs.edit()
                .putBoolean(KEY_CALIBRATED, true)
                .putFloat(KEY_CAL_X, offsetX)
                .putFloat(KEY_CAL_Y, offsetY)
                .apply();
    }

    public void resetCalibration() {
        prefs.edit()
                .putBoolean(KEY_CALIBRATED, false)
                .putFloat(KEY_CAL_X, 0f)
                .putFloat(KEY_CAL_Y, 0f)
                .apply();
    }
}