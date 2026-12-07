# S•S Camera

A modern Android camera and personal gallery app, built with Kotlin, Jetpack Compose and CameraX.

## Current implementation
- Camera preview with front/back camera switching
- Photo capture and video recording, saved to the Android media library
- Photo timer and multi-shot capture controls
- Live preview colour overlays (Original, Warm, Cool, Violet, Mono, Dream)
- Front-camera screen-flash controls with adjustable tint and brightness
- Gallery grid with automatic date labels and photo/video thumbnails
- Long-press multi-selection and selection count
- Customizable interface background and camera control opacity
- Album creation UI

## Build
GitHub Actions builds a debug APK on every push to `main`. Download it from the workflow run's Artifacts section.

## Development notes
This is the first functional foundation, not the finished feature set. Advanced face-tracked AR filters, applying filters permanently to exported media, editable text layers, real album/group membership, reversible trash, duplicate management, and fully enforced output aspect ratios still need implementation and device testing.
