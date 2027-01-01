# Phase 5a hardware check: Linux Tier 1 (`linux-emulated`)

On the touch laptop, once in an **Xorg** session and once in the normal **Wayland** session (Java runs on XWayland there). Where a step names a session, do it only there.
"Paste" says what to bring back to Claude. One line per step is enough, for example `X2 ok` or `W4 no stray menu, 2 taps`.

## Before

```
cd ~/git/vassal-touch-phase5a
echo $XDG_SESSION_TYPE                                        # x11 or wayland
cp ~/.VASSAL/prefs/V_Global ~/V_Global.before-touch           # first time only
printf '\ntouchEnabled=true\n' >> ~/.VASSAL/prefs/V_Global     # VASSAL must be closed
```

Start the Player like this (the class path file is made by the build of 2027-01-01; if it is missing, see the end):

```
java -cp "vassal-app/target/classes:$(cat vassal-app/target/cp.txt)" VASSAL.launch.Player --load "$HOME/games/VASSAL-3.7.20/World in Flames Collectors Edition Official v1r7.vmod"
```

## Steps with touch on

| # | Do | Expected | Paste |
|---|---|---|---|
| 1 | Open a game with a map, then run `grep -i 'touch ' ~/.VASSAL/errorLog-3.8.5-SNAPSHOT \| tail -3` | `Touch input uses linux-emulated` | that line |
| 2 | With a finger: tap a piece; double-tap a stack; hold a piece for a second and lift; hold empty space and lift | selected; expanded; its menu opens on lift, once; the map centres there if it has a MapCenterer | what differed |
| 3 | Hold a piece with a relaxed finger and lift. Three times, on different pieces | the menu each time | how often it became a drag instead |
| 4 | Drag a piece with a finger and lift. Tap where the finger **started**. Then hold there for a second and lift | the tap opens no menu. Xorg: the piece moved. XWayland: it did not (known) | stray menu or not. XWayland: how many taps until the map reacted |
| 5 | Double-tap a piece whose Action Button opens a menu (skip it if the module has none) | | menu once or twice, or "skipped" |
| 6 | Steps 2 and 4 with the mouse | as always, but holding the button for 0.6 s opens the menu on release, and two slower clicks close together expand a stack | anything else that is new |
| 10a | Hold a piece so that its menu opens over the map. Press a menu item, hold a second, lift | the item acts once, no second menu | what differed |
| 10b | Open the menu again. Tap the map beside it. Then hold a piece | the tap closes the menu; the hold opens a menu, so touch is not stuck | what differed |
| 10c | Open the menu again. Press beside it, on a piece, and hold for a second | allowed: that piece's menu opens on lift | what happened |
| 10d | Xorg: open the menu over a stack and tap one item twice, quickly | allowed: the stack under it may expand | what happened |
| 11 | Open **File > Preferences** (a modal dialog) and move it so that part of the map shows. On that part: tap, double-tap, hold. Close the dialog. Wait two seconds. Then hold a piece | nothing on the map, also not after closing; the last hold opens a menu | what differed |

After steps 2 to 11: `grep -c 'Exception' ~/.VASSAL/errorLog-3.8.5-SNAPSHOT`. If it is not 0, paste the first stack trace.

## Step 7: touch off

Close VASSAL, run `sed -i '/^touchEnabled=/d' ~/.VASSAL/prefs/V_Global`, note the time, start the Player, repeat step 2.
Expected: today's behaviour (no menu on a hold, no expanding on a double-tap), and no new touch line in the log after that time. Paste what differed.

## Steps 8 and 9: TouchSpike, without VASSAL

**8 (either session).** Does any field tell a finger from a mouse? Press, drag a little and release inside the panel, once per run; close the window with Alt+F4.

```
cd ~/IdeaProjects/touch-spike/logs
java -cp .. TouchSpike n3-mouse          # with the mouse
java -cp .. TouchSpike n3-finger         # with a finger
for f in n3-mouse n3-finger; do echo "== $f"; grep 'ML ' log-$f.txt | grep 'PRESSED\|RELEASED'; grep -m2 'MOUSE_DRAGGED x' log-$f.txt; done
```

Paste the whole output of the last line.

**9 (Xorg only).** Is the 150 ms delay real? `capture-x11.sh` must **not** run.

```
cd ~/IdeaProjects/touch-spike/logs
../capture-libinput.sh u2-xorg           # terminal 1, leave it running
java -cp .. TouchSpike u2-xorg           # terminal 2: three taps, then three holds of a second, two seconds apart; Alt+F4; then Ctrl+C in terminal 1
grep 'TOUCH_DOWN\|TOUCH_UP' libinput-u2-xorg-*.txt; grep 'ML MOUSE_PRESSED\|ML MOUSE_RELEASED' log-u2-xorg.txt | cut -d' ' -f2-4
```

Paste the output of the last line. Claude compares the times.

## Afterwards

`sed -i '/^touchEnabled=/d' ~/.VASSAL/prefs/V_Global`. The copy `~/V_Global.before-touch` can go once VASSAL starts normally.

If `vassal-app/target/cp.txt` is missing (a `clean` removes it):

```
./mvnw -q -pl vassal-app -am -Dcheckstyle.skip=true -Dclirr.skip=true compile dependency:build-classpath -DincludeScope=runtime -Dmdep.outputFile="$PWD/vassal-app/target/cp.txt"
```
