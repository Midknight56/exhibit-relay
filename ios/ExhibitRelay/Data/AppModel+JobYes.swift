import CryptoKit
import Foundation
import HybridKit

extension AppModel {
  func registerJob(kind: String, handler: @escaping CloudQueue.Handler) async {
    await queue.register(kind: kind) { [weak self, jobStore] job, model in
      guard let self else { throw HybridError(.cloudOff) }
      try await self.checkJobConsent(job)
      try await jobStore.persist()
      try await self.checkJobConsent(job)
      return try await handler(job, model)
    }
  }

  private func checkJobConsent(_ job: CloudJob) throws {
    guard flags.isCloudOn, registerSendBlock(job.feature, text: job.payload) == nil,
          consent.fileGrants.contains(where: { $0.workId == job.id && $0.payloadSha256 == Self.sha(job.payload) }) else {
      throw HybridError(.cloudOff)
    }
  }

  /// Call when the person approves the exact payload shown in the consent sheet.
  @discardableResult
  func enqueue(kind: String, feature: String, payload: String) async throws -> Bool {
    let previous = queueChain
    let saving = Task {
      await previous?.value
      return try await saveQueuedSend(kind: kind, feature: feature, payload: payload)
    }
    queueChain = Task { _ = try? await saving.value }
    return try await saving.value
  }

  private func saveQueuedSend(kind: String, feature: String, payload: String) async throws -> Bool {
    guard !deletingData, !accountSwitching, await jobStore.loadError == nil else { return false }
    let job = try await queue.enqueue(kind: kind, feature: feature, payload: payload, approved: true)
    var next = consent
    next.fileGrants.append(.init(workId: job.id, payloadSha256: Self.sha(payload), promptVersion: 1, grantedAt: Dates.stamp()))
    guard commitPrivate([("consent", "self", next)]) else {
      try await queue.remove(id: job.id)
      return false
    }
    do {
      try await jobStore.persist()
    } catch {
      try? await queue.remove(id: job.id)
      var withoutJob = consent
      withoutJob.fileGrants.removeAll { $0.workId == job.id }
      commitPrivate([("consent", "self", withoutJob)])
      throw error
    }
    await refreshJobs()
    return true
  }

  static func sha(_ text: String) -> String {
    SHA256.hash(data: Data(text.utf8)).map { String(format: "%02x", $0) }.joined()
  }
}
