# Contributing to Calchas

Thank you for helping. Bug reports, translations, features and research on the ranking are all welcome.

## Before you start

- Be kind: everyone taking part follows the [code of conduct](CODE_OF_CONDUCT.md).
- For anything bigger than a small fix, open an issue first so we can agree on the approach.
- Calchas reads call logs, contacts and messenger notifications. Every change must keep the [privacy rules](#privacy-rules).

## Setting up

1. Install JDK 21 and the Android SDK with platform 37.2 (Android Studio does this for you).
2. Clone the repository and run `./gradlew assemblePlayDebug`.
3. Install the APK and make Calchas the default Phone app when asked.

## Checks to run

CI runs these on every pull request. Run them locally first:

```sh
./gradlew :predictor:test verifyRoborazziPlayDebug lintPlayDebug lintResearchDebug assemblePlayDebug assembleResearchDebug
./gradlew :predictor:run --args="--synthetic 4"
```

If you change the UI on purpose, run `./gradlew recordRoborazziPlayDebug` and commit the updated screenshots in `app/src/test/screenshots/`. Look at them first: they cover Greek, German, Arabic (right to left) and Japanese in several themes. `python3 tools/listing_images.py` then rebuilds the images of the README, the site and the store listing from them. Use placeholder names such as Max Mustermann or Jane Doe in samples, never real people.

## Commit messages

Commit messages follow [Conventional Commits](https://www.conventionalcommits.org): `fix:` raises the patch version, `feat:` the minor one and `feat!:` the major one. Every push to `master` with one of them is released by itself, so run `git pull` afterwards to get the new version number. Turn on the check once per clone with `git config core.hooksPath .githooks`.

## Code style

- Kotlin official code style (`kotlin.code.style=official`).
- Document every public and internal declaration with KDoc: say what it is for and anything a caller must know, not how it does it line by line.
- Comment non-obvious decisions where they are made, with the reason.
- Keep `:predictor` free of Android dependencies, so it can be tested and evaluated on a plain JVM.
- Compose: hoist state, pass `modifier` as the first optional parameter, and use `stringResource` for every visible text.
- Wrap phone numbers with `ltr()` and names with `isolate()` so they display correctly in right-to-left languages.

## Changing the ranking

- Add a feature in `Features.kt`: a `Feature` entry with a label, its value in `FeatureState.features`, a prior weight in `AdaptivePredictor.prior` and, if it can explain a suggestion, a `Reason`.
- Keep every feature in [0, 1] and compute it only from interactions before the prediction time. The tests check both.
- Adding or removing a feature changes the weight vector. Stored weights of the old size are discarded, and the ranker relearns from the history. Mention this in the pull request.
- Report replay results with `--ablation`. Say clearly whether they come from synthetic logs or real exports: synthetic results show that code works, not that a method is better.

## Translations

Strings are in `app/src/main/res/values-*/strings.xml` and `plurals.xml`. To add a language:

1. Copy `values/strings.xml` and `values/plurals.xml` to `values-<code>/` and translate them. Use the plural categories CLDR defines for that language.
2. Add the locale to `app/src/main/res/xml/locales_config.xml`.
3. Run lint: it reports missing translations.

Corrections by native speakers are very welcome. The current translations have not all been reviewed by one.

## Privacy rules

- Do not add the `INTERNET` permission or any library that needs it.
- Do not read message text, and do not read group chats.
- Do not store location.
- New stored data must be covered by *Delete all data* and excluded from backups.
- The research export must stay opt-in and pseudonymised.

## Pull requests

- Keep each pull request to one topic, and describe what changes for the user and why.
- Link the issue it closes.
- By contributing, you agree that your contribution is licensed under the [MIT License](LICENSE).
