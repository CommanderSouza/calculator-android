# Calculator

Calculator is a calculator for Android that gets its digits right. It is made to look and work as one with
[Escale](https://github.com/CommanderSouza/escale), a launcher, and does what
[LineageOS's calculator](https://github.com/LineageOS/android_packages_apps_ExactCalculator) does, with the same
arithmetic. It does not use the network.

<img src="docs/screenshot.png" alt="Calculator: a sum, the functions in the dark theme, and the history" width="720">

## Features

- **Exact results.** 0.1 + 0.2 is 0.3, 10^50 + 1 − 10^50 is 1, and tan(tan⁻¹(10^20)) is what it should be.
- **As many digits as you like.** Push a long result along to see more of them, or have them all at once. A result can be
  shown as a fraction, or as a multiple of π, e, a root or a logarithm.
- **A cursor.** Tap the formula to change something in the middle of it.
- **A result while you type**, and one to go on with: the next operator takes it with all its digits.
- **Functions**: powers, roots, factorials, percent (200 + 10% is 220), logarithms, and angles in degrees or radians.
- **History**, by day. Take a result or a formula from it, or pull the display down to see it.
- **Memory**, by holding a result, and as keys when the phone lies on its side.
- **A real keyboard** works too, and the screen reader gets formulas in words.
- **Escale's search** asks the calculator, so both give the same answer, and a tap goes on with it here.
- **Colours, corners and look** from Escale when it is the launcher, else from the phone.

English and Brazilian Portuguese.

## How it works

`exact/` has the arithmetic. A number is a fraction times a real number that can be computed to any precision, so results
are only cut off when they are shown, never on the way. `UnifiedReal` and `BoundedRational` come from Android's
calculator; `Real`, the numbers of any precision, is this app's own. `core/` has formulas: typing, reading, working out and
writing them. Neither knows anything of Android, and their tests run on any computer.

A number that is zero but cannot be known to be, such as √11 × √13 − √143, shows as 0.000…, and dividing by it fails after
some 40,000 digits.

## Build

```sh
mise exec -- gradle testDebugUnitTest assembleDebug
```

`gradle :app:recordRoborazziDebug` draws the screens into `app/src/test/screenshots`. `fish tools/release.fish` publishes the
version in `app/build.gradle.kts`, signed with the key in `~/.secrets/`.

## License

GPL-3.0-or-later. See [LICENSE](LICENSE). The two files from Android's calculator stay under the
[Apache License 2.0](LICENSES/Apache-2.0.txt), as they say themselves.

## Credits

Thanks to these open source projects:

- [ExactCalculator](https://github.com/LineageOS/android_packages_apps_ExactCalculator) (Apache-2.0) by the Android Open
  Source Project and LineageOS: `UnifiedReal` and `BoundedRational`, the rules by which formulas are read, and what a
  calculator should do.
- Hans-J. Boehm, whose work on constructive reals showed how to do this. `Real` follows the idea and uses none of the code.
- [Jetpack Compose and Material 3](https://developer.android.com/jetpack/androidx) (Apache-2.0): the interface.
- [Material Symbols](https://github.com/google/material-design-icons) (Apache-2.0): the icons.
- [Kotlin coroutines](https://github.com/Kotlin/kotlinx.coroutines) (Apache-2.0): background work.
