package com.gippled.oneuibetteranimation;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

public final class MainActivity extends Activity {
    private static final int WHITE = Color.WHITE;
    private SharedPreferences preferences;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        preferences = Settings.open(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(32), dp(24), dp(24));
        root.setBackgroundColor(Color.BLACK);

        TextView title = text("OneUI Better Animation", 24);
        title.setGravity(Gravity.START);
        root.addView(title, matchWrap());

        TextView subtitle = text("App transition spring and blur settings", 14);
        subtitle.setAlpha(0.72f);
        LinearLayout.LayoutParams subtitleParams = matchWrap();
        subtitleParams.topMargin = dp(8);
        root.addView(subtitle, subtitleParams);

        CheckBox centerCard = new CheckBox(this);
        centerCard.setText("Centered-card app opening");
        centerCard.setTextColor(WHITE);
        centerCard.setButtonTintList(ColorStateList.valueOf(WHITE));
        centerCard.setChecked(Settings.centerCardTransition(preferences));
        centerCard.setOnCheckedChangeListener((button, checked) ->
                preferences.edit()
                        .putBoolean(Settings.KEY_CENTER_CARD_TRANSITION, checked).apply());
        root.addView(centerCard, matchWrap());

        addSlider(root, "Stiffness", 80, 500, Settings.stiffness(preferences),
                Settings.KEY_STIFFNESS, 0);
        addSlider(root, "Damping Ratio", 0.35f, 1f, Settings.damping(preferences),
                Settings.KEY_DAMPING, 2);
        addSlider(root, "Blur Intensity (dp)", 0, 40, Settings.blurDp(preferences),
                Settings.KEY_BLUR, 0);

        TextView note = text("Restart One UI Home and System UI to apply changes.", 13);
        note.setAlpha(0.7f);
        LinearLayout.LayoutParams noteParams = matchWrap();
        noteParams.topMargin = dp(20);
        root.addView(note, noteParams);

        CheckBox diagnostics = new CheckBox(this);
        diagnostics.setText("Log transition rects and timing (restart required)");
        diagnostics.setTextColor(WHITE);
        diagnostics.setButtonTintList(ColorStateList.valueOf(WHITE));
        diagnostics.setChecked(Settings.transitionLogging(preferences));
        diagnostics.setOnCheckedChangeListener((button, checked) ->
                preferences.edit().putBoolean(Settings.KEY_TRANSITION_LOGGING, checked).apply());
        LinearLayout.LayoutParams diagnosticsParams = matchWrap();
        diagnosticsParams.topMargin = dp(12);
        root.addView(diagnostics, diagnosticsParams);

        Button restartButton = new Button(this);
        restartButton.setText("Restart One UI Home");
        restartButton.setTextColor(WHITE);
        restartButton.setBackgroundTintList(ColorStateList.valueOf(0xFF202020));
        restartButton.setOnClickListener(view -> confirmLauncherRestart());
        LinearLayout.LayoutParams restartParams = matchWrap();
        restartParams.topMargin = dp(16);
        root.addView(restartButton, restartParams);

        setContentView(root);
    }

    private void confirmLauncherRestart() {
        new AlertDialog.Builder(this)
                .setTitle("Restart One UI Home?")
                .setMessage("The home screen will briefly close. Root access may be requested.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Restart", (dialog, which) -> restartLauncher())
                .show();
    }

    private void restartLauncher() {
        Toast.makeText(this, "Requesting One UI Home restart…", Toast.LENGTH_SHORT).show();
        Thread restartThread = new Thread(() -> {
            Process process = null;
            try {
                process = new ProcessBuilder("su", "-c",
                        "am force-stop com.sec.android.app.launcher"
                                + " && monkey -p com.sec.android.app.launcher 1")
                        .redirectErrorStream(true)
                        .redirectOutput(new java.io.File("/dev/null"))
                        .start();
                boolean finished = process.waitFor(10, TimeUnit.SECONDS);
                if (!finished) {
                    process.destroyForcibly();
                    showRestartFailure("The root command timed out.");
                } else if (process.exitValue() == 0) {
                    runOnUiThread(() -> Toast.makeText(this,
                            "One UI Home restarted.", Toast.LENGTH_LONG).show());
                } else {
                    showRestartFailure("Root access was denied or the restart command failed.");
                }
            } catch (IOException exception) {
                showRestartFailure("Root access is unavailable: " + exception.getMessage());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                showRestartFailure("The restart request was interrupted.");
            } finally {
                if (process != null) process.destroy();
            }
        }, "oneui-home-restart");
        restartThread.start();
    }

    private void showRestartFailure(String reason) {
        runOnUiThread(() -> {
            Toast.makeText(this, "Could not restart One UI Home.", Toast.LENGTH_LONG).show();
            new AlertDialog.Builder(this)
                    .setTitle("Restart unavailable")
                    .setMessage(reason + "\n\nGrant root access to this app and try again, "
                            + "or restart One UI Home from LSPosed to apply settings.")
                    .setPositiveButton("OK", null)
                    .show();
        });
    }

    private void addSlider(LinearLayout parent, String label, float min, float max,
                           float current, String key, int decimalPlaces) {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams blockParams = matchWrap();
        blockParams.topMargin = dp(28);
        parent.addView(block, blockParams);

        TextView value = text("", 16);
        block.addView(value, matchWrap());

        int steps = Math.round((max - min) * (decimalPlaces == 2 ? 100 : 1));
        SeekBar seekBar = new SeekBar(this);
        seekBar.setMax(steps);
        seekBar.setProgress(Math.round((current - min) * (decimalPlaces == 2 ? 100 : 1)));
        seekBar.setProgressTintList(ColorStateList.valueOf(WHITE));
        seekBar.setThumbTintList(ColorStateList.valueOf(WHITE));
        LinearLayout.LayoutParams sliderParams = matchWrap();
        sliderParams.topMargin = dp(8);
        block.addView(seekBar, sliderParams);

        Runnable updateLabel = () -> {
            float setting = min + seekBar.getProgress() / (decimalPlaces == 2 ? 100f : 1f);
            value.setText(label + "  " + format(setting, decimalPlaces));
        };
        updateLabel.run();
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) updateLabel.run();
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {}

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                float setting = min + bar.getProgress() / (decimalPlaces == 2 ? 100f : 1f);
                preferences.edit().putFloat(key, setting).apply();
            }
        });
    }

    private TextView text(String content, int sizeSp) {
        TextView view = new TextView(this);
        view.setText(content);
        view.setTextColor(WHITE);
        view.setTextSize(sizeSp);
        return view;
    }

    private String format(float value, int decimalPlaces) {
        if (decimalPlaces == 2) return String.format(java.util.Locale.ROOT, "%.2f", value);
        return Integer.toString(Math.round(value));
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
