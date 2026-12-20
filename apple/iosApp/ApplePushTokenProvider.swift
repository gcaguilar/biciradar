import Core
import KotlinRuntime
import MobileUi
import FirebaseCore
import FirebaseMessaging
import Foundation

/// APNs/FCM-backed `DeviceTokenProvider` for iOS. FCM is the single provider for
/// both platforms; it relays to APNs underneath. iOS identifies the device by its
/// Firebase Installation ID (`fid`), Android still sends an FCM token.
final class ApplePushTokenProvider: KotlinBase, push.DeviceTokenProvider {
    var appId: String? { Bundle.main.bundleIdentifier }
    var locale: String? { Bundle.main.preferredLocalizations.first }
    var platform: String { "ios" }

    var pushEnvironment: String {
        #if DEBUG
        return "sandbox"
        #else
        return "production"
        #endif
    }

    /// The identifier we send is the Firebase Installation ID (FID), not an FCM token.
    var identifierIsFid: Bool { true }

    func currentToken() async throws -> String? {
        guard FirebaseApp.app() != nil else { return nil }
        if let cached = FirebaseInstallationIdStore.shared.current { return cached }
        // `register` creates/refreshes the FCM registration for this installation; the FID
        // itself arrives in `messaging(_:didReceiveRegistration:)`, which feeds the store.
        let registered: Bool = await withCheckedContinuation { continuation in
            Messaging.messaging().register { error in
                continuation.resume(returning: error == nil)
            }
        }
        guard registered else { return nil }
        return await FirebaseInstallationIdStore.shared.next(timeoutSeconds: 10)
    }

    /// WidgetKit push token persisted in the App Group by the widget extension's
    /// `WidgetPushHandler` (iOS 26+). `nil` on older iOS or when no widget is configured.
    func widgetPushToken() async throws -> String? {
        BiziSharedStorage.widgetPushToken()
    }
}

/// Holds the latest Firebase Installation ID delivered by `MessagingDelegate`.
final class FirebaseInstallationIdStore: @unchecked Sendable {
    static let shared = FirebaseInstallationIdStore()

    private let lock = NSLock()
    private var fid: String?
    private var waiters: [UUID: CheckedContinuation<String?, Never>] = [:]

    var current: String? {
        lock.lock(); defer { lock.unlock() }
        return fid
    }

    func update(_ newValue: String?) {
        lock.lock()
        fid = newValue
        let pending = newValue == nil ? [] : Array(waiters.values)
        if newValue != nil { waiters.removeAll() }
        lock.unlock()
        pending.forEach { $0.resume(returning: newValue) }
    }

    func next(timeoutSeconds: Double) async -> String? {
        if let value = current { return value }
        let id = UUID()
        return await withCheckedContinuation { continuation in
            lock.lock()
            if let value = fid {
                lock.unlock()
                continuation.resume(returning: value)
                return
            }
            waiters[id] = continuation
            lock.unlock()
            DispatchQueue.global().asyncAfter(deadline: .now() + timeoutSeconds) { [weak self] in
                guard let self else { return }
                self.lock.lock()
                let waiter = self.waiters.removeValue(forKey: id)
                self.lock.unlock()
                waiter?.resume(returning: nil)
            }
        }
    }
}
