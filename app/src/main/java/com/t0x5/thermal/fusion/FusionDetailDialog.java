package com.t0x5.thermal.fusion;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * HyperOS 4 frosted-glass control panel for the Flydigi B8X inside the fusion device center.
 * Layout and material helpers are ported from Rainpomelo/b9x-fusion (MITNC-1.1) and adapted to
 * the app's B8X protocol through FusionBridgeClient.
 */
public final class FusionDetailDialog {
    private static final String TAG = "ThermalFusion";
    private static final int COLOR_BLUE = 0xFF2074FF;

    private static final String[] SMART_NAMES = {"静音", "标准", "极寒"};
    private static final String[] SMART_SUBS = {"噪音优先", "均衡", "散热优先"};
    private static final int[] SMART_GLYPHS = {
        FusionArtwork.GLYPH_SMART, FusionArtwork.GLYPH_FAN, FusionArtwork.GLYPH_SNOWFLAKE
    };
    private static final String[] FIXED_NAMES = {"节能", "强劲", "极强"};
    private static final String[] FIXED_SUBS = {"145 档", "155 档", "175 档"};
    private static final int[] FIXED_GLYPHS = {
        FusionArtwork.GLYPH_MANUAL, FusionArtwork.GLYPH_FAN, FusionArtwork.GLYPH_TURBO
    };
    private static final int[] LED_CODES = {0x0C, 0x03, 0x06, 0x05, 0x04, 0x0B, 0x10, 0x11};
    private static final String[] LED_NAMES = {
        "智能灯效", "流光", "渐变", "呼吸", "切换", "常亮", "多色旋转", "跳动"
    };
    private static final int[] TIMER_MINUTES = {15, 30, 60, 90, 120};

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static FrameLayout activeOverlay;
    private static Holder activeHolder;
    private static boolean isDismissing = false;
    private static Runnable pendingRemoveRunnable;

    private static final class Holder {
        Context context;
        ClassLoader hostCl;
        FusionBridgeClient client;
        ViewGroup hostRoot;
        FrameLayout overlay;
        View card;
        ScrollView scrollView;
        final List<View> materialViews = new ArrayList<>();

        TextView titleView;
        TextView subtitleView;
        View heroGlowView;
        ImageView heroImageView;
        View toggleBadgeView;
        ImageView toggleBadgeIcon;
        TextView toggleTitleView;
        TextView toggleHintView;

        SegmentedPill modePill;
        View smartSubWrap;
        SegmentedPill smartSubPill;
        View fixedSubWrap;
        SegmentedPill fixedSubPill;

        View expertCardView;
        CapsuleSlider targetSlider;
        CapsuleSlider windSlider;
        TextView targetValueView;
        TextView windValueView;
        boolean draggingTarget;
        boolean draggingWind;
        int targetValue = 10;
        int windValue = 5000;

        View overclockCardView;
        TextView overclockHintView;
        TextView overclockButton;

        SegmentedPill ledPill;

        TextView moreButton;
        View morePanel;
        boolean expanded;
        TextView[] ledChips = new TextView[LED_CODES.length];
        TextView brightnessValueView;
        CapsuleSlider brightnessSlider;
        boolean draggingBrightness;
        int brightness = 80;

        TextView[] timerChips = new TextView[TIMER_MINUTES.length];
        TextView timerRepeatButton;
        TextView timerEnableButton;
        int selectedMinutes = 60;
        boolean timerRepeat = false;
        TextView connectButton;
        FusionState state = new FusionState();
    }

    private FusionDetailDialog() {
    }

    public static boolean isShowing() {
        return activeOverlay != null && activeOverlay.isAttachedToWindow();
    }

