package me.relex.largeimage.compose

import android.graphics.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isUnspecified
import androidx.compose.ui.layout.LayoutCoordinates
import me.relex.largeimage.core.model.LargeImageInfo
import kotlin.math.roundToInt

/**
 * Captures the composable's bounds as the hero transition start rect (requires Compose UI 1.9+).
 *
 * ```
 * val density = LocalDensity.current
 * var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
 *
 * Box(
 *     modifier = Modifier
 *         .clip(RoundedCornerShape(cornerRadiusDp))
 *         .onGloballyPositioned { coords = it }
 *         .clickable {
 *             val info = LargeImageInfo.Builder().apply {
 *                 imageUrl(url)
 *                 sharedTransitionCoordinates(coords, with(density) { cornerRadiusDp.toPx() })
 *             }.build()
 *             onClick(info)
 *         }
 * )
 * ```
 *
 * @param coordinates coordinates from `onGloballyPositioned`; no-op when null or detached
 * @param radius corner radius in px, or null to set it via [LargeImageInfo.Builder.cornerRadius]
 */
fun LargeImageInfo.Builder.sharedTransitionCoordinates(
    coordinates: LayoutCoordinates?,
    radius: Float? = null,
): LargeImageInfo.Builder {
    if (coordinates == null || !coordinates.isAttached) return this
    val topLeft = coordinates.localToScreen(Offset.Zero)
    if (topLeft.isUnspecified) return this
    val left = topLeft.x.roundToInt()
    val top = topLeft.y.roundToInt()
    sharedTransitionRect(
        Rect(left, top, left + coordinates.size.width, top + coordinates.size.height)
    )
    radius?.let { cornerRadius(it) }
    return this
}
