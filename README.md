# Venomous

Venomous is a Meteor Client addon for Minecraft, developed by International Duck Incorporated.

## Reborn

**Current version: `0.1.10-beta.1`**

The Reborn rewrite is now on `main` on both GitHub and GitLab. This is a beta, not a stable release.

- Updated to Minecraft 26.3 and Java 25.
- Reworked combat and movement modules.
- Reorganized the addon source and added automated unit tests.
- Builds successfully on GitLab CI and GitHub Actions. All 52 tests passed on GitLab.

Some legacy features have not been carried over. The earlier implementation remains available in the `old` branch. In-game compatibility and behavior have not been fully verified.

## Requirements

| Component | Version |
| --- | --- |
| Minecraft | 26.3 |
| Java | 25 |
| Fabric Loader | 0.19.5 |
| Meteor Client | 26.3 snapshot |

Use only in environments where the server rules permit the addon.

## Building

Windows:

```powershell
.\gradlew.bat build
```

Linux and macOS:

```sh
./gradlew build
```

The build produces `build/libs/venomous-0.1.10-beta.1.jar`.

## Source

- [GitLab](https://gitlab.com/international-duck-incorporated/Venomous)
- [GitHub](https://github.com/International-Duck-Incorporated/Venomous)

Based on the [Meteor Addon Template](https://github.com/MeteorDevelopment/meteor-addon-template/tree/c2a7075).

## License

[GNU General Public License v3.0 or later](LICENSE).
