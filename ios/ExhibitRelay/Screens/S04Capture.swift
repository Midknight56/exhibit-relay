import PhotosUI
import SwiftUI
import UIKit
import Vision

struct CaptureScreen: View {
  @Environment(AppModel.self) private var app
  @Environment(Nav.self) private var nav
  @State private var picturePicker: PhotosPickerItem?
  @State private var camera = false
  @State private var photo: Data?
  @State private var text = ""
  @State private var typing = false
  @State private var reading = false
  @State private var read = false
  @State private var issue: String?

  var body: some View {
    RegisterFrame(title: "capture.title") {
      if !typing { Text(S.t("capture.empty")).font(T.body).foregroundStyle(T.p.secondText) }
      ViewThatFits(in: .horizontal) {
        HStack(spacing: T.gap) { controls }
        VStack(alignment: .leading, spacing: T.gap) { controls }
      }
      if let photo, let image = UIImage(data: photo) {
        Image(uiImage: image).resizable().scaledToFit()
          .frame(maxHeight: T.size.photoPreview)
          .accessibilityLabel(S.t("card_review.picture"))
      }
      if reading { ProgressView(S.t("capture.reading")) }
      if read { SectionTitle(S.t("capture.read")) }
      if let issue {
        ErrorLine(text: S.t(issue))
      } else if !typing, app.gateState != .ready {
        Text(S.t("capture.model_missing")).font(T.small).foregroundStyle(T.p.secondText)
      }
      if typing {
        FieldBox(label: S.t("capture.card_text")) {
          TextEditor(text: $text)
            .frame(minHeight: T.size.emptyPicture)
            .scrollContentBackground(.hidden)
            .autocorrectionDisabled()
            .accessibilityLabel(S.t("capture.card_text"))
            .accessibilityIdentifier("capture.card_text")
        }
        MainButton(title: S.t(read ? "capture.confirm_text" : "capture.save"), id: "capture.save", held: text.isEmpty || reading) {
          if let id = app.captureCard(text, photo: photo, side: read ? .device : .typed) {
            nav.show(.review(id))
          } else {
            issue = "err.save"
          }
        }
      }
    }
    .onChange(of: picturePicker) { _, item in
      guard let item else { return }
      Task {
        if let data = try? await item.loadTransferable(type: Data.self) { await load(data) }
        else { issue = "reason.picture_refused"; typing = true }
        picturePicker = nil
      }
    }
    .fullScreenCover(isPresented: $camera) {
      CardCamera { data in
        camera = false
        if let data { Task { await load(data) } }
      }
      .ignoresSafeArea()
    }
  }

  @ViewBuilder private var controls: some View {
    RegisterButton("capture.type") { typing = true }
    PhotosPicker(selection: $picturePicker, matching: .images) {
      Text(S.t("card_review.picture"))
    }
    .buttonStyle(.sandbagSecond)
    .disabled(reading)
    if UIImagePickerController.isSourceTypeAvailable(.camera) {
      RegisterButton("capture.camera") { camera = true }
        .disabled(reading)
    }
  }

  private func load(_ data: Data) async {
    reading = true
    read = false
    issue = nil
    photo = data
    typing = true
    defer { reading = false }
    guard app.gateState == .ready else { issue = "capture.model_missing"; return }
    let scanned = await Task.detached { Self.recognize(data) }.value
    guard let scanned, let transcript = await app.readCardPicture(scanned) else {
      issue = "reason.picture_refused"
      return
    }
    text = transcript
    read = true
  }

  nonisolated private static func recognize(_ data: Data) -> String? {
    let read = VNRecognizeTextRequest()
    read.recognitionLevel = .accurate
    do {
      try VNImageRequestHandler(data: data).perform([read])
      return read.results?.compactMap { $0.topCandidates(1).first?.string }.joined(separator: "\n")
    } catch {
      return nil
    }
  }
}

private struct CardCamera: UIViewControllerRepresentable {
  let finish: (Data?) -> Void

  func makeUIViewController(context: Context) -> UIImagePickerController {
    let picker = UIImagePickerController()
    picker.sourceType = .camera
    picker.delegate = context.coordinator
    return picker
  }

  func updateUIViewController(_ picker: UIImagePickerController, context: Context) {}

  func makeCoordinator() -> Coordinator { Coordinator(finish: finish) }

  final class Coordinator: NSObject, UIImagePickerControllerDelegate, UINavigationControllerDelegate {
    let finish: (Data?) -> Void

    init(finish: @escaping (Data?) -> Void) { self.finish = finish }

    func imagePickerControllerDidCancel(_ picker: UIImagePickerController) { finish(nil) }

    func imagePickerController(_ picker: UIImagePickerController,
                               didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]) {
      finish((info[.originalImage] as? UIImage)?.jpegData(compressionQuality: 0.9))
    }
  }
}
