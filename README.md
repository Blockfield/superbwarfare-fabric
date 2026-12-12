# Superb Warfare — Fabric 1.21.1 port

Unofficial port of [Superb Warfare](https://github.com/Mercurows/SuperbWarfare) (NeoForge 1.21.1,
by Atsuishio, Roki27, Light_Quanta and contributors) to **Fabric 1.21.1**, maintained by
[Blockfield](https://github.com/Blockfield) for the Blockfield builds.
Not affiliated with or endorsed by the upstream authors.

Upstream READMEs: [中文](./README-zh.md) | [English](./README-en.md) (they describe the original
Forge/NeoForge releases, not this port).

## Base

- Upstream snapshot: tag `upstream-0.8.9.1-1.21` (Superb Warfare 0.8.9.1 for 1.21.1).
- Port branch: `main`. Porting notes: [PORT-BRIEF.md](./PORT-BRIEF.md).
- Minecraft 1.21.1, Fabric Loader 0.19.3, Fabric API 0.116.15+1.21.1, Fabric Language Kotlin 1.13.7.

Required mods (see `depends` in `fabric.mod.json`): Fabric API, Fabric Language Kotlin,
Forge Config API Port, Accessories, GeckoLib, Porting Lib 3.1.0-beta.90 (core, entity, items,
level_events, client_events, transfer) and SimpleBedrockModel-Fabric
(see [libs/README.md](./libs/README.md)). Cloth Config and JEI are optional.

## Client assets

The first client resource reload downloads [Superb Warfare 0.8.9.1](https://modrinth.com/mod/superb-warfare/version/oVcZKrfn)
from Modrinth (about 40 MiB). The client verifies the size and SHA-256 and reuses the archive in
`.cache/superbwarfare/` under the game directory. For offline use, place that exact file there in advance.
Keep the NeoForge jar out of `mods/`. The Fabric port reads client resources only and does not load
the archive's classes or data packs. Dedicated servers do not perform this download.

The port adapts slot names, an item model and an audio setting in memory. Local additions and
selected packs take priority. Enabling the optional legacy pack reads its textures from the same
archive. The local legacy language file keeps the pack visible to Fabric's namespace scan.

## Build

Requires native JDK 21, Python 3.12+, Node.js 22 and Just 1.57.0, plus `SBM_READ_TOKEN` for the private
SimpleBedrockModel jar; the two non-Maven inputs are downloaded from pinned URLs and checked by sha256 (see `libs/README.md`).

```sh
git clone https://github.com/Blockfield/superbwarfare-fabric.git
cd superbwarfare-fabric
just setup
just check
just build
```

The mod jar is written to `build/libs/superbwarfare-<version>-mc1.21.1.jar`. Release jars are
attached to [GitHub Releases](https://github.com/Blockfield/superbwarfare-fabric/releases) and
named after the release tag.

`just test` runs the JVM regression checks; `just check` and `just build` also run Java compiler lint.
CI verifies lint and formatting in Code standards, and JVM lint and regression checks in Build.
Resource JavaScript is syntax-checked by Node.js, formatted by Prettier, and compiled by the same
pinned Rhino engine as the game; `scriptCheck` also tests safe scopes and context cleanup across threads.

The resource-pack regression test uses the same verified archive under `build/official-assets/`.
It exercises vanilla resource lookup, including the optional legacy pack, without starting Minecraft.

## Releases

After committing to `main`, run `scripts/bump-fork.sh superbwarfare` from
[blockfield-client](https://github.com/Blockfield/blockfield-client). It creates a
`bfN` tag, waits for the build and pins the released JAR. Passing an existing `bfN`
as the second argument only updates the pin. Update the server pin as well and
use a coordinated server/client release. `just format` applies source formatting.

## License

The [upstream README](./README-en.md) identifies the code license as **GNU GPL-3.0**. This port
ships the same license files as upstream: [COPYING](./COPYING) (GNU GPL v3) and
[COPYING.LESSER](./COPYING.LESSER) (GNU LGPL v3). Blockfield and contributor changes to the code
are licensed under the same terms as the upstream code.

Upstream assets, including models, textures and sounds, are **All Rights Reserved** by their
respective upstream authors.
