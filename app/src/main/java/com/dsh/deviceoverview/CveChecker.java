package com.dsh.deviceoverview;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructUtsname;
import com.ghostlock.addons.ToolMatch;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import androidx.core.os.EnvironmentCompat;

/* JADX INFO: loaded from: classes.dex */
public final class CveChecker {
    public static final String CVE_43284 = "CVE-2026-43284";
    public static final String CVE_43499 = "CVE-2026-43499";
    public static final String CVE_43500 = "CVE-2026-43500";
    public static final String CVE_64560 = "CVE-2026-64560";
    public static final String CVE_98260 = "CVE-2026-98260";
    private static final int FIX_DAY = 10;
    private static final int FIX_MONTH = 4;
    private static final int FIX_YEAR = 2026;
    public static final int LIKELY = 1;
    public static final int PENDING = 3;
    public static final String SHIZUKU_PACKAGE = "moe.shizuku.privileged.api";
    public static final int SUPPORTED = 2;
    public static final int UNSUPPORTED = 0;
    private static final int VULN_MIN_MAJOR = 4;
    private static final int VULN_MIN_MINOR = 10;
    private static final String[] KSU_PACKAGES = {"me.weishu.kernelsu", "me.weishu.kernelsu.next", "com.rifsxd.ksunext", "com.topjohnwu.magisk", "io.github.vvb2060.magisk", "me.bmax.apatch"};
    private static final int[][] VULN_43499_RANGES = {new int[]{2, 6, 39, 6, 1, 175}, new int[]{6, 2, 0, 6, 6, 140}, new int[]{6, 7, 0, 6, 12, 86}, new int[]{6, 13, 0, 6, 18, 27}, new int[]{6, 19, 0, 7, 0, 4}};
    private static final String[] TARGET_DEVICES_43499 = {"rodin", "beryl", "duchamp", "blazer", "caiman", "comet", "frankel", "komodo", "mustang", "rango", "stallion", "tegu", "tokay"};
    private static final int[][] BRANCH_FIX_64560 = {new int[]{5, 10, 262}, new int[]{5, 15, 213}, new int[]{6, 1, 180}, new int[]{6, 6, 147}, new int[]{6, 12, 100}, new int[]{6, 18, 41}, new int[]{7, 1, 5}};
    private static final int[] INTRO_64560 = {5, 7, 0};
    private static final int[] MAINLINE_FIX_64560 = {7, 2, 0};
    private static final String[] OPENWINDOW_DEVICES = {"ace6t", "annibale", "athens", "athens4040", "byron", "f72a", "findn5", "k15pro", "k66_127", "miro", "neo7se", "pkj110", "zorn", "k80", "dada", "xuanyuan", "haotian"};
    private static final String[] OPENWINDOW_KERNELS = {"6.12.69", "6.6.127"};
    private static final String[] ICTIMER_MODELS = {"PD2506", "V2506", "PD2516", "V2516", "PD2307", "PD2329", "V2307", "PD2417", "V2417", "PD2324", "V2324A", "V2324HA", "V2324H", "PD2324J"};
    private static final String[] ICTIMER_VERSIONS = {"16.1.15.0", "16.1.13.2", "16.1.11.0", "16.2.11", "16.2.20.3", "16.2.20.7", "16.2.21.1", "16.2.14.1", "16.2.12.0", "16.2.13.1"};
    private static final String[] TIMER_PROFILES = {"5.15.197-g346b1c36bd5c-dirty", "5.15.197-g6cd3806ca286-dirty", "5.15.197-g708015331567-dirty", "5.15.197-gf7e9c3efed1a-dirty", "5.15.197-gfdd366a15376-dirty"};
    private static final Pattern KERNEL_DATE = Pattern.compile("(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)\\s+(\\d{1,2})\\s+\\d{2}:\\d{2}:\\d{2}(?:\\s+\\S+)?\\s+(\\d{4})");
    private static final String[] MONTHS = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};
    private static final String[] GHOSTLOCK_PROFILES = {"5.10.81-android12-9-00001-g6cd504626bae-ab8485363", "5.10.198-android12-9-00085-g226a9632f13d-ab11136126", "5.10.209-android12-9-00019-g4ea09a298bb4-ab12292661", "5.10.226-android12-9-00064-gea4a6f067d3f-ab12969919", "5.10.236-android12-9-00003-gfb24cf99ad97-ab14313284", "6.1.115-android14-11-ga2521ca27699-ab13294383", "6.1.118-android14-11-gca0ef6d17716-ab13624819", "6.1.118-android14-11-ga3b9c44908dd-ab13320413", "6.1.138-android14-11-g44bda9e8f6e9-ab13792638", "6.1.138-android14-11-g6ab8c9a86a33-ab14396278", "6.1.138-android14-11-g0c3d559bcd85-ab14529422", "6.1.138-android14-11-g965475777129-mi", "6.1.138-android14-11-g2ecae636cf9b-ab14676408", "6.1.138-android14-11-g151cf2b6bfbe-ab13719792", "6.1.145-android14-11-geaa643a2c0ee-ab14763719", "6.1.145-android14-11-g74d1702dab4d-ab14669069", "6.1.145-android14-11-g09f1c0074ad7-ab14226177", "6.1.145-android14-11-g11c274d0441f-ab14259673", "6.1.145-android14-11-g9b69cc399ae1-ab14819715", "6.1.157-android14-11-gbd23337e42e7-ab14791245", "6.1.157-android14-11-ga8b0b542991e-ab15601211", "6.1.162-android14-11-gce140c0e5bf5-ab15450923", "6.6.77-android15-8-gca30f3b4bef6-abogki440974771-4k", "6.6.77-android15-8-g4a507830d890-ab13636293-4k", "6.6.77-android15-8-g63ce7556864c-ab13994517-4k", "6.6.89-android15-8-g5a0ffb447c1d-ab13771415-4k", "6.6.89-android15-8-g0889fe95bb10-ab14402178-4k", "6.6.89-android15-8-g096cdb6ecefc-ab14358676-4k", "6.6.89-android15-8-g8e4be6b47e40-ab14134548-4k", "6.6.92-android15-8-g3637f4904cf5-ab13944661-4k", "6.6.102-android15-8-gb01b41c2647c-ab15574720-4k", "6.6.102-android15-8-gab8eb70a71b8-ab14350911-4k", "6.6.102-android15-8-gfe76d1bc97fd-ab14689815-4k", "6.6.118-android15-8-gc44b714366cc-abogki519650608-4k", "6.6.118-android15-8-ge56cf6b09cca-ab15511674-4k", "6.12.23-android16-5-gf1bdb13583da-ab13761046-4k", "6.12.23-android16-5-g75e9b1c7ae7c-abogki463945075-4k", "6.12.23-android16-5-g16e473de48a3-abogki462654244-4k", "6.12.30-android16-5-g6e872b4863d6-ab13847919-4k", "6.12.38-android16-5-g3c4da6410bcb-ab13872285-4k"};
    private static final String[] GHOSTKEY_PROFILES = {"5.15.197-android13-8-o-01214-gbee5b6ef6244", "5.15.197-android13-8-o-g00d4e8e246c3", "6.1.141-android14-11-o-gb6893081c037", "6.1.141-android14-11-o-gffc54a6d2287", "6.1.157-android14-11-o-g00d81d97d759", "6.1.157-android14-11-o-g606246250429", "6.6.118-android15-8-g9bc34d5b0c79-abogki537459655-4k", "6.6.118-android15-8-g93e223c276e7-abogki500782043-4k", "6.6.118-android15-8-gc4127a25dcf3-ab15863337-4k", "6.6.118-android15-8-ge58033dc8ea6-abogki498046332-4k", "6.6.127-android15-8-g3b723d0e8507-abogki558077879-4k", "6.12.69-android16-6-g242e1a07f878-ab15865446-4k", "6.18.21-android17-5-gf957accaf563-ab15926176-4k"};

    private CveChecker() {
    }

    public static final class Probe {
        public long buildMillis;
        public boolean esp4;
        public boolean esp6;
        public int pageSize;
        public long patchMillis;
        public boolean rxrpc;
        public int sdkInt;
        public int usernsMax;
        public boolean usernsReadable;
        public String kernelRelease = "—";
        public String kernelBuild = "—";
        public String kernelArch = "—";
        public String abis = "—";
        public String selinux = "—";
        public String patchLevel = "—";

        public String modulesText() {
            StringBuilder sb = new StringBuilder("esp4 ");
            sb.append(this.esp4 ? "有" : "无");
            sb.append(" · esp6 ");
            sb.append(this.esp6 ? "有" : "无");
            sb.append(" · rxrpc ");
            sb.append(this.rxrpc ? "有" : "无");
            return sb.toString();
        }

        public String usernsText() {
            if (!this.usernsReadable) {
                return "不可读";
            }
            return "上限 " + this.usernsMax;
        }

        public boolean patchKnown() {
            return this.patchMillis > 0;
        }

        public String buildDateText() {
            return this.buildMillis <= 0 ? "读不到" : new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(this.buildMillis));
        }
    }

    public static final class Finding {
        public boolean arm64Ok;
        public ExploitCatalog.Entry entry;
        public boolean ksuInstalled;
        public String matchedProfile;
        public boolean patchedBySpl;
        public boolean sdkOk;
        public boolean shizukuInstalled;
        public boolean targetInstalled;
        public int targetVersionCode;
        public int status = 0;
        public String reason = "";
        public String targetVersion = "";
        public String kernelBuildDate = "—";
        public String modules = "—";
        public String spl = "—";
        public String asb = "";
        public String rangeText = "";
        public String target43499 = "";

        public String statusText() {
            if (this.status == 2) {
                return "支持";
            }
            return "不支持";
        }

        public boolean launchable() {
            ExploitCatalog.Entry entry = this.entry;
            return entry != null && entry.hasTarget() && this.targetInstalled;
        }

        public String preconditionText() {
            ExploitCatalog.Entry entry = this.entry;
            if (entry == null || !entry.requiresShizuku) {
                return "";
            }
            StringBuilder sb = new StringBuilder("前置：无线授权 ");
            sb.append(this.shizukuInstalled ? "已装" : "未装");
            sb.append("（点本行自动拉起授权流程）· KernelSU ");
            sb.append(this.ksuInstalled ? "已装" : "未装");
            return sb.toString();
        }

        public String asbText() {
            String str;
            String str2 = this.asb;
            if (str2 == null || str2.isEmpty()) {
                return "";
            }
            String str3 = this.spl;
            if (str3 == null || "—".equals(str3)) {
                str = "补丁未知";
            } else {
                str = "补丁 " + this.spl;
            }
            StringBuilder sb = new StringBuilder("ASB ");
            sb.append(this.asb);
            sb.append(" · ");
            sb.append(str);
            sb.append(this.patchedBySpl ? "（已修）" : "（未修）");
            return sb.toString();
        }
    }

    public static Probe probe(Context context) {
        Probe probe = new Probe();
        probe.sdkInt = Build.VERSION.SDK_INT;
        probe.kernelRelease = readRelease();
        probe.kernelArch = readArch();
        probe.pageSize = readPageSize();
        probe.selinux = readSelinux();
        probe.abis = join(Build.SUPPORTED_ABIS);
        probe.kernelBuild = readKernelBuild();
        probe.buildMillis = parseKernelDate(probe.kernelBuild);
        probe.esp4 = modulePresent("esp4");
        probe.esp6 = modulePresent("esp6");
        probe.rxrpc = modulePresent("rxrpc");
        String file = readFile("/proc/sys/user/max_user_namespaces");
        if (!file.isEmpty()) {
            try {
                probe.usernsMax = Integer.parseInt(file.trim());
                probe.usernsReadable = true;
            } catch (Throwable unused) {
                probe.usernsReadable = false;
            }
        }
        String str = Build.VERSION.SECURITY_PATCH;
        if (str != null && !str.trim().isEmpty() && !EnvironmentCompat.MEDIA_UNKNOWN.equalsIgnoreCase(str.trim())) {
            probe.patchLevel = str.trim();
            probe.patchMillis = parseIsoDate(probe.patchLevel);
        }
        return probe;
    }

    public static List<Finding> evaluateAll(Context context, Probe probe) {
        ArrayList arrayList = new ArrayList();
        Iterator<ExploitCatalog.Entry> it = ExploitCatalog.all().iterator();
        while (it.hasNext()) {
            arrayList.add(evaluate(context, probe, it.next()));
        }
        return arrayList;
    }

    public static Finding evaluate(Context context, Probe probe, ExploitCatalog.Entry entry) {
        String str;
        Finding finding = new Finding();
        finding.entry = entry;
        String str2 = entry.activityName;
        if (str2 != null && str2.equals("com.dsh.deviceoverview.DedicatedChooser")) {
            finding.status = ToolMatch.anyDedicated() ? 2 : 0;
            finding.reason = "专用机型：按设备代号与内核逐项匹配";
            return finding;
        }
        finding.arm64Ok = isArm64(probe.kernelArch) || isArm64(probe.abis);
        finding.sdkOk = probe.sdkInt >= 31;
        finding.kernelBuildDate = probe.buildDateText();
        finding.modules = probe.modulesText();
        finding.spl = probe.patchLevel;
        finding.asb = entry.fixedIn == null ? "" : entry.fixedIn;
        readTarget(context, entry, finding);
        if (entry.requiresShizuku) {
            boolean zIsInstalled = isInstalled(context, "moe.shizuku.privileged.api");
            if (!zIsInstalled) {
                zIsInstalled = isInstalled(context, "roro.stellar.manager");
            }
            finding.shizukuInstalled = zIsInstalled;
            finding.ksuInstalled = anyInstalled(context, KSU_PACKAGES);
        }
        if (!finding.arm64Ok) {
            finding.status = 0;
            finding.reason = "这类工具只带 arm64-v8a 原生库，本机架构为 " + probe.kernelArch;
            return finding;
        }
        if (!finding.sdkOk) {
            finding.status = 0;
            finding.reason = "需要 Android 12 / API 31 及以上，本机为 API " + probe.sdkInt;
            return finding;
        }
        if (entry.hasAsbFix() && probe.patchKnown()) {
            long isoDate = parseIsoDate(entry.fixedIn);
            if (isoDate > 0 && probe.patchMillis >= isoDate) {
                finding.patchedBySpl = true;
                finding.status = 0;
                finding.reason = "安全补丁 " + probe.patchLevel + " ≥ 公告 " + entry.fixedIn + "，该 CVE 已列入当月修复";
                return finding;
            }
        }
        String strNormalize = normalize(probe.kernelRelease);
        String strFamilyOf = familyOf(strNormalize);
        if (entry.rangeId == 1) {
            boolean zInRange43499 = inRange43499(strNormalize);
            if (zInRange43499) {
                str = "影响区间内 · " + strNormalize;
            } else {
                str = "已过修复线";
            }
            finding.rangeText = str;
            finding.target43499 = targetHint43499();
            if (!zInRange43499) {
                finding.status = 0;
                finding.reason = "内核 " + strNormalize + " 已过 43499 修复线（6.1.175 / 6.6.140 / 6.12.86 / 6.18.27 / 7.0.4）";
                return finding;
            }
        }
        if (entry.rule == 0) {
            Finding findingJudgeExact = judgeExact(probe, finding, strNormalize, strFamilyOf, GHOSTLOCK_PROFILES, true);
            if (entry.rangeId == 1 && findingJudgeExact.status == 0 && !findingJudgeExact.patchedBySpl) {
                findingJudgeExact.status = 1;
                findingJudgeExact.reason = "内核在 43499 影响区间，但 GhostLock 没有这个构建的 profile；可用 43499-root-KernelSU 从 boot.img 生成 target";
            }
            return findingJudgeExact;
        }
        if (entry.rule == 1) {
            return judgeExact(probe, finding, strNormalize, strFamilyOf, GHOSTKEY_PROFILES, false);
        }
        if (entry.rule == 2) {
            return judgeKernelRange(probe, finding, strNormalize);
        }
        if (entry.rule == 4) {
            return judgeBranchFix(finding, strNormalize);
        }
        if (entry.rule == 5) {
            return judgeOpenWindow(finding, strNormalize);
        }
        if (entry.rule == 6) {
            return judgeTimer(finding, strNormalize);
        }
        if (entry.rule == 7) {
            return judgeIcTimer(finding, strNormalize);
        }
        finding.status = 3;
        String strFirstFamily = firstFamily(strFamilyOf, GHOSTLOCK_PROFILES);
        if (strFirstFamily != null) {
            finding.matchedProfile = strFirstFamily;
            finding.reason = "分支 " + strFamilyOf + " 在已知范围，arm64 / API 前提满足，等工具与 profile 表接入";
        } else {
            StringBuilder sb = new StringBuilder("分支 ");
            if (strFamilyOf.isEmpty()) {
                strFamilyOf = "未知";
            }
            sb.append(strFamilyOf);
            sb.append(" 不在已知范围，等工具与 profile 表接入");
            finding.reason = sb.toString();
        }
        return finding;
    }

    private static Finding judgeExact(Probe probe, Finding finding, String str, String str2, String[] strArr, boolean z) {
        String str3;
        String strMatchProfile = matchProfile(str, strArr);
        if (strMatchProfile != null) {
            finding.matchedProfile = strMatchProfile;
            if (strMatchProfile.endsWith("-4k") && probe.pageSize > 0 && probe.pageSize != 4096) {
                finding.status = 1;
                finding.reason = "配置按 4 KB 页构建，本机页大小为 " + probe.pageSize + " 字节";
            } else {
                finding.status = 2;
                finding.reason = "内核精确命中 " + strArr.length + " 条内置 profile";
            }
            return finding;
        }
        String strFirstFamily = firstFamily(str2, strArr);
        if (strFirstFamily != null) {
            finding.matchedProfile = strFirstFamily;
            finding.status = 1;
            if (z) {
                str3 = "同分支 " + str2 + " 有配置，但本机构建号不在表内";
            } else {
                str3 = "同分支 " + str2 + " 有配置，但构建号不匹配；需在工具里导入 boot.img 现算 profile（已过修复线则无需利用）";
            }
            finding.reason = str3;
            return finding;
        }
        if (!str.startsWith("5.10.")) {
            finding.status = 2;
            finding.reason = "内核 5.10 LTS 上游未回填修复，需导 boot.img 现算 target";
            return finding;
        }
        if (!str.startsWith("5.15.")) {
            finding.status = 2;
            finding.reason = "内核 5.15 LTS 上游未回填修复，需导 boot.img 现算 target";
            return finding;
        }
        if (!str.startsWith("6.1.")) {
            finding.status = 2;
            finding.reason = "内核 6.1 LTS 上游未回填修复，需导 boot.img 现算 target";
            return finding;
        }
        finding.status = 0;
        finding.reason = "内核 " + str + " 不在 " + strArr.length + " 条内置配置内";
        return finding;
    }

    private static Finding judgeIcTimer(Finding finding, String str) {
        String str2;
        if (!str.startsWith("6.1.145")) {
            finding.status = 0;
            finding.reason = "内核 " + str + " 不是 6.1.145，IC Timer 只做这个分支";
            return finding;
        }
        String upperCase = Build.MODEL == null ? "" : Build.MODEL.toUpperCase(Locale.US);
        String upperCase2 = Build.FINGERPRINT == null ? "" : Build.FINGERPRINT.toUpperCase(Locale.US);
        String upperCase3 = Build.DISPLAY != null ? Build.DISPLAY.toUpperCase(Locale.US) : "";
        String[] strArr = ICTIMER_MODELS;
        int length = strArr.length;
        int i2 = 0;
        while (true) {
            if (i2 >= length) {
                str2 = null;
                break;
            }
            str2 = strArr[i2];
            if (upperCase.contains(str2) || upperCase2.contains(str2) || upperCase3.contains(str2)) {
                break;
            }
            i2++;
        }
        if (str2 == null) {
            finding.status = 1;
            finding.reason = "内核 6.1.145，但机型代号不在内置表；可用 App 的「解析偏移」从 boot.img 生成";
            return finding;
        }
        for (String str3 : ICTIMER_VERSIONS) {
            if (upperCase3.contains(str3) || upperCase2.contains(str3)) {
                finding.matchedProfile = str2 + " / " + str3;
                finding.status = 2;
                finding.reason = "机型 " + str2 + " + 版本 " + str3 + "，内置偏移可直接跑";
                return finding;
            }
        }
        finding.status = 1;
        finding.reason = "机型 " + str2 + " 在表内，但版本未内置；先用 App 解析 boot.img 生成 ic-syms";
        return finding;
    }

    private static Finding judgeTimer(Finding finding, String str) {
        StringBuilder sb = new StringBuilder();
        sb.append(Build.BRAND == null ? "" : Build.BRAND.toLowerCase(Locale.US));
        sb.append(" ");
        sb.append(Build.MANUFACTURER != null ? Build.MANUFACTURER.toLowerCase(Locale.US) : "");
        String string = sb.toString();
        boolean z = string.contains("vivo") || string.contains("iqoo");
        if (!str.startsWith("5.15.197")) {
            finding.status = 0;
            finding.reason = "内核 " + str + " 不是 5.15.197，Timer 只做这一个版本";
            return finding;
        }
        for (String str2 : TIMER_PROFILES) {
            if (str.startsWith(str2) || str2.contains(str) || str.contains(str2)) {
                finding.matchedProfile = str2;
                finding.status = 2;
                finding.reason = "内核精确命中 Timer 内置 profile（" + str2 + "）";
                return finding;
            }
        }
        if (!z) {
            finding.status = 1;
            finding.reason = "内核 5.15.197 匹配，但机型不是 vivo/iQOO，Timer 未必可用";
            return finding;
        }
        finding.status = 2;
        finding.reason = "vivo/iQOO 的 5.15.197，未精确命中 profile，Timer 可试";
        return finding;
    }

    private static Finding judgeOpenWindow(Finding finding, String str) {
        String lowerCase = Build.DEVICE == null ? "" : Build.DEVICE.toLowerCase(Locale.US);
        for (String str2 : OPENWINDOW_DEVICES) {
            if (lowerCase.equals(str2) || lowerCase.contains(str2)) {
                finding.status = 2;
                finding.reason = "本机代号 " + lowerCase + " 在开窗适配表内，只用开窗";
                return finding;
            }
        }
        for (String str3 : OPENWINDOW_KERNELS) {
            if (str.startsWith(str3)) {
                finding.status = 2;
                finding.reason = "内核 " + str + " 有开窗专用包（" + str3 + "）";
                return finding;
            }
        }
        finding.status = 1;
        StringBuilder sb = new StringBuilder("未命中开窗适配表（代号 ");
        if (lowerCase.isEmpty()) {
            lowerCase = "未知";
        }
        sb.append(lowerCase);
        sb.append("），可用通用入口但不保证");
        finding.reason = sb.toString();
        return finding;
    }

    private static Finding judgeBranchFix(Finding finding, String str) {
        int[] version = parseVersion(str);
        if (version == null) {
            finding.status = 1;
            finding.reason = "读不到内核版本号，无法比对 64560 的分支修复线";
            return finding;
        }
        int[] iArr = INTRO_64560;
        if (cmpVersion(version, iArr[0], iArr[1], iArr[2]) < 0) {
            finding.status = 0;
            finding.reason = "内核 " + str + " 早于 64560 的引入点 5.7，不受影响";
            return finding;
        }
        for (int[] iArr2 : BRANCH_FIX_64560) {
            if (version[0] == iArr2[0] && version[1] == iArr2[1]) {
                String str2 = iArr2[0] + "." + iArr2[1] + "." + iArr2[2];
                if (version[2] < iArr2[2]) {
                    finding.status = 2;
                    finding.reason = "内核 " + str + " < 修复线 " + str2 + "，仍带 UAF";
                } else {
                    finding.status = 0;
                    finding.reason = "内核 " + str + " ≥ 修复线 " + str2 + "，已修";
                }
                return finding;
            }
        }
        int[] iArr3 = MAINLINE_FIX_64560;
        if (cmpVersion(version, iArr3[0], iArr3[1], iArr3[2]) >= 0) {
            finding.status = 0;
            finding.reason = "内核 " + str + " 属主线 ≥ 7.2，已含 920f893f735e";
            return finding;
        }
        finding.status = 1;
        finding.reason = "分支 " + version[0] + "." + version[1] + " 不在公告修复表里，按 5.7 引入点推断仍可能受影响";
        return finding;
    }

    private static Finding judgeKernelRange(Probe probe, Finding finding, String str) {
        if (!baseVersionAtLeast(str, 4, 10)) {
            finding.status = 0;
            finding.reason = "内核主线低于 4.10，早于 xfrm-ESP 缺陷引入点";
            return finding;
        }
        boolean z = probe.buildMillis > 0;
        if (!z || probe.buildMillis >= cutoffMillis()) {
        }
        boolean z2 = probe.esp4 || probe.esp6 || probe.rxrpc;
        String str2 = "攻击面：" + probe.modulesText();
        if (!z) {
            finding.status = 1;
            finding.reason = "读不到内核构建日期，只能按版本判断；" + str2;
            return finding;
        }
        if (z2) {
            finding.status = 2;
            finding.reason = "内核构建于 " + probe.buildDateText() + "（版本在受影响区间）· " + str2 + " · userns " + probe.usernsText() + "；Android 上 SELinux 仍可能拦 unshare，桌面发行版可直接跑 PoC";
        } else {
            finding.status = 2;
            finding.reason = "内核构建于 " + probe.buildDateText() + "（版本在受影响区间）未探到 esp4/esp6/rxrpc 模块（多数内核为内置），仍可尝试 · userns " + probe.usernsText();
        }
        return finding;
    }

    private static long cutoffMillis() {
        Calendar calendar = Calendar.getInstance();
        calendar.clear();
        calendar.set(FIX_YEAR, 4, 10);
        return calendar.getTimeInMillis();
    }

    public static int ghostlockProfileCount() {
        return GHOSTLOCK_PROFILES.length;
    }

    public static int ghostkeyProfileCount() {
        return GHOSTKEY_PROFILES.length;
    }

    private static String readRelease() {
        try {
            StructUtsname structUtsnameUname = Os.uname();
            if (isReal(structUtsnameUname.release)) {
                return structUtsnameUname.release.trim();
            }
        } catch (Throwable unused) {
        }
        String property = System.getProperty("os.version");
        if (isReal(property)) {
            return property.trim();
        }
        String file = readFile("/proc/version");
        if (isReal(file)) {
            String[] strArrSplit = file.split("\\s+");
            return strArrSplit.length > 2 ? strArrSplit[2] : "—";
        }
        return "—";
    }

    private static String readKernelBuild() {
        try {
            StructUtsname structUtsnameUname = Os.uname();
            if (isReal(structUtsnameUname.version)) {
                return structUtsnameUname.version.trim();
            }
        } catch (Throwable unused) {
        }
        String file = readFile("/proc/version");
        return isReal(file) ? file : "—";
    }

    private static String readArch() {
        try {
            StructUtsname structUtsnameUname = Os.uname();
            if (isReal(structUtsnameUname.machine)) {
                return structUtsnameUname.machine.trim();
            }
        } catch (Throwable unused) {
        }
        String property = System.getProperty("os.arch");
        if (isReal(property)) {
            return property.trim();
        }
        return Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "—";
    }

    private static int readPageSize() {
        try {
            return (int) Os.sysconf(OsConstants._SC_PAGESIZE);
        } catch (Throwable unused) {
            return 0;
        }
    }

    private static String readSelinux() {
        String strTrim = readFile("/sys/fs/selinux/enforce").trim();
        if ("1".equals(strTrim)) {
            return "enforcing";
        }
        return "0".equals(strTrim) ? "permissive" : "—";
    }

    private static boolean modulePresent(String str) {
        try {
            if (new File("/sys/module/" + str).exists()) {
                return true;
            }
        } catch (Throwable unused) {
        }
        String file = readFile("/proc/modules");
        if (file.contains(str + " ")) {
            return true;
        }
        StringBuilder sb = new StringBuilder();
        sb.append(str);
        sb.append("\n");
        return file.contains(sb.toString());
    }

    private static boolean inRange43499(String str) {
        int[] version = parseVersion(str);
        if (version == null) {
            return false;
        }
        for (int[] iArr : VULN_43499_RANGES) {
            boolean z = cmpVersion(version, iArr[0], iArr[1], iArr[2]) >= 0;
            boolean z2 = cmpVersion(version, iArr[3], iArr[4], iArr[5]) < 0;
            if (z && z2) {
                return true;
            }
        }
        return false;
    }

    private static int[] parseVersion(String str) {
        if (str != null && !str.isEmpty()) {
            String[] strArrSplit = str.split("-")[0].split("\\.");
            try {
                return new int[]{Integer.parseInt(strArrSplit[0]), strArrSplit.length > 1 ? Integer.parseInt(strArrSplit[1]) : 0, strArrSplit.length > 2 ? Integer.parseInt(strArrSplit[2]) : 0};
            } catch (Throwable unused) {
            }
        }
        return null;
    }

    private static int cmpVersion(int[] iArr, int i2, int i3, int i4) {
        int i5 = iArr[0];
        if (i5 != i2) {
            return i5 < i2 ? -1 : 1;
        }
        int i6 = iArr[1];
        if (i6 != i3) {
            return i6 < i3 ? -1 : 1;
        }
        int i7 = iArr[2];
        if (i7 != i4) {
            return i7 < i4 ? -1 : 1;
        }
        return 0;
    }

    private static String targetHint43499() {
        String lowerCase = Build.DEVICE == null ? "" : Build.DEVICE.toLowerCase(Locale.US);
        String upperCase = Build.ID == null ? "" : Build.ID.toUpperCase(Locale.US);
        for (String str : TARGET_DEVICES_43499) {
            if (lowerCase.contains(str)) {
                StringBuilder sb = new StringBuilder();
                sb.append(str);
                sb.append(upperCase.isEmpty() ? "" : " · " + upperCase);
                return sb.toString();
            }
        }
        return "无现成 target（需 generate_target.py）";
    }

    private static long parseIsoDate(String str) {
        if (str == null) {
            return 0L;
        }
        try {
            SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            simpleDateFormat.setLenient(false);
            Date date = simpleDateFormat.parse(str.trim());
            if (date == null) {
                return 0L;
            }
            return date.getTime();
        } catch (Throwable unused) {
            return 0L;
        }
    }

    private static long parseKernelDate(String str) {
        if (str == null) {
            return 0L;
        }
        Matcher matcher = KERNEL_DATE.matcher(str);
        if (!matcher.find()) {
            return 0L;
        }
        int i2 = 0;
        while (true) {
            String[] strArr = MONTHS;
            if (i2 >= strArr.length) {
                i2 = -1;
                break;
            }
            if (strArr[i2].equals(matcher.group(1))) {
                break;
            }
            i2++;
        }
        if (i2 < 0) {
            return 0L;
        }
        try {
            int i3 = Integer.parseInt(matcher.group(2));
            int i4 = Integer.parseInt(matcher.group(3));
            Calendar calendar = Calendar.getInstance();
            calendar.clear();
            calendar.set(i4, i2, i3);
            return calendar.getTimeInMillis();
        } catch (Throwable unused) {
            return 0L;
        }
    }

    private static boolean baseVersionAtLeast(String str, int i2, int i3) {
        if (str == null || str.isEmpty()) {
            return false;
        }
        String[] strArrSplit = str.split("[.-]");
        try {
            int i4 = Integer.parseInt(strArrSplit[0]);
            return i4 > i2 || (i4 == i2 && (strArrSplit.length > 1 ? Integer.parseInt(strArrSplit[1]) : 0) >= i3);
        } catch (Throwable unused) {
            return false;
        }
    }

    private static void readTarget(Context context, ExploitCatalog.Entry entry, Finding finding) {
        if (!entry.hasTarget()) {
            finding.targetInstalled = false;
            return;
        }
        try {
            PackageInfo packageInfo = context.getPackageManager().getPackageInfo(entry.packageName, 0);
            finding.targetInstalled = true;
            finding.targetVersion = packageInfo.versionName == null ? "" : packageInfo.versionName;
            finding.targetVersionCode = packageInfo.versionCode;
        } catch (Throwable unused) {
            finding.targetInstalled = false;
        }
    }

    private static boolean isInstalled(Context context, String str) {
        try {
            context.getPackageManager().getPackageInfo(str, 0);
            return true;
        } catch (Throwable unused) {
            return false;
        }
    }

    private static boolean anyInstalled(Context context, String[] strArr) {
        for (String str : strArr) {
            if (isInstalled(context, str)) {
                return true;
            }
        }
        return false;
    }

    private static String matchProfile(String str, String[] strArr) {
        if (!isReal(str)) {
            return null;
        }
        for (String str2 : strArr) {
            if (str2.equals(str)) {
                return str2;
            }
        }
        String strSubstring = str.endsWith("-4k") ? str.substring(0, str.length() - 3) : str + "-4k";
        for (String str3 : strArr) {
            if (str3.equals(strSubstring)) {
                return str3;
            }
        }
        return null;
    }

    private static String firstFamily(String str, String[] strArr) {
        if (str != null && !str.isEmpty()) {
            for (String str2 : strArr) {
                if (familyOf(str2).equals(str)) {
                    return str2;
                }
            }
        }
        return null;
    }

    private static String familyOf(String str) {
        if (!isReal(str)) {
            return "";
        }
        String[] strArrSplit = str.split("-");
        StringBuilder sb = new StringBuilder();
        if (strArrSplit.length > 0) {
            String[] strArrSplit2 = strArrSplit[0].split("\\.");
            sb.append(strArrSplit2[0]);
            if (strArrSplit2.length > 1) {
                sb.append('.');
                sb.append(strArrSplit2[1]);
            }
        }
        for (int i2 = 1; i2 < strArrSplit.length; i2++) {
            if (strArrSplit[i2].startsWith("android")) {
                sb.append('-');
                sb.append(strArrSplit[i2]);
                break;
            }
        }
        return sb.toString();
    }

    private static String normalize(String str) {
        if (str == null) {
            return "";
        }
        String strTrim = str.trim();
        while (strTrim.endsWith("+")) {
            strTrim = strTrim.substring(0, strTrim.length() - 1).trim();
        }
        return strTrim;
    }

    private static boolean isArm64(String str) {
        if (str == null) {
            return false;
        }
        String lowerCase = str.toLowerCase();
        return lowerCase.contains("aarch64") || lowerCase.contains("arm64");
    }

    private static String join(String[] strArr) {
        if (strArr == null || strArr.length == 0) {
            return "—";
        }
        StringBuilder sb = new StringBuilder();
        for (int i2 = 0; i2 < strArr.length; i2++) {
            if (i2 > 0) {
                sb.append(", ");
            }
            sb.append(strArr[i2]);
        }
        return sb.toString();
    }

    private static String readFile(String str) {
        StringBuilder sb = new StringBuilder();
        try {
            BufferedReader bufferedReader = new BufferedReader(new FileReader(str));
            try {
                char[] cArr = new char[512];
                while (true) {
                    int i2 = bufferedReader.read(cArr);
                    if (i2 < 0 || sb.length() >= 4096) {
                        break;
                    }
                    sb.append(cArr, 0, i2);
                    return sb.toString().trim();
                }
                bufferedReader.close();
            } catch (Throwable th) {
                try {
                    bufferedReader.close();
                } catch (Throwable th2) {
                    th.addSuppressed(th2);
                }
                throw th;
            }
        } catch (Throwable unused) {
        }
        return sb.toString().trim();
    }

    private static boolean isReal(String str) {
        return (str == null || str.trim().isEmpty() || "—".equals(str.trim())) ? false : true;
    }
}
