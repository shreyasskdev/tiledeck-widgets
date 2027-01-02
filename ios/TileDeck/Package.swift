// swift-tools-version: 6.0

import PackageDescription

let package = Package(
    name: "TileDeck",
    platforms: [
        .iOS(.v17),
        .macOS(.v14),
    ],
    products: [
        // xtool.yml says which of these is the app and which is the widget extension.
        .library(
            name: "TileDeck",
            targets: ["TileDeck"]
        ),
        .library(
            name: "TileDeckWidgets",
            targets: ["TileDeckWidgets"]
        ),
    ],
    targets: [
        // What the app hands over to its widgets.
        .target(name: "TileDeckShared"),
        .target(
            name: "TileDeck",
            dependencies: ["TileDeckShared"]
        ),
        .target(
            name: "TileDeckWidgets",
            dependencies: ["TileDeckShared"]
        ),
        .testTarget(
            name: "TileDeckTests",
            dependencies: ["TileDeck", "TileDeckShared"]
        ),
    ]
)
