# 1195 local repair candidate — NOT DEVICE ACCEPTED

## Delivery state

- Working branch: `feature/glass-port`; parent HEAD: `d7535a8d31ebb1a714906b1a8d692202ebb132e2` (1194).
- The latest confirmed device installation is 1194, not 1193. The older installation statements in `REPAIR_1192_STATUS.md` describe historical checkpoints.
- 1194 allows theme and glass to appear together, but failed acceptance. Do not promote it to a stable baseline.
- 1195 is a local candidate label, not an installed or published version. No 1195 commit, Actions build, APK installation, tag or Release has been completed at this checkpoint.
- Preserve the 1183 stable baseline and existing notification, video repeat, official-account aggregation, global batch entry and DND behavior.

## Acceptance issues still open

1. Cards temporarily lose transparency on page switches and recover after touch.
2. Contacts / Discover / Me can show the home-page wallpaper.
3. Sidebar loses its own panel background.
4. Secret-friend title long press does not work.
5. Private conversation tab is empty.
6. A conversation card jitters after entering and leaving its chat.
7. Cards in the payment-assistant scene jitter.

8. Intermittent WeChat crashes.
9. After a crash/restart, glass does not apply until the app goes to background and returns.
None of these nine items has final device acceptance for this candidate.

## 2026-12-30 investigation checkpoint
- Android Root shell located the real LSPosed logs. In user 999 / PID 27391, PRIVATE diagnostics at 08:32:26.931 and 08:32:29.880 reported rows=0, flags=1. This confirms the observed filtered cursor count, not the cause of the empty tab. The user has already supplied the reproduction and a jitter recording; do not request the same reproduction again without a specific new need.
- At 08:32:57.073, that process crashed on the main thread: `p94.k.h1()` read `p94.b.d` through a null `o`. The stack continues through `ui.i3.o()` and `conversation.x4.invoke()`. The corresponding EXIT_SELF/status=1 record is not evidence of a normal exit.
- Host bytecode establishes that `F(boolean)` only sets `n`; it does not release the cursor. `a(0)` creates `o` before reading rows when `n` is true, including an empty result. Thus empty rows alone do not establish the initialization failure.
- `p94.m` construction enables `F(true)` before its normal count access. The module query-return diagnostic previously read `result.count` earlier. `getCount()` can cache its result while `n` is false, after which enabling `n` does not rebuild `o`; `h1()` assumes `o` exists. This establishes a concrete premature-count hazard, but device validation and attribution of all reported crashes remain open.
- The local candidate now removes active native-Cursor counting from this return hook. Cursor rows are reported as -1 (not observed); array lengths and stage/filter diagnostics remain. No private classification or native cursor flags are changed.
- Focused diagnostic checks after this edit: exit 0, 11 model/production-branch checks and 33 production-method checks passed. Restoring early Cursor counting via `--mutate-cursor` failed with the expected `Diagnostic must not read native Cursor` assertion. Budget mutation failed as expected at diagnostic check 26 (exit 1). The full fifteen-suite regression was rerun after this production edit: all tasks exited 0, ALL_PASSED=True, and /root/work/1195-unified-current.status is 0. These checks are not an Android build or device acceptance.
- Glass startup has a local candidate repair for a missed initial resume: the existing main-thread bootstrap keeps a valid tracked target, otherwise takes one ActivityThread snapshot and attaches only supported, unpaused, live activities through the existing controller-reuse path. No polling or global current-Activity API change was added. This timing path is not yet device-validated. Local analysis generated 1-fps indexing and 12-fps frame differences. A 44-53 second segment was measured at 24 fps (216 frames, 360x806 grayscale); no pairs met the selected two-band vertical-motion threshold. This limited negative result neither disproves reported jitter nor identifies its cause. Recording and derived images remain local.


## Production candidate changes

- Prefer the ancestor pager wallpaper underlay for glass capture instead of treating a transparent page as a reliable backdrop.
- Track pager wallpaper revision, scroll and host width; invalidate stale sampled backgrounds when that token changes.
- Bound unready-backdrop repaint retries to six attempts at 80 ms and avoid the previous empty-cache delay blocking those retries.
- Skip independently owned glass/sidebar surfaces in all three top-region recursive theme walkers (`walkBar`, `walkTop`, `walkBand`).
- For the secret-friend title hook, try `A(boolean):void` and then `w(boolean):void`, recording the actual hooked method. Preserve the touch fallback.
- No private classification, home-row padding restoration or chat-return scan scheduling has been changed to mask unresolved failures.

