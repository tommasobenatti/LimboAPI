# Changelog

## 1.1.27-MCExp-CTD439.1 — 2026-12-30

- Support Velocity-CTD 439/440 and Minecraft 26.4.1 (protocol 779) with Crumple compression.
- Retain the velocity-native path on CTD 410/411/428/429. Add Minecraft 26.4 (778) packet IDs, registries, tags and deferred login compression.
- Install player-list hooks after packet initialization. Preserve the backend profile when the login UUID is absent and retain the hat flag on UUID rewrites.
- Exercise the packaged plugin with a compressed 26.4.x login and world spawn. Check the latest CTD release weekly.
- Keep LimboReconnect 1.1.7-MCExp-CTD428.1 when upgrading from the MCExp 428.1 pair.

### Scoreboard reconfiguration

- Notify native CONFIG entry/ack events during limbo entry and backend handoff.
- Restore VSA/TAB sidebar packets after reconnect while preserving /sb choices.
- Guard asynchronous entry ownership, disconnects and premature acknowledgements.
- Add 12 lifecycle regressions and an optional actual VSA integration lane (3 tests).
- Verify CTD410/411 builds and record operator confirmation of the deployed sidebar fix.
- See docs/scoreboard-reconfiguration.tdd.md for RED/GREEN evidence and validation scope.

## 1.1.27-MCExp-CTD410.1 — 2026-10-24

- Bridge authenticated native server requests out of limbo without creating a second connection.
- Wait for CONFIG acknowledgement and preserve spawned state for legacy clients.
- Expose a default prepared-handler ownership query for scheduler retry recovery.
- Honor CTD cluster admission, fully-connected queue hooks and final login lock lifecycle.
- Close or cancel stale handoffs safely; protect login events and other plugins' replacement handlers.
- Prevent a delayed original CONFIG restore from overwriting the next native handoff.
- Initialize all mapping registries with Gson2.15 on CTD411; avoid Gson internal map classes.
- Verify 73 API regression tests and the paired native queue tests on CTD410 and411.


## 1.1.27-MCExp-CTD410 — 2026-10-24

- Adapt asynchronous registration and the CTD identity-lock lifecycle, forwarding type and legacy tablists.
- Preserve nLogin's original inbound connection and pre-login handlers across reloads.
- Forward resource-pack statuses in CONFIG/PLAY to Velocity for ForcePack.
- Finish failed event futures, preserve other plugins' kick decisions and clean early disconnects.
- Bound and release confirmation packets; make session disposal and scheduled tasks safe.
- Upgrade config.yml conservatively on startup/reload with strict validation, private backups and atomic replacement.
- Preserve translations, comments, unknown keys, edited/empty collections and concurrent administrator edits.
- Pin CI to the verified CTD artifact and publish CI jars/test reports without automatic external uploads.

Validation: 51 unit/regression tests; full Gradle build, Checkstyle, SpotBugs and licenses pass.
Paired compatibility smoke: CTD 410, ForcePack 1.3.75-SNAPSHOT, nLogin 2.0.18,
three offline protocol-765 logins, a 36-second CONFIG hold and two reloads per plugin.
See docs/MCEXP.md for scope, build instructions and remaining staging checks.
