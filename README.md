# Qin Dialer

An Android **Phone, Contacts, and Call Log** app built specifically for the **Duoqin Qin F25** and compact Android phones with a physical T9 keypad and D-Pad.

Designed with a high-contrast dark interface tailored for small screens and magnified system fonts, usable completely with physical hardware keys or touch.

---

## Key Features

* **Opens Directly on Contacts with Reorderable Favorites**
  * Dedicated **Favorites** section pinned at the top of the list with a star indicator.
  * **Custom Favorite Ordering**: open any favorite contact's menu and choose **Reorder** to move it to any position in the Favorites list using D-Pad Up/Down or touch, with the custom order persisted across reloads.
  * Instant **Multi-Tap ABC** search using physical keys `2–9` (with a clear keypad-input prompt, touch feedback, inline candidate picker strip, and accent-insensitive name/surname matching).
  * **Multi-Selection & Batch Delete**: select multiple contacts (individually or **All / None**) via the 3-dots options menu or by long-pressing a contact (touch or physical OK key).
  * Unicode and emoji-safe contact initials.
* **Recent Calls Log**
  * On-demand Multi-Tap search: the search bar appears automatically only when you start typing.
  * Matching **3-Dots Options Menu** in the header (Refresh, Select, Language).
  * **Multi-Selection & Batch Delete**: enter via the options menu or long press (touch or physical OK key) to delete multiple call-log entries at once.
* **Options Menu & Multi-Language Support**
  * Shared **3-dots (`⋮`) Options Menu** available in both **Contacts** and **Recents** (also accessible via the physical **Menu / Soft Left** key) for **Refresh**, **Select**, and **Language**.
  * Defaults automatically to the device language when supported, falling back to **English**, and supports switching between 10 languages in-app via D-Pad or touch.
* **Phone Keypad & T9 Search**
  * Live T9 dialing and contact matching across names and numbers.
  * Long-press `0` to insert the international `+` prefix.
  * Quick creation of new contacts directly from an unsaved dialed number.
* **Full Contact Management (Google, SIM & Device)**
  * Create, edit (First Name, Last Name, Phone Number, Storage Destination, and **Favorite** toggle), and delete contacts.
  * Saves new contacts to the device's primary Google account by default, with easy switching between Google, SIM, and Device storage.
  * Timed 5-second delete confirmation dialog with **Cancel** safely pre-selected by default.
* **Default Phone App (`InCallService`)**
  * Dedicated incoming and active call screen (Answer, Reject, Hang Up, Speaker, Mute, and live DTMF keypad).
  * Handles system intents (`ACTION_DIAL`, `ACTION_CALL_BUTTON`, `tel:`) so pressing numeric keys or the physical green call button from Home opens directly into the right view.
* **Hybrid D-Pad + Touch Ergonomics**
  * First item always pre-selected in lists and action menus for immediate D-Pad navigation, with smooth paced repeat scrolling when holding Up/Down.
  * Smooth mid-screen centered scrolling when navigating lists with arrow keys.
  * Short-press **OK** opens the contact menu cleanly on key release, so holding **OK** enters multi-selection without flashing the contact menu first.
  * Single touch selects an item; second touch opens the contact action menu.

---

## Supported Languages

Qin Dialer automatically follows the **device system language** when supported (falling back to **English** otherwise) and lets you switch language anytime from the **3-dots (`⋮`) menu → Language**:

| Region | Language | Native Name | Locale |
| :--- | :--- | :--- | :--- |
| **Default** | System Default | Follow device language | Auto |
| **Europe** | English | English | `en` |
| **Europe** | Italian | Italiano | `it` |
| **Europe** | Spanish | Español | `es` |
| **Europe** | French | Français | `fr` |
| **Europe** | German | Deutsch | `de` |
| **Europe** | Portuguese | Português | `pt` |
| **Asia** | Chinese (Simplified) | 简体中文 | `zh-CN` |
| **Asia** | Japanese | 日本語 | `ja` |
| **Asia** | Korean | 한국어 | `ko` |
| **Middle East** | Arabic | العربية | `ar` |

---

## Physical Keypad Controls

| Physical Key | Action |
| :--- | :--- |
| **D-Pad Left / Right** | Switch tabs with infinite wrap-around (**Phone** · **Contacts** · **Recents**) or move focus between buttons |
| **D-Pad Up / Down** | Navigate lists, form fields, language picker, or menu actions; move favorite up/down while reordering |
| **OK / Center Key (Short Press)** | Open contact menu (on key release in *Contacts*/*Recents*), confirm action, or toggle checkbox/Favorite |
| **OK / Center Key (Long Press)** | In *Contacts* and *Recents*, enter multi-select mode directly without opening the contact menu |
| **Menu / Soft Left Key** | Open 3-dots options menu (*Contacts*/*Recents*), delete selected items in multi-select mode, save forms, or confirm reorder |
| **Green Call Key** | Call highlighted contact/number, answer incoming call, or save in contact forms |
| **Red End Call Key** | End/reject active call, dismiss menus, cancel selection/reorder, or clear active search |
| **Back / Delete Key** | Delete last character in text/search fields (long press: clear field), exit selection/reorder, or navigate back |
| **Keys `0–9`** | Dial/T9 search in *Phone*, Multi-Tap ABC entry in *Contacts*, *Recents*, and forms, or quick menu shortcuts |
| **`0` (Long Press)** | Insert `+` while dialing or editing a phone number |
| **`#`** | Immediately confirm the current Multi-Tap letter |

---

## Tech Stack

* **Language:** Kotlin
* **UI:** Jetpack Compose + Material Design 3
* **Architecture:** MVVM (`ViewModel`, `StateFlow`, `SharedFlow`, Kotlin Coroutines)
* **Android APIs:** `ContactsContract`, `CallLog`, `TelecomManager` & `InCallService`, `AppCompatDelegate` per-app locales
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

# Run JVM unit tests (T9 search, Multi-Tap input, D-Pad navigation, favorites, multi-select, languages)
./gradlew :app:testDebugUnitTest --tests "com.example.T9AndNavigationTest"
```
