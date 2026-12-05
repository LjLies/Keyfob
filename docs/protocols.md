# Device protocols

What each supported device's SMS look like, as implemented in its driver
(`app/src/main/java/io/github/ljlies/textremote/driver/`). The sources are the devices' user
manuals. Where a manual says nothing, this file says what was assumed, so that a test on the real
device can confirm it or correct it.

## Adding a model

1. Write a `Driver` (see `Driver.kt`) for the device's type (`ALARM` or `THERMOSTAT`):
   - `command()` maps the control screen's actions (`AlarmCommands`, `ThermostatCommands`) to
     SMS. Returning null hides an action that the model lacks (`supports()`).
   - `groups` are the device's settings, as fields. `read()` and `write()` give the SMS that ask
     for them and change them.
   - `interpret()` reads a message from the device. It is given the command it may be replying
     to, says whether it is that reply (`matched`), and what it reports (`values` under the keys
     the screens use, such as `AlarmCommands.STATE`, `ThermostatCommands.INSIDE`...). It also
     says whether the message is an alert (`event`).
2. List it in `Drivers.all`.
3. Add its labels to `values/strings.xml` and `values-it/strings.xml`.
4. Add tests with the device's own replies to `DriverTest`.

A new **type** of device (a gate opener, a generator...) also needs a control screen in `ui/`
and a case in `AppRoot`.

## Chuango G5 / Eminent EM8610

Commands are accepted from any number. Settings can only be changed from the numbers stored as
alarm call numbers (manual, p. 20).

| SMS | Meaning | Reply |
|---|---|---|
| `0` / `1` / `2` | Disarm / arm / home mode | `System disarmed.` / `System armed.` / `System in home mode.` |
| `00` | Status | Arm state, then `Entry and exit delay time: 0sec`, `Single zone delay time: 30sec`, `Siren volume: 2`, `Siren ringing time: 5min`, `Disarm password: 1234` |
| `3` | Call back for two-way talk | A call |
| `4` | Call back to record the alarm message | A call |
| `5` / `6` | Alarm call / SMS numbers | `TEL:` (or `SMS:`) then `1.` … `5.` |
| `7` | SMS number for RFID tags | `SMS No. for RFID tags (0-20 digits):` then `1.` |
| `8` | Speed dial number | `Speed dial phone number (0-20 digits):` then `1.` |
| `91`…`99` | Zone 1–9 name | `Zone1 name: Zone 1 alarm` |
| `10` | RFID tag names | `Change RFID tags SMS notice:` then `1.` … `4.` |
| `11` | Entry/exit delay | `Entry and exit delay time (0-300 sec.):` then the value |
| `12` | Siren volume and time | Two labels, each followed by its value |
| `13` | Disarm code | `Disarm password(4-6 digits):` then the value |
| `14` | Single zone delay | `Single zone delay time (0-300 sec.):` then the value |
| `21` / `22` / `23` | Delete sensors / RFID tags / remotes | `Delete … successfully.` |
| `0000` | Factory reset | |
| `0001`, `0039`, … | Language (country calling code: English, Italian…) | `Set English successfully.` |

Settings are changed by sending back the reply to `5`…`14` with the values edited. The wording
depends on the panel's language. The driver (`Template.kt`) finds the values in it (numbered
lines, `label: value`, and the line after a label ending with `:`), replaces them, and keeps the
message for the next change. A zone's message is made from another zone's when needed.

Messages the panel sends by itself are alerts: the zone's name for an alarm, tamper, low battery,
power failure.

**Assumed**: the panel's arm-state replies in Italian contain the words of
`ChuangoG5.armState()` ("inserito", "disinserito", "casa"…). The English ones are from the
manual. If the Italian wording is different, the state shows the reply as "not known" until it
is added there.

## Vemer Thermo GSM

Commands are words in the thermostat's language, set on the device (Italian, English or
Spanish). Only the Italian ones are documented, so the thermostat must stay in Italian. Each
command may start with the 4-digit password (default 1234), which is required from numbers not
in its phonebook. Several commands can share one SMS. Each reply repeats the command with `=`
and the state.

| SMS | Reply |
|---|---|
| `TERMO INFO` | `INT=20.1°C (REG)`, `EXT=-10.3°C` or `CONTATTO=APERTO`, `RELE=ACCESO (RISC)`, `ALIMENTAZIONE=SI`, `GSM=100%`, `N SIM=…`, date, time |
| `TERMO ACCESO` / `TERMO SPENTO` | `TERMO=ACCESO (SET=20.0 C, TINT=18.9 C, TEXT=5.0 C)` / `TERMO=SPENTO (ANTIGELO=DISABILITATO)` |
| `TERMO RISCALDAMENTO` / `TERMO CONDIZIONAMENTO` | `TERMO=RISCALDAMENTO` / `TERMO=CONDIZIONAMENTO` |
| `TSET 18.0` | `TSET=18.0 °C (ESTATE)` |
| `T0 5.5` / `T0 DISABILITATO` | `T0 ANTIGELO=05.5 °C` |
| `NOTTE 3 22:10 6:30`, `NOTTE ON`, `NOTTE OFF`, `NOTTE 4` | `NOTTE=ON (-3C INI 22:10 END 6:30)` |
| `RUBRICA`, `RUBRICA 2 3921234567 5 VUOTO` | `RUBRICA 1=… 2=VUOTO …` |
| `INVIO ALLARME MINIMA\|MASSIMA\|ESTERNO\|ALIMENTAZIONE [1 3 …\|VUOTO]` | `ALLARME ESTERNO=1, 3, 4` |
| `IMPOSTA ALLARME CONTATTO APERTO\|CHIUSO s` | |
| `IMPOSTA ALLARME MINIMA\|MASSIMA INT\|EXT threshold hysteresis minutes` | |
| `TESTO ALLARME ESTERNO text` (up to 24 characters) | |
| `INOLTRA 1…5\|NESSUNO` | |
| `PASSWORD 1234` | |
| `TERMO NUMERO number` | `TERMO NUMERO= …` |
| `OROLOGIO` | `OROLOGIO=01/07/2014 14.31` |

Alerts: `ALLARME ALIMENTAZIONE=INTERROTTA (…)`, `FINE ALLARME ALIMENTAZIONE=RIPRISTINATA (…)`,
temperature alarms, the external contact's text, and messages it doesn't understand that it
forwards from the phone company.

**Assumed**:

- The replies to `IMPOSTA ALLARME …` with no values (which report the current configuration)
  have the probe, threshold, hysteresis and delay in the order of the command. The manual doesn't
  show them.
- Night setback and frost protection can't be read. The app shows what was last sent, or what a
  reply mentioned.
- The reply to `PASSWORD`: once the thermostat replies to it, the new password is stored in the
  app.
