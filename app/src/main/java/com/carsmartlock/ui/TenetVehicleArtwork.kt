package com.carsmartlock.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

private object TenetPhotoCache {
    private val client = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    fun load(cacheRoot: File, url: String): Bitmap? {
        if (!url.startsWith("https://", ignoreCase = true)) return null
        return runCatching {
            val directory = File(cacheRoot, "tenet_vehicle_photos").apply { mkdirs() }
            val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
                .joinToString("") { "%02x".format(it) }
            val file = File(directory, "$digest.image")
            val cached = BitmapFactory.decodeFile(file.absolutePath)
            if (cached != null) return cached
            // Удаляем битый/частично записанный файл и загружаем его заново.
            file.delete()

            val referer = when {
                url.contains("maximum-tenet.ru", ignoreCase = true) -> "https://maximum-tenet.ru/"
                url.contains("avtogermes.ru", ignoreCase = true) -> "https://www.avtogermes.ru/"
                url.contains("autospot.ru", ignoreCase = true) -> "https://autospot.ru/"
                url.contains("perxis.ru", ignoreCase = true) -> "https://tenet.ru/"
                url.contains("adom.ru", ignoreCase = true) -> "https://adom.ru/"
                url.contains("saloncentr.ru", ignoreCase = true) -> "https://saloncentr.ru/"
                else -> "https://tenet.ru/"
            }
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "CarSmartLock/1.1 Android")
                .header("Referer", referer)
                .header("Accept", "image/avif,image/webp,image/png,image/*,*/*;q=0.8")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val bytes = response.body?.bytes() ?: return null
                if (bytes.isEmpty() || bytes.size > 8 * 1024 * 1024) return null
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
                val temp = File(directory, "$digest.tmp")
                temp.writeBytes(bytes)
                if (!temp.renameTo(file)) {
                    temp.copyTo(file, overwrite = true)
                    temp.delete()
                }
                bitmap
            }
        }.getOrNull()
    }
}

/** Фото конкретного TENET/цвета; после первой загрузки остаётся в локальном кеше. */
@Composable
fun TenetVehicleArtwork(
    modelCode: String?,
    paintId: String?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    fallbackBodyType: VehicleBodyType = TenetCatalog.bodyTypeFor(modelCode),
    onPhotoAvailabilityChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val model = modelCode?.trim()?.uppercase().orEmpty()
    val photoUrl = TenetCatalog.photoUrl(model, paintId)
    val localPhoto = TenetCatalog.photoResId(context, model, paintId)
    // T9/A8 image feeds currently deliver the opposite facing direction from other TENET views.
    // Mirror only the car artwork; overlay geometry is mirrored independently in photoAnchorsFor.
    val artworkModifier = modifier.graphicsLayer {
        if (TenetCatalog.shouldMirrorPhoto(model)) scaleX = -1f
    }
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = photoUrl) {
        value = if (photoUrl.isNullOrBlank()) null else withContext(Dispatchers.IO) {
            TenetPhotoCache.load(context.cacheDir, photoUrl)
        }
    }
    val hasUsablePhoto = bitmap != null || localPhoto != null
    val reportPhotoAvailability by rememberUpdatedState(onPhotoAvailabilityChanged)
    LaunchedEffect(photoUrl, bitmap, localPhoto) {
        reportPhotoAvailability(hasUsablePhoto)
    }

    when {
        bitmap != null -> Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = contentDescription ?: "TENET $model",
            modifier = artworkModifier,
            contentScale = ContentScale.Fit
        )
        localPhoto != null -> Image(
            painter = painterResource(localPhoto),
            contentDescription = contentDescription ?: "TENET $model",
            modifier = artworkModifier,
            contentScale = ContentScale.Fit
        )
        else -> GenericVehicleSilhouette(bodyType = fallbackBodyType, modifier = modifier)
    }
}