## Confirmed host bytecode evidence

- Read-only input: the installed WeChat 8.0.49 / versionCode 2600 APK. No chat database is used by these tests.
- `HomeUI` has title field `e: TextView` and `w(boolean):void`; the old hard-coded `A(boolean)` entry is absent in this host.
- `conversation.q3#d()` builds its query from the storage root expression, `tj0.e2#a(false,1)`, per-username exclusions and `order by flag desc`.
- The two storage root variants permit null/empty parentRef, with one also permitting `message_fold`.
- The additional username clause includes `NOT LIKE '%@%'`: ordinary usernames without `@` are not excluded by that clause. Its builder and closing helper revealed no hidden tail restriction.
- `conversation.q3#g()Lp94/a;` decoded successfully with `DECODE_EXIT=0`; it only constructs `com.tencent.mm.storage.u4`. It does not build another SQL predicate.
- These findings do not identify why the device's PRIVATE cursor previously returned zero rows.

## Verified local checks

- Latest native-SQL validation: seven production-generated queries passed, four incorporating the 8.0.49 root/suffix/order structure. Synthetic input rows were unchanged; `NATIVE_SQL_EXIT=0`.
- Latest full FIFTEEN-suite regression: all fifteen task results are 0 and `ALL_PASSED=True`, including home-row stability and the seven-query SQL suite. No separate `UNIFIED_15_EXIT` marker was generated. The earlier fourteen-suite run separately recorded `UNIFIED_14_EXIT=0`.
- Coverage includes title anchors, independent surfaces, backdrop sampling/readiness/retry/lifecycle, group home, tabs/SQL/footer/host lifecycle, navigation, global menu/sidebar and budgeted diagnostics.
- SQL coverage does not reproduce all native projections, exclusion-list state, Hook interactions or real account data. Passing synthetic SQL is not a fix for the observed zero-row cursor.
- Home-row stability: 16 production-method checks passed and are included in the fifteen-suite run. Padding-baseline mutation failed at expected check 10; Drawable-reuse mutation failed at expected check 7. These expected mutation failures verify the assertions, not an Android rendering fix. Real layout contention and full chat animations remain unverified.

## Jitter investigation boundaries

- Glass movement tracking requests invalidation; it does not directly change row position or padding. Window coordinates and pager tokens can change the sampling-cache key; this is not proof of visual jitter causality.
- Chat return currently triggers an immediate scan and a posted scan. A duplicate scan by itself is not proof of duplicate layout mutation.
- Ordinary row styling reuses the saved card Drawable and calculates desired padding from saved original padding. Cache-hit restoration can still call setPadding if the host changed it; real layout contention remains unverified.
- Home controller Activity scope is LauncherUI, HomeUI and ConvBoxServiceConversationUI. ContactInfoUI uses a separate controller. ChattingContent / ChattingScrollLayout / ChatFooter subtrees are skipped. Do not assume this proves which controller affects the payment-assistant scene.
- Sidebar uses its own opaque rounded panel and separately arranged image cards. Do not replace it with a transparent panel or a home wallpaper overlay.

## Recording re-verification
- The 44-45 s prefix of the archived grayscale extraction is byte-identical to a fresh FFmpeg decode (fps=24, 360x806, gray, no audio). The 78-80 s segment confirms a real near-fullscreen scene change at 78.958 s (adjacent-frame mean difference ~240, all other frames < 39). The earlier large tile values are genuine scene transitions in the recording, not analysis artifacts; they are not evidence of glass jitter.
- Tile-level adjacent-frame analysis (analyze1195_local_changes.py, output jitter1195-local-changes.json) found localized change candidates in all three segments, but scene transitions and normal animations dominate; these candidates are not confirmed jitter and do not identify a cause.
- Extraction used the ffmpeg package on-device; the terminal environment has no ffmpeg. Recording and derived data remain local and outside Git.

## Remaining gates

