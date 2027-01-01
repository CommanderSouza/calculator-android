# Handoff: Calculator 0.1.0

For Claude Code, from a cloud session that had no phone. Branch `duet/calculator`; there is no `main` yet. Escale's side is on
`duet/calculator` in `escale`, with `docs/handoff-calculator.md`. Delete this file once it is dealt with.

Asked for: a calculator like LineageOS's, as an app of its own with Escale's look and tied to it. The names are proposals:
*Calculator* (*Calculadora*), `local.calculator.android`.

## Before it can be used

1. Review, make `main` from the branch, and make it the default branch on GitHub, which took the first one it got.
2. Make the release key: `~/.secrets/calculator-android.jks` with the alias `calculator`, and `calculator-android.pass`. The SHA-256
   of its certificate goes into `CompanionApp.Calculator` in Escale, which has zeros there now.
3. Make the Disroot and Codeberg repositories, if `tools/release.fish` is to publish there. It is Echoppe's, with the names changed.
4. Then merge Escale's side. It does no harm without the app, but finds nothing.

## How it is made

| File | What it does |
|---|---|
| `exact/Real` | Real numbers of any precision, written for this app |
| `exact/UnifiedReal`, `BoundedRational` | A fraction times a `Real`, from Android's calculator (Apache-2.0); each says at its top what was changed |
| `core/Formula`, `Typing` | The formula as keys, the cursor, and what may be typed where |
| `core/Evaluation` | Works a formula out, by the rules of Android's calculator |
| `core/Digits` | As many digits as are asked for, and the piece of them that fits the screen |
| `core/Reading`, `Writing` | Formulas from text and to text, in the phone's notation or as words for the screen reader |
| `core/Calculation` | Runs it on a thread of its own, with a time limit |
| `android/Calculator` | The state that the screens follow; `History` keeps the past in SQLite |
| `ShareWithEscale` | `calculate`, for Escale's search |

## Look here first

1. `exact/Real.kt`: new code in place of a library that has been used for twenty years. A mistake here is a wrong digit.
2. `core/Digits.kt`: digits are cut off and never rounded, and "…" says that there are more.
3. `core/Evaluation.kt`: the limits (`MOST_BITS`, the factorial of 200,000) are what keeps `9^9^9` from filling the memory.
4. `core/Calculation.kt` and `android/Calculator.kt`: threads, time limits and what is thrown away when the formula changes.
5. `ShareWithEscale.kt`: `EscaleProvider` lets in only Escale, and its copy here has to stay the same as the others.

## Choices

- **An own `Real`**, because the library that LineageOS uses (`com.hp.creals`) has terms about the courts in charge that may not go
  with the GPL. No line of it was copied.
- **Digits are cut, not rounded**, as in LineageOS's. Pushing the result along shows more, and a line below says which decimals are on
  the screen, where LineageOS switches to powers of ten.
- **Not in LineageOS's:** a cursor in the formula, undo when a line of the history is deleted, memory keys in landscape.
- **Degrees are the default**; LineageOS starts with radians.
- **Opening a calculation from Escale replaces** what was typed; what was worked out before is in the history.
- **Commas and points are told apart by where they stand** when text comes from outside. A single one is the decimal point, so
  `1.500*2` in Escale's search is 3, also in Portuguese; the formula that is shown says so.
- **Left out:** a widget, searching the history, conversions of units (Escale has them), a scientific notation for input.

## Tested here

`gradle testDebugUnitTest`: 36 tests of the arithmetic, the typing, reading and writing without Android, and the state, the history, the
provider and every screen with Robolectric. The pictures (`app/src/test/screenshots`) were looked at in light and dark, square and
round, in landscape, and in Portuguese with large text. The release build is made without an error (2.4 MB, unsigned).

## Test build 1, 2026-12-31

He asked for APKs to try: `calculator-test-1.apk`, the debug build `local.calculator.android.debug` with Android's debug mode off, as that makes an app slow, signed with a key made for the test (`adb run-as` needs a normal debug build,
and one signed with another key goes on only after this one is removed). It follows **the Escale he has
at home**, 0.27.0: `EscaleTheme.kt` is the copy of Camera and Files, in which a debug app asks the Escale that is the home screen. A release asks as before; take it into Escale's reference copy, or drop it here.
That Escale knows nothing of this app yet, so its widgets and search wait for `duet/companions`. All tests of the app passed again.

Started for the first time, on an emulator (Android 16, x86-64, very slow). It starts, and the keys and a division work.

## Never tried

**Nothing ran on a phone**, and on an emulator only what stands above. Most doubtful, the first ones first:

1. Escale and Calculator together: the theme, the search, the tap.
2. The minified release running. It was built, never started.
3. How the gestures feel: pushing the result along, pulling the display down for the history.
4. Speed on a phone, for long results and while typing.
5. TalkBack, vibration, the clipboard, a real keyboard.
6. `tools/release.fish`.

## Phone tests

1. `0.1+0.2` is 0.3; `10^50+1-10^50` is 1; `200+10%` is 220; `√2` squared is 2.
2. `1÷3`, then push the result to the left for a while, also with a fling: threes without end, and it stays smooth.
3. `9^9^9^9` and `1000000!` say that it is too much, and the app stays usable. `1÷0` says that it cannot divide by zero.
4. Tap the middle of a long formula and change something there. Hold ⌫ to clear. Paste `1.234,56 + 1`.
5. Press = and then ×: it goes on with the whole result.
6. Pull the display down, and tap a result, then a formula. Delete a line and undo it. Close the app, open it: all is still there.
7. Hold a result: copy, as a fraction, into the memory.
8. Turn the phone while something is typed: nothing is lost, and the functions are beside the digits.
9. Switch between degrees and radians: `sin(30)` changes at once.
10. With a keyboard attached: digits, `+ - * / ^ ( )`, Enter, Backspace, Escape, the arrows.
11. With TalkBack: the keys have names, and formula and result are read in words.
12. Phone language Portuguese: decimal comma, *Calculadora*. System font at its largest.
13. Escale: the tests in its `docs/handoff-calculator.md`.
