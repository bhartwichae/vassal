# Phase 5a hardware check: Linux Tier 1 (`linux-emulated`): RESULTS

These are the results from the tests


## Steps with touch on

| # | Do | Expected |  XOrg | Wayland |
|---|---|---|---|---|
| 1 | Open a game with a map, then run `grep -i 'touch ' ~/.VASSAL/errorLog-3.8.5-SNAPSHOT \| tail -3` | `Touch input uses linux-emulated` |2027-01-01 19:11:20,931 [35287-AWT-EventQueue-0] INFO  VASSAL.touch.integration.TouchSupport - Touch input uses linux-emulated   | 2027-01-01 17:04:21,793 [26187-AWT-EventQueue-0] INFO  VASSAL.touch.integration.TouchSupport - Touch input uses linux-emulated|
| 2 | With a finger: tap a piece; double-tap a stack; hold a piece for a second and lift; hold empty space and lift | selected; expanded; its menu opens on lift, once; the map centres there if it has a MapCenterer | worked as expected  | single tap selected, double-tap stack expands, hold for 1 sec shows menu on lift, hold on empty space for 1sec and lift centers map |
| 3 | Hold a piece with a relaxed finger and lift. Three times, on different pieces | the menu each time | if I select and lift, then immediately try to select and lift on another piece, it is selected, no menu. I needed to select on an empty space and then select and lift for it to show | menu each time ***** RECHECK THIS WITH THE XORG PATTERN *****|
| 4 | Drag a piece with a finger and lift. Tap where the finger **started**. Then hold there for a second and lift | the tap opens no menu. Xorg: the piece moved. XWayland: it did not (known) | the piece moved and the map recentered on the final hold and release on the original location| no drag and no menu opened; the piece remained selected and stuck with all other touches were not recognised until I used the mouse or moved to an external window and then tapped again |
| 5 | Double-tap a piece whose Action Button opens a menu (skip it if the module has none) | | skipped, module had none | skipped, module had none|
| 6 | Steps 2 and 4 with the mouse | as always, but holding the button for 0.6 s opens the menu on release, and two slower clicks close together expand a stack | nothing new| nothing new|
| 10a | Hold a piece so that its menu opens over the map. Press a menu item, hold a second, lift | the item acts once, no second menu | as expected  | as expected|
| 10b | Open the menu again. Tap the map beside it. Then hold a piece | the tap closes the menu; the hold opens a menu, so touch is not stuck | on the second hold, the menu appeared, but the selection did not apply the action| on the second hold, the menu appeared, but the selection did not apply the action|
| 10c | Open the menu again. Press beside it, on a piece, and hold for a second | allowed: that piece's menu opens on lift | the second hold did not open the menu - it closed the first menu and selected the 2nd piece  | the second hold did not open the menu - it closed the first menu and selected the 2nd piece|
| 10d | Xorg: open the menu over a stack and tap one item twice, quickly | allowed: the stack under it may expand | the menu items worked as expected, stack did not change from its starting state of collapsed/expanded | N/A|
| 11 | Open **File > Preferences** (a modal dialog) and move it so that part of the map shows. On that part: tap, double-tap, hold. Close the dialog. Wait two seconds. Then hold a piece | nothing on the map, also not after closing; the last hold opens a menu | nothing on the map with the modal and nothing after closing| nothing on the map with the modal and nothing after closing|
| 12| NEW: 'range check': this module feature allows you to measure the distance in hexes between two points on a map; select the feature from a menu, tap a start hex on the map, then drag to an end hex | it will display the live hex count until you lift, including drawing a line. Once lifed, the hex count and line remains displayed until you next click anywhere on the map | worked as expected;| worked as expected; why did this work and the drag of a unit didn't? what can we learn from this working functional behavior? I also tried this in the main VASSAL 3.7.20 version and it also worked on Wayland|
|13   | NEW: drag window by tapping and selecting the title bar                                                                                                                                                                                                      | the window will drag (expected mouse behaviour, but unclear if this is expected with the current touch enhancements)                                                                                                                                                                           | did nothing | did nothing                                                                                                                                                                                                               |
|14  | NEW: hover over a piece or stack                                                                                                                                                                                                                                                            | displays each of the pieces horitontally ordered and larger next to the top rhs of the cursor position with a label of information above the piece images                                                                                                                                                                                                                                                                                              | hover doesn't work with touch; how about we show this on a long press and on release the menu appears and the hover display disappears?          | same as xorg                                                                                                                                                                                                                          |

