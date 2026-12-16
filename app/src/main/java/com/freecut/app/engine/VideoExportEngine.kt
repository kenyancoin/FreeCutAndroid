package com.freecut.app.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.freecut.app.data.AspectRatio
import com.freecut.app.data.AudioTrackItem
import com.freecut.app.data.FilterType
import com.freecut.app.data.FitMode
import com.freecut.app.data.StickerItem
import com.freecut.app.data.TextOverlayItem
import com.freecut.app.data.TextStylePreset
import com.freecut.app.data.TransitionType
import com.freecut.app.data.VideoClip
import java.io.File
import java.io.FileInputStream

@OptIn(UnstableApi::class)
object VideoExportEngine {

    private class ConstantSpeedProvider(speed: Float) : SpeedProvider {
        private val safeSpeed = speed.coerceIn(0.25f, 4.0f)
        override fun getSpeed(timeUs: Long): Float = safeSpeed
        override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
    }

    private class FadeBlackRgbMatrix(private val clipDurationUs: Long) : RgbMatrix {
        private val fadeUs = minOf(600_000L, clipDurationUs / 3L).coerceAtLeast(1L)
        override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray {
            val fadeIn = (presentationTimeUs.toFloat() / fadeUs).coerceIn(0f, 1f)
            val fadeOut = ((clipDurationUs - presentationTimeUs).toFloat() / fadeUs).coerceIn(0f, 1f)
            val s = minOf(fadeIn, fadeOut)
            return floatArrayOf(
                s, 0f, 0f, 0f,
                0f, s, 0f, 0f,
                0f, 0f, s, 0f,
                0f, 0f, 0f, 1f
            )
        }
    }

    fun buildColorAndFilterEffects(clip: VideoClip): List<Effect> {
        val list = mutableListOf<Effect>()

        when (clip.filter) {
            FilterType.NONE -> Unit
            FilterType.GRAYSCALE -> list.add(RgbFilter.createGrayscaleFilter())
            FilterType.WARM_SUNSET -> list.add(
                RgbAdjustment.Builder().setRedScale(1.24f).setGreenScale(1.04f).setBlueScale(0.76f).build()
            )
            FilterType.VIVID_NATURE -> list.add(
                RgbAdjustment.Builder().setRedScale(0.95f).setGreenScale(1.20f).setBlueScale(1.02f).build()
            )
            FilterType.COOL_SNOW -> list.add(
                RgbAdjustment.Builder().setRedScale(0.86f).setGreenScale(1.02f).setBlueScale(1.24f).build()
            )
            FilterType.TEAL_ORANGE -> {
                list.add(RgbAdjustment.Builder().setRedScale(1.16f).setGreenScale(0.98f).setBlueScale(1.14f).build())
                list.add(Contrast(0.18f))
            }
            FilterType.RETRO_FILM -> {
                list.add(RgbAdjustment.Builder().setRedScale(1.18f).setGreenScale(1.06f).setBlueScale(0.82f).build())
                list.add(Contrast(-0.12f))
            }
            FilterType.CYBERPUNK -> {
                list.add(HslAdjustment.Builder().adjustHue(45f).adjustSaturation(45f).build())
                list.add(Contrast(0.22f))
            }
            FilterType.MOODY_DARK -> {
                list.add(HslAdjustment.Builder().adjustSaturation(-25f).adjustLightness(-12f).build())
                list.add(Contrast(0.25f))
            }
            FilterType.WARM_PEACH -> list.add(
                RgbAdjustment.Builder().setRedScale(1.18f).setGreenScale(1.05f).setBlueScale(0.92f).build()
            )
            FilterType.DREAMY_FADE -> {
                list.add(HslAdjustment.Builder().adjustLightness(10f).adjustSaturation(12f).build())
                list.add(Contrast(-0.18f))
            }
            FilterType.HIGH_DRAMA -> {
                list.add(HslAdjustment.Builder().adjustSaturation(22f).build())
                list.add(Contrast(0.38f))
            }
        }

        val adj = clip.adjustments
        if (adj.hue != 0f || adj.saturation != 0f || adj.brightness != 0f) {
            list.add(
                HslAdjustment.Builder()
                    .adjustHue(adj.hue.coerceIn(-180f, 180f))
                    .adjustSaturation(adj.saturation.coerceIn(-100f, 100f))
                    .adjustLightness(adj.brightness.coerceIn(-100f, 100f))
                    .build()
            )
        }
        if (adj.contrast != 0f) {
            list.add(Contrast(adj.contrast.coerceIn(-0.9f, 0.9f)))
        }
        if (adj.warmth > 0.01f) {
            list.add(
                RgbAdjustment.Builder()
                    .setRedScale(1f + adj.warmth * 0.25f)
                    .setBlueScale(1f - adj.warmth * 0.22f)
                    .build()
            )
        }
        return list
    }

