package homeinv.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeUIViewController
import homeinv.core.recognize.ImageRef
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import homeinv.core.data.InventoryRepository
import homeinv.core.db.BeforeTheLossDatabase
import platform.UIKit.UIViewController

/**
 * Called from SwiftUI (`ComposeView` in iosApp/iOSApp.swift).
 *
 * The Swift host installs the bundled catalogue text first, so both platforms
 * feed the same parser the same bytes. The database is the same schema as on
 * Android, in the app's Library directory. NOT YET BUILT: needs a Mac.
 */
@Suppress("FunctionName", "unused")
fun MainViewController(): UIViewController {
    val repository = InventoryRepository(NativeSqliteDriver(BeforeTheLossDatabase.Schema, "beforetheloss.db"))
    val catalog = InventoryState.loadCatalogue(repository, CatalogueProvider.readText())
    val state = InventoryState(repository, catalog)
    return ComposeUIViewController { App(state, IosPlatformServices) }
}

/**
 * Placeholder until the AVFoundation camera and an NSFileManager photo store are
 * written and built on a Mac (Phase 1c, iOS half). Items can still be added by hand.
 */
private object IosPlatformServices : PlatformServices {
    @Composable
    override fun Camera(onPhoto: (ImageRef) -> Unit, onClose: () -> Unit, overlay: @Composable () -> Unit) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("The camera is not available on iPhone yet.")
            TextButton(onClick = onClose) { Text("Back") }
        }
    }

    @Composable
    override fun rememberGalleryPicker(onPicked: (List<ImageRef>) -> Unit): () -> Unit = {}

    override fun thumbnail(path: String): ImageBitmap? = null

    override fun displayImage(path: String, maxPx: Int): ImageBitmap? = null
}
