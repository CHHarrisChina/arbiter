package com.Harris.DSH.Arbiter.chainrunner

/**
 * 内存碎片检测 —— 提权前预检，目的是提高 98260（slab UAF）的命中率。
 *
 * 不是看内存占用率，而是看「上一次失败残留在 slab 里的悬空对象」：
 *  - 98260 的 UAF 依赖干净的 posix_timers_cache；
 *  - 上次失败（触发没命中 / panic / 中断）会把悬空节点留在 slab 里，污染状态；
 *  - active_objs 异常多 = 有残留碎片，此时硬提权命中率极低，甚至 panic。
 *
 * 检测策略：
 *  - active_objs > 阈值 → Fragmented（建议排空/重启）
 *  - active_objs ≤ 阈值 → Clean（可提权）
 *  - 读不到 slab → Unknown（降级放行，不阻塞）
 */

/** slab 缓存状态（posix_timers_cache）。 */
data class SlabState(
    val activeObjs: Long?,
    val numObjs: Long?,
) {
    val known: Boolean get() = activeObjs != null && numObjs != null
}

/** 碎片判定结果。 */
enum class FragmentVerdict {
    /** 干净，可提权。 */
    Clean,

    /** 有碎片，建议排空/重启后再提权。 */
    Fragmented,

    /** 无法检测，降级放行（不阻塞）。 */
    Unknown,
}

/** 碎片检测结论。 */
data class FragmentCheck(
    val verdict: FragmentVerdict,
    val activeObjs: Long?,
    val detail: String,
)

object MemoryFragmentProbe {

    /** posix_timers_cache 的 active_objs 超过该值视为有残留碎片。 */
    private const val ACTIVE_THRESHOLD = 4L

    /**
     * 判定 slab 状态（纯函数，便于单测）。
     *
     * @param state 读到的 slab 状态
     */
    fun check(state: SlabState): FragmentCheck {
        if (!state.known) {
            return FragmentCheck(FragmentVerdict.Unknown, null, "无法读取 slab 状态，跳过碎片检测")
        }
        val active = state.activeObjs!!
        val verdict = if (active > ACTIVE_THRESHOLD) {
            FragmentVerdict.Fragmented
        } else {
            FragmentVerdict.Clean
        }
        val detail = if (verdict == FragmentVerdict.Fragmented) {
            "检测到 $active 个残留对象，内存碎片未清理，建议重启手机后再提权"
        } else {
            "slab 状态干净（active=$active），可提权"
        }
        return FragmentCheck(verdict, active, detail)
    }

    /**
     * 解析 shell 读到的 raw 文本为 SlabState。
     *
     * 输入是 `cat /sys/kernel/slab/posix_timers_cache/active_objs num_objs` 的输出，
     * 或者两行文本。解析失败返回 unknown。
     */
    fun parse(raw: String?): SlabState {
        if (raw.isNullOrBlank()) return SlabState(null, null)
        val nums = raw.trim().split(Regex("\\s+")).mapNotNull { it.toLongOrNull() }
        return when {
            nums.size >= 2 -> SlabState(nums[0], nums[1])
            nums.size == 1 -> SlabState(nums[0], null)
            else -> SlabState(null, null)
        }
    }

    /** 生成读取 slab 状态的 shell 命令。 */
    const val SLAB_PATH = "/sys/kernel/slab/posix_timers_cache"
    const val READ_COMMAND =
        "cat $SLAB_PATH/active_objs $SLAB_PATH/num_objs 2>/dev/null"
}
