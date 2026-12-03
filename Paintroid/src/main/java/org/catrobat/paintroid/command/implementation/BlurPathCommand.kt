package org.catrobat.paintroid.command.implementation

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import org.catrobat.paintroid.command.Command
import org.catrobat.paintroid.contract.LayerContracts
import org.catrobat.paintroid.tools.helper.BlurProcessor

class BlurPathCommand(
    val pointPath: MutableList<PointF>,
    val brushSize: Float,
    val strength: Int,
    val strokeCap: Paint.Cap
) : Command {
    private val replacePaint = Paint().apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC)
    }

    override fun run(canvas: Canvas, layerModel: LayerContracts.Model) {
        val layerBitmap = layerModel.currentLayer?.bitmap ?: return
        val source = layerBitmap.copy(Bitmap.Config.ARGB_8888, false)
        val working = layerBitmap.copy(Bitmap.Config.ARGB_8888, true)
        BlurProcessor.applyBlurAlongPath(source, working, pointPath, brushSize, strength, strokeCap)
        canvas.drawBitmap(working, 0f, 0f, replacePaint)
        source.recycle()
        working.recycle()
    }

    override fun freeResources() {
        pointPath.clear()
    }
}
