# Contributing to SimpleCoreAPI

Thanks for being here.

## Ground rules

- **Modules are lazy.** Nothing is instantiated until someone calls `requireModule<T>()`.
- **`core` has no Minecraft dependencies.** Platform code goes in its platform module.
- **It is a public API.** `explicitApi()` is on: declare visibility and return types. Mark
  breaking changes with `!` in the commit.
- **Avoid new dependencies.** One that is really needed gets relocated under
  `cl.franciscosolis.simplecoreapi.libs`.

## Getting set up

You need Git; the Gradle wrapper downloads JDK 25 on the first build.

```sh
git clone https://github.com/Im-Fran/SimpleCoreAPI.git
cd SimpleCoreAPI
./gradlew build
```

| Command | What it does |
| --- | --- |
| `./gradlew build` | Compile every subproject and run the tests |
| `./gradlew :core:test` | Core tests only |
| `./gradlew detektReport` | Static analysis, merged into `build/reports/detekt/merged.sarif` |
| `./gradlew :dist:shadowJar` | Universal jar in `dist/build/libs/` |
| `./gradlew publishToMavenLocal` | Try the artifacts from another project |

## Where things live

| Folder | Contents |
| --- | --- |
| `core` | Module registry and the modules with no Minecraft dependencies |
| `paper`, `spigot`, `bungee`, `velocity` | Bootstrap and modules of each platform |
| `dist` | Universal jar |
| `example-plugin` | End-to-end verification |

## Branches and commits

Branch off `dev`, the default branch, and follow
[Conventional Commits](https://www.conventionalcommits.org) in the imperative:

```
feat(text): add action bar support
fix(core)!: keep a plugin's files cached while it is disabled
```

`dev` is protected: commits must be signed, and changes land through a pull request that passes
CI. Pull requests are merged with a merge commit, so every commit in the branch should follow the
convention.

## Opening a pull request

1. Make sure `./gradlew build` passes.
2. Open a PR against `dev` and fill in the template.
3. Keep it focused; unrelated cleanups belong in their own PR.

Security vulnerabilities go through [SECURITY.md](SECURITY.md), never a public issue. Taking part
means following the [Code of Conduct](CODE_OF_CONDUCT.md).
