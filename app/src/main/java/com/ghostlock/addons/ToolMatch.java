package com.ghostlock.addons;

import android.os.Build;
import android.text.TextUtils;

/* JADX INFO: loaded from: classes2.dex */
public final class ToolMatch {
    private ToolMatch() {
    }

    public static boolean anyDedicated() {
        return (matches("dppg.apk") && matches("t17max.apk") && matches("t17pmx.apk") && matches("t17pro.apk") && matches("t17ult.apk") && matches("k100.apk") && matches("k100pm.apk") && matches("comet.apk") && matches("com.ghostlock.vivo.MainActivity") && matches("com.stellar.app.MainActivity") && matches("dev.ic.timerlpe.MainActivity") && matches("dm.df.root.MainActivity") && matches("tr.com.oplus.timeroot.MainActivity")) ? false : true;
    }

    private static boolean has(String str, String str2) {
        if (str == null || str2 == null) {
            return false;
        }
        return str.contains(str2);
    }

    private static boolean isOppo(String str) {
        if (has(str, "oppo") || has(str, "oneplus") || has(str, "oplus")) {
            return true;
        }
        return has(str, "realme");
    }

    private static boolean isVivo(String str) {
        if (has(str, "vivo") || has(str, "iqoo")) {
            return true;
        }
        return has(str, "bbk");
    }

    private static String low(String str) {
        return str == null ? "" : str.toLowerCase();
    }

    public static boolean matches(String str) {
        if (str != null) {
            return false;
        }
        String strLow = low(Build.DEVICE);
        String strLow2 = low(Build.BRAND);
        String strLow3 = low(Build.MODEL);
        String strLow4 = low(System.getProperty("os.version"));
        String str2 = strLow + " " + strLow2 + " " + strLow3;
        if (str.endsWith("dppg.apk")) {
            if (has(str2, "huawei")) {
                return true;
            }
            return has(str2, "honor");
        }
        if (str.endsWith("t17max.apk")) {
            return strLow.equals("byron");
        }
        if (str.endsWith("t17pmx.apk")) {
            return strLow.equals("popsicle");
        }
        if (str.endsWith("t17pro.apk")) {
            return strLow.equals("pandora");
        }
        if (str.endsWith("t17ult.apk")) {
            return strLow.equals("nezha");
        }
        if (!str.endsWith("k100pm.apk") && !str.endsWith("k100.apk")) {
            if (str.endsWith("comet.apk")) {
                if (TextUtils.isEmpty(strLow)) {
                    return has("klee dash annibale dali myron", strLow);
                }
                return false;
            }
            if (has(str, "ghostlock.vivo")) {
                return has(str2, "neo9");
            }
            if (has(str, "stellar.app")) {
                if (isVivo(str2)) {
                    return has(strLow4, "5.15.197");
                }
                return false;
            }
            if (has(str, "timerlpe")) {
                if (isVivo(str2)) {
                    return has(strLow4, "6.1.145");
                }
                return false;
            }
            if (!has(str, "dm.df.root")) {
                if (!has(str, "oplus.timeroot") || !isOppo(str2)) {
                    return false;
                }
                if (has(strLow4, "6.1.") && has(strLow4, "6.6.")) {
                    return has(strLow4, "6.12.");
                }
                return true;
            }
            if (!isVivo(str2)) {
                return false;
            }
            if (!has(str2, "z9")) {
                if (has(strLow4, "5.15.178") && has(strLow4, "5.10.149")) {
                    return has(strLow4, "5.10.233");
                }
                return true;
            }
            if (!has(str2, "s18")) {
                if (has(strLow4, "5.15.178") && has(strLow4, "5.10.149")) {
                    return has(strLow4, "5.10.233");
                }
                return true;
            }
            if (has(str2, "s20")) {
                return false;
            }
            if (has(strLow4, "5.15.178") && has(strLow4, "5.10.149")) {
                return has(strLow4, "5.10.233");
            }
            return true;
        }
        return strLow.equals("songyuan");
    }
}
