package echo.music.iad1tya.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Timeline
import coil3.compose.AsyncImage
import echo.music.iad1tya.R
import echo.music.iad1tya.extensions.metadata
import echo.music.iad1tya.ui.component.NothingDotEqualizer
import echo.music.iad1tya.ui.theme.NothingRed
import echo.music.iad1tya.ui.theme.NothingTextStyles
import echo.music.iad1tya.ui.theme.isNothingTheme
import echo.music.iad1tya.ui.theme.nothing
import echo.music.iad1tya.utils.makeTimeString
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private val WaveformHeightsDp =
  floatArrayOf(
    4f, 7f, 10f, 6f, 12f, 8f, 11f, 5f, 12f, 9f, 6f, 10f,
    7f, 4f, 9f, 12f, 7f, 10f, 5f, 8f, 11f, 6f, 8f, 4f,
  )

/**
 * Kairo's signature right-hand Curved Arc Queue ("The Wheel").
 *
 * Fully native Jetpack Compose with spring physics that rest at 0 FPS (no continuous render loop
 * or WebView overhead). Automatically adapts to every Kairo theme: Pure Black OLED, Material You
 * (Dark / Light / custom accent), and Nothing OS (Dark / Light with dot-matrix EQ and Nothing Red).
 *
 * Unlike a naive wheel picker, scrolling only previews tracks — playback never changes until the
 * user explicitly taps a row or uses the previous/next step chevrons.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun KairoArcQueue(
  queueWindows: List<Timeline.Window>,
  currentWindowIndex: Int,
  currentPlayingUid: Any?,
  isPlaying: Boolean,
  isSheetExpanded: Boolean,
  pureBlack: Boolean,
  canvasColor: Color,
  isListenTogetherGuest: Boolean,
  automixCount: Int = 0,
  progressProvider: () -> Float,
  onTrackClick: (index: Int, window: Timeline.Window) -> Unit,
  onTrackLongClick: (window: Timeline.Window) -> Unit,
  onTrackMenuClick: (window: Timeline.Window) -> Unit,
  onStepPrevious: () -> Unit,
  onStepNext: () -> Unit,
  onSwitchToList: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val isNothing = MaterialTheme.isNothingTheme
  val nothingTokens = MaterialTheme.nothing
  // Derive pure-black contrast from the actual rendered canvas so Light mode never gets white text.
  val isPureBlackCanvas = !isNothing && pureBlack && canvasColor == Color.Black
  val onCanvas =
    when {
      isNothing -> nothingTokens.textPrimary
      isPureBlackCanvas -> Color.White
      else -> MaterialTheme.colorScheme.onSurface
    }
  val onCanvasMuted =
    when {
      isNothing -> nothingTokens.textSecondary
      isPureBlackCanvas -> Color(0xFF8E8E93)
      else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
  val accentColor =
    when {
      isNothing -> NothingRed
      isPureBlackCanvas -> Color.White
      else -> MaterialTheme.colorScheme.primary
    }
  val leaderColor =
    when {
      isNothing -> nothingTokens.border
      else -> onCanvas.copy(alpha = 0.14f)
    }
  val arcOuterColor =
    when {
      isNothing -> nothingTokens.border.copy(alpha = 0.55f)
      else -> onCanvas.copy(alpha = 0.09f)
    }
  val arcInnerColor =
    when {
      isNothing -> nothingTokens.border.copy(alpha = 0.40f)
      else -> onCanvas.copy(alpha = 0.07f)
    }

  if (queueWindows.isEmpty()) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Text(
        text = stringResource(R.string.queue_empty),
        style = if (isNothing) NothingTextStyles.meta else MaterialTheme.typography.bodyMedium,
        color = onCanvasMuted,
      )
    }
    return
  }

  val density = LocalDensity.current
  val scope = rememberCoroutineScope()

  val itemSpacingDp = 62.dp
  val itemSpacingPx = with(density) { itemSpacingDp.toPx() }
  val maxIndex = (queueWindows.size - 1).coerceAtLeast(0)
  val initialIndex = currentWindowIndex.coerceIn(0, maxIndex)

  // Continuous scroll offset in track-index units (e.g., 6.0f centers index 6).
  val scrollIndex = remember { Animatable(initialIndex.toFloat()) }

  // Follow the real playing track when it changes (skip / next / song finish).
  LaunchedEffect(currentPlayingUid, queueWindows.size) {
    val targetIdx = currentWindowIndex.coerceIn(0, maxIndex)
    if (abs(scrollIndex.value - targetIdx.toFloat()) > 0.01f) {
      scrollIndex.animateTo(
        targetValue = targetIdx.toFloat(),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.86f),
      )
    }
  }

  // Poll real playback progress only while playing AND the Queue sheet is expanded.
  val currentProgressProvider by rememberUpdatedState(progressProvider)
  var playbackProgress by remember(currentPlayingUid) {
    mutableFloatStateOf(currentProgressProvider().coerceIn(0f, 1f))
  }
  LaunchedEffect(currentPlayingUid, isPlaying, isSheetExpanded) {
    playbackProgress = currentProgressProvider().coerceIn(0f, 1f)
    if (isPlaying && isSheetExpanded) {
      while (isActive) {
        playbackProgress = currentProgressProvider().coerceIn(0f, 1f)
        delay(500L)
      }
    }
  }

  BoxWithConstraints(
    modifier =
      modifier
        .fillMaxSize()
        .windowInsetsPadding(
          WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
        )
        .pointerInput(queueWindows.size, itemSpacingPx) {
          val velocityTracker = VelocityTracker()
          detectVerticalDragGestures(
            onDragStart = {
              velocityTracker.resetTracking()
              scope.launch { scrollIndex.stop() }
            },
            onDragEnd = {
              val velocityPxPerSec = velocityTracker.calculateVelocity().y
              val projectedIndex =
                scrollIndex.value - (velocityPxPerSec / itemSpacingPx) * 0.16f
              val targetIndex = projectedIndex.roundToInt().coerceIn(0, maxIndex)
              scope.launch {
                scrollIndex.animateTo(
                  targetValue = targetIndex.toFloat(),
                  animationSpec =
                    spring(
                      stiffness = 380f,
                      dampingRatio = 0.86f,
                    ),
                )
              }
            },
            onDragCancel = {
              val targetIndex = scrollIndex.value.roundToInt().coerceIn(0, maxIndex)
              scope.launch {
                scrollIndex.animateTo(
                  targetValue = targetIndex.toFloat(),
                  animationSpec = tween(durationMillis = 220),
                )
              }
            },
            onVerticalDrag = { change, dragAmount ->
              change.consume()
              velocityTracker.addPosition(change.uptimeMillis, change.position)
              val deltaIdx = -dragAmount / itemSpacingPx
              val rawNext = scrollIndex.value + deltaIdx
              // Gentle elastic rubber-band past queue ends.
              val clampedNext =
                when {
                  rawNext < 0f -> rawNext * 0.25f
                  rawNext > maxIndex.toFloat() ->
                    maxIndex.toFloat() + (rawNext - maxIndex.toFloat()) * 0.25f
                  else -> rawNext
                }
              scope.launch { scrollIndex.snapTo(clampedNext) }
            },
          )
        },
  ) {
    val vpWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
    val vpHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
    val centerYPx = vpHeightPx * 0.5f

    // Concave right-hand arc geometry synced to viewport dimensions.
    val arcRadiusPx = max(with(density) { 360.dp.toPx() }, vpHeightPx * 0.78f)
    val apexXPx = vpWidthPx - with(density) { 98.dp.toPx() }
    val arcCenterXPx = apexXPx + arcRadiusPx

    val baseNodeSizeDp = 34.dp
    val baseNodeRadiusPx = with(density) { (baseNodeSizeDp / 2).toPx() }
    val rowHeightPx = with(density) { itemSpacingDp.toPx() }
    val leftPaddingPx = with(density) { 6.dp.toPx() }
    val menuSlotWidthPx = with(density) { 36.dp.toPx() }
    val metaWidthDp = if (maxWidth >= 380.dp) 156.dp else 138.dp
    val metaWidthPx = with(density) { metaWidthDp.toPx() }
    val lineStartGapPx = with(density) { 10.dp.toPx() }
    val lineEndGapPx = with(density) { 6.dp.toPx() }
    val lineStartXPx = leftPaddingPx + menuSlotWidthPx + metaWidthPx + lineStartGapPx

    fun arcXForOffsetY(offsetY: Float): Float {
      val clamped = offsetY.coerceIn(-arcRadiusPx + 1f, arcRadiusPx - 1f)
      return arcCenterXPx - sqrt((arcRadiusPx * arcRadiusPx - clamped * clamped).coerceAtLeast(0f))
    }

    // 1. Faint concentric hairline guide arcs framing the right edge.
    Canvas(modifier = Modifier.fillMaxSize()) {
      val yTop = -40f
      val yBot = size.height + 40f
      val steps = 28

      fun drawGuideArc(radius: Float, color: Color, strokeWidth: Float) {
        val path = Path()
        for (i in 0..steps) {
          val y = yTop + (yBot - yTop) * (i.toFloat() / steps)
          val dy = (y - centerYPx).coerceIn(-radius + 1f, radius - 1f)
          val x = arcCenterXPx - sqrt((radius * radius - dy * dy).coerceAtLeast(0f))
          if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path = path, color = color, style = Stroke(width = strokeWidth))
      }

      drawGuideArc(arcRadiusPx - with(density) { 46.dp.toPx() }, arcOuterColor, 1f)
      drawGuideArc(arcRadiusPx, arcInnerColor, 0.9f)
    }

    // 2. Visible curved queue rows (windowed around scrollIndex for minimal composition cost).
    val currentScroll = scrollIndex.value
    val firstVisible = max(0, (currentScroll - 5.2f).toInt())
    val lastVisible = min(maxIndex, (currentScroll + 5.2f).roundToInt())

    for (idx in firstVisible..lastVisible) {
      val window = queueWindows[idx]
      val metadata = window.mediaItem.metadata ?: continue
      key(window.uid) {
        val offsetIdx = idx.toFloat() - currentScroll
        val offsetY = offsetIdx * itemSpacingPx
        val dist = abs(offsetIdx)
        val isCentered = dist < 0.45f
        val isActivePlaying = window.uid == currentPlayingUid

        val scale =
          if (dist < 1f) 1.35f - dist * 0.35f
          else max(0.76f, 1f - (dist - 1f) * 0.08f)
        val rowAlpha = (1f - dist * 0.21f).coerceIn(0.18f, 1f)

        val arcXPx = arcXForOffsetY(offsetY)
        val scaledNodeRadiusPx = baseNodeRadiusPx * scale
        val leaderWidthPx =
          (arcXPx - scaledNodeRadiusPx - lineStartXPx - lineEndGapPx).coerceAtLeast(
            with(density) { 6.dp.toPx() },
          )
        val leaderWidthDp = with(density) { leaderWidthPx.toDp() }
        val activeLeaderColor =
          when {
            isActivePlaying -> accentColor.copy(alpha = 0.55f)
            isCentered -> onCanvas.copy(alpha = 0.28f)
            else -> leaderColor
          }

        val durationText =
          if (metadata.duration > 0) makeTimeString(metadata.duration * 1000L) else null
        val subtitleText =
          buildString {
            append(metadata.artists.joinToString { it.name })
            if (durationText != null) {
              if (isNotEmpty()) append(" • ")
              append(durationText)
            }
          }

        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .height(itemSpacingDp)
              .offset {
                IntOffset(0, (centerYPx + offsetY - rowHeightPx / 2f).roundToInt())
              }
              .graphicsLayer { alpha = rowAlpha }
              .combinedClickable(
                onClick = {
                  if (!isListenTogetherGuest) {
                    onTrackClick(idx, window)
                  }
                },
                onLongClick = { onTrackLongClick(window) },
              ),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier
                .fillMaxSize()
                .padding(start = 6.dp),
          ) {
            if (!isListenTogetherGuest) {
              IconButton(
                onClick = { onTrackMenuClick(window) },
                modifier = Modifier.size(36.dp),
              ) {
                Icon(
                  painter = painterResource(R.drawable.more_horiz),
                  contentDescription = stringResource(R.string.more_options),
                  tint = onCanvasMuted.copy(alpha = 0.72f),
                  modifier = Modifier.size(18.dp),
                )
              }
            } else {
              Spacer(modifier = Modifier.width(36.dp))
            }

            Column(modifier = Modifier.width(metaWidthDp)) {
              Text(
                text = metadata.title,
                style =
                  if (isNothing) {
                    NothingTextStyles.trackTitle.copy(
                      fontSize = if (isActivePlaying || isCentered) 14.sp else 13.sp,
                      fontWeight =
                        if (isActivePlaying || isCentered) FontWeight.SemiBold
                        else FontWeight.Medium,
                    )
                  } else {
                    MaterialTheme.typography.bodyMedium.copy(
                      fontSize = if (isActivePlaying || isCentered) 14.5.sp else 13.sp,
                      fontWeight =
                        if (isActivePlaying || isCentered) FontWeight.SemiBold
                        else FontWeight.Medium,
                    )
                  },
                color =
                  when {
                    isActivePlaying -> onCanvas
                    isCentered -> onCanvas.copy(alpha = 0.96f)
                    else -> onCanvas.copy(alpha = 0.82f)
                  },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )

              Text(
                text = subtitleText,
                style =
                  if (isNothing) NothingTextStyles.meta
                  else MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color =
                  if (isActivePlaying || isCentered) onCanvasMuted.copy(alpha = 0.85f)
                  else onCanvasMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )

              // Real live progress waveform strictly on the active playing track.
              if (isActivePlaying) {
                Spacer(modifier = Modifier.height(4.dp))
                KairoProgressWaveform(
                  progress = playbackProgress,
                  playedColor = accentColor,
                  unplayedColor = onCanvas.copy(alpha = 0.22f),
                  modifier = Modifier.fillMaxWidth().height(12.dp),
                )
              }
            }

            Spacer(modifier = Modifier.width(10.dp))

            // Horizontal leader line stretching from metadata to the circular artwork node.
            Box(
              modifier =
                Modifier
                  .width(leaderWidthDp)
                  .height(1.dp)
                  .background(activeLeaderColor),
            )
          }

          // Circular album cover node positioned precisely along the right-hand arc.
          val nodeSizePx = with(density) { baseNodeSizeDp.toPx() }
          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier
                .offset {
                  IntOffset(
                    x = (arcXPx - nodeSizePx / 2f).roundToInt(),
                    y = (rowHeightPx / 2f - nodeSizePx / 2f).roundToInt(),
                  )
                }
                .size(baseNodeSizeDp)
                .graphicsLayer {
                  scaleX = scale
                  scaleY = scale
                }
                .then(
                  if (isActivePlaying) {
                    Modifier
                      .border(1.dp, accentColor.copy(alpha = 0.55f), CircleShape)
                      .padding(2.dp)
                      .border(1.dp, canvasColor, CircleShape)
                  } else if (isCentered) {
                    Modifier.border(1.dp, onCanvas.copy(alpha = 0.35f), CircleShape)
                  } else {
                    Modifier.border(0.75.dp, onCanvas.copy(alpha = 0.14f), CircleShape)
                  },
                )
                .clip(CircleShape)
                .background(
                  when {
                    isNothing -> nothingTokens.surface1
                    isPureBlackCanvas -> Color(0xFF141416)
                    else -> MaterialTheme.colorScheme.surfaceVariant
                  },
                ),
          ) {
            AsyncImage(
              model = metadata.thumbnailUrl,
              contentDescription = metadata.title,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
            if (isActivePlaying) {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.52f)),
              ) {
                if (isNothing) {
                  NothingDotEqualizer(
                    isPlaying = isPlaying && isSheetExpanded,
                    columns = 3,
                    rows = 4,
                    dotSize = 2.5.dp,
                    dotSpacing = 1.5.dp,
                    activeColor = Color.White,
                    peakColor = NothingRed,
                  )
                } else {
                  Icon(
                    painter =
                      painterResource(
                        if (isPlaying) R.drawable.pause else R.drawable.play,
                      ),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                  )
                }
              }
            }
          }
        }
      }
    }

    // 3. Soft top & bottom gradient scrims (avoids CompositingStrategy.Offscreen GPU cost).
    Box(
      modifier =
        Modifier
          .align(Alignment.TopCenter)
          .fillMaxWidth()
          .height(52.dp)
          .background(
            Brush.verticalGradient(listOf(canvasColor, canvasColor.copy(alpha = 0f))),
          ),
    )
    Box(
      modifier =
        Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .height(58.dp)
          .background(
            Brush.verticalGradient(listOf(canvasColor.copy(alpha = 0f), canvasColor)),
          ),
    )

    // 4. Right-edge step chevron / PLAYING badge / chevron stack.
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(22.dp),
      modifier =
        Modifier
          .align(Alignment.CenterEnd)
          .padding(end = 6.dp),
    ) {
      IconButton(
        onClick = onStepPrevious,
        enabled = !isListenTogetherGuest,
        modifier = Modifier.size(30.dp),
      ) {
        Icon(
          painter = painterResource(R.drawable.expand_less),
          contentDescription = stringResource(R.string.cd_previous),
          tint = onCanvasMuted.copy(alpha = if (!isListenTogetherGuest) 0.8f else 0.3f),
          modifier = Modifier.size(18.dp),
        )
      }

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier =
          Modifier.clickable(enabled = !isListenTogetherGuest) {
            if (currentWindowIndex in queueWindows.indices) {
              onTrackClick(currentWindowIndex, queueWindows[currentWindowIndex])
            }
          },
      ) {
        if (isNothing) {
          NothingDotEqualizer(
            isPlaying = isPlaying && isSheetExpanded,
            columns = 4,
            rows = 3,
            dotSize = 2.dp,
            dotSpacing = 1.5.dp,
            activeColor = onCanvas,
            peakColor = NothingRed,
          )
        } else {
          MiniStaticOrActiveBars(
            active = isPlaying && isSheetExpanded,
            color = accentColor,
          )
        }
        Text(
          text = if (isPlaying) "PLAYING" else "PAUSED",
          style =
            if (isNothing) NothingTextStyles.monoBadge.copy(fontSize = 8.sp, letterSpacing = 1.sp)
            else MaterialTheme.typography.labelSmall.copy(
              fontSize = 8.sp,
              fontWeight = FontWeight.SemiBold,
              letterSpacing = 1.1.sp,
            ),
          color = onCanvasMuted,
          maxLines = 1,
        )
      }

      IconButton(
        onClick = onStepNext,
        enabled = !isListenTogetherGuest,
        modifier = Modifier.size(30.dp),
      ) {
        Icon(
          painter = painterResource(R.drawable.expand_more),
          contentDescription = stringResource(R.string.cd_next),
          tint = onCanvasMuted.copy(alpha = if (!isListenTogetherGuest) 0.8f else 0.3f),
          modifier = Modifier.size(18.dp),
        )
      }
    }

    if (automixCount > 0) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier =
          Modifier
            .align(Alignment.BottomStart)
            .padding(start = 16.dp, bottom = 14.dp)
            .clip(CircleShape)
            .background(
              when {
                isNothing -> nothingTokens.surface1
                isPureBlackCanvas -> Color(0xFF141416)
                else -> MaterialTheme.colorScheme.surfaceVariant
              },
            )
            .border(
              width = 1.dp,
              color = if (isNothing) nothingTokens.border else onCanvas.copy(alpha = 0.14f),
              shape = CircleShape,
            )
            .clickable(onClick = onSwitchToList)
            .padding(horizontal = 12.dp, vertical = 6.dp),
      ) {
        Text(
          text =
            "${stringResource(R.string.similar_content)} (+$automixCount)".let {
              if (isNothing) it.uppercase() else it
            },
          style =
            if (isNothing) NothingTextStyles.monoBadge
            else MaterialTheme.typography.labelSmall,
          color = onCanvasMuted,
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
private fun KairoProgressWaveform(
  progress: Float,
  playedColor: Color,
  unplayedColor: Color,
  modifier: Modifier = Modifier,
) {
  val clampedProgress = progress.coerceIn(0f, 1f)
  Canvas(modifier = modifier) {
    val count = WaveformHeightsDp.size
    val gap = 2.dp.toPx()
    val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1.5f)
    val playedCount = (clampedProgress * count).roundToInt()

    for (i in 0 until count) {
      val barH = WaveformHeightsDp[i].dp.toPx().coerceAtMost(size.height)
      val x = i * (barWidth + gap)
      val y = (size.height - barH) / 2f
      drawRoundRect(
        color = if (i < playedCount) playedColor else unplayedColor,
        topLeft = Offset(x, y),
        size = Size(barWidth, barH),
        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
      )
    }
  }
}

@Composable
private fun MiniStaticOrActiveBars(
  active: Boolean,
  color: Color,
) {
  val barHeights = remember(active) {
    if (active) listOf(5f, 10f, 7f, 11f, 6f) else listOf(3f, 3f, 3f, 3f, 3f)
  }
  Row(
    horizontalArrangement = Arrangement.spacedBy(2.dp),
    verticalAlignment = Alignment.Bottom,
    modifier = Modifier.height(12.dp),
  ) {
    barHeights.forEach { h ->
      Box(
        modifier =
          Modifier
            .width(2.dp)
            .height(h.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = if (active) 0.9f else 0.4f)),
      )
    }
  }
}
