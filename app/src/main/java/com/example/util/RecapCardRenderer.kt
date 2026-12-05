package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.RecapTemplateId
import com.example.data.WindowSnapshot
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object RecapCardRenderer {

    suspend fun shareTemplateCard(
        context: Context,
        templateId: RecapTemplateId,
        snapshot: WindowSnapshot,
        isDarkTheme: Boolean,
    ): Result<Intent> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = renderCardBitmap(context, templateId, snapshot, isDarkTheme)
            val cacheFolder = File(context.cacheDir, "recap_cards").apply { mkdirs() }
            val outFile = File(cacheFolder, "phases_${templateId.name.lowercase()}.png")
            FileOutputStream(outFile).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
            bitmap.recycle()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile,
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Phases 2026 Wrapped")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            Intent.createChooser(shareIntent, context.getString(R.string.share_chooser_title))
        }
    }

    private fun renderCardBitmap(
        context: Context,
        templateId: RecapTemplateId,
        snapshot: WindowSnapshot,
        isDarkTheme: Boolean,
    ): Bitmap {
        val width = 1080
        val height = if (templateId == RecapTemplateId.TOP_ARTISTS_ORBIT) 1350 else 1920
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val playfair = ResourcesCompat.getFont(context, R.font.playfair_display) ?: Typeface.SERIF
        val raleway = ResourcesCompat.getFont(context, R.font.raleway) ?: Typeface.SANS_SERIF
        val mono = ResourcesCompat.getFont(context, R.font.source_code_pro) ?: Typeface.MONOSPACE

        val bgColor = if (isDarkTheme) 0xFF1D1011.toInt() else 0xFFFFF8F7.toInt()
        val cardSurface = if (isDarkTheme) 0xFF2A1C1D.toInt() else 0xFFFFFFFF.toInt()
        val borderColor = if (isDarkTheme) 0x73594143 else 0x99E0BEC1.toInt()
        val primaryColor = if (isDarkTheme) 0xFFFFB2BA.toInt() else 0xFF780026.toInt()
        val secondaryColor = if (isDarkTheme) 0xFF80D5CB.toInt() else 0xFF006A63.toInt()
        val onSurface = if (isDarkTheme) 0xFFF6DDDE.toInt() else 0xFF251819.toInt()
        val onSurfaceVariant = if (isDarkTheme) 0xFFE0BEC1.toInt() else 0xFF594143.toInt()

        canvas.drawColor(bgColor)

        val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        orbPaint.color = if (isDarkTheme) 0x559F1239 else 0x2B9F1239
        canvas.drawCircle(width * 0.85f, height * 0.14f, 340f, orbPaint)
        orbPaint.color = if (isDarkTheme) 0x44007068 else 0x5599EFE5
        canvas.drawCircle(width * 0.16f, height * 0.62f, 310f, orbPaint)

        val cardRect = RectF(84f, 160f, width - 84f, height - 160f)
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardSurface }
        canvas.drawRoundRect(cardRect, 64f, 64f, cardPaint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = borderColor
        }
        canvas.drawRoundRect(cardRect, 64f, 64f, strokePaint)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = playfair
            textSize = 54f
            color = onSurface
        }
        canvas.drawText("Phases", 148f, 260f, brandPaint)

        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = mono
            textSize = 32f
            color = onSurfaceVariant
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("2026 • ON-DEVICE", width - 148f, 255f, tagPaint)

        when (templateId) {
            RecapTemplateId.MOON_PHASE_AURA -> {
                val auraRect = RectF(140f, 340f, width - 140f, height - 340f)
                val innerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (isDarkTheme) 0xFF170B0C.toInt() else 0xFF8C0D33.toInt()
                }
                canvas.drawRoundRect(auraRect, 48f, 48f, innerBg)

                val moonCenterX = width / 2f
                val moonCenterY = height * 0.45f
                val artBitmap = loadLocalBitmap(snapshot.rotation.firstOrNull()?.imageUrl)
                if (artBitmap != null) {
                    drawCircularBitmap(canvas, artBitmap, moonCenterX, moonCenterY, 195f)
                    artBitmap.recycle()
                } else {
                    val moonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(
                            moonCenterX - 180f,
                            moonCenterY - 180f,
                            moonCenterX + 180f,
                            moonCenterY + 180f,
                            intArrayOf(0xFFFFB2BA.toInt(), 0xFF9F1239.toInt(), 0xFF450A1B.toInt()),
                            null,
                            Shader.TileMode.CLAMP,
                        )
                    }
                    canvas.drawCircle(moonCenterX, moonCenterY, 190f, moonPaint)
                }

                val eyebrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = raleway
                    textSize = 34f
                    color = if (isDarkTheme) primaryColor else 0xFFFFC5CC.toInt()
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText("Lunar Listener Aura", moonCenterX, moonCenterY + 280f, eyebrowPaint)

                val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = playfair
                    textSize = 68f
                    color = if (isDarkTheme) onSurface else 0xFFFFFFFF.toInt()
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText(snapshot.listenerArchetype, moonCenterX, moonCenterY + 370f, titlePaint)

                val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = mono
                    textSize = 34f
                    color = if (isDarkTheme) onSurfaceVariant else 0xFFFFE5E8.toInt()
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText(
                    "${snapshot.totalHoursLabel} • ${snapshot.topGenreSummary}",
                    moonCenterX,
                    moonCenterY + 440f,
                    metaPaint,
                )
            }

            RecapTemplateId.TOP_ARTISTS_ORBIT -> {
                val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = playfair
                    textSize = 68f
                    color = onSurface
                }
                canvas.drawText("2026 Orbit", 148f, 400f, titlePaint)

                val rowLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = raleway
                    textSize = 40f
                    color = onSurface
                }
                val rowRankPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = mono
                    textSize = 34f
                    color = primaryColor
                }
                val rowMinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = mono
                    textSize = 34f
                    color = onSurfaceVariant
                    textAlign = Paint.Align.RIGHT
                }

                snapshot.rotation.take(5).forEachIndexed { idx, item ->
                    val y = 520f + idx * 128f
                    canvas.drawText(item.rank, 148f, y, rowRankPaint)
                    val art = loadLocalBitmap(item.imageUrl)
                    if (art != null) {
                        drawCircularBitmap(canvas, art, 250f, y - 14f, 36f)
                        art.recycle()
                        canvas.drawText(item.name.take(19), 308f, y, rowLabelPaint)
                    } else {
                        canvas.drawText(item.name.take(22), 230f, y, rowLabelPaint)
                    }
                    canvas.drawText(item.minutesLabel, width - 148f, y, rowMinPaint)
                }
            }

            RecapTemplateId.MIDNIGHT_TELEMETRY -> {
                val panelRect = RectF(140f, 380f, width - 140f, height - 380f)
                val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (isDarkTheme) 0x5C007068 else 0xB899EFE5.toInt()
                }
                canvas.drawRoundRect(panelRect, 48f, 48f, panelPaint)

                val eyebrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = raleway
                    textSize = 38f
                    color = secondaryColor
                }
                canvas.drawText("Peak Listening Hour", 200f, 520f, eyebrowPaint)

                val bigMono = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = mono
                    textSize = 112f
                    color = onSurface
                }
                canvas.drawText(snapshot.nocturnalPeak, 200f, 700f, bigMono)

                val subLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = raleway
                    textSize = 34f
                    color = onSurfaceVariant
                }
                val subValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = mono
                    textSize = 38f
                    color = onSurface
                }
                canvas.drawText("After Moonrise", 200f, 900f, subLabelPaint)
                canvas.drawText("${snapshot.moonrisePercent}% of plays", 200f, 960f, subValPaint)
                canvas.drawText("Top App", 580f, 900f, subLabelPaint)
                canvas.drawText(snapshot.topSourceApp.take(14), 580f, 960f, subValPaint)
            }

            RecapTemplateId.WRAPPED_RECEIPT -> {
                val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = mono
                    textSize = 44f
                    color = primaryColor
                }
                canvas.drawText("PHASES VAULT RECEIPT", 148f, 400f, titlePaint)

                val itemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = mono
                    textSize = 34f
                    color = onSurface
                }
                val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = mono
                    textSize = 34f
                    color = onSurfaceVariant
                    textAlign = Paint.Align.RIGHT
                }
                snapshot.topTracks.take(5).forEachIndexed { idx, track ->
                    val y = 540f + idx * 140f
                    canvas.drawText("${track.rank} ${track.title.take(22)}", 148f, y, itemPaint)
                    canvas.drawText(track.minutesLabel, width - 148f, y, rightPaint)
                }
                val totalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = mono
                    textSize = 40f
                    color = secondaryColor
                }
                canvas.drawText("TOTAL LOGGED: ${snapshot.totalHoursLabel.uppercase()}", 148f, 1340f, totalPaint)
            }

            RecapTemplateId.SOUND_CONSTELLATION -> {
                val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = playfair
                    textSize = 68f
                    color = onSurface
                }
                canvas.drawText("Sound Constellation", 148f, 400f, titlePaint)

                val gPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = raleway
                    textSize = 42f
                    color = onSurface
                }
                val pctPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = mono
                    textSize = 40f
                    color = secondaryColor
                    textAlign = Paint.Align.RIGHT
                }
                snapshot.genreBreakdown.take(5).forEachIndexed { idx, genre ->
                    val y = 560f + idx * 145f
                    canvas.drawText(genre.name, 148f, y, gPaint)
                    canvas.drawText("${genre.percent}%", width - 148f, y, pctPaint)
                }
            }
        }

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = raleway
            textSize = 34f
            color = onSurfaceVariant
        }
        canvas.drawText(context.getString(templateId.footerTitleRes), 148f, height - 220f, footerPaint)

        return bitmap
    }

    private fun loadLocalBitmap(path: String?): Bitmap? {
        if (path.isNullOrBlank() || !path.startsWith("/")) return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    private fun drawCircularBitmap(
        canvas: Canvas,
        source: Bitmap,
        cx: Float,
        cy: Float,
        radius: Float,
    ) {
        if (source.isRecycled || source.width <= 0 || source.height <= 0) return
        val diameter = radius * 2f
        val scale = maxOf(diameter / source.width, diameter / source.height)
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(
                cx - (source.width * scale) / 2f,
                cy - (source.height * scale) / 2f,
            )
        }
        val shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(matrix)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.shader = shader
        }
        canvas.drawCircle(cx, cy, radius, paint)
    }
}
