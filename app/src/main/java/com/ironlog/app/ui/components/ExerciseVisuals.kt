package com.ironlog.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.media.ExerciseMediaCatalog
import com.ironlog.app.data.model.MovementAnimationType
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.MuscleRank
import com.ironlog.app.ui.theme.BrandBlue
import com.ironlog.app.ui.theme.DropSetPurple
import com.ironlog.app.ui.theme.EmeraldGreen
import com.ironlog.app.ui.theme.FailureRed
import com.ironlog.app.ui.theme.GoldPr
import com.ironlog.app.ui.theme.WarmupAmber
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

fun muscleAccentColor(group: MuscleGroup): Color = when (group) {
    MuscleGroup.CHEST -> Color(0xFF2F81F7)
    MuscleGroup.BACK -> Color(0xFF2EA043)
    MuscleGroup.SHOULDERS -> Color(0xFFD29922)
    MuscleGroup.BICEPS -> Color(0xFFA371F7)
    MuscleGroup.TRICEPS -> Color(0xFFE06C75)
    MuscleGroup.FOREARMS -> Color(0xFF56B6C2)
    MuscleGroup.QUADS, MuscleGroup.LEGS -> Color(0xFF3FB950)
    MuscleGroup.HAMSTRINGS -> Color(0xFF39C5CF)
    MuscleGroup.GLUTES -> Color(0xFFF778BA)
    MuscleGroup.CALVES -> Color(0xFF79C0FF)
    MuscleGroup.CORE -> Color(0xFFFFA657)
    MuscleGroup.FULL_BODY -> Color(0xFF58A6FF)
    MuscleGroup.CARDIO -> Color(0xFFF85149)
}

@Composable
fun ExerciseMovementIcon(
    exercise: ExerciseEntity,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    val context = LocalContext.current
    val accent = muscleAccentColor(exercise.muscleGroup)
    val bg = accent.copy(alpha = 0.15f)
    val muted = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
    val tintColor = MaterialTheme.colorScheme.onSurface
    val thumbUrl = remember(exercise.id, exercise.name, exercise.equipment, exercise.muscleGroup, exercise.movementType) {
        ExerciseMediaCatalog.resolveImageUrls(context, exercise).firstOrNull()
    }
    var svgLoaded by remember(thumbUrl) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        // Fallback vector icon shown only while loading or offline
        if (!svgLoaded) {
            Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                drawMovementPose(
                    type = exercise.movementType,
                    phase = 0.65f,
                    bodyColor = muted,
                    accentColor = accent,
                    secondaryColor = accent.copy(alpha = 0.5f),
                    compact = true
                )
            }
        }
        if (thumbUrl != null) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(thumbUrl)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .crossfade(true)
                    .build(),
                contentDescription = exercise.name,
                contentScale = ContentScale.Fit,
                colorFilter = ColorFilter.tint(tintColor),
                onSuccess = { svgLoaded = true },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(3.dp)
            )
        }
    }
}

