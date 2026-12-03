package org.catrobat.paintroid.ui.tools

import android.graphics.Paint
import android.graphics.Paint.Cap
import android.text.Editable
import android.text.InputFilter
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.SeekBar
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import org.catrobat.paintroid.R
import org.catrobat.paintroid.tools.helper.DefaultNumberRangeFilter
import org.catrobat.paintroid.tools.options.BlurToolOptionsView
import org.catrobat.paintroid.tools.options.BrushToolOptionsView.OnBrushChangedListener
import org.catrobat.paintroid.tools.options.BrushToolOptionsView.OnBrushPreviewListener
import org.catrobat.paintroid.tools.options.BrushToolPreview
import java.util.Locale

class DefaultBlurToolOptionsView(rootView: ViewGroup) : BlurToolOptionsView {
    private val brushSizeText: EditText
    private val brushWidthSeekBar: SeekBar
    private val strokeCapButtonsGroup: ChipGroup
    private val buttonCircle: Chip
    private val buttonRect: Chip
    private val brushToolPreview: BrushToolPreview
    private val topLayout: View
    private val bottomLayout: View
    private val strengthSeekBar: SeekBar
    private val strengthInput: EditText
    private var brushChangedListener: OnBrushChangedListener? = null
    private var callback: BlurToolOptionsView.Callback? = null

    init {
        val v = LayoutInflater.from(rootView.context).inflate(R.layout.dialog_pocketpaint_blur_tool, rootView, true)
        strokeCapButtonsGroup = v.findViewById(R.id.pocketpaint_stroke_types)
        buttonCircle = v.findViewById(R.id.pocketpaint_stroke_ibtn_circle)
        buttonRect = v.findViewById(R.id.pocketpaint_stroke_ibtn_rect)
        brushWidthSeekBar = v.findViewById(R.id.pocketpaint_stroke_width_seek_bar)
        brushSizeText = v.findViewById(R.id.pocketpaint_stroke_width_width_text)
        brushToolPreview = v.findViewById(R.id.pocketpaint_brush_tool_preview)
        topLayout = v.findViewById(R.id.pocketpaint_blur_top_layout)
        bottomLayout = v.findViewById(R.id.pocketpaint_blur_bottom_layout)
        strengthSeekBar = v.findViewById(R.id.pocketpaint_blur_strength_seek_bar)
        strengthInput = v.findViewById(R.id.pocketpaint_blur_strength_input)

        brushSizeText.filters = arrayOf<InputFilter>(DefaultNumberRangeFilter(1, 100))
        strengthInput.filters = arrayOf<InputFilter>(DefaultNumberRangeFilter(1, 100))
        strengthSeekBar.progress = 60
        strengthInput.setText("60")

        buttonCircle.setOnClickListener {
            brushChangedListener?.setCap(Cap.ROUND)
            buttonCircle.isChecked = true
            buttonRect.isChecked = false
            invalidate()
        }
        buttonRect.setOnClickListener {
            brushChangedListener?.setCap(Cap.SQUARE)
            buttonRect.isChecked = true
            buttonCircle.isChecked = false
            invalidate()
        }

        brushWidthSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                val cur = progress.coerceAtLeast(1)
                if (cur != progress) seekBar.progress = cur
                brushChangedListener?.setStrokeWidth(cur)
                if (fromUser) brushSizeText.setText(String.format(Locale.getDefault(), "%d", cur))
                brushToolPreview.invalidate()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar) {
                brushSizeText.setText(String.format(Locale.getDefault(), "%d", seekBar.progress))
            }
        })

        brushSizeText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable) {
                val valInt = s.toString().toIntOrNull()?.coerceIn(1, 100) ?: 1
                if (brushWidthSeekBar.progress != valInt) brushWidthSeekBar.progress = valInt
            }
        })

        strengthSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                val cur = progress.coerceAtLeast(1)
                if (cur != progress) seekBar.progress = cur
                callback?.onStrengthChanged(cur)
                if (fromUser) strengthInput.setText(String.format(Locale.getDefault(), "%d", cur))
            }
            override fun onStartTrackingTouch(seekBar: SeekBar) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar) {
                strengthInput.setText(String.format(Locale.getDefault(), "%d", seekBar.progress))
            }
        })

        strengthInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable) {
                val valInt = s.toString().toIntOrNull()?.coerceIn(1, 100) ?: 1
                if (strengthSeekBar.progress != valInt) strengthSeekBar.progress = valInt
            }
        })
    }

    override fun setCallback(callback: BlurToolOptionsView.Callback) { this.callback = callback }
    override fun hideCaps() { strokeCapButtonsGroup.visibility = View.GONE }
    override fun setCurrentPaint(paint: Paint) {
        if (paint.strokeCap == Cap.ROUND) {
            buttonCircle.isSelected = true; buttonRect.isSelected = false
        } else {
            buttonCircle.isSelected = false; buttonRect.isSelected = true
        }
        brushWidthSeekBar.progress = paint.strokeWidth.toInt().coerceIn(1, 100)
        brushSizeText.setText(String.format(Locale.getDefault(), "%d", brushWidthSeekBar.progress))
    }
    override fun setStrokeCapButtonChecked(strokeCap: Cap) {
        when (strokeCap) {
            Cap.ROUND -> strokeCapButtonsGroup.check(buttonCircle.id)
            Cap.SQUARE -> strokeCapButtonsGroup.check(buttonRect.id)
            else -> {}
        }
    }
    override fun setBrushChangedListener(onBrushChangedListener: OnBrushChangedListener) { this.brushChangedListener = onBrushChangedListener }
    override fun setBrushPreviewListener(onBrushPreviewListener: OnBrushPreviewListener) {
        brushToolPreview.setListener(onBrushPreviewListener); brushToolPreview.invalidate()
    }
    override fun invalidate() { brushToolPreview.invalidate() }
    override fun getTopToolOptions(): View = topLayout
    override fun getBottomToolOptions(): View = bottomLayout
}
