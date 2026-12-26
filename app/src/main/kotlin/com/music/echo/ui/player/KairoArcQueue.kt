package echo.music.iad1tya.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.platform.LocalContext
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
import coil3.request.ImageRequest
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private val WaveformHeightsDp =
  floatArrayOf(
    4f, 7f, 10f, 6f, 12f, 8f, 11f, 5f, 12f, 9f, 6f, 10f,
    7f, 4f, 9f, 12f, 7f, 10f, 5f, 8f, 11f, 6f, 8f, 4f,
  )

private data class DialTick(
  val start: Offset,
  val end: Offset,
  val isCenter: Boolean,
  val alphaFactor: Float,
)

private class ArcDialGeometry(
  val leftTrackPath: Path,
  val spinePath: Path,
  val rightTrackPath: Path,
  val ticks: List<DialTick>,
)

private fun buildArcPath(
  radius: Float,
  centerYPx: Float,
  arcCenterXPx: Float,
  heightPx: Float,
): Path {
  val path = Path()
  val yTop = -24f
  val yBot = heightPx + 24f
  val steps = 36
  for (i in 0..steps) {
    val y = yTop + (yBot - yTop) * (i.toFloat() / steps)
    val dy = (y - centerYPx).coerceIn(-radius + 1f, radius - 1f)
    val x = arcCenterXPx - sqrt((radius * radius - dy * dy).coerceAtLeast(0f))
    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
  }
  return path
}

/**
 * Kairo's signature right-hand Curved Arc Queue ("The Wheel").
 *
 * Engineered for 60-120 FPS in Jetpack Compose:
 * - Zero per-frame recomposition during wheel scrolling, flinging, horizontal swipes, or reorder
 *   drags: continuous positions are stored in [mutableFloatStateOf] and read strictly inside layout
 *   (`offset {}`) and draw (`graphicsLayer {}`, `drawBehind {}`) phases.
 * - Pre-cached dial `Path` and tick geometry (zero `Path`/`Brush` allocations inside `onDraw`).
 * - Downsampled Coil thumbnail requests so wheel flings stay light on GPU/RAM.
 * - Warm `±6` item window so rows never pop in or tear down mid-scroll.
 *
 * Gestures:
 * - Vertical drag anywhere scrolls/previews the queue without switching playback.
 * - Drag circular thumbnail LEFT to play immediately (elastic recoil + velvety glide).
 * - Drag circular thumbnail RIGHT to remove (smooth slide/shrink/fade + Undo snackbar).
 * - Drag the two-line `=` handle vertically to reorder tracks live along the arc.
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
  val accentIconTint = if (isPureBlackCanvas) Color.Black else Color.White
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

  val context = LocalContext.current
  val density = LocalDensity.current
  val haptic = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()

  val itemSpacingDp = 62.dp
  val itemSpacingPx = with(density) { itemSpacingDp.toPx() }
  val maxIndex = (queueWindows.size - 1).coerceAtLeast(0)
  val initialIndex = currentWindowIndex.coerceIn(0, maxIndex)

  // Synchronous float state avoids spawning coroutines or recomposing during finger drags.
  val scrollPos = remember { mutableFloatStateOf(initialIndex.toFloat()) }
  val scrollAnim = remember { Animatable(initialIndex.toFloat()) }
  var scrollJob by remember { mutableStateOf<Job?>(null) }

  fun stopScrollAnim() {
    scrollJob?.cancel()
    scrollJob = null
  }

  val currentMaxIndex by rememberUpdatedState(maxIndex)

  fun animateScrollTo(
    target: Float,
    spec: AnimationSpec<Float> = spring(dampingRatio = 0.88f, stiffness = 270f),
  ) {
    stopScrollAnim()
    val clamped = target.coerceIn(0f, currentMaxIndex.toFloat())
    scrollJob =
      scope.launch {
        scrollAnim.snapTo(scrollPos.floatValue)
        scrollAnim.animateTo(clamped, animationSpec = spec) {
          scrollPos.floatValue = value
        }
      }
  }

  // Reorder state: dragDeltaYPx is read strictly in offset {}/graphicsLayer {} for zero lag.
  var draggingUid by remember { mutableStateOf<Any?>(null) }
  var dragStartIdx by remember { mutableIntStateOf(-1) }
  var dragTargetIdx by remember { mutableIntStateOf(-1) }
  val dragDeltaYPx = remember { mutableFloatStateOf(0f) }

  val currentDraggingUid by rememberUpdatedState(draggingUid)
  val currentQueueSize by rememberUpdatedState(queueWindows.size)
  val currentOnTrackMove by rememberUpdatedState(onTrackMove)
  val currentOnTrackPlay by rememberUpdatedState(onTrackPlay)
  val currentOnTrackRemove by rememberUpdatedState(onTrackRemove)

  // Cancel any active reorder cleanly if the dragged track leaves the queue.
  LaunchedEffect(queueWindows) {
    val activeDrag = draggingUid
    if (activeDrag != null && queueWindows.none { it.uid == activeDrag }) {
      draggingUid = null
      dragStartIdx = -1
      dragTargetIdx = -1
      dragDeltaYPx.floatValue = 0f
    }
  }

  // Follow the playing track ONLY when it actually changes (skip / next / song finish).
  LaunchedEffect(currentPlayingUid) {
    val targetIdx = currentWindowIndex.coerceIn(0, maxIndex).toFloat()
    if (abs(scrollPos.floatValue - targetIdx) > 0.01f) {
      animateScrollTo(
        target = targetIdx,
        spec = spring(dampingRatio = 0.88f, stiffness = 260f),
      )
    }
  }

  // Clamp cleanly when items are deleted — never yank user back to playing song.
  LaunchedEffect(queueWindows.size) {
    if (scrollPos.floatValue > maxIndex.toFloat()) {
      animateScrollTo(
        target = maxIndex.toFloat(),
        spec = spring(dampingRatio = 0.90f, stiffness = 320f),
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

  // Only recompose the window list when crossing an integer song slot (never per pixel).
  val windowCenterIdx by remember {
    derivedStateOf { scrollPos.floatValue.roundToInt().coerceIn(0, currentMaxIndex) }
  }
  val isPlayingTrackOffCenter by remember(currentWindowIndex, queueWindows.size) {
    derivedStateOf {
      currentWindowIndex in queueWindows.indices &&
        abs(scrollPos.floatValue - currentWindowIndex) > 1.15f
    }
  }

  val swipeThresholdPx = with(density) { 48.dp.toPx() }
  val maxSwipeLeftPx = with(density) { 74.dp.toPx() }
  val maxSwipeRightPx = with(density) { 78.dp.toPx() }
  val thumbSizePx = with(density) { 48.dp.toPx().roundToInt().coerceIn(96, 192) }
  val baseNodeSizeDp = 34.dp
  val baseNodeSizePx = with(density) { baseNodeSizeDp.toPx() }
  val baseNodeRadiusPx = baseNodeSizePx * 0.5f
  val rowHeightPx = itemSpacingPx
  val leftPaddingDp = 4.dp
  val dragHandleWidthDp = if (canEdit) 24.dp else 0.dp
  val menuButtonWidthDp = 26.dp
  val leftControlsPx =
    with(density) { (leftPaddingDp + dragHandleWidthDp + menuButtonWidthDp).toPx() }
  val lineStartGapPx = with(density) { 8.dp.toPx() }
  val lineEndGapPx = with(density) { 5.dp.toPx() }
  val trackHalfWidthPx = with(density) { 27.dp.toPx() }
  val metaPullMaxPx = with(density) { 4.dp.toPx() }

  BoxWithConstraints(
    modifier =
      modifier
        .fillMaxSize()
        .clipToBounds()
        .windowInsetsPadding(
          WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
        )
        .pointerInput(itemSpacingPx) {
          val velocityTracker = VelocityTracker()
          detectVerticalDragGestures(
            onDragStart = {
              if (currentDraggingUid != null) return@detectVerticalDragGestures
              velocityTracker.resetTracking()
              stopScrollAnim()
            },
            onDragEnd = {
              if (currentDraggingUid != null) return@detectVerticalDragGestures
              val velocityPxPerSec = velocityTracker.calculateVelocity().y
              // Smooth momentum projection matched to 60-120 Hz fling feel.
              val projectedIndex =
                scrollPos.floatValue - (velocityPxPerSec / itemSpacingPx) * 0.21f
              val targetIndex = projectedIndex.roundToInt().coerceIn(0, currentMaxIndex)
              animateScrollTo(
                target = targetIndex.toFloat(),
                spec = spring(dampingRatio = 0.88f, stiffness = 310f),
              )
            },
            onDragCancel = {
              if (currentDraggingUid != null) return@detectVerticalDragGestures
              val targetIndex = scrollPos.floatValue.roundToInt().coerceIn(0, currentMaxIndex)
              animateScrollTo(
                target = targetIndex.toFloat(),
                spec = spring(dampingRatio = 0.90f, stiffness = 340f),
              )
            },
            onVerticalDrag = { change, dragAmount ->
              if (currentDraggingUid != null) return@detectVerticalDragGestures
              change.consume()
              velocityTracker.addPosition(change.uptimeMillis, change.position)
              val maxIdxF = currentMaxIndex.toFloat()
              val rawNext = scrollPos.floatValue - (dragAmount / itemSpacingPx)
              val clampedNext =
                when {
                  rawNext < 0f -> rawNext * 0.22f
                  rawNext > maxIdxF -> maxIdxF + (rawNext - maxIdxF) * 0.22f
                  else -> rawNext
                }
              scrollPos.floatValue = clampedNext
            },
          )
        },
  ) {
    val vpWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
    val vpHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
    val centerYPx = vpHeightPx * 0.44f

    val arcRadiusPx =
      (vpHeightPx * 0.70f).coerceIn(
        with(density) { 270.dp.toPx() },
        with(density) { 400.dp.toPx() },
      )
    val apexXPx = vpWidthPx - with(density) { 106.dp.toPx() }
    val arcCenterXPx = apexXPx + arcRadiusPx

    val metaWidthDp =
      when {
        maxWidth >= 400.dp -> if (canEdit) 156.dp else 166.dp
        maxWidth >= 380.dp -> if (canEdit) 144.dp else 154.dp
        else -> if (canEdit) 128.dp else 138.dp
      }
    val metaWidthPx = with(density) { metaWidthDp.toPx() }
    val lineStartXPx = leftControlsPx + metaWidthPx + lineStartGapPx

    // Pre-computed dial geometry — zero Path or sqrt allocations during scrolling!
    val dialGeometry =
      remember(vpWidthPx, vpHeightPx, itemSpacingPx, arcRadiusPx, apexXPx, centerYPx) {
        val leftR = arcRadiusPx + trackHalfWidthPx
        val rightR = (arcRadiusPx - trackHalfWidthPx).coerceAtLeast(60f)
        val shortTickPx = with(density) { 4.dp.toPx() }
        val majorTickPx = with(density) { 6.5.dp.toPx() }
        val centerTickPx = with(density) { 9.dp.toPx() }
        val ticks = ArrayList<DialTick>(13)
        for (halfStep in -6..6) {
          val dy = halfStep * (itemSpacingPx * 0.5f)
          val absY = centerYPx + dy
          if (absY < 8f || absY > vpHeightPx - 8f) continue
          val clamped = dy.coerceIn(-leftR + 1f, leftR - 1f)
          val railX = arcCenterXPx - sqrt((leftR * leftR - clamped * clamped).coerceAtLeast(0f))
          val dxToCenter = arcCenterXPx - railX
          val dyToCenter = centerYPx - absY
          val dist = sqrt(dxToCenter * dxToCenter + dyToCenter * dyToCenter).coerceAtLeast(1f)
          val nx = -dxToCenter / dist
          val ny = -dyToCenter / dist
          val isCenter = halfStep == 0
          val isMajor = halfStep % 2 == 0
          val len = if (isCenter) centerTickPx else if (isMajor) majorTickPx else shortTickPx
          val alphaFactor = (1f - abs(dy) / (vpHeightPx * 0.58f)).coerceIn(0.20f, 1f)
          ticks +=
            DialTick(
              start = Offset(railX, absY),
              end = Offset(railX + nx * len, absY + ny * len),
              isCenter = isCenter,
              alphaFactor = alphaFactor,
            )
        }
        ArcDialGeometry(
          leftTrackPath = buildArcPath(leftR, centerYPx, arcCenterXPx, vpHeightPx),
          spinePath = buildArcPath(arcRadiusPx, centerYPx, arcCenterXPx, vpHeightPx),
          rightTrackPath = buildArcPath(rightR, centerYPx, arcCenterXPx, vpHeightPx),
          ticks = ticks,
        )
      }

    // Pre-computed stroke widths (avoid dp.toPx() inside hot Canvas lambda).
    val strokeLeftPx = with(density) { 1.1.dp.toPx() }
    val strokeThinPx = with(density) { 0.9.dp.toPx() }
    val strokeTickPx = with(density) { 1.dp.toPx() }
    val strokeCenterTickPx = with(density) { 1.6.dp.toPx() }
    val strokePointerPx = with(density) { 1.2.dp.toPx() }
    val pointerLenPx = with(density) { 10.dp.toPx() }
    val minLeaderPx = with(density) { 10.dp.toPx() }
    val activeStrokePx = with(density) { 1.2.dp.toPx() }
    val idleStrokePx = with(density) { 0.9.dp.toPx() }

    // 1. Concentric rotary dial tracks, radial ticks, and hero focus reticle (0 allocs per frame).
    Canvas(modifier = Modifier.fillMaxSize()) {
      drawPath(dialGeometry.leftTrackPath, arcTrackColor, style = Stroke(width = strokeLeftPx))
      drawPath(dialGeometry.spinePath, arcSpineColor, style = Stroke(width = strokeThinPx))
      drawPath(
        dialGeometry.rightTrackPath,
        arcTrackColor.copy(alpha = arcTrackColor.alpha * 0.78f),
        style = Stroke(width = strokeThinPx),
      )

      for (t in dialGeometry.ticks) {
        drawLine(
          color =
            if (t.isCenter) accentColor.copy(alpha = 0.88f)
            else arcTrackColor.copy(alpha = (arcTrackColor.alpha * 1.35f * t.alphaFactor).coerceAtMost(0.45f)),
          start = t.start,
          end = t.end,
          strokeWidth = if (t.isCenter) strokeCenterTickPx else strokeTickPx,
          cap = StrokeCap.Round,
        )
      }

      drawCircle(
        color =
          if (isPlayingTrackOffCenter) onCanvas.copy(alpha = 0.18f)
          else accentColor.copy(alpha = 0.24f),
        radius = trackHalfWidthPx,
        center = Offset(apexXPx, centerYPx),
        style = Stroke(width = strokeTickPx),
      )

      val rightRailApexX = apexXPx + trackHalfWidthPx
      drawLine(
        color = accentColor.copy(alpha = 0.60f),
        start = Offset(rightRailApexX, centerYPx),
        end = Offset(rightRailApexX + pointerLenPx, centerYPx),
        strokeWidth = strokePointerPx,
        cap = StrokeCap.Round,
      )
    }

    // 2. Warm ±6 item window — only recomposes when crossing an integer track index!
    val firstVisible = max(0, windowCenterIdx - 6)
    val lastVisible = min(maxIndex, windowCenterIdx + 6)
    val indicesToCompose =
      remember(firstVisible, lastVisible, dragStartIdx, queueWindows.size) {
        if (dragStartIdx in 0..maxIndex && dragStartIdx !in firstVisible..lastVisible) {
          (firstVisible..lastVisible).toList() + dragStartIdx
        } else {
          (firstVisible..lastVisible).toList()
        }
      }

    for (idx in indicesToCompose) {
      val window = queueWindows.getOrNull(idx) ?: continue
      val metadata = window.mediaItem.metadata ?: continue
      val isBeingDragged = draggingUid == window.uid
      val isCenteredSlot = idx == windowCenterIdx
      val isActivePlaying = window.uid == currentPlayingUid
      val neighborShiftTarget =
        when {
          draggingUid == null || isBeingDragged -> 0f
          dragTargetIdx > dragStartIdx && idx in (dragStartIdx + 1)..dragTargetIdx -> -1f
          dragTargetIdx < dragStartIdx && idx in dragTargetIdx until dragStartIdx -> 1f
          else -> 0f
        }

      key(window.uid) {
        val currentIdxState by rememberUpdatedState(idx)
        val currentWindowState by rememberUpdatedState(window)
        val neighborShiftAnim by
          animateFloatAsState(
            targetValue = neighborShiftTarget,
            animationSpec = spring(dampingRatio = 0.86f, stiffness = 460f),
            label = "ArcNeighborShift",
          )

        // Synchronous horizontal swipe state (0 coroutine launches while dragging!).
        val swipePos = remember(window.uid) { mutableFloatStateOf(0f) }
        val swipeAnim = remember(window.uid) { Animatable(0f) }
        var swipeJob by remember(window.uid) { mutableStateOf<Job?>(null) }
        val exitAlpha = remember(window.uid) { Animatable(1f) }
        var hapticThresholdSide by remember(window.uid) { mutableIntStateOf(0) }
        var pendingRemoval by remember(window.uid) { mutableStateOf(false) }

        LaunchedEffect(pendingRemoval) {
          if (pendingRemoval) {
            delay(650L)
            pendingRemoval = false
            swipePos.floatValue = 0f
            exitAlpha.snapTo(1f)
          }
        }

        fun animateSwipeTo(
          target: Float,
          spec: AnimationSpec<Float> = spring(dampingRatio = 0.82f, stiffness = 460f),
          onFinished: (() -> Unit)? = null,
        ) {
          swipeJob?.cancel()
          swipeJob =
            scope.launch {
              swipeAnim.snapTo(swipePos.floatValue)
              swipeAnim.animateTo(target, animationSpec = spec) {
                swipePos.floatValue = value
              }
              onFinished?.invoke()
            }
        }

        // Memoized subtitle & downsampled Coil request.
        val subtitleText =
          remember(metadata.id, metadata.artists, metadata.duration) {
            val dur = if (metadata.duration > 0) makeTimeString(metadata.duration * 1000L) else null
            buildString {
              append(metadata.artists.joinToString { it.name })
              if (dur != null) {
                if (isNotEmpty()) append(" • ")
                append(dur)
              }
            }
          }
        val imageRequest =
          remember(metadata.thumbnailUrl, thumbSizePx) {
            ImageRequest.Builder(context)
              .data(metadata.thumbnailUrl)
              .size(thumbSizePx)
              .build()
          }

        fun computeRawOffsetY(): Float =
          if (isBeingDragged) {
            ((dragStartIdx.toFloat() - scrollPos.floatValue) * itemSpacingPx +
              dragDeltaYPx.floatValue)
              .coerceIn(-centerYPx + rowHeightPx * 0.4f, vpHeightPx - centerYPx - rowHeightPx * 0.4f)
          } else {
            ((idx.toFloat() + neighborShiftAnim) - scrollPos.floatValue) * itemSpacingPx
          }

        fun computeArcX(offsetY: Float): Float {
          val clamped = offsetY.coerceIn(-arcRadiusPx + 1f, arcRadiusPx - 1f)
          return arcCenterXPx - sqrt((arcRadiusPx * arcRadiusPx - clamped * clamped).coerceAtLeast(0f))
        }

        fun computeScale(dist: Float): Float =
          when {
            isBeingDragged -> 1.18f
            dist < 1f -> 1.34f - dist * 0.34f
            else -> max(0.74f, 1f - (dist - 1f) * 0.09f)
          }

        val activeLeaderColor =
          when {
            isBeingDragged -> accentColor.copy(alpha = 0.85f)
            isActivePlaying -> accentColor.copy(alpha = 0.78f)
            isCenteredSlot -> onCanvas.copy(alpha = 0.46f)
            else -> leaderColor
          }
        val dotRadiusPx =
          with(density) {
            (when {
              isBeingDragged || isActivePlaying -> 2.4.dp
              isCenteredSlot -> 2.dp
              else -> 1.4.dp
            }).toPx()
          }
        val rowDragModifier =
          if (isBeingDragged) {
            Modifier
              .padding(horizontal = 4.dp)
              .clip(RoundedCornerShape(14.dp))
              .background(pillBgColor.copy(alpha = 0.94f))
              .border(1.dp, accentColor.copy(alpha = 0.72f), RoundedCornerShape(14.dp))
          } else {
            Modifier
          }

        // Dynamic zIndex updated only when drag/swipe crosses zero via derivedStateOf.
        val isSwiping by remember(window.uid) { derivedStateOf { abs(swipePos.floatValue) > 1f } }

        Box(
          modifier =
            Modifier
              .zIndex(if (isBeingDragged) 10f else if (isSwiping) 5f else 0f)
              .fillMaxWidth()
              .height(itemSpacingDp)
              .offset {
                val rowCenterY = centerYPx + computeRawOffsetY()
                IntOffset(0, (rowCenterY - rowHeightPx * 0.5f).roundToInt())
              }
              .graphicsLayer {
                val rawOffsetY = computeRawOffsetY()
                val dist = abs(rawOffsetY / itemSpacingPx)
                val rowCenterY = centerYPx + rawOffsetY
                val offscreen =
                  !isBeingDragged && (rowCenterY < -rowHeightPx || rowCenterY > vpHeightPx + rowHeightPx)
                alpha =
                  if (offscreen) 0f
                  else (if (isBeingDragged) 1f else (1f - dist * 0.19f).coerceIn(0.24f, 1f)) *
                    exitAlpha.value
              }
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
            modifier = Modifier.fillMaxSize().padding(start = leftPaddingDp),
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
                          dragDeltaYPx.floatValue = 0f
                        },
                        onVerticalDrag = { change, dragAmount ->
                          if (currentDraggingUid != window.uid) return@detectVerticalDragGestures
                          change.consume()
                          dragDeltaYPx.floatValue += dragAmount
                          val maxIdxNow = (currentQueueSize - 1).coerceAtLeast(0)
                          val newTarget =
                            (dragStartIdx + (dragDeltaYPx.floatValue / itemSpacingPx).roundToInt())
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
                            dragDeltaYPx.floatValue = 0f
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
                            dragDeltaYPx.floatValue = 0f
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
                    else
                      onCanvasMuted.copy(
                        alpha = if (isCenteredSlot || isActivePlaying) 0.85f else 0.52f,
                      ),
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
                  tint =
                    onCanvasMuted.copy(
                      alpha = if (isCenteredSlot || isActivePlaying) 0.9f else 0.65f,
                    ),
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
                  .graphicsLayer {
                    val dist = abs(computeRawOffsetY() / itemSpacingPx)
                    translationX =
                      if (!isBeingDragged && dist < 1f) (1f - dist) * metaPullMaxPx else 0f
                  },
            ) {
              Text(
                text = metadata.title,
                style =
                  if (isNothing) {
                    NothingTextStyles.trackTitle.copy(
                      fontSize = if (isActivePlaying || isCenteredSlot || isBeingDragged) 14.5.sp else 12.5.sp,
                      fontWeight =
                        if (isActivePlaying || isCenteredSlot || isBeingDragged) FontWeight.SemiBold
                        else FontWeight.Medium,
                    )
                  } else {
                    MaterialTheme.typography.bodyMedium.copy(
                      fontSize = if (isActivePlaying || isCenteredSlot || isBeingDragged) 15.sp else 12.5.sp,
                      fontWeight =
                        if (isActivePlaying || isCenteredSlot || isBeingDragged) FontWeight.SemiBold
                        else FontWeight.Medium,
                    )
                  },
                color =
                  when {
                    isBeingDragged || isActivePlaying -> onCanvas
                    isCenteredSlot -> onCanvas.copy(alpha = 0.96f)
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
                    if (isActivePlaying || isCenteredSlot) onCanvasMuted.copy(alpha = 0.88f)
                    else onCanvasMuted,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f, fill = false),
                )
                if (isCenteredSlot && !isActivePlaying && !isListenTogetherGuest && !isBeingDragged) {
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

            // Draw-phase leader line + anchor dot (zero Brush allocations, zero recomposition!).
            Box(
              modifier =
                Modifier
                  .weight(1f)
                  .height(8.dp)
                  .drawBehind {
                    val rawOffsetY = computeRawOffsetY()
                    val dist = abs(rawOffsetY / itemSpacingPx)
                    val arcX = computeArcX(rawOffsetY)
                    val scaledR = baseNodeRadiusPx * computeScale(dist)
                    val w =
                      (arcX - scaledR - lineStartXPx - lineEndGapPx).coerceAtLeast(minLeaderPx)
                        .coerceAtMost(size.width)
                    val cy = size.height * 0.5f
                    val endX = (w - dotRadiusPx).coerceAtLeast(0f)
                    drawLine(
                      color = activeLeaderColor,
                      start = Offset(0f, cy),
                      end = Offset(endX, cy),
                      strokeWidth = if (isActivePlaying || isCenteredSlot) activeStrokePx else idleStrokePx,
                      cap = StrokeCap.Round,
                    )
                    drawCircle(
                      color = activeLeaderColor,
                      radius = dotRadiusPx,
                      center = Offset(endX, cy),
                    )
                  },
            )
          }

          // Left-swipe Play cue pill (always transformed strictly in layout/draw phases).
          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier
                .offset {
                  val arcX = computeArcX(computeRawOffsetY())
                  IntOffset(
                    x = (arcX - 7.dp.toPx()).roundToInt(),
                    y = (rowHeightPx * 0.5f - 13.dp.toPx()).roundToInt(),
                  )
                }
                .size(26.dp)
                .graphicsLayer {
                  val sv = swipePos.floatValue
                  val progress = ((-sv) / swipeThresholdPx).coerceIn(0f, 1f)
                  alpha = if (sv < -4f && !isListenTogetherGuest) progress else 0f
                  val s = if (sv <= -swipeThresholdPx) 1.12f else 0.65f + 0.35f * progress
                  scaleX = s
                  scaleY = s
                }
                .clip(CircleShape)
                .background(accentColor),
          ) {
            Icon(
              painter = painterResource(R.drawable.play),
              contentDescription = null,
              tint = accentIconTint,
              modifier = Modifier.size(13.dp),
            )
          }

          // Right-swipe Delete cue pill (only active when editable).
          if (canEdit) {
            Box(
              contentAlignment = Alignment.Center,
              modifier =
                Modifier
                  .offset {
                    val arcX = computeArcX(computeRawOffsetY())
                    IntOffset(
                      x = (arcX - 19.dp.toPx()).roundToInt(),
                      y = (rowHeightPx * 0.5f - 13.dp.toPx()).roundToInt(),
                    )
                  }
                  .size(26.dp)
                  .graphicsLayer {
                    val sv = swipePos.floatValue
                    val progress = (sv / swipeThresholdPx).coerceIn(0f, 1f)
                    alpha = if (sv > 4f) progress else 0f
                    val s = if (sv >= swipeThresholdPx) 1.12f else 0.65f + 0.35f * progress
                    scaleX = s
                    scaleY = s
                  }
                  .clip(CircleShape)
                  .background(removeColor),
            ) {
              Icon(
                painter = painterResource(R.drawable.delete),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(13.dp),
              )
            }
          }

          // Circular album art node positioned strictly in layout/draw phases for 120 FPS fluid motion.
          val nodeBorderModifier =
            when {
              isActivePlaying ->
                Modifier
                  .border(1.2.dp, accentColor.copy(alpha = 0.85f), CircleShape)
                  .padding(2.dp)
                  .border(1.dp, canvasColor, CircleShape)
              isCenteredSlot -> Modifier.border(1.dp, onCanvas.copy(alpha = 0.55f), CircleShape)
              else -> Modifier.border(0.75.dp, onCanvas.copy(alpha = 0.18f), CircleShape)
            }

          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier
                .offset {
                  val rawOffsetY = computeRawOffsetY()
                  val arcX = computeArcX(rawOffsetY)
                  IntOffset(
                    x = (arcX - baseNodeRadiusPx + swipePos.floatValue).roundToInt(),
                    y = (rowHeightPx * 0.5f - baseNodeRadiusPx).roundToInt(),
                  )
                }
                .size(baseNodeSizeDp)
                .graphicsLayer {
                  val dist = abs(computeRawOffsetY() / itemSpacingPx)
                  val s = computeScale(dist) * (0.72f + 0.28f * exitAlpha.value)
                  scaleX = s
                  scaleY = s
                }
                .pointerInput(window.uid, canEdit, isListenTogetherGuest, swipeThresholdPx) {
                  detectHorizontalDragGestures(
                    onDragStart = {
                      if (pendingRemoval) return@detectHorizontalDragGestures
                      swipeJob?.cancel()
                      hapticThresholdSide = 0
                    },
                    onHorizontalDrag = { change, dragAmount ->
                      if (pendingRemoval) return@detectHorizontalDragGestures
                      change.consume()
                      val raw = swipePos.floatValue + dragAmount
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
                      swipePos.floatValue = next
                    },
                    onDragCancel = {
                      hapticThresholdSide = 0
                      animateSwipeTo(0f)
                    },
                    onDragEnd = {
                      val finalX = swipePos.floatValue
                      hapticThresholdSide = 0
                      when {
                        finalX <= -swipeThresholdPx && !isListenTogetherGuest && !pendingRemoval -> {
                          // Play immediately with crisp elastic recoil.
                          animateSwipeTo(
                            target = 0f,
                            spec = spring(dampingRatio = 0.60f, stiffness = 380f),
                          )
                          currentOnTrackPlay(currentIdxState, currentWindowState)
                        }
                        finalX >= swipeThresholdPx && canEdit && !pendingRemoval -> {
                          pendingRemoval = true
                          swipeJob?.cancel()
                          swipeJob =
                            scope.launch {
                              launch {
                                exitAlpha.animateTo(
                                  targetValue = 0f,
                                  animationSpec = tween(190, easing = FastOutSlowInEasing),
                                )
                              }
                              swipeAnim.snapTo(swipePos.floatValue)
                              swipeAnim.animateTo(
                                targetValue = vpWidthPx * 0.42f,
                                animationSpec = tween(190, easing = FastOutSlowInEasing),
                              ) {
                                swipePos.floatValue = value
                              }
                              currentOnTrackRemove(currentIdxState, currentWindowState)
                            }
                        }
                        else -> {
                          animateSwipeTo(0f)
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
              model = imageRequest,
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

    // 3. Clean top & bottom gradient scrims (soft edge fade, zero overlap noise).
    Box(
      modifier =
        Modifier
          .align(Alignment.TopCenter)
          .fillMaxWidth()
          .height(38.dp)
          .background(
            Brush.verticalGradient(listOf(canvasColor, canvasColor.copy(alpha = 0f))),
          ),
    )
    Box(
      modifier =
        Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .height(46.dp)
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
          val arrow = if (currentWindowIndex < windowCenterIdx) "↑" else "↓"
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier
                .clip(CircleShape)
                .background(pillBgColor)
                .border(width = 1.dp, color = accentColor.copy(alpha = 0.65f), shape = CircleShape)
                .clickable {
                  animateScrollTo(
                    target = currentWindowIndex.toFloat(),
                    spec = spring(dampingRatio = 0.88f, stiffness = 260f),
                  )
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
