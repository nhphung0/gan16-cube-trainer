# DESIGN.md — Apple HIG Flat Design System

## Design Philosophy
Award-winning, restrained, ultra-crisp flat UI inspired by Apple Human Interface Guidelines (iOS/iPadOS). Zero neon gradients, zero heavy drop shadows, zero visual clutter. Every pixel serves clarity and speedcubing focus.

## Layout Contract (Landscape-First)
- **Primary Orientation:** Landscape (`sensorLandscape` preferred on phones & tablets).
  - **Left Pane (`33.3%` width — `weight(1f)`):** Dedicated 3D Rubik's Cube canvas on a subtle flat stage (`#EFEFF4` Light / `#111113` Dark), bordered on the right by a crisp `1dp` hairline divider.
    - Floating minimal HUD pills (flat translucent/bordered pills, no drop shadow):
      - Top-left: BLE status dot + Cube name + Battery % pill.
      - Bottom-center: Compact pill bar with `Định tâm (Gyro)`, `Reset góc nhìn`, and `Màu sắc`.
  - **Right Pane (`66.7%` width — `weight(2f)`):** Learning workspace, algorithm notation, error-recovery banner, CFOP splits, timer, and segmented mode switcher at top (`Học công thức` | `Tráo & Giải` | `Phân tích` | `Cài đặt`).
- **Portrait Fallback (if device rotated vertically):** Top `38%` 3D Cube stage, Bottom `62%` workspace.

## Color Tokens
### Light Mode (Default)
- `BackgroundPrimary`: `#F5F5F7`
- `SurfaceCard`: `#FFFFFF`
- `SurfaceSecondary`: `#EFEFF4`
- `BorderHairline`: `#E5E5EA` (`1dp` stroke on all flat cards — NO elevation shadow)
- `TextPrimary`: `#1D1D1F`
- `TextSecondary`: `#6E6E73`
- `AccentBlue`: `#007AFF`
- `SemanticSuccess`: `#34C759` (correct turn / solved)
- `SemanticError`: `#FF3B30` (wrong turn / undo alert)
- `SemanticWarning`: `#FF9500` (hint / pause alert)

### Dark Mode
- `BackgroundPrimary`: `#000000`
- `SurfaceCard`: `#1C1C1E`
- `SurfaceSecondary`: `#2C2C2E`
- `BorderHairline`: `#38383A` (`1dp` stroke)
- `TextPrimary`: `#F5F5F7`
- `TextSecondary`: `#98989D`
- `AccentBlue`: `#0A84FF`
- `SemanticSuccess`: `#30D158`
- `SemanticError`: `#FF453A`
- `SemanticWarning`: `#FF9F0A`

## Typography & Geometry
- **Font Family:** Clean geometric sans-serif (`Inter` bundled in `res/font/` or clean system sans fallback).
- **Tabular Numerals:** ALL timers, TPS, move counts, and percentages MUST use `fontFeatureSettings = "tnum"` so digits never jitter horizontally.
- **Scale:**
  - Timer Hero: `56sp` SemiBold, tight tracking (`-1.5sp`).
  - Active Move Notation: `34sp` Bold monospaced/tabular pill.
  - Section Title: `20sp` SemiBold.
  - Body / Trigger Chip: `15sp` Medium.
  - Caption / Metric Label: `12sp` Medium uppercase with `+0.5sp` tracking.
- **Corner Radius:** `18dp` for primary cards, `12dp` for move chips & buttons, `999dp` for segmented pills and status badges.
- **Motion & Haptics:**
  - Use Compose `spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)` for smooth, crisp Apple-like transitions.
  - Trigger `HapticFeedbackConstants.CLOCK_TICK` on each correct move and a double-pulse `REJECT` / vibration pattern on wrong move.

