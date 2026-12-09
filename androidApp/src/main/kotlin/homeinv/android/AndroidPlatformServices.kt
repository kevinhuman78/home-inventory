package homeinv.android

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import homeinv.app.PlatformServices
import homeinv.core.photos.FilePhotoStore
import homeinv.core.photos.PhotoQuality
import homeinv.core.recognize.ImageRef
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Executors

/**
 * Android side of [PlatformServices]: a CameraX viewfinder with a shutter, and
 * photos read back from the app's private [FilePhotoStore].
 *
 * Each shot is written to a temporary file by CameraX, stored under its hash,
 * given a small upright thumbnail, and only then reported to the shared UI —
 * so a photo is on disk before anything refers to it (Journey A: "photos are
 * saved the instant the shutter fires").
 */
class AndroidPlatformServices(
    private val activity: ComponentActivity,
    private val store: FilePhotoStore,
) : PlatformServices {

    private val worker = Executors.newSingleThreadExecutor()
    private val mainExecutor get() = ContextCompat.getMainExecutor(activity)

    @Composable
    override fun Camera(onPhoto: (ImageRef) -> Unit, onClose: () -> Unit, overlay: @Composable () -> Unit) {
        var granted by remember {
            mutableStateOf(ContextCompat.checkSelfPermission(activity, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
        }
        var asked by remember { mutableStateOf(false) }
        val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            granted = ok
            asked = true
        }
        LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }

        if (!granted) {
            Column(
                Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("BeforeTheLoss needs the camera to photograph your items.")
                if (asked) {
                    Text("Camera permission was not given. You can allow it in Settings → Apps → BeforeTheLoss → Permissions.")
                    Button(onClick = { ask.launch(Manifest.permission.CAMERA) }) { Text("Ask again") }
                }
                TextButton(onClick = onClose) { Text("Back") }
            }
            return
        }

        val imageCapture = remember {
            ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
        }
        val previewView = remember { PreviewView(activity) }
        var busy by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }

        DisposableEffect(Unit) {
            val future = ProcessCameraProvider.getInstance(activity)
            future.addListener({
                val provider = future.get()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                try {
                    provider.unbindAll()
                    provider.bindToLifecycle(activity, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
                } catch (e: Exception) {
                    error = "Could not open the camera: ${e.message}"
                }
            }, mainExecutor)
            onDispose {
                if (future.isDone) {
                    try { future.get().unbindAll() } catch (e: Exception) { /* camera already gone */ }
                }
            }
        }

        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
                // The shared UI: room, counter, retake prompt, "Review now".
                Box(Modifier.weight(1f)) { overlay() }
                error?.let { Text(it, color = Color.White) }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Button(
                        enabled = !busy,
                        onClick = {
                            busy = true
                            takePhoto(imageCapture, onDone = { ref ->
                                busy = false
                                if (ref != null) { error = null; onPhoto(ref) } else error = "That photo could not be saved. Try again."
                            })
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                        modifier = Modifier.size(76.dp),
                    ) {}
                }
            }
        }
    }

    private fun takePhoto(capture: ImageCapture, onDone: (ImageRef?) -> Unit) {
        val temp = File(activity.cacheDir, "shot-${System.nanoTime()}.jpg")
        val options = ImageCapture.OutputFileOptions.Builder(temp).build()
        capture.takePicture(options, worker, object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                val ref = runCatching { storeShot(temp) }.getOrNull()
                temp.delete()
                mainExecutor.execute { onDone(ref) }
            }

            override fun onError(exception: ImageCaptureException) {
                temp.delete()
                mainExecutor.execute { onDone(null) }
            }
        })
    }

    @Composable
    override fun rememberGalleryPicker(onPicked: (List<ImageRef>) -> Unit): () -> Unit {
        val callback = rememberUpdatedState(onPicked)
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICK)) { uris ->
            if (uris.isNotEmpty()) {
                worker.execute {
                    val refs = uris.mapNotNull { uri ->
                        try {
                            activity.contentResolver.openInputStream(uri)?.use { it.readBytes() }?.let { storeBytes(it) }
                        } catch (e: Exception) {
                            null
                        }
                    }
                    mainExecutor.execute { callback.value(refs) }
                }
            }
        }
        return remember(launcher) {
            {
                launcher.launch(
                    PickVisualMediaRequest.Builder().setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly).build(),
                )
            }
        }
    }

    private fun storeShot(temp: File): ImageRef = storeBytes(temp.readBytes())

    /**
     * Runs on the worker thread: hash-store the photo as it is (originals are
     * evidence, so they are never re-encoded), then write an upright thumbnail
     * and measure it.
     */
    private fun storeBytes(bytes: ByteArray): ImageRef {
        val path = store.save(bytes)
        val exif = ExifInterface(ByteArrayInputStream(bytes))
        val rotation = exif.rotationDegrees
        val takenAt = exif.dateTimeOriginal ?: exif.dateTime
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val (width, height) = if (rotation == 90 || rotation == 270) bounds.outHeight to bounds.outWidth else bounds.outWidth to bounds.outHeight

        val thumbFile = store.resolve(store.thumbnailPathFor(path))
        val thumb: Bitmap? = if (thumbFile.exists()) {
            BitmapFactory.decodeFile(thumbFile.absolutePath)
        } else {
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= THUMB_PX && bounds.outHeight / (sample * 2) >= THUMB_PX) sample *= 2
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            decoded?.let { upright(it, rotation) }?.also { upright ->
                val out = ByteArrayOutputStream()
                upright.compress(Bitmap.CompressFormat.JPEG, 80, out)
                thumbFile.parentFile?.mkdirs()
                thumbFile.writeBytes(out.toByteArray())
            }
        }
        val quality = thumb?.let { measure(it) }
        return ImageRef(localPath = path, widthPx = width, heightPx = height, quality = quality, takenAtEpochMillis = takenAt)
    }

    /** Brightness and sharpness of the small upright copy (a few milliseconds). */
    private fun measure(bitmap: Bitmap): PhotoQuality? = try {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        PhotoQuality.measure(PhotoQuality.lumaFromArgb(pixels), w, h)
    } catch (e: Exception) {
        null
    }

    private fun upright(bitmap: Bitmap, rotation: Int): Bitmap =
        if (rotation == 0) bitmap
        else Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)

    override fun displayImage(path: String, maxPx: Int): ImageBitmap? {
        return try {
            val file = store.resolve(path)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            if (longest <= 0) return null
            var sample = 1
            while (longest / (sample * 2) >= maxPx) sample *= 2
            val decoded = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
            upright(decoded, ExifInterface(file.absolutePath).rotationDegrees).asImageBitmap()
        } catch (e: Exception) {
            null
        }
    }

    override fun thumbnail(path: String): ImageBitmap? = runCatching {
        val thumb = store.resolve(store.thumbnailPathFor(path))
        BitmapFactory.decodeFile(thumb.absolutePath)?.asImageBitmap()
    }.getOrNull()

    private companion object {
        /** Thumbnails are decoded to at least this many pixels on the short side. */
        const val THUMB_PX = 320

        /** Most photos one gallery pick can bring in. */
        const val MAX_PICK = 30
    }
}
