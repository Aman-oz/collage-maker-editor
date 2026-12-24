import SwiftUI
import Shared

@main
struct iOSApp: App {
    // Push notifications (Firebase Messaging); see AppDelegate.
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate

    var body: some Scene {
        WindowGroup {
            ContentView()
                // In-App Event / marketing Universal Links (applinks:gamemaxstudio.com). Fires on
                // both cold launch and warm resume; DeepLinks holds the target until the app is
                // ready (see AppNavDisplay). Unknown paths are ignored and just open the app.
                .onContinueUserActivity(NSUserActivityTypeBrowsingWeb) { activity in
                    if let url = activity.webpageURL {
                        DeepLinks.shared.receive(path: url.path)
                    }
                }
        }
    }
}
