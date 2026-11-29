import SwiftUI
import UIKit

/// The kept postcards: every Director frame a person chose to keep, newest
/// first, with its honest one-line caption and a Share button.
struct PostcardShelfView: View {
    @ObservedObject var shelf: PostcardShelf
    /// The empty state's way out: close the shelf and switch to Director,
    /// where a real frame can be captured into a postcard.
    var onOpenDirector: (() -> Void)?
    /// Replays one remembered walk through the same /path intent.
    var onWalk: (([[Double]]) -> Void)? = nil
    @Environment(\.dismiss) private var dismiss
    @State private var routes = RouteBook.load()
    @State private var shareURL: URL?

    var body: some View {
        VStack(alignment: .leading, spacing: DuckSpace.md) {
            HStack {
                Text(Copy.postcardShelf)
                    .font(.duckTitle.weight(.semibold))
                    .accessibilityIdentifier("postcards-title")
                    .duckSheetFirstFocus()
                Spacer()
                Button {
                    dismiss()
                } label: {
                    DuckCloseGlyph()
                }
                .buttonStyle(.plain)
                .accessibilityLabel(Copy.close)
                .accessibilityIdentifier("postcards-close")
            }
            if !routes.isEmpty {
                Text(Copy.routeShelf)
                    .font(.duckCaption.weight(.semibold))
                    .foregroundStyle(.secondary)
                ForEach(routes) { route in
                    HStack(spacing: DuckSpace.sm) {
                        Text("\(route.day) · \(route.points.count)")
                            .font(.duckCaption)
                            .foregroundStyle(.white.opacity(0.8))
                            .frame(maxWidth: .infinity, alignment: .leading)
                        Button(Copy.routeWalkAgain) {
                            onWalk?(route.points)
                        }
                        .font(.duckCaption)
                        .buttonStyle(.bordered)
                        .accessibilityIdentifier("route-walk-\(route.id)")
                        Button {
                            RouteBook.remove(route.id)
                            routes = RouteBook.load()
                        } label: {
                            Image(systemName: "trash")
                                .frame(width: 44, height: 44)
                        }
                        .buttonStyle(.plain)
                        .accessibilityIdentifier("route-delete-\(route.id)")
                    }
                }
            }
            if shelf.cards.isEmpty && routes.isEmpty {
                DuckEmptyState(
                    title: Copy.postcardNone,
                    actionTitle: Copy.emptyPostcardAction,
                    action: {
                        dismiss()
                        onOpenDirector?()
                    },
                    identifier: "postcards-empty-state"
                )
            } else {
                ScrollView {
                    LazyVGrid(
                        columns: [GridItem(.adaptive(minimum: 150), spacing: DuckSpace.sm)],
                        spacing: DuckSpace.sm
                    ) {
                        ForEach(shelf.cards) { card in
                            VStack(alignment: .leading, spacing: DuckSpace.xs) {
                                if let image = UIImage(
                                    contentsOfFile: shelf.url(for: card).path
                                ) {
                                    Image(uiImage: image)
                                        .resizable()
                                        .scaledToFill()
                                        .frame(height: 150)
                                        .clipped()
                                        .clipShape(RoundedRectangle(cornerRadius: DuckRadius.thumb))
                                }
                                Text(card.caption)
                                    .font(.duckCaption)
                                    .foregroundStyle(.white.opacity(0.8))
                                    .fixedSize(horizontal: false, vertical: true)
                                HStack {
                                    Text(card.day)
                                        .font(.duckMicro)
                                        .foregroundStyle(.secondary)
                                    Spacer()
                                    Button {
                                        shareURL = shelf.url(for: card)
                                    } label: {
                                        Image(systemName: "square.and.arrow.up")
                                            .frame(width: 44, height: 44)
                                            .contentShape(Rectangle())
                                    }
                                    .buttonStyle(.plain)
                                    .accessibilityIdentifier("postcard-share-\(card.id)")
                                }
                            }
                        }
                    }
                }
            }
        }
        .padding(DuckSpace.xl)
        .sheet(
            isPresented: Binding(
                get: { shareURL != nil },
                set: { if !$0 { shareURL = nil } }
            )
        ) {
            if let shareURL {
                ShareSheet(items: [shareURL])
            }
        }
    }
}