@Composable
fun ExerciseFormAnimationCard(
    exercise: ExerciseEntity,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val imageUrls = remember(exercise.id, exercise.name, exercise.equipment, exercise.muscleGroup, exercise.movementType) {
        ExerciseMediaCatalog.resolveImageUrls(context, exercise)
    }

    var isPaused by remember(exercise.id) { mutableStateOf(false) }
    var activeFrameIdx by remember(exercise.id) { mutableIntStateOf(0) }
    var firstLoaded by remember(imageUrls) { mutableStateOf(false) }
    var firstFailed by remember(imageUrls) { mutableStateOf(false) }

    LaunchedEffect(imageUrls, isPaused) {
        if (imageUrls.size >= 2 && !isPaused) {
            val sequence = if (imageUrls.size >= 3) listOf(0, 1, 2, 1) else listOf(0, 1)
            var step = 0
            while (true) {
                activeFrameIdx = sequence[step % sequence.size]
                delay(650L)
                step++
            }
        }
    }

    val transition = rememberInfiniteTransition(label = "exercise_anim")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "movement_phase"
    )

    val primaryColor = muscleAccentColor(exercise.muscleGroup)
    val secondaryColor = exercise.effectiveMuscleRanks().getOrNull(1)
        ?.let { muscleAccentColor(it.muscleGroup) }
        ?: WarmupAmber
    val bodyColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
    val tintColor = MaterialTheme.colorScheme.onSurface
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)

    val hasOnlineDemo = imageUrls.isNotEmpty() && !firstFailed

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Exercise Guide • ${exercise.equipment.displayName}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (exercise.isUnilateral) {
                        TagChip(text = "L + R", color = DropSetPurple)
                    }
                    if (exercise.usesBodyweight) {
                        TagChip(
                            text = "${(exercise.bodyweightFactor * 100).toInt()}% BW",
                            color = EmeraldGreen
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                primaryColor.copy(alpha = 0.12f),
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            )
                        )
                    )
                    .clickable(enabled = hasOnlineDemo && imageUrls.size >= 2) {
                        isPaused = !isPaused
                    }
            ) {
                // Fallback vector canvas (hidden once transparent SVG loads)
                if (!hasOnlineDemo || !firstLoaded) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                        val floorY = size.height * 0.9f
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, floorY),
                            end = Offset(size.width, floorY),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        for (i in 1..3) {
                            val y = size.height * (i * 0.22f)
                            drawLine(
                                color = gridColor.copy(alpha = 0.4f),
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1.dp.toPx()
                            )
                        }

                        drawMovementPose(
                            type = exercise.movementType,
                            phase = phase,
                            bodyColor = bodyColor,
                            accentColor = primaryColor,
                            secondaryColor = secondaryColor,
                            compact = false
                        )
                    }
                }

                if (hasOnlineDemo) {
                    imageUrls.forEachIndexed { idx, frameUrl ->
                        val frameAlpha by animateFloatAsState(
                            targetValue = if (activeFrameIdx == idx) 1f else 0f,
                            animationSpec = tween(durationMillis = 200),
                            label = "svg_frame_$idx"
                        )
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(frameUrl)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .build(),
                            contentDescription = "${exercise.name} frame ${idx + 1}",
                            contentScale = ContentScale.Fit,
                            colorFilter = ColorFilter.tint(tintColor),
                            onSuccess = { if (idx == 0) firstLoaded = true },
                            onError = { if (idx == 0) firstFailed = true },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp)
                                .alpha(frameAlpha)
                        )
                    }

                    if (firstLoaded && imageUrls.size >= 2) {
                        val total = imageUrls.size
                        val phaseName = when {
                            activeFrameIdx == 0 -> "Start"
                            activeFrameIdx == total - 1 -> "Peak"
                            else -> "Mid"
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.62f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "${activeFrameIdx + 1} / $total • $phaseName",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.62f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = if (isPaused) "Play" else "Pause",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MuscleRankBreakdownCard(
    ranks: List<MuscleRank>,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Muscle Activation Rank",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Ranked from hardest-hit primary target (#1) to supporting stabilizers",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            ranks.sortedBy { it.rank }.forEach { item ->
                val badgeColor = when (item.rank) {
                    1 -> GoldPr
                    2 -> BrandBlue
                    3 -> EmeraldGreen
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val barColor = muscleAccentColor(item.muscleGroup)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(badgeColor.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "#${item.rank}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = badgeColor
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = item.muscleGroup.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (item.rank == 1) FontWeight.Bold else FontWeight.Medium
                            )
                            Text(
                                text = "${item.activationPercent}%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = barColor
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { (item.activationPercent / 100f).coerceIn(0.05f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = barColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawMovementPose(
    type: MovementAnimationType,
    phase: Float,
    bodyColor: Color,
    accentColor: Color,
    secondaryColor: Color,
    compact: Boolean
) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val stroke = if (compact) 2.3.dp.toPx() else 5.dp.toPx()
    val equipStroke = if (compact) 2.5.dp.toPx() else 4.5.dp.toPx()
    val headR = if (compact) w * 0.11f else h * 0.085f
    val glowR = if (compact) w * 0.14f else h * 0.13f

    fun limb(a: Offset, b: Offset, color: Color = bodyColor, width: Float = stroke) {
        drawLine(color = color, start = a, end = b, strokeWidth = width, cap = StrokeCap.Round)
    }

    fun glow(pt: Offset, color: Color = accentColor) {
        if (!compact) {
            drawCircle(color = color.copy(alpha = 0.28f), radius = glowR, center = pt)
        }
        drawCircle(color = color, radius = if (compact) stroke * 0.7f else stroke * 0.95f, center = pt)
    }

    fun bar(left: Offset, right: Offset) {
        limb(left, right, accentColor, equipStroke)
        val plateH = if (compact) h * 0.14f else h * 0.11f
        limb(Offset(left.x, left.y - plateH / 2), Offset(left.x, left.y + plateH / 2), accentColor, equipStroke * 1.4f)
        limb(Offset(right.x, right.y - plateH / 2), Offset(right.x, right.y + plateH / 2), accentColor, equipStroke * 1.4f)
    }

    when (type) {
        MovementAnimationType.BENCH_PRESS -> {
            // Bench
            limb(Offset(w * 0.22f, h * 0.72f), Offset(w * 0.78f, h * 0.72f), bodyColor.copy(alpha = 0.4f), equipStroke)
            val head = Offset(w * 0.28f, h * 0.62f)
            val shoulder = Offset(w * 0.38f, h * 0.65f)
            val hip = Offset(w * 0.64f, h * 0.65f)
            val knee = Offset(w * 0.75f, h * 0.68f)
            val foot = Offset(w * 0.78f, h * 0.88f)
            val handY = h * (0.52f - 0.28f * phase)
            val hand = Offset(w * 0.42f, handY)
            val elbow = Offset(w * 0.40f + w * 0.06f * (1f - phase), (shoulder.y + handY) / 2f + h * 0.06f * (1f - phase))
            drawCircle(bodyColor, headR, head)
            limb(shoulder, hip)
            limb(hip, knee); limb(knee, foot)
            limb(shoulder, elbow, accentColor); limb(elbow, hand, secondaryColor)
            bar(Offset(hand.x - w * 0.12f, handY), Offset(hand.x + w * 0.12f, handY))
            glow(Offset(w * 0.44f, h * 0.62f), accentColor)
        }

        MovementAnimationType.OVERHEAD_PRESS -> {
            val head = Offset(cx, h * 0.29f)
            val shoulder = Offset(cx, h * 0.42f)
            val hip = Offset(cx, h * 0.64f)
            val lFoot = Offset(cx - w * 0.12f, h * 0.88f)
            val rFoot = Offset(cx + w * 0.12f, h * 0.88f)
            val handY = h * (0.37f - 0.24f * phase)
            val lElbow = Offset(cx - w * 0.19f, h * (0.48f - 0.18f * phase))
            val rElbow = Offset(cx + w * 0.19f, h * (0.48f - 0.18f * phase))
            val lHand = Offset(cx - w * 0.22f, handY)
            val rHand = Offset(cx + w * 0.22f, handY)
            drawCircle(bodyColor, headR, head)
            limb(shoulder, hip); limb(hip, lFoot); limb(hip, rFoot)
            limb(shoulder, lElbow, accentColor); limb(lElbow, lHand, secondaryColor)
            limb(shoulder, rElbow, accentColor); limb(rElbow, rHand, secondaryColor)
            bar(Offset(lHand.x - w * 0.08f, handY), Offset(rHand.x + w * 0.08f, handY))
            glow(Offset(cx - w * 0.11f, h * 0.42f), accentColor)
            glow(Offset(cx + w * 0.11f, h * 0.42f), accentColor)
        }

        MovementAnimationType.SQUAT -> {
            val depth = phase
            val hipY = h * (0.50f + 0.18f * depth)
            val shoulderY = h * (0.28f + 0.18f * depth)
            val hip = Offset(cx - w * (0.04f + 0.09f * depth), hipY)
            val shoulder = Offset(cx + w * (0.02f * depth), shoulderY)
            val head = Offset(shoulder.x + w * 0.02f, shoulderY - headR * 1.4f)
            val knee = Offset(cx + w * (0.05f + 0.12f * depth), h * (0.70f + 0.02f * depth))
            val foot = Offset(cx + w * 0.03f, h * 0.88f)
            drawCircle(bodyColor, headR, head)
            limb(shoulder, hip)
            limb(hip, knee, accentColor)
            limb(knee, foot, secondaryColor)
            bar(Offset(shoulder.x - w * 0.14f, shoulder.y), Offset(shoulder.x + w * 0.14f, shoulder.y))
            glow(Offset((hip.x + knee.x) / 2f, (hip.y + knee.y) / 2f), accentColor)
        }

        MovementAnimationType.HINGE -> {
            val bend = 1f - phase
            val hip = Offset(cx - w * (0.05f + 0.08f * bend), h * (0.52f + 0.06f * bend))
            val shoulder = Offset(cx + w * (0.14f * bend), h * (0.28f + 0.20f * bend))
            val head = Offset(shoulder.x + w * (0.05f * bend), shoulder.y - headR * 1.2f)
            val knee = Offset(cx + w * (0.02f + 0.04f * bend), h * 0.72f)
            val foot = Offset(cx + w * 0.03f, h * 0.88f)
            val barY = h * (0.58f + 0.24f * bend)
            val hand = Offset(shoulder.x + w * 0.02f, barY)
            drawCircle(bodyColor, headR, head)
            limb(shoulder, hip, accentColor)
            limb(hip, knee, secondaryColor); limb(knee, foot)
            limb(shoulder, hand)
            bar(Offset(hand.x - w * 0.13f, barY), Offset(hand.x + w * 0.13f, barY))
            glow(hip, accentColor)
        }

        MovementAnimationType.PULL_UP -> {
            val barY = h * 0.14f
            limb(Offset(w * 0.18f, barY), Offset(w * 0.82f, barY), accentColor, equipStroke)
            val lift = phase
            val shoulderY = h * (0.45f - 0.18f * lift)
            val head = Offset(cx, shoulderY - headR * 1.25f)
            val shoulder = Offset(cx, shoulderY)
            val hip = Offset(cx, shoulderY + h * 0.22f)
            val foot = Offset(cx, hip.y + h * 0.20f)
            val lHand = Offset(cx - w * 0.20f, barY)
            val rHand = Offset(cx + w * 0.20f, barY)
            val lElbow = Offset(cx - w * (0.16f + 0.08f * lift), (barY + shoulderY) / 2f + h * 0.06f * lift)
            val rElbow = Offset(cx + w * (0.16f + 0.08f * lift), (barY + shoulderY) / 2f + h * 0.06f * lift)
            drawCircle(bodyColor, headR, head)
            limb(shoulder, hip, accentColor); limb(hip, foot)
            limb(shoulder, lElbow, secondaryColor); limb(lElbow, lHand)
            limb(shoulder, rElbow, secondaryColor); limb(rElbow, rHand)
            glow(Offset(cx, shoulderY + h * 0.08f), accentColor)
        }

        MovementAnimationType.ROW -> {
            val hip = Offset(w * 0.34f, h * 0.54f)
            val shoulder = Offset(w * 0.56f, h * 0.38f)
            val head = Offset(w * 0.64f, h * 0.31f)
            val knee = Offset(w * 0.42f, h * 0.72f)
            val foot = Offset(w * 0.39f, h * 0.88f)
            val pull = phase
            val elbow = Offset(w * (0.58f - 0.14f * pull), h * (0.54f - 0.12f * pull))
            val hand = Offset(w * (0.60f - 0.12f * pull), h * (0.72f - 0.18f * pull))
            drawCircle(bodyColor, headR, head)
            limb(shoulder, hip, accentColor)
            limb(hip, knee); limb(knee, foot)
            limb(shoulder, elbow, secondaryColor); limb(elbow, hand)
            bar(Offset(hand.x - w * 0.08f, hand.y), Offset(hand.x + w * 0.08f, hand.y))
            glow(Offset(w * 0.48f, h * 0.44f), accentColor)
        }

        MovementAnimationType.CURL -> {
            val head = Offset(cx - w * 0.04f, h * 0.24f)
            val shoulder = Offset(cx - w * 0.04f, h * 0.37f)
            val hip = Offset(cx - w * 0.04f, h * 0.63f)
            val foot = Offset(cx - w * 0.04f, h * 0.88f)
            val elbow = Offset(cx - w * 0.02f, h * 0.56f)
            val angle = (1.35f - 2.3f * phase) * PI.toFloat() / 2f
            val armLen = h * 0.20f
            val hand = Offset(elbow.x + cos(angle) * armLen, elbow.y + sin(angle) * armLen)
            drawCircle(bodyColor, headR, head)
            limb(shoulder, hip); limb(hip, foot)
            limb(shoulder, elbow, accentColor)
            limb(elbow, hand, secondaryColor)
            drawCircle(accentColor, if (compact) 3.dp.toPx() else 6.dp.toPx(), hand)
            glow(Offset((shoulder.x + elbow.x) / 2f, (shoulder.y + elbow.y) / 2f), accentColor)
        }

        MovementAnimationType.TRICEP_EXT -> {
            // Cable anchor top right
            val pulley = Offset(w * 0.78f, h * 0.12f)
            val head = Offset(w * 0.38f, h * 0.25f)
            val shoulder = Offset(w * 0.38f, h * 0.38f)
            val hip = Offset(w * 0.36f, h * 0.64f)
            val foot = Offset(w * 0.36f, h * 0.88f)
            val elbow = Offset(w * 0.44f, h * 0.54f)
            val hand = Offset(w * (0.58f + 0.02f * phase), h * (0.44f + 0.26f * phase))
            limb(pulley, hand, bodyColor.copy(alpha = 0.45f), if (compact) 1.5.dp.toPx() else 2.5.dp.toPx())
            drawCircle(bodyColor, headR, head)
            limb(shoulder, hip); limb(hip, foot)
            limb(shoulder, elbow, accentColor); limb(elbow, hand, secondaryColor)
            drawCircle(accentColor, if (compact) 3.dp.toPx() else 6.dp.toPx(), hand)
            glow(Offset(w * 0.41f, h * 0.47f), accentColor)
        }

        MovementAnimationType.LATERAL_RAISE -> {
            val head = Offset(cx, h * 0.26f)
            val shoulder = Offset(cx, h * 0.39f)
            val hip = Offset(cx, h * 0.64f)
            val lFoot = Offset(cx - w * 0.10f, h * 0.88f)
            val rFoot = Offset(cx + w * 0.10f, h * 0.88f)
            val spread = w * (0.08f + 0.25f * phase)
            val handY = h * (0.66f - 0.27f * phase)
            val lHand = Offset(cx - spread, handY)
            val rHand = Offset(cx + spread, handY)
            drawCircle(bodyColor, headR, head)
            limb(shoulder, hip); limb(hip, lFoot); limb(hip, rFoot)
            limb(shoulder, lHand, accentColor); limb(shoulder, rHand, accentColor)
            drawCircle(accentColor, if (compact) 3.dp.toPx() else 6.dp.toPx(), lHand)
            drawCircle(accentColor, if (compact) 3.dp.toPx() else 6.dp.toPx(), rHand)
            glow(shoulder, accentColor)
        }

        MovementAnimationType.FLY -> {
            val head = Offset(cx, h * 0.26f)
            val shoulder = Offset(cx, h * 0.40f)
            val hip = Offset(cx, h * 0.65f)
            val lFoot = Offset(cx - w * 0.10f, h * 0.88f)
            val rFoot = Offset(cx + w * 0.10f, h * 0.88f)
            val open = 1f - phase
            val lHand = Offset(cx - w * (0.06f + 0.26f * open), h * (0.46f - 0.04f * open))
            val rHand = Offset(cx + w * (0.06f + 0.26f * open), h * (0.46f - 0.04f * open))
            drawCircle(bodyColor, headR, head)
            limb(shoulder, hip); limb(hip, lFoot); limb(hip, rFoot)
            limb(shoulder, lHand, accentColor); limb(shoulder, rHand, accentColor)
            drawCircle(accentColor, if (compact) 3.dp.toPx() else 5.5.dp.toPx(), lHand)
            drawCircle(accentColor, if (compact) 3.dp.toPx() else 5.5.dp.toPx(), rHand)
            glow(Offset(cx, h * 0.45f), accentColor)
        }

        MovementAnimationType.LUNGE -> {
            val drop = phase
            val hip = Offset(cx, h * (0.50f + 0.14f * drop))
            val shoulder = Offset(cx, hip.y - h * 0.22f)
            val head = Offset(cx, shoulder.y - headR * 1.3f)
            val fKnee = Offset(cx + w * 0.18f, h * (0.68f + 0.04f * drop))
            val fFoot = Offset(cx + w * 0.20f, h * 0.88f)
            val bKnee = Offset(cx - w * 0.14f, h * (0.70f + 0.14f * drop))
            val bFoot = Offset(cx - w * 0.25f, h * 0.88f)
            drawCircle(bodyColor, headR, head)
            limb(shoulder, hip)
            limb(hip, fKnee, accentColor); limb(fKnee, fFoot)
            limb(hip, bKnee, secondaryColor); limb(bKnee, bFoot)
            glow(Offset((hip.x + fKnee.x) / 2f, (hip.y + fKnee.y) / 2f), accentColor)
        }

        MovementAnimationType.LEG_EXT_CURL -> {
            // Seat
            limb(Offset(w * 0.24f, h * 0.62f), Offset(w * 0.54f, h * 0.62f), bodyColor.copy(alpha = 0.4f), equipStroke)
            val head = Offset(w * 0.30f, h * 0.26f)
            val shoulder = Offset(w * 0.30f, h * 0.38f)
            val hip = Offset(w * 0.32f, h * 0.58f)
            val knee = Offset(w * 0.54f, h * 0.58f)
            val ankle = Offset(w * (0.56f + 0.22f * phase), h * (0.86f - 0.26f * phase))
            drawCircle(bodyColor, headR, head)
            limb(shoulder, hip); limb(hip, knee, accentColor); limb(knee, ankle, secondaryColor)
            drawCircle(accentColor, if (compact) 3.dp.toPx() else 6.dp.toPx(), ankle)
            glow(Offset((hip.x + knee.x) / 2f, hip.y), accentColor)
        }

        MovementAnimationType.CALF_RAISE -> {
            val lift = h * 0.08f * phase
            val head = Offset(cx, h * 0.22f - lift)
            val shoulder = Offset(cx, h * 0.35f - lift)
            val hip = Offset(cx, h * 0.58f - lift)
            val knee = Offset(cx, h * 0.72f - lift)
            val heel = Offset(cx - w * 0.05f, h * 0.88f - lift)
            val toe = Offset(cx + w * 0.07f, h * 0.88f)
            drawCircle(bodyColor, headR, head)
            limb(shoulder, hip); limb(hip, knee); limb(knee, heel, accentColor); limb(heel, toe)
            glow(Offset(cx - w * 0.02f, h * 0.80f - lift), accentColor)
        }

        MovementAnimationType.HIP_THRUST -> {
            limb(Offset(w * 0.16f, h * 0.56f), Offset(w * 0.30f, h * 0.56f), bodyColor.copy(alpha = 0.4f), equipStroke)
            val shoulder = Offset(w * 0.28f, h * 0.52f)
            val head = Offset(w * 0.20f, h * 0.46f)
            val hip = Offset(w * 0.52f, h * (0.74f - 0.22f * phase))
            val knee = Offset(w * 0.72f, h * 0.56f)
            val foot = Offset(w * 0.74f, h * 0.88f)
            drawCircle(bodyColor, headR, head)
            limb(shoulder, hip, accentColor); limb(hip, knee, secondaryColor); limb(knee, foot)
            drawCircle(accentColor, if (compact) 3.5.dp.toPx() else 7.dp.toPx(), Offset(hip.x, hip.y - stroke))
            glow(hip, accentColor)
        }

        MovementAnimationType.CORE -> {
            val crunch = phase
            val hip = Offset(w * 0.48f, h * 0.78f)
            val shoulder = Offset(w * (0.24f + 0.12f * crunch), h * (0.76f - 0.24f * crunch))
            val head = Offset(shoulder.x - w * 0.05f, shoulder.y - headR * 1.1f)
            val knee = Offset(w * (0.68f - 0.08f * crunch), h * (0.58f - 0.06f * crunch))
            val foot = Offset(w * 0.78f, h * 0.82f)
            drawCircle(bodyColor, headR, head)
            limb(shoulder, hip, accentColor); limb(hip, knee, secondaryColor); limb(knee, foot)
            glow(Offset((shoulder.x + hip.x) / 2f, (shoulder.y + hip.y) / 2f), accentColor)
        }

        MovementAnimationType.CARDIO -> {
            val swing = (phase - 0.5f) * 2f
            val head = Offset(cx + w * 0.04f, h * 0.24f)
            val shoulder = Offset(cx + w * 0.02f, h * 0.37f)
            val hip = Offset(cx - w * 0.02f, h * 0.60f)
            val lKnee = Offset(cx + w * 0.14f * swing, h * 0.74f)
            val rKnee = Offset(cx - w * 0.14f * swing, h * 0.74f)
            val lFoot = Offset(lKnee.x - w * 0.06f, h * 0.88f)
            val rFoot = Offset(rKnee.x + w * 0.06f, h * 0.88f)
            val lHand = Offset(shoulder.x - w * 0.16f * swing, h * 0.50f)
            val rHand = Offset(shoulder.x + w * 0.16f * swing, h * 0.50f)
            drawCircle(bodyColor, headR, head)
            limb(shoulder, hip)
            limb(shoulder, lHand, secondaryColor); limb(shoulder, rHand, secondaryColor)
            limb(hip, lKnee, accentColor); limb(lKnee, lFoot)
            limb(hip, rKnee, accentColor); limb(rKnee, rFoot)
            glow(hip, accentColor)
        }

        MovementAnimationType.GENERAL -> {
            val lift = h * 0.12f * phase
            bar(Offset(w * 0.22f, h * 0.56f - lift), Offset(w * 0.78f, h * 0.56f - lift))
            glow(Offset(cx, h * 0.56f - lift), accentColor)
        }
    }
}
