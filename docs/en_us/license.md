# License, Credits and Building

Previous: [Compatibility and Known Issues](compatibility.md) | [Home](../../README.en.md)

This page is a bit dry, but if you plan to redistribute RTMR, put it in a modpack or modify it, please read it to the end.

## The main points first

- Playing it yourself or running a server: fine. You don't need to ask us.
- Putting it in a modpack or redistributing it: fine. Please say where to get the source code (for example, the address of this repository and the version), and keep the license files and copyright notices.
- Publishing a modified version: fine. The parts you changed must also have their source code released under the LGPL 3.0, with a note of what was changed and when.
- Add-on packs: not covered by this license. Please follow the terms of each author. This repository doesn't contain any add-on packs.

This is only a summary to make things easier to read. What counts is the text of the license files.

## The license of each part

RTMR is made up of code by many people, and not every part has the same license.

| Part | Rights holder | License |
|---|---|---|
| Original source code and resources of NGTLib, RTM and MCTE | NGT-5479 | Not covered by the LGPL; distributed with NGT-5479's permission (including public release) |
| Changes by AppleExtended | (c) Applepie and other authors 2026 | GNU LGPL 3.0 with the Original RTM Author Exception |
| Changes by KaizPatchX | (c) Kaiz_JP and other authors 2021 | GNU LGPL 3.0 with the Original RTM Author Exception |
| fixRTM | (c) anatawa12 and other authors 2020 | GNU LGPL 3.0 with the Original RTM Author Exception |
| Changes by RTMR (this project) | (c) C-TREC and other authors 2026 | GNU LGPL 3.0 with the Original RTM Author Exception |
| Bundled library OpenJDK Nashorn 15.4 | Oracle and/or its affiliates | GNU GPL v2 with the Classpath Exception |
| Bundled library Sai 0.0.2 (a fork of Mozilla Rhino) | anatawa12 and the Rhino contributors | Mozilla Public License 2.0 |
| Bundled library Apache Groovy 4.0.27 | The Apache Software Foundation | Apache License 2.0 |
| Bundled library MixinExtras 0.3.5 (Forge version only) | LlamaLad7 | MIT License |

The full texts are in [LICENSE](../../LICENSE), [LICENSE-GPL-3.0.txt](../../LICENSE-GPL-3.0.txt), [LICENSE-GPL-2.0-CLASSPATH-EXCEPTION.txt](../../LICENSE-GPL-2.0-CLASSPATH-EXCEPTION.txt) and [LICENSE-FOR-ORIGINAL-AUTHOR.txt](../../LICENSE-FOR-ORIGINAL-AUTHOR.txt). Third-party libraries are described in [NOTICE.txt](../../NOTICE.txt).

The Original RTM Author Exception means that NGT-5479 may use this code to improve RTM, NGTLib and MCTE without being bound by the LGPL, as long as the copyright notices are kept.

Files changed by RTMR say so in the copyright notice at the top of the file.

## Credits

- NGT-5479: author of RealTrainMod, NGTLib and MCTerrainEditor, who also gave permission to distribute this port
- Applepie: [AppleExtended](https://github.com/ringo-1234/AppleExtended), the basis of this port
- Kaiz_JP: [KaizPatchX](https://github.com/Kai-Z-JP/KaizPatchX)
- anatawa12: [fixRTM](https://github.com/fixrtm/fixRTM) and Sai
- Dovecot Studio (鴿舍): [Nextrain (新時速)](https://dovecot.dev/nextrain/), the source of the idea and artwork of the Formation Tool

And all the pack authors, and the players who helped with testing.\
The team members and the full list of thanks are on the [official website](https://www.rtm-reborn.com/en/about).

## Building it yourself

Most players don't need this. Just download it.

You need JDK 17. Please don't run Gradle with JDK 21 or later. The first time, it has to download Minecraft and the dependencies, so give it a few minutes.

```bash
git clone https://github.com/C-TREC/RealTrainMod-Reborn.git
cd RealTrainMod-Reborn
JAVA_HOME=/path/to/jdk-17 ./gradlew build -x test
```

```bat
:: Windows (cmd)
set JAVA_HOME=C:\Program Files\Java\jdk-17
gradlew.bat build -x test
```

Once it's built, the files are here:

| File | Location |
|---|---|
| Fabric version | `fabric/build/libs/rtmr-fabric-1201-<version>.jar` |
| Forge version | `forge/build/libs/rtmr-forge-1201-<version>.jar` |
| Shared version | `build/libs/rtmr-universal-1201-<version>.jar` |

## Contributing

Open `build.gradle` in the root folder with IntelliJ IDEA, and set both the Gradle JVM and the Project SDK to JDK 17.\
Run `./gradlew :fabric:runClient` or `:forge:runClient` to start the game for development. The game folder is `run/`.

| Path | Contents |
|---|---|
| `common/src/main/java/jp/ngt` | RTM, NGTLib and MCTE themselves. The package names stay as they were so that pack scripts can find them |
| `common/src/main/java/jp/apple/appleextended` | Features of AppleExtended |
| `common/src/main/kotlin` | fixRTM |
| `common/src/main/java/tw/com/c_trec/rtmr` | What RTMR adds |
| `fabric/`, `forge/` | The entry points for each loader |
| `rtm-nashorn/`, `rtm-sai/` | The bundled script engines |

For the version of each package, see [`gradle.properties`](../../gradle.properties).
