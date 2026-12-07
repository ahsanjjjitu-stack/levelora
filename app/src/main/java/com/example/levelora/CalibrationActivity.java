package com.example.levelora;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;

public class CalibrationActivity extends AppCompatActivity implements SensorEventListener {

    private SensorManager sensorManager;
    private Sensor sensor;
    private PrefsManager prefs;

    private TextView tvCalLive;
    private TextView btnCalibrate;

    private final float[] gravity = new float[3];
    private boolean hasData;
    private float rawX;
    private float rawY;
    private String unit = PrefsManager.UNIT_DEG;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_calibration);

        prefs = new PrefsManager(this);
        unit = prefs.getUnit();

        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        sensor = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY);
        if (sensor == null) {
            sensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }

        tvCalLive = findViewById(R.id.tvCalLive);
        btnCalibrate = findViewById(R.id.btnCalibrate);
        ImageButton btnBack = findViewById(R.id.btnBack);
        TextView btnCancel = findViewById(R.id.btnCancel);

        btnBack.setOnClickListener(v -> finish());
        btnCancel.setOnClickListener(v -> finish());

        btnCalibrate.setOnClickListener(v -> {
            if (!hasData) {
                Toast.makeText(this, "Waiting for sensor reading...", Toast.LENGTH_SHORT).show();
                return;
            }
            prefs.saveCalibration(rawX, rawY);
            Toast.makeText(this, "Surface calibrated", Toast.LENGTH_SHORT).show();
            finish();
        });

        if (sensor == null) {
            btnCalibrate.setEnabled(false);
            tvCalLive.setText("--");
            Toast.makeText(this, "No motion sensor on this device", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        unit = prefs.getUnit();
        hasData = false;
        if (sensor != null) {
            sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        sensorManager.unregisterListener(this);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        float alpha = hasData ? 0.15f : 1f;
        for (int i = 0; i < 3; i++) {
            gravity[i] += alpha * (event.values[i] - gravity[i]);
        }
        hasData = true;

        float gx = gravity[0];
        float gy = gravity[1];
        float gz = gravity[2];

        rawX = (float) Math.toDegrees(Math.atan2(gx, Math.hypot(gy, gz)));
        rawY = (float) Math.toDegrees(Math.atan2(gy, Math.hypot(gx, gz)));

        float totalDeg = (float) Math.hypot(rawX, rawY);
        tvCalLive.setText(formatValue(totalDeg));
    }

    @Override
    public void onAccuracyChanged(Sensor s, int accuracy) { }

    private String formatValue(float degrees) {
        float converted;
        if (PrefsManager.UNIT_PCT.equals(unit)) {
            converted = (float) (Math.tan(Math.toRadians(degrees)) * 100.0);
        } else if (PrefsManager.UNIT_MM_M.equals(unit)) {
            converted = (float) (Math.tan(Math.toRadians(degrees)) * 1000.0);
        } else {
            converted = degrees;
        }

        float rounded = Math.round(converted * 10f) / 10f;
        if (rounded == 0f) {
            rounded = 0f;
        }

        String num = (rounded == 0f) ? "0.0" : String.format(Locale.US, "%.1f", rounded);

        if (PrefsManager.UNIT_PCT.equals(unit)) {
            return num + "%";
        } else if (PrefsManager.UNIT_MM_M.equals(unit)) {
            return num + " mm/m";
        }
        return num + "°";
    }
}