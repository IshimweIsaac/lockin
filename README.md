# Lock In

Lock In is a free Android app that locks the apps you choose (TikTok, Instagram, YouTube, games, anything) for as long as you decide. Once a lock starts, you can't undo it.

I built it because I locked my own phone this way and it helped me a lot. Most blockers have an "unlock" button, so in a weak moment they don't work. This one has no such button.

Download: **https://lockin.isaacishimwe.com**

## What it does

- **Pick any app** from a list of everything on your phone.
- **Lock now** for 30 minutes up to 30 days.
- **Schedules**, like "Mon to Fri, 08:00 to 17:00" or "every night 22:00 to 06:00".
- **No way back.** While a lock is running you can add apps, add schedules or lock for longer. You can't remove apps, shorten anything or switch it off.
- **Emergency PIN.** Let someone you trust set a PIN you don't know. In a real emergency they can end a lock early.
- **Uninstall protection.** While you are locked, Lock In can't be uninstalled, and the Settings screens that could switch it off close by themselves.

## Safety promises

I don't want this app to break anyone's phone, so these are hard rules in the code:

- **Calls, SMS, emergency, SIM tools (mobile money), the keyboard, the clock (alarms), your home screen and Settings can never be locked.** You can always call and receive codes.
- **A timer lock is at most 30 days.**
- **Schedules can never lock you forever.** Every day must keep at least one free hour, or the schedule is refused.
- **If something goes wrong, the phone stays open.** Any error in the lock service means it does nothing. It never traps you.
- **No internet permission.** Lock In can't send anything anywhere. It has no account, no ads and no tracking.
- **You can always remove it when you're unlocked.** There is no uninstall button in the app on purpose. When no lock is running: Settings, Security, Device admin apps, switch off Lock In, then uninstall it like any other app.

## Install

1. Download the APK from https://lockin.isaacishimwe.com and open it. Allow your browser to install apps if Android asks.
2. Open Lock In and follow the setup:
   - **Turn on Lock In in Accessibility.** On Android 13 and newer the switch may be grey for apps from a website. Open *App info*, tap the ⋮ menu, then *Allow restricted settings*, and try again.
   - **Turn on uninstall protection.**
   - **Let it run in the background.** On TECNO, Infinix, Xiaomi, Oppo and Vivo phones, also allow *Auto-start* for Lock In in the phone manager app, or the phone may stop it.
3. Choose your apps, then **Lock now** or add a **Schedule**.

Works on Android 8 and newer.

## How it works

Lock In uses Android's Accessibility service to see the name of the app on screen. If that app is locked right now, it goes to the home screen and shows a "locked until 21:00" page. That is all it looks at.

During a lock in strict mode, it also checks whether a Settings or uninstall screen shows the name "Lock In" (an exact match), and closes that screen. The rest of Settings works normally.

If you move the phone's clock forward to skip a lock, the timer moves with it.

## Honest limits

No app can fully stop someone who really wants out. With a factory reset, safe mode or a computer (adb), a determined person can remove it. Lock In is for the weak moments, not for a fight. If you need more, ask someone you trust to hold your PIN.

It only locks apps. A browser can still open the same sites, so lock your browsers too if that's a problem for you.

## Build it yourself

You need a JDK (17+) and the Android SDK with `platforms;android-35` and build tools 35+. No Gradle.

```sh
./test.sh     # rule tests, no phone needed
./build.sh    # builds build/lockin.apk
adb install -r build/lockin.apk
```

The rules (what is locked, what can change during a lock, the PIN, clock changes) live in `app/src/com/isaacishimwe/lockin/core/` with no Android code, and are tested in `test/`.

## Contributing

Issues and pull requests are welcome. Please keep the safety promises above. A change that can trap someone's phone won't be merged.

## License

MIT. Made by [Isaac Ishimwe](https://isaacishimwe.com) in Kigali.
