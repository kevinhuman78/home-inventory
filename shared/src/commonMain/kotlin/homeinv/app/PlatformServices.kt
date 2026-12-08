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
     * A full-screen camera. Each shot is saved before [onPhoto] is called with
     * its stored, relative path. The camera stays open until [onClose], so
     * several items can be photographed in a row.
     */
    @Composable
    fun Camera(title: String, shotsSoFar: Int, onPhoto: (ImageRef) -> Unit, onClose: () -> Unit)

    /** A small display copy of a stored photo, or null if it can't be read. */
    fun thumbnail(path: String): ImageBitmap?
}
