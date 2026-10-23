# Phosphor Icons

UI icons use official [Phosphor core](https://github.com/phosphor-icons/core) paths pinned to `2b75f3ad12b420c9504ef05df8d2564a28f8500e` under the MIT license. The bundled license is `app/src/main/assets/licenses/phosphor-icons.txt`.

- Regular weight for controls and status indicators; Fill weight for selected navigation destinations.
- Default 24 dp canvas, existing touch targets and Thai accessibility labels preserved. Directional navigation and send icons support RTL mirroring.
- The original supplied SOS logo is preserved in the app and adaptive launcher icon. Phosphor Siren is used only for SOS notifications.
- Notification icons use white vector drawables for Android system tinting.
- Paths are bundled and cached as Compose ImageVectors. No runtime download, extra icon SDK, or Material icons dependency.

## Regenerate

Run `python scripts/generate-phosphor-icons.py`. The standard-library script reads `scripts/phosphor-icons.json`, downloads only selected SVGs at the pinned revision and generates the Kotlin vectors, notification resources, and license. It rejects unsupported SVG element types rather than silently losing geometry.

After adding an icon, add its mapping or name to the manifest and regenerate. Use `PhosphorIcons` from `com.sosapppro.ui.icons` in UI code.

## Verification

Build both Offline and Cloud debug variants. Run `SosLayoutTest`, `RescueScreenTest`, and `ChatLayoutTest` on an emulator to check navigation, controls and Thai large-text layouts. Generated screenshots and build logs are local artifacts under `output/verification/`.
