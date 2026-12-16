import SwiftUI
import UIKit
import CameraApp

@main
struct NfcTesterCameraApp: App {
    var body: some Scene {
        WindowGroup {
            CameraView().ignoresSafeArea()
        }
    }
}

struct CameraView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
