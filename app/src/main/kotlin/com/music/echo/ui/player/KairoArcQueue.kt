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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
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
 * Gestures:
 * - Vertical drag anywhere scrolls/previews the queue without switching playback.
 * - Drag circular thumbnail LEFT to play that track immediately.
 * - Drag circular thumbnail RIGHT to remove that track from the queue (with Undo snackbar).
 * - Drag the two-line `=` handle vertically to reorder tracks directly along the arc.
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
  locked: Boolean = false,
  automixCount: Int = 0,
  progressProvider: () -> Float,
  onTrackClick: (index: Int, window: Timeline.Window) -> Unit,
  onTrackPlay: (index: Int, window: Timeline.Window) -> Unit = onTrackClick,
  onTrackRemove: (index: Int, window: Timeline.Window) -> Unit = { _, _ -> },
  onTrackMove: (fromIndex: Int, toIndex: Int) -> Unit = { _, _ -> },
  onTrackLongClick: (window: Timeline.Window) -> Unit,
  onTrackMenuClick: (window: Timeline.Window) -> Unit,
  onStepPrevious: () -> Unit,
  onStepNext: () -> Unit,
  onSwitchToList: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val isNothing = MaterialTheme.isNothingTheme
  val nothingTokens = MaterialTheme.nothing
  val canEdit = !locked && !isListenTogetherGuest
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
  val removeColor = if (isNothing) NothingRed else MaterialTheme.colorScheme.error
  val leaderColor =
    when {
      isNothing && nothingTokens.isDark -> Color.White.copy(alpha = 0.20f)
      isNothing -> nothingTokens.border
      else -> onCanvas.copy(alpha = 0.18f)
    }
  val arcTrackColor =
    when {
      isNothing && nothingTokens.isDark -> Color.White.copy(alpha = 0.16f)
      isNothing -> nothingTokens.border
      isPureBlackCanvas -> Color.White.copy(alpha = 0.16f)
      else -> onCanvas.copy(alpha = 0.15f)
    }
  val arcSpineColor =
    when {
      isNothing && nothingTokens.isDark -> Color.White.copy(alpha = 0.08f)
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
  val haptic = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()

  val itemSpacingDp = 62.dp
  val itemSpacingPx = with(density) { itemSpacingDp.toPx() }
  val maxIndex = (queueWindows.size - 1).coerceAtLeast(0)
  val initialIndex = currentWindowIndex.coerceIn(0, maxIndex)

  // Continuous scroll offset in track-index units (e.g., 6.0f centers index 6).
  val scrollIndex = remember { Animatable(initialIndex.toFloat()) }

  // Live reorder state for the `=` drag handle.
  var draggingUid by remember { mutableStateOf<Any?>(null) }
  var dragStartIdx by remember { mutableIntStateOf(-1) }
  var dragTargetIdx by remember { mutableIntStateOf(-1) }
  var dragDeltaYPx by remember { mutableFloatStateOf(0f) }
  val currentDraggingUid by rememberUpdatedState(draggingUid)
  val currentOnTrackMove by rememberUpdatedState(onTrackMove)
  val currentOnTrackPlay by rememberUpdatedState(onTrackPlay)
  val currentOnTrackRemove by rememberUpdatedState(onTrackRemove)
  val currentQueueSize by rememberUpdatedState(queueWindows.size)

  // Cancel any active reorder cleanly if the dragged track leaves the queue.
  LaunchedEffect(queueWindows) {
    val activeDrag = draggingUid
    if (activeDrag != null && queueWindows.none { it.uid == activeDrag }) {
      draggingUid = null
      dragStartIdx = -1
      dragTargetIdx = -1
      dragDeltaYPx = 0f
    }
  }

  // Follow the playing track ONLY when it actually changes (skip / next / song finish).
  LaunchedEffect(currentPlayingUid) {
    val targetIdx = currentWindowIndex.coerceIn(0, maxIndex)
    if (abs(scrollIndex.value - targetIdx.toFloat()) > 0.01f) {
      scrollIndex.animateTo(
        targetValue = targetIdx.toFloat(),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.86f),
      )
    }
  }

  // Keep scroll inside valid range when items are removed — never yank user back to playing song.
  LaunchedEffect(queueWindows.size) {
    if (scrollIndex.value > maxIndex.toFloat()) {
      scrollIndex.animateTo(
        targetValue = maxIndex.toFloat(),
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

  val accentIconTint = if (isPureBlackCanvas) Color.Black else Color.White
  val swipeThresholdPx = with(density) { 48.dp.toPx() }
  val maxSwipeLeftPx = with(density) { 74.dp.toPx() }
  val maxSwipeRightPx = with(density) { 78.dp.toPx() }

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
              if (currentDraggingUid != null) return@detectVerticalDragGestures
              velocityTracker.resetTracking()
              scope.launch { scrollIndex.stop() }
            },
            onDragEnd = {
              if (currentDraggingUid != null) return@detectVerticalDragGestures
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
              if (currentDraggingUid != null) return@detectVerticalDragGestures
              val targetIndex = scrollIndex.value.roundToInt().coerceIn(0, maxIndex)
              scope.launch {
                scrollIndex.animateTo(
                  targetValue = targetIndex.toFloat(),
                  animationSpec = tween(durationMillis = 220),
                )
              }
            },
            onVerticalDrag = { change, dragAmount ->
              if (currentDraggingUid != null) return@detectVerticalDragGestures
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
    // Slightly above geometric center so early tracks don't leave a large top gap.
    val centerYPx = vpHeightPx * 0.44f

    // Balanced right-hand semicircle dial centered around the album art track.
    val arcRadiusPx =
      (vpHeightPx * 0.70f).coerceIn(
        with(density) { 270.dp.toPx() },
        with(density) { 400.dp.toPx() },
      )
    val trackHalfWidthPx = with(density) { 27.dp.toPx() }
    val apexXPx = vpWidthPx - with(density) { 106.dp.toPx() }
    val arcCenterXPx = apexXPx + arcRadiusPx

    val baseNodeSizeDp = 34.dp
    val baseNodeRadiusPx = with(density) { (baseNodeSizeDp / 2).toPx() }
    val rowHeightPx = with(density) { itemSpacingDp.toPx() }
    val leftPaddingDp = 4.dp
    val dragHandleWidthDp = if (canEdit) 24.dp else 0.dp
    val menuButtonWidthDp = 26.dp
    val leftControlsPx =
      with(density) { (leftPaddingDp + dragHandleWidthDp + menuButtonWidthDp).toPx() }
    val metaWidthDp =
      when {
        maxWidth >= 400.dp -> if (canEdit) 156.dp else 166.dp
        maxWidth >= 380.dp -> if (canEdit) 144.dp else 154.dp
        else -> if (canEdit) 128.dp else 138.dp
      }
    val metaWidthPx = with(density) { metaWidthDp.toPx() }
    val lineStartGapPx = with(density) { 8.dp.toPx() }
    val lineEndGapPx = with(density) { 5.dp.toPx() }
    val lineStartXPx = leftControlsPx + metaWidthPx + lineStartGapPx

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
      drawGuideArc(
        rightTrackRadius,
        arcTrackColor.copy(alpha = arcTrackColor.alpha * 0.78f),
        0.9.dp.toPx(),
      )

      // Precision radial dial ticks along the inner (left) arc rail.
      val shortTickPx = 4.dp.toPx()
      val majorTickPx = 6.5.dp.toPx()
      val centerTickPx = 9.dp.toPx()
      for (halfStep in -6..6) {
        val dy = halfStep * (itemSpacingPx * 0.5f)
        val absY = centerYPx + dy
        if (absY < 8f || absY > size.height - 8f) continue
        val railX = arcXForOffsetY(dy, leftTrackRadius)
        val railY = absY
        val dxToCenter = arcCenterXPx - railX
        val dyToCenter = centerYPx - railY
        val distToCenter = sqrt(dxToCenter * dxToCenter + dyToCenter * dyToCenter).coerceAtLeast(1f)
        val nx = -dxToCenter / distToCenter
        val ny = -dyToCenter / distToCenter
        val isCenter = halfStep == 0
        val isMajor = halfStep % 2 == 0
        val tickLen = if (isCenter) centerTickPx else if (isMajor) majorTickPx else shortTickPx
        val tickAlpha = (1f - abs(dy) / (size.height * 0.58f)).coerceIn(0.20f, 1f)
        drawLine(
          color =
            if (isCenter) accentColor.copy(alpha = 0.88f)
            else arcTrackColor.copy(alpha = (arcTrackColor.alpha * 1.35f * tickAlpha).coerceAtMost(0.45f)),
          start = Offset(railX, railY),
          end = Offset(railX + nx * tickLen, railY + ny * tickLen),
          strokeWidth = if (isCenter) 1.6.dp.toPx() else 1.dp.toPx(),
          cap = StrokeCap.Round,
        )
      }

      // Subtle center focus reticle locking the active slot to the dial apex.
      drawCircle(
        color =
          if (isPlayingTrackOffCenter) onCanvas.copy(alpha = 0.18f)
          else accentColor.copy(alpha = 0.24f),
        radius = trackHalfWidthPx,
        center = Offset(apexXPx, centerYPx),
        style = Stroke(width = 1.dp.toPx()),
      )

      // Short horizontal pointer tick linking the right rail to the PLAYING badge.
      val rightRailApexX = apexXPx + trackHalfWidthPx
      drawLine(
        color = accentColor.copy(alpha = 0.60f),
        start = Offset(rightRailApexX, centerYPx),
        end = Offset(rightRailApexX + 10.dp.toPx(), centerYPx),
        strokeWidth = 1.2.dp.toPx(),
        cap = StrokeCap.Round,
      )
    }

    // 2. Visible curved queue rows (windowed AND strictly viewport-culled for 0 waste).
    val firstVisible = max(0, (currentScroll - 5.5f).toInt())
    val lastVisible = min(maxIndex, (currentScroll + 5.8f).roundToInt())

    for (idx in firstVisible..lastVisible) {
      val window = queueWindows[idx]
      val metadata = window.mediaItem.metadata ?: continue
      val isBeingDragged = draggingUid == window.uid
      val neighborShift =
        when {
          draggingUid == null || isBeingDragged -> 0f
          dragTargetIdx > dragStartIdx && idx in (dragStartIdx + 1)..dragTargetIdx -> -1f
          dragTargetIdx < dragStartIdx && idx in dragTargetIdx until dragStartIdx -> 1f
          else -> 0f
        }
      val offsetIdx = (idx.toFloat() + neighborShift) - currentScroll
      val rawOffsetY =
        if (isBeingDragged) {
          ((dragStartIdx.toFloat() - currentScroll) * itemSpacingPx + dragDeltaYPx).coerceIn(
            -centerYPx + rowHeightPx * 0.4f,
            vpHeightPx - centerYPx - rowHeightPx * 0.4f,
          )
        } else {
          offsetIdx * itemSpacingPx
        }
      val rowCenterY = centerYPx + rawOffsetY
      if (!isBeingDragged && (rowCenterY < -rowHeightPx || rowCenterY > vpHeightPx + rowHeightPx)) {
        continue
      }

      key(window.uid) {
        val currentIdxState by rememberUpdatedState(idx)
        val currentWindowState by rememberUpdatedState(window)
        val swipeOffsetX = remember(window.uid) { Animatable(0f) }
        var hapticThresholdSide by remember(window.uid) { mutableIntStateOf(0) }
        var pendingRemoval by remember(window.uid) { mutableStateOf(false) }
        LaunchedEffect(pendingRemoval) {
          if (pendingRemoval) {
            delay(650L)
            pendingRemoval = false
            swipeOffsetX.snapTo(0f)
          }
        }

        val effectiveOffsetIdx = rawOffsetY / itemSpacingPx
        val dist = abs(effectiveOffsetIdx)
        val isCentered = dist < 0.45f
        val isActivePlaying = window.uid == currentPlayingUid

        val scale =
          if (isBeingDragged) 1.18f
          else if (dist < 1f) 1.34f - dist * 0.34f
          else max(0.74f, 1f - (dist - 1f) * 0.09f)
        val rowAlpha =
          if (isBeingDragged) 1f else (1f - dist * 0.19f).coerceIn(0.24f, 1f)
        val metaPullPx =
          if (!isBeingDragged && dist < 1f) with(density) { ((1f - dist) * 4.dp.toPx()) } else 0f

        val arcXPx = arcXForOffsetY(rawOffsetY)
        val scaledNodeRadiusPx = baseNodeRadiusPx * scale
        val leaderWidthPx =
          (arcXPx - scaledNodeRadiusPx - lineStartXPx - lineEndGapPx).coerceAtLeast(
            with(density) { 10.dp.toPx() },
          )
        val leaderWidthDp = with(density) { leaderWidthPx.toDp() }
        val activeLeaderColor =
          when {
            isBeingDragged -> accentColor.copy(alpha = 0.85f)
            isActivePlaying -> accentColor.copy(alpha = 0.78f)
            isCentered -> onCanvas.copy(alpha = 0.46f)
            else -> leaderColor
          }
        val dotRadiusDp =
          when {
            isBeingDragged || isActivePlaying -> 2.4.dp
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

        val rowDragModifier =
          if (isBeingDragged) {
            Modifier
              .padding(horizontal = 4.dp)
              .clip(RoundedCornerShape(14.dp))
              .background(pillBgColor.copy(alpha = 0.94f))
              .border(1.dp, accentColor.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
          } else {
            Modifier
          }

        val swipeValue = swipeOffsetX.value
        val swipingLeft = swipeValue < -4f
        val swipingRight = swipeValue > 4f && canEdit
        val leftArmed = swipeValue <= -swipeThresholdPx
        val rightArmed = swipeValue >= swipeThresholdPx && canEdit

        Box(
          modifier =
            Modifier
              .zIndex(if (isBeingDragged) 10f else if (abs(swipeValue) > 1f) 5f else 0f)
              .fillMaxWidth()
              .height(itemSpacingDp)
              .offset {
                IntOffset(0, (rowCenterY - rowHeightPx / 2f).roundToInt())
              }
              .graphicsLayer { alpha = rowAlpha }
              .then(rowDragModifier)
              .combinedClickable(
                onClick = {
                  if (!isListenTogetherGuest && !pendingRemoval) {
                    onTrackClick(currentIdxState, currentWindowState)
                  }
                },
                onLongClick = {
                  if (!isBeingDragged && !pendingRemoval) {
                    onTrackLongClick(currentWindowState)
                  }
                },
              ),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier
                .fillMaxSize()
                .padding(start = leftPaddingDp),
          ) {
            if (canEdit) {
              // Two-line reorder drag handle (`=`) matching Classic List View.
              Box(
                contentAlignment = Alignment.Center,
                modifier =
                  Modifier
                    .width(dragHandleWidthDp)
                    .height(40.dp)
                    .pointerInput(window.uid, canEdit, itemSpacingPx) {
                      detectVerticalDragGestures(
                        onDragStart = {
                          if (currentQueueSize <= 1) return@detectVerticalDragGestures
                          haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                          draggingUid = window.uid
                          dragStartIdx = currentIdxState
                          dragTargetIdx = currentIdxState
                          dragDeltaYPx = 0f
                        },
                        onVerticalDrag = { change, dragAmount ->
                          if (currentDraggingUid != window.uid) return@detectVerticalDragGestures
                          change.consume()
                          dragDeltaYPx += dragAmount
                          val maxIdxNow = (currentQueueSize - 1).coerceAtLeast(0)
                          val newTarget =
                            (dragStartIdx + (dragDeltaYPx / itemSpacingPx).roundToInt())
                              .coerceIn(0, maxIdxNow)
                          if (newTarget != dragTargetIdx) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            dragTargetIdx = newTarget
                          }
                        },
                        onDragEnd = {
                          if (currentDraggingUid == window.uid) {
                            val from = dragStartIdx
                            val to = dragTargetIdx
                            draggingUid = null
                            dragStartIdx = -1
                            dragTargetIdx = -1
                            dragDeltaYPx = 0f
                            if (from != to && from >= 0 && to >= 0) {
                              currentOnTrackMove(from, to)
                            }
                          }
                        },
                        onDragCancel = {
                          if (currentDraggingUid == window.uid) {
                            draggingUid = null
                            dragStartIdx = -1
                            dragTargetIdx = -1
                            dragDeltaYPx = 0f
                          }
                        },
                      )
                    },
              ) {
                Icon(
                  painter = painterResource(R.drawable.drag_handle),
                  contentDescription = null,
                  tint =
                    if (isBeingDragged) accentColor
                    else onCanvasMuted.copy(alpha = if (isCentered || isActivePlaying) 0.85f else 0.52f),
                  modifier = Modifier.size(16.dp),
                )
              }
            }

            if (!isListenTogetherGuest) {
              IconButton(
                onClick = { onTrackMenuClick(currentWindowState) },
                modifier = Modifier.size(menuButtonWidthDp),
              ) {
                Icon(
                  painter = painterResource(R.drawable.more_horiz),
                  contentDescription = stringResource(R.string.more_options),
                  tint = onCanvasMuted.copy(alpha = if (isCentered || isActivePlaying) 0.9f else 0.65f),
                  modifier = Modifier.size(16.dp),
                )
              }
            } else {
              Spacer(modifier = Modifier.width(menuButtonWidthDp))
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
                      fontSize = if (isActivePlaying || isCentered || isBeingDragged) 14.5.sp else 12.5.sp,
                      fontWeight =
                        if (isActivePlaying || isCentered || isBeingDragged) FontWeight.SemiBold
                        else FontWeight.Medium,
                    )
                  } else {
                    MaterialTheme.typography.bodyMedium.copy(
                      fontSize = if (isActivePlaying || isCentered || isBeingDragged) 15.sp else 12.5.sp,
                      fontWeight =
                        if (isActivePlaying || isCentered || isBeingDragged) FontWeight.SemiBold
                        else FontWeight.Medium,
                    )
                  },
                color =
                  when {
                    isBeingDragged || isActivePlaying -> onCanvas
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
                if (isCentered && !isActivePlaying && !isListenTogetherGuest && !isBeingDragged) {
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
              if (isActivePlaying && !isBeingDragged) {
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

          // Swipe action cue chips peeking beside the circular thumbnail while swiping.
          val nodeSizePx = with(density) { baseNodeSizeDp.toPx() }
          if (swipingLeft) {
            val pillScale = if (leftArmed) 1.1f else (0.7f + 0.3f * (abs(swipeValue) / swipeThresholdPx).coerceIn(0f, 1f))
            Box(
              contentAlignment = Alignment.Center,
              modifier =
                Modifier
                  .offset {
                    IntOffset(
                      x = (arcXPx + 6.dp.toPx() - 13.dp.toPx()).roundToInt(),
                      y = (rowHeightPx / 2f - 13.dp.toPx()).roundToInt(),
                    )
                  }
                  .size(26.dp)
                  .graphicsLayer {
                    scaleX = pillScale
                    scaleY = pillScale
                    alpha = (abs(swipeValue) / swipeThresholdPx).coerceIn(0.35f, 1f)
                  }
                  .clip(CircleShape)
                  .background(if (leftArmed) accentColor else pillBgColor)
                  .border(1.dp, accentColor.copy(alpha = 0.85f), CircleShape),
            ) {
              Icon(
                painter = painterResource(R.drawable.play),
                contentDescription = null,
                tint = if (leftArmed) accentIconTint else accentColor,
                modifier = Modifier.size(13.dp),
              )
            }
          }

          if (swipingRight) {
            val pillScale = if (rightArmed) 1.1f else (0.7f + 0.3f * (abs(swipeValue) / swipeThresholdPx).coerceIn(0f, 1f))
            Box(
              contentAlignment = Alignment.Center,
              modifier =
                Modifier
                  .offset {
                    IntOffset(
                      x = (arcXPx - 6.dp.toPx() - 13.dp.toPx()).roundToInt(),
                      y = (rowHeightPx / 2f - 13.dp.toPx()).roundToInt(),
                    )
                  }
                  .size(26.dp)
                  .graphicsLayer {
                    scaleX = pillScale
                    scaleY = pillScale
                    alpha = (abs(swipeValue) / swipeThresholdPx).coerceIn(0.35f, 1f)
                  }
                  .clip(CircleShape)
                  .background(if (rightArmed) removeColor else pillBgColor)
                  .border(1.dp, removeColor.copy(alpha = 0.85f), CircleShape),
            ) {
              Icon(
                painter = painterResource(R.drawable.delete),
                contentDescription = null,
                tint = if (rightArmed) Color.White else removeColor,
                modifier = Modifier.size(13.dp),
              )
            }
          }

          // Circular album cover node: swipe LEFT to play immediately, RIGHT to delete (+ Undo).
          val nodeBorderModifier =
            when {
              swipingLeft && leftArmed -> Modifier.border(1.6.dp, accentColor, CircleShape)
              swipingRight && rightArmed -> Modifier.border(1.6.dp, removeColor, CircleShape)
              isActivePlaying ->
                Modifier
                  .border(1.2.dp, accentColor.copy(alpha = 0.85f), CircleShape)
                  .padding(2.dp)
                  .border(1.dp, canvasColor, CircleShape)
              isCentered -> Modifier.border(1.dp, onCanvas.copy(alpha = 0.55f), CircleShape)
              else -> Modifier.border(0.75.dp, onCanvas.copy(alpha = 0.18f), CircleShape)
            }

          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier
                .offset {
                  IntOffset(
                    x = (arcXPx - nodeSizePx / 2f + swipeValue).roundToInt(),
                    y = (rowHeightPx / 2f - nodeSizePx / 2f).roundToInt(),
                  )
                }
                .size(baseNodeSizeDp)
                .graphicsLayer {
                  scaleX = scale
                  scaleY = scale
                }
                .pointerInput(window.uid, canEdit, isListenTogetherGuest, swipeThresholdPx) {
                  detectHorizontalDragGestures(
                    onDragStart = {
                      if (pendingRemoval) return@detectHorizontalDragGestures
                      hapticThresholdSide = 0
                      scope.launch { swipeOffsetX.stop() }
                    },
                    onHorizontalDrag = { change, dragAmount ->
                      if (pendingRemoval) return@detectHorizontalDragGestures
                      change.consume()
                      val raw = swipeOffsetX.value + dragAmount
                      val next =
                        when {
                          raw > 0f && !canEdit ->
                            (raw * 0.18f).coerceAtMost(maxSwipeRightPx * 0.35f)
                          raw > 0f -> raw.coerceAtMost(maxSwipeRightPx)
                          raw < 0f && isListenTogetherGuest ->
                            (raw * 0.18f).coerceAtLeast(-maxSwipeLeftPx * 0.35f)
                          else -> raw.coerceAtLeast(-maxSwipeLeftPx)
                        }
                      val newSide =
                        when {
                          next <= -swipeThresholdPx && !isListenTogetherGuest -> -1
                          next >= swipeThresholdPx && canEdit -> 1
                          else -> 0
                        }
                      if (newSide != 0 && newSide != hapticThresholdSide) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                      }
                      hapticThresholdSide = newSide
                      scope.launch { swipeOffsetX.snapTo(next) }
                    },
                    onDragCancel = {
                      hapticThresholdSide = 0
                      scope.launch {
                        swipeOffsetX.animateTo(
                          targetValue = 0f,
                          animationSpec = spring(stiffness = 460f, dampingRatio = 0.82f),
                        )
                      }
                    },
                    onDragEnd = {
                      val finalX = swipeOffsetX.value
                      hapticThresholdSide = 0
                      when {
                        finalX <= -swipeThresholdPx && !isListenTogetherGuest && !pendingRemoval -> {
                          scope.launch {
                            swipeOffsetX.animateTo(
                              targetValue = 0f,
                              animationSpec = spring(stiffness = 460f, dampingRatio = 0.80f),
                            )
                          }
                          currentOnTrackPlay(currentIdxState, currentWindowState)
                        }
                        finalX >= swipeThresholdPx && canEdit && !pendingRemoval -> {
                          pendingRemoval = true
                          scope.launch {
                            swipeOffsetX.animateTo(
                              targetValue = vpWidthPx * 0.45f,
                              animationSpec = tween(durationMillis = 150),
                            )
                            currentOnTrackRemove(currentIdxState, currentWindowState)
                          }
                        }
                        else -> {
                          scope.launch {
                            swipeOffsetX.animateTo(
                              targetValue = 0f,
                              animationSpec = spring(stiffness = 460f, dampingRatio = 0.82f),
                            )
                          }
                        }
                      }
                    },
                  )
                }
                .then(nodeBorderModifier)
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

    // 4. Right-edge step chevron / PLAYING badge / chevron stack aligned strictly to centerYPx.
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(22.dp),
      modifier =
        Modifier
          .align(Alignment.CenterEnd)
          .offset { IntOffset(0, (centerYPx - vpHeightPx * 0.5f).roundToInt()) }
          .padding(end = 10.dp),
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
