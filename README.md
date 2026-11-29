# Qin Dialer

An Android **Phone, Contacts, and Call Log** app built specifically for the **Duoqin Qin F25** and compact Android phones with a physical T9 keypad and D-Pad.

Designed with a high-contrast dark interface tailored for small screens and magnified system fonts, usable completely with physical hardware keys or touch.

---

## Key Features

* **Opens Directly on Contacts with Favorites Pinned on Top**
  * Dedicated **Favorites** section pinned at the top of the list with a star indicator.
  * Instant **Multi-Tap ABC** search using physical keys `2–9` (with an inline candidate picker strip and accent-insensitive name/surname matching).
  * Unicode and emoji-safe contact initials.
* **Recent Calls Log**
  * On-demand Multi-Tap search: the search bar appears automatically only when you start typing.
  * Multi-selection mode via long press (touch or OK key) with batch call-log deletion.
* **Phone Keypad & T9 Search**
  * Live T9 dialing and contact matching across names and numbers.
  * Long-press `0` to insert the international `+` prefix.
  * Quick creation of new contacts directly from an unsaved dialed number.
* **Full Contact Management (Google & Device)**
  * Create, edit (First Name, Last Name, Phone Number, and **Favorite** toggle), and delete contacts with a timed confirmation dialog.
  * Saves new contacts to the device's primary Google account by default.
* **Default Phone App (`InCallService`)**
  * Dedicated incoming and active call screen (Answer, Reject, Hang Up, Speaker, Mute, and live DTMF keypad).
  * Handles system intents (`ACTION_DIAL`, `ACTION_CALL_BUTTON`, `tel:`) so pressing numeric keys or the physical green call button from Home opens directly into the right view.
* **Hybrid D-Pad + Touch Ergonomics**
  * First item always pre-selected in lists and action menus for immediate D-Pad navigation.
  * Smooth mid-screen centered scrolling when navigating lists with arrow keys.
  * Single touch selects an item; second touch opens the contact action menu.

---

## Physical Keypad Controls

| Physical Key | Action |
| :--- | :--- |
| **D-Pad Left / Right** | Switch tabs (**Phone** · **Contacts** · **Recents**) or move focus between buttons |
| **D-Pad Up / Down** | Navigate lists, form fields, or contact menu actions |
| **OK / Center Key** | Open contact menu, confirm action, or toggle **Favorite** |
| **OK Key (Long Press)** | In *Recents*, enter multi-select mode to delete call log entries |
| **Green Call Key** | Call highlighted contact/number, answer incoming call, or save in contact forms |
| **Red End Call Key** | End/reject active call, dismiss menus, or clear active search |
| **Back / Delete Key** | Delete last character in text/search fields (long press: clear field) or navigate back |
| **Keys `0–9`** | Dial/T9 search in *Phone*, Multi-Tap ABC entry in *Contacts*, *Recents*, and forms |
| **`0` (Long Press)** | Insert `+` while dialing or editing a phone number |
| **`#`** | Immediately confirm the current Multi-Tap letter |

---

## Tech Stack

* **Language:** Kotlin
* **UI:** Jetpack Compose + Material Design 3
* **Architecture:** MVVM (`ViewModel`, `StateFlow`, `SharedFlow`, Kotlin Coroutines)
* **Android APIs:** `ContactsContract`, `CallLog`, `TelecomManager` & `InCallService`
* **Compatibility:** Android 7.0+ (`minSdk 24`, `targetSdk 36`)

---

## Required Permissions

* `READ_CONTACTS` / `WRITE_CONTACTS`: read, create, edit, star/unstar, and delete contacts.
* `READ_CALL_LOG` / `WRITE_CALL_LOG`: view and delete call history entries.
* `CALL_PHONE` / `READ_PHONE_STATE` / `MANAGE_OWN_CALLS`: place direct calls and provide the in-call UI as the default dialer.

---

## Build & Test

```bash
# Build debug APK
./gradlew :app:assembleDebug

# Run JVM unit tests (T9 search, Multi-Tap input, D-Pad navigation, favorites)
./gradlew :app:testDebugUnitTest --tests "com.example.T9AndNavigationTest"
```
