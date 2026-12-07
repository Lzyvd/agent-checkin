package com.agentcheckin.app;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Material Design 3 颜色令牌。四套种子色板 x 明暗两套中性色。
 */
public final class Theme {

    public boolean dark;

    public int primary, onPrimary, primaryContainer, onPrimaryContainer;
    public int secondary, onSecondary, secondaryContainer, onSecondaryContainer;
    public int surface, surfaceDim, surfaceBright;
    public int sLowest, sLow, sContainer, sHigh, sHighest;
    public int onSurface, onSurfaceVariant, outline, outlineVariant;
    public int error, onError, errorContainer, onErrorContainer;
    public int inverseSurface, inverseOnSurface;

    public static final String[] PALETTE_NAMES = {"紫罗兰", "深海蓝", "竹青绿", "暖砂橙"};

    /** 每套色板：[primary, onPrimary, primaryContainer, onPrimaryContainer, secondary, onSecondary, secondaryContainer, onSecondaryContainer] */
    private static final int[][] LIGHT = {
            {0xFF6750A4, 0xFFFFFFFF, 0xFFEADDFF, 0xFF21005D, 0xFF625B71, 0xFFFFFFFF, 0xFFE8DEF8, 0xFF1D192B},
            {0xFF0061A4, 0xFFFFFFFF, 0xFFD1E4FF, 0xFF001D36, 0xFF545F71, 0xFFFFFFFF, 0xFFD8E3F8, 0xFF111C2B},
            {0xFF386A20, 0xFFFFFFFF, 0xFFB8F397, 0xFF042100, 0xFF55624C, 0xFFFFFFFF, 0xFFD9E7CB, 0xFF131F0D},
            {0xFF8B5000, 0xFFFFFFFF, 0xFFFFDCBE, 0xFF2D1600, 0xFF6E5B45, 0xFFFFFFFF, 0xFFF8DFC0, 0xFF271904}
    };

    private static final int[][] DARK = {
            {0xFFD0BCFF, 0xFF381E72, 0xFF4F378B, 0xFFEADDFF, 0xFFCCC2DC, 0xFF332D41, 0xFF4A4458, 0xFFE8DEF8},
            {0xFF9ECAFF, 0xFF003258, 0xFF00497D, 0xFFD1E4FF, 0xFFBCC7DB, 0xFF263141, 0xFF3C4858, 0xFFD8E3F8},
            {0xFF9CD67D, 0xFF0C3900, 0xFF205107, 0xFFB8F397, 0xFFBDCBB0, 0xFF283422, 0xFF3E4B37, 0xFFD9E7CB},
            {0xFFFFB870, 0xFF4A2800, 0xFF6A3C00, 0xFFFFDCBE, 0xFFDBC2A7, 0xFF3B2E1E, 0xFF534337, 0xFFF8DFC0}
    };

    private static Theme INSTANCE;

    public static Theme get(Context c) {
        if (INSTANCE == null) {
            INSTANCE = build(c);
        }
        return INSTANCE;
    }

    public static void invalidate() {
        INSTANCE = null;
    }

    private static Theme build(Context c) {
        SharedPreferences sp = Store.prefs(c);
        int mode = sp.getInt(Store.K_DARK, 0);
        int palette = sp.getInt(Store.K_PALETTE, 0);
        if (palette < 0 || palette >= LIGHT.length) {
            palette = 0;
        }
        boolean sysNight = c.getResources().getBoolean(R.bool.is_night);
        boolean dark = mode == 2 || (mode == 0 && sysNight);

        Theme t = new Theme();
        t.dark = dark;
        int[] p = dark ? DARK[palette] : LIGHT[palette];

        t.primary = p[0];
        t.onPrimary = p[1];
        t.primaryContainer = p[2];
        t.onPrimaryContainer = p[3];
        t.secondary = p[4];
        t.onSecondary = p[5];
        t.secondaryContainer = p[6];
        t.onSecondaryContainer = p[7];

        if (dark) {
            t.surface = 0xFF141218;
            t.surfaceDim = 0xFF141218;
            t.surfaceBright = 0xFF3B383E;
            t.sLowest = 0xFF0F0D13;
            t.sLow = 0xFF1D1B20;
            t.sContainer = 0xFF211F26;
            t.sHigh = 0xFF2B2930;
            t.sHighest = 0xFF36343B;
            t.onSurface = 0xFFE6E0E9;
            t.onSurfaceVariant = 0xFFCAC4D0;
            t.outline = 0xFF938F99;
            t.outlineVariant = 0xFF49454F;
            t.error = 0xFFF2B8B5;
            t.onError = 0xFF601410;
            t.errorContainer = 0xFF8C1D18;
            t.onErrorContainer = 0xFFF9DEDC;
            t.inverseSurface = 0xFFE6E0E9;
            t.inverseOnSurface = 0xFF322F35;
        } else {
            t.surface = 0xFFFEF7FF;
            t.surfaceDim = 0xFFDED8E1;
            t.surfaceBright = 0xFFFEF7FF;
            t.sLowest = 0xFFFFFFFF;
            t.sLow = 0xFFF7F2FA;
            t.sContainer = 0xFFF3EDF7;
            t.sHigh = 0xFFECE6F0;
            t.sHighest = 0xFFE6E0E9;
            t.onSurface = 0xFF1D1B20;
            t.onSurfaceVariant = 0xFF49454F;
            t.outline = 0xFF79747E;
            t.outlineVariant = 0xFFCAC4D0;
            t.error = 0xFFB3261E;
            t.onError = 0xFFFFFFFF;
            t.errorContainer = 0xFFF9DEDC;
            t.onErrorContainer = 0xFF410E0B;
            t.inverseSurface = 0xFF322F35;
            t.inverseOnSurface = 0xFFF5EFF7;
        }
        return t;
    }

    /** 预览用的种子色，供配色选择器渲染色块。 */
    public static int paletteSeed(int index, boolean dark) {
        int[][] table = dark ? DARK : LIGHT;
        return table[Math.max(0, Math.min(table.length - 1, index))][0];
    }

    /** 主色调的滑动指示器/高亮色，带透明度。 */
    public int stateLayer() {
        return Ui.alpha(onSurface, 0.12f);
    }
}