After steps 2 to 11: `grep -c 'Exception' ~/.VASSAL/errorLog-3.8.5-SNAPSHOT`. If it is not 0, paste the first stack trace.

**RESULT:** for wayland and xorg: 0

## Step 7: touch off

Close VASSAL, run `sed -i '/^touchEnabled=/d' ~/.VASSAL/prefs/V_Global`, note the time, start the Player, repeat step 2.
Expected: today's behaviour (no menu on a hold, no expanding on a double-tap), and no new touch line in the log after that time. Paste what differed.

**RESULT:** started at 19:51, results (Xorg) - worked as expected

## Steps 8 and 9: TouchSpike, without VASSAL

**8 (either session).** Does any field tell a finger from a mouse? Press, drag a little and release inside the panel, once per run; close the window with Alt+F4.

```
cd ~/IdeaProjects/touch-spike/logs
java -cp .. TouchSpike n3-mouse          # with the mouse
java -cp .. TouchSpike n3-finger         # with a finger
for f in n3-mouse n3-finger; do echo "== $f"; grep 'ML ' log-$f.txt | grep 'PRESSED\|RELEASED'; grep -m2 'MOUSE_DRAGGED x' log-$f.txt; done
```

Paste the whole output of the last line.

**RESULT:**
```
== n3-mouse
16442881197617 1798800596.113787723 ML MOUSE_PRESSED x=202 y=200 xOnScreen=891 yOnScreen=1862 button=1 modsEx=1024 [Button1] clickCount=1 popupTrigger=false when=1798800596111
16444514571881 1798800597.747161737 ML MOUSE_RELEASED x=399 y=202 xOnScreen=1088 yOnScreen=1864 button=1 modsEx=0 [] clickCount=0 popupTrigger=false when=1798800597745
16443378277387 1798800596.610867303 MML MOUSE_DRAGGED x=213 y=201 xOnScreen=902 yOnScreen=1863 button=0 modsEx=1024 [Button1] clickCount=0 popupTrigger=false when=1798800596609
16443385592000 1798800596.618181915 MML MOUSE_DRAGGED x=222 y=202 xOnScreen=911 yOnScreen=1864 button=0 modsEx=1024 [Button1] clickCount=0 popupTrigger=false when=1798800596617
== n3-finger
16465166086802 1798800618.398676217 ML MOUSE_PRESSED x=199 y=195 xOnScreen=888 yOnScreen=1857 button=1 modsEx=1024 [Button1] clickCount=1 popupTrigger=false when=1798800618396
16466670265541 1798800619.902855647 ML MOUSE_RELEASED x=424 y=209 xOnScreen=1113 yOnScreen=1871 button=1 modsEx=0 [] clickCount=0 popupTrigger=false when=1798800619902
16465165432595 1798800618.398021869 MML MOUSE_DRAGGED x=199 y=195 xOnScreen=888 yOnScreen=1857 button=0 modsEx=1024 [Button1] clickCount=0 popupTrigger=false when=1798800618395
16465194927058 1798800618.427515932 MML MOUSE_DRAGGED x=199 y=200 xOnScreen=888 yOnScreen=1862 button=0 modsEx=1024 [Button1] clickCount=0 popupTrigger=false when=1798800618426
```

**9 (Xorg only).** Is the 150 ms delay real? `capture-x11.sh` must **not** run.

```
cd ~/IdeaProjects/touch-spike/logs
../capture-libinput.sh u2-xorg           # terminal 1, leave it running
java -cp .. TouchSpike u2-xorg           # terminal 2: three taps, then three holds of a second, two seconds apart; Alt+F4; then Ctrl+C in terminal 1
grep 'TOUCH_DOWN\|TOUCH_UP' libinput-u2-xorg-*.txt; grep 'ML MOUSE_PRESSED\|ML MOUSE_RELEASED' log-u2-xorg.txt | cut -d' ' -f2-4
```

Paste the output of the last line. Claude compares the times.

