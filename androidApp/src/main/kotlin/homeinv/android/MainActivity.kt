package homeinv.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import homeinv.app.App
import homeinv.app.CatalogueProvider

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Copied into assets from spec/category-templates.v1.json at build time.
        val catalogue = assets.open(CATALOGUE_ASSET).bufferedReader().use { it.readText() }
        CatalogueProvider.install(catalogue)

        setContent { App() }
    }

    private companion object {
        const val CATALOGUE_ASSET = "category-templates.v1.json"
    }
}
