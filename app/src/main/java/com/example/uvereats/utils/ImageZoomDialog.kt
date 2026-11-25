package com.example.uvereats.utils

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.PointF
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.ImageView
import com.google.android.material.button.MaterialButton

object ImageZoomDialog {

    @SuppressLint("ClickableViewAccessibility")
    fun mostrar(context: Context, bitmap: Bitmap?) {
        if (bitmap == null) return

        val dialog = Dialog(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.parseColor("#E6000000")))

        val contenedor = FrameLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val matrix = Matrix()
        val savedMatrix = Matrix()
        var mode = 0 // 0 = NONE, 1 = DRAG, 2 = ZOOM
        val start = PointF()
        var currentScale = 1f

        val imageView = ImageView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = ImageView.ScaleType.FIT_CENTER
            setImageBitmap(bitmap)
        }

        val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val factor = detector.scaleFactor
                val nuevaEscala = (currentScale * factor).coerceIn(1f, 4.5f)
                val factorAplicado = nuevaEscala / currentScale
                currentScale = nuevaEscala

                matrix.postScale(factorAplicado, factorAplicado, detector.focusX, detector.focusY)
                imageView.imageMatrix = matrix
                return true
            }
        })

        imageView.setOnTouchListener { v, event ->
            if (imageView.scaleType != ImageView.ScaleType.MATRIX) {
                // Copiar matriz inicial centrada antes del primer toque
                matrix.set(imageView.imageMatrix)
                imageView.scaleType = ImageView.ScaleType.MATRIX
                imageView.imageMatrix = matrix
            }

            scaleDetector.onTouchEvent(event)

            when (event.action and MotionEvent.ACTION_MASK) {
                MotionEvent.ACTION_DOWN -> {
                    savedMatrix.set(matrix)
                    start.set(event.x, event.y)
                    mode = 1
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    mode = 2
                }
                MotionEvent.ACTION_MOVE -> {
                    if (mode == 1 && currentScale > 1f) {
                        matrix.set(savedMatrix)
                        matrix.postTranslate(event.x - start.x, event.y - start.y)
                        imageView.imageMatrix = matrix
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                    mode = 0
                }
            }
            v.performClick()
            true
        }

        val btnCerrar = MaterialButton(context).apply {
            text = "Cerrar ✕"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#66000000"))
            val params = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.TOP or Gravity.END
                setMargins(24, 48, 24, 24)
            }
            layoutParams = params
            setOnClickListener { dialog.dismiss() }
        }

        contenedor.addView(imageView)
        contenedor.addView(btnCerrar)
        dialog.setContentView(contenedor)
        dialog.show()
    }
}