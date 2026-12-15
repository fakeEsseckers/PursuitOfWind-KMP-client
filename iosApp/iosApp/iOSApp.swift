import PursuitOfWindKit
import SwiftUI

@main
struct iOSApp: App {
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
