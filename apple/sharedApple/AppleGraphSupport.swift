import Foundation

/// The graph owns startup. Waiters may cancel independently; only a failed
/// startup releases the shared task for another attempt.
actor AppleGraphBootstrap {
    private var task: Task<Void, Error>?

    func ensure(_ start: @escaping @Sendable () async throws -> Void) async throws {
        try Task.checkCancellation()
        let current: Task<Void, Error>
        if let task {
            current = task
        } else {
            current = Task {
                do {
                    try await start()
                } catch {
                    self.task = nil
                    throw error
                }
            }
            task = current
        }
        let result = await current.result
        try Task.checkCancellation()
        try result.get()
    }
}

func isCancellationFailure(_ error: Error) -> Bool {
    var current: Error? = error
    var seen = Set<ObjectIdentifier>()
    while let failure = current {
        if failure is CancellationError { return true }
        let ns = failure as NSError
        guard seen.insert(ObjectIdentifier(ns)).inserted else { break }
        if ns.domain == NSURLErrorDomain && ns.code == NSURLErrorCancelled { return true }
        if let exception = ns.userInfo["KotlinException"],
           String(describing: type(of: exception)).hasSuffix("CancellationException") {
            return true
        }
        current = ns.userInfo[NSUnderlyingErrorKey] as? Error
    }
    return false
}
