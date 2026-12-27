# Play Console declarations

Texts to paste into Play Console, in English because Google reviews them. The store listing texts and images are in [`fastlane/metadata/android`](../../fastlane/metadata/android). Check every answer against the form as it is on the day: Google changes the questions.

## Call log permission (`READ_CALL_LOG`)

- **Core functionality:** Default Phone handler.
- **Description:**

> Calchas is a full Phone app. Users set it as their default Phone app to place, receive and manage calls, with its own incoming and ongoing call screens, keypad, recents and contacts. READ_CALL_LOG is used to show recent calls and to put the contacts the user is most likely to call first, based on how recently, how often and when they were in touch. This is the main purpose of the app and is described prominently in the store listing. Without the call log there are no recents and no suggestions.
>
> The permission is requested only after the user has made Calchas the default Phone app, and the call log is no longer read when another app takes that role. All processing happens on the device. The app does not have the INTERNET permission, so call log data cannot be transmitted or shared.

- **Video:** link to the video below.

## Contacts permission (`READ_CONTACTS`)

Asked for apps that target API 37 or later.

> Calchas is a default Phone app. It shows the full contact list with search, names the caller on the incoming call screen, and shows names in recents and suggestions. The Contact Picker returns only the contacts a user picks one at a time, so it cannot name an unknown incoming call or list all contacts.

## Full-screen intent (`USE_FULL_SCREEN_INTENT`)

- **Use:** receiving calls.

> Shows the incoming call screen of the default Phone app when the phone is locked.

## Notification access

> Optional and off by default. After an in-app disclosure, the user can allow Calchas to read the sender name and time of notifications from WhatsApp, Viber, Signal and Telegram, so that suggestions include people they talk to there. Message text is never read or stored, and group chats are skipped. Nothing leaves the device.

## Physical activity (`ACTIVITY_RECOGNITION`)

> Optional and off by default. After an in-app disclosure, Calchas records whether the user is still, walking or in a vehicle when they start a call or message, to improve suggestions. It is not used for health or fitness, and it stays on the device.

If the health apps form asks for features: the app has no health features.

## Other forms

| Form | Answer |
|---|---|
| Privacy policy | `https://man0s.github.io/calchas/privacy-policy.html` |
| App access | All functionality is available without special access. The reviewer has to make Calchas the default Phone app. |
| Contact email | `e.katefidis@outlook.com` |
| Ads | No |
| Data safety | No data collected, no data shared. The app has no internet permission. |
| Data deletion | No account. Settings › Your data deletes everything, and so does uninstalling. |
| Target audience | 13 and over |
| Government, financial, news app | No |
| Category | Communication |

## Video for the call log form

About 60 seconds, a screen recording with no editing. Upload it to YouTube as **unlisted**. Use a phone or emulator with **made-up contacts and a call history of its own**: real names and numbers must not appear.

| Time | On screen | Caption (optional) |
|---|---|---|
| 0:00 | Open Calchas for the first time; show the first page | Calchas is a Phone app |
| 0:08 | Tap *Set as default Phone app*, choose Calchas in the Android dialog | The user makes it the default Phone app |
| 0:18 | Allow contacts, call log, calls and notifications | The call log is requested only after that |
| 0:28 | *For you*: suggestions and their reasons | The call log puts the most likely contacts first |
| 0:36 | *Recents* tab, scroll | The call log shows recent calls |
| 0:42 | Tap a person, call them, show the ongoing call screen, hang up | Calls are placed from the app |
| 0:52 | Receive a call from a second phone, answer, hang up | Calls are received in the app |
