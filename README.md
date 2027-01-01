# SnapeOS Arcade

Three touch games for the MG4's centre screen, **playable only when the car is in Park**.

![A triple shot landing in Tanks](docs/screenshots/tanks-triple.png)

> **Status: 1.3.0, not yet tried in a car.** The rules are tested, and every screen has been drawn and tapped through at the MG4's screen size on simulated Android 9. Smoothness, sound and the Park lock still need checking in a real car.

## The games

**Every game is for 1 or 2 players.** Play the car on Easy, Medium or Hard, or take turns on the one screen with your own player profiles. Unfinished games are saved.

**The driver is on the right**, as in a right-hand-drive car: the first player's tank, score and FIRE button are on that side in every game.

![Main menu](docs/screenshots/menu.png)

### Tanks

Turn-based artillery in the style of the 1990s classics. Best of three rounds, across the full width of the screen.

![Choosing who's playing](docs/screenshots/tanks-setup.png)

**Everyone gets a profile.** Up to eight people can each choose a name, one of six tanks, a colour, a pattern, a shot trail and a short or long aim guide (long is easier). Matches won are counted. Tanks differ only in looks, so it stays fair.

![Editing a tank](docs/screenshots/profile.png)

![Aiming in Tanks](docs/screenshots/tanks-aim.png)

- **Aim:** drag back anywhere on the landscape, like a slingshot. Fine-tune with the + and − buttons, then press FIRE.
- **Wind** changes every turn, and the dots show only the start of the shot's path. Your last shot stays marked, so you can correct it.
- **Drive** left or right up to four times a round, without using your turn.
- **Raise your shield** once a round. It soaks up the next 40 damage.
- **The hills blow apart**, so you can dig through one or drop a tank into a crater.
- **Sharing the screen:** a banner shows whose turn it is, the controls change to that player's colour, and FIRE swaps to their side of the car.
- **Three landscapes:** night, desert and snow.

![Orange's turn in a two-player match](docs/screenshots/tanks-two-players.png)

| Weapon | What it does | Per round |
|---|---|---|
| Shell | Standard shot | Unlimited |
| Big bomb | Large blast, most damage | 2 |
| Triple | Three small shells in a spread | 3 |
| Roller | Lands, then rolls downhill | 2 |
| Dirt bomb | Adds a mound of dirt, no damage | 2 |
| Bouncer | Bounces three times before it bursts | 2 |
| Splitter | Splits into five at the top of its path | 2 |
| Homing | Steers towards the other tank on the way down | 1 |

![Choosing a weapon](docs/screenshots/weapons.png)

Driving comes from Pocket Tanks, and the shield and smoke trails from Scorched Earth.

### Four in a Row

Tap a column to drop a disc. First to line up four in any direction wins.

![Four in a Row](docs/screenshots/four.png)

### Tic Tac Toe

Play the classic game, or **Twist**: you each keep only three pieces, and placing a fourth removes your oldest. The piece about to go is faded.

![Tic Tac Toe with the twist](docs/screenshots/tic-tac-toe.png)

![Choosing a mode](docs/screenshots/setup.png)

## Park only

![Paused because the car is not in Park](docs/screenshots/lock.png)

- The app starts locked and opens only when the car reports **P**.
- It reads the gear twice a second. In R, N or D, it covers the game and freezes it, even mid-shot.
- If the gear can't be read, or the last reading is more than 2.5 seconds old, it stays locked.

**It never sends the car a command.** The gear is the only thing it reads. It asks for no Android permissions, so it has no internet access, and saved games stay on the car's screen unit.

## Will it work in my car?

It's written for one car: an Australian MG4 on **SWI165** firmware (Android 9, 1920 × 720 with MG's own bars hidden). It relies on SAIC's vehicle service, so other versions may simply stay on the lock screen.

This is a hobby project with no connection to MG or SAIC. Install it at your own risk.

## Install it

1. Download the APK from [Releases](https://github.com/andrew-snape/MG4-Arcade/releases).
2. Copy it to a USB stick and plug that into the car's USB-A port.
3. While parked, open the APK in the car's Files app, then tap Install.

## Build it

You need JDK 17 or later and the Android SDK (platform 35).

```sh
./gradlew :app:testDebugUnitTest   # run the rule tests
./gradlew :app:assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
```

`scripts/release.sh` makes the smaller signed version. It needs the AOSP platform key pair, which isn't included; set `KEYS` to the folder that holds it. That's the version meant for the car. Whether a debug build can read the gear there is unknown.

## Try it on an emulator

Use an Android 9 (API 28) emulator at 1920 × 720, 160 dpi. The `fakecar` module stands in for the car's vehicle service. **It is for emulators only. Never install it in a car.**

```sh
./gradlew :app:installDebug :fakecar:installDebug
adb shell am broadcast -n com.saicmotor.service.vehicle/.GearReceiver --ei gear 4
```

Gears: `1` P, `2` R, `3` N, `4` D, `0` no answer, `-1` a reading that hangs.

## How it's put together

Plain Kotlin and Android's own drawing, with no game engine or other libraries. The art is drawn and the sounds are generated in code.

| File | Job |
|---|---|
| `Tanks.kt`, `FourInARow.kt`, `TicTacToe.kt` | Rules and computer players, with no Android code |
| `TanksScreen.kt`, `MenuScreens.kt`, `Ui.kt` | What you see |
| `Profile.kt` | Family profiles, with no Android code |
| `GarageScreens.kt`, `TankArt.kt` | Choosing players, editing tanks, and drawing them |
| `ArcadeView.kt` | Touch, drawing and the lock screen |
| `ParkLock.kt`, `SaicGearGate.kt` | Deciding whether the car is in Park |
| `Sfx.kt`, `Store.kt` | Sounds, saved games and profiles |

The tests cover the rules, saving, the Park lock's logic, and that harder computer players beat easier ones.

## Ideas for later

Draughts, mini golf, air hockey and trivia.

## Licence

[MIT](LICENSE). Written with [Claude Code](https://claude.com/claude-code).