- Focused row checks and both row fault injections are complete as recorded above; Android rendering and startup attachment remain unverified.
- Obtain causal evidence for private-tab zero rows and both jitter reports; do not broaden classification or disable theme/glass/animations as a workaround.
- Audit all tracked and untracked changes, update unified coverage as appropriate, and complete cloud R8 compilation before claiming Android build success.
- Verify package/version/certificate/hash before any test installation; cover-install only for Android user 999, preserving data.
- Do not uninstall, clear data, modify chat databases, touch other users' WeChat, send messages, execute batch conversation business or create a stable Release/tag during test work.
- Device acceptance must cover hot switching, restart, sidebar cycles, chat enter/exit, sustained use and applicable status-bar immersion behavior.

## Startup attachment check update
- The new startup suite extracts the production install/recovery/sync methods and runs them with JVM fixtures. Normal run exited 0 with 14 checks passed.
- Removing bootstrap recovery failed at expected check 3; removing paused-state filtering failed at expected check 4. Both mutations compiled and failed their target runtime assertions.
- Repeated controller creation is guarded by the existing production getOrPut path; the fixture verifies the resulting unique attachment set, not full Android controller internals.
- The startup suite is included as the sixteenth unified task. The fresh sixteen-suite run completed successfully after the startup edit: all sixteen tasks exited 0, ALL_PASSED=True, and /root/work/1195-unified16.status is 0. The earlier fifteen-suite result is historical. These local JVM/structural/SQLite checks are not an Android build or device acceptance.
- PRIVATE policy review confirms no wxid_ prefix requirement and no automatic rejection solely because an rcontact row is absent (the SQL uses NOT EXISTS for the official-contact exclusion). This does not establish the cause of the observed zero rows. Query-scope nesting and rootApplied interactions still require focused coverage; the diagnostic suite covers budget and Cursor initialization, not that interaction.
- Android reflection behavior, restart attachment, PRIVATE zero rows and both jitter reports remain device-validation gates. No candidate APK has been built or installed.

## Query-scope focused coverage
- The new scripts/run_tab_query_scope_tests.cjs extracts production enterQuery, leaveQuery and markQueryFilterApplied methods. Normal run passed 17 checks (1195-scope-normal.status=0). Inheritance mutation compiled and failed at expected check 3; cleanup mutation compiled and failed at expected check 10 (both status=1).
- Covers nested filter snapshots, per-frame application markers, mismatched exits, lifecycle replacement, thread isolation and null-filter cleanup. It does not execute the full Xposed Hook chain or native account queries and does not establish the PRIVATE zero-row cause.
- Registered as the seventeenth unified task. The seventeen-task unified run completed: all seventeen tasks exited 0, ALL_PASSED=True, and /root/work/1195-unified17.status=0. These local checks are not an Android build or device acceptance. No production code changed during this coverage addition.

## Draw-entry retry follow-up
- A new production edit shares the existing six-attempt / 80 ms budget across missing source, detached source and unavailable snapshot. Detached hosts schedule nothing; successful sampling resets the budget. This is a timing-gap candidate, not a confirmed device root cause.
- New draw-entry prelude JVM suite passed 11 checks. All three mutations compiled and failed the intended runtime assertions: missing-source check 1, shared-budget check 6, successful-reset check 8 (v2 logs, each status 1). It uses simplified source/cache fixtures and does not execute shader rendering or Android framework code.
- The previous seventeen-suite pass predates this production edit. The runner now lists eighteen suites. The first eighteen-suite run completed with status 1: seventeen suites passed; the lifecycle fixture failed compilation because it lacked the newly extracted helper. This run did not pass. Its complete log is archived locally at /root/work/1195-unified18-first-failed.log.
- The lifecycle fixture now extracts scheduleBackdropRetry and includes it in its JVM subject. The independent v3 normal run passed 25 checks; raising the retry limit from 6 to 60 compiled and failed expected runtime check 8. Earlier fixture compilation failures are not mutation evidence.
- The corrected full eighteen-suite run completed successfully: /root/work/1195-unified18-v2.status=0, all eighteen task results are 0, and ALL_PASSED=True. This run includes the latest production draw-entry retry edit and corrected lifecycle fixture. These local checks are not an Android build or device acceptance.
- Query-scope focused fixture coverage is complete as recorded above, superseding the earlier note that it was still needed. Full native Hook interactions remain unverified. Fifteen-, sixteen- and seventeen-suite passes above are historical checkpoints, not validation of the latest production edit.
- No Android build, installation or device acceptance has occurred.
