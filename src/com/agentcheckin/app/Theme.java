package com.agentcheckin.app;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Material Design 3 颜色令牌：八套种子色板 × 明暗两套中性色，外加纯黑（OLED）中性色。
 */
public final class Theme {

    public boolean dark;
    /** 纯黑模式：surface 为 #000000，适合 OLED 屏。 */
    public boolean oled;

    public int primary, onPrimary, primaryContainer, onPrimaryContainer;
    public int secondary, onSecondary, secondaryContainer, onSecondaryContainer;
    public int surface, surfaceDim, surfaceBright;
    public int sLowest, sLow, sContainer, sHigh, sHighest;
    public int onSurface, onSurfaceVariant, outline, outlineVariant;
    public int error, onError, errorContainer, onErrorContainer;
    public int inverseSurface, inverseOnSurface;

    public static final int PALETTES = 8;

    /** 深色模式取值：0 跟随系统 / 1 浅色 / 2 深色 / 3 纯黑 OLED */
    public static final int DARK_SYSTEM = 0;
    public static final int DARK_LIGHT = 1;
    public static final int DARK_DARK = 2;
    public static final int DARK_OLED = 3;

    private static final String[] PALETTE_ZH = {"紫罗兰", "深海蓝", "竹青绿", "暖砂橙",
            "玫瑰红", "青碧", "琥珀金", "石墨灰"};

    /** 每套色板：[primary, onPrimary, primaryContainer, onPrimaryContainer,
     *  secondary, onSecondary, secondaryContainer, onSecondaryContainer] */
    private static final int[][] LIGHT = {
            {0xFF6750A4, 0xFFFFFFFF, 0xFFEADDFF, 0xFF21005D, 0xFF625B71, 0xFFFFFFFF, 0xFFE8DEF8, 0xFF1D192B},
            {0xFF0061A4, 0xFFFFFFFF, 0xFFD1E4FF, 0xFF001D36, 0xFF545F71, 0xFFFFFFFF, 0xFFD8E3F8, 0xFF111C2B},
            {0xFF386A20, 0xFFFFFFFF, 0xFFB8F397, 0xFF042100, 0xFF55624C, 0xFFFFFFFF, 0xFFD9E7CB, 0xFF131F0D},
            {0xFF8B5000, 0xFFFFFFFF, 0xFFFFDCBE, 0xFF2D1600, 0xFF6E5B45, 0xFFFFFFFF, 0xFFF8DFC0, 0xFF271904},
            {0xFFB3265E, 0xFFFFFFFF, 0xFFFFD9E2, 0xFF3E0019, 0xFF6F5766, 0xFFFFFFFF, 0xFFF7DCE9, 0xFF28161F},
            {0xFF006874, 0xFFFFFFFF, 0xFFCCF0F4, 0xFF001F23, 0xFF4A6267, 0xFFFFFFFF, 0xFFCDE7EC, 0xFF051F23},
            {0xFF7A5900, 0xFFFFFFFF, 0xFFFFE08B, 0xFF251A00, 0xFF6A5E3C, 0xFFFFFFFF, 0xFFF2E1BB, 0xFF221B04},
            {0xFF44474E, 0xFFFFFFFF, 0xFFE2E2E9, 0xFF1B1B21, 0xFF5B5E66, 0xFFFFFFFF, 0xFFE0E2EA, 0xFF181A20}
    };

    private static final int[][] DARK = {
            {0xFFD0BCFF, 0xFF381E72, 0xFF4F378B, 0xFFEADDFF, 0xFFCCC2DC, 0xFF332D41, 0xFF4A4458, 0xFFE8DEF8},
            {0xFF9ECAFF, 0xFF003258, 0xFF00497D, 0xFFD1E4FF, 0xFFBCC7DB, 0xFF263141, 0xFF3C4858, 0xFFD8E3F8},
            {0xFF9CD67D, 0xFF0C3900, 0xFF205107, 0xFFB8F397, 0xFFBDCBB0, 0xFF283422, 0xFF3E4B37, 0xFFD9E7CB},
            {0xFFFFB870, 0xFF4A2800, 0xFF6A3C00, 0xFFFFDCBE, 0xFFDBC2A7, 0xFF3B2E1E, 0xFF534337, 0xFFF8DFC0},
            {0xFFFFB1C6, 0xFF5E1133, 0xFF8A2B4E, 0xFFFFD9E2, 0xFFD8BFCB, 0xFF3B2934, 0xFF523C48, 0xFFF7DCE9},
            {0xFF84D4DE, 0xFF00363D, 0xFF004F57, 0xFFCCF0F4, 0xFFB1CBD0, 0xFF1C3438, 0xFF334B4F, 0xFFCDE7EC},
            {0xFFE2C46F, 0xFF402D00, 0xFF5C4300, 0xFFFFE08B, 0xFFD5C6A5, 0xFF382F10, 0xFF504525, 0xFFF2E1BB},
            {0xFFC6C6CF, 0xFF2E3036, 0xFF44474E, 0xFFE2E2E9, 0xFFC4C6D0, 0xFF2C2F36, 0xFF42474E, 0xFFE0E2EA}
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

    public static String paletteName(int i) {
        int idx = Math.max(0, Math.min(PALETTE_ZH.length - 1, i));
        return Lang.s(PALETTE_ZH[idx]);
    }

    private static Theme build(Context c) {
        SharedPreferences sp = Store.prefs(c);
        int mode = sp.getInt(Store.K_DARK, DARK_SYSTEM);
        int palette = sp.getInt(Store.K_PALETTE, 0);
        if (palette < 0 || palette >= LIGHT.length) {
            palette = 0;
        }
        boolean sysNight = c.getResources().getBoolean(R.bool.is_night);
        boolean oled = mode == DARK_OLED;
        boolean dark = oled || mode == DARK_DARK || (mode == DARK_SYSTEM && sysNight);

        Theme t = new Theme();
        t.dark = dark;
        t.oled = oled;
        int[] p = dark ? DARK[palette] : LIGHT[palette];

        t.primary = p[0];
        t.onPrimary = p[1];
        t.primaryContainer = p[2];
        t.onPrimaryContainer = p[3];
        t.secondary = p[4];
        t.onSecondary = p[5];
        t.secondaryContainer = p[6];
        t.onSecondaryContainer = p[7];

        if (oled) {
            t.surface = 0xFF000000;
            t.surfaceDim = 0xFF000000;
            t.surfaceBright = 0xFF26262A;
            t.sLowest = 0xFF000000;
            t.sLow = 0xFF08080A;
            t.sContainer = 0xFF0E0E11;
            t.sHigh = 0xFF141418;
            t.sHighest = 0xFF1E1E23;
            t.onSurface = 0xFFE6E0E9;
            t.onSurfaceVariant = 0xFFB9B4C0;
            t.outline = 0xFF6E6A76;
            t.outlineVariant = 0xFF26262C;
            t.error = 0xFFF2B8B5;
            t.onError = 0xFF601410;
            t.errorContainer = 0xFF8C1D18;
            t.onErrorContainer = 0xFFF9DEDC;
            t.inverseSurface = 0xFFE6E0E9;
            t.inverseOnSurface = 0xFF322F35;
        } else if (dark) {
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

    /** 配色选择器里的三色预览：主色、主色容器、次色。 */
    public static int[] paletteSwatches(int index, boolean dark) {
        int[][] table = dark ? DARK : LIGHT;
        int[] p = table[Math.max(0, Math.min(table.length - 1, index))];
        return new int[]{p[0], p[2], p[4]};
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
