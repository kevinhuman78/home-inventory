package homeinv.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import homeinv.core.recognize.ImageRef

/**
 * The few things the shared UI cannot do in common code: the camera (CameraX on
 * Android, AVFoundation on iOS) and reading a stored photo for display. Each
 * platform shell passes its own implementation to [App].
 */
interface PlatformServices {

    /**
     * A full-screen viewfinder with a shutter. Each shot is saved (and its
     * quality measured, where the platform can) before [onPhoto] is called.
     * The camera stays open until the shared UI navigates away, so several
     * items can be photographed in a row.
     *
     * [overlay] is the shared UI drawn over the viewfinder, above the shutter:
     * the room, the counter, the retake prompt, "Review now". [onClose] is only
     * for platform screens such as a refused camera permission.
     */
    @Composable
    fun Camera(onPhoto: (ImageRef) -> Unit, onClose: () -> Unit, overlay: @Composable () -> Unit)

    /**
     * Returns a function that opens the system photo picker (several photos at
     * once, no storage permission needed). Each picked photo is copied into the
     * app's photo store, then [onPicked] is called once with all of them.
     */
    @Composable
    fun rememberGalleryPicker(onPicked: (List<ImageRef>) -> Unit): () -> Unit

    /** A small display copy of a stored photo, or null if it can't be read. Fast. */
    fun thumbnail(path: String): ImageBitmap?

    /**
     * A larger, upright copy (longest side about [maxPx]) for the review card.
     * Can take tens of milliseconds: call it off the main thread.
     */
    fun displayImage(path: String, maxPx: Int): ImageBitmap?
}
