package com.dsh.deviceoverview;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;

/* JADX INFO: loaded from: classes.dex */
public final class AutoJudge {
    private static final String PREF = "dsh_auto_judge";
    private static final String[] SU_PATHS = {"/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su", "/system/sd/xbin/su", "/system/bin/failsafe/su", "/data/local/su", "/data/local/bin/su", "/data/local/xbin/su", "/data/adb/ksu/bin/su", "/data/adb/ksud", "/data/adb/magisk/magisk", "/data/adb/ap/bin/su", "/data/adb/apd"};
    private static Boolean cached = null;

    private AutoJudge() {
    }

    public static boolean rootOk() {
        boolean z;
        boolean z2;
        Boolean bool = cached;
        if (bool != null) {
            return bool.booleanValue();
        }
        String[][] strArr = {new String[]{"sh", "-c", "which su"}, new String[]{"which", "su"}, new String[]{"sh", "-c", "which ksud"}};
        int i2 = 0;
        while (true) {
            z = true;
            if (i2 >= 3) {
                z2 = false;
                break;
            }
            try {
                if (Runtime.getRuntime().exec(strArr[i2]).waitFor() != 0) {
                    i2++;
                } else {
                    z2 = true;
                    break;
                }
            } catch (Throwable th) {
            }
        }
        if (!z2) {
            for (String str : SU_PATHS) {
                try {
                    if (!new File(str).exists()) {
                    }
                } catch (Throwable th2) {
                }
            }
            z = z2;
        } else {
            z = z2;
        }
        cached = Boolean.valueOf(z);
        return z;
    }

    private static SharedPreferences sp(Context context) {
        return context.getSharedPreferences(PREF, 0);
    }

    public static int bump(Context context, String str) {
        if (context == null || str == null) {
            return 0;
        }
        SharedPreferences sharedPreferencesSp = sp(context);
        int i2 = sharedPreferencesSp.getInt(str, 0) + 1;
        sharedPreferencesSp.edit().putInt(str, i2).apply();
        return i2;
    }

    public static int fails(Context context, String str) {
        if (context == null || str == null) {
            return 0;
        }
        return sp(context).getInt(str, 0);
    }

    public static void clear(Context context, String str) {
        if (context == null || str == null) {
            return;
        }
        sp(context).edit().remove(str).apply();
    }
}
