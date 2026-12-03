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
package org.catrobat.paintroid.command.serialization

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.DashPathEffect
import android.graphics.Paint
import com.esotericsoftware.kryo.Kryo
import com.esotericsoftware.kryo.io.Input
import com.esotericsoftware.kryo.io.Output
import org.catrobat.paintroid.tools.implementation.DefaultToolPaint
import org.catrobat.paintroid.tools.implementation.WatercolorTool

class PaintSerializer(version: Int, private val activityContext: Context) : VersionSerializer<Paint>(version) {

    override fun write(kryo: Kryo, output: Output, paint: Paint) {
        with(output) {
            writeInt(paint.color)
            writeFloat(paint.strokeWidth)
            writeInt(paint.strokeCap.ordinal)
            writeBoolean(paint.isAntiAlias)
            writeInt(paint.style.ordinal)
            writeInt(paint.strokeJoin.ordinal)
            writeBoolean(paint.maskFilter != null)
            writeInt(paint.alpha)
            val brushKind = when {
                paint.pathEffect != null -> 2
                paint.maskFilter != null -> 1
                else -> 0
            }
            writeInt(brushKind)
        }
    }

    override fun read(kryo: Kryo, input: Input, type: Class<out Paint>): Paint =
        super.handleVersions(this, kryo, input, type)

    override fun readV1(serializer: VersionSerializer<Paint>, kryo: Kryo, input: Input, type: Class<out Paint>): Paint {
        val toolPaint = DefaultToolPaint(activityContext).apply {
            with(input) {
                color = readInt()
                strokeWidth = readFloat()
                strokeCap = Paint.Cap.values()[readInt()]
            }
        }

        return toolPaint.paint.apply {
            with(input) {
                isAntiAlias = readBoolean()
                style = Paint.Style.values()[readInt()]
                strokeJoin = Paint.Join.values()[readInt()]
            }
        }
    }

    override fun readV2(serializer: VersionSerializer<Paint>, kryo: Kryo, input: Input, type: Class<out Paint>): Paint {
        val toolPaint = DefaultToolPaint(activityContext).apply {
            with(input) {
                color = readInt()
                strokeWidth = readFloat()
                strokeCap = Paint.Cap.values()[readInt()]
            }
        }
        return toolPaint.paint.apply {
            with(input) {
                isAntiAlias = readBoolean()
                style = Paint.Style.values()[readInt()]
                strokeJoin = Paint.Join.values()[readInt()]
                val hadFilter: Boolean = input.readBoolean()
                alpha = input.readInt()
                if (hadFilter) maskFilter = BlurMaskFilter(WatercolorTool.calcRange(alpha), BlurMaskFilter.Blur.INNER)
            }
        }
    }

    override fun readCurrentVersion(kryo: Kryo, input: Input, type: Class<out Paint>): Paint {
        val toolPaint = DefaultToolPaint(activityContext).apply {
            with(input) {
                color = readInt()
                strokeWidth = readFloat()
                strokeCap = Paint.Cap.values()[readInt()]
            }
        }
        return toolPaint.paint.apply {
            with(input) {
                isAntiAlias = readBoolean()
                style = Paint.Style.values()[readInt()]
                strokeJoin = Paint.Join.values()[readInt()]
                val hadFilter: Boolean = input.readBoolean()
                alpha = input.readInt()
                val brushKind = input.readInt()
                if (brushKind == 2) {
                    val w = strokeWidth.coerceAtLeast(1f)
                    pathEffect = DashPathEffect(floatArrayOf((w * 1.1f).coerceAtLeast(2f), (w * 1.6f).coerceAtLeast(3f)), 0f)
                } else if (hadFilter) {
                    maskFilter = if (brushKind == 1) {
                        BlurMaskFilter((strokeWidth * 0.55f).coerceAtLeast(1.5f), BlurMaskFilter.Blur.NORMAL)
                    } else {
                        BlurMaskFilter(WatercolorTool.calcRange(alpha), BlurMaskFilter.Blur.INNER)
                    }
                }
            }
        }
    }
}
