/*
 * Paintroid: An image manipulation application for Android.
 *  Copyright (C) 2010-2022 The Catrobat Team
 * (<http://developer.catrobat.org/credits>)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package org.catrobat.paintroid.tools.implementation

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Paint.Cap
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.BlurMaskFilter
import android.graphics.DashPathEffect
import android.graphics.Shader
import org.catrobat.paintroid.tools.BrushPreset
import org.catrobat.paintroid.R
import org.catrobat.paintroid.tools.ToolPaint

const val STROKE_25 = 25f
const val STROKE_10 = 10f

class DefaultToolPaint(private val context: Context) : ToolPaint {
    private val bitmapPaint = Paint().apply {
        reset()
        isAntiAlias = antialiasing
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Cap.ROUND
        strokeWidth = STROKE_25
    }

    private val cachedCheckeredShader: Shader? by lazy {
        BitmapFactory.decodeResource(context.resources, R.drawable.pocketpaint_checkeredbg)?.let {
            BitmapShader(it, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        }
    }

    override val checkeredShader: Shader?
        get() = cachedCheckeredShader

    override val previewPaint: Paint
        get() = Paint().apply { set(bitmapPaint) }

    override val previewColor: Int
        get() = previewPaint.color

    override var color: Int
        get() = bitmapPaint.color
        set(color) {
            bitmapPaint.color = color
            previewPaint.set(bitmapPaint)
            previewPaint.xfermode = null
            if (Color.alpha(color) == 0) {
                previewPaint.shader = checkeredShader
                previewPaint.color = Color.BLACK
                bitmapPaint.xfermode = eraseXfermode
                bitmapPaint.alpha = 0
            } else {
                bitmapPaint.xfermode = null
            }
        }

    private var currentBrushPreset = BrushPreset.ROUND

    override var brushPreset: BrushPreset
        get() = currentBrushPreset
        set(value) {
            currentBrushPreset = value
            when (value) {
                BrushPreset.ROUND -> {
                    strokeCap = Cap.ROUND
                    bitmapPaint.strokeJoin = Paint.Join.ROUND
                    bitmapPaint.maskFilter = null
                    bitmapPaint.pathEffect = null
                }
                BrushPreset.SQUARE -> {
                    strokeCap = Cap.SQUARE
                    bitmapPaint.strokeJoin = Paint.Join.MITER
                    bitmapPaint.maskFilter = null
                    bitmapPaint.pathEffect = null
                }
                BrushPreset.AIRBRUSH -> {
                    strokeCap = Cap.ROUND
                    bitmapPaint.strokeJoin = Paint.Join.ROUND
                    bitmapPaint.pathEffect = null
                    applyBrushEffects()
                }
                BrushPreset.DASHED -> {
                    strokeCap = Cap.ROUND
                    bitmapPaint.strokeJoin = Paint.Join.ROUND
                    bitmapPaint.maskFilter = null
                    applyBrushEffects()
                }
            }
            previewPaint.set(bitmapPaint)
        }

    private fun applyBrushEffects() {
        val w = bitmapPaint.strokeWidth.coerceAtLeast(1f)
        when (currentBrushPreset) {
            BrushPreset.AIRBRUSH -> {
                val radius = (w * 0.75f).coerceIn(2f, 32f)
                bitmapPaint.maskFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL)
                bitmapPaint.pathEffect = null
            }
            BrushPreset.DASHED -> {
                val dash = (w * 1.1f).coerceAtLeast(2f)
                val gap = (w * 1.6f).coerceAtLeast(3f)
                bitmapPaint.maskFilter = null
                bitmapPaint.pathEffect = DashPathEffect(floatArrayOf(dash, gap), 0f)
            }
            else -> {}
        }
    }

    override var strokeWidth: Float
        get() = bitmapPaint.strokeWidth
        set(strokeWidth) {
            bitmapPaint.strokeWidth = strokeWidth
            previewPaint.strokeWidth = strokeWidth
            var antiAliasing = antialiasing
            if (strokeWidth <= 1) {
                antiAliasing = false
            }
            bitmapPaint.isAntiAlias = antiAliasing
            previewPaint.isAntiAlias = antiAliasing
            applyBrushEffects()
        }

    override var strokeCap: Cap
        get() = bitmapPaint.strokeCap
        set(strokeCap) {
            bitmapPaint.strokeCap = strokeCap
            previewPaint.strokeCap = strokeCap
            if (currentBrushPreset == BrushPreset.ROUND || currentBrushPreset == BrushPreset.SQUARE) {
                currentBrushPreset = if (strokeCap == Cap.SQUARE) BrushPreset.SQUARE else BrushPreset.ROUND
            }
        }

    override var paint: Paint
        get() = bitmapPaint
        set(paint) {
            bitmapPaint.set(paint)
            previewPaint.set(paint)
        }

    override val eraseXfermode: PorterDuffXfermode
        get() = PorterDuffXfermode(PorterDuff.Mode.CLEAR)

    companion object {
        var antialiasing = true
        fun arePaintEquals(paint1: Paint, paint2: Paint): Boolean =
            paint1.color == paint2.color && paint1.strokeCap == paint2.strokeCap && paint1.isAntiAlias == paint2.isAntiAlias && paint1.strokeJoin == paint2.strokeJoin && paint1.style == paint2.style
    }

    override fun setAntialiasing() {
        bitmapPaint.isAntiAlias = antialiasing
        previewPaint.isAntiAlias = antialiasing
    }
}
