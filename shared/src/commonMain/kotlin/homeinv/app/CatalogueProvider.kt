package homeinv.app

import homeinv.core.catalog.CategoryCatalog

/**
 * Holds the bundled catalogue text, installed once by the platform shell.
 *
 * Android installs it from `assets/`; the iOS host installs it from the app
 * bundle before composing. Parsing, validation and resolution then run in the
 * shared `core` module, so both platforms behave identically.
 *
 * Deliberately a plain holder rather than expect/actual: reading a bundled file
 * is three lines of platform code, and keeping the file I/O out of the shared
 * module avoids fragile interop for no benefit.
 */
object CatalogueProvider {

    private var json: String? = null

    fun install(text: String) {
        json = text
    }

    fun isInstalled(): Boolean = json != null

    fun readText(): String =
        json ?: error("CatalogueProvider.install() must be called by the platform shell before composing")

    fun load(): CategoryCatalog = CategoryCatalog.parse(readText())
}
