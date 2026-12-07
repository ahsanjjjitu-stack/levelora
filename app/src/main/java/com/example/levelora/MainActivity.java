package com.example.levelora;

import android.animation.Animator;
import android.animation.AnimatorInflater;
import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.TransitionDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Choreographer;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.AnimationUtils;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;

public class MainActivity extends AppCompatActivity
        implements SensorEventListener, Choreographer.FrameCallback {

    // X ও Y দুটোই স্ক্রিনে 0.0 দেখালে Perfectly level
    private static final float LEVEL_ENTER = 0.05f;
    private static final float LEVEL_EXIT = 0.15f;   // কাঁপাকাঁপি আটকানোর জন্য
    private static final float NEAR_LIMIT = 2f;
    private static final float MAX_TILT = 15f;

    private static final int STATE_OFF = 0, STATE_NEAR = 1, STATE_LEVEL = 2;

    private TextView tvAngle, tvStatus, tvX, tvY, tvMode, tvSound, tvToast;
    private View statusPill, statusDot, dotH, dotV, vialH, vialV, dial, btnHold, btnZero, btnSound;
    private ImageView imgGlow, imgTarget, imgPulse, imgBubble, icSound;

    private SensorManager sensorManager;
    private Sensor sensor;
    private Vibrator vibrator;
    private AudioTrack chime;
    private PrefsManager prefs;
    private Animator pulse;
    private ValueAnimator colorAnim;

    private final float[] gravity = new float[3];
    private boolean hasData, hold, soundOn, vibrationOn;
    private String unit = PrefsManager.UNIT_DEG;
    private float rawX, rawY;       // sensor থেকে পাওয়া কোণ
    private float zeroX, zeroY;     // Set zero (অস্থায়ী সেশন রেফারেন্স)
    private boolean zeroSet;
    private float calX, calY;       // PrefsManager থেকে আসা স্থায়ী ক্যালিব্রেশন অফসেট
    private boolean calibrated;
    private float shownX, shownY;   // স্ক্রিনে যা দেখাচ্ছে (ডিগ্রিতে)
    private float posX, posY, velX, velY; // bubble spring
    private long lastFrame;
    private int state = STATE_OFF;
    private int currentColor, currentSoft;

    private final Runnable hideToast = () -> {
        tvToast.startAnimation(AnimationUtils.loadAnimation(this, R.anim.toast_out));
        tvToast.setVisibility(View.GONE);
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        bindViews();

        prefs = new PrefsManager(this);

        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        sensor = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY);
        if (sensor == null) sensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        chime = createChime();
        pulse = AnimatorInflater.loadAnimator(this, R.animator.pulse);
        pulse.setTarget(imgPulse);

        currentColor = getColor(R.color.state_off);
        currentSoft = getColor(R.color.state_off_soft);

        syncFromPrefs();

        btnHold.setOnClickListener(v -> {
            if (!hasData) return;
            setHold(!hold);
            showToast(hold ? "Reading held" : "Live reading");
        });

        btnZero.setOnClickListener(v -> {
            if (!hasData) return;
            zeroSet = !zeroSet;
            zeroX = zeroSet ? rawX : 0f;
            zeroY = zeroSet ? rawY : 0f;
            btnZero.setSelected(zeroSet);
            setHold(false);
            updateModeLabel();
            showToast(zeroSet ? "Zero set to this surface" : "Zero cleared");
        });

        btnSound.setOnClickListener(v -> {
            soundOn = !soundOn;
            prefs.setSoundEnabled(soundOn);
            updateSoundButton();
            if (soundOn) playChime();
        });

        findViewById(R.id.btnSettings).setOnClickListener(v -> {
            Intent intent = new Intent(MainActivity.this, SettingActivity.class);
            startActivity(intent);
        });

        if (sensor == null) showToast("No motion sensor on this device");
    }

    private void bindViews() {
        tvAngle = findViewById(R.id.tvAngle);
        tvStatus = findViewById(R.id.tvStatus);
        tvX = findViewById(R.id.tvX);
        tvY = findViewById(R.id.tvY);
        tvMode = findViewById(R.id.tvMode);
        tvSound = findViewById(R.id.tvSound);
        tvToast = findViewById(R.id.tvToast);
        statusPill = findViewById(R.id.statusPill);
        statusDot = findViewById(R.id.statusDot);
        dotH = findViewById(R.id.dotH);
        dotV = findViewById(R.id.dotV);
        vialH = findViewById(R.id.vialH);
        vialV = findViewById(R.id.vialV);
        dial = findViewById(R.id.dial);
        btnHold = findViewById(R.id.btnHold);
        btnZero = findViewById(R.id.btnZero);
        btnSound = findViewById(R.id.btnSound);
        imgGlow = findViewById(R.id.imgGlow);
        imgTarget = findViewById(R.id.imgTarget);
        imgPulse = findViewById(R.id.imgPulse);
        imgBubble = findViewById(R.id.imgBubble);
        icSound = findViewById(R.id.icSound);
    }

    private void syncFromPrefs() {
        soundOn = prefs.isSoundEnabled();
        vibrationOn = prefs.isVibrationEnabled();
        unit = prefs.getUnit();
        calibrated = prefs.isCalibrated();
        calX = calibrated ? prefs.getCalX() : 0f;
        calY = calibrated ? prefs.getCalY() : 0f;
        updateSoundButton();
        updateModeLabel();
    }

    @Override
    protected void onResume() {
        super.onResume();
        syncFromPrefs();
        hasData = false;
        lastFrame = 0;
        if (sensor != null) {
            sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME);
        }
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        sensorManager.unregisterListener(this);
        Choreographer.getInstance().removeFrameCallback(this);
    }

    @Override
    protected void onDestroy() {
        tvToast.removeCallbacks(hideToast);
        if (colorAnim != null) colorAnim.cancel();
        if (pulse != null) pulse.cancel();
        if (chime != null) chime.release();
        super.onDestroy();
    }

    // ---------------- Sensor ----------------

    @Override
    public void onSensorChanged(SensorEvent event) {
        // low-pass filter: reading স্থির রাখে
        float a = hasData ? 0.15f : 1f;
        for (int i = 0; i < 3; i++) gravity[i] += a * (event.values[i] - gravity[i]);
        hasData = true;

        float gx = gravity[0], gy = gravity[1], gz = gravity[2];
        rawX = (float) Math.toDegrees(Math.atan2(gx, Math.hypot(gy, gz)));
        rawY = (float) Math.toDegrees(Math.atan2(gy, Math.hypot(gx, gz)));
    }

    @Override
    public void onAccuracyChanged(Sensor s, int accuracy) { }

    // ---------------- প্রতি frame-এ UI update ----------------

    @Override
    public void doFrame(long now) {
        float dt = lastFrame == 0 ? 0f : Math.min((now - lastFrame) / 1_000_000_000f, 0.033f);
        lastFrame = now;
        if (hasData) {
            if (!hold) {
                float refX = zeroSet ? zeroX : calX;
                float refY = zeroSet ? zeroY : calY;
                shownX = rawX - refX;
                shownY = rawY - refY;
            }
            moveBubble(dt);
            updateReadout();
            updateState();
        }
        Choreographer.getInstance().postFrameCallback(this);
    }

    private void moveBubble(float dt) {
        velX += ((shownX - posX) * 150f - velX * 19f) * dt;
        velY += ((shownY - posY) * 150f - velY * 19f) * dt;
        posX += velX * dt;
        posY += velY * dt;

        // dial drawable-এ আসল বৃত্ত view-এর 80%
        float travel = dial.getWidth() * 0.8f * 0.34f;
        float mag = (float) Math.hypot(posX, posY);
        float k = mag > 0.001f ? curve(mag) * travel / mag : 0f;
        imgBubble.setTranslationX(posX * k);
        imgBubble.setTranslationY(-posY * k);

        float edge = 15f * getResources().getDisplayMetrics().density;
        float lenH = Math.max(vialH.getWidth() / 2f - edge, 0f);
        float lenV = Math.max(vialV.getHeight() / 2f - edge, 0f);
        dotH.setTranslationX(Math.signum(posX) * curve(Math.abs(posX)) * lenH);
        dotV.setTranslationY(-Math.signum(posY) * curve(Math.abs(posY)) * lenV);
    }

    // ছোট tilt-ও যেন চোখে পড়ে
    private float curve(float degrees) {
        return (float) Math.pow(Math.min(degrees / MAX_TILT, 1f), 0.7);
    }

    private void updateReadout() {
        boolean bothZero = Math.abs(shownX) < LEVEL_ENTER && Math.abs(shownY) < LEVEL_ENTER;
        float totalDeg = bothZero ? 0f : (float) Math.hypot(shownX, shownY);
        setIfChanged(tvAngle, formatValue(totalDeg, false, true));
        setIfChanged(tvX, formatValue(shownX, true, false));
        setIfChanged(tvY, formatValue(shownY, true, false));
    }

    private String formatValue(float degrees, boolean signed, boolean mainDisplay) {
        float converted;
        if (PrefsManager.UNIT_PCT.equals(unit)) {
            converted = (float) (Math.tan(Math.toRadians(degrees)) * 100.0);
        } else if (PrefsManager.UNIT_MM_M.equals(unit)) {
            converted = (float) (Math.tan(Math.toRadians(degrees)) * 1000.0);
        } else {
            converted = degrees;
        }

        float rounded = Math.round(converted * 10f) / 10f;
        if (rounded == 0f) rounded = 0f;

        String num;
        if (rounded == 0f) {
            num = "0.0";
        } else {
            num = String.format(Locale.US, signed ? "%+.1f" : "%.1f", rounded);
        }

        if (mainDisplay) {
            return num;
        }
        if (PrefsManager.UNIT_PCT.equals(unit)) {
            return num + "%";
        } else if (PrefsManager.UNIT_MM_M.equals(unit)) {
            return num + " mm/m";
        }
        return num + "°";
    }

    private static void setIfChanged(TextView view, String text) {
        if (!text.contentEquals(view.getText())) view.setText(text);
    }

    // ---------------- State, animation, feedback ----------------

    private void updateState() {
        float limit = state == STATE_LEVEL ? LEVEL_EXIT : LEVEL_ENTER;
        boolean level = Math.abs(shownX) < limit && Math.abs(shownY) < limit;
        int next = level ? STATE_LEVEL
                : Math.hypot(shownX, shownY) <= NEAR_LIMIT ? STATE_NEAR : STATE_OFF;
        if (next == state) return;
        state = next;
        applyState();

        if (state == STATE_LEVEL && !hold) {
            pulse.cancel();
            pulse.start();
            playChime();
            vibrate();
        }
    }

    private void applyState() {
        int color, soft, label, bubble, target;
        if (state == STATE_LEVEL) {
            color = R.color.state_level;
            soft = R.color.state_level_soft;
            label = R.string.status_level;
            bubble = R.drawable.bubble_level;
            target = R.drawable.dial_target_level;
            imgGlow.setImageResource(R.drawable.dial_glow_level);
            imgGlow.animate().alpha(1f).setDuration(400).start();
        } else if (state == STATE_NEAR) {
            color = R.color.state_near;
            soft = R.color.state_near_soft;
            label = R.string.status_near;
            bubble = R.drawable.bubble_near;
            target = R.drawable.dial_target_near;
            imgGlow.setImageResource(R.drawable.dial_glow_near);
            imgGlow.animate().alpha(0.35f).setDuration(400).start();
        } else {
            color = R.color.state_off;
            soft = R.color.state_off_soft;
            label = R.string.status_off;
            bubble = R.drawable.bubble_off;
            target = R.drawable.dial_target_off;
            imgGlow.animate().alpha(0f).setDuration(400).start();
        }
        tvStatus.setText(label);
        crossFade(imgBubble, bubble);
        crossFade(imgTarget, target);
        animateColors(getColor(color), getColor(soft));
    }

    private void crossFade(ImageView view, int resId) {
        Drawable from = view.getDrawable();
        if (from instanceof TransitionDrawable) from = ((TransitionDrawable) from).getDrawable(1);
        TransitionDrawable fade = new TransitionDrawable(new Drawable[]{from, getDrawable(resId)});
        fade.setCrossFadeEnabled(true);
        view.setImageDrawable(fade);
        fade.startTransition(250);
    }

    private void animateColors(int color, int soft) {
        if (colorAnim != null) colorAnim.cancel();
        final int fromColor = currentColor, fromSoft = currentSoft;
        final ArgbEvaluator argb = new ArgbEvaluator();
        colorAnim = ValueAnimator.ofFloat(0f, 1f).setDuration(250);
        colorAnim.addUpdateListener(animation -> {
            float f = animation.getAnimatedFraction();
            currentColor = (int) argb.evaluate(f, fromColor, color);
            currentSoft = (int) argb.evaluate(f, fromSoft, soft);
            ColorStateList tint = ColorStateList.valueOf(currentColor);
            tvStatus.setTextColor(currentColor);
            statusDot.setBackgroundTintList(tint);
            dotH.setBackgroundTintList(tint);
            dotV.setBackgroundTintList(tint);
            statusPill.setBackgroundTintList(ColorStateList.valueOf(currentSoft));
        });
        colorAnim.start();
    }

    // preview-এর মতো দুই সুরের নরম chime (880Hz + 1320Hz)
    private AudioTrack createChime() {
        int rate = 44100;
        short[] data = new short[(int) (rate * 0.45)];
        double[] freqs = {880, 1320};
        for (int n = 0; n < freqs.length; n++) {
            for (int i = 0; i < data.length; i++) {
                double t = i / (double) rate - n * 0.07;
                if (t < 0 || t > 0.35) continue;
                double env = t < 0.02 ? t / 0.02 : Math.pow(0.001, (t - 0.02) / 0.33);
                data[i] += (short) (Math.sin(2 * Math.PI * freqs[n] * t) * env * 0.3 * Short.MAX_VALUE);
            }
        }
        AudioTrack track = new AudioTrack(
                new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                new AudioFormat.Builder()
                        .setSampleRate(rate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                data.length * 2,
                AudioTrack.MODE_STATIC,
                android.media.AudioManager.AUDIO_SESSION_ID_GENERATE);
        track.write(data, 0, data.length);
        return track;
    }

    private void playChime() {
        if (!soundOn || chime == null || chime.getState() != AudioTrack.STATE_INITIALIZED) return;
        chime.stop();
        chime.setPlaybackHeadPosition(0);
        chime.play();
    }

    private void vibrate() {
        if (!vibrationOn || vibrator == null || !vibrator.hasVibrator()) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE));
        } else {
            vibrator.vibrate(60);
        }
    }

    // ---------------- Controls ----------------

    private void setHold(boolean value) {
        hold = value;
        btnHold.setSelected(value);
        updateModeLabel();
    }

    private void updateModeLabel() {
        if (hold) {
            tvMode.setText("Reading held");
        } else if (zeroSet) {
            tvMode.setText("Relative to set zero");
        } else if (calibrated) {
            tvMode.setText("Calibrated surface");
        } else {
            tvMode.setText("Surface level");
        }
    }

    private void updateSoundButton() {
        btnSound.setSelected(soundOn);
        icSound.setImageResource(soundOn ? R.drawable.ic_sound_on : R.drawable.ic_sound_off);
        tvSound.setText(soundOn ? R.string.sound_on : R.string.sound_off);
    }

    private void showToast(String message) {
        tvToast.removeCallbacks(hideToast);
        tvToast.setText(message);
        tvToast.setVisibility(View.VISIBLE);
        tvToast.startAnimation(AnimationUtils.loadAnimation(this, R.anim.toast_in));
        tvToast.postDelayed(hideToast, 1600);
    }
}