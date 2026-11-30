package com.Harris.DSH.Arbiter

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 提权罗盘 —— 环形漏洞链选择器，替代横条列表。
 *
 * 视觉隐喻：提权 = 给中心「核心」注入能量。
 *  - 中心：液态玻璃核心，显示可用链数量与内核
 *  - 内圈：可用链（Ready），主题色发光 + 呼吸动画，可点击
 *  - 中圈：未适配（NotPorted），琥珀色半透明
 *  - 外圈：已修复/不支持，灰色熄灭
 *  - 底部：玄戒等自研芯片独立子链，胶囊区物理分隔
 */
@Composable
fun ChainCompass(
    metas: List<CveMeta>,
    states: Map<String, ChainState>,
    notes: Map<String, String>,
    dedicated: List<DedicatedMeta>,
    kernelRelease: String,
    c: ArbColors,
    onSelect: (CveMeta) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ready = metas.filter { states[it.id] == ChainState.Ready }
    val notPorted = metas.filter { states[it.id] == ChainState.NotPorted }
    val dead = metas.filter {
        val s = states[it.id]
        s == ChainState.Fixed || s == ChainState.Unsupported
    }

    var selected by remember { mutableStateOf<CveMeta?>(null) }
    val density = LocalDensity.current

    // 呼吸动画（可用节点光晕）
    val pulse = rememberInfiniteTransition(label = "compassPulse")
    val glow by pulse.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glow",
    )

    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier.fillMaxWidth().height(320.dp),
            contentAlignment = Alignment.Center,
        ) {
            val ringReady = with(density) { 66.dp.toPx() }
            val ringNot = with(density) { 92.dp.toPx() }
            val ringDead = with(density) { 118.dp.toPx() }
            val nodeR = with(density) { 23.dp.toPx() }
            val coreRadius = with(density) { 42.dp.toPx() }

            // 轨道圆环 + 中心玻璃底座
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val track = c.sub.copy(alpha = 0.18f)
                drawCircle(track, radius = ringReady, center = center, style = Stroke(1.5.dp.toPx()))
                drawCircle(track.copy(alpha = 0.12f), radius = ringNot, center = center, style = Stroke(1.dp.toPx()))
                drawCircle(track.copy(alpha = 0.07f), radius = ringDead, center = center, style = Stroke(1.dp.toPx()))
                drawCircle(c.accent.copy(alpha = 0.10f), radius = coreRadius + 6.dp.toPx(), center = center)
            }

            // 节点：对齐 Box 中心后偏移，使节点中心落在轨道上
            fun nodeMod(ringPx: Float, ang: Float) = Modifier
                .align(Alignment.Center)
                .offset {
                    IntOffset(
                        (ringPx * cos(ang) - nodeR).roundToInt(),
                        (ringPx * sin(ang) - nodeR).roundToInt(),
                    )
                }

            ready.forEachIndexed { i, meta ->
                CompassNode(
                    meta, ChainState.Ready, glow, c,
                    nodeMod(ringReady, angleOf(i, ready.size)),
                ) { selected = meta }
            }
            notPorted.forEachIndexed { i, meta ->
                CompassNode(meta, ChainState.NotPorted, 0f, c, nodeMod(ringNot, angleOf(i, notPorted.size))) {}
            }
            dead.forEachIndexed { i, meta ->
                val st = states[meta.id] ?: ChainState.Unsupported
                CompassNode(meta, st, 0f, c, nodeMod(ringDead, angleOf(i, dead.size))) {}
            }

            // 中心核心
            CompassCore(kernelRelease, ready.size, c, Modifier.align(Alignment.Center))
        }

        // 选中详情 + 执行入口
        val sel = selected
        if (sel != null && states[sel.id] == ChainState.Ready) {
            Spacer(Modifier.height(10.dp))
            ChainDetail(sel, notes[sel.id] ?: "", c, onSelect)
        }

        // 玄戒独立子链（自研芯片专用）
        if (dedicated.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            DedicatedSection(dedicated, c)
        }
    }
}

/** 从顶部开始顺时针的第 index 个角度 */
private fun angleOf(index: Int, count: Int): Float {
    if (count <= 0) return 0f
    return (index.toFloat() / count) * 2f * PI.toFloat() - PI.toFloat() / 2f
}

/** 罗盘节点：圆形，状态决定发光/灰暗 */
@Composable
private fun CompassNode(
    meta: CveMeta,
    state: ChainState,
    glow: Float,
    c: ArbColors,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val color = when (state) {
        ChainState.Ready -> c.accent
        ChainState.NotPorted -> WARN
        else -> c.sub
    }
    val alpha = when (state) {
        ChainState.Ready -> 1f
        ChainState.NotPorted -> 0.55f
        else -> 0.30f
    }
    val clickable = state == ChainState.Ready

    Box(
        modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.10f * alpha))
            .border(1.5.dp, color.copy(alpha = 0.55f * alpha), CircleShape)
            .then(
                if (clickable) {
                    Modifier
                        .shadow((10 * glow).dp, CircleShape, clip = false)
                        .clickable { onClick() }
                } else Modifier
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                meta.id.removePrefix("CVE-2026-"),
                color = color.copy(alpha = alpha),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                if (state == ChainState.Ready) "可用" else state.label,
                color = color.copy(alpha = alpha * 0.85f),
                fontSize = 6.5.sp,
            )
        }
    }
}

/** 中心核心：液态玻璃圆盘 */
@Composable
private fun CompassCore(
    kernelRelease: String,
    readyCount: Int,
    c: ArbColors,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .size(88.dp)
            .clip(CircleShape)
            .background(if (c.isDark) Color(0x2EFFFFFF) else Color(0xB8FFFFFF))
            .border(1.dp, Color.White.copy(alpha = if (c.isDark) 0.25f else 0.7f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (readyCount > 0) "$readyCount" else "—",
                color = if (readyCount > 0) c.accent else c.sub,
                fontSize = 26.sp,
                fontWeight = FontWeight.Black,
            )
            Text("可用链", color = c.sub, fontSize = 9.sp)
            Spacer(Modifier.height(3.dp))
            Text(
                kernelRelease.take(16),
                color = c.sub.copy(alpha = 0.8f),
                fontSize = 6.5.sp,
            )
        }
    }
}

/** 选中链的详情 + 执行入口 */
@Composable
private fun ChainDetail(
    meta: CveMeta,
    note: String,
    c: ArbColors,
    onSelect: (CveMeta) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.accent.copy(alpha = 0.10f))
            .border(1.dp, c.accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        Text(meta.id, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(3.dp))
        Text("${meta.title} · ${meta.kernelRange}", color = c.sub, fontSize = 11.sp, fontFamily = KernelFont)
        if (note.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(note, color = c.sub.copy(alpha = 0.85f), fontSize = 10.5.sp, lineHeight = 15.sp)
        }
        Spacer(Modifier.height(10.dp))
        ArbButton("执行提权 →", c.accent, Modifier.fillMaxWidth().height(46.dp)) {
            onSelect(meta)
        }
    }
}

/** 玄戒独立子链（自研芯片专用） */
@Composable
private fun DedicatedSection(
    dedicated: List<DedicatedMeta>,
    c: ArbColors,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.cardSolid.copy(alpha = 0.6f))
            .border(1.dp, c.sub.copy(alpha = 0.2f), RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        Text("独立子链 · 自研芯片", color = c.sub, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        dedicated.forEach { d ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(c.sub.copy(alpha = 0.5f)))
                Spacer(Modifier.width(8.dp))
                Text(d.name, color = c.text, fontSize = 12.5.sp)
                Spacer(Modifier.weight(1f))
                Text(d.apk, color = c.sub, fontSize = 10.sp)
            }
        }
    }
}
