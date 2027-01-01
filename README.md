# Keyfob

Like the keyfob that arms and disarms an alarm, but on your phone and for anything controlled by
SMS: alarm systems, thermostats, and the like. Instead of typing cryptic messages ("1234 TERMO INFO", "0"), you get big buttons
and a readable state. Keyfob sends the right SMS and reads the device's replies for you.

Each device can get its own icon and widget on the home screen. A PIN or fingerprint can protect
the app. The devices' own codes are stored once and added to commands automatically.

<p>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1-home.png" width="24%" alt="The devices: an alarm system and a thermostat">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2-alarm.png" width="24%" alt="An alarm system: armed, with an alert and the Arm, Home and Disarm buttons">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3-thermostat.png" width="24%" alt="A thermostat: room temperature, target temperature and night setback">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4-alarm-messages.png" width="24%" alt="The messages exchanged with an alarm system">
</p>

## Installing

- **F-Droid:** add the [LjL-Droid](https://github.com/LjLies/LjL-Droid) repository by opening
  [this link](https://fdroid.link/#https://ljlies.github.io/LjL-Droid/repo?fingerprint=A54E24739F3816E0BDD8DCBF87FB3B72E744462E4E4E8DE1A5914713F6190DE0)
  on the phone, then install Keyfob. Versions with a hyphen in their number are betas, offered
  only with "unstable updates" on.
- **APK:** from the [releases](https://github.com/LjLies/Keyfob/releases).

The phone needs a SIM that can send SMS; every command costs what an SMS costs on your plan.

## Supported devices

| Type | Model | Notes |
|---|---|---|
| Alarm system | **Chuango G5** (GSM) and **Eminent EM8610** (e-Alarm), its Eminent version | Arm, disarm and home mode. Status. Call-back to listen in or record the alarm message. All settings: call and SMS numbers, zone and RFID tag names, delays, siren, disarm code, language, deletions and factory reset. |
| Thermostat | **Vemer Thermo GSM** (set to Italian or English) | On/off, heating/cooling, target temperature, room and external temperature, night setback. All SMS settings: phonebook, frost protection, temperature and contact alarms, who receives them, forwarding, password, clock. |

To add a model, see [docs/protocols.md](docs/protocols.md).

## Features

- **A screen for each type of device.** Alarm systems get Arm / Home / Disarm and their
  state. Thermostats get the room temperature, on/off, a −/+ target temperature and night
  setback.
- **Replies are understood.** The state shown is the one the device last reported, with how long
  ago. While a command waits for its reply, the screen says so.
- **Alerts.** Messages a device sends by itself, such as an alarm, a power cut or a temperature
  alarm, show as a high-priority notification and at the top of its screen until dismissed.
- **Confirmations and Simple mode.** Commands taking more than one SMS are always confirmed, and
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

## Good to know

- **Permissions:** sending and receiving SMS, to talk to the devices; notifications, for their
  alerts; phone state, to choose the SIM on dual-SIM phones; fingerprint or face, for the app lock.
  Keyfob has no internet access.
- Keyfob only looks at messages from the numbers of its devices. Those messages also appear in
  your messaging app, as usual: Android doesn't let an app other than the default SMS app hide
  them.
- Changing a Chuango G5 setting costs an extra SMS the first time, because the panel's current
  settings have to be read first.
- The devices, their codes and the message log stay on the phone and are left out of Android's
  backups, because the codes are there. Use Export to move them to another phone.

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

`tools/screenshots.sh` does that and refreshes the store screenshots in `fastlane/`.

Each reply is matched to the oldest command still waiting for one (devices answer in order), and
the device's driver interprets it; a message that answers nothing is an alert. The Chuango G5
sends its settings as a message meant to be edited and sent back, worded in the panel's language:
Keyfob edits that message, so it works whatever the language, and keeps it for the next change.

## Licence

GPL-3.0-or-later. See [LICENSE](LICENSE) and [NOTICE.md](NOTICE.md). Not affiliated with
Chuango, Eminent or Vemer. No code from their apps is used: the protocols come from the devices'
user manuals, the devices' own replies, and what the manufacturers' apps send and expect.