    public static void show(final Context context, final FusionBridgeClient client) {
        if (!(context instanceof Activity) || client == null) return;
        final Activity activity = (Activity) context;
        final ViewGroup root = activity.findViewById(android.R.id.content);
        if (root == null) return;

        dismissImmediate();

        final ClassLoader hostCl = FusionCenterHook.getHostClassLoader();
        final Holder h = new Holder();
        h.context = context;
        h.hostCl = hostCl;
        h.client = client;
        h.hostRoot = root;

        FrameLayout overlay = new FrameLayout(context);
        overlay.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.setBackgroundColor(0x26000000);
        overlay.setClickable(true);
        overlay.setFocusableInTouchMode(true);
        overlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissAnimated();
            }
        });
        h.overlay = overlay;

        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        boolean isLandscape = dm.widthPixels > dm.heightPixels;
        int cardWidth = isLandscape
                ? Math.min(FusionArtwork.dp(context, 420), Math.round(dm.widthPixels * 0.56f))
                : Math.min(FusionArtwork.dp(context, 360), Math.round(dm.widthPixels * 0.89f));
        int safeHeight = dm.heightPixels - statusBarHeight(context) - navBarHeight(context)
                - FusionArtwork.dp(context, 24);
        int maxCardHeight = Math.max(FusionArtwork.dp(context, 300),
                Math.min(safeHeight, Math.round(dm.heightPixels * 0.86f)));

        final MaxHeightFrameLayout cardShell = new MaxHeightFrameLayout(context, maxCardHeight);
        cardShell.setClickable(true);
        h.card = cardShell;

        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        int padH = FusionArtwork.dp(context, isLandscape ? 20 : 22);
        int padTop = FusionArtwork.dp(context, isLandscape ? 16 : 22);
        int padBot = FusionArtwork.dp(context, isLandscape ? 16 : 20);
        card.setPadding(padH, padTop, padH, padBot);
        card.setClickable(true);

        // Header
        TextView titleTv = new TextView(context);
        titleTv.setText("Flydigi B8X");
        titleTv.setTextColor(0xF5FFFFFF);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        card.addView(titleTv);
        h.titleView = titleTv;

        TextView subTv = new TextView(context);
        subTv.setTextColor(0xB8FFFFFF);
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        subTv.setPadding(0, FusionArtwork.dp(context, 4), 0, 0);
        card.addView(subTv);
        h.subtitleView = subTv;

        // Hero render with radial ice glow
        FrameLayout heroFrame = new FrameLayout(context);
        int heroDp = isLandscape ? 100 : 148;
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(
                FusionArtwork.dp(context, heroDp), FusionArtwork.dp(context, heroDp));
        heroLp.gravity = Gravity.CENTER_HORIZONTAL;
        heroLp.topMargin = FusionArtwork.dp(context, isLandscape ? 4 : 12);
        heroLp.bottomMargin = FusionArtwork.dp(context, isLandscape ? 8 : 14);
        heroFrame.setLayoutParams(heroLp);

        View glowView = new View(context);
        glowView.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        heroFrame.addView(glowView);
        h.heroGlowView = glowView;

        ImageView heroIv = new ImageView(context);
        int heroPad = FusionArtwork.dp(context, 10);
        heroIv.setPadding(heroPad, heroPad, heroPad, heroPad);
        heroIv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        heroIv.setImageBitmap(FusionArtwork.getHeroBitmap(context));
        heroIv.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        heroFrame.addView(heroIv);
        h.heroImageView = heroIv;
        card.addView(heroFrame);

        // Main toggle capsule
        LinearLayout toggleCard = createSubCard(h, 62, 20f);
        toggleCard.setOrientation(LinearLayout.HORIZONTAL);
        toggleCard.setGravity(Gravity.CENTER_VERTICAL);
        int tp = FusionArtwork.dp(context, 16);
        toggleCard.setPadding(tp, 0, tp, 0);

        FrameLayout badgeWrap = new FrameLayout(context);
        int badgeSize = FusionArtwork.dp(context, 36);
        badgeWrap.setLayoutParams(new LinearLayout.LayoutParams(badgeSize, badgeSize));
        ImageView badgeIv = new ImageView(context);
        int iconPad = FusionArtwork.dp(context, 7);
        badgeIv.setPadding(iconPad, iconPad, iconPad, iconPad);
        badgeIv.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        badgeWrap.addView(badgeIv);
        h.toggleBadgeView = badgeWrap;
        h.toggleBadgeIcon = badgeIv;
        toggleCard.addView(badgeWrap);

        TextView toggleTitle = new TextView(context);
        toggleTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        toggleTitle.setTextColor(0xF5FFFFFF);
        LinearLayout.LayoutParams ttLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        ttLp.leftMargin = FusionArtwork.dp(context, 14);
        toggleTitle.setLayoutParams(ttLp);
        toggleCard.addView(toggleTitle);
        h.toggleTitleView = toggleTitle;

        TextView toggleHint = new TextView(context);
        toggleHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        toggleHint.setTextColor(0x99FFFFFF);
        toggleCard.addView(toggleHint);
        h.toggleHintView = toggleHint;

        toggleCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                FusionState s = h.client.getStateSnapshot();
                if (!s.isConnected()) {
                    h.client.ensureConnected(h.context);
                    Toast.makeText(h.context, "正在连接散热器...", Toast.LENGTH_SHORT).show();
                    return;
                }
                boolean oc = s.freezeMode || s.runMode == 2;
                h.client.setFreeze(!oc);
            }
        });
        card.addView(toggleCard);

        // Cooling mode segmented pill
        card.addView(createSectionLabel(context, "散热模式"));
        SegmentedPill modePill = new SegmentedPill(
                context, hostCl, h.materialViews,
                new String[]{"智能变频", "固定功率", "专家", "超频"},
                null,
                new int[]{
                        FusionArtwork.GLYPH_SMART, FusionArtwork.GLYPH_MANUAL,
                        FusionArtwork.GLYPH_THERMO, FusionArtwork.GLYPH_TURBO
                },
                new SegmentedPill.OnSelectListener() {
                    @Override
                    public void onSelected(int index) {
                        if (!ensureOnline(h)) return;
                        FusionState s = h.client.getStateSnapshot();
                        if (index == 0) {
                            h.client.applySmart(clamp(s.smartPreset, 0, 2));
                        } else if (index == 1) {
                            h.client.applyFixed(clamp(s.fixedPreset, 0, 2));
                        } else if (index == 2) {
                            h.client.applyExpert(clamp(h.targetValue, 1, 20),
                                    clamp(h.windValue, 4000, 5500));
                        } else {
                            h.client.setFreeze(!(s.freezeMode || s.runMode == 2));
                        }
                    }
                });
        card.addView(modePill);
        h.modePill = modePill;

        // Smart sub-mode pill
        LinearLayout smartSubWrap = new LinearLayout(context);
        smartSubWrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams sswLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sswLp.topMargin = FusionArtwork.dp(context, 10);
        smartSubWrap.setLayoutParams(sswLp);
        SegmentedPill smartSubPill = new SegmentedPill(
                context, hostCl, h.materialViews,
                SMART_NAMES, SMART_SUBS, SMART_GLYPHS,
                new SegmentedPill.OnSelectListener() {
                    @Override
                    public void onSelected(int index) {
                        if (!ensureOnline(h)) return;
                        h.client.applySmart(index);
                    }
                });
        smartSubWrap.addView(smartSubPill);
        card.addView(smartSubWrap);
        h.smartSubWrap = smartSubWrap;
        h.smartSubPill = smartSubPill;

        // Fixed sub-mode pill
        LinearLayout fixedSubWrap = new LinearLayout(context);
        fixedSubWrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams fswLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fswLp.topMargin = FusionArtwork.dp(context, 10);
        fixedSubWrap.setLayoutParams(fswLp);
        SegmentedPill fixedSubPill = new SegmentedPill(
                context, hostCl, h.materialViews,
                FIXED_NAMES, FIXED_SUBS, FIXED_GLYPHS,
                new SegmentedPill.OnSelectListener() {
                    @Override
                    public void onSelected(int index) {
                        if (!ensureOnline(h)) return;
                        h.client.applyFixed(index);
                    }
                });
        fixedSubWrap.addView(fixedSubPill);
        card.addView(fixedSubWrap);
        h.fixedSubWrap = fixedSubWrap;
        h.fixedSubPill = fixedSubPill;

        // Expert mode card with capsule sliders
        LinearLayout expertCard = createSubCard(h, ViewGroup.LayoutParams.WRAP_CONTENT, 20f);
        h.expertCardView = expertCard;
        expertCard.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ecLp = (LinearLayout.LayoutParams) expertCard.getLayoutParams();
        ecLp.topMargin = FusionArtwork.dp(context, 10);
        expertCard.setLayoutParams(ecLp);
        int epH = FusionArtwork.dp(context, 16);
        int epV = FusionArtwork.dp(context, 14);
        expertCard.setPadding(epH, epV, epH, epV);

        LinearLayout targetHeader = new LinearLayout(context);
        targetHeader.setOrientation(LinearLayout.HORIZONTAL);
        targetHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView targetLabel = new TextView(context);
        targetLabel.setText("目标温度");
        targetLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        targetLabel.setTextColor(0xE0FFFFFF);
        targetLabel.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        targetHeader.addView(targetLabel);
        TextView targetVal = new TextView(context);
        targetVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        targetVal.setTextColor(0x99FFFFFF);
        targetHeader.addView(targetVal);
        expertCard.addView(targetHeader);
        h.targetValueView = targetVal;

        final CapsuleSlider targetSlider = new CapsuleSlider(
                context, hostCl, h.materialViews, FusionArtwork.GLYPH_THERMO);
        LinearLayout.LayoutParams tslLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, FusionArtwork.dp(context, 34));
        tslLp.topMargin = FusionArtwork.dp(context, 10);
        targetSlider.setLayoutParams(tslLp);
        targetSlider.setListener(new CapsuleSlider.OnChangeListener() {
            @Override
            public void onRejectedTouch() {
                ensureOnline(h);
            }

            @Override
            public void onDragStart() {
                h.draggingTarget = true;
            }

            @Override
            public void onProgressChanged(int progress, boolean fromUser) {
                if (!fromUser) return;
                h.targetValue = 1 + Math.round(progress * 19 / 100f);
                h.targetValueView.setText(h.targetValue + "℃");
            }

            @Override
            public void onDragEnd(int progress) {
                h.draggingTarget = false;
                h.targetValue = 1 + Math.round(progress * 19 / 100f);
                if (ensureOnline(h)) {
                    h.client.applyExpert(h.targetValue, h.windValue);
                }
            }
        });
        expertCard.addView(targetSlider);
        h.targetSlider = targetSlider;

        LinearLayout windHeader = new LinearLayout(context);
        windHeader.setOrientation(LinearLayout.HORIZONTAL);
        windHeader.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams whLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        whLp.topMargin = FusionArtwork.dp(context, 8);
        windHeader.setLayoutParams(whLp);
        TextView windLabel = new TextView(context);
        windLabel.setText("风扇上限");
        windLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        windLabel.setTextColor(0xE0FFFFFF);
        windLabel.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        windHeader.addView(windLabel);
        TextView windVal = new TextView(context);
        windVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        windVal.setTextColor(0x99FFFFFF);
        windHeader.addView(windVal);
        expertCard.addView(windHeader);
        h.windValueView = windVal;

        final CapsuleSlider windSlider = new CapsuleSlider(
                context, hostCl, h.materialViews, FusionArtwork.GLYPH_FAN);
        LinearLayout.LayoutParams wslLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, FusionArtwork.dp(context, 34));
        wslLp.topMargin = FusionArtwork.dp(context, 10);
        windSlider.setLayoutParams(wslLp);
        windSlider.setListener(new CapsuleSlider.OnChangeListener() {
            @Override
            public void onRejectedTouch() {
                ensureOnline(h);
            }

            @Override
            public void onDragStart() {
                h.draggingWind = true;
            }

            @Override
            public void onProgressChanged(int progress, boolean fromUser) {
                if (!fromUser) return;
                h.windValue = 4000 + Math.round(progress * 15 / 100f) * 100;
                h.windValueView.setText(h.windValue + " RPM");
            }

            @Override
            public void onDragEnd(int progress) {
                h.draggingWind = false;
                h.windValue = 4000 + Math.round(progress * 15 / 100f) * 100;
                if (ensureOnline(h)) {
                    h.client.applyExpert(h.targetValue, h.windValue);
                }
            }
        });
        expertCard.addView(windSlider);
        h.windSlider = windSlider;
        card.addView(expertCard);

        // Overclock card
        LinearLayout overclockCard = createSubCard(h, ViewGroup.LayoutParams.WRAP_CONTENT, 20f);
        h.overclockCardView = overclockCard;
        overclockCard.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ocLp = (LinearLayout.LayoutParams) overclockCard.getLayoutParams();
        ocLp.topMargin = FusionArtwork.dp(context, 10);
        overclockCard.setLayoutParams(ocLp);
        overclockCard.setPadding(epH, epV, epH, epV);

        TextView ocTitle = new TextView(context);
        ocTitle.setText("超频体验");
        ocTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        ocTitle.setTextColor(0xE0FFFFFF);
        overclockCard.addView(ocTitle);
        TextView ocHint = new TextView(context);
        ocHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        ocHint.setTextColor(0x99FFFFFF);
        ocHint.setPadding(0, FusionArtwork.dp(context, 3), 0, FusionArtwork.dp(context, 10));
        overclockCard.addView(ocHint);
        h.overclockHintView = ocHint;
        TextView ocButton = new TextView(context);
        ocButton.setText("开始超频体验");
        ocButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        ocButton.setTextColor(0xFFFFFFFF);
        ocButton.setGravity(Gravity.CENTER);
        ocButton.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        ocButton.setBackground(roundRect(COLOR_BLUE, 16f));
        ocButton.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, FusionArtwork.dp(context, 42)));
        ocButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!ensureOnline(h)) return;
                FusionState s = h.client.getStateSnapshot();
                boolean oc = s.freezeMode || s.runMode == 2;
                h.client.setFreeze(!oc);
            }
        });
        overclockCard.addView(ocButton);
        h.overclockButton = ocButton;
        card.addView(overclockCard);

        // RGB pill
        card.addView(createSectionLabel(context, "RGB 灯效"));
        SegmentedPill ledPill = new SegmentedPill(
                context, hostCl, h.materialViews,
                new String[]{"流光", "常亮", "关闭"},
                null,
                new int[]{
                        FusionArtwork.GLYPH_LED_FLOW, FusionArtwork.GLYPH_LED_SOLID,
                        FusionArtwork.GLYPH_LED_OFF
                },
                new SegmentedPill.OnSelectListener() {
                    @Override
                    public void onSelected(int index) {
                        if (!ensureOnline(h)) return;
                        if (index == 0) {
                            h.client.setLedPower(true);
                            h.client.setLedEffect(0x03, h.brightness);
                        } else if (index == 1) {
                            h.client.setLedPower(true);
                            h.client.setLedEffect(0x0B, h.brightness);
                        } else {
                            h.client.setLedPower(false);
                        }
                    }
                });
        card.addView(ledPill);
        h.ledPill = ledPill;

        // More settings toggle button
        TextView moreBtn = new TextView(context);
        moreBtn.setText("更多设置");
        moreBtn.setTextColor(0xF5FFFFFF);
        moreBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        moreBtn.setGravity(Gravity.CENTER);
        moreBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LinearLayout.LayoutParams mbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, FusionArtwork.dp(context, 50));
        mbLp.topMargin = FusionArtwork.dp(context, 16);
        moreBtn.setLayoutParams(mbLp);
        applyPanelMaterial(hostCl, context, moreBtn, 1, 25f, 0x2EFFFFFF, h.materialViews);
        moreBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                h.expanded = !h.expanded;
                h.morePanel.setVisibility(h.expanded ? View.VISIBLE : View.GONE);
                h.moreButton.setText(h.expanded ? "收起设置" : "更多设置");
                if (h.expanded && h.scrollView != null) {
                    h.scrollView.post(new Runnable() {
                        @Override
                        public void run() {
                            if (h.scrollView.getChildCount() > 0) {
                                h.scrollView.smoothScrollTo(0,
                                        h.scrollView.getChildAt(0).getHeight());
                            }
                        }
                    });
                }
            }
        });
        card.addView(moreBtn);
        h.moreButton = moreBtn;

        // Expanded settings panel
        LinearLayout morePanel = new LinearLayout(context);
        morePanel.setOrientation(LinearLayout.VERTICAL);
        morePanel.setVisibility(View.GONE);
        h.morePanel = morePanel;

        morePanel.addView(createSectionLabel(context, "全部灯效"));
        HorizontalScrollView ledScroll = new HorizontalScrollView(context);
        ledScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout ledRow = new LinearLayout(context);
        ledRow.setOrientation(LinearLayout.HORIZONTAL);
        ledRow.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < LED_CODES.length; i++) {
            final int code = LED_CODES[i];
            TextView ledChip = createChip(context, LED_NAMES[i]);
            ledChip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!ensureOnline(h)) return;
                    h.client.setLedPower(true);
                    h.client.setLedEffect(code, h.brightness);
                }
            });
            LinearLayout.LayoutParams lp = chipParams(context);
            ledRow.addView(ledChip, lp);
            h.ledChips[i] = ledChip;
        }
        ledScroll.addView(ledRow);
        morePanel.addView(ledScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout brightnessWrap = new LinearLayout(context);
        brightnessWrap.setOrientation(LinearLayout.VERTICAL);
        brightnessWrap.setPadding(0, FusionArtwork.dp(context, 8), 0, 0);
        LinearLayout brightnessHeader = new LinearLayout(context);
        brightnessHeader.setOrientation(LinearLayout.HORIZONTAL);
        brightnessHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView brightnessLabel = new TextView(context);
        brightnessLabel.setText("亮度");
        brightnessLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        brightnessLabel.setTextColor(0xE0FFFFFF);
        brightnessLabel.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        brightnessHeader.addView(brightnessLabel);
        TextView brightnessVal = new TextView(context);
        brightnessVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        brightnessVal.setTextColor(0x99FFFFFF);
        brightnessHeader.addView(brightnessVal);
        brightnessWrap.addView(brightnessHeader);
        h.brightnessValueView = brightnessVal;

        final CapsuleSlider brightnessSlider = new CapsuleSlider(
                context, hostCl, h.materialViews, FusionArtwork.GLYPH_LED_SOLID);
        LinearLayout.LayoutParams bslLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, FusionArtwork.dp(context, 34));
        bslLp.topMargin = FusionArtwork.dp(context, 10);
        brightnessSlider.setLayoutParams(bslLp);
        brightnessSlider.setListener(new CapsuleSlider.OnChangeListener() {
            @Override
            public void onRejectedTouch() {
                ensureOnline(h);
            }

            @Override
            public void onDragStart() {
                h.draggingBrightness = true;
            }

            @Override
            public void onProgressChanged(int progress, boolean fromUser) {
                if (!fromUser) return;
                h.brightness = 20 + Math.round(progress * 80 / 100f);
                h.brightnessValueView.setText(h.brightness + "%");
            }

            @Override
            public void onDragEnd(int progress) {
                h.draggingBrightness = false;
                h.brightness = 20 + Math.round(progress * 80 / 100f);
                if (!ensureOnline(h)) return;
                FusionState s = h.client.getStateSnapshot();
                int effect = s.ledMode != 0 ? s.ledMode : 0x03;
                h.client.setLedPower(true);
                h.client.setLedEffect(effect, h.brightness);
            }
        });
        brightnessWrap.addView(brightnessSlider);
        h.brightnessSlider = brightnessSlider;
        morePanel.addView(brightnessWrap);

        morePanel.addView(createSectionLabel(context, "定时关机"));
        LinearLayout timerRow = new LinearLayout(context);
        timerRow.setOrientation(LinearLayout.HORIZONTAL);
        timerRow.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < TIMER_MINUTES.length; i++) {
            final int minutes = TIMER_MINUTES[i];
            TextView timerChip = createChip(context, minutes + "分");
            timerChip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    h.selectedMinutes = minutes;
                    refreshTimerChips(h);
                }
            });
            timerRow.addView(timerChip, chipParams(context));
            h.timerChips[i] = timerChip;
        }
        morePanel.addView(timerRow);

        LinearLayout timerActions = new LinearLayout(context);
        timerActions.setOrientation(LinearLayout.HORIZONTAL);
        timerActions.setGravity(Gravity.CENTER_VERTICAL);
        TextView repeat = createChip(context, "仅本次");
        repeat.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                h.timerRepeat = !h.timerRepeat;
                refreshTimerChips(h);
            }
        });
        timerActions.addView(repeat, chipParams(context));
        h.timerRepeatButton = repeat;
        morePanel.addView(timerActions);

        TextView timerEnable = createChip(context, "开启定时关机");
        LinearLayout.LayoutParams teLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, FusionArtwork.dp(context, 42));
        teLp.topMargin = FusionArtwork.dp(context, 6);
        timerEnable.setLayoutParams(teLp);
        timerEnable.setGravity(Gravity.CENTER);
        timerEnable.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!ensureOnline(h)) return;
                if (h.state.timedOn) {
                    h.client.setTimedShutdown(h.state.timedRepeat, false, 0);
                } else {
                    h.client.setTimedShutdown(h.timerRepeat, true, h.selectedMinutes);
                }
            }
        });
        morePanel.addView(timerEnable);
        h.timerEnableButton = timerEnable;

        morePanel.addView(createSectionLabel(context, "连接"));
        TextView connect = createChip(context, "连接散热器");
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, FusionArtwork.dp(context, 44));
        cLp.topMargin = FusionArtwork.dp(context, 6);
        connect.setLayoutParams(cLp);
        connect.setGravity(Gravity.CENTER);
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
        morePanel.addView(connect);
        h.connectButton = connect;

        TextView openApp = createChip(context, "打开定制温控T");
        LinearLayout.LayoutParams oaLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, FusionArtwork.dp(context, 44));
        oaLp.topMargin = FusionArtwork.dp(context, 8);
        oaLp.bottomMargin = FusionArtwork.dp(context, 2);
        openApp.setLayoutParams(oaLp);
        openApp.setGravity(Gravity.CENTER);
        openApp.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                launchFlydigiApp(h.context);
            }
        });
        morePanel.addView(openApp);

        card.addView(morePanel);

        applyMainCardMaterial(hostCl, context, cardShell, 34f, h.materialViews);

        ScrollView scrollView = new ScrollView(context);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        scrollView.setFillViewport(false);
        scrollView.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        cardShell.addView(scrollView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        h.scrollView = scrollView;

        overlay.setPadding(0, statusBarHeight(context), 0, navBarHeight(context));
        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                cardWidth, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        overlay.addView(cardShell, cardLp);

        activeOverlay = overlay;
        activeHolder = h;
        isDismissing = false;

        root.addView(overlay);
        overlay.requestFocus();

        client.setDialogVisible(true, context);
        bind(context, h, client.getStateSnapshot());
        refreshTimerChips(h);
        invokeViewTreeFade(true);
        playShowAnimation(hostCl, cardShell);
    }

    public static void updateIfShowing(Context context, FusionState state) {
        if (isShowing() && activeHolder != null && state != null) {
            bind(activeHolder.context, activeHolder, state);
        }
    }

    public static void dismissAnimated() {
        if (activeOverlay == null || isDismissing) return;
        isDismissing = true;
        final Holder h = activeHolder;
        if (h == null) {
            dismissImmediate();
            return;
        }
        invokeViewTreeFade(false);
        playHideAnimation(h.hostCl, h.card);
        if (pendingRemoveRunnable != null) {
            MAIN.removeCallbacks(pendingRemoveRunnable);
        }
        pendingRemoveRunnable = new Runnable() {
            @Override
            public void run() {
                finishDetach(h);
            }
        };
        MAIN.postDelayed(pendingRemoveRunnable, 220L);
    }

    public static void dismissImmediate() {
        if (pendingRemoveRunnable != null) {
            MAIN.removeCallbacks(pendingRemoveRunnable);
            pendingRemoveRunnable = null;
        }
        Holder h = activeHolder;
        if (h != null) {
            if (!isDismissing) {
                invokeViewTreeFade(false);
            }
            finishDetach(h);
        } else if (activeOverlay != null) {
            ViewGroup parent = (ViewGroup) activeOverlay.getParent();
            if (parent != null) parent.removeView(activeOverlay);
            activeOverlay = null;
        }
        isDismissing = false;
    }

    private static void finishDetach(Holder h) {
        pendingRemoveRunnable = null;
        if (h.hostCl != null) {
            for (View v : h.materialViews) {
                clearMaterial(h.hostCl, v);
            }
        }
        h.materialViews.clear();
        try {
            if (h.overlay != null && h.overlay.getParent() instanceof ViewGroup) {
                ((ViewGroup) h.overlay.getParent()).removeView(h.overlay);
            }
        } catch (Throwable ignored) {
        }
        if (activeHolder == h) {
            activeHolder = null;
            activeOverlay = null;
        }
        isDismissing = false;
        if (h.client != null) {
            try {
                h.client.setDialogVisible(false, h.context);
            } catch (Throwable ignored) {
            }
        }
    }

    // ---- Binding ----

    private static void bind(Context ctx, Holder h, FusionState s) {
        if (s == null) return;
        h.state = s;
        String name = s.displayName != null && !s.displayName.isEmpty()
                ? s.displayName : "Flydigi B8X";
        h.titleView.setText(name);
        boolean connected = s.isConnected();
        boolean oc = s.freezeMode || s.runMode == 2;
        boolean coolingOn = s.isCoolingOn();

        if (connected && s.hasTelemetry) {
            h.subtitleView.setText(String.format(Locale.US, "❄ %.1f°C   ·   %d RPM   ·   %s",
                    s.coldTempC, s.rpm, s.runModeLabel()));
        } else if (connected) {
            h.subtitleView.setText("已连接 · 正在同步温度与转速...");
        } else if (s.isConnectingOrScanning()) {
            h.subtitleView.setText("正在连接飞智 B8X...");
        } else {
            h.subtitleView.setText("未连接 · 点击开关自动连接");
        }

        boolean active = connected && (oc || coolingOn);
        h.heroGlowView.setBackground(FusionArtwork.createHeroGlowDrawable(active));
        h.heroImageView.setAlpha(connected ? (active ? 1.0f : 0.72f) : 0.52f);

        h.toggleBadgeView.setBackground(FusionArtwork.createCardToggleBackground(oc));
        h.toggleBadgeIcon.setImageDrawable(FusionArtwork.createGlyphDrawable(
                oc ? FusionArtwork.GLYPH_SNOWFLAKE : FusionArtwork.GLYPH_POWER, 0xFFFFFFFF));
        if (!connected) {
            h.toggleTitleView.setText(s.isConnectingOrScanning() ? "正在连接 B8X..." : "连接散热器");
            h.toggleHintView.setText("BLE 直连");
        } else if (oc) {
            h.toggleTitleView.setText("超频体验中");
            h.toggleHintView.setText(s.hotTempC != 0 ? ("热端 " + s.hotTempC + "°C") : "运行中");
        } else {
            h.toggleTitleView.setText("开启超频体验");
            h.toggleHintView.setText(s.hotTempC != 0 ? ("热端 " + s.hotTempC + "°C") : "30W 满血输出");
        }

        int modeIdx = -1;
        if (connected) {
            if (oc) modeIdx = 3;
            else if (s.runMode == 1) modeIdx = 1;
            else if (s.runMode == 3) modeIdx = 2;
            else modeIdx = 0;
        }
        h.modePill.setSelectedIndex(modeIdx);

        boolean showSmart = connected && !oc && s.runMode == 0;
        h.smartSubWrap.setVisibility(showSmart ? View.VISIBLE : View.GONE);
        h.smartSubPill.setSelectedIndex(showSmart ? clamp(s.smartPreset, 0, 2) : -1);

        boolean showFixed = connected && !oc && s.runMode == 1;
        h.fixedSubWrap.setVisibility(showFixed ? View.VISIBLE : View.GONE);
        h.fixedSubPill.setSelectedIndex(showFixed ? clamp(s.fixedPreset, 0, 2) : -1);

        boolean showExpert = connected && !oc && s.runMode == 3;
        h.expertCardView.setVisibility(showExpert ? View.VISIBLE : View.GONE);
        if (showExpert) {
            if (!h.draggingTarget) {
                h.targetValue = clamp(s.targetTemp, 1, 20);
                h.targetSlider.setProgress(Math.round((h.targetValue - 1) * 100f / 19f));
            }
            if (!h.draggingWind) {
                h.windValue = clamp(s.windLevel, 4000, 5500);
                h.windSlider.setProgress(Math.round((h.windValue - 4000) * 100f / 1500f));
            }
            h.targetValueView.setText(h.targetValue + "℃");
            h.windValueView.setText(h.windValue + " RPM");
        }

        boolean showOverclock = connected && (oc || s.runMode == 2);
        h.overclockCardView.setVisibility(showOverclock ? View.VISIBLE : View.GONE);
        if (showOverclock) {
            h.overclockHintView.setText(oc
                    ? "30W 满血输出中，点击退出超频"
                    : (s.powerTier == 2 ? "30W 供电已就绪" : "需要 30W 供电才能开启超频"));
            h.overclockButton.setText(oc ? "退出超频体验" : "开始超频体验");
        }

        int ledIdx = -1;
        if (connected) {
            if (!s.ledEnabled) ledIdx = 2;
            else if (s.ledMode == 0x0B) ledIdx = 1;
            else ledIdx = 0;
        }
        h.ledPill.setSelectedIndex(ledIdx);

        for (int i = 0; i < h.ledChips.length; i++) {
            styleChip(h.ledChips[i], s.ledEnabled && s.ledMode == LED_CODES[i]);
        }
        if (!h.draggingBrightness) {
            h.brightnessSlider.setProgress(Math.round((h.brightness - 20) * 100f / 80f));
        }
        h.brightnessValueView.setText(h.brightness + "%");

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
        refreshTimerChips(h);
    }

    private static boolean ensureOnline(Holder h) {
        FusionState s = h.client.getStateSnapshot();
        if (!s.isConnected()) {
            h.client.ensureConnected(h.context);
            Toast.makeText(h.context, "正在连接散热器...", Toast.LENGTH_SHORT).show();
            return false;
        }
        return true;
    }

    private static void refreshTimerChips(Holder h) {
        for (int i = 0; i < h.timerChips.length; i++) {
            styleChip(h.timerChips[i], h.selectedMinutes == TIMER_MINUTES[i]);
        }
    }

    private static void styleChip(TextView view, boolean selected) {
        if (view == null) return;
        view.setBackground(roundRect(selected ? COLOR_BLUE : 0x24FFFFFF, 14f));
        view.setTextColor(selected ? 0xFFFFFFFF : 0xB8FFFFFF);
    }

    // ---- Widgets & helpers ----

    private static LinearLayout createSubCard(Holder h, int heightDp, float radiusDp) {
        LinearLayout ll = new LinearLayout(h.context);
        int hPx = heightDp > 0 ? FusionArtwork.dp(h.context, heightDp) : heightDp;
        ll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, hPx));
        applyPanelMaterial(h.hostCl, h.context, ll, 2, radiusDp, 0x4615191F, h.materialViews);
        return ll;
    }

    private static TextView createSectionLabel(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTextColor(0x99FFFFFF);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = FusionArtwork.dp(ctx, 13);
        lp.bottomMargin = FusionArtwork.dp(ctx, 7);
        lp.leftMargin = FusionArtwork.dp(ctx, 4);
        tv.setLayoutParams(lp);
        return tv;
    }

    private static LinearLayout.LayoutParams chipParams(Context ctx) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = FusionArtwork.dp(ctx, 8);
        lp.topMargin = FusionArtwork.dp(ctx, 4);
        lp.bottomMargin = FusionArtwork.dp(ctx, 4);
        return lp;
    }

    private static TextView createChip(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTextColor(0xB8FFFFFF);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(FusionArtwork.dp(ctx, 14), FusionArtwork.dp(ctx, 9),
                FusionArtwork.dp(ctx, 14), FusionArtwork.dp(ctx, 9));
        tv.setBackground(roundRect(0x24FFFFFF, 14f));
        return tv;
    }

    private static GradientDrawable roundRect(int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        float density = android.content.res.Resources.getSystem().getDisplayMetrics().density;
        d.setCornerRadius(radiusDp * density);
        return d;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static int statusBarHeight(Context ctx) {
        int id = ctx.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? ctx.getResources().getDimensionPixelSize(id) : FusionArtwork.dp(ctx, 32);
    }

    private static int navBarHeight(Context ctx) {
        int id = ctx.getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        return id > 0 ? ctx.getResources().getDimensionPixelSize(id) : FusionArtwork.dp(ctx, 24);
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

    // ---- Native CirculateWorld helpers (MaterialUtils, BlurUtils, ViewTreeFade, Folme) ----

    private static volatile Class<?> cachedViewTreeClass;
    private static volatile Method cachedViewTreeHide;
    private static volatile Method cachedViewTreeShow;
    private static volatile Class<?> cachedBlurUtilsClass;
    private static volatile Method cachedBlurRadiusMethod;
    private static volatile Class<?> cachedMatUtilsClass;
    private static volatile Method cachedMatApplyPanelMethod;
    private static volatile Method cachedMatClearMethod;
    private static volatile List<Method> cachedMatBoolViewMethods;

    private static final Comparator<Method> METHOD_NAME_CMP = new Comparator<Method>() {
        @Override
        public int compare(Method a, Method b) {
            return a.getName().compareTo(b.getName());
        }
    };

    private static void invokeViewTreeFade(boolean hide) {
        Object tObj = FusionCenterHook.getViewTreeRoot();
        if (tObj == null) return;
        try {
            Class<?> cls = tObj.getClass();
            if (cachedViewTreeClass != cls) {
                List<Method> voidMethods = new ArrayList<>();
                for (Method m : cls.getDeclaredMethods()) {
                    if (Modifier.isPublic(m.getModifiers())
                            && !Modifier.isStatic(m.getModifiers())
                            && m.getReturnType() == void.class
                            && m.getParameterCount() == 0) {
                        voidMethods.add(m);
                    }
                }
                voidMethods.sort(METHOD_NAME_CMP);
                cachedViewTreeHide = voidMethods.size() >= 1 ? voidMethods.get(0) : null;
                cachedViewTreeShow = voidMethods.size() >= 2 ? voidMethods.get(1) : null;
                cachedViewTreeClass = cls;
            }
            Method target = hide ? cachedViewTreeHide : cachedViewTreeShow;
            if (target != null) target.invoke(tObj);
        } catch (Throwable tr) {
            Log.w(TAG, "viewTreeFade(" + hide + ") failed: " + tr.getMessage());
        }
    }

    private static Class<?> ensureMaterialUtils(ClassLoader hostCl) throws ClassNotFoundException {
        Class<?> matUtils = Class.forName("com.milink.util.MaterialUtils", false, hostCl);
        if (cachedMatUtilsClass != matUtils) {
            List<Method> viewIntMethods = new ArrayList<>();
            List<Method> viewVoidMethods = new ArrayList<>();
            List<Method> boolViewMethods = new ArrayList<>();
            for (Method m : matUtils.getDeclaredMethods()) {
                if (!Modifier.isStatic(m.getModifiers())) continue;
                Class<?>[] pt = m.getParameterTypes();
                if (m.getReturnType() == void.class && pt.length == 2 && pt[0] == View.class
                        && pt[1] == int.class && Modifier.isPublic(m.getModifiers())) {
                    viewIntMethods.add(m);
                } else if (m.getReturnType() == void.class && pt.length == 1 && pt[0] == View.class
                        && Modifier.isPublic(m.getModifiers())) {
                    viewVoidMethods.add(m);
                } else if (m.getReturnType() == boolean.class && pt.length == 1 && pt[0] == View.class) {
                    m.setAccessible(true);
                    boolViewMethods.add(m);
                }
            }
            viewIntMethods.sort(METHOD_NAME_CMP);
            viewVoidMethods.sort(METHOD_NAME_CMP);
            Method panelMethod = viewIntMethods.size() >= 2 ? viewIntMethods.get(1) : null;
            Method clearMethod = null;
            if (panelMethod != null) {
                String pName = panelMethod.getName();
                for (Method m : viewVoidMethods) {
                    if (m.getName().compareTo(pName) > 0) {
                        clearMethod = m;
                        break;
                    }
                }
            }
            cachedMatApplyPanelMethod = panelMethod;
            cachedMatClearMethod = clearMethod;
            cachedMatBoolViewMethods = boolViewMethods;
            cachedMatUtilsClass = matUtils;
        }
        return matUtils;
    }

    private static boolean isMaterialSupported(ClassLoader hostCl, View view) {
        if (hostCl == null || view == null) return false;
        try {
            ensureMaterialUtils(hostCl);
            List<Method> checks = cachedMatBoolViewMethods;
            if (checks == null) return false;
            for (Method m : checks) {
                if (!Modifier.isPublic(m.getModifiers())) continue;
                try {
                    if (Boolean.TRUE.equals(m.invoke(null, view))) return true;
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void setRoundOutline(View view, final float radiusPx) {
        view.setClipToOutline(true);
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline outline) {
                outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radiusPx);
            }
        });
    }

    private static void applyMainCardMaterial(ClassLoader hostCl, Context ctx, View card,
                                              float cornerDp, List<View> tracked) {
        float radiusPx = FusionArtwork.dp(ctx, cornerDp);
        setRoundOutline(card, radiusPx);

        GradientDrawable fallback = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xB0323943, 0xAE20262E});
        fallback.setCornerRadius(radiusPx);
        fallback.setStroke(Math.max(1, FusionArtwork.dp(ctx, 0.8f)), 0x38FFFFFF);
        card.setBackground(fallback);

        if (hostCl == null) return;
        try {
            Class<?> blurUtils = Class.forName("com.miui.circulate.world.utils.BlurUtils", false, hostCl);
            if (cachedBlurUtilsClass != blurUtils) {
                Method resolved = null;
                for (Method m : blurUtils.getDeclaredMethods()) {
                    if (Modifier.isPublic(m.getModifiers()) && Modifier.isStatic(m.getModifiers())
                            && m.getReturnType() == void.class
                            && Arrays.equals(m.getParameterTypes(),
                                    new Class<?>[]{Context.class, View.class, float.class})) {
                        resolved = m;
                        break;
                    }
                }
                cachedBlurRadiusMethod = resolved;
                cachedBlurUtilsClass = blurUtils;
            }
            if (cachedBlurRadiusMethod != null) {
                cachedBlurRadiusMethod.invoke(null, ctx, card, 110.0f);
            }
        } catch (Throwable tr) {
            Log.w(TAG, "BlurUtils blur skipped: " + tr.getMessage());
        }
        try {
            if (isMaterialSupported(hostCl, card) && cachedMatApplyPanelMethod != null) {
                cachedMatApplyPanelMethod.invoke(null, card, 0);
                tracked.add(card);
            }
        } catch (Throwable tr) {
            Log.w(TAG, "MaterialUtils panel(0) skipped: " + tr.getMessage());
        }
    }

    private static void applyPanelMaterial(ClassLoader hostCl, Context ctx, View view, int panelType,
                                           float cornerDp, int fallbackColor, List<View> tracked) {
        float radiusPx = FusionArtwork.dp(ctx, cornerDp);
        setRoundOutline(view, radiusPx);

        GradientDrawable fallback = new GradientDrawable();
        fallback.setColor(fallbackColor);
        fallback.setCornerRadius(radiusPx);
        view.setBackground(fallback);

        if (hostCl == null) return;
        try {
            if (!isMaterialSupported(hostCl, view) || cachedMatApplyPanelMethod == null) return;
            cachedMatApplyPanelMethod.invoke(null, view, panelType);
            if (!tracked.contains(view)) tracked.add(view);
            Drawable bg = view.getBackground();
            if (bg instanceof GradientDrawable) {
                ((GradientDrawable) bg).setCornerRadius(radiusPx);
            }
        } catch (Throwable tr) {
            Log.w(TAG, "MaterialUtils panel(" + panelType + ") failed: " + tr.getMessage());
        }
    }

    private static int getMaterialStyle(ClassLoader hostCl, Context ctx) {
        if (ctx == null) return -1;
        try {
            return Settings.Secure.getInt(ctx.getContentResolver(), "material_style", -1);
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private static void clearMaterial(ClassLoader hostCl, View view) {
        if (hostCl == null || view == null) return;
        try {
            ensureMaterialUtils(hostCl);
            if (cachedMatClearMethod != null) cachedMatClearMethod.invoke(null, view);
        } catch (Throwable ignored) {
        }
    }

    private static void playShowAnimation(ClassLoader hostCl, View card) {
        card.setAlpha(0.0f);
        card.setScaleX(0.8f);
        card.setScaleY(0.8f);
        if (hostCl != null && runFolmeFromTo(hostCl, card, 0.0f, 0.8f, 1.0f, 1.0f, 0.8f, 0.35f)) {
            return;
        }
        card.animate()
                .alpha(1.0f)
                .scaleX(1.0f)
                .scaleY(1.0f)
                .setDuration(260L)
                .setInterpolator(new DecelerateInterpolator(1.6f))
                .start();
    }

    private static void playHideAnimation(ClassLoader hostCl, View card) {
        if (card == null) return;
        if (hostCl != null && runFolmeTo(hostCl, card, 0.0f, 0.8f, 0.95f, 0.15f)) return;
        card.animate()
                .alpha(0.0f)
                .scaleX(0.8f)
                .scaleY(0.8f)
                .setDuration(190L)
                .setInterpolator(new DecelerateInterpolator(1.2f))
                .start();
    }

    private static boolean runFolmeFromTo(ClassLoader hostCl, View target,
                                          float fromAlpha, float fromScale,
                                          float toAlpha, float toScale,
                                          float damping, float response) {
        try {
            Class<?> folmeCls = Class.forName("miuix.animation.Folme", false, hostCl);
            Class<?> animStateCls = Class.forName("miuix.animation.controller.AnimState", false, hostCl);
            Class<?> animCfgCls = Class.forName("miuix.animation.base.AnimConfig", false, hostCl);

            Object from = animStateCls.getConstructor().newInstance();
            Method addStrFloat = animStateCls.getMethod("add", String.class, float.class);
            addStrFloat.invoke(from, "alpha", fromAlpha);
            addStrFloat.invoke(from, "scaleX", fromScale);
            addStrFloat.invoke(from, "scaleY", fromScale);

            Object to = animStateCls.getConstructor().newInstance();
            addStrFloat.invoke(to, "alpha", toAlpha);
            addStrFloat.invoke(to, "scaleX", toScale);
            addStrFloat.invoke(to, "scaleY", toScale);

            Object cfg = animCfgCls.getConstructor().newInstance();
            animCfgCls.getMethod("setEase", int.class, float[].class)
                    .invoke(cfg, -2, new float[]{damping, response});

            Object cfgArr = Array.newInstance(animCfgCls, 1);
            Array.set(cfgArr, 0, cfg);

            Object folme = folmeCls.getMethod("use", View.class).invoke(null, target);
            folme.getClass().getMethod("fromTo", Object.class, Object.class, cfgArr.getClass())
                    .invoke(folme, from, to, cfgArr);
            return true;
        } catch (Throwable tr) {
            Log.w(TAG, "Folme show fallback: " + tr.getMessage());
            return false;
        }
    }

    private static boolean runFolmeTo(ClassLoader hostCl, View target,
                                      float toAlpha, float toScale,
                                      float damping, float response) {
        try {
            Class<?> folmeCls = Class.forName("miuix.animation.Folme", false, hostCl);
            Class<?> animStateCls = Class.forName("miuix.animation.controller.AnimState", false, hostCl);
            Class<?> animCfgCls = Class.forName("miuix.animation.base.AnimConfig", false, hostCl);

            Object to = animStateCls.getConstructor().newInstance();
            Method addStrFloat = animStateCls.getMethod("add", String.class, float.class);
            addStrFloat.invoke(to, "alpha", toAlpha);
            addStrFloat.invoke(to, "scaleX", toScale);
            addStrFloat.invoke(to, "scaleY", toScale);

            Object cfg = animCfgCls.getConstructor().newInstance();
            animCfgCls.getMethod("setEase", int.class, float[].class)
                    .invoke(cfg, -2, new float[]{damping, response});

            Object cfgArr = Array.newInstance(animCfgCls, 1);
            Array.set(cfgArr, 0, cfg);

            Object folme = folmeCls.getMethod("use", View.class).invoke(null, target);
            folme.getClass().getMethod("to", Object.class, cfgArr.getClass())
                    .invoke(folme, to, cfgArr);
            return true;
        } catch (Throwable tr) {
            Log.w(TAG, "Folme hide fallback: " + tr.getMessage());
            return false;
        }
    }

    private static final class MaxHeightFrameLayout extends FrameLayout {
        private final int maxHeightPx;

        MaxHeightFrameLayout(Context context, int maxHeightPx) {
            super(context);
            this.maxHeightPx = maxHeightPx;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int hMode = MeasureSpec.getMode(heightMeasureSpec);
            int hSize = MeasureSpec.getSize(heightMeasureSpec);
            if (hMode == MeasureSpec.UNSPECIFIED) {
                heightMeasureSpec = MeasureSpec.makeMeasureSpec(maxHeightPx, MeasureSpec.AT_MOST);
            } else if (hSize > maxHeightPx) {
                heightMeasureSpec = MeasureSpec.makeMeasureSpec(maxHeightPx, hMode);
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }
    }

    /**
     * HyperOS capsule volume-style horizontal slider with native SLIDER_BG track material.
     */
    private static final class CapsuleSlider extends View {
        interface OnChangeListener {
            void onRejectedTouch();

            void onDragStart();

            void onProgressChanged(int progress, boolean fromUser);

            void onDragEnd(int progress);
        }

        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clipPath = new Path();
        private final RectF rect = new RectF();
        private final Drawable icon;
        private int progress = 0;
        private boolean interactive = true;
        private OnChangeListener listener;

        CapsuleSlider(Context context, ClassLoader hostCl, List<View> tracked, int glyphType) {
            super(context);
            applyPanelMaterial(hostCl, context, this, 4, 17f, 0x30FFFFFF, tracked);
            fillPaint.setColor(0xF5FFFFFF);
            icon = FusionArtwork.createGlyphDrawable(glyphType, 0xFF22262C);
        }

        void setListener(OnChangeListener l) {
            this.listener = l;
        }

        void setInteractive(boolean enabled) {
            if (this.interactive != enabled) {
                this.interactive = enabled;
                setAlpha(enabled ? 1.0f : 0.65f);
            }
        }

        void setProgress(int pct) {
            int clamped = Math.max(0, Math.min(100, pct));
            if (clamped != this.progress) {
                this.progress = clamped;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            float radius = h * 0.5f;
            rect.set(0f, 0f, w, h);
            clipPath.reset();
            clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clipPath);

            float minFill = h * 1.05f;
            float fillW = Math.max(minFill, w * (progress / 100.0f));
            canvas.drawRect(0f, 0f, fillW, h, fillPaint);

            int iconSize = Math.round(h * 0.56f);
            int left = Math.round(h * 0.30f);
            int top = (h - iconSize) / 2;
            icon.setBounds(left, top, left + iconSize, top + iconSize);
            icon.draw(canvas);
            canvas.restore();
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (!interactive) {
                if (action == MotionEvent.ACTION_DOWN && listener != null) {
                    listener.onRejectedTouch();
                }
                return true;
            }
            if (action == MotionEvent.ACTION_DOWN) {
                getParent().requestDisallowInterceptTouchEvent(true);
                if (listener != null) listener.onDragStart();
                updateFromTouch(event.getX());
                return true;
            } else if (action == MotionEvent.ACTION_MOVE) {
                updateFromTouch(event.getX());
                return true;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                getParent().requestDisallowInterceptTouchEvent(false);
                updateFromTouch(event.getX());
                if (listener != null) listener.onDragEnd(progress);
                return true;
            }
            return super.onTouchEvent(event);
        }

        private void updateFromTouch(float x) {
            int w = Math.max(1, getWidth());
            int pct = Math.max(0, Math.min(100, Math.round((x / w) * 100.0f)));
            if (pct != progress) {
                progress = pct;
                invalidate();
                if (listener != null) listener.onProgressChanged(progress, true);
            }
        }
    }

    /**
     * HyperOS frosted segmented pill with optional subtitles and glyph icons.
     */
    private static final class SegmentedPill extends LinearLayout {
        interface OnSelectListener {
            void onSelected(int index);
        }

        private final ClassLoader hostCl;
        private final List<View> tracked;
        private final int[] glyphs;
        private final ImageView[] icons;
        private final TextView[] labels;
        private final TextView[] subtitleViews;
        private final LinearLayout[] tabs;
        private final boolean[] lastActive;
        private boolean stateInitialized = false;
        private final int cornerPx;
        private int selectedIndex = -1;

        SegmentedPill(Context ctx, ClassLoader hostCl, List<View> tracked,
                      String[] titles, String[] subtitles, int[] glyphIds,
                      final OnSelectListener listener) {
            super(ctx);
            this.hostCl = hostCl;
            this.tracked = tracked;
            this.glyphs = glyphIds;
            int n = titles.length;
            boolean hasSub = (subtitles != null);
            this.icons = new ImageView[n];
            this.labels = new TextView[n];
            this.subtitleViews = new TextView[n];
            this.tabs = new LinearLayout[n];
            this.lastActive = new boolean[n];
            this.cornerPx = FusionArtwork.dp(ctx, 27);

            setOrientation(HORIZONTAL);
            setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, FusionArtwork.dp(ctx, hasSub ? 64 : 62)));
            int pad = FusionArtwork.dp(ctx, 4);
            setPadding(pad, pad, pad, pad);
            applyPanelMaterial(hostCl, ctx, this, 2, 31f, 0x4615191F, tracked);

            for (int i = 0; i < n; i++) {
                final int idx = i;
                LinearLayout tab = new LinearLayout(ctx);
                tab.setOrientation(VERTICAL);
                tab.setGravity(Gravity.CENTER);
                tab.setLayoutParams(new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.MATCH_PARENT, 1.0f));
                setRoundOutline(tab, cornerPx);

                ImageView iv = new ImageView(ctx);
                TextView tv = new TextView(ctx);
                tv.setText(titles[i]);
                tv.setGravity(Gravity.CENTER);

                if (hasSub) {
                    LinearLayout topRow = new LinearLayout(ctx);
                    topRow.setOrientation(HORIZONTAL);
                    topRow.setGravity(Gravity.CENTER);
                    int iconPx = FusionArtwork.dp(ctx, 16);
                    iv.setLayoutParams(new LinearLayout.LayoutParams(iconPx, iconPx));
                    topRow.addView(iv);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                    LinearLayout.LayoutParams tvLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    tvLp.leftMargin = FusionArtwork.dp(ctx, 5);
                    tv.setLayoutParams(tvLp);
                    topRow.addView(tv);
                    tab.addView(topRow);

                    TextView subTv = new TextView(ctx);
                    subTv.setText(subtitles[i] != null ? subtitles[i] : "");
                    subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                    subTv.setGravity(Gravity.CENTER);
                    LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    subLp.topMargin = FusionArtwork.dp(ctx, 2);
                    subTv.setLayoutParams(subLp);
                    tab.addView(subTv);
                    subtitleViews[i] = subTv;
                } else {
                    int iconPx = FusionArtwork.dp(ctx, 21);
                    iv.setLayoutParams(new LinearLayout.LayoutParams(iconPx, iconPx));
                    tab.addView(iv);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                    LinearLayout.LayoutParams tvLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    tvLp.topMargin = FusionArtwork.dp(ctx, 3);
                    tv.setLayoutParams(tvLp);
                    tab.addView(tv);
                }

                tab.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (listener != null) listener.onSelected(idx);
                    }
                });

                icons[i] = iv;
                labels[i] = tv;
                tabs[i] = tab;
                addView(tab);
            }
            applyState();
        }

        void setSelectedIndex(int idx) {
            if (this.selectedIndex != idx) {
                this.selectedIndex = idx;
                applyState();
            }
        }

        private void applyState() {
            int materialStyle = getMaterialStyle(hostCl, getContext());
            for (int i = 0; i < tabs.length; i++) {
                boolean active = (i == selectedIndex);
                if (stateInitialized && lastActive[i] == active) continue;
                LinearLayout tab = tabs[i];
                if (active) {
                    GradientDrawable selBg = new GradientDrawable();
                    selBg.setColor(0xE8ECEFF4);
                    selBg.setCornerRadius(cornerPx);
                    tab.setBackground(selBg);
                    if (hostCl != null && materialStyle != 1) {
                        applyPanelMaterial(hostCl, getContext(), tab, 3, 27f, 0xE8ECEFF4, tracked);
                    }
                } else {
                    if (stateInitialized && lastActive[i]) {
                        clearMaterial(hostCl, tab);
                    }
                    tab.setBackgroundColor(Color.TRANSPARENT);
                }
                int iconColor = active ? COLOR_BLUE : 0xEBFFFFFF;
                int textColor = active ? COLOR_BLUE : 0xB8FFFFFF;
                icons[i].setImageDrawable(FusionArtwork.createGlyphDrawable(glyphs[i], iconColor));
                labels[i].setTextColor(textColor);
                labels[i].setTypeface(active
                        ? Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        : Typeface.DEFAULT);
                if (subtitleViews[i] != null) {
                    subtitleViews[i].setTextColor(active ? 0xCC2074FF : 0x80FFFFFF);
                }
                lastActive[i] = active;
            }
            stateInitialized = true;
        }
    }
}
