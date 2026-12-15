# Squad Rush

An ad-free, purchase-free take on the "shoot the lanes" and "+/x gate" games from mobile ads, for Android (Kotlin + Jetpack Compose). Blue vs red, two modes, 50 levels each, permanent upgrades and endless modes.

## Hold the Line

Three lanes. Red troops march down the **middle**. Supplies roll down the sides:

- **Armory (left)**: crates you shoot open for new guns (Rifle, SMG, Carbine, Assault Rifle, Sniper, Rockets, Minigun, Laser), +damage, +fire rate and piercing rounds. Only take a gun if it's an upgrade for the fight you're in.
- **Barracks (right)**: troop gates climb as you shoot them; stand in the lane when one arrives to add its number to your squad (and step away from negative ones). Also rank-up crates, medic tents and x1.5 squad crates.

Drag to move. Your squad fires up whichever lane it stands in; stand on a lane line and it splits fire between two lanes. Every second spent on the sides is a second the middle gets closer. Chapters add shield troopers (armour shrugs off small bullets), runner swarms, flankers on the supply lanes and Warlord bosses.

## Gate Wars

Red fortress at the top, your base at the bottom. Your cannon fires a nonstop stream of soldiers; drag left and right to steer it. Gates change the stream as it runs through:

- **x, % and ÷ gates** work on every soldier that passes (x2 turns each soldier into two).
- **+ gates** hold a pile of troops that your next soldiers grab, then refill over a few seconds. Sweep across them when they're full and keep the stream on x gates in between.
- **− gates** swallow troops until they're empty, then refill.

Whether a +40 beats a x2 depends on how strong your stream is at that point, and gates earlier in the line change that. Groups that meet fight one for one. Later chapters add sliding gates, gates that flip value on a timer, red-only gates that power up enemy squads, and purple gates that multiply whoever walks through. Beat red troops to charge your Champion.

## Balance

Both modes were tuned with simulated players (`tools/balance`): a sharp bot, a casual human-like bot (slow reactions, misjudged timings, missed supplies), and baselines that never leave the middle, chase every supply, or launch blindly. Each level's pressure was set so the casual bot wins most first attempts at the upgrade level a typical player has by then, while the baselines lose. Coins come only from battles.

## Getting the APK

Every push to `main` builds the app with GitHub Actions and attaches `SquadRush-<build>.apk` to the newest release on the Releases page. Each build installs over the previous one and keeps your progress, because all builds are signed with the key in `keystore/`.

## Screenshots

Actions → **Screenshots** (run it by hand) installs the APK on an emulator, plays a few demo battles and pushes the captures to the `screens` branch.

## Tools

- `tools/make_sounds.py` synthesises the sound effects and music loop into `app/src/main/res/raw`.
- `tools/balance/*.kt` are the headless balancing harnesses (compile them together with `app/src/main/java/.../game`).
- Fonts: Fredoka and Nunito (SIL Open Font License).
