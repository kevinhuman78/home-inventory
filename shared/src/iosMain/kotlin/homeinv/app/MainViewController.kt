package homeinv.app

import androidx.compose.ui.window.ComposeUIViewController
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
    return ComposeUIViewController { App(state) }
}
