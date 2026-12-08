# GlanceMap

GlanceMap is an outdoor navigation and activity recording app for Wear OS, with standalone offline maps and an Android companion app for file transfer and synchronization.

**Open source · No ads · No account required**

![GlanceMap feature banner](docs/images/GlanceMap_feature_1024x500_final.png)

## Downloads

- [Google Play](https://play.google.com/store/apps/details?id=com.glancemap.glancemapwearos)
- [GitHub Releases — APK downloads](https://github.com/GlanceMap/GlanceMap/releases/latest)

## Screenshots

<p align="center">
  <img src="docs/images/screenshots/home-screen.png" alt="Home screen" width="220" />
  <img src="docs/images/screenshots/maps-screen.png" alt="Offline maps screen" width="220" />
</p>
<p align="center">
  <img src="docs/images/screenshots/measuring-gpx.png" alt="GPX measurement screen" width="220" />
  <img src="docs/images/screenshots/slope-overlay.png" alt="Slope overlay screen" width="220" />
</p>

## Highlights

- Standalone offline topographic maps on your Wear OS watch.
- GPX import, management, and route following.
- Offline routing with point-to-point, multi-point, coordinates, and loop planning.
- Activity recording with GPS, elevation, and heart-rate data.
- POI import, organization, and lookup.
- Custom Mapsforge themes, hill shading, and slope overlays.
- Experimental 3D terrain rendering.
- Fullscreen map mode and customizable map display.
- Android companion app for file transfer, live tracking, synchronization, and downloads.
- Available in English, French, German, Spanish, Italian, and Polish on Wear OS.

## Why GlanceMap?

GlanceMap was created to bring standalone offline topographic navigation to Wear OS watches, allowing users to explore and navigate without relying on their phones.

Designed specifically for Wear OS from the ground up, GlanceMap is optimized for performance and battery efficiency. It is ready to use out of the box while offering extensive customization options for advanced users.

Developed by an experienced hiker, the app is built with real-world outdoor needs in mind, prioritizing practicality, readability, and ease of use.

Built on proven open-source technologies such as [Mapsforge](https://github.com/mapsforge/mapsforge) and [BRouter](https://github.com/abrensch/brouter), GlanceMap is free to use and actively developed, with community feedback helping shape new features and improvements.

The focus is on **offline functionality, customization, battery efficiency, and independence from proprietary services.**

## Device Compatibility

The watch APK supports Android 9 (API 28) and above, including compatibility paths for GPS and activity recording on older Wear OS devices.

This support adapts changes from [VicioNovicio's Suunto 7 fork](https://github.com/VicioNovicio/GlanceMap-Suunto7/tree/suunto7-api28). GPS, recording, map rendering, and phone transfers on the Suunto 7 still require device validation.

## 🌍 Help Translate GlanceMap

Help make GlanceMap available to more users around the world.

- [Contribute translations on Weblate](https://hosted.weblate.org/projects/glancemap/)
- [Report a translation correction](https://github.com/GlanceMap/GlanceMap/issues/new?template=translation_correction.yml)
- [Translation guide](TRANSLATING.md)

## Contributing

Feedback, bug reports, feature suggestions, and contributions are welcome.

- [Report an issue](https://github.com/GlanceMap/GlanceMap/issues)
- [Join the discussions](https://github.com/GlanceMap/GlanceMap/discussions)
- [Contribution guide](CONTRIBUTING.md)
- [Custom Mapsforge themes](docs/custom-mapsforge-themes.md)

## Components

- `:app` — Wear OS navigation and recording app
- `:glancemapcompanionapp` — Android companion app
- `:transfercontract` — Shared phone/watch transfer protocol module

## Documentation

<details>
<summary>Technical documentation</summary>

- [Architecture index](docs/architecture/README.md)
- [Wear navigation](docs/architecture/wear-navigation.md)
- [Wear location service](docs/architecture/wear-location-service.md)
- [Wear transfer service](docs/architecture/wear-transfer-service.md)
- [Location module architecture](docs/location/ARCHITECTURE.md)
- [Location contribution guide](docs/location/CONTRIBUTING.md)
- [Location threshold rationale](docs/location/THRESHOLDS.md)
- [Compass module architecture](docs/compass/ARCHITECTURE.md)
- [Compass contribution guide](docs/compass/CONTRIBUTING.md)
- [Compass threshold rationale](docs/compass/THRESHOLDS.md)
- [Public repository checklist](docs/PUBLIC_REPO_CHECKLIST.md)
- [Google Play privacy checklist](docs/GOOGLE_PLAY_RELEASE_PRIVACY_CHECKLIST.md)
- [Privacy policy page source](docs/privacy-policy.md)
- [Compliance status](licenses/COMPLIANCE_STATUS.md)

</details>

## License and Privacy

The root [LICENSE](LICENSE) covers GlanceMap project code unless otherwise specified. Bundled map themes, icons, vendored code, and third-party services are documented under `licenses/` and `third_party/`.

- [License and attribution notes](licenses/README.md)
- [Privacy policy](https://glancemap.github.io/GlanceMap/privacy-policy/)
