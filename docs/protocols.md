# Device protocols

What each supported device's SMS look like, as implemented in its driver
(`app/src/main/java/io/github/ljlies/keyfob/driver/`). The sources are the devices' user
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

Two models in the app, one driver (`G5Panel.kt`): Eminent's manual for the EM8610 differs from
Chuango's for the G5 in two ways. RFID tag names are read and set one tag per message (`101`…
`104`, each replying `Modifica avviso SMS tag RFID:` then `1.`), and only English, Dutch and
Italian are offered.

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

The commands are the same in every language; the replies, and so the messages sent back to
change a setting, are in the panel's language. Eminent's Italian manual has the zone name sent
back in Italian (`Nome zona 1: Porta cucina`), which is what the app does: it edits the panel's
own message.

In Italian (seen on a real panel, and in Eminent's manual): `Sistema attivato.`, `Sistema disattivato.`, and the status
as two messages, the state then `Ritardo entrata e uscita: 0sec`, `Ritardo singola zona: 8sec`,
`Volume sirena: 2`, `Durata suono sirena: 9min`, `Disattiva password: …`. The driver accepts the
status in one message or two.

Italian panels end labels with a full-width colon (`：`, U+FF1A), and put a zone's name on the
line after its label: `Nome zona 1：` then `Porta principale`. Sent back the same way, with the
new name, the change is accepted. `Sistema in modalità Home.`; settings confirmations end in `riuscita.`; the factory reset is
confirmed with `Sono state ripristinate le impostazioni predefinite del sistema.`; sensor notices
are the sensor's name with `Batteria scarica` or `Allarme sabotaggio`.

## Vemer Thermo GSM

Commands are words in the thermostat's language, set on the device (Italian, English or
Spanish). The Italian and English ones are documented (the Italian manual came with the device;
the English one is
[is_ve715900_1_en.pdf](https://www.vemer.it/static/upload/is_/is_ve715900_1_en.pdf) on vemer.it);
Spanish isn't supported. The language is chosen when setting the thermostat up, and recognized
from its replies: `TERMO INFO` is the same in both, so the first update tells which it speaks.

Each command may start with the 4-digit password (default 1234), which is required from numbers
not in its phonebook. Several commands can share one SMS. Each reply repeats the command with `=`
and the state.

| Italian | English | Reply (Italian / English) |
|---|---|---|
| `TERMO INFO` | `TERMO INFO` | `INT=20.1°C (REG)`, `EXT=-10.3°C` or `CONTATTO=APERTO` / `CONTACT OPEN`, `RELE=ACCESO (RISC)`, `ALIMENTAZIONE=SI` / `POWER=YES`, `GSM=100%`, `N SIM=…`, date, time |
| `TSET` | `TSET` | `TSET=18.5 C`: the target temperature, also while the thermostat is off |
| `TERMO ACCESO` / `SPENTO` | `TERMO ON` / `OFF` | `TERMO=ACCESO (SET=20.0 C, TINT=18.9 C, TEXT=5.0 C)` / `TERMO=ON (…)`, `TERMO=SPENTO (ANTIGELO=DISABILITATO)` / `TERMO=OFF (ANTIFREEZE=DISABLED)` |
| `TERMO RISCALDAMENTO` / `CONDIZIONAMENTO` | `TERMO HEATING` / `COOLING` | `TERMO=RISCALDAMENTO` / `TERMO=HEATING` |
| `TSET 18.0` | `TSET 18.0` | `TSET=18.0 °C (ESTATE)` / `(SUMMER)` |
| `T0 5.5`, `T0 DISABILITATO` | `T0 5.5`, `T0 DISABLED` | `T0 ANTIGELO=05.5 °C` / `T0 ANTIFREEZE=05.5 °C` |
| `NOTTE 3 22:10 6:30`, `NOTTE ON`/`OFF` | `NIGHT 3 22:10 6:30`, `NIGHT ON`/`OFF` | `NOTTE=ON (-3C INI 22:10 END 6:30)` / `NIGHT=ON (…)` |
| `RUBRICA [2 392… 5 VUOTO]` | `PHONEBOOK [2 392… 5 EMPTY]` | `RUBRICA 1=… 2=VUOTO …` / `PHONEBOOK 1=… 2=EMPTY …` |
| `INVIO ALLARME MINIMA\|MASSIMA\|ESTERNO\|ALIMENTAZIONE [1 3\|VUOTO]` | `SEND ALARM MINIMUM\|MAXIMUM\|EXTERNAL\|POWER [1 3\|EMPTY]` | `ALLARME ESTERNO=1, 3, 4` / `EXTERNAL ALARM=1, 3, 4` |
| `IMPOSTA ALLARME CONTATTO APERTO\|CHIUSO s` | `SET ALARM CONTACT OPEN\|CLOSED s` | |
| `IMPOSTA ALLARME MINIMA\|MASSIMA INT\|EXT threshold hysteresis minutes` | `SET ALARM MINIMUM\|MAXIMUM …` | |
| `TESTO ALLARME ESTERNO text` | `TEXT ALARM EXTERNAL text` | |
| `INOLTRA 1…5\|NESSUNO` | `FORWARD 1…5\|NONE` | |
| `PASSWORD 1234` | `PASSWORD 1234` | |
| `TERMO NUMERO number` | `TERMO NUMBER number` | `TERMO NUMERO= …` / `TERMO NUMBER …` |
| `OROLOGIO` | `CLOCK` | `OROLOGIO=01/07/2014 14.31` / `CLOCK=…` |

A real Italian thermostat replies to `TERMO INFO` differently from the manual: shorter words
(`ALIM`, `NSIM`), the state with the heating/cooling mode, frost protection, and the target only
while it's on. Off: `INT=9.7 C (REG) CONTATTO=APERTO TERMO=SPENTO(RISC) ANTIGELO=5.2 C
RELE=SPENTO ALIM=SI GSM=80% NSIM=… 06/12/2026 23:27:51`. On, the state is `MANUALE`, not
`ACCESO`: `INT=19.8 C (REG) EXT=80.0 C  TERMO=MANUALE(RISC) TSET=20.0 C  RELE=ACCESO ALIM=SI …`.
The driver takes any state but `SPENTO` / `OFF` as on.

So that the target is known while it's off too, the app's update asks `TERMO INFO TSET`. Adding
`NOTTE` (`TERMO INFO TSET NOTTE`, `TERMO INFO NOTTE TSET`) gets no reply at all. Vemer's app
expects the night setback inside the info, stuck to the time, and reads it otherwise with a plain
`NOTTE`. The plain `NOTTE` works: `NOTTE=OFF (-1.0 C INI 00:00 END 07:10)`, `OFF` meaning
disabled (`NOTTE OFF`), with its settings kept. The info has it only while it's on, so an info
without it means it's off. The
reply is one SMS, with `TSET=18.5 C` stuck to the time: `… 23:47:22TSET=18.5 C`. (The manual
says chained commands are carried out only if their replies fit in one SMS. This was tried with
the thermostat off; on, the info is about as long.)

Chained commands: `TERMO INFO TSET` works, `TSET 18.5 TERMO SPENTO` only sets the target (the
thermostat replies `TSET=18.5 C` and stays on), as if a command with a value ended the message. So
the app sends `TERMO SPENTO TSET 18.5` (not yet tried). The replies to turning on and off
(`TERMO=SPENTO (ANTIGELO=5.2 C INT=8.9 C )`) don't say whether it's heating: the app takes it as
not heating when off, and when on, as heating if the room is below the target, until the next
update.

`TERMO ACCESO 21.0` turns it on with a target (not in the manual), replying `TERMO=ACCESO` then
`(TSET=21.0 C INT=11.5 C )`. Vemer's own app always turns it on this way, with the target on its
screen, and so does Keyfob's "On", with the target it shows (`TERMO ON 21.0` in English is
assumed to work the same).

What Vemer's app expects (Italian only), which the driver also reads:

- The info's state is `MANUALE(RISC)` / `MANUALE(COND)` when on and `SPENTO(RISC)` /
  `SPENTO(COND)` when off. Frost protection (`ANTIGELO=`) follows only when off and heating.
- The night setback follows the time, stuck to it: `… 23:08:11NOTTE=ON (-3.0 C INI 22:10 END
  6:30)`. If the clock isn't set, `(IMPOSTARE …)` takes the date and time's place.
- In summer (cooling), the target is `TSET ESTIVO=20.0 C`.
- `TERMO=SPENTO (ANTIGELO=5.0 C INT=19.0 C)`, `T0 ANTIGELO=5.0 C TSET=20.0 C`, and `TSET=` may be
  followed by `ANTIGELO=`.

Alerts: `ALLARME ALIMENTAZIONE=INTERROTTA (…)` / `POWER ALARM=INTERRUPTED (…)`, `FINE ALLARME
ALIMENTAZIONE=RIPRISTINATA (…)` / `END POWER ALARM=RESTORE (…)`, temperature alarms, the external
contact's text, and messages it doesn't understand that it forwards from the phone company.

The state `MANUALE` is probably left over from Vemer's chronothermostats, whose protocol is a
fuller version of this one: they can follow a weekly schedule (`… ACCESO AUTOMATICO`) or a fixed
target (`… ACCESO MANUALE`). The Thermo GSM has no schedule, so it is always "manual" when on.

**Assumed**:

- The English info reply's relay line is `RELAY=…` (the English manual's example has none; the
  Italian one has `RELE=ACCESO (RISC)`).
- The replies to `IMPOSTA ALLARME …` / `SET ALARM …` with no values (which report the current
  configuration) have the probe, threshold, hysteresis and delay in the order of the command. The
  manuals don't show them.
- Frost protection and forwarding are read by sending their command alone (`T0`, `INOLTRA` /
  `T0`, `FORWARD`; `NOTTE` is known to work), as every documented command without its
  values replies with its current setting. The manuals don't say these do: if the thermostat
  doesn't understand one, it forwards it to the first phonebook number, which then shows as an
  alert.
- The reply to `PASSWORD`: once the thermostat replies to it, the new password is stored in the
  app.

## Other Vemer models (not supported yet)

Vemer's app also controls its GSM chronothermostats, which the app could support later. Nobody
has tried them, so this is only what Vemer's app sends:

| Model in Vemer's app | Commands |
|---|---|
| Mithos GSM, Mithos RF | `MITHOS INFO`, `MITHOS INFO TUTTO`, `MITHOS ACCESO AUTOMATICO` / `MANUALE`, `MITHOS SPENTO`, `MITHOS OROLOGIO`, `MITHOS OUTRF …` (RF), temperatures `T1`, `T2`, `T3` |
| "Tuo" GSM | `CRONO INFO`, `CRONO INFO TUTTO`, `CRONO ACCESO AUTOMATICO` / `MANUALE`, `CRONO SPENTO` |

Each answers its model and firmware version with `TERMO Rev.…`, `MITHOS 230 Rev.…` or `TUO GSM
Rev.…`, and its state as `MITHOS=ACCESO (AUTOMATICO …`, `CRONO=ACCESO (MANUALE …`, `… SPENTO`. A
driver for them would extend the thermostat screen with the schedule's mode (automatic or manual)
and its temperatures.
