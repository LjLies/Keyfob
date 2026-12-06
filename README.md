# Keyfob

Like the keyfob that arms and disarms an alarm, but on your phone and for anything controlled by
SMS: alarm systems, thermostats, and the like. Instead of typing cryptic messages ("1234 TERMO INFO", "0"), you get big buttons
and a readable state. Keyfob sends the right SMS and reads the device's replies for you.

Built for families sharing devices: each device can get its own icon and widget on the home
screen. A PIN or fingerprint can protect the app. The devices' own codes are stored once and
added to commands automatically.

The app is in English and Italian. It uses no Google Play Services and sends and receives SMS
directly, so it isn't meant for Google Play (whose policies forbid that). It's meant for F-Droid
or for installing the APK directly.

## Supported devices

| Type | Model | Notes |
|---|---|---|
| Alarm system | **Chuango G5** (GSM) and **Eminent EM8610** (e-Alarm), its Eminent version | Arm, disarm and home mode. Status. Call-back to listen in or record the alarm message. All settings: call and SMS numbers, zone and RFID tag names, delays, siren, disarm code, language, deletions and factory reset. |
| Thermostat | **Vemer Thermo GSM** (set to Italian or English) | On/off, heating/cooling, target temperature, room and external temperature, night setback. All SMS settings: phonebook, frost protection, temperature and contact alarms, who receives them, forwarding, password, clock. |

See [docs/protocols.md](docs/protocols.md) for how each device's SMS work, and for how to add a
model.

## Features

- **One app, a screen for each type of device.** Alarm systems get Arm / Home / Disarm and their
  state. Thermostats get the room temperature, on/off, a −/+ target temperature and night
  setback. Each model is a small "driver" that turns these into its own SMS and reads its replies.
- **Replies are understood.** The state shown is the one the device last reported, with how long
  ago. While a command waits for its reply, the screen says so.
- **Alerts.** Messages a device sends by itself, such as an alarm, a power cut or a temperature
  alarm, show as a high-priority notification and at the top of its screen until dismissed.
- **Safe for the whole family.** Commands taking more than one SMS are always confirmed, and
  every command can be. *Simple mode* leaves only the everyday controls: no device settings,
  editing, or night setback switch. Heating/cooling is only in the device settings, with a
  warning.
- **Home screen.** Each device can be added to the home screen with its own icon (⋮ → Add to
  home screen, or long-press it in the list). It also shows in the app icon's long-press menu.
  There are home-screen widgets for alarms (state, Arm, Home, Disarm) and thermostats
  (temperature, on/off, update). Widget buttons ask for confirmation, and can be allowed to work
  without unlocking the app.
- **All of the device's settings**, as forms: read from the device, changed, and sent back. Each
  change is confirmed first, with what changes and how many SMS it takes.
- **Device codes are built in.** The thermostat's password goes at the start of each command
  automatically, and is updated when you change it from the app.
- **App lock** with a PIN and, optionally, fingerprint or face (Android's own BiometricPrompt).
  Wrong PINs slow down further tries.
- **Message log** for each device, each message labelled with what it was about ("Arm", "Read:
  Siren", "↩ Check status"), and a box to send a command by hand.
- **Export and import** the device list, to set up the family's other phones.
- **Dual SIM**: choose which SIM sends each device's commands.

## How it works

The app sends SMS with Android's `SmsManager` and receives them with an `SMS_RECEIVED` receiver.
It only looks at messages from the numbers of its devices. Those messages also appear in your
messaging app, as usual: Android doesn't let a non-default SMS app hide them.

Each reply is matched to the oldest command still waiting for one (devices answer in order). The
device's driver then interprets it and updates the state the screens show. A message that
answers nothing is an alert.

Some devices change their settings in an unusual way. The Chuango G5 sends its current values as
a message, which is meant to be edited and sent back, and that message is worded in the panel's
language. Keyfob edits the panel's own message, so it works whatever the language. It keeps
the message for the next change, so only the first change of each setting costs an extra SMS.

The devices, their state and the message log are stored as JSON in the app's private storage.
Backups are disabled, because the devices' codes are there.

## Building

```bash
./gradlew assembleDebug
```

Unit tests cover the drivers, against the replies printed in the devices' manuals, and the
command/reply matching:

```bash
./gradlew testDebugUnitTest
```

To render the screens to PNGs:

```bash
./gradlew testDebugUnitTest --tests '*ScreenshotTest*' -Pscreenshots=/tmp/shots
```

`tools/screenshots.sh` does that and refreshes the store screenshots in `fastlane/`. For
publishing on LjL-Droid, see [docs/LjL-Droid.md](docs/LjL-Droid.md).

Release builds are signed as in the other LjLies apps (see `app/build.gradle.kts`). CI builds
and tests every push, and publishes a release when one is requested.

## Licence

GPL-3.0-or-later. See [LICENSE](LICENSE) and [NOTICE.md](NOTICE.md). Not affiliated with
Chuango, Eminent or Vemer. No code from their apps is used: the protocols come from the devices'
user manuals, the devices' own replies, and what the manufacturers' apps send and expect.