**RESULT:**
```
1798800845.495022  event8   TOUCH_DOWN              +0.000s     0 (0) 49.50/51.76 (149.40/97.64mm)
1798800845.659604  event8   TOUCH_UP                +0.164s     0 (0)
1798800846.438311  event8   TOUCH_DOWN              +0.943s     0 (0) 49.62/52.27 (149.77/98.61mm)
1798800846.571972  event8   TOUCH_UP                +1.077s     0 (0)
1798800847.377642  event8   TOUCH_DOWN              +1.882s     0 (0) 50.03/51.63 (151.01/97.39mm)
1798800847.515789  event8   TOUCH_UP                +2.020s     0 (0)
1798800852.525833  event8   TOUCH_DOWN              +7.030s     0 (0) 49.86/52.37 (150.49/98.79mm)
1798800853.272228  event8   TOUCH_UP                +7.777s     0 (0)
1798800855.382459  event8   TOUCH_DOWN              +9.887s     0 (0) 49.82/52.83 (150.38/99.66mm)
1798800856.342535  event8   TOUCH_UP                +10.847s    0 (0)
1798800858.105589  event8   TOUCH_DOWN              +12.610s    0 (0) 49.91/53.32 (150.64/100.59mm)
1798800859.199418  event8   TOUCH_UP                +13.704s    0 (0)
1798800845.654863520 ML MOUSE_PRESSED
1798800845.665530045 ML MOUSE_RELEASED
1798800846.575076839 ML MOUSE_PRESSED
1798800846.575439378 ML MOUSE_RELEASED
1798800847.519346022 ML MOUSE_PRESSED
1798800847.519789630 ML MOUSE_RELEASED
1798800852.681519277 ML MOUSE_PRESSED
1798800853.274293398 ML MOUSE_RELEASED
1798800855.537902983 ML MOUSE_PRESSED
1798800856.344054825 ML MOUSE_RELEASED
1798800858.260526439 ML MOUSE_PRESSED
1798800859.201085863 ML MOUSE_RELEASED
```

