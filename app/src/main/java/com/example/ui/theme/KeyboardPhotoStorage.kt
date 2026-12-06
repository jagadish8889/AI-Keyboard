package com.example.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private const val TAG = "KeyboardPhotoStorage"
private const val PHOTO_FILE_NAME = "custom_keyboard_bg.jpg"
private const val MAX_DIM_PX = 1080

data class ThemeColorSwatch(
    val id: String,
    val label: String,
    val argbHex: Long // 0L means Auto (use active theme preset)
)

object CustomThemeSwatches {
    val keyTextColors: List<ThemeColorSwatch> = listOf(
        ThemeColorSwatch("auto", "Auto", 0L),
        ThemeColorSwatch("white", "Snow", 0xFFFFFFFFL),
        ThemeColorSwatch("black", "Ink", 0xFF0F172AL),
        ThemeColorSwatch("cyan", "Cyan", 0xFF67E8F9L),
        ThemeColorSwatch("gold", "Gold", 0xFFFDE047L),
        ThemeColorSwatch("pink", "Rose", 0xFFF9A8D4L),
        ThemeColorSwatch("mint", "Mint", 0xFF6EE7B7L),
        ThemeColorSwatch("lavender", "Violet", 0xFFC4B5FDL)
    )

    val accentColors: List<ThemeColorSwatch> = listOf(
        ThemeColorSwatch("auto", "Auto", 0L),
        ThemeColorSwatch("cyan", "Electric", 0xFF00E5FFL),
        ThemeColorSwatch("indigo", "Indigo", 0xFF6366F1L),
        ThemeColorSwatch("rose", "Magenta", 0xFFF43F5EL),
        ThemeColorSwatch("emerald", "Emerald", 0xFF10B981L),
        ThemeColorSwatch("amber", "Amber", 0xFFF59E0BL),
        ThemeColorSwatch("violet", "Orchid", 0xFFA855F7L)
    )

    fun toComposeColorOrNull(argbHex: Long): Color? {
        if (argbHex == 0L) return null
        return Color(argbHex.toInt())
    }
}

object KeyboardPhotoStorage {

    fun photoFile(context: Context): File = File(context.filesDir, PHOTO_FILE_NAME)

    suspend fun savePickedPhoto(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return@withContext null

            var sampleSize = 1
            while ((boundsOpts.outWidth / sampleSize) > MAX_DIM_PX ||
                (boundsOpts.outHeight / sampleSize) > MAX_DIM_PX
            ) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext null

            val outFile = photoFile(context)
            FileOutputStream(outFile).use { fos ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            if (!decoded.isRecycled) {
                decoded.recycle()
            }
            outFile.absolutePath
        } catch (e: Exception) {
            Log.e(TAG, "Failed saving custom keyboard background photo", e)
            null
        }
    }

    fun loadBitmap(path: String): Bitmap? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return try {
            BitmapFactory.decodeFile(file.absolutePath)
        } catch (e: Exception) {
            Log.w(TAG, "Failed decoding custom keyboard photo", e)
            null
        }
    }

    fun deletePhoto(context: Context) {
        try {
            val file = photoFile(context)
            if (file.exists()) file.delete()
        } catch (e: Exception) {
            Log.w(TAG, "Failed deleting custom keyboard photo", e)
        }
    }
}
