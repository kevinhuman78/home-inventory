package homeinv.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import homeinv.app.App
import homeinv.app.InventoryState
import homeinv.core.data.InventoryRepository
import homeinv.core.db.BeforeTheLossDatabase
import homeinv.core.photos.FilePhotoStore

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // The database file lives in the app's private storage and survives
        // force-stops and restarts; it is removed only by uninstalling.
        val driver = AndroidSqliteDriver(BeforeTheLossDatabase.Schema, applicationContext, DATABASE_FILE)
        val repository = InventoryRepository(driver)

        // Copied into assets from spec/category-templates.v1.json at build time.
        val bundled = assets.open(CATALOGUE_ASSET).bufferedReader().use { it.readText() }
        val catalog = InventoryState.loadCatalogue(repository, bundled)

        // Photos live next to the database in private storage, named by their hash.
        val photos = FilePhotoStore(filesDir)
        val state = InventoryState(repository, catalog, onPhotosReleased = { paths -> paths.forEach(photos::delete) })
        state.purgeOldDeletions()
        val platform = AndroidPlatformServices(this, photos)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!state.back()) {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        })

        setContent { App(state, platform) }
    }

    private companion object {
        const val CATALOGUE_ASSET = "category-templates.v1.json"
        const val DATABASE_FILE = "beforetheloss.db"
    }
}
