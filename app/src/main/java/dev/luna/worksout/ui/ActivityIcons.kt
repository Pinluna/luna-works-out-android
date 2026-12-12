package dev.luna.worksout.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.drawable.Drawable
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import dev.luna.worksout.R
import dev.luna.worksout.data.Profile

/** Which activity icon set the user picked when they chose their profile. */
fun activityIconRes(type: String, gender: String): Int = when (type) {
    "walk" -> if (gender == Profile.GENDER_WOMAN) {
        R.drawable.ic_activity_walk_female
    } else {
        R.drawable.ic_activity_walk_male
    }

    "run" -> if (gender == Profile.GENDER_WOMAN) {
        R.drawable.ic_activity_run_female
    } else {
        R.drawable.ic_activity_run_male
    }

    "hike" -> if (gender == Profile.GENDER_WOMAN) {
        R.drawable.ic_activity_hike_female
    } else {
        R.drawable.ic_activity_hike_male
    }

    "ride" -> R.drawable.ic_activity_ride
    "drive" -> R.drawable.ic_activity_drive
    else -> if (gender == Profile.GENDER_WOMAN) {
        R.drawable.ic_activity_run_female
    } else {
        R.drawable.ic_activity_run_male
    }
}

/**
 * The square activity artwork. [framed] puts it on a translucent rounded tile,
 * which keeps the white/light parts of the art legible on every background.
 */
@Composable
fun ActivityIcon(
    type: String,
    gender: String,
    size: Dp,
    modifier: Modifier = Modifier,
    framed: Boolean = false,
    contentDescription: String? = null,
) {
    val painter = painterResource(activityIconRes(type, gender))
    val imageModifier = if (framed) {
        modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.24f))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0x1FFFFFFF), Color(0x0AFFFFFF)),
                ),
            )
            .border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(size * 0.24f))
    } else {
        modifier.size(size)
    }

    if (framed) {
        Box(imageModifier, contentAlignment = Alignment.Center) {
            Image(
                painter = painter,
                contentDescription = contentDescription,
                modifier = Modifier.size(size * 0.92f),
                contentScale = ContentScale.Fit,
            )
        }
    } else {
        Image(
            painter = painter,
            contentDescription = contentDescription,
            modifier = imageModifier,
            contentScale = ContentScale.Fit,
        )
    }
}

@DrawableRes
fun activityIconResFor(type: String, gender: String?): Int =
    activityIconRes(type, gender.orEmpty())

/** Draws the activity artwork into a square bitmap, for notifications and video. */
fun activityIconBitmap(
    context: Context,
    type: String,
    gender: String,
    sizePx: Int,
    background: Boolean = false,
): Bitmap {
    val size = sizePx.coerceAtLeast(8)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    if (background) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(10, 16, 28)
        }
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = size * 0.035f
        paint.color = AndroidColor.argb(120, 255, 255, 255)
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - paint.strokeWidth / 2, paint)
    }
    val icon = ContextCompat.getDrawable(context, activityIconRes(type, gender))
    if (icon != null) {
        val inset = if (background) (size * 0.16f).toInt() else 0
        icon.setBounds(inset, inset, size - inset, size - inset)
        icon.draw(canvas)
    }
    return bitmap
}

/**
 * The marker shown on the journey map and burned into the video: a white disc
 * with the activity art inside. The disc keeps the artwork legible over bright
 * satellite imagery.
 */
class ActivityMarkerDrawable(
    private val icon: Drawable,
    private val sizePx: Int,
) : Drawable() {
    private val disc = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = AndroidColor.argb(210, 10, 16, 28)
    }

    override fun getIntrinsicWidth(): Int = sizePx

    override fun getIntrinsicHeight(): Int = sizePx

    override fun draw(canvas: Canvas) {
        val bounds = bounds
        val cx = bounds.exactCenterX()
        val cy = bounds.exactCenterY()
        val radius = minOf(bounds.width(), bounds.height()) / 2f
        disc.color = AndroidColor.rgb(245, 247, 255)
        canvas.drawCircle(cx, cy, radius, disc)
        ring.strokeWidth = sizePx * 0.07f
        canvas.drawCircle(cx, cy, radius - ring.strokeWidth / 2, ring)
        val inset = (radius * 0.2f).toInt()
        icon.setBounds(
            bounds.left + inset,
            bounds.top + inset,
            bounds.right - inset,
            bounds.bottom - inset,
        )
        icon.draw(canvas)
    }

    override fun setAlpha(alpha: Int) {
        icon.alpha = alpha
        disc.alpha = alpha
    }

    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
        icon.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Drawable")
    override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
}

fun activityMarkerDrawable(
    context: Context,
    type: String,
    gender: String,
    sizePx: Int,
): Drawable? {
    val icon = ContextCompat.getDrawable(context, activityIconRes(type, gender)) ?: return null
    return ActivityMarkerDrawable(icon, sizePx)
}

/**
 * The marker pre-rendered into a bitmap. osmdroid redraws its overlay every
 * frame, so drawing hundreds of vector paths in the loop would make playback
 * stutter on older phones.
 */
fun activityMarkerBitmap(
    context: Context,
    type: String,
    gender: String,
    sizePx: Int,
): Bitmap {
    val size = sizePx.coerceAtLeast(8)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    activityMarkerDrawable(context, type, gender, size)?.let { marker ->
        marker.setBounds(0, 0, size, size)
        marker.draw(canvas)
    }
    return bitmap
}
