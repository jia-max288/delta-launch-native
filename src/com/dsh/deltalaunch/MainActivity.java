package com.dsh.deltalaunch;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.DisplayCutout;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Landscape Delta Force backdrop with the glass slider floating over it.
 * The slider's printed swatch panel is gone; its glass lens now samples the
 * image behind it. The slider's copy, press/icon/haptic behavior are kept.
 */
public class MainActivity extends Activity implements GlassSliderView.OnConfirmListener {

    private static final String[] GAME_PACKAGES = {
            "com.tencent.tmgp.dfm",
            "com.proxima.dfm",
            "com.garena.game.df"
    };
    private static final String[] GAME_NAMES_ZH = {
            "三角洲行动（国服）",
            "Delta Force（国际服）",
            "三角洲行动（台服）"
    };
    private static final String[] GAME_NAMES_EN = {
            "Delta Force (China)",
            "Delta Force (Global)",
            "Delta Force (Taiwan / Garena)"
    };
    private static final String DOWNLOAD_URL =
            "https://df.qq.com/cp/a20261030ma5/m.html";

    private GlassSliderView slider;
    private boolean launchedGame = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Window window = getWindow();
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            window.setAttributes(lp);
        }

        slider = new GlassSliderView(this);
        slider.setOnConfirmListener(this);
        slider.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int left = 0;
                int top = 0;
                int right = 0;
                int bottom = 0;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    DisplayCutout cutout = insets.getDisplayCutout();
                    if (cutout != null) {
                        left = cutout.getSafeInsetLeft();
                        top = cutout.getSafeInsetTop();
                        right = cutout.getSafeInsetRight();
                        bottom = cutout.getSafeInsetBottom();
                    }
                }
                slider.setSafeInsets(left, top, right, bottom);
                return insets;
            }
        });

        setContentView(slider);
        applyImmersive();
        slider.requestApplyInsets();
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyImmersive();
        if (launchedGame) {
            launchedGame = false;
            if (slider != null) slider.resetForReturn();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyImmersive();
    }

    private void applyImmersive() {
        Window window = getWindow();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false);
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(WindowInsets.Type.systemBars());
            }
        } else {
            View decor = window.getDecorView();
            decor.setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    @Override
    public void onConfirmed() {
        if (launchedGame) return;

        boolean english = slider != null && slider.isEnglish();
        String[] names = english ? GAME_NAMES_EN : GAME_NAMES_ZH;
        List<Intent> intents = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < GAME_PACKAGES.length; i++) {
            Intent intent = getPackageManager().getLaunchIntentForPackage(GAME_PACKAGES[i]);
            if (intent != null) {
                intents.add(intent);
                labels.add(names[i]);
            }
        }

        if (intents.isEmpty()) {
            openDownload(english);
            return;
        }
        if (intents.size() == 1) {
            startGame(intents.get(0), english);
            return;
        }

        final boolean dialogEnglish = english;
        new AlertDialog.Builder(this)
                .setTitle(english ? "Choose a server" : "选择服务器")
                .setItems(labels.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        startGame(intents.get(which), dialogEnglish);
                    }
                })
                .setOnCancelListener(new DialogInterface.OnCancelListener() {
                    @Override
                    public void onCancel(DialogInterface dialog) {
                        if (slider != null) slider.resetForReturn();
                    }
                })
                .show();
    }

    private void startGame(Intent intent, boolean english) {
        launchedGame = true;
        try {
            startActivity(intent);
        } catch (Exception e) {
            launchedGame = false;
            Toast.makeText(this,
                    english ? "Could not open Delta Force" : "无法打开《三角洲行动》",
                    Toast.LENGTH_SHORT).show();
            if (slider != null) slider.resetForReturn();
        }
    }

    private void openDownload(boolean english) {
        launchedGame = true;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(DOWNLOAD_URL)));
        } catch (Exception e) {
            launchedGame = false;
            Toast.makeText(this,
                    english ? "Could not open the download page" : "无法打开下载页面",
                    Toast.LENGTH_SHORT).show();
            if (slider != null) slider.resetForReturn();
        }
    }
}
