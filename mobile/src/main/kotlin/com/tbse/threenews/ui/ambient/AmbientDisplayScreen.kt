package com.tbse.threenews.ui.ambient

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.tbse.threenews.domain.AmbientSettings
import com.tbse.threenews.domain.CaptionDetail
import com.tbse.threenews.domain.ClockOverlay
import com.tbse.threenews.domain.ImageFraming
import com.tbse.threenews.domain.NewsStory
import com.tbse.threenews.domain.NightDimSchedule
import com.tbse.threenews.domain.TransitionStyle
import com.tbse.threenews.ui.NewsUiState
import kotlinx.coroutines.delay
import android.text.format.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val GOLDEN_LEAD_WEIGHT = 0.618f
private const val GOLDEN_SIDE_WEIGHT = 0.382f

@Composable
fun AmbientDisplayScreen(
    state: NewsUiState,
    onStoryClick: (NewsStory, Int) -> Unit,
    onManualRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var controlsVisible by remember { mutableStateOf(true) }
    var controlsPing by remember { mutableLongStateOf(0L) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    LaunchedEffect(controlsVisible, controlsPing) {
        if (controlsVisible) {
            delay(4_000L)
            controlsVisible = false
        }
    }

    val currentHour = remember(nowMs) {
        Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.HOUR_OF_DAY)
    }
    val nightDimActive = state.settings.nightDimEnabled && NightDimSchedule.isNightDimActive(
        hourOfDay = currentHour,
        startHour = state.settings.nightDimStartHour,
        endHour = state.settings.nightDimEndHour,
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0D12)),
    ) {
        val clockAtBottom = state.settings.clockOverlay == ClockOverlay.BOTTOM_RIGHT
        if (state.stories.isEmpty()) {
            EmptyOrLoadingAmbientState(
                isRefreshing = state.isRefreshing,
                sourceName = state.settings.source.displayName,
                errorMessage = state.errorMessage,
                onRetry = onManualRefresh,
            )
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val wideLayout = maxWidth > maxHeight || maxWidth >= 600.dp
                val stories = List(3) { state.stories.getOrNull(it) }
                if (wideLayout) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        StoryPane(
                            story = stories[0],
                            slotIndex = 0,
                            isLead = true,
                            settings = state.settings,
                            nowMs = nowMs,
                            atBottom = true,
                            modifier = Modifier
                                .weight(GOLDEN_LEAD_WEIGHT)
                                .fillMaxHeight(),
                            onClick = { stories[0]?.let { onStoryClick(it, 0) } },
                        )
                        Column(
                            modifier = Modifier
                                .weight(GOLDEN_SIDE_WEIGHT)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            stories.drop(1).forEachIndexed { idx, story ->
                                StoryPane(
                                    story = story,
                                    slotIndex = idx + 1,
                                    isLead = false,
                                    settings = state.settings,
                                    nowMs = nowMs,
                                    atBottom = idx == 1,
                                    reserveClock = idx == 1 && clockAtBottom,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    onClick = { story?.let { onStoryClick(it, idx + 1) } },
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        stories.forEachIndexed { idx, story ->
                            StoryPane(
                                story = story,
                                slotIndex = idx,
                                isLead = idx == 0,
                                settings = state.settings,
                                nowMs = nowMs,
                                atBottom = idx == 2,
                                reserveClock = idx == 2 && clockAtBottom,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                onClick = { story?.let { onStoryClick(it, idx) } },
                            )
                        }
                    }
                }
            }
        }

        if (state.stories.isNotEmpty() && state.errorMessage != null) {
            Surface(
                color = Color.Black.copy(alpha = 0.68f),
                shape = CircleShape,
                modifier = Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 16.dp),
            ) {
                Text(
                    text = "Saved headlines",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        if (state.settings.clockOverlay != ClockOverlay.OFF) {
            val context = LocalContext.current
            val clockText = remember(nowMs, context) { DateFormat.getTimeFormat(context).format(Date(nowMs)) }
            val alignment = when (state.settings.clockOverlay) {
                ClockOverlay.TOP_RIGHT -> Alignment.TopEnd
                ClockOverlay.BOTTOM_RIGHT -> Alignment.BottomEnd
                ClockOverlay.OFF -> Alignment.TopEnd
            }
            Surface(
                color = Color.Black.copy(alpha = 0.48f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .align(alignment)
                    .safeDrawingPadding()
                    .padding(14.dp),
            ) {
                Text(
                    text = clockText,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        // Night dimming scrim
        if (nightDimActive) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = state.settings.nightDimOpacity)),
            )
        }

        // Subtle corner tap target to wake controls even after auto-hide
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .safeDrawingPadding()
                .padding(12.dp),
        ) {
            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(tween(220)),
                exit = fadeOut(tween(400)),
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.56f),
                    shape = CircleShape,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    ) {
                        IconButton(
                            onClick = {
                                controlsPing++
                                onOpenSettings()
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Settings",
                                tint = Color.White,
                            )
                        }
                        IconButton(
                            onClick = {
                                controlsPing++
                                onManualRefresh()
                            },
                        ) {
                            if (state.isRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh headlines",
                                    tint = Color.White,
                                )
                            }
                        }
                    }
                }
            }

            if (!controlsVisible) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.18f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            controlsVisible = true
                            controlsPing++
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Show controls",
                        tint = Color.White.copy(alpha = 0.45f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StoryPane(
    story: NewsStory?,
    slotIndex: Int,
    isLead: Boolean,
    settings: AmbientSettings,
    nowMs: Long,
    atBottom: Boolean,
    reserveClock: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val backdrop = Brush.linearGradient(listOf(Color(0xFF1B2436), Color(0xFF0E131D)))
    if (story == null) {
        Box(modifier.background(backdrop))
        return
    }

    val context = LocalContext.current
    val contentScale = if (settings.imageFraming == ImageFraming.FILL) ContentScale.Crop else ContentScale.Fit
    val imageModifier = if (story.imageUrl != null && settings.kenBurnsEnabled && settings.imageFraming == ImageFraming.FILL) {
        val transition = rememberInfiniteTransition(label = "ken_burns_$slotIndex")
        val motion by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 18_000 + slotIndex * 3_500, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "motion",
        )
        Modifier.fillMaxSize().graphicsLayer {
            scaleX = 1.02f + motion * 0.05f
            scaleY = scaleX
            translationX = size.width * motion * 0.025f
        }
    } else {
        Modifier.fillMaxSize()
    }

    val baseHeadlineSp = if (isLead) 21f else 16.5f
    val headlineSp = (baseHeadlineSp * settings.textSize.scale).sp
    val metaSp = (12f * settings.textSize.scale).sp

    Box(
        modifier = modifier
            .clipToBounds()
            .background(backdrop)
            .clickable(onClick = onClick),
    ) {
        if (!story.imageUrl.isNullOrBlank()) {
            val request = remember(story.imageUrl, settings.transitionStyle, settings.allowMobileData) {
                ImageRequest.Builder(context)
                    .data(story.imageUrl)
                    .crossfade(if (settings.transitionStyle == TransitionStyle.CROSSFADE) 450 else 0)
                    .setParameter("allow_metered", settings.allowMobileData, memoryCacheKey = null)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = contentScale,
                modifier = imageModifier,
            )
        }

        // Bottom gradient scrim for readability
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.42f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = settings.scrimStrength.alpha),
                    ),
                ),
        )

        val ageText = if (settings.showPublishedTime && story.publishedAtEpochMs != null) {
            NightDimSchedule.formatRelativeAge(story.publishedAtEpochMs, nowMs)
        } else {
            null
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        if (atBottom) WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                        else WindowInsetsSides.Horizontal,
                    ),
                )
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .padding(bottom = if (reserveClock) 38.dp else 0.dp),
        ) {
            if (settings.captionDetail == CaptionDetail.HEADLINE_AND_SOURCE) {
                val metaLine = listOfNotNull(
                    story.sourceName.uppercase(Locale.getDefault()),
                    ageText,
                ).joinToString("  •  ")
                Text(
                    text = metaLine,
                    color = Color.White.copy(alpha = 0.80f),
                    fontSize = metaSp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
            } else if (ageText != null) {
                Text(
                    text = ageText,
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = metaSp,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.height(3.dp))
            }

            Text(
                text = story.title,
                color = Color.White,
                fontSize = headlineSp,
                lineHeight = (headlineSp.value * 1.22f).sp,
                fontWeight = FontWeight.Bold,
                maxLines = if (settings.captionDetail == CaptionDetail.MINIMAL) 1 else if (isLead) 3 else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EmptyOrLoadingAmbientState(
    isRefreshing: Boolean,
    sourceName: String,
    errorMessage: String?,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (isRefreshing) {
            CircularProgressIndicator()
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Loading $sourceName…",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        } else {
            Text(
                text = "No headlines yet",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            if (!errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
            Button(onClick = onRetry) {
                Text("Refresh now")
            }
        }
    }
}
