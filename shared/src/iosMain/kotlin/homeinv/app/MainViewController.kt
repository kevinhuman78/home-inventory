package homeinv.app

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

/**
 * Called from SwiftUI (`ComposeView` in iosApp/iOSApp.swift).
 *
 * The Swift host installs the catalogue from the app bundle before this runs, so
 * both platforms feed the same parser the same bytes.
 */
@Suppress("FunctionName", "unused")
fun MainViewController(): UIViewController = ComposeUIViewController { App() }
