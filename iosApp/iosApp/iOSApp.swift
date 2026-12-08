import SwiftUI
import Shared

@main
struct iOSApp: App {

    init() {
        installCatalogue()
    }

    var body: some Scene {
        WindowGroup {
            ComposeView()
                .ignoresSafeArea(.keyboard)
        }
    }
}

/// Hands the bundled catalogue to the shared Kotlin code.
/// The file is the same `spec/category-templates.v1.json` Android ships.
private func installCatalogue() {
    guard
        let url = Bundle.main.url(forResource: "category-templates.v1", withExtension: "json"),
        let text = try? String(contentsOf: url, encoding: .utf8)
    else {
        assertionFailure("category-templates.v1.json is missing from the iOS app bundle")
        return
    }
    CatalogueProvider.shared.install(text: text)
}

struct ComposeView: UIViewControllerRepresentable {

    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