    fun export(
        context: Context,
        clips: List<VideoClip>,
        textOverlays: List<TextOverlayItem>,
        stickers: List<StickerItem>,
        music: AudioTrackItem?,
        aspectRatio: AspectRatio,
        fitMode: FitMode,
        onProgress: (Float) -> Unit,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (clips.isEmpty()) {
            onError("Add at least one video clip before exporting.")
            return
        }

        val mainHandler = Handler(Looper.getMainLooper())
        val tempFile = File(context.cacheDir, "freecut_export_${System.currentTimeMillis()}.mp4")
        if (tempFile.exists()) tempFile.delete()

        val presentationLayout = if (fitMode == FitMode.FILL) {
            Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
        } else {
            Presentation.LAYOUT_SCALE_TO_FIT
        }

        val editedItems = clips.map { clip ->
            val mediaItem = MediaItem.Builder()
                .setUri(clip.uri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(clip.trimStartMs)
                        .setEndPositionMs(clip.trimEndMs)
                        .build()
                )
                .build()

            val videoEffects = mutableListOf<Effect>()
            videoEffects.add(Presentation.createForAspectRatio(aspectRatio.ratio, presentationLayout))
            videoEffects.addAll(buildColorAndFilterEffects(clip))
            transitionToEffect(clip.transition, (clip.trimEndMs - clip.trimStartMs) * 1000L)?.let {
                videoEffects.add(it)
            }

            val itemBuilder = EditedMediaItem.Builder(mediaItem)
                .setEffects(Effects(emptyList(), videoEffects))

            if (clip.speed != 1f) {
                itemBuilder.setSpeed(ConstantSpeedProvider(clip.speed))
            } else if (clip.volume <= 0.01f) {
                itemBuilder.setRemoveAudio(true)
            }

            itemBuilder.build()
        }

        val sequences = mutableListOf<EditedMediaItemSequence>()
        sequences.add(EditedMediaItemSequence.withAudioAndVideoFrom(editedItems))

        if (music != null) {
            val musicItem = EditedMediaItem.Builder(MediaItem.fromUri(music.uri)).build()
            val musicSequence = EditedMediaItemSequence.withAudioFrom(listOf(musicItem))
                .buildUpon()
                .setIsLooping(true)
                .build()
            sequences.add(musicSequence)
        }

        val overlays = mutableListOf<TextureOverlay>()
        textOverlays.forEach { item ->
            val bmp = renderStyledTextBitmap(item)
            val ndcY = (1f - (item.verticalFraction * 2f)).coerceIn(-0.88f, 0.88f)
            val settings = StaticOverlaySettings.Builder()
                .setBackgroundFrameAnchor(0f, ndcY)
                .setOverlayFrameAnchor(0f, 0f)
                .setScale(0.78f, 0.16f)
                .build()
            overlays.add(BitmapOverlay.createStaticBitmapOverlay(bmp, settings))
        }

        stickers.forEach { sticker ->
            val bmp = renderStickerBitmap(sticker.emoji)
            val ndcX = (sticker.xFraction * 2f - 1f).coerceIn(-0.85f, 0.85f)
            val ndcY = (1f - sticker.yFraction * 2f).coerceIn(-0.85f, 0.85f)
            val settings = StaticOverlaySettings.Builder()
                .setBackgroundFrameAnchor(ndcX, ndcY)
                .setOverlayFrameAnchor(0f, 0f)
                .setScale(0.22f, 0.22f)
                .build()
            overlays.add(BitmapOverlay.createStaticBitmapOverlay(bmp, settings))
        }

        val compEffects = if (overlays.isNotEmpty()) {
            Effects(emptyList(), listOf(OverlayEffect(overlays)))
        } else {
            Effects.EMPTY
        }

        val composition = Composition.Builder(sequences)
            .setEffects(compEffects)
            .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
            .build()

        var isRunning = true
        val progressHolder = ProgressHolder()
        var transformer: Transformer? = null

        val progressRunnable = object : Runnable {
            override fun run() {
                if (!isRunning) return
                val t = transformer ?: return
                val state = t.getProgress(progressHolder)
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    onProgress((progressHolder.progress / 100f).coerceIn(0f, 0.99f))
                }
                mainHandler.postDelayed(this, 150)
            }
        }

        transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setEncoderFactory(
                DefaultEncoderFactory.Builder(context)
                    .setEnableFallback(true)
                    .build()
            )
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    isRunning = false
                    mainHandler.removeCallbacks(progressRunnable)
                    onProgress(1f)
                    try {
                        val savedLocation = saveToGallery(context, tempFile)
                        tempFile.delete()
                        onSuccess(savedLocation)
                    } catch (e: Exception) {
                        onError("Export rendered, but failed saving to Gallery: ${e.message}")
                    }
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    isRunning = false
                    mainHandler.removeCallbacks(progressRunnable)
                    tempFile.delete()
                    onError(exportException.localizedMessage ?: "Video export failed.")
                }
            })
            .build()

        transformer.start(composition, tempFile.absolutePath)
        mainHandler.post(progressRunnable)
    }

    private fun transitionToEffect(transition: TransitionType, clipDurationUs: Long): Effect? = when (transition) {
        TransitionType.NONE -> null
        TransitionType.FADE_BLACK -> FadeBlackRgbMatrix(clipDurationUs)
        TransitionType.ZOOM_IN -> MatrixTransformation { presentationTimeUs ->
            val progress = (presentationTimeUs.toFloat() / 650_000f).coerceIn(0f, 1f)
            val scale = 1.28f - 0.28f * progress
            Matrix().apply { setScale(scale, scale) }
        }
    }

    private fun renderStyledTextBitmap(item: TextOverlayItem): Bitmap {
        val width = 960
        val height = 200
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val typefaceStyle = if (item.style == TextStylePreset.CINEMA_SERIF) {
            Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        } else {
            Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = item.style.textColorHex
            textSize = 70f
            textAlign = Paint.Align.CENTER
            typeface = typefaceStyle
            style = Paint.Style.FILL
        }

        item.style.bgColorHex?.let { bgColor ->
            val textW = fillPaint.measureText(item.text)
            val padX = 44f
            val left = (width / 2f - textW / 2f - padX).coerceAtLeast(16f)
            val right = (width / 2f + textW / 2f + padX).coerceAtMost(width - 16f)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
            canvas.drawRoundRect(RectF(left, 34f, right, height - 34f), 26f, 26f, bgPaint)
        }

        val y = height / 2f - (fillPaint.descent() + fillPaint.ascent()) / 2f
        if (item.style.bgColorHex == null) {
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (item.style == TextStylePreset.FIRE_RED) Color.WHITE else Color.argb(230, 0, 0, 0)
                textSize = 70f
                textAlign = Paint.Align.CENTER
                typeface = typefaceStyle
                style = Paint.Style.STROKE
                strokeWidth = 10f
            }
            canvas.drawText(item.text, width / 2f, y, strokePaint)
        }
        canvas.drawText(item.text, width / 2f, y, fillPaint)
        return bitmap
    }

    private fun renderStickerBitmap(emoji: String): Bitmap {
        val size = 256
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 156f
            textAlign = Paint.Align.CENTER
        }
        val y = size / 2f - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText(emoji, size / 2f, y, paint)
        return bitmap
    }

    private fun saveToGallery(context: Context, sourceFile: File): String {
        val fileName = "FreeCut_${System.currentTimeMillis()}.mp4"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/FreeCut")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create MediaStore entry.")

            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return "Movies/FreeCut/$fileName"
        } else {
            @Suppress("DEPRECATION")
            val moviesDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                "FreeCut"
            )
            if (!moviesDir.exists()) moviesDir.mkdirs()
            val destFile = File(moviesDir, fileName)
            sourceFile.copyTo(destFile, overwrite = true)
            MediaScannerConnection.scanFile(context, arrayOf(destFile.absolutePath), arrayOf("video/mp4"), null)
            return destFile.absolutePath
        }
    }
}