package com.gippled.oneuibetteranimation;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public final class MainActivity extends Activity {
    private static final int BLUE = 0xFF2F66F4;
    private static final int CARD = 0xFFF2F2F7;
    private static final int TEXT = 0xFF252525;
    private static final int MUTED = 0xFF777777;

    private SharedPreferences preferences;
    private int selectedSpeedPoint = 1;
    private float selectedSpeedPercent = 100f;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(0xFFFFFFFF);
        getWindow().setNavigationBarColor(0xFFF7F7F7);
        preferences = Settings.open(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xFFF7F7F7);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(18), dp(20), dp(36));
        root.setBackgroundColor(0xFFF7F7F7);

        Button saveRestart = primaryButton("Enregistrer et redémarrer le lanceur");
        saveRestart.setOnClickListener(view -> confirmLauncherRestart());
        root.addView(saveRestart, matchWrap());

        TextView version = text("Module LSPosed chargé · Android 16\nAnimations One UI", 18);
        version.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams versionParams = matchWrap();
        versionParams.topMargin = dp(14);
        root.addView(version, versionParams);

        Button resetDefault = secondaryButton("Restaurer les réglages recommandés");
        resetDefault.setOnClickListener(view -> resetDefaults());
        root.addView(resetDefault, cardParams());

        root.addView(sectionTitle("Courbe d’animation · aperçu"), cardParams());

        LinearLayout curveCard = card();
        curveCard.setPadding(dp(18), dp(18), dp(18), dp(18));

        CurveView curveView = new CurveView(this);
        LinearLayout.LayoutParams curveParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(190));
        curveParams.bottomMargin = dp(12);
        curveCard.addView(curveView, curveParams);

        TextView pointLabel = text("Point 1 · temps 0 % · vitesse relative 100 %", 19);
        pointLabel.setPadding(0, dp(4), 0, dp(12));
        curveCard.addView(pointLabel);

        LinearLayout pointRow = new LinearLayout(this);
        pointRow.setOrientation(LinearLayout.HORIZONTAL);
        pointRow.setWeightSum(6);
        for (int point = 1; point <= 6; point++) {
            final int pointNumber = point;
            Button pointButton = secondaryButton(Integer.toString(point));
            pointButton.setPadding(dp(2), dp(12), dp(2), dp(12));
            pointButton.setAllCaps(false);
            LinearLayout.LayoutParams pointParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            pointParams.leftMargin = dp(point == 1 ? 0 : 3);
            pointParams.rightMargin = dp(point == 6 ? 0 : 3);
            pointButton.setOnClickListener(view -> {
                selectedSpeedPoint = pointNumber;
                selectedSpeedPercent = pointNumber == 1 ? 100f : 100f;
                pointLabel.setText(String.format(Locale.US,
                        "Point %d · temps %d %% · vitesse relative %.1f %%",
                        pointNumber, (pointNumber - 1) * 20, selectedSpeedPercent));
            });
            pointRow.addView(pointButton, pointParams);
        }
        curveCard.addView(pointRow, matchWrap());

        Button decrement = secondaryButton("Vitesse du point sélectionné −0,1 %");
        decrement.setOnClickListener(view -> {
            selectedSpeedPercent = Math.max(0f, selectedSpeedPercent - 0.1f);
            pointLabel.setText(String.format(Locale.US,
                    "Point %d · temps %d %% · vitesse relative %.1f %%",
                    selectedSpeedPoint, (selectedSpeedPoint - 1) * 20, selectedSpeedPercent));
        });
        curveCard.addView(decrement, cardParams());

        Button increment = secondaryButton("Vitesse du point sélectionné +0,1 %");
        increment.setOnClickListener(view -> {
            selectedSpeedPercent = Math.min(500f, selectedSpeedPercent + 0.1f);
            pointLabel.setText(String.format(Locale.US,
                    "Point %d · temps %d %% · vitesse relative %.1f %%",
                    selectedSpeedPoint, (selectedSpeedPoint - 1) * 20, selectedSpeedPercent));
        });
        curveCard.addView(increment, cardParams());

        root.addView(curveCard, cardParams());

        root.addView(sectionTitle("Animation d’ouverture et de fermeture"), cardParams());
        addSeekSetting(root, "Raideur", 80, 500,
                Math.round(Settings.stiffness(preferences)), Settings.KEY_STIFFNESS, 0);
        addSeekSetting(root, "Amortissement", 35, 100,
                Math.round(Settings.damping(preferences) * 100),
                Settings.KEY_DAMPING, 0);

        root.addView(sectionTitle("Flou d’arrière-plan"), cardParams());
        addSeekSetting(root, "Intensité du flou (dp)", 0, 40,
                Math.round(Settings.blurDp(preferences)), Settings.KEY_BLUR, 0);

        LinearLayout options = card();
        options.setPadding(dp(18), dp(12), dp(18), dp(12));
        addCheckOption(options, "Ouverture de l’application en carte centrée",
                Settings.KEY_CENTER_CARD_TRANSITION,
                Settings.centerCardTransition(preferences));
        addCheckOption(options, "Animer le déploiement des réglages rapides (redémarrage requis)",
                Settings.KEY_QS_EXPANSION_ANIMATION,
                Settings.qsExpansionAnimation(preferences));
        addCheckOption(options, "Journaliser les zones et durées de transition",
                Settings.KEY_TRANSITION_LOGGING,
                Settings.transitionLogging(preferences));
        root.addView(options, cardParams());

        root.addView(sectionTitle("Fusion de l’icône et de la page"), cardParams());
        LinearLayout iconCard = card();
        iconCard.setPadding(dp(18), dp(12), dp(18), dp(12));
        addCheckOption(iconCard, "Activer la courbe de fusion liée", "icon_fusion_curve", false);
        TextView iconNote = text("Cette option est réservée à une future intégration avec Home Up.", 16);
        iconCard.addView(iconNote);
        root.addView(iconCard, cardParams());

        Button restart = primaryButton("Enregistrer et redémarrer One UI Home");
        restart.setOnClickListener(view -> confirmLauncherRestart());
        root.addView(restart, cardParams());

        TextView note = text("Les réglages sont appliqués après le redémarrage de One UI Home et de System UI.", 15);
        note.setTextColor(MUTED);
        root.addView(note, cardParams());

        scroll.addView(root);
        setContentView(scroll);
    }

    private void resetDefaults() {
        preferences.edit()
                .putFloat(Settings.KEY_STIFFNESS, Settings.DEFAULT_STIFFNESS)
                .putFloat(Settings.KEY_DAMPING, Settings.DEFAULT_DAMPING)
                .putFloat(Settings.KEY_BLUR, Settings.DEFAULT_BLUR_DP)
                .putBoolean(Settings.KEY_CENTER_CARD_TRANSITION, true)
                .putBoolean(Settings.KEY_QS_EXPANSION_ANIMATION, true)
                .putBoolean(Settings.KEY_TRANSITION_LOGGING, false)
                .apply();
        Toast.makeText(this, "Réglages recommandés restaurés", Toast.LENGTH_SHORT).show();
        recreate();
    }

    private void confirmLauncherRestart() {
        new AlertDialog.Builder(this)
                .setTitle("Redémarrer One UI Home ?")
                .setMessage("L’écran d’accueil sera brièvement fermé. L’accès root est nécessaire pour le relancer immédiatement.")
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Enregistrer et redémarrer", (dialog, which) -> restartLauncher())
                .show();
    }

    private void restartLauncher() {
        Toast.makeText(this, "Demande de redémarrage root…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            Process process = null;
            try {
                process = new ProcessBuilder("su", "-c",
                        "am force-stop com.sec.android.app.launcher"
                                + " && monkey -p com.sec.android.app.launcher 1")
                        .redirectErrorStream(true)
                        .redirectOutput(new File("/dev/null"))
                        .start();
                boolean finished = process.waitFor(10, TimeUnit.SECONDS);
                if (!finished) {
                    process.destroyForcibly();
                    showRestartFailure("La commande root a expiré.");
                } else if (process.exitValue() == 0) {
                    runOnUiThread(() -> Toast.makeText(this,
                            "One UI Home a redémarré.", Toast.LENGTH_LONG).show());
                } else {
                    showRestartFailure("Accès root refusé ou échec de la commande.");
                }
            } catch (IOException exception) {
                showRestartFailure("Accès root indisponible : " + exception.getMessage());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                showRestartFailure("La demande de redémarrage a été interrompue.");
            } finally {
                if (process != null) process.destroy();
            }
        }, "oneui-home-restart").start();
    }

    private void showRestartFailure(String reason) {
        runOnUiThread(() -> new AlertDialog.Builder(this)
                .setTitle("Redémarrage impossible")
                .setMessage(reason + "\n\nAutorisez l’accès root puis réessayez, ou redémarrez One UI Home depuis LSPosed.")
                .setPositiveButton("OK", null)
                .show());
    }

    private void addSeekSetting(LinearLayout parent, String label, int min, int max,
                                int current, String preferenceKey, int decimalPlaces) {
        LinearLayout card = card();
        card.setPadding(dp(16), dp(12), dp(16), dp(12));

        TextView value = text("", 18);
        card.addView(value);

        SeekBar seekBar = new SeekBar(this);
        seekBar.setMax(max - min);
        seekBar.setProgress(Math.max(0, Math.min(max - min, current - min)));
        seekBar.setProgressTintList(ColorStateList.valueOf(BLUE));
        seekBar.setThumbTintList(ColorStateList.valueOf(BLUE));
        card.addView(seekBar, matchWrap());

        Runnable update = () -> {
            int valueInt = min + seekBar.getProgress();
            if (preferenceKey.equals(Settings.KEY_DAMPING)) {
                value.setText(String.format(Locale.US, "%s · %.2f",
                        label, valueInt / 100f));
            } else {
                value.setText(String.format(Locale.US, "%s · %d", label, valueInt));
            }
        };
        update.run();
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) update.run();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {
                int valueInt = min + bar.getProgress();
                SharedPreferences.Editor editor = preferences.edit();
                if (preferenceKey.equals(Settings.KEY_DAMPING)) {
                    editor.putFloat(preferenceKey, valueInt / 100f);
                } else {
                    editor.putFloat(preferenceKey, valueInt);
                }
                editor.apply();
            }
        });
        parent.addView(card, cardParams());
    }

    private void addCheckOption(LinearLayout parent, String title,
                                String preferenceKey, boolean initial) {
        CheckBox checkBox = new CheckBox(this);
        checkBox.setText(title);
        checkBox.setTextColor(TEXT);
        checkBox.setTextSize(17);
        checkBox.setChecked(initial);
        checkBox.setButtonTintList(ColorStateList.valueOf(BLUE));
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(5);
        params.bottomMargin = dp(5);
        checkBox.setOnCheckedChangeListener((button, checked) ->
                preferences.edit().putBoolean(preferenceKey, checked).apply());
        parent.addView(checkBox, params);
    }

    private TextView sectionTitle(String text) {
        TextView title = text(text, 24);
        title.setPadding(dp(2), dp(24), dp(2), dp(10));
        return title;
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(createRoundedBackground(CARD, dp(18)));
        return card;
    }

    private Button primaryButton(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextColor(Color.WHITE);
        button.setTextSize(20);
        button.setAllCaps(false);
        button.setEllipsize(TextUtils.TruncateAt.END);
        button.setSingleLine(true);
        button.setBackground(createRoundedBackground(BLUE, dp(24)));
        button.setStateListAnimator(null);
        LinearLayout.LayoutParams params = matchWrap();
        params.height = dp(62);
        button.setLayoutParams(params);
        return button;
    }

    private Button secondaryButton(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextColor(TEXT);
        button.setTextSize(17);
        button.setAllCaps(false);
        button.setBackground(createRoundedBackground(CARD, dp(10)));
        button.setStateListAnimator(null);
        return button;
    }

    private GradientDrawable createRoundedBackground(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        return drawable;
    }

    private TextView text(String content, int sizeSp) {
        TextView view = new TextView(this);
        view.setText(content);
        view.setTextColor(TEXT);
        view.setTextSize(sizeSp);
        return view;
    }

    private LinearLayout.LayoutParams cardParams() {
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(8);
        params.bottomMargin = dp(8);
        return params;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private final class CurveView extends View {
        private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint curve = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint baseline = new Paint(Paint.ANTI_ALIAS_FLAG);

        CurveView(android.content.Context context) {
            super(context);
            grid.setColor(0xFFD7D7D7);
            grid.setStrokeWidth(dp(1));
            curve.setColor(BLUE);
            curve.setStrokeWidth(dp(3));
            curve.setStyle(Paint.Style.STROKE);
            curve.setStrokeCap(Paint.Cap.ROUND);
            baseline.setColor(0xFFAAAAAA);
            baseline.setStrokeWidth(dp(2));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int left = dp(12);
            int right = getWidth() - dp(12);
            int top = dp(10);
            int bottom = getHeight() - dp(26);

            for (int i = 0; i <= 6; i++) {
                float x = left + (right - left) * i / 6f;
                canvas.drawLine(x, top, x, bottom, grid);
            }
            for (int i = 0; i <= 4; i++) {
                float y = top + (bottom - top) * i / 4f;
                canvas.drawLine(left, y, right, y, grid);
            }
            canvas.drawLine(left, bottom, right, top, baseline);

            Path path = new Path();
            path.moveTo(left, bottom);
            path.cubicTo(
                    left + (right - left) * 0.32f,
                    top,
                    left + (right - left) * 0.52f,
                    top,
                    right,
                    top);
            canvas.drawPath(path, curve);
        }
    }
}
