import Shared
import SwiftUI
import UIKit

@main
struct iOSApp: App {
    var body: some Scene {
        WindowGroup {
            // Compose handles the safe area and keyboard insets itself.
            ComposeView().ignoresSafeArea()
        }
    }
}

private struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController(apiBaseUrl: apiBaseUrl())
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

/// Set at build time (API_BASE_URL build setting -> Info.plist ApiBaseUrl).
private func apiBaseUrl() -> String {
    guard let url = Bundle.main.object(forInfoDictionaryKey: "ApiBaseUrl") as? String, !url.isEmpty else {
        fatalError("ApiBaseUrl missing from Info.plist: build with API_BASE_URL=https://...")
    }
    return url
}
