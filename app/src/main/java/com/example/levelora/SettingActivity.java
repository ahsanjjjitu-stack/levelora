package com.example.levelora;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;

import java.util.Locale;

public class SettingActivity extends AppCompatActivity {

    private PrefsManager prefs;
    private SwitchCompat switchSound;
    private SwitchCompat switchVibration;
    private RadioGroup unitGroup;
    private TextView tvCalInfo;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_setting);

        prefs = new PrefsManager(this);

        ImageButton btnBack = findViewById(R.id.btnBack);
        switchSound = findViewById(R.id.switchSound);
        switchVibration = findViewById(R.id.switchVibration);
        unitGroup = findViewById(R.id.unitGroup);
        View rowCalibrate = findViewById(R.id.rowCalibrate);
        View rowReset = findViewById(R.id.rowReset);
        tvCalInfo = findViewById(R.id.tvCalInfo);

        loadSavedState();
        setupListeners(btnBack, rowCalibrate, rowReset);
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateCalibrationInfo();
    }

    private void loadSavedState() {
        switchSound.setChecked(prefs.isSoundEnabled());
        switchVibration.setChecked(prefs.isVibrationEnabled());

        String unit = prefs.getUnit();
        if (PrefsManager.UNIT_PCT.equals(unit)) {
            unitGroup.check(R.id.btnPct);
        } else if (PrefsManager.UNIT_MM_M.equals(unit)) {
            unitGroup.check(R.id.btnMm);
        } else {
            unitGroup.check(R.id.btnDeg);
        }

        updateCalibrationInfo();
    }

    private void setupListeners(ImageButton btnBack, View rowCalibrate, View rowReset) {
        btnBack.setOnClickListener(v -> finish());

        switchSound.setOnCheckedChangeListener((buttonView, isChecked) ->
                prefs.setSoundEnabled(isChecked));

        switchVibration.setOnCheckedChangeListener((buttonView, isChecked) ->
                prefs.setVibrationEnabled(isChecked));

        unitGroup.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.btnPct) {
                prefs.setUnit(PrefsManager.UNIT_PCT);
            } else if (checkedId == R.id.btnMm) {
                prefs.setUnit(PrefsManager.UNIT_MM_M);
            } else {
                prefs.setUnit(PrefsManager.UNIT_DEG);
            }
            updateCalibrationInfo();
        });

        rowCalibrate.setOnClickListener(v -> {
            Intent intent = new Intent(SettingActivity.this, CalibrationActivity.class);
            startActivity(intent);
        });

        rowReset.setOnClickListener(v -> {
            prefs.resetCalibration();
            updateCalibrationInfo();
            Toast.makeText(this, "Calibration reset to factory zero", Toast.LENGTH_SHORT).show();
        });
    }

    private void updateCalibrationInfo() {
        if (tvCalInfo == null) return;
        if (!prefs.isCalibrated()) {
            tvCalInfo.setText("Not calibrated");
            return;
        }
        String unit = prefs.getUnit();
        String xText = formatOffset(prefs.getCalX(), unit);
        String yText = formatOffset(prefs.getCalY(), unit);
        tvCalInfo.setText("Calibrated (" + xText + ", " + yText + ")");
    }

    private static String formatOffset(float degrees, String unit) {
        float converted;
        String suffix;
        if (PrefsManager.UNIT_PCT.equals(unit)) {
            converted = (float) (Math.tan(Math.toRadians(degrees)) * 100.0);
            suffix = "%";
        } else if (PrefsManager.UNIT_MM_M.equals(unit)) {
            converted = (float) (Math.tan(Math.toRadians(degrees)) * 1000.0);
            suffix = " mm/m";
        } else {
            converted = degrees;
            suffix = "°";
        }

        float rounded = Math.round(converted * 10f) / 10f;
        if (rounded == 0f) {
            return "0.0" + suffix;
        }
        return String.format(Locale.US, "%+.1f", rounded) + suffix;
    }
}