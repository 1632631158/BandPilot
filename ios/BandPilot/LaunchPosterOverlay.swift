import SwiftUI

/// iOS 启动海报：与 Android 端一致的 5 秒倒计时、跳过/关闭与求助信息。
/// 海报资源来自 Resources/launch_poster.png（含原始赞赏码与求助说明，PNG 无损保留赞赏码像素）。
@MainActor
struct LaunchPosterOverlay: View {
    let onClose: () -> Void

    private let duration: Double = 5
    @State private var remaining: Double = 5
    @State private var appeared = false
    @State private var closed = false

    private let gold = Color(red: 1.0, green: 0.83, blue: 0.42)
    private let navy = Color(red: 0.024, green: 0.071, blue: 0.169)

    private var secondsLeft: Int {
        max(1, Int(ceil(remaining)))
    }

    var body: some View {
        GeometryReader { geo in
            let ratio: CGFloat = 2219.0 / 1260.0
            let footerHeight: CGFloat = 62
            let maxCardWidth = min(geo.size.width - 32, 520)
            let maxCardHeight = max(180, geo.size.height * 0.86)
            let maxImageHeight = max(120, maxCardHeight - footerHeight)
            let imageHeight = min(maxCardWidth * ratio, maxImageHeight)
            let imageWidth = imageHeight / ratio

            ZStack {
                Color.black.opacity(0.62)
                    .ignoresSafeArea()
                    .onTapGesture { close() }

                VStack(spacing: 0) {
                    ZStack(alignment: .topTrailing) {
                        Image("launch_poster")
                            .resizable()
                            .interpolation(.high)
                            .scaledToFill()
                            .frame(width: imageWidth, height: imageHeight)
                            .clipped()

                        Button(action: close) {
                            Image(systemName: "xmark")
                                .font(.system(size: 14, weight: .bold))
                                .foregroundStyle(.white)
                                .frame(width: 34, height: 34)
                                .background(Circle().fill(navy.opacity(0.82)))
                                .overlay(Circle().stroke(gold.opacity(0.42), lineWidth: 1))
                        }
                        .buttonStyle(.plain)
                        .padding(10)
                        .accessibilityLabel("关闭弹窗")
                    }

                    VStack(spacing: 6) {
                        ProgressView(value: remaining, total: duration)
                            .progressViewStyle(.linear)
                            .tint(gold)
                            .background(Color.white.opacity(0.18))
                            .clipShape(Capsule())
                            .scaleEffect(x: 1, y: 0.55, anchor: .center)

                        HStack(spacing: 10) {
                            Text("\(secondsLeft) 秒后自动关闭")
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(.white)
                                .lineLimit(1)
                            Spacer(minLength: 0)
                            Button(action: close) {
                                Text("跳过")
                                    .font(.system(size: 13, weight: .bold))
                                    .foregroundStyle(gold)
                                    .padding(.horizontal, 16)
                                    .padding(.vertical, 6)
                                    .background(Capsule().fill(gold.opacity(0.14)))
                                    .overlay(Capsule().stroke(gold.opacity(0.5), lineWidth: 1))
                            }
                            .buttonStyle(.plain)
                            .accessibilityLabel("跳过并继续")
                        }
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 6)
                    .frame(width: imageWidth, height: footerHeight, alignment: .center)
                    .background(navy)
                }
                .frame(width: imageWidth, height: imageHeight + footerHeight)
                .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
                .overlay(
                    RoundedRectangle(cornerRadius: 22, style: .continuous)
                        .stroke(gold.opacity(0.30), lineWidth: 1)
                )
                .contentShape(Rectangle())
                .onTapGesture { }
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .center)
            }
        }
        .ignoresSafeArea()
        .opacity(appeared ? 1 : 0)
        .scaleEffect(appeared ? 1 : 0.96)
        .onAppear {
            withAnimation(.easeOut(duration: 0.2)) { appeared = true }
        }
        .task { await runCountdown() }
    }

    private func close() {
        guard !closed else { return }
        closed = true
        onClose()
    }

    private func runCountdown() async {
        let start = Date()
        while !Task.isCancelled {
            let elapsed = Date().timeIntervalSince(start)
            let left = max(0, duration - elapsed)
            remaining = left
            if left <= 0 {
                close()
                return
            }
            try? await Task.sleep(nanoseconds: 100_000_000)
            if Task.isCancelled { return }
        }
    }
}