**FULL TERMINAL LOGS:** investigate these, as it has touch_frame, but no mouse events; make sure nothing went wrong with the capture and the grep commands.
```
Writing libinput-u2-xorg-20270101-215335.txt (Ctrl+C to stop)
1798800815.012984 -event8   DEVICE_ADDED            Wacom HID 53FC Finger             seat0 default group1  cap:t  size 302x189mm ntouches 10 calib
1798800845.495022  event8   TOUCH_DOWN              +0.000s     0 (0) 49.50/51.76 (149.40/97.64mm)
1798800845.495120  event8   TOUCH_FRAME             +0.000s
1798800845.659604  event8   TOUCH_UP                +0.164s     0 (0)
1798800845.659672  event8   TOUCH_FRAME             +0.164s
1798800846.438311  event8   TOUCH_DOWN              +0.943s     0 (0) 49.62/52.27 (149.77/98.61mm)
1798800846.438430  event8   TOUCH_FRAME             +0.943s
1798800846.571972  event8   TOUCH_UP                +1.077s     0 (0)
1798800846.572040  event8   TOUCH_FRAME             +1.077s
1798800847.377642  event8   TOUCH_DOWN              +1.882s     0 (0) 50.03/51.63 (151.01/97.39mm)
1798800847.377893  event8   TOUCH_FRAME             +1.882s
1798800847.515789  event8   TOUCH_UP                +2.020s     0 (0)
1798800847.515878  event8   TOUCH_FRAME             +2.020s
1798800852.525833  event8   TOUCH_DOWN              +7.030s     0 (0) 49.86/52.37 (150.49/98.79mm)
1798800852.525917  event8   TOUCH_FRAME             +7.030s
1798800853.272228  event8   TOUCH_UP                +7.777s     0 (0)
1798800853.272330  event8   TOUCH_FRAME             +7.777s
1798800855.382459  event8   TOUCH_DOWN              +9.887s     0 (0) 49.82/52.83 (150.38/99.66mm)
1798800855.382558  event8   TOUCH_FRAME             +9.887s
1798800855.812296  event8   TOUCH_MOTION            +10.317s    0 (0) 49.87/53.23 (150.53/100.41mm)
1798800855.812399  event8   TOUCH_FRAME             +10.317s
1798800855.861829  event8   TOUCH_MOTION            +10.366s    0 (0) 49.87/53.23 (150.52/100.42mm)
1798800855.861929  event8   TOUCH_FRAME             +10.366s
1798800855.877560  event8   TOUCH_MOTION            +10.382s    0 (0) 49.87/53.24 (150.52/100.43mm)
1798800855.877646  event8   TOUCH_FRAME             +10.382s
1798800855.888647  event8   TOUCH_MOTION            +10.393s    0 (0) 49.87/53.24 (150.52/100.44mm)
1798800855.888725  event8   TOUCH_FRAME             +10.393s
1798800855.894065  event8   TOUCH_MOTION            +10.399s    0 (0) 49.87/53.25 (150.52/100.45mm)
1798800855.894140  event8   TOUCH_FRAME             +10.399s
1798800855.899580  event8   TOUCH_MOTION            +10.404s    0 (0) 49.87/53.25 (150.52/100.46mm)
1798800855.899663  event8   TOUCH_FRAME             +10.404s
1798800855.905084  event8   TOUCH_MOTION            +10.410s    0 (0) 49.87/53.26 (150.52/100.47mm)
1798800855.905135  event8   TOUCH_FRAME             +10.410s
1798800855.921802  event8   TOUCH_MOTION            +10.426s    0 (0) 49.87/53.27 (150.52/100.48mm)
1798800855.921888  event8   TOUCH_FRAME             +10.426s
1798800855.932851  event8   TOUCH_MOTION            +10.438s    0 (0) 49.87/53.27 (150.52/100.49mm)
1798800855.932920  event8   TOUCH_FRAME             +10.438s
1798800855.938228  event8   TOUCH_MOTION            +10.443s    0 (0) 49.87/53.28 (150.52/100.50mm)
1798800855.938292  event8   TOUCH_FRAME             +10.443s
1798800855.943774  event8   TOUCH_MOTION            +10.449s    0 (0) 49.87/53.28 (150.52/100.51mm)
1798800855.943825  event8   TOUCH_FRAME             +10.449s
1798800855.949303  event8   TOUCH_MOTION            +10.454s    0 (0) 49.87/53.29 (150.52/100.52mm)
1798800855.949347  event8   TOUCH_FRAME             +10.454s
1798800855.954792  event8   TOUCH_MOTION            +10.460s    0 (0) 49.87/53.29 (150.52/100.53mm)
1798800855.954844  event8   TOUCH_FRAME             +10.460s
1798800855.960611  event8   TOUCH_MOTION            +10.465s    0 (0) 49.87/53.30 (150.52/100.54mm)
1798800855.960695  event8   TOUCH_FRAME             +10.465s
1798800855.965828  event8   TOUCH_MOTION            +10.471s    0 (0) 49.87/53.30 (150.52/100.55mm)
1798800855.965895  event8   TOUCH_FRAME             +10.471s
1798800855.976908  event8   TOUCH_MOTION            +10.482s    0 (0) 49.87/53.31 (150.52/100.56mm)
1798800855.976979  event8   TOUCH_FRAME             +10.482s
1798800855.982532  event8   TOUCH_MOTION            +10.487s    0 (0) 49.87/53.31 (150.52/100.57mm)
1798800855.982604  event8   TOUCH_FRAME             +10.487s
1798800855.988028  event8   TOUCH_MOTION            +10.493s    0 (0) 49.87/53.32 (150.52/100.58mm)
1798800855.988097  event8   TOUCH_FRAME             +10.493s
1798800856.026729  event8   TOUCH_MOTION            +10.531s    0 (0) 49.86/53.31 (150.49/100.56mm)
1798800856.026784  event8   TOUCH_FRAME             +10.531s
1798800856.032184  event8   TOUCH_MOTION            +10.537s    0 (0) 49.86/53.31 (150.48/100.56mm)
1798800856.032234  event8   TOUCH_FRAME             +10.537s
1798800856.037695  event8   TOUCH_MOTION            +10.542s    0 (0) 49.85/53.31 (150.47/100.56mm)
1798800856.037753  event8   TOUCH_FRAME             +10.542s
1798800856.043155  event8   TOUCH_MOTION            +10.548s    0 (0) 49.85/53.31 (150.46/100.56mm)
1798800856.043197  event8   TOUCH_FRAME             +10.548s
1798800856.048730  event8   TOUCH_MOTION            +10.553s    0 (0) 49.85/53.31 (150.45/100.56mm)
1798800856.048800  event8   TOUCH_FRAME             +10.553s
1798800856.342535  event8   TOUCH_UP                +10.847s    0 (0)
1798800856.342630  event8   TOUCH_FRAME             +10.847s
1798800858.105589  event8   TOUCH_DOWN              +12.610s    0 (0) 49.91/53.32 (150.64/100.59mm)
1798800858.105688  event8   TOUCH_FRAME             +12.610s
1798800859.199418  event8   TOUCH_UP                +13.704s    0 (0)
1798800859.199512  event8   TOUCH_FRAME             +13.704s
```

## Afterwards

`sed -i '/^touchEnabled=/d' ~/.VASSAL/prefs/V_Global`. The copy `~/V_Global.before-touch` can go once VASSAL starts normally.

If `vassal-app/target/cp.txt` is missing (a `clean` removes it):

```
./mvnw -q -pl vassal-app -am -Dcheckstyle.skip=true -Dclirr.skip=true compile dependency:build-classpath -DincludeScope=runtime -Dmdep.outputFile="$PWD/vassal-app/target/cp.txt"
```