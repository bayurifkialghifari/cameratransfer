package com.karuhundeveloper.cameratransfer.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.karuhundeveloper.cameratransfer.R
import com.karuhundeveloper.cameratransfer.codec.BlockState
import com.karuhundeveloper.cameratransfer.codec.TransferProfile
import com.karuhundeveloper.cameratransfer.ui.theme.AirGapTheme
import kotlin.math.roundToInt

/**
 * AirGapStream brand mark: Swiss minimalist optical viewfinder — matte Signal Vermilion tile,
 * 4 crisp corner brackets, and two interlocking white/obsidian planes separated by an air gap.
 */
@Composable
fun AirGapMark(
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        drawRoundRect(
            color = Color(0xFFD1431B),
            topLeft = Offset(0f, 0f),
            size = Size(w, h),
            cornerRadius = CornerRadius(w * 0.22f, w * 0.22f),
        )

        val fg = Color(0xFFFAFAF8)
        val dark = Color(0xFF141416)
        val sw = w * 0.052f
        val stroke = Stroke(width = sw, cap = StrokeCap.Butt, join = StrokeJoin.Miter)
        val pad = w * 0.19f
        val arm = w * 0.16f

        val brackets = Path().apply {
            moveTo(pad, pad + arm); lineTo(pad, pad); lineTo(pad + arm, pad)
            moveTo(w - pad - arm, pad); lineTo(w - pad, pad); lineTo(w - pad, pad + arm)
            moveTo(w - pad, h - pad - arm); lineTo(w - pad, h - pad); lineTo(w - pad - arm, h - pad)
            moveTo(pad + arm, h - pad); lineTo(pad, h - pad); lineTo(pad, h - pad - arm)
        }
        drawPath(brackets, color = fg, style = stroke)

        // Top-left white L-plane (screen transmitter)
        val tlPlane = Path().apply {
            moveTo(w * 0.29f, h * 0.29f)
            lineTo(w * 0.56f, h * 0.29f)
            lineTo(w * 0.56f, h * 0.415f)
            lineTo(w * 0.415f, h * 0.415f)
            lineTo(w * 0.415f, h * 0.56f)
            lineTo(w * 0.29f, h * 0.56f)
            close()
        }
        drawPath(tlPlane, color = fg)

        // Center obsidian node + bottom-right L-plane (camera receiver)
        drawRect(
            color = dark,
            topLeft = Offset(w * 0.455f, h * 0.455f),
            size = Size(w * 0.125f, h * 0.125f),
        )
        val brPlane = Path().apply {
            moveTo(w * 0.61f, h * 0.455f)
            lineTo(w * 0.71f, h * 0.455f)
            lineTo(w * 0.71f, h * 0.71f)
            lineTo(w * 0.455f, h * 0.71f)
            lineTo(w * 0.455f, h * 0.61f)
            lineTo(w * 0.61f, h * 0.61f)
            close()
        }
        drawPath(brPlane, color = dark)
    }
}

/** Smooth 3-option segmented pill for Robust / Balanced / Turbo profiles. */
@Composable
fun ProfileSegmentedPill(
    selected: TransferProfile,
    enabled: Boolean,
    onSelect: (TransferProfile) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AirGapTheme.palette
    val items = TransferProfile.entries
    val selectedIndex = items.indexOf(selected).coerceAtLeast(0)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(23.dp))
            .background(palette.surfaceMuted)
            .padding(4.dp),
    ) {
        val segWidth = maxWidth / items.size
        val thumbOffset by animateDpAsState(
            targetValue = segWidth * selectedIndex,
            animationSpec = spring(stiffness = 500f, dampingRatio = 0.85f),
            label = "profileThumb",
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(thumbOffset.toPx().roundToInt(), 0) }
                .fillMaxHeight()
                .fillMaxWidth(1f / items.size)
                .shadow(elevation = 1.dp, shape = RoundedCornerShape(19.dp))
                .clip(RoundedCornerShape(19.dp))
                .background(palette.surface),
        )

        Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            items.forEach { profile ->
                val isSelected = profile == selected
                val textColor by animateColorAsState(
                    targetValue = when {
                        isSelected -> palette.accent
                        else -> palette.muted
                    },
                    label = "profileTextColor",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(19.dp))
                        .clickable(enabled = enabled) { onSelect(profile) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = profileLabel(profile),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = textColor,
                    )
                }
            }
        }
    }
}

@Composable
fun profileLabel(profile: TransferProfile): String = when (profile) {
    TransferProfile.ROBUST -> stringResource(R.string.profile_robust)
    TransferProfile.BALANCED -> stringResource(R.string.profile_balanced)
    TransferProfile.TURBO -> stringResource(R.string.profile_turbo)
}

/**
 * Renders real per-block Fountain solver state:
 *   MISSING  -> muted track
 *   EQUATION -> soft indigo (captured linearly independent GF(2) row)
 *   SOLVED   -> solid accent/success
 */
@Composable
fun BlockCoverageStrip(
    blockStates: ByteArray,
    modifier: Modifier = Modifier,
) {
    val palette = AirGapTheme.palette
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(palette.surfaceMuted),
    ) {
        val count = blockStates.size
        if (count <= 0) return@Canvas
        val w = size.width
        val h = size.height
        val bins = minOf(count, 120)
        val binW = w / bins.toFloat()

        for (i in 0 until bins) {
            val start = (i * count) / bins
            val end = maxOf(start + 1, ((i + 1) * count) / bins)
            var hasSolved = false
            var hasEq = false
            var allSolved = true
            for (b in start until minOf(end, count)) {
                when (blockStates[b]) {
                    BlockState.SOLVED -> hasSolved = true
                    BlockState.EQUATION -> {
                        hasEq = true
                        allSolved = false
                    }
                    else -> allSolved = false
                }
            }
            val color = when {
                allSolved && hasSolved -> palette.success
                hasSolved -> palette.accent
                hasEq -> palette.accent.copy(alpha = 0.45f)
                else -> Color.Transparent
            }
            if (color != Color.Transparent) {
                drawRect(
                    color = color,
                    topLeft = Offset(i * binW, 0f),
                    size = Size(maxOf(1f, binW - 0.5f), h),
                )
            }
        }
    }
}
