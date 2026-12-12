package org.TheIza.fortrush.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import android.util.TypedValue
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Shared original-resolution bitmaps: changing tabs must not decode them on the UI thread. */
internal object GameImages {
    private val cache = object : LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 6).coerceAtMost(96L * 1024 * 1024).toInt()
    ) { override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount }
    private val decoding = Any()
    private fun key(context: Context, id: Int) = "$id/${context.resources.displayMetrics.densityDpi}"
    fun peek(context: Context, id: Int): Bitmap? = cache.get(key(context, id))
    suspend fun load(context: Context, id: Int): Bitmap = withContext(Dispatchers.IO) {
        synchronized(decoding) {
            peek(context, id) ?: requireNotNull(BitmapFactory.decodeResource(context.resources, id)).also {
                cache.put(key(context, id), it)
            }
        }
    }
}

@Composable
internal fun gamePainterResource(id: Int): Painter {
    if (androidx.compose.ui.platform.LocalInspectionMode.current) return androidx.compose.ui.res.painterResource(id)
    val context = LocalContext.current
    val raster = remember(id, context) {
        val value = TypedValue()
        context.resources.getValue(id, value, true)
        !value.string.toString().endsWith(".xml")
    }
    if (!raster) return androidx.compose.ui.res.painterResource(id)
    var bitmap by remember(id, context) { mutableStateOf(GameImages.peek(context, id)) }
    LaunchedEffect(id, context) { if (bitmap == null) bitmap = GameImages.load(context.applicationContext, id) }
    return remember(bitmap) { bitmap?.let { BitmapPainter(it.asImageBitmap()) } ?: ColorPainter(Color.Transparent) }
}
