package com.t0x5.thermal.fusion;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Locale;

/**
 * Native control panel shown inside the HyperOS fusion device center.
 * All state/commands go through FusionBridgeClient -> the app's CoolerBridgeService.
 */
public final class FusionDetailDialog {
    private static final int COLOR_BLUE = 0xFF2074FF;
    private static int colorCard = 0xFF1B1F27;
    private static int colorCardEnd = 0xFF141820;
    private static int colorChip = 0x24FFFFFF;
    private static int colorText = 0xF2FFFFFF;
    private static int colorDim = 0xB8FFFFFF;
    private static int colorSection = 0x99FFFFFF;
    private static int colorSmall = 0xCCFFFFFF;
    private static int colorStroke = 0x33FFFFFF;
    private static boolean darkTheme = false;

    private static final String[] SMART_NAMES = {"静音", "标准", "极寒"};
    private static final String[] FIXED_NAMES = {"节能", "强劲", "极强"};
    private static final int[] LED_CODES = {0x0C, 0x03, 0x06, 0x05, 0x04, 0x0B, 0x10, 0x11};
    private static final String[] LED_NAMES = {
        "智能灯效", "流光", "渐变", "呼吸", "切换", "常亮", "多色旋转", "跳动"
    };
    private static final int[] TIMER_MINUTES = {15, 30, 60, 90, 120};

    private static Dialog activeDialog;
    private static Holder activeHolder;

    private static final class Holder {
        Context context;
        FusionBridgeClient client;
        FusionState state = new FusionState();
        FrameLayout overlay;
        TextView titleView;
        TextView subtitleView;
        TextView tempView;
        TextView metaView;
        TextView[] smartChips = new TextView[3];
        TextView[] fixedChips = new TextView[3];
        TextView expertValueView;
        SeekBar targetBar;
        SeekBar windBar;
        boolean draggingTarget;
        boolean draggingWind;
        TextView freezeButton;
        TextView ledPowerButton;
        TextView[] ledChips = new TextView[LED_CODES.length];
        TextView brightnessValueView;
        SeekBar brightnessBar;
        TextView[] timerChips = new TextView[TIMER_MINUTES.length];
        TextView timerRepeatButton;
        TextView timerEnableButton;
        TextView connectButton;
        int selectedMinutes = 60;
        boolean timerRepeat = false;
    }

    private static final class MaxHeightScrollView extends ScrollView {
        int maxHeight;

        MaxHeightScrollView(Context context) {
            super(context);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            if (maxHeight > 0) {
                int mode = MeasureSpec.getMode(heightMeasureSpec);
                int size = MeasureSpec.getSize(heightMeasureSpec);
                if (mode == MeasureSpec.UNSPECIFIED || size > maxHeight) {
                    heightMeasureSpec =
                            MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST);
                }
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }
    }

    private FusionDetailDialog() {
    }

    private static void applyTheme(Context context) {
        boolean dark =
                (context.getResources().getConfiguration().uiMode
                                & Configuration.UI_MODE_NIGHT_MASK)
                        == Configuration.UI_MODE_NIGHT_YES;
        if (dark) {
            darkTheme = true;
            colorCard = 0xFF1B1F27;
            colorCardEnd = 0xFF141820;
            colorChip = 0x24FFFFFF;
            colorText = 0xF2FFFFFF;
            colorDim = 0xB8FFFFFF;
            colorSection = 0x99FFFFFF;
            colorSmall = 0xCCFFFFFF;
            colorStroke = 0x33FFFFFF;
        } else {
            darkTheme = false;
            colorCard = 0xFFF7F8FA;
            colorCardEnd = 0xFFFFFFFF;
            colorChip = 0xFFE9ECF2;
            colorText = 0xFF1B1F27;
            colorDim = 0xFF5A6473;
            colorSection = 0xFF6B7280;
            colorSmall = 0xFF4B5563;
            colorStroke = 0x1A000000;
        }
    }

    public static boolean isShowing() {
        return activeDialog != null && activeDialog.isShowing();
    }

    public static void show(final Context context, final FusionBridgeClient client) {
        if (!(context instanceof Activity)) return;
        final Activity activity = (Activity) context;
        applyTheme(context);

        dismissImmediate();

        final Holder h = new Holder();
        h.context = context;
        h.client = client;

        final Dialog dialog = new Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);
        Window dialogWindow = dialog.getWindow();
        if (dialogWindow != null) {
            dialogWindow.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialogWindow.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            dialogWindow.setDimAmount(0.55f);
        }

        FrameLayout overlay = new FrameLayout(context);
        overlay.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.setBackgroundColor(0x99000000);
        overlay.setClickable(true);
        overlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissAnimated();
            }
        });
        h.overlay = overlay;

        MaxHeightScrollView scroll = new MaxHeightScrollView(context);
        scroll.maxHeight =
                Math.round(activity.getResources().getDisplayMetrics().heightPixels * 0.82f);
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setPadding(dp(context, 18), dp(context, 18), dp(context, 18), dp(context, 18));
        scroll.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));
        scroll.setClickable(true);
        scroll.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissAnimated();
            }
        });
        overlay.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int top;
                int bottom;
                if (Build.VERSION.SDK_INT >= 30) {
                    top = insets.getInsets(WindowInsets.Type.statusBars()).top;
                    bottom = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
                } else {
                    top = insets.getSystemWindowInsetTop();
                    bottom = insets.getSystemWindowInsetBottom();
                }
                scroll.setPadding(dp(context, 18), dp(context, 18) + top,
                        dp(context, 18), dp(context, 18) + bottom);
                return insets;
            }
        });

        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setClickable(true);
        card.setPadding(dp(context, 20), dp(context, 20), dp(context, 20), dp(context, 20));
        card.setBackground(cardGradient(28f));
        scroll.addView(card, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout headerRow = new LinearLayout(context);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(context);
        title.setText("飞智散热器");
        title.setTextColor(colorText);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        headerRow.addView(title, titleLp);
        TextView closeButton = chip(context, "关闭");
        closeButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissAnimated();
            }
        });
        headerRow.addView(closeButton);
        card.addView(headerRow);
        h.titleView = title;

        TextView subtitle = new TextView(context);
        subtitle.setTextColor(colorDim);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        subtitle.setPadding(0, dp(context, 4), 0, dp(context, 2));
        card.addView(subtitle);
        h.subtitleView = subtitle;

        LinearLayout heroCard = new LinearLayout(context);
        heroCard.setOrientation(LinearLayout.HORIZONTAL);
        heroCard.setGravity(Gravity.CENTER_VERTICAL);
        heroCard.setPadding(dp(context, 14), dp(context, 12), dp(context, 14), dp(context, 12));
        heroCard.setBackground(roundRect(colorChip, 20f, 0f, 0));
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        heroLp.topMargin = dp(context, 10);
        card.addView(heroCard, heroLp);

        ImageView heroImage = new ImageView(context);
        LinearLayout.LayoutParams heroImageLp =
                new LinearLayout.LayoutParams(dp(context, 64), dp(context, 64));
        heroImage.setLayoutParams(heroImageLp);
        heroImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        heroImage.setPadding(dp(context, 2), dp(context, 2), dp(context, 2), dp(context, 2));
        try {
            heroImage.setImageBitmap(FusionArtwork.getHeroBitmap(context));
        } catch (Throwable ignored) {
        }
        heroCard.addView(heroImage);

        LinearLayout heroText = new LinearLayout(context);
        heroText.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams heroTextLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        heroTextLp.leftMargin = dp(context, 12);
        heroCard.addView(heroText, heroTextLp);

        TextView tempView = new TextView(context);
        tempView.setText("—");
        tempView.setTextColor(colorText);
        tempView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        tempView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        heroText.addView(tempView);
        h.tempView = tempView;

        TextView metaView = new TextView(context);
        metaView.setText("未连接");
        metaView.setTextColor(colorDim);
        metaView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        metaView.setPadding(0, dp(context, 2), 0, 0);
        heroText.addView(metaView);
        h.metaView = metaView;

        // Smart presets
        card.addView(sectionLabel(context, "智能变频"));
        LinearLayout smartRow = segmentGroup(context);
        for (int i = 0; i < SMART_NAMES.length; i++) {
            final int index = i;
            TextView chip = segmentChip(context, SMART_NAMES[i]);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    h.client.applySmart(index);
                }
            });
            smartRow.addView(chip, segmentParams());
            h.smartChips[i] = chip;
        }
        card.addView(smartRow);

        // Fixed power presets
        card.addView(sectionLabel(context, "固定功率"));
        LinearLayout fixedRow = segmentGroup(context);
        for (int i = 0; i < FIXED_NAMES.length; i++) {
            final int index = i;
            TextView chip = segmentChip(context, FIXED_NAMES[i]);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    h.client.applyFixed(index);
                }
            });
            fixedRow.addView(chip, segmentParams());
            h.fixedChips[i] = chip;
        }
        card.addView(fixedRow);

        // Expert mode
        card.addView(sectionLabel(context, "专家模式"));
        LinearLayout expertCard = new LinearLayout(context);
        expertCard.setOrientation(LinearLayout.VERTICAL);
        expertCard.setPadding(dp(context, 14), dp(context, 10), dp(context, 14), dp(context, 12));
        expertCard.setBackground(roundRect(colorChip, 16f, 0f, 0));
        TextView targetLabel = smallLabel(context, "目标温度 10℃");
        expertCard.addView(targetLabel);
        SeekBar targetBar = new SeekBar(context);
        targetBar.setMax(19);
        targetBar.setProgress(9);
        targetBar.setOnSeekBarChangeListener(new SimpleSeek(h) {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                targetLabel.setText("目标温度 " + (progress + 1) + "℃");
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                h.draggingTarget = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                h.draggingTarget = false;
            }
        });
        expertCard.addView(targetBar);
        h.targetBar = targetBar;
        styleSeekBar(targetBar);
        TextView windLabel = smallLabel(context, "风扇上限 5000 RPM");
        expertCard.addView(windLabel);
        SeekBar windBar = new SeekBar(context);
        windBar.setMax(15);
        windBar.setProgress(10);
        windBar.setOnSeekBarChangeListener(new SimpleSeek(h) {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                windLabel.setText("风扇上限 " + (4000 + progress * 100) + " RPM");
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                h.draggingWind = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                h.draggingWind = false;
            }
        });
        expertCard.addView(windBar);
        h.windBar = windBar;
        styleSeekBar(windBar);
        TextView applyExpert = chip(context, "应用专家模式");
        applyExpert.setBackground(roundRect(COLOR_BLUE, 14f, 0f, 0));
        applyExpert.setTextColor(0xFFFFFFFF);
        applyExpert.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                h.client.applyExpert(h.targetBar.getProgress() + 1, 4000 + h.windBar.getProgress() * 100);
            }
        });
        expertCard.addView(applyExpert, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 42)));
        card.addView(expertCard);
        h.expertValueView = targetLabel;

        // Overclock / freeze
        card.addView(sectionLabel(context, "超频体验"));
        TextView freeze = chip(context, "开启超频体验");
        freeze.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                h.client.toggleFreeze();
            }
        });
        card.addView(freeze, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 42)));
        h.freezeButton = freeze;

        // LED
        card.addView(sectionLabel(context, "灯光"));
        LinearLayout ledTop = chipRow(context);
        TextView ledPower = chip(context, "灯光已关闭");
        ledPower.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                h.client.setLedPower(!h.state.ledEnabled);
            }
        });
        ledTop.addView(ledPower, chipParams());
        h.ledPowerButton = ledPower;
        card.addView(ledTop);

        HorizontalScrollView ledScroll = new HorizontalScrollView(context);
        ledScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout ledRow = chipRow(context);
        for (int i = 0; i < LED_CODES.length; i++) {
            final int code = LED_CODES[i];
            TextView chip = chip(context, LED_NAMES[i]);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    int brightness = 20 + h.brightnessBar.getProgress();
                    h.client.setLedEffect(code, brightness);
                }
            });
            ledRow.addView(chip, chipParams());
            h.ledChips[i] = chip;
        }
        ledScroll.addView(ledRow);
        card.addView(ledScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout brightnessRow = new LinearLayout(context);
        brightnessRow.setOrientation(LinearLayout.VERTICAL);
        brightnessRow.setPadding(0, dp(context, 8), 0, 0);
        TextView brightnessLabel = smallLabel(context, "亮度 80%");
        brightnessRow.addView(brightnessLabel);
        SeekBar brightnessBar = new SeekBar(context);
        brightnessBar.setMax(80);
        brightnessBar.setProgress(60);
        brightnessBar.setOnSeekBarChangeListener(new SimpleSeek(h) {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                brightnessLabel.setText("亮度 " + (20 + progress) + "%");
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                int brightness = 20 + seekBar.getProgress();
                int effect = h.state.ledMode != 0 ? h.state.ledMode : 0x0C;
                h.client.setLedEffect(effect, brightness);
            }
        });
        brightnessRow.addView(brightnessBar);
        card.addView(brightnessRow);
        h.brightnessValueView = brightnessLabel;
        h.brightnessBar = brightnessBar;
        styleSeekBar(brightnessBar);

        // Timer
        card.addView(sectionLabel(context, "定时关机"));
        LinearLayout timerRow = chipRow(context);
        for (int i = 0; i < TIMER_MINUTES.length; i++) {
            final int minutes = TIMER_MINUTES[i];
            TextView chip = chip(context, minutes + "分");
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    h.selectedMinutes = minutes;
                    refreshTimerChips(h);
                }
            });
            timerRow.addView(chip, chipParams());
            h.timerChips[i] = chip;
        }
        card.addView(timerRow);
        LinearLayout timerActions = chipRow(context);
        TextView repeat = chip(context, "仅本次");
        repeat.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                h.timerRepeat = !h.timerRepeat;
                refreshTimerChips(h);
            }
        });
        timerActions.addView(repeat, chipParams());
        h.timerRepeatButton = repeat;
        card.addView(timerActions);
        TextView timerEnable = chip(context, "开启定时关机");
        timerEnable.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (h.state.timedOn) {
                    h.client.setTimedShutdown(h.state.timedRepeat, false, 0);
                } else {
                    h.client.setTimedShutdown(h.timerRepeat, true, h.selectedMinutes);
                }
            }
        });
        card.addView(timerEnable, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 42)));
        h.timerEnableButton = timerEnable;

        // Connect / disconnect
        TextView connect = chip(context, "连接散热器");
        connect.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (h.state.isConnected()) {
                    h.client.disconnectImmediately();
                } else {
                    h.client.ensureConnected(h.context);
                }
            }
        });
        LinearLayout.LayoutParams connectLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 46));
        connectLp.topMargin = dp(context, 16);
        card.addView(connect, connectLp);
        h.connectButton = connect;

        overlay.addView(scroll);
        dialog.setContentView(overlay, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        dialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(android.content.DialogInterface d) {
                if (activeDialog == dialog) {
                    activeDialog = null;
                    activeHolder = null;
                    try {
                        client.setDialogVisible(false, context);
                    } catch (Throwable ignored) {
                    }
                }
            }
        });
        activeDialog = dialog;
        activeHolder = h;
        client.setDialogVisible(true, context);
        bind(h, client.getStateSnapshot());
        refreshTimerChips(h);
        try {
            dialog.show();
            Window shownWindow = dialog.getWindow();
            if (shownWindow != null) {
                shownWindow.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT);
            }
            overlay.requestApplyInsets();
        } catch (Throwable t) {
            activeDialog = null;
            activeHolder = null;
            try {
                client.setDialogVisible(false, context);
            } catch (Throwable ignored) {
            }
        }
    }

    private abstract static class SimpleSeek implements SeekBar.OnSeekBarChangeListener {
        SimpleSeek(Holder h) {
        }

        @Override
        public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
        }

        @Override
        public void onStartTrackingTouch(SeekBar seekBar) {
        }

        @Override
        public void onStopTrackingTouch(SeekBar seekBar) {
        }
    }

    public static void updateIfShowing(Context context, FusionState state) {
        if (activeDialog != null && activeDialog.isShowing() && activeHolder != null && state != null) {
            bind(activeHolder, state);
        }
    }

    public static void dismissAnimated() {
        dismissImmediate();
    }

    public static void dismissImmediate() {
        Holder h = activeHolder;
        Dialog dialog = activeDialog;
        activeHolder = null;
        activeDialog = null;
        if (dialog != null) {
            try {
                dialog.setOnDismissListener(null);
                dialog.dismiss();
            } catch (Throwable ignored) {
            }
        }
        if (h != null && h.client != null) {
            try {
                h.client.setDialogVisible(false, h.context);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void bind(Holder h, FusionState s) {
        h.state = s;
        String name = s.displayName != null && !s.displayName.isEmpty() ? s.displayName : "飞智散热器";
        h.titleView.setText(name);
        if (s.isConnected() && s.hasTelemetry) {
            h.subtitleView.setText("已连接");
            h.tempView.setText(String.format(Locale.US, "%.1f°C", s.coldTempC));
            h.metaView.setText(String.format(Locale.US, "%d RPM · %s", s.rpm, s.runModeLabel()));
        } else if (s.isConnected()) {
            h.subtitleView.setText("已连接");
            h.tempView.setText("—");
            h.metaView.setText("正在同步温度与转速...");
        } else if (s.isConnectingOrScanning()) {
            h.subtitleView.setText("正在连接...");
            h.tempView.setText("—");
            h.metaView.setText("正在连接散热器...");
        } else {
            h.subtitleView.setText("未连接");
            h.tempView.setText("—");
            h.metaView.setText("点击下方按钮连接散热器");
        }

        boolean connected = s.isConnected();
        for (int i = 0; i < h.smartChips.length; i++) {
            styleSegmentChip(h.smartChips[i],
                    connected && !s.freezeMode && s.runMode == 0 && s.smartPreset == i);
        }
        for (int i = 0; i < h.fixedChips.length; i++) {
            styleSegmentChip(h.fixedChips[i],
                    connected && !s.freezeMode && s.runMode == 1 && s.fixedPreset == i);
        }
        if (!h.draggingTarget && s.runMode == 3) {
            h.targetBar.setProgress(Math.max(0, Math.min(19, s.targetTemp - 1)));
        }
        if (!h.draggingWind && s.runMode == 3) {
            int wind = Math.max(4000, Math.min(5500, s.windLevel));
            h.windBar.setProgress((wind - 4000) / 100);
        }
        h.freezeButton.setText(s.freezeMode ? "退出超频体验" : "开启超频体验");
        styleChip(h.freezeButton, s.freezeMode);
        h.ledPowerButton.setText(s.ledEnabled ? "灯光已开启" : "灯光已关闭");
        styleChip(h.ledPowerButton, s.ledEnabled);
        for (int i = 0; i < h.ledChips.length; i++) {
            styleChip(h.ledChips[i], s.ledEnabled && s.ledMode == LED_CODES[i]);
        }
        if (s.timedOn) {
            h.timerRepeat = s.timedRepeat;
            h.timerEnableButton.setText("关闭定时关机（剩余 " + s.countdown + " 分钟）");
        } else {
            h.timerEnableButton.setText("开启定时关机（" + h.selectedMinutes + " 分钟）");
        }
        styleChip(h.timerEnableButton, s.timedOn);
        h.timerRepeatButton.setText(h.timerRepeat ? "重复" : "仅本次");
        styleChip(h.timerRepeatButton, h.timerRepeat);
        h.connectButton.setText(connected ? "断开连接"
                : (s.isConnectingOrScanning() ? "正在连接..." : "连接散热器"));
        styleChip(h.connectButton, connected);
    }

    private static void refreshTimerChips(Holder h) {
        for (int i = 0; i < h.timerChips.length; i++) {
            styleChip(h.timerChips[i], h.selectedMinutes == TIMER_MINUTES[i]);
        }
    }

    private static void styleChip(TextView view, boolean selected) {
        if (view == null) return;
        view.setBackground(roundRect(selected ? COLOR_BLUE : colorChip, 14f, 0f, 0));
        view.setTextColor(selected ? 0xFFFFFFFF : colorDim);
    }

    private static void styleSegmentChip(TextView view, boolean selected) {
        if (view == null) return;
        view.setBackground(roundRect(selected ? COLOR_BLUE : 0x00000000, 14f, 0f, 0));
        view.setTextColor(selected ? 0xFFFFFFFF : colorDim);
    }

    private static LinearLayout segmentGroup(Context context) {
        LinearLayout group = new LinearLayout(context);
        group.setOrientation(LinearLayout.HORIZONTAL);
        group.setPadding(dp(context, 3), dp(context, 3), dp(context, 3), dp(context, 3));
        group.setBackground(roundRect(colorChip, 18f, 0f, 0));
        return group;
    }

    private static TextView segmentChip(Context context, String text) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTextColor(colorDim);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(context, 8), dp(context, 8), dp(context, 8), dp(context, 8));
        return tv;
    }

    private static LinearLayout.LayoutParams segmentParams() {
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        lp.leftMargin = 2;
        lp.rightMargin = 2;
        return lp;
    }

    private static void styleSeekBar(SeekBar bar) {
        if (bar == null) return;
        bar.setProgressTintList(ColorStateList.valueOf(COLOR_BLUE));
        bar.setThumbTintList(ColorStateList.valueOf(COLOR_BLUE));
        bar.setProgressBackgroundTintList(
                ColorStateList.valueOf(darkTheme ? 0x33FFFFFF : 0xFFD6DBE3));
    }

    private static LinearLayout chipRow(Context context) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private static LinearLayout.LayoutParams chipParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = 8;
        lp.topMargin = 6;
        lp.bottomMargin = 6;
        return lp;
    }

    private static TextView chip(Context context, String text) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTextColor(colorDim);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(context, 14), dp(context, 9), dp(context, 14), dp(context, 9));
        tv.setBackground(roundRect(colorChip, 14f, 0f, 0));
        return tv;
    }

    private static TextView sectionLabel(Context context, String text) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTextColor(colorSection);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(context, 16);
        lp.bottomMargin = dp(context, 2);
        tv.setLayoutParams(lp);
        return tv;
    }

    private static TextView smallLabel(Context context, String text) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTextColor(colorSmall);
        tv.setPadding(0, dp(context, 6), 0, 0);
        return tv;
    }

    private static GradientDrawable roundRect(int color, float radiusDp, float strokeDp, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radiusDp * 3f);
        if (strokeDp > 0) d.setStroke((int) (strokeDp * 3f), strokeColor);
        return d;
    }

    private static GradientDrawable cardGradient(float radiusDp) {
        GradientDrawable d =
                new GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[] {colorCard, colorCardEnd});
        d.setCornerRadius(radiusDp * 3f);
        d.setStroke(3, colorStroke);
        return d;
    }

    private static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static void launchFlydigiApp(Context context) {
        try {
            Intent launch = new Intent();
            launch.setClassName("com.t0x5.thermal", "com.t0x5.thermal.MainActivity");
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(launch);
        } catch (Throwable t) {
            Toast.makeText(context, "无法打开定制温控T", Toast.LENGTH_SHORT).show();
        }
    }
}
