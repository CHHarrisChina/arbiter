package com.Harris.DSH.Arbiter.chainrunner

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ChainRunner 虚拟模拟演示（dry-run）。
 *
 * 覆盖三种预检闸门 + 完整流程，验证「提权前不出门就拦下」的逻辑正确性。
 */
class ChainRunnerDryRunTest {

    private fun spec() = ChainSpec(
        format = 1,
        chainId = "98260-prague-kairos",
        cve = "CVE-2026-98260",
        platform = "prague",
        trigger = "timer-uaf",
        deviceClass = DeviceClass.Generic,
        koLoad = KoLoadMode.DirectPatch,
        slideSource = SlideSource.RbEraseControlledWrite,
        symResolution = SymResolution.Dynamic,
        execEnv = ExecEnv.AdbShell,
        calibration = CalibrationSpec(enabled = false, profileTemplate = null),
        exploit = ExploitSpec(binary = "libexploit.so", deployPath = "/data/local/tmp/arbiter/exploit"),
        ko = KoSpec(inject = KoInject.SymbolPatch, symTable = "offsets.conf"),
        managers = mapOf("me.weishu.kernelsu" to ManagerSpec("kernelsu.ko", "3.3.1")),
        env = mapOf("PRAGUE_NO_SHELL" to "1"),
        judge = JudgeSpec(success = listOf("KSU_LOAD_PASS")),
    )

    private fun table(release: String) = OffsetTable(
        kernelRelease = release,
        symbols = mapOf(
            "init_cred" to 0x1000L,
            "commit_creds" to 0x2000L,
            "selinux_state" to 0x3000L,
        ),
    )

    private fun scanner(vararg managers: ManagerCandidate) = object : ManagerScanner {
        override suspend fun scan(): List<ManagerCandidate> = managers.toList()
    }

    private val resolver = object : SymbolResolver {
        override suspend fun resolve(name: String): Long? = null
        override suspend fun memberOffset(struct: String, member: String): Int? = null
    }

    private val kernel = "6.12.69-android16-6-g586bfab1b9c5-abogki536749445-4k"

    private fun runner(managers: List<ManagerCandidate>) =
        ChainRunner(null, resolver, scanner(*managers.toTypedArray()))

    @Test
    fun `dry-run 完整流程通过`() = runBlocking {
        val log = mutableListOf<String>()
        val listener = StageListener { _, msg -> log.add(msg) }
        val manager = ManagerCandidate("me.weishu.kernelsu", "KernelSU", true, true)

        val result = runner(listOf(manager)).run(
            spec(), RunMode.DryRun, kernel, table(kernel),
            FragmentCheck(FragmentVerdict.Clean, 0, "slab 状态干净（active=0），可提权"),
            KoRoute.StaticKo, listener,
        )

        assertTrue(result.success)
        assertEquals(ChainStage.Done, result.stage)
        val joined = log.joinToString("\n")
        assertTrue("应命中偏移表", joined.contains("偏移表匹配"))
        assertTrue("应扫描到管理器", joined.contains("KernelSU"))
        assertTrue("应走到 dry-run 完成", joined.contains("虚拟模拟完成"))
        println("===== dry-run 完整流程日志 =====")
        log.forEach { println(it) }
    }

    @Test
    fun `偏移表空缺 → 预检失败（防死机）`() = runBlocking {
        val log = mutableListOf<String>()
        val listener = StageListener { _, msg -> log.add(msg) }
        val manager = ManagerCandidate("me.weishu.kernelsu", "KernelSU", true, true)

        val result = runner(listOf(manager)).run(
            spec(), RunMode.DryRun, kernel, null,  // 偏移表空缺
            FragmentCheck(FragmentVerdict.Clean, 0, ""),
            KoRoute.StaticKo, listener,
        )

        assertFalse(result.success)
        assertEquals(ChainStage.Preflight, result.stage)
        assertTrue(log.joinToString("\n").contains("禁止提权（防死机）"))
        println("===== 偏移表空缺 =====")
        log.forEach { println(it) }
    }

    @Test
    fun `偏移表 release 不匹配 → 预检失败`() = runBlocking {
        val log = mutableListOf<String>()
        val listener = StageListener { _, msg -> log.add(msg) }
        val manager = ManagerCandidate("me.weishu.kernelsu", "KernelSU", true, true)
        val wrong = table("6.12.58-android16-6-g0000000000000-abogki000000000-4k")

        val result = runner(listOf(manager)).run(
            spec(), RunMode.DryRun, kernel, wrong,
            FragmentCheck(FragmentVerdict.Clean, 0, ""),
            KoRoute.StaticKo, listener,
        )

        assertFalse(result.success)
        assertTrue(log.joinToString("\n").contains("不匹配"))
        println("===== release 不匹配 =====")
        log.forEach { println(it) }
    }

    @Test
    fun `内存碎片 → 预检失败`() = runBlocking {
        val log = mutableListOf<String>()
        val listener = StageListener { _, msg -> log.add(msg) }
        val manager = ManagerCandidate("me.weishu.kernelsu", "KernelSU", true, true)

        val result = runner(listOf(manager)).run(
            spec(), RunMode.DryRun, kernel, table(kernel),
            FragmentCheck(FragmentVerdict.Fragmented, 17, "检测到 17 个残留对象，内存碎片未清理"),
            KoRoute.StaticKo, listener,
        )

        assertFalse(result.success)
        assertTrue(log.joinToString("\n").contains("残留对象"))
        println("===== 内存碎片 =====")
        log.forEach { println(it) }
    }

    @Test
    fun `无管理器 → 预检失败`() = runBlocking {
        val log = mutableListOf<String>()
        val listener = StageListener { _, msg -> log.add(msg) }

        val result = runner(emptyList()).run(
            spec(), RunMode.DryRun, kernel, table(kernel),
            FragmentCheck(FragmentVerdict.Clean, 0, ""),
            KoRoute.StaticKo, listener,
        )

        assertFalse(result.success)
        assertTrue(log.joinToString("\n").contains("未检测到"))
        println("===== 无管理器 =====")
        log.forEach { println(it) }
    }
}
