# Nick Roller

*by vossis · OneClient / OneConfig · Minecraft 1.8.9 (Fabric, Ornithe)*

Rolls Hypixel's random nick until you get a name you like.

1. Open **/nick → rank → skin → Use a random name**.
2. Press **R**.
3. It runs the book's **TRY AGAIN** until a name matches your styles and rules, then stops with the
   book open. Click **USE NAME**, or turn on **Auto Claim** and it takes the name for you.

![The status panel under the nick book](docs/panel-rolling.png)

The panel under the book shows the roll count, the countdown to the next roll, why the last name was
skipped, and the last few names. Press **R** again to stop; press it on a match to roll past it.

## Settings

**Right Shift → Nick Roller**. Three tabs:

| General | Names | Speed |
|---|---|---|
| ![General](docs/settings-general.png) | ![Names](docs/settings-names.png) | ![Speed](docs/settings-speed.png) |

- **General**: roll key, Auto Claim, sound on match, hide Hypixel's "Generating…" chat lines.
- **Names**: which styles to stop on, your own rules, and filters (skip obvious nicks, length, no digits, no underscores).
- **Speed**: wait between rolls, roll limit, and backing off when Hypixel stops sending names.

### Styles

Best first. The first eight are on by default.

| Style | Example | | Style | Example |
|---|---|---|---|---|
| OG word | Frost | | Semi-OG | Frosty |
| Stretched word | Frostttt | | \_\_wrapped\_\_ | \_\_Frost\_\_ |
| Short | Mako | | Short + digit | Kai7 |
| Vowel stretch | Cooool | | xX classic Xx | xXFrostXx |
| Echo | ByeBye | | NameYear | Jake2009 |
| Word_Word | Lazy_Panda | | Name + numbers | Rory417 |
| TwoWords | FluffyTea | | | |

### Your rules

One per line, in settings or in chat:

| Rule | Stops on |
|---|---|
| `frost` | names containing "frost" |
| `^ice` | names starting with "ice" |
| `cat$` | names ending in "cat" |
| `^zed$` | exactly "zed" |
| `/^[a-z]{4}$/i` | a regular expression |

A name stops the roller if it matches **any** checked style **or** any rule. *Skip Obvious Nicks* skips
names like `TheLegitPyro`, `im_esme265` and `sn4ke`. Names that read as offensive, including ones that
only sound like a slur, are always skipped.

### Commands

| Command | |
|---|---|
| `/nickroll check <name>` | Would this name stop the roller, and why (not)? |
| `/nickroll add <rule>` | Add a rule (saved). |
| `/nickroll remove <rule>` | Remove a rule. |
| `/nickroll rules` | List your rules. |

## How it works, and what it will never do

- It reads the book's own page data, not the screen, so GUI scale, window size, resource packs and the
  Unicode font don't matter.
- It only ever runs Hypixel's two nick-book commands, exactly as the book's links do:
  `/nick help setrandom` (TRY AGAIN) and `/nick actuallyset <name> [respawn]` (USE NAME). A book link
  with anything else is ignored, and is logged once to `latest.log`.
- It stops when you close the book, leave the world, hit the roll limit, or press the key again. If
  Hypixel stops sending names, it waits 2×, 4× and 8× longer before giving up.
- Your own regex rules run under a time limit, so a bad pattern can't freeze the game.

Hypixel's rules don't allow automating actions, so rolling is at your own risk.

## Install

Drop `NickRoller-<version>-1.8.9_ornithe.jar` into your OneClient 1.8.9 Fabric instance's `mods`
folder (or import it in the launcher). It needs OneConfig, the Ornithe Standard Libraries and Fabric
Language Kotlin, which OneClient's 1.8.9 instances already have.

Upgrading from *Solar Nick Roller* (0.3 or older): remove the old jar. Your settings are imported
automatically the first time.

## Build

```powershell
$env:JAVA_HOME = "$env:APPDATA\Polyfrost\OneClient\metadata\java\microsoft-jdk-25.0.5.0.2-windows-x64\jdk-25.0.5.0.2+1"
.\gradlew build                                   # jar in build/libs, runs the unit tests
.\gradlew runClient -PselfTest                    # opens a test world, screenshots every state to run/screenshots
.\gradlew runClient -PselfTest -PselfTestSize=854x480
```

## License

[MIT](LICENSE) © vossis
