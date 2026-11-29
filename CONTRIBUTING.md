# Contributing

Contributions are always welcome, no matter how large or small!

We want this community to be friendly and respectful to each other. Please follow it in all your interactions with the project. Before contributing, please read the [code of conduct](./CODE_OF_CONDUCT.md).

## Commit message convention

We follow the [conventional commits specification](https://www.conventionalcommits.org/en) for our commit messages:

- `fix`: bug fixes, e.g. fix crash due to deprecated method.
- `feat`: new features, e.g. add new method to the module.
- `refactor`: code refactor, e.g. migrate from class components to hooks.
- `docs`: changes into documentation, e.g. add usage example for the module..
- `test`: adding or updating tests, e.g. add integration tests using detox.
- `chore`: tooling changes, e.g. change CI config.

## Releasing on GitHub

This package is not published to npm. Apps install it straight from GitHub, and `prepare` runs `pnpm codegen` and `pnpm build` on install:

```sh
npm version <patch|minor|major>
git push --follow-tags
pnpm add github:Callo-Corp/react-native-background-geolocation#v<version>
```

Only the files listed under `files` in `package.json` are installed — the C++ sources, the compiled `dist/`, the wasm artifact, the type definitions and the platform glue. `scripts/` is not installed: it only serves contributors regenerating artifacts.

`prepare` builds the wasm artifact too, so the installing machine needs Emscripten or Docker.

## Scripts

The `package.json` file contains various scripts for common tasks:

- `pnpm install`: setup project by installing dependencies.
- `pnpm build`: compile TypeScript to `dist/` and copy the codegen spec.
- `pnpm build:cpp`: configure and build the C++ core (with tests).
- `pnpm build:wasm`: build `wasm/rnbg-wasm.js` from the C++ core; needs Emscripten or Docker.
- `pnpm typecheck`: type-check files with TypeScript.
- `pnpm test:cpp`: build and run the C++ core tests with CTest.
- `pnpm test`: run the TypeScript and C++ tests plus the type check.
- `pnpm test:ts`: run the TypeScript unit tests with Vitest.
- `pnpm test:android`: run the dependency-free Java unit-test harness.
- `pnpm test:ios`: run the Objective-C++ unit tests on macOS.
- `pnpm codegen`: regenerate the React Native codegen artifacts.
