// swift-tools-version: 6.0
import PackageDescription

let package = Package(
  name: "ExhibitRelayLogic",
  platforms: [.iOS("26.0"), .macOS("26.0")],
  products: [.library(name: "ExhibitRelayLogic", targets: ["ExhibitRelayLogic"])],
  targets: [
    .target(name: "ExhibitRelayLogic"),
    .testTarget(name: "ExhibitRelayLogicTests", dependencies: ["ExhibitRelayLogic"]),
  ]
)
