import PursuitOfWindKit
import SwiftUI
import UIKit

// Starts the shared code before the app finishes launching, also when the system starts it in the background for a
// refresh with no screen: the graph, the notification delegate and the background task's handler are all Kotlin.
final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        IosStartKt.startPursuitOfWindIos()
        return true
    }
}

@main
struct iOSApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate

    var body: some Scene {
        WindowGroup {
            ContentView()
                // The shared code reads the link, keeps it until the app can open it, and ignores one it does not know.
                .onOpenURL { url in
                    _ = LinksKt.openLink(uri: url.absoluteString)
                }
        }
    }
}
