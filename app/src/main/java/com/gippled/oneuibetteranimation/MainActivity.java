package com.gippled.oneuibetteranimation;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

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

        setContentView(root);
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
