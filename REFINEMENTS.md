# v0.30 refinements

Based on the supplied v0.30 source; application ID and version remain unchanged.
Original archives and the previous app workspace were left intact.

## Behavior

- Home focuses on current operation, next Codex continuation and recent results.
  Build and Publish remain primary navigation tabs. Files and website checks stay
  under More; Home no longer polls the live website automatically.
- Codex remains a primary tab. Upcoming tasks appear first. Conversation search
  opens separately from the continuation form. Past tasks and execution logs are
  collapsed until requested.
- Scheduling drafts use saveable state for selected conversation, search, page,
  date, time, prompt and form position. Navigation back keeps the draft. Successful
  registration clears it for the next schedule. Changing PC resets the draft.
- Status reloads when entering or foregrounding Codex. Refresh interval is one
  minute, ten seconds within five minutes before/two minutes after a due time,
  and ten seconds while a command runs. Polling stops when backgrounded or when
  the Codex screen leaves composition. Home refreshes its task summary every
  thirty seconds while visible. Failed refreshes mark status as outdated.
- Confirmation shows conversation title, message, execution time and Windows
  timezone. Successful task creation followed by a failed list refresh is
  reported as a saved change with stale status, rather than a failed creation.
- Companion task rows now include lastRun. The UI distinguishes scheduled,
  awaiting Windows execution and command executed; command completion never
  claims successful conversation resumption.
- Screenshots remain allowed by default, with optional screen protection in
  Settings, as provided by v0.30.

## Installation

Use the Android-only refined archive for the Android GitHub project. The full
archive also contains the companion. On a v0.30 PC companion only the changed
codex_resume_schedule.ps1 needs merging for last-run status. On an older PC
companion merge the complete supplied companion overlay first. Restart the PC
server after updating files. No live endpoint changes are required.

The APK uses this PC's existing local debug signing key. In-place installation
requires the installed app to have the same signing identity. The Android-only
archive includes the existing CI workflow for builds with your configured key.

## Verification

- Gradle testDebugUnitTest, lintDebug and assembleDebug completed successfully.
- 14 Android unit tests passed, including scheduling-status and polling cases.
- Android lint: no errors, eight warnings in the supplied project's existing code.
- 58 companion tests passed with website dependencies available; no skips.
- PowerShell scheduler parsed without errors; no native tasks were registered.
- Interactive preview exercised navigation, draft retention and schedule review
  at 320, 390 and 736 pixel widths, with no JavaScript errors or page overflow.
- Physical-device rotation/background behavior and actual Codex continuation are
  not device-tested. No APK was installed and no scheduled job was created.
