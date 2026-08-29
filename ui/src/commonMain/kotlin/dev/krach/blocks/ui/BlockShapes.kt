package dev.krach.blocks.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import dev.krach.blocks.layout.LayoutMetrics
import dev.krach.blocks.layout.Rect
import kotlin.math.min

/**
 * The puzzle-piece outlines.
 *
 * A block is drawn as one or more horizontal bars: an ordinary statement is a single bar, while a C
 * block is a top bar, a spine down the left of each mouth, and a closing bar. Building the outline
 * per bar keeps the maths simple and makes nested mouths fall out for free.
 */
object BlockShapes {

    /**
     * @param nubOffset how far in from the left edge the bottom nub sits. Mouths put theirs past the
     *   indent so the first block inside clicks into it.
     */
    fun barPath(
        rect: Rect,
        metrics: LayoutMetrics,
        topNotch: Boolean,
        bottomNub: Boolean,
        roundTop: Boolean,
        roundBottom: Boolean,
        hat: Boolean = false,
        nubOffset: Float = 0f,
    ): Path {
        val path = Path()
        val left = rect.x
        val right = rect.right
        val top = rect.y
        val bottom = rect.bottom
        val corner = metrics.corner
        val topCorner = if (roundTop) corner else 0f
        val bottomCorner = if (roundBottom) corner else 0f
        val notchDepth = metrics.notchHeight
        val notchSlope = notchDepth

        if (hat) {
            val hatWidth = min(rect.width, metrics.hatExtra * 5f)
            path.moveTo(left, top + metrics.hatExtra)
            path.quadraticTo(
                left + hatWidth * 0.5f,
                top - metrics.hatExtra * 0.35f,
                left + hatWidth,
                top + metrics.hatExtra,
            )
            path.lineTo(right - topCorner, top + metrics.hatExtra)
            if (topCorner > 0f) {
                path.quadraticTo(right, top + metrics.hatExtra, right, top + metrics.hatExtra + topCorner)
            }
        } else {
            path.moveTo(left + topCorner, top)
            if (topNotch) {
                path.lineTo(left + metrics.notchX, top)
                path.lineTo(left + metrics.notchX + notchSlope, top + notchDepth)
                path.lineTo(left + metrics.notchX + metrics.notchWidth - notchSlope, top + notchDepth)
                path.lineTo(left + metrics.notchX + metrics.notchWidth, top)
            }
            path.lineTo(right - topCorner, top)
            if (topCorner > 0f) path.quadraticTo(right, top, right, top + topCorner)
        }

        path.lineTo(right, bottom - bottomCorner)
        if (bottomCorner > 0f) path.quadraticTo(right, bottom, right - bottomCorner, bottom)

        if (bottomNub) {
            val nubStart = left + nubOffset + metrics.notchX
            path.lineTo(nubStart + metrics.notchWidth, bottom)
            path.lineTo(nubStart + metrics.notchWidth - notchSlope, bottom + notchDepth)
            path.lineTo(nubStart + notchSlope, bottom + notchDepth)
            path.lineTo(nubStart, bottom)
        }

        path.lineTo(left + bottomCorner, bottom)
        if (bottomCorner > 0f) path.quadraticTo(left, bottom, left, bottom - bottomCorner)

        if (hat) {
            // The left edge runs straight back up to where the hat's curve started.
            path.lineTo(left, top + metrics.hatExtra)
        } else {
            path.lineTo(left, top + topCorner)
            if (topCorner > 0f) path.quadraticTo(left, top, left + topCorner, top)
        }
        path.close()
        return path
    }

    /** The rounded pill used by value reporters. */
    fun pillPath(rect: Rect): Path {
        val radius = rect.height / 2f
        val path = Path()
        path.moveTo(rect.x + radius, rect.y)
        path.lineTo(rect.right - radius, rect.y)
        path.quadraticTo(rect.right, rect.y, rect.right, rect.centerY)
        path.quadraticTo(rect.right, rect.bottom, rect.right - radius, rect.bottom)
        path.lineTo(rect.x + radius, rect.bottom)
        path.quadraticTo(rect.x, rect.bottom, rect.x, rect.centerY)
        path.quadraticTo(rect.x, rect.y, rect.x + radius, rect.y)
        path.close()
        return path
    }

    /** The hexagon used by conditions, so a true/false block visibly only fits a condition slot. */
    fun hexagonPath(rect: Rect): Path {
        val inset = min(rect.height / 2f, rect.width / 2f)
        val path = Path()
        path.moveTo(rect.x + inset, rect.y)
        path.lineTo(rect.right - inset, rect.y)
        path.lineTo(rect.right, rect.centerY)
        path.lineTo(rect.right - inset, rect.bottom)
        path.lineTo(rect.x + inset, rect.bottom)
        path.lineTo(rect.x, rect.centerY)
        path.close()
        return path
    }

    /** The little triangle that marks a dropdown. */
    fun dropdownArrow(centre: Offset, size: Float): Path {
        val path = Path()
        path.moveTo(centre.x - size / 2f, centre.y - size / 4f)
        path.lineTo(centre.x + size / 2f, centre.y - size / 4f)
        path.lineTo(centre.x, centre.y + size / 2f)
        path.close()
        return path
    }
}
