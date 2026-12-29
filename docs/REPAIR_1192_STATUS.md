# 1192 repair status — NOT ACCEPTED

## Delivery boundary

- Installed test baseline: 1192 / 5.6.1.1192-theme.
- Repair candidates are prepared for a test-only commit on feature/glass-port; no replacement APK has been built or installed as of this record. This is not a stable acceptance.
- Device operations must target Android user 999 only. Do not clear data, uninstall, or modify chat databases.
- Focused JVM tests do not establish Android compilation, Compose rendering, or device acceptance.

## Unresolved acceptance items

1. Private conversation tab is blank: reproduced on user 999 by selecting PRIVATE after dismissing the drawer. Native conversation rows disappear; the list retains its title header and a tall bp9 blank item. Root cause (query result versus adapter/layout) is not established. Do not record chat previews or identifiers in diagnostics.
2. Native conversation group page lacks glass: controller coverage candidate pending device validation.
3. Drawer bottom overflow and round A: inset candidate pending validation. A is the ConversationGlobalMenu decor overlay; its pre-draw guard repeatedly raises it above the drawer. Both guard and positioning paths now suppress it while a direct decor HomeSidebarPanel remains VISIBLE (including closing animation). Candidate still needs Android compilation and device validation.
4. Home/chat status bar immersion: color strategy candidate only, full layout behavior unverified.
5. Hidden secret friends cannot be restored by title gesture: fallback pending device validation.
6. Theme and glass enabled together: drawable ownership candidate pending validation.

## Evidence and candidates

- User 999 LSPosed logs showed HomeUI#A(boolean) missing. Title touch fallback avoids depending on that method; installation does not prove the real title receives events.
- Private classification rules have not been relaxed. SQL fixture checks use an in-memory SQLite database only.
- Empty-footer counting now accepts valid nonnegative native counts, falls back to ListView count minus headers/footers, and skips unsupported unknown counts.
- Footer selection cache ancestry and reflective fallback remain review concerns, not established causes. No speculative footer-selection changes applied.
- Legacy query scope pairing has been reviewed but not established as the blank-tab cause.
- Root SQL filtering and SQL-constructor filtering use rootApplied to avoid duplicate injection; actual host execution still needs verification.

## Verified focused checks before unified rerun

- Home visibility regression passed.
- Conversation tab regression: 35 checks passed.
- Production-generated SQL: three in-memory SQLite queries passed.
- Footer count: nine production-method checks passed.
- Host lifecycle: ten production-method scenarios passed.
- Three Host mutations (stale-root, skip-owner-destroy, skip-observer-cleanup) each reached runtime assertion failure.
- Legacy lifecycle suite remains incompatible with the Compose host architecture and has NOT passed. The focused Host suite does not replace all former UI coverage.

## Unified rerun

Runner: scripts/run_1192_repair_checks.py

Log: /sdcard/Download/工具箱/glass-port-repair/unified1192-tests.log

Completed: all six suites exited 0; the fixed log ends with ALL_PASSED=True. Suites: home visibility, conversation tabs (35 checks), production-generated SQL (3 queries), footer count (9 checks), Host lifecycle (10 scenarios), and group navigation (6 scenarios plus stale-callback fault injection). Host mutations were run separately. This does not include the incompatible legacy lifecycle suite, Android compilation, or device acceptance.

## Additional sidebar overlay checks
- scripts/run_global_menu_sidebar_tests.cjs extracts the production hasVisibleSidebar method: nine JVM checks passed (NORMAL_EXIT=0).
- --mutate replaces the visibility check with isOpen: compilation succeeded and runtime assertion 5 failed during the closing-animation scenario (MUTATION_EXIT=1).
- Static checks require the sidebar gate in both the pre-draw guard and positioning path. These are not real Android rendering or full entry-restoration tests.
- The fresh unified seven-suite run completed: every suite exited 0 and unified1192-tests.log ends with ALL_PASSED=True, including the nine sidebar checks. The six-suite result above is historical. Android compilation and device acceptance remain outstanding.
- Log: /sdcard/Download/工具箱/glass-port-repair/sidebar-gate1192-tests.log.

## Count-only private-tab diagnostics and eight-suite rerun
- Manual tab selection opens an eight-second window with at most 24 diagnostic slots. Outside that window no cursor count is read by this diagnostic.
- Logs include only fixed stage names, tab kind enum, numeric counts and flags. No SQL, bind arguments, conversation identifiers, custom tab names, row contents or exception messages are added.
- Stages cover selection, refresh target count and argument availability, root predicate injection, constructor rewrite status, and legacy cursor/array counts. Cursor position and ownership are not changed, but reading count can force lazy query evaluation and must be assessed on device.
- Reset after unhook clears the diagnostic budget and deadline. These temporary probes do not fix the private-tab failure.
- scripts/run_tab_diagnostic_tests.cjs: 33 production-method checks passed, including timeout boundaries, 48-thread quota contention and logger failure isolation.
- Removing the quota decrement compiled successfully and failed runtime assertion 26; MUTATION_EXIT=1.
- Fresh unified run completed with all EIGHT suites EXIT=0 and ALL_PASSED=True, including the diagnostic suite. Earlier six/seven-suite results are historical.
- JVM extraction tests do not compile the complete Android hook or prove real query/adapter behavior. Android R8 build and six-item device acceptance remain required.

## Remaining delivery gates

- Establish private-tab failure with real host evidence without logging message contents.
- Review page-specific glass toggles and lifecycle restoration.
- Validate remaining regression outputs and Android compilation via the authorized R8 Actions workflow.
- Commit/push only to the user's origin when candidates are ready for a test build.
- Cover-install only for user 999 with the existing signature; read back version and installed users.
- Complete all six device acceptance items before declaring stable.
