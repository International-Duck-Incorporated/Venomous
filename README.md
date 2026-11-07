# Venomous

A Meteor Client addon for Minecraft 26.3.

<p align="center">
  <img src="https://img.shields.io/badge/Minecraft-26.3-3C8527?logo=minecraft&logoColor=white" alt="Minecraft 26.3">
  <img src="https://img.shields.io/badge/Java-25-orange?logo=openjdk&logoColor=white" alt="Java 25">
  <img src="https://img.shields.io/badge/status-WIP-yellow" alt="Work in progress">
</p>

## Status

Reboot. The foundation is the [meteor-addon-template](https://github.com/MeteorDevelopment/meteor-addon-template) 26.3 scaffold, with the Venomous branding carried over. Scaffold is the first module ported from `old`; more follow.

The pre-reboot source (Minecraft 26.2) lives on the [`old`](https://gitlab.com/international-duck-incorporated/Venomous/-/tree/old) branch and is not updated anymore.

## Requirements

- Minecraft 26.3 with Fabric
- Meteor Client 26.3-SNAPSHOT
- Java 25

## Build

```bash
./gradlew build
```

On Windows use `gradlew.bat`. The jar lands in `build/libs/`; put it in your `mods` folder next to Meteor Client.

## License

GPL-3.0-or-later
