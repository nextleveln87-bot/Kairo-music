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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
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
 * (Dark / Light / custom accent), Monochrome, and Nothing OS (Dark / Light with dot-matrix EQ and
 * Nothing Red).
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
      isNothing -> nothingTokens.border.copy(alpha = 0.95f)
      else -> onCanvas.copy(alpha = 0.18f)
    }
  val arcTrackColor =
    when {
      isNothing -> nothingTokens.border.copy(alpha = 0.92f)
      isPureBlackCanvas -> Color.White.copy(alpha = 0.16f)
      else -> onCanvas.copy(alpha = 0.14f)
    }
  val arcSpineColor =
    when {
      isNothing -> nothingTokens.border.copy(alpha = 0.55f)
      isPureBlackCanvas -> Color.White.copy(alpha = 0.08f)
      else -> onCanvas.copy(alpha = 0.07f)
    }
  val pillBgColor =
    when {
      isNothing -> nothingTokens.surface1
      isPureBlackCanvas -> Color(0xFF141416)
      else -> MaterialTheme.colorScheme.surfaceVariant
    }
  val pillBorderColor =
    when {
      isNothing -> nothingTokens.border
      else -> onCanvas.copy(alpha = 0.16f)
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
        .clipToBounds()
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

    // Balanced right-hand semicircle dial centered around the album art track.
    val arcRadiusPx =
      (vpHeightPx * 0.70f).coerceIn(
        with(density) { 270.dp.toPx() },
        with(density) { 400.dp.toPx() },
      )
    val trackHalfWidthPx = with(density) { 27.dp.toPx() }
    val apexXPx = vpWidthPx - with(density) { 98.dp.toPx() }
    val arcCenterXPx = apexXPx + arcRadiusPx

    val baseNodeSizeDp = 34.dp
    val baseNodeRadiusPx = with(density) { (baseNodeSizeDp / 2).toPx() }
    val rowHeightPx = with(density) { itemSpacingDp.toPx() }
    val leftPaddingPx = with(density) { 6.dp.toPx() }
    val menuSlotWidthPx = with(density) { 34.dp.toPx() }
    val metaWidthDp =
      when {
        maxWidth >= 400.dp -> 166.dp
        maxWidth >= 380.dp -> 154.dp
        else -> 136.dp
      }
    val metaWidthPx = with(density) { metaWidthDp.toPx() }
    val lineStartGapPx = with(density) { 8.dp.toPx() }
    val lineEndGapPx = with(density) { 5.dp.toPx() }
    val lineStartXPx = leftPaddingPx + menuSlotWidthPx + metaWidthPx + lineStartGapPx

    val currentScroll = scrollIndex.value
    val isPlayingTrackOffCenter =
      currentWindowIndex in queueWindows.indices && abs(currentScroll - currentWindowIndex) > 1.15f

    fun arcXForOffsetY(offsetY: Float, radius: Float = arcRadiusPx): Float {
      val clamped = offsetY.coerceIn(-radius + 1f, radius - 1f)
      return arcCenterXPx - sqrt((radius * radius - clamped * clamped).coerceAtLeast(0f))
    }

    // 1. Concentric rotary dial tracks, radial ticks, and hero focus reticle.
    Canvas(modifier = Modifier.fillMaxSize()) {
      val yTop = -24f
      val yBot = size.height + 24f
      val steps = 36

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

      val leftTrackRadius = arcRadiusPx + trackHalfWidthPx
      val rightTrackRadius = (arcRadiusPx - trackHalfWidthPx).coerceAtLeast(60f)

      // Outer & inner tracks evenly framing the circular album covers.
      drawGuideArc(leftTrackRadius, arcTrackColor, 1.1.dp.toPx())
      drawGuideArc(arcRadiusPx, arcSpineColor, 0.9.dp.toPx())
      drawGuideArc(rightTrackRadius, arcTrackColor.copy(alpha = arcTrackColor.alpha * 0.72f), 0.9.dp.toPx())

      // Precision radial dial ticks along the inner (left) arc rail.
      val shortTickPx = 4.dp.toPx()
      val majorTickPx = 6.5.dp.toPx()
      val centerTickPx = 9.dp.toPx()
      for (halfStep in -6..6) {
        val dy = halfStep * (itemSpacingPx * 0.5f)
        if (abs(dy) > size.height * 0.48f) continue
        val railX = arcXForOffsetY(dy, leftTrackRadius)
        val railY = centerYPx + dy
        val dxToCenter = arcCenterXPx - railX
        val dyToCenter = centerYPx - railY
        val distToCenter = sqrt(dxToCenter * dxToCenter + dyToCenter * dyToCenter).coerceAtLeast(1f)
        // Outward normal pointing left from the dial arc toward the track metadata.
        val nx = -dxToCenter / distToCenter
        val ny = -dyToCenter / distToCenter
        val isCenter = halfStep == 0
        val isMajor = halfStep % 2 == 0
        val tickLen = if (isCenter) centerTickPx else if (isMajor) majorTickPx else shortTickPx
        val tickAlpha =
          (1f - abs(dy) / (size.height * 0.52f)).coerceIn(0.15f, 1f)
        drawLine(
          color = if (isCenter) accentColor.copy(alpha = 0.85f) else arcTrackColor.copy(alpha = arcTrackColor.alpha * tickAlpha),
          start = Offset(railX, railY),
          end = Offset(railX + nx * tickLen, railY + ny * tickLen),
          strokeWidth = if (isCenter) 1.6.dp.toPx() else 1.dp.toPx(),
          cap = StrokeCap.Round,
        )
      }

      // Subtle center focus reticle locking the active slot to the dial apex.
      drawCircle(
        color =
          if (isPlayingTrackOffCenter) onCanvas.copy(alpha = 0.16f)
          else accentColor.copy(alpha = 0.22f),
        radius = trackHalfWidthPx,
        center = Offset(apexXPx, centerYPx),
        style = Stroke(width = 1.dp.toPx()),
      )

      // Short horizontal pointer tick linking the right rail to the PLAYING badge.
      val rightRailApexX = apexXPx + trackHalfWidthPx
      drawLine(
        color = accentColor.copy(alpha = 0.55f),
        start = Offset(rightRailApexX, centerYPx),
        end = Offset(rightRailApexX + 10.dp.toPx(), centerYPx),
        strokeWidth = 1.2.dp.toPx(),
        cap = StrokeCap.Round,
      )
    }

    // 2. Visible curved queue rows (windowed AND strictly viewport-culled for 0 waste).
    val firstVisible = max(0, (currentScroll - 5.2f).toInt())
    val lastVisible = min(maxIndex, (currentScroll + 5.2f).roundToInt())

    for (idx in firstVisible..lastVisible) {
      val offsetIdx = idx.toFloat() - currentScroll
      val offsetY = offsetIdx * itemSpacingPx
      if (abs(offsetY) > vpHeightPx * 0.5f + rowHeightPx) continue

      val window = queueWindows[idx]
      val metadata = window.mediaItem.metadata ?: continue
      key(window.uid) {
        val dist = abs(offsetIdx)
        val isCentered = dist < 0.45f
        val isActivePlaying = window.uid == currentPlayingUid

        val scale =
          if (dist < 1f) 1.34f - dist * 0.34f
          else max(0.74f, 1f - (dist - 1f) * 0.09f)
        val rowAlpha = (1f - dist * 0.19f).coerceIn(0.22f, 1f)
        val metaPullPx =
          if (dist < 1f) with(density) { ((1f - dist) * 4.dp.toPx()) } else 0f

        val arcXPx = arcXForOffsetY(offsetY)
        val scaledNodeRadiusPx = baseNodeRadiusPx * scale
        val leaderWidthPx =
          (arcXPx - scaledNodeRadiusPx - lineStartXPx - lineEndGapPx).coerceAtLeast(
            with(density) { 10.dp.toPx() },
          )
        val leaderWidthDp = with(density) { leaderWidthPx.toDp() }
        val activeLeaderColor =
          when {
            isActivePlaying -> accentColor.copy(alpha = 0.78f)
            isCentered -> onCanvas.copy(alpha = 0.46f)
            else -> leaderColor
          }
        val dotRadiusDp =
          when {
            isActivePlaying -> 2.4.dp
            isCentered -> 2.dp
            else -> 1.4.dp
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
                modifier = Modifier.size(34.dp),
              ) {
                Icon(
                  painter = painterResource(R.drawable.more_horiz),
                  contentDescription = stringResource(R.string.more_options),
                  tint = onCanvasMuted.copy(alpha = if (isCentered || isActivePlaying) 0.9f else 0.65f),
                  modifier = Modifier.size(18.dp),
                )
              }
            } else {
              Spacer(modifier = Modifier.width(34.dp))
            }

            Column(
              modifier =
                Modifier
                  .width(metaWidthDp)
                  .graphicsLayer { translationX = metaPullPx },
            ) {
              Text(
                text = metadata.title,
                style =
                  if (isNothing) {
                    NothingTextStyles.trackTitle.copy(
                      fontSize = if (isActivePlaying || isCentered) 14.5.sp else 12.5.sp,
                      fontWeight =
                        if (isActivePlaying || isCentered) FontWeight.SemiBold
                        else FontWeight.Medium,
                    )
                  } else {
                    MaterialTheme.typography.bodyMedium.copy(
                      fontSize = if (isActivePlaying || isCentered) 15.sp else 12.5.sp,
                      fontWeight =
                        if (isActivePlaying || isCentered) FontWeight.SemiBold
                        else FontWeight.Medium,
                    )
                  },
                color =
                  when {
                    isActivePlaying -> onCanvas
                    isCentered -> onCanvas.copy(alpha = 0.96f)
                    else -> onCanvas.copy(alpha = 0.80f)
                  },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )

              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = subtitleText,
                  style =
                    if (isNothing) NothingTextStyles.meta.copy(fontSize = 11.sp)
                    else MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                  color =
                    if (isActivePlaying || isCentered) onCanvasMuted.copy(alpha = 0.88f)
                    else onCanvasMuted,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f, fill = false),
                )
                if (isCentered && !isActivePlaying && !isListenTogetherGuest) {
                  Text(
                    text = " • ${stringResource(R.string.play)}",
                    style =
                      if (isNothing) NothingTextStyles.monoBadge.copy(fontSize = 9.sp)
                      else MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                      ),
                    color = accentColor.copy(alpha = 0.90f),
                    maxLines = 1,
                  )
                }
              }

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

            Spacer(modifier = Modifier.width(8.dp))

            // Gradient leader line + endpoint dot visually anchoring metadata to the dial node.
            Canvas(modifier = Modifier.width(leaderWidthDp).height(8.dp)) {
              val cy = size.height / 2f
              val dotR = dotRadiusDp.toPx()
              val lineEndX = (size.width - dotR).coerceAtLeast(0f)
              drawLine(
                brush =
                  Brush.horizontalGradient(
                    colors = listOf(activeLeaderColor.copy(alpha = 0.12f), activeLeaderColor),
                    startX = 0f,
                    endX = lineEndX,
                  ),
                start = Offset(0f, cy),
                end = Offset(lineEndX, cy),
                strokeWidth = if (isActivePlaying || isCentered) 1.2.dp.toPx() else 0.9.dp.toPx(),
                cap = StrokeCap.Round,
              )
              drawCircle(
                color = activeLeaderColor,
                radius = dotR,
                center = Offset(lineEndX, cy),
              )
            }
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
                      .border(1.2.dp, accentColor.copy(alpha = 0.85f), CircleShape)
                      .padding(2.dp)
                      .border(1.dp, canvasColor, CircleShape)
                  } else if (isCentered) {
                    Modifier.border(1.dp, onCanvas.copy(alpha = 0.55f), CircleShape)
                  } else {
                    Modifier.border(0.75.dp, onCanvas.copy(alpha = 0.18f), CircleShape)
                  },
                )
                .clip(CircleShape)
                .background(pillBgColor),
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

    // 3. Tight top & bottom gradient scrims (avoids CompositingStrategy.Offscreen GPU cost).
    Box(
      modifier =
        Modifier
          .align(Alignment.TopCenter)
          .fillMaxWidth()
          .height(34.dp)
          .background(
            Brush.verticalGradient(listOf(canvasColor, canvasColor.copy(alpha = 0f))),
          ),
    )
    Box(
      modifier =
        Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .height(42.dp)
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
          tint = onCanvasMuted.copy(alpha = if (!isListenTogetherGuest) 0.85f else 0.3f),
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
          tint = onCanvasMuted.copy(alpha = if (!isListenTogetherGuest) 0.85f else 0.3f),
          modifier = Modifier.size(18.dp),
        )
      }
    }

    // 5. Compact bottom-left chips: Jump to Playing (when scrolled away) + Similar Content.
    if (isPlayingTrackOffCenter || automixCount > 0) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
          Modifier
            .align(Alignment.BottomStart)
            .padding(start = 16.dp, bottom = 14.dp),
      ) {
        if (isPlayingTrackOffCenter) {
          val arrow = if (currentWindowIndex < currentScroll) "↑" else "↓"
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier
                .clip(CircleShape)
                .background(pillBgColor)
                .border(width = 1.dp, color = accentColor.copy(alpha = 0.65f), shape = CircleShape)
                .clickable {
                  scope.launch {
                    scrollIndex.animateTo(
                      targetValue = currentWindowIndex.toFloat(),
                      animationSpec = spring(stiffness = 380f, dampingRatio = 0.86f),
                    )
                  }
                }
                .padding(horizontal = 12.dp, vertical = 6.dp),
          ) {
            Text(
              text =
                "$arrow ${stringResource(R.string.now_playing)}".let {
                  if (isNothing) it.uppercase() else it
                },
              style =
                if (isNothing) NothingTextStyles.monoBadge
                else MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
              color = onCanvas,
              maxLines = 1,
            )
          }
        }

        if (automixCount > 0) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier
                .clip(CircleShape)
                .background(pillBgColor)
                .border(width = 1.dp, color = pillBorderColor, shape = CircleShape)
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
