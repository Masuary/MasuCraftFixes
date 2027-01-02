# MasuCraftFixes - Plan

## Completed

### Deduplicate fixes adopted by VH Accelerator 1.6.0 / 1.6.1 (2027-01-02, v1.10.15)
**Problem:** Following `HoYin1600p/VH-Accelerator#10`, VHA `1.6.0`/`1.6.1` adopted Building Gadgets async template save/dirty-read suppression, `VaultPlayerHistoricDataMessage$S2C` compressed wire-size capping, `StatCollector.triggerShareEvent` null-listener guard, zombie Rebirth/Vessel vault cleanup, `BlockableEventLoop.executeBlocking` shutdown deadlock fix, `ClientboundPlayerChargeMessage` / `ShellQuillsMessage` guards (+ `STRIKES` cap), `OffThreadDisconnectDeadlockMixin`, and `NaturalSpawner` empty-chunk skip. Running both Building Gadgets save/backup implementations together would overlap (`TemplateSave.getTemplate`, `save`, `.vha.bak` vs `_old`).
**Fix (owner decision: hard-remove duplicates now and require `vhaccelerator >= 1.6.1`):**
- Added mandatory `vhaccelerator` `[1.6.1,)` dependency (`ordering="AFTER"`, `side="SERVER"`) in `META-INF/mods.toml`, bumped `build.gradle` to `1.10.15`.
- Removed 10 duplicate mixins + 5 helpers + 7 tests via `git rm` (`BuildingGadgetsBackupReader`, `BuildingGadgetsTemplateWriter`, `BuildingGadgetsBackupReadMixin`, `BuildingGadgetsFlushWritesMixin`, `BuildingGadgetsSavedDataMixin`, `TemplateInfoMixin`, `TemplateSaveMixin`, `ClientboundPlayerChargeMessageMixin`, `ShellQuillsMessageMixin`, `ClientboundPacketGuard`, `ServerVaultsMixin`, `FinishedVaultCleanup`, `StatCollectorMixin`, `RoomShareGuard`, `VaultPlayerHistoricDataMessageMixin`, `HistoricDataPacketCap`, and their tests).
- Trimmed `NaturalSpawnerMixin` / `NaturalSpawnerOptimization` to drop the empty-chunk skip (`isChunkEmpty` / `SKIPPED_EMPTY_CHUNKS`), keeping the Overworld 3x3 air-band skip (`alexsmobs` `CREATURE` guard) and pre-biome `isSpawnPositionOk` check.
- Moved `ServerStopListener` onto `BuildingGadgetsTemplateTransfer` (registered in `MasuCraftFixes.java`), dropped removed counters/lines from `StatusCommand`, cleaned dead gates/constants from `MasuCraftFixesMixinPlugin`, and updated `MasuCraftFixesMixinPluginTest` (BG count `9 -> 4`).
- **Kept after Claude Opus 5.6 review caught 2 High regressions (`review-mcf-11015-opus-56.md`):**
  - `BlockableEventLoopMixin` + `StoppingExecuteHandOff` (+ test): VHA `1.6.1`'s `ShutdownSafeExecutor` only unblocks once `Server thread` reaches `TERMINATED`, so it does not prevent live-thread AB-BA shutdown deadlocks (e.g., LuckPerms `LPForgeBootstrap.onServerStopping` waiting 60s for workers blocked in `executeBlocking`). Our `HEAD` inject coexists cleanly with VHA's `@Redirect` on `CompletableFuture.join()`.
  - `ServerGamePacketListenerImplMixin` + `DisconnectHandOff` (+ test + `vaultHandlesOffThreadDisconnect()` gate): VHA `1.6.1`'s `OffThreadDisconnectDeadlockMixin` yields whenever `masucraftfixes` is loaded (`!f.masuCraftFixesLoaded`), while `the_vault` only added its own fix in `7297+`, leaving `7226`/`7227`/`7275`/`7285` unprotected without ours.
- Kept untouched: `DeadVaultRescue`/`PlayerListMixin`, `QuarkModuleOrder`/`ModuleLoaderMixin`, `refinedstorage.*` (VHA already yields automatically to `masucraftfixes`, and MCF preserves Spectator/invulnerable/forced-pose login rescue), `OpenVaultSnapshotCommandMixin`/`VaultSnapshotsMixin` (VHA only indexes `VaultSnapshots.get(UUID)`), BG `PacketRequestTemplateMixin`/`SplitPacketUpdateTemplateMixin`/`TemplateInfoAccessor`/`TimedDataSaveAccessor`/`BuildingGadgetsTemplateTransfer`/`PreEncodedTemplatePacket` (off-thread request compression + unicast replies), `NonFiniteHealthGuard` (`1.10.14`), and all MCF-only features.
- [x] `verifier` (`PASS`), `mod-bytecode-auditor` (`PASS`, 0 Critical/High/Medium, 3 Low optional tidy notes; verified zero collisions across 13 shared target classes with VHA `1.6.1`), and **Claude Opus 5.6** review (`review-mcf-11015-opus-56.md`: caught High 1 & High 2, both restored).
- [x] Rebuilt cleanly with JDK 17 (`-Xlint:all,-processing -Werror`, `0` warnings, `18` suites / `79` tests green): `build/libs/masucraftfixes-1.10.15.jar` (`145,496` B, SHA-256 `9ab4cec6b3ffbe87639bcbfc8509df18df67495053e616363e585f0a96524a3d`), `Get-JarInfo.ps1 -ExpectVersion 1.10.15` (`problems: []`), `Test-ModDependencies.ps1 -Build` (`PASS`, 7 CurseMaven coordinates, no local overrides), correction posted on `HoYin1600p/VH-Accelerator#10`.
- [x] Runtime smoke check on isolated local `VH-Remastered MAIN` testnet with `VH-Accelerator-1.6.1.jar` (`466b20d8...`) + `masucraftfixes-1.10.15.jar` (`9ab4cec6...`): booted cleanly in `93.6s` (`Done (6.429s)!`), VHA logged `MasuCraftFixes detected; disabling overlapping VH Accelerator fixes`, MCF logged `The Vault carries its own off-thread disconnect hand-off; ServerGamePacketListenerImplMixin is not applied` and `Skipped 105 recipes...`, `/masucraftfixes status` showed `MasuCraftFixes 1.10.15` cleanly with zero removed counters, `save-all flush` ran cleanly with VHA `Building Gadgets template save coordinator active (activated=true)`, clean shutdown (`All dimensions are saved`), `mc_logscan` (`masucraftfixes` and `vhaccelerator`): `hard=[] errors=[]` (only pre-existing `ForgeHooks/WP` version-differences line + VHA TOML migration). Previous testnet jars (`masucraftfixes-1.10.10.jar`, `VH-Accelerator-1.3.5.jar`) restored and all services stopped. (Wolds will need VHA `1.6.1+` before upgrading past `1.10.14`.)

### Non-finite health, absorption, damage, and heal guards (2027-01-02, v1.10.14)
**Problem:** On live Skyvault `OMNI`, `InceptionBear` entered post-vault recovery with `Health=NaN`, trapping him indefinitely (`LivingEntity.isAlive()` is `false` for `NaN`, blocking `ReturnReadinessGate` and Velocity fallback). Staff running `/kill` twice interacted with `GlassCannon` (`+25%` damage taken) to overflow `Float.MAX_VALUE` into `Infinity` (`Infinity - Infinity = NaN`), turning `AbsorptionAmount` into `NaN` as well.
**Fix:**
- Added thread-safe `health.NonFiniteHealthGuard` (`AtomicLong` counters + independent per-hook 10s warn throttles) and `mixin.LivingEntityMixin` (`setHealth`, `setAbsorptionAmount`) + `mixin.PlayerMixin` (`setAbsorptionAmount`, overriding without `super`).
- Sanitizes non-finite `setHealth` (preserving dead entities on `NaN`, never reviving `current <= 0.0F` when `!initialLoad`; falling back to `safeMax` on `initialLoad` or non-finite current HP; `-Infinity -> 0.0F`, `+Infinity -> safeMax`) and non-finite `setAbsorptionAmount` (`-> 0.0F`).
- Handles `LivingAttackEvent` (`HIGHEST`, cancels `NaN`/`-Infinity`), `LivingHurtEvent` (`LOWEST`, clamps `+Infinity` and non-`OUT_OF_WORLD`/non-`bypassMagic` damage above `Float.MAX_VALUE / 32.0F` only when `MobEffects.DAMAGE_RESISTANCE` is active so `getDamageAfterMagicAbsorb`'s `f * 20` cannot overflow into `+Infinity` / Resistance `NaN` while plain `/kill` stays at `Float.MAX_VALUE` above vanilla's `3.4028235E37F` stat guard), `LivingDamageEvent` (`LOWEST`, `+Infinity -> Float.MAX_VALUE`, cancels `NaN`/`-Infinity`), and `LivingHealEvent` (`LOWEST`, null-safe entity check, `+Infinity -> safeMax`, cancels `NaN`/`-Infinity`).
- Added status line in `/masucraftfixes status`, registered listener in `MasuCraftFixes.java`, updated `mods.toml`, and added `NonFiniteHealthGuardTest`.
- [x] `mod-bytecode-auditor` (`PASS`, Medium #1 + Low #2, #3, #4 applied), `verifier` (`PASS`), and **Claude Opus 5.6** (`PASS_WITH_ADVISORIES`, caught **M1**: `/kill`'s `OUT_OF_WORLD` has `isBypassMagic()==false`, so clamping below `3.4028235E37F` maxed `minecraft:damage_taken`; fixed via `isScaledByResistance(...)` + **L1** log wording).
- [x] Final clean JDK 17 build (`0` warnings, `-Werror`), JUnit 5 tests green: `build/libs/masucraftfixes-1.10.14.jar` (`186,332` B, SHA-256 `1b4d30a246d3d38c0cf7e07e16470e7f4f974b3f6f7b06cd4e91ecc582e57829`). Refmap SRG verified (`LivingEntity;m_21153_(F)V`, `LivingEntity;m_7911_(F)V`, `Player;m_7911_(F)V`), `Get-JarInfo.ps1` (`problems: []`), `Test-ModDependencies.ps1` (`PASS`).
- [x] Local `VH-Remastered MAIN` testnet boot verified (`Done (6.281s)!`, `masucraftfixes status` logged `MasuCraftFixes 1.10.14` + `Non-finite guards blocked since start: health=0 absorption=0 damage=0 heal=0`, `mc_logscan` `hard=[] errors=[] warns=[]`), cleanly shut down and restored to `1.10.10`.
- [x] Option A approved by owner: commit/push and stage across all 5 live Skyvault backends for the next scheduled restart.

### Building Gadgets async template save and off-thread template transfer (2026-12-31, v1.10.13)
**Problem:** A 10-capture Spark study on live Skyvault `MAIN` (`16:13 - 17:00 CET`, 10/10 autosaves) showed `saveEverything` stalling for `2,680 - 3,236 ms` (median `3,076 ms`) every 5 minutes, dominated by Building Gadgets `buildinggadgets_template_save.dat` (`31.86 MB` raw NBT / `6.47 MB` gzipped, `49,873` entries): `~1,450 - 1,730 ms` on 10/10 saves because `TimedDataSave.get` / `TemplateSave.getTemplate` unconditionally marked dirty and bumped timestamps on every read and `TemplateInfo.write()` re-normalized every template on every save. `PacketRequestTemplate` also gzipped synchronously on `Server thread` (`72 - 220 ms` in 5/10 windows) and broadcast responses to `PacketDistributor.ALL`.
**Fix:**
- Added CurseMaven `building_gadgets_file=4412996` (`compileOnly`) and optional `buildinggadgets` dep `[3.13.2-build.21+mc1.18.2]` (`side="SERVER"`) in `mods.toml`.
- Added 4 helpers under `com.masuary.masucraftfixes.buildinggadgets` (`PreEncodedTemplatePacket`, `BuildingGadgetsBackupReader`, `BuildingGadgetsTemplateWriter`, `BuildingGadgetsTemplateTransfer`) and 9 mixins under `mixin.buildinggadgets` gated on mod load + 5 target class files (`TimedDataSaveAccessor`, `TemplateInfoAccessor`, `TemplateInfoMixin`, `TemplateSaveMixin`, `BuildingGadgetsSavedDataMixin`, `BuildingGadgetsFlushWritesMixin` at `priority = 1100`, `BuildingGadgetsBackupReadMixin`, `SplitPacketUpdateTemplateMixin`, `PacketRequestTemplateMixin`).
- Wired `BuildingGadgetsTemplateWriter.ServerStopListener` in `MasuCraftFixes.java` and status lines in `StatusCommand.java`.
- Fixed off-thread `SavedData.setDirty()` before testnet QA (dirty-marking runs strictly on the server thread in `save()` and failed sync fallbacks in `flush()`), pinned `BuildingGadgetsFlushWritesMixin` to `priority = 1100` to run after Vault Integrations' default-1000 `RETURN` inject, clarified the BG 3.13.2 NBT copy-free comment, and added `clearGeneration` + worker-side cache re-check in `BuildingGadgetsTemplateTransfer`.
- [x] Unit tests (`BuildingGadgetsTemplateWriterTest`, `BuildingGadgetsTemplateTransferTest`, `MasuCraftFixesMixinPluginTest`), clean JDK 17 build (`-Xlint:all,-processing -Werror`, zero warnings), `Get-JarInfo.ps1` (`problems: []`), `Test-ModDependencies.ps1` (`PASS`), `mixin-overlap` (zero conflicts).
- [x] Local `VH-Remastered MAIN` testnet QA with live `MAIN`'s real `6,473,308` B (31.86 MB raw NBT, 49,873 entries) `buildinggadgets_template_save.dat`: clean boot skipped saves (`skippedClean=4`), corrupt primary + valid `_old` triggered 1 backup-fallback WARN (`~613 ms`), first dirty `/save-all` wrote `6,473,308` B (`gzip -t: PASS`, `_old` swapped, no `_new`, `lastSerialize=543.99ms`, `lastWrite=1429.22ms` off-thread, `lastSize=6.17MiB`), second clean `/save-all` skipped BG (`skippedClean=3`, total `/save-all` `257 ms`), clean shutdown (`All dimensions are saved`), testnet restored to `1.10.10`.
- [x] Independent `verifier` (`PASS`), `mod-bytecode-auditor` (`PASS`: 0 Critical, 0 High, 2 Medium addressed, 6 Low noted), and **Claude Opus 5.6** cross-family review (`PASS`: 0 Critical, 0 High, 4 Medium, 7 Low; `review-mcf-11013-opus-56.md`).
- [x] Opus 5.6 hardening applied: **M1** (identity-checked in-flight map + server-thread current-template re-check in `onReady` to prevent stale/reordered replies), **M2** (quarantine unreadable primary/prior files to unique `.broken-<stamp>[-N]` immediately on fallback load, accept `_new` as last fallback, and `FileChannel.force(true)` fsync before `Util.safeReplaceFile`), **M3** (per-player in-flight cap `8` below global `32`), **M4** (non-creating lookup via `TimedDataSaveAccessor`, replying with shared empty `Template` without dirtying/inserting unknown UUIDs), **L1** (`Throwable` catch + rethrow `Error` in writer `runLoop`), **L2** (keep waiting on interrupt in `flush()`, log WARN, restore flag), **L3** (compare `ServerGamePacketListenerImpl` connection instead of `ServerPlayer` across respawn). Added `BuildingGadgetsBackupReaderTest` and writer/transfer hardening tests.
- [x] Re-verified M2 live on local `VH-Remastered MAIN` testnet (`311fbe41...`, real `6,473,308` B `_old` + corrupt 12 B primary): corrupt primary moved immediately to `buildinggadgets_template_save.dat.broken-20261231-200147` on load; first dirty `/save-all` reported `queued=1 coalesced=0 completed=1 failed=0 syncFallback=0 skippedClean=1 lastSerialize=518.58ms lastWrite=1652.12ms lastSize=6.17MiB`; both `buildinggadgets_template_save.dat` and `_old` remained `6,473,308` B (`gzip -t: PASS`); second clean `/save-all` skipped BG (`skippedClean=3`, total `265 ms`).

### Vault History `EncoderException` compressed wire-size budget (2026-12-31, v1.10.12)
**Problem:** On live Skyvault `MAIN` (`BulTan81`, `InceptionBear`), pressing `H` (`VaultPlayerHistoricDataMessage$S2C.encode`) filled up to `the_vault`'s hardcoded `8,388,608` B uncompressed limit, which zlib-compressed to `2.19-2.32 MB` and exceeded Netty/Velocity's 3-byte VarInt frame cap (`2,097,151` B), kicking players before Vault History could open.
**Fix:**
- Added `vault.HistoricDataPacketCap` + `mixin.VaultPlayerHistoricDataMessageMixin` (injects `AFTER` `Career.encode`, cancellable, `@Final @Shadow snapshots`, gated on `$S2C` + `$Career`, verified byte-identical in Skyvault `7307` and Wolds `7227`).
- Enforces `8,300,000` B uncompressed and `1,900,000` B zlib-compressed wire limits (counts `buffer.writerIndex() + 28` overhead, uses `long` arithmetic, skips `Deflater` below `1,850,000` B, reuses fixed 16 KiB encode/deflate scratch buffers, tracks accepted compressed size separately, `deflater.end()` in `finally`); trimmed-packet counter in `/masucraftfixes status`.
- [x] `./gradlew --parallel --max-workers=8 clean build` (JDK 17, 0 warnings, `-Werror`, `20` suites / `84` tests green).
- [x] Cross-family audits (`mod-bytecode-auditor` + `Ultra Claude Opus 5.5`): 0 Critical, 0 High; applied scratch-buffer reuse, `long` arithmetic, accepted compressed size tracking, header overhead, and `@Final` shadow polish.
- [x] Live QA on isolated `VH-Remastered MAIN` testnet + `4.0.4-qa` client (prior build `45510b2e...`): booted `Done (6.636s)!`, `VaultPlayerHistoricDataMessageMixin` applied cleanly, `H` opened `StatisticsElementContainerScreen` with zero kicks/errors, `masucraftfixes status` reported `1.10.12` and `trimmed=0`.

### Indexed `/the_vault open_snapshot` lookups and `collectAll` diagnostic (2026-12-31, v1.10.11)
**Problem:** On live Skyvault `MAIN` (`9,981` manifest entries, `9,978` files / `318.2 MB`), `the_vault`'s `OpenVaultSnapshotCommand` (`permissionLevel = 0`, runnable by any player) called `VaultSnapshots.getAll()` -> `collectAll()` synchronously on `Server thread` for both `open` (every `<player> [Vault]` chat link click) and `list`, causing `27-36s` full server freezes and `+4.3 GB / 15s` heap spikes.
**Fix:**
- Added `vault.VaultSnapshotIndex` duck interface (UUID/long/Set/List only, zero `SnapshotReference` leak for Wolds `7227` where `SnapshotReference` is package-private), `vault.VaultSnapshotLookup` (indexed lookup helpers, counters in `/masucraftfixes status`, legacy zero-timestamp fallback via `PlayerVaultHistoryData`, partial-history counting notice, warn-once-per-caller `StackWalker` diagnostic on `collectAll()` when `references.size() >= 100`), `mixin.VaultSnapshotsMixin` (null-guarded non-cancelling HEAD on `collectAll` + `VaultSnapshotIndex` impl using plain `for` loops), and `mixin.OpenVaultSnapshotCommandMixin` (`open` and `list` HEAD cancellable).
- Gated both mixins in `MasuCraftFixesMixinPlugin` on `VaultSnapshots$SnapshotReference.class`, `PlayerVaultHistoryData.class`, and `OpenVaultSnapshotCommand.class`.
- Verified `SnapshotReference` appears only in `VaultSnapshotsMixin` (and string literal in plugin); all descriptors verified identical in both Skyvault `7307` and Wolds `7227`.
- [x] `./gradlew --parallel --max-workers=8 clean build` (JDK 17, 0 warnings, `-Werror`, `19` suites / `77` tests green): `build/libs/masucraftfixes-1.10.11.jar` (`128,206` B, SHA-256 `aa06f48961356fea66cb5b917300a337b564fca01b850af8fc082be80c83945e`).
- [x] Live QA on isolated `VH-Remastered MAIN` testnet + `4.0.4-qa` client (prior build `096329d2...`, before warn-once-per-caller/null-guard/counting-notice/class-gate polish): booted `Done (6.889s)!`, `mc_logscan` `hard=0 errors=0 warns=0`; `debug.log` confirmed `VaultSnapshotsMixin` composed cleanly alongside `masuvaultrouter` and `vhdataexporter`; `/the_vault open_snapshot list Nalthorik` returned 31 clickable timestamps instantly; `/the_vault open_snapshot open 1798539339 Nalthorik` opened `VaultEndScreen`; `/masucraftfixes status` reported `open=1, list=2, full collectAll scans=0`.

### Allow vault spectators to keep flight in VaultFlightRule (2026-12-28, v1.10.10)
**Problem:** `VaultFlightRule` stripped FTB `/fly` / flight from non-op players inside vault dimensions without exempting players in `GameType.SPECTATOR` (needed for cross-server VH3 Spectator Terminal).
**Fix:**
- Added `player.isSpectator()` guard via `VaultFlightRule.shouldDisableFlight(isVaultWorld, isSpectator, isOperator)`.
- Added `VaultFlightRuleTest`, bumped `build.gradle` `1.10.9 -> 1.10.10`.
- [x] `./gradlew --parallel --max-workers=8 build` (JDK 17, 0 warnings, 18 suites / 69 tests pass): `build/libs/masucraftfixes-1.10.10.jar` (`117,522` B, SHA-256 `f8943e6f38660ce94e1bdde9cf6cbbd396fbe2167009736fb98b1c2610179646`); removed redundant `player.hasPermissions(4)` check during `/mod-code-audit` cleanup (`8.0/10` overall). Deep Audit Pass 1 & Pass 2: `0` defects.
- [x] Live 2-client `VH-Remastered` testnet QA (`MAIN` + `VOID`, Pass 1 + Pass 2 re-verification): non-op `CrowleyEU` stayed in `SPECTATOR` inside `VOID` vault without being grounded or kicked; zero errors/warnings from `masucraftfixes` in `MAIN`/`VOID` logs.

### Prevent StatCollector.triggerShareEvent NPE for exited co-op runners (2026-12-27, v1.10.9)
**Problem:** On Skyvault `OMNI` (2026-12-27, 163+ NPEs in Docker/Pterodactyl stderr), `StatCollector.triggerShareEvent` (`the_vault-1.18.2-22.0.4-remastered.7307.jar`, line 749) calls `vault.get(Vault.LISTENERS).get(playerId).getPlayer()` without checking whether `Listeners.get(playerId)` is `null`. When a co-op runner leaves a vault early while teammates continue, they are removed from `Vault.LISTENERS` while their `StatCollector` remains in `Vault.STATS`. Every new room discovered by remaining runners hits the exited member in `shareDiscoveredRoom` -> `triggerShareEvent`, throwing an NPE that aborts the `party.getMembers()` loop and skips `shareDiscoveredTunnel` for that tick. The identical non-lambda signature exists across all 5 supported `the_vault` builds (`7227`, `7226`, `7275`, `7285`, `7307`).
**Fix:**
- `vault.RoomShareGuard` + `mixin.StatCollectorMixin` (`@Mixin(value = StatCollector.class, remap = false)`, `@Inject(method = "triggerShareEvent", at = @At("HEAD"), cancellable = true)`): skips `triggerShareEvent` when `vault`, `playerId`, `Vault.LISTENERS`, or `listeners.get(playerId)` is `null`, leaving `ROOMS_DISCOVERED` / `DETAILED_ROOMS_DISCOVERED` intact and preventing the loop abort for remaining teammates. Thread-safe `AtomicLong` counter reported in `/masucraftfixes status`.
- [x] `RoomShareGuard`, `StatCollectorMixin`, `mixins.masucraftfixes.json`, `StatusCommand`, `RoomShareGuardTest`, `MasuCraftFixesMixinPluginTest`, `build.gradle` (`1.10.9`), `META-INF/mods.toml`, `CLAUDE.md`
- [x] 3-lens `/deep-audit` + `mod-code-audit` metrics (read-only Lenses 1, 2, 3): 0 Critical/High, 1 Medium (`RoomShareGuardTest` tested booleans instead of non-null lookup seam), 3 Low (`SKIPPED_MISSING_LISTENERS` reset hook for tests, `StatusCommand` label omitting PvP vaults, minor `CLAUDE.md` compatibility note drift; plus Low upstream-matching note that `shareDiscoveredRoom`/`shareDiscoveredTunnel` still update exited players' `StatCollector` for snapshots/VHArmory). Applied fixes (lookup seam + `resetCountersForTests()` + 5-case `RoomShareGuardTest`, `"Room share events skipped for exited players since start: "` label, `CLAUDE.md` updates).
- [x] `./gradlew --parallel --max-workers=8 clean build` (JDK 17, 13 s, 0 warnings, `-Werror`, all tests pass): `build/libs/masucraftfixes-1.10.9.jar` (`117,393` B, SHA-256 `c042c7ece1a2c920d286feedb486c0cc6f27cac64417f239467bfb3ea0777f00`). `Get-JarInfo.ps1 -ExpectVersion 1.10.9` reported `problems: []`; `Measure-ModCode.ps1` reported `Cycles: none`; `Find-UnusedMembers.ps1` reported 0 unused members in `RoomShareGuard`/`StatCollectorMixin`; `javap -p -s` confirmed identical `triggerShareEvent` signature on all 5 supported `the_vault` builds (`7226`, `7227`, `7275`, `7285`, `7307`).
- [x] 2-player co-op live runtime A/B test on local `VH-Remastered` (`MAIN` + `VOID`, `Masuary` + `CrowleyEU` in same party with `vaultPartyMapSharing=true`, leaving `4.0.4-qa` untouched):
  - **Base `1.10.8` (`VOID` Elixir Vault `d3780da8`):** kicked `CrowleyEU` early (`the_vault vault kick CrowleyEU false`), teleported `Masuary` onto 5 room grid centers (`(0,94)`, `(94,94)`, `(-94,94)`, `(94,0)`, `(0,-94)`) -> **`5` `StatCollector.triggerShareEvent(StatCollector.java:749)` `NullPointerException`s** in `VOID/stdout.log` (`base-1108-repro.log`).
  - **Fixed `1.10.9` (`VOID` Rune Boss Vault `3d720f77`):** `debug.log` confirmed `Mixing StatCollectorMixin from mixins.masucraftfixes.json into iskallia.vault.core.vault.stat.StatCollector`; kicked `CrowleyEU` early, teleported `Masuary` onto the same 5 room grid centers -> **`0` `NullPointerException`s** in `VOID/stdout.log` (`fixed-1109-verify.log`), `/masucraftfixes status` reported **`Room share events skipped for exited players since start: 5`**. Clean shutdown (`All dimensions are saved`), restored `masucraftfixes-1.10.8.jar` on `MAIN` and `VOID`.

### Prevent off-thread executeBlocking deadlock during server shutdown (2026-12-27, v1.10.8)
**Problem:** During the `2026-12-26 23:30 UTC` (`00:30 CET`) scheduled restart on `MAIN`, `LuckPerms-Forge-5.4.26.jar` blocked `Server thread` for 60 s waiting for its worker pool to terminate while `luckperms-worker-7` waited in `ForgeCommandListUpdater.sendUpdate` -> `ForgeSchedulerAdapter.sync()` -> `BlockableEventLoop.executeBlocking` (`m_18709_`) on `Server thread` (AB-BA deadlock). Pterodactyl's `seq=9 kill` (`offset=60s`) then SIGKILLed `MAIN` mid-`Saving worlds`, rolling back the world ~2.5 min while `PlayerDataSync` kept post-deposit inventories (costing `seren_cosmic` 70 cards).
**Fix (audit-hardened):**
- `network.StoppingExecuteHandOff` + `mixin.BlockableEventLoopMixin<R extends Runnable>` (`@Inject(method = "executeBlocking", at = @At("HEAD"), cancellable = true)`): on off-thread calls to a `MinecraftServer` (`!server.isSameThread()`, zero lambda allocation), returns `ENQUEUE` while `!server.isRunning() && !server.isStopped()` (directly calling `@Shadow tell(wrapRunnable(runnable))` so a concurrent flip of `stopped = true` never falls through to `BlockableEventLoop.execute`'s synchronous off-thread fallback) and `DROP` when `server.isStopped()` (covering both `stopServer()`/`handleServerStopped()` and crash-path shutdown where `isRunning()` stays `true`). Fails fast on `null` runnable and logs one `WARN` per server per phase (subsequent calls at `DEBUG`) using `WeakHashMap`. Keeps `update-client-command-list = true` untouched.
- [x] `StoppingExecuteHandOff`, `BlockableEventLoopMixin`, `mixins.masucraftfixes.json`, `StoppingExecuteHandOffTest`, `MasuCraftFixesMixinPluginTest`, `META-INF/mods.toml`, `CLAUDE.md`
- [x] `./gradlew --parallel --max-workers=8 clean build` (JDK 17, 24 s, 0 warnings, `-Werror`, all tests pass): `build/libs/masucraftfixes-1.10.8.jar` (`114,894` B, SHA-256 `aca4ebb335339f4425d0aa12615e8491a03653a619b0e3f33672fe04d3d043df`). Bytecode/refmap verified: `m_18709_`, `m_18695_`, `m_130010_`, `m_129918_`, `m_6681_`, `m_6937_`, zero lambda allocations.
- [x] Local `VH-Remastered MAIN` QA (`aca4ebb3...`): booted `Done (7.419s)!`, `/masucraftfixes status` reported `MasuCraftFixes 1.10.8` clean, `mc_logscan.py --mod masucraftfixes` returned `hard=0 errors=0 warns=0` both at boot and after clean shutdown (`All dimensions are saved`, all services `stopped`).
- [x] Committed, pushed, and re-staged hardened `masucraftfixes-1.10.8.jar` (`114,894` B, SHA-256 `aca4ebb3...`, verified beside `1.10.7`, no restart) on all 5 Skyvault backends (`MAIN`, `VOID`, `OMNI`, `AURA`, `RIFT`) for `06:30 CET` restart.

### NaturalSpawner empty-chunk, empty-air-band, and placement-order optimization (2026-12-27, v1.10.8)
**Problem:** On Skyvault `MAIN` at 16 players (`40,626` overworld chunk holders, `view-distance=10`, `simulation-distance=10`), `NaturalSpawner.spawnForChunk` (`m_47029_`) took `18.7%` of the server thread (`profile-2026-12-26_18.39.07.sparkprofile`). Vanilla still iterates all 7 mob categories on fully empty skyblock chunks, picks random Y values in the empty void beneath floating islands, and runs two expensive `BiomeManager.getNoiseBiome` + `StructureFeatureManager` lookups (`10.2%`) before checking `isSpawnPositionOk`.
**Fix (audit-hardened, `priority = 1100`, 3 composing `@Inject`s, zero `@Redirect`/`@Shadow`):**
- `spawning.NaturalSpawnerOptimization` + `NaturalSpawnerMixin`:
  1. `spawnForChunk` HEAD: cancel immediately when every non-null `LevelChunkSection` has `hasOnlyAir()`.
  2. `spawnCategoryForPosition` HEAD: cancel in `Level.OVERWORLD` (excluding `MobCategory.CREATURE` when `alexsmobs` is loaded so `alexsmobs:sunbird` mid-air spawns stay intact on Wolds) when the `y` and `y - 1` sections are all air across the origin chunk and its already-loaded `3x3` neighbors via strictly non-blocking `ServerChunkCache.getChunkNow` (no `managedBlock` stalls, no `k1` pack-size truncation on platform edges).
  3. `isValidSpawnPostitionForType` `@Inject` before `canSpawnMobAt`: check `NaturalSpawner.isSpawnPositionOk` first and return `false` before expensive biome/structure lookups.
- Counters reported in `/masucraftfixes status` (`emptyChunks`, `emptyOverworldAirBands`, `preBiomePlacement`). Compatible with both Botania's `MixinNaturalSpawner` (targets `addFreshEntityWithPassengers` and `isValidPositionForMob`) and WoldsVaults' `MixinNaturalSpawner` (`priority = 1100` lets Wolds' O(1) `gameTime % 20L` HEAD throttle run first).
- [x] `NaturalSpawnerOptimization`, `NaturalSpawnerMixin`, `StatusCommand`, `mixins.masucraftfixes.json`, `NaturalSpawnerOptimizationTest`, `MasuCraftFixesMixinPluginTest`, `META-INF/mods.toml`, `build.gradle` (`1.10.8`), `CLAUDE.md`
- [x] `./gradlew --parallel --max-workers=8 clean build` (JDK 17, 14s, 0 warnings, `-Werror`, all tests pass), `masucraftfixes-1.10.8.jar` (`113,347` B, SHA-256 `bc0a73c6f4edb8f86f1f66c609b0ec4ca8e2e1d4e80e5c15e1e0b300d9760560`), exact 4 SRG targets in `mixins.masucraftfixes.refmap.json` (`m_47029_`, `m_47038_`, `m_46995_`, `m_47003_`, no `m_47024_` redirect), zero dead helpers.
- [x] Post-audit live QA on local `VH-Remastered` `MAIN` + `4.0.4-qa` client (`/mnt/data/AI/work/masucraftfixes-naturalspawner-2026-12-27/`): booted `Done (9.567s)!`; `mc_logscan.py --mod masucraftfixes` returned `hard=0 errors=0 warns=0` at boot and after clean shutdown (`All dimensions are saved`); skip counters climbed (`emptyChunks=5640 -> 94325 -> 195525 -> 375925 -> 436725`, `emptyOverworldAirBands=0 -> 41 -> 2961 -> 8023 -> 9781`, `preBiomePlacement=0 -> 0 -> 1221 -> 3562 -> 4207`); dark `16x16` cobblestone pad at `2528..2543, 120, 2492..2507` (normal difficulty, midnight) spawned `2x Creeper` and `1x Enderman` naturally (`Test passed, count: 3`). Earlier pre-audit pass (`e9bee145...`) recorded `NaturalSpawner.m_47029_` at `0.3%` wall clock on 1 player / 13,306 chunks (`profile-2026-12-27_00.53.22.sparkprofile`).
- [x] Committed & pushed as `b8f2821` on `origin/main` and staged on all 5 live Skyvault backends (`MAIN`, `VOID`, `OMNI`, `AURA`, `RIFT`) for `06:30 CET` restart.

### Prevent zombie finished Vessel/Rebirth vaults and reset rescued Spectator state (2026-12-26, v1.10.7)
**Problem:** When a Vessel Fight (`RebirthObjective`) ended on `VOID` while a co-op teammate (`TheRealYoda`) was offline, `sendRunnerHome` skipped the offline runner (leaving them in `Vault.LISTENERS`, so `ClassicListenersLogic` never called `world.markForDeletion()` or `vault.releaseServer()`), yet `tickTrialEndTeleport` still unconditionally set `Vault.FINISHED`. `ServerVaults.onServerTick` removed the finished vault without releasing its listeners or marking its `VirtualWorld` for deletion, so the zombie `Vault` kept ticking on `CommonEvents.SERVER_TICK` and `ArenaEntry.pullRunnersIn` kept yanking the player back into dead `vault_173cde58` every 40 ticks (even after `DeadVaultRescue`, `/tp`, entering a new vault, or `/the_vault vault kick`). `DeadVaultRescue` also left rescued players in `GameType.SPECTATOR` / invulnerable / forced pose.
**Fix:**
- `FinishedVaultCleanup` + `ServerVaultsMixin` (`@Inject(method = "removeVault", at = @At("TAIL"))`): whenever a `Vault.FINISHED` vault is removed from `ServerVaults`, calls `vault.releaseServer()` (idempotent) and marks any unreleased `VirtualWorld` for deletion with one INFO log and counter in `/masucraftfixes status`.
- `DeadVaultRescue.onPlayerLoggedIn`: resets non-op rescued players from Spectator to Survival, clears non-op/non-creative invulnerability, and clears forced pose (`setForcedPose(null)`).
- [x] `FinishedVaultCleanup`, `ServerVaultsMixin`, `DeadVaultRescue`, `StatusCommand`, `mixins.masucraftfixes.json`, `FinishedVaultCleanupTest`, `MasuCraftFixesMixinPluginTest`, `build.gradle` (`1.10.7`), `CLAUDE.md`
- [x] Build + unit test verification against VH 7307 (Skyvault, `clean build`, 0 warnings, all tests green; `FinishedVaultCleanup`/`ServerVaultsMixin`/`DeadVaultRescue` signatures verified against VH 7227 too via `javap`, while the 7307-only packet guard mixins fail `compileJava` on 7227 as before) and local `VH-Remastered` `VOID` testnet boot verification (`1.10.6 -> 1.10.7`, 0 WARN/ERROR, `/masucraftfixes status` verified). Ready to stage for `18:30 CET` restart after owner approval.

### Broadcast Greed Drip tier upgrades across servers without global unlock spam (2026-12-13, v1.10.4)
**Problem:** In `the_vault-1.18.2-22.0.3-remastered.7285.jar`, `DripSpark.announceInChat` calls `UnlockAnnouncer.announceNow`, which checks gamerule `vaultAnnounceUnlocks` (`false` on Skyvault backends). When `false`, `UnlockAnnouncer.send` whispers only the triggering player via `ServerPlayer.sendMessage` instead of `MiscUtils.broadcast` (`PlayerList.broadcastMessage`), so neither other local players nor `MasuCraft-Forge-ProxyMod`'s `SystemBroadcastMixin` see Drip raises. Turning `vaultAnnounceUnlocks` to `true` would also broadcast single transmog/modifier/alchemy/trinket discoveries globally.
**Fix:** `DripSparkMixin` (`@Mixin(value = DripSpark.class, remap = false)`) redirects `UnlockAnnouncer.announceNow` in `DripSpark.announceInChat` to `MiscUtils.broadcast(message)` (keeping `GreedDripConfig.getBroadcastFromLevel()` and leaving `vaultAnnounceUnlocks = false`). Gated in `MasuCraftFixesMixinPlugin` on `iskallia/vault/gear/drip/DripSpark.class` so Wolds (`3.22.1.7227`) and older VH builds skip it cleanly.
- [x] `DripSparkMixin`, `MasuCraftFixesMixinPlugin`, `mixins.masucraftfixes.json`, `MasuCraftFixesMixinPluginTest.dripSparkGateNamesTheRegisteredDripSparkMixin`, `build.gradle` (`1.10.4`), `CLAUDE.md`
- [x] `./gradlew --parallel --max-workers=8 clean build` (JDK 17, 0 warnings, `-Werror`), producing `build/libs/masucraftfixes-1.10.4.jar`

### Skip RS reconnects for non-capability add-on nodes (2026-12-06, v1.10.1)
**Problem:** On Skyvault MAIN, `vaultintegrations-1.18.2-1.0.22` `AltarConduitNode` manually inserts itself into its linked Refined Storage network's `entries` without exposing `NETWORK_NODE_PROXY_CAPABILITY` on `AltarConduitBlockEntity`, and its `onDisconnected` removes the node without destroying its standalone AE2 `IManagedGridNode` (`appeng.me.Grid`). When an RS cable sits directly adjacent to an Altar Conduit, each recreation of `AltarConduitNode` arrived with `masucraftfixes$loadedLastTick = false` and `getNetwork() == null`, so `RefinedStorageNodeTicking` scheduled `RefinedStorageReconnects` for `+20` ticks, which ran `NetworkNodeGraph.invalidate()`, disconnected and removed `AltarConduitNode` (leaking 1 live AE2 `Grid`), and restarted the cycle every 21 ticks (~3,200 leaked AE2 grids/hour; 73.7% Server thread in AE2 `TickHandler` / 8-10 TPS after 5 hours). Investigation and upstream bug report: `/mnt/data/AI/work/skyvault-island-tp-tps-2026-12-06/`.
**Fix:** `RefinedStorageNodeTicking.reconnectToNeighbourNetworks` checks `node.getNetwork() == null` and `NetworkUtils.getNodeFromBlockEntity(level.getBlockEntity(node.getPos())) == node` before passing `discoverableByGraph` to `NodeReconnect.networksToRebuild`. Nodes that RS's graph traversal cannot discover never schedule a graph rebuild. Permanent correctness guard -- does not need to be undone when Vault Integrations fixes `AltarConduitNode` upstream.
- [x] `NodeReconnect`, `RefinedStorageNodeTicking`, `NodeReconnectTest` updated; version bumped `1.10.0` -> `1.10.1`
- [x] `./gradlew clean build` (JDK 17, `-Werror`, 44 unit tests green), commit `33ed4f0`
- [x] Offline A/B test on the live 2026-12-06 `MAIN.tar.gz` snapshot (network-isolated via `unshare -r -n`, 60 s soak each, identical baseline 23 ERROR lines):
  - `1.9.3`: `masucraftfixes status` stuck at `1 reconnects pending` across both checks; `ae2_storage.dat` grew to `40` live grids (`nextId=34974`, 38 leaked grids in 60 s).
  - `1.10.1`: `masucraftfixes status` showed `0 reconnects pending` across both checks; `ae2_storage.dat` stayed at `2` live grids (`34912`, `34913`, `nextId=34936`, 0 leaked grids in 60 s).
- [x] Tagged `masucraftfixes-1.10.1`, pushed (`cbe0ce4`), deployed to `MAIN`, `EVENT`, `VOID`, `OMNI` (2026-12-06 03:06 CET; `1.9.3` moved to `mods-previous/` on all four; live `MAIN` `masucraftfixes status` confirmed `0 reconnects pending`, baseline 16 ERROR lines)

### One line for Skyvault and Wolds on 7227 (sir, 2026-12-01, v1.10.0; MasuCraft-CrossServer CONVERGENCE_PLAN D34)
Wolds moves to the standalone the_vault 3.22.1.7227 with its vh4 update; `masucraftfixes-wolds` dies there (`AngelExpertise.onTick` is gone) and 1.9.3 is refused (exact 7226 range). Sir chose `main` as the one line. Checks (work folder `/mnt/data/AI/work/crossserver-phase-f-2026-11-30/`): every VH class we target is byte-identical in 7226 and 7227; `mixin-overlap` of 1.9.3 against the Wolds-vh4 HUB pack (`mixin-overlap-wolds-hub.json`) finds one real clash, MasuCrates-Wolds 1.2.0's own Pickarang `@Redirect` of the same `getEntitiesOfClass` call (Skyvault's MasuCrates 1.4.1 has none), the rest are composing injects Skyvault already runs; Vault Integrations 1.0.16 (Wolds) has no RS chunk fix; FTB Essentials build 83 (Wolds) keeps `CheatCommands.fly(ServerPlayer)` and links cleanly; the Wolds backends still carry `rschunkfix-1.0.0` (refused next to us: drop it at the cutover).
- [x] `the_vault` `[1.18.2-3.22.1.7227],[1.18.2-22.0.1-remastered.7226]`, FTB Essentials `[1802.2.1-build.66],[1802.2.2-build.83]` (both checked with Maven `VersionRange`)
- [x] `PickarangMixin` skipped (one INFO) when the loaded MasuCrates jar carries `com/masuary/masucrates/mixin/PickarangMixin.class`
- [x] Wolds' CasinoCraft audit ported (`casinocraft`, `mixin.casinocraft`, gated on `casinocraft`, `[19.0]` optional dependency, default `require`); the audit now runs on the server thread (the Wolds line read block entities from the netty thread); reflection cached with one WARN per missing member
- [x] Not ported: the 6884-only `VaultChallengeTickGuard` (pinned to 6884, disarmed on 7227 anyway), `AngelExpertiseMixin` and the FTB `ServerPlayerMixin` (main's `AngelFlightMixin` and `VaultFlightRule` cover them), `EventHandler`'s player-limit tag (main's `PlayerLimitBypass`)
- [x] Known broken recipes not in the pack: one INFO count (ids at DEBUG) instead of a WARN with every id (Wolds ships another pack)
- [x] `./gradlew build` (JDK 17) 43 tests (37 before), `-Werror`
- [ ] Wolds-vh4 testnet boot on 7227 (HUB): mod loads, Pickarang INFO, CasinoCraft mixins apply, no new WARN/ERROR; VH-Remastered testnet on 7226: `PickarangMixin` applied, behaviour unchanged (CrossServer Phase F)
- [ ] Commit, tag `masucraftfixes-1.10.0`, push; Skyvault deploy with the CrossServer 5.0 deploy or earlier (sir's go); Wolds at the vh4 cutover with `rschunkfix` and `masucraftfixes-wolds` removed

### No server hang when a player is disconnected from a vault worker thread (sir, 2026-11-26, v1.9.3) - live on all four since 2026-11-26 21:17 CET
Found in the MAIN watchdog crash of 2026-11-26 14:29 (analysis: MasuCraft-CrossServer `PLAN.md` Phase 2.10.2; crash, logs and decompiled Neruina 2.1.2 / VH 7226 in `/mnt/data/AI/work/pds-vault-thread-grants-2026-11-26/`). VH ticks CONCURRENT vaults on worker threads while the server thread waits in `VirtualWorlds.tick`. Any exception in a player's tick inside a vault reaches Neruina 2.1.2's `TickHandler.handleTickingPlayer`, which calls `player.connection.disconnect(...)` on that worker; vanilla `ServerGamePacketListenerImpl.disconnect` ends with `server.executeBlocking(connection::handleDisconnection)`, so the worker joins a task the blocked server thread never runs, and the watchdog kills the server after 60 s. PDS 2.10.2 removed the trigger that crashed MAIN, but every other mod's player-tick exception in a vault still hangs a backend.
- Sir's choice: fix it here (not Neruina's `handle_ticking_players=false`, which would crash instead of hang)
**Fix:** `ServerGamePacketListenerImplMixin` `@Redirect`s the `executeBlocking` call in `disconnect` to `network.DisconnectHandOff`: on the server thread it calls `executeBlocking` as before (runs inline); off it, one WARN (player, thread) and `server.execute`, so the vault worker returns and the server thread handles the disconnection between ticks. Vanilla's packet send and `setReadOnly` stay untouched. No mod in the 185-jar MAIN set targets `disconnect` or `executeBlocking` (refmap scan), so the redirect cannot collide. Netty-thread callers (keepalive id mismatch) also stop blocking; at shutdown `execute` runs inline like vanilla's `submitAsync`.
- [x] Mixin + `DisconnectHandOff` + `DisconnectHandOffTest` (a real `BlockableEventLoop` whose thread waits for a worker that disconnects: the worker returns, the handling runs once on the server thread; server-thread calls run before returning, nothing queued); `src/test/resources/log4j2-test.xml` (tests no longer write `logs/` into the project); `./gradlew clean build` 37 tests green, `-Werror`; release jar `masucraftfixes-1.9.3.jar` b731e83e8c416eca75b8bf460030e9fde85b00f57d98701ac8af0757363957e7 (copy in the work folder `release/`; differs from the testnet-tested b03ceb90... only in `mods.toml` description and manifest, `jar-compare`)
- [x] Testnet repro (MAIN+VOID 4.0.1.1, CrowleyEU in CONCURRENT vault `vault_e78397c5`, test-only `masuqa-tickthrow` mixin throwing from `ServerPlayer.tick`, VOID watchdog at the live 60 s): base 1.9.2 hung exactly like live (server thread in `VirtualWorlds.tick` -> `IntLatch.waitUntil`, vault thread in `disconnect` -> `executeBlocking` join from Neruina `handleTickingPlayer`) and the watchdog killed VOID after 60 s; 1.9.3 logged the WARN on the vault thread, the server thread handled the kick 1 ms later, ~20 TPS on, no thread in `executeBlocking`, player rejoined into the same vault; console `/kick` on MAIN unchanged (inline, no WARN). Evidence `/mnt/data/AI/work/masucraftfixes-offthread-disconnect-2026-11-26/qa/testnet-results.md`; testnet restored to 1.9.2 afterwards (1.9.3 + QA mod in `mods-aside-mcf-qa-2026-11-26/`)
- Sir's ship decisions (interview 2026-11-26): scratch worktree `base-src` removed (`git worktree remove`; the base jar can be rebuilt from tag `masucraftfixes-1.9.2`); upload beside 1.9.2 with no restart, so it loads at the next scheduled restart; the write key is the PDS 2.10.2 temp key (`panel-temp-pds2102-2026-11-26.env`), which sir revokes after the post-restart checks
- Learned: a `PlayerTickEvent` throw is not a vault-worker repro: in 1.18.2 the event fires from `ServerPlayer.doTick` (connection tick, server thread); only `ServerPlayer.tick()` runs on the vault worker
- [x] Commit c0e1043, tag `masucraftfixes-1.9.3`, pushed; `./gradlew clean build` (JDK 17) 37 tests green, rebuild differs from the release jar only in the MANIFEST `Implementation-Timestamp`, so the release jar b731e83e... shipped
- [x] Uploaded beside 1.9.2 on MAIN, EVENT, OMNI and VOID (2026-11-26 19:34 UTC, `deploy --uploads-only`, sir's go, size + SHA-256 verified; re-crawl shows 1.9.2 and 1.9.3 in each `mods/`). Package and log: `/mnt/data/AI/work/masucraftfixes-offthread-disconnect-2026-11-26/deploy/`
- [x] Sir moved the restart forward: "Run now" on the four Restart schedules at 20:44:38 CET (30 min of the usual warnings, kick 21:14:38); every latest.log shows FML `masucraftfixes (version 1.9.2 -> 1.9.3)`, `playerdatasync (version 2.10.1 -> 2.10.2)`, "Skipped 105", team sync active, 16 ERROR lines (baseline), Done 21:17:44-21:17:51 CET; 1.9.2 moved to every `mods-previous/` (verified), re-crawl shows only 1.9.3 in `mods/`, `our-mods.md` regenerated (9 expected changes applied, no problems). Logs: work folder `deploy/` (`boot-check.log`, `move-aside-run.jsonl`, `crawl-after-restart/`)
- [ ] Sir revokes the temp key `panel-temp-pds2102-2026-11-26.env`, then the file is deleted (his OK)

### Known broken pack recipes stay quiet (2026-11-25, v1.9.2) - done
**Problem:** every Skyvault backend logged 105 "Parsing error loading recipe" stack traces per boot (about 3,300
lines). All come from the VH Remastered 4.0.1 pack itself (the stock single-player pack logs the same 105): recipes
for items the pack's mod versions do not have (Create compat for a newer Regions Unexplored, Prismcraft 1.19+ woods,
Iron Generators `deleted_mod_element` and `appliedenergistics2:` sky stone, Twigs sea shell, Architects Palette,
PneumaticCraft biofuel). Sir: errors gone, no recipe fixes (what does not work in the base pack stays broken,
including the Sky Stone generator).
**Fix:** `recipes.KnownBrokenRecipeLogFilter`, a log4j filter on the `RecipeManager` logger, drops the parse error
event of the 105 ids in `masucraftfixes/known_broken_pack_recipes.txt`; the recipes still fail exactly as in the
pack. Steam Rails already `@Redirect`s that `Logger.error` call (priority 10000), so a redirect of ours fails the
boot (tried first, crashed). `RecipeManagerMixin` (TAIL of `apply`) logs one INFO count and WARNs when a listed
recipe loads now or is no longer shipped (re-check the list on every pack update).
**Verified:** offline boot of the 2026-11-24 MAIN panel copy: 105 -> 0 parse errors, latest.log 5,277 -> 1,985
lines, every other ERROR line identical to the 1.9.1 boot; `/reload` with an unlisted broken QA recipe still logged
its error while the 105 stayed hidden. Evidence `/mnt/data/AI/work/skyvault-recipe-errors-2026-11-25/`.
- [x] Filter, list, report mixin, unit tests; build and tests pass
- [x] Offline proof on the MAIN copy (boot + `/reload`)
- [x] Commit 5bcf550, tag `masucraftfixes-1.9.2`, pushed
- [x] Uploaded beside 1.9.1 on MAIN, EVENT, OMNI and VOID (2026-11-25 14:36 UTC, `deploy --uploads-only`, sir's go,
  SHA-256 verified); Forge loads 1.9.2 at the next scheduled restart (MAIN/VOID/OMNI ~18:30 CET, EVENT ~00:30 CET)
- [x] After those restarts: FML `masucraftfixes (version 1.9.1 -> 1.9.2)`, 0 parse errors and the "Skipped 105" line
  in each latest.log, then move 1.9.1 to `mods-previous/` (done 2026-11-25 16:03-16:10 UTC with the PDS 2.10.1 restarts;
  the 2026-11-26 crawl shows only 1.9.2 in `mods/` and 1.9.1 in `mods-previous/`, and every latest.log has "Skipped 105")

### Quark registry order (2026-11-24, v1.9.1) - done
**Problem:** Ambassador logged "Registry drift: EVENT differs from MAIN in 3 registries [block_entity_type, menu,
recipe_serializer]" on the live network. Quark 3.2-358 keeps its modules in a `HashMap<Class, QuarkModule>` (identity
hash, new every JVM run) and registers in that order; those three registries are not saved, so every backend boot
renumbered the Quark entries. With `bypass-registry-checks` a hopping client kept its first backend's ids: the wrong
menu for Crate/Backpack/Matrix Enchanting and lost block entity data for Quark blocks.
**Fix:** `ModuleLoaderMixin` redirects `ModuleFinder.getFoundModules()` in `ModuleLoader.findModules` to a copy
ordered by class name (`quark.QuarkModuleOrder`).
**Verified:** offline boots of the 2026-11-24 MAIN/EVENT panel backups with a registry dump mod. 1.9.0: MAIN vs EVENT
and MAIN vs MAIN differ (quark entries only); 1.9.1: all 37 synced registries identical across MAIN, EVENT and two MAIN
boots. Evidence `/mnt/data/AI/work/skyvault-registry-drift-2026-11-24/FINDINGS.md`.
- [x] Mixin, helper, unit test; build and tests pass
- [x] Offline proof on MAIN and EVENT copies
- [x] Live on MAIN, EVENT, OMNI and VOID (2026-11-24, under maintenance): a client that joined MAIN and switched to
  EVENT, VOID, OMNI and back got "Registries of X match MAIN" from Ambassador's debug mode on every switch

### Phase R2a: VH Remastered 4.0.1 (the_vault 7226, Vault Integrations 1.0.22) (2026-11-23, v1.9.0 unchanged)
**Problem:** `mods.toml` pinned the_vault to 7209, and VI 1.0.22's storage fix `refinedStorageNoForcedChunkLoads`
redirects the same `INetworkNode.update()` call in `NetworkListener.onLevelTick` as `NetworkListenerMixin` (both
configs require their injections: the boot fails). VI's group is a subset of our chunk fix (no carry-over, adoption or
late-load reconnects). Impact report: `/mnt/data/Projects/skyvault-update4-2026-11-20/10-diff-4.0.1/reports/our-mods-impact-4.0.1.md`.
**Decision (sir, 2026-11-23): option B.** Keep our RS code; every backend ships
`config/vaultintegrations/storage_fixes.json` with `refinedStorageNoForcedChunkLoads.enabled = false`; the other VI
storage fixes stay on. Rejected: A (retire our three duplicate mixins and rely on VI's: splits the behaviour across two
mods, a tick-gap guess for reconnects, two rebuilds per base load) and A-adaptive.
**Done:** pin `[1.18.2-22.0.1-remastered.7226]`, CurseMaven file 9761351 (SHA-256 equal to the pack jar);
`VaultIntegrationsChunkFixCheck` stops the boot from the mixin plugin with a message naming the file and key (6 tests).
Commit 1c715df. Independent Opus review: no critical or high findings; fixed in d732484 (version-guard wording,
side-neutral message, plugin wiring test). 21 tests, -Werror, curse-maven gate PASS, jar-api-compat 0 broken against
7226 and VI 1.0.22.
**Status:** done 2026-11-23. Jar SHA-256 1d65be5c... (same 1.9.0 file name as the never-deployed 7209 build). Testnet
4.0.1: fail-fast (VI key on: boot stops with our message), boot gate, B1, B2 (with online control), B3, B3/F1 after a
restart, F1 and adoption all PASS (`/mnt/data/AI/work/masucraftfixes-r2a-2026-11-23/qa/testnet-results.md`). Deploy:
the package ships `config/vaultintegrations/storage_fixes.json` on all four (Skyvault Update 4 RUNBOOK, row 10 R2a).
Open: Wolds (`masucraftfixes-wolds` + `rschunkfix`) only matters if that pack takes VI 1.0.22; ask sir first.

### Phase R review: fixes, retirements, RSChunkFix merge (2026-11-21, v1.9.0 unchanged)
Reviews: `/mnt/data/Projects/skyvault-update4-2026-11-20/9-mod-review/findings/10-masucraftfixes.md` and
`.../19-rschunkfix.md` (evidence, failure scenarios). Sir's decisions (interview 2026-11-21):
- **Retire the LuckPerms patron system:** "we only did this to use Iskall's patron rewards with LuckPerms; it is not
  fair". Remove `PatreonPerksHandler`, `LpGrantedModelsData`, `/donatordisplay`, `RewardMixin` + `RewardPermissions`,
  `IskalliaDevsMixin`, `Transmogs.md`. Review findings B2, B3, F1, F3, F4 are moot.
- **Retire the startup vault cleanup** (`AbandonedVaults`: marking vault-less worlds, deleting unregistered folders) and
  the `vaultCleanupQa` source set (B7: either part deletes every running vault if VH's registry fails to load). Keep the
  `PlayerListMixin` login rescue and match VH (F2): respawn point first, world spawn fallback, gold explanation message.
- **B1:** LuckPerms player-limit bypass through `DedicatedPlayerList.canBypassPlayerLimit`; post-login count, kick and
  the `ignores_player_limit` player tag removed.
- **B4:** vault flight rule moves from `ServerPlayer.tick` (VH worker threads) to a server-thread `PlayerTickEvent`.
- **B5:** command-block permission check after `PacketUtils.ensureRunningOnSameThread`, one shared body.
- **B6:** guard `AngelFlight.revoke` instead of cancelling the whole Angel tick.
- **F5:** `/masucraftfixes status` for staff.
- **RSChunkFix merged in** (fixed): saved and pending RS crafting tasks are never dropped while a controller chunk is
  unloaded; a network with an unloaded controller is offline (stock RS meaning) and owes a graph rebuild through RS's
  own 20-tick path; nodes in unloaded chunks do not tick at all (covers add-on nodes such as Vault Integrations' Altar
  Conduit); nodes whose chunk loads later reconnect (F1); RS pinned to 1.10.6. Applied only when Refined Storage is
  loaded. RSChunkFix repo archived (kept in place).
- **Cleanup:** all five stages (housekeeping, fail fast + shared helpers, package by feature, JUnit tests, clean-clone
  build via CurseMaven + pinned dependencies).
**Status:** done 2026-11-21. Commits 9c87e10 (retirements), 2dc8589 (package by feature, helpers, -Werror),
ff12c94 (B1, B4, B5, B6, F2), 6ec7978 (RSChunkFix merge), b688f5f (status command), 0b875dc (tests), a60787a
(CurseMaven + pinned mods.toml), 91c0c14 (independent-review fixes: adopt nodes of offline RS networks, cross-dimension
reconnects, rschunkfix guard, Angel guard), 45b7e62 (reconnect scheduler crash found on the testnet). 14 unit tests,
curse-maven-fix gate PASS. Testnet: `/mnt/data/AI/work/masucraftfixes-phaseR-2026-11-21/qa/testnet-results.md`
(base pass reproduced the RS task loss and the dropped graph change; every new check PASS except the Angel guard,
which was not run in game). Deploy notes: remove `rschunkfix-1.0.0.jar` from every backend (this mod refuses to start
next to it); the first boot of an existing world logs `Missing data pack mod:rschunkfix` once.
**Open, outside this mod:** vh-data-exporter 1.1.0 reflects `PlayerDataSyncMod.getTransferManager()`, which the review
01 PlayerDataSync cleanup removed, so live gear exports pause after every login. The Wolds servers also run
`rschunkfix-1.0.0.jar` with `masucraftfixes-wolds` (sibling repo, not touched).

### VH Remastered 4.0.0 (build 7209) for Skyvault Update 4 (2026-11-20, v1.9.0)
**Problem:** 7209 removed `AngelExpertise.onTick`; flight is now granted and revoked by the Forge handler
`iskallia.vault.world.AngelFlight.onPlayerTick(PlayerTickEvent)`. The required `AngelExpertiseMixin` fails to apply and
the server does not boot (`/mnt/data/Projects/skyvault-update4-2026-11-20/2-jar-diff/reports/our-mods-impact.md`).
**Plan:** retarget the mixin (renamed `AngelFlightMixin`) to `AngelFlight.onPlayerTick` (static, HEAD, cancellable, skip while FTB `/fly` is on);
compile against the 7209 jar in `deps/`; version 1.9.0 (7209 only). Deploy deletes the stale 1.8.0 jar too.
**Not in scope:** hooking `PatreonManager.getActiveTier` so LuckPerms patrons also get 7209's auras and looks.
**Status:** done. Committed 4447ef3 (2026-11-20); booted and checked in Skyvault Update 4 phase C (testnet). Refined in
phase R: the Angel guard now sits on `AngelFlight.revoke` (B6).

## Completed

### Running vaults are never closed (2026-11-06, v1.8.1)
Owner decision: the 7-day close of running vaults (`closeAbandonedVaults`, v1.8.0) is removed. A vault without
listeners counted as abandoned, so it closed every vault Immersive Portals for Vault Hunters creates when a hub frame
is lit (a preview that waits for its first runner) at the next startup. Worlds without a vault, unregistered folders
and the dead-vault login rescue stay.

### Abandoned Vault Worlds (2026-10-14, v1.8.0)
**Problem:** Vault Hunters keeps every vault world loaded until its vault ends, and a vault
waits for its players indefinitely. MAIN held 23 vault worlds (442 MB), each with a player
who logged out inside and had not returned for 30 to 164 days (one for 1 day). On VH
Remastered 3.0.0, `the_vault_Vaults.dat` from build 6872 cannot be read, so all of them lose
their vault and are never deleted. A player saved inside a missing vault world is placed by
vanilla in the overworld at the vault coordinates (underground or inside the hub).

**Solution:** `AbandonedVaults.cleanUp` on `ServerStartedEvent` closes running vaults whose
players have all been away from this server for 7 days (`VaultUtils.closeVault`), marks
vault worlds without a running vault for deletion (Vault Hunters deletes them), and deletes
unregistered `vault_<uuid>` folders. `PlayerListMixin` places players whose saved vault
world is dead at the overworld spawn.

**Validation:** Docker copy of the live MAIN world on VH 6938
(`/mnt/data/AI/work/crossserver-reset-6938/evidence-281/mcf180-run*.log`): first boot marked
all 23 worlds, Vault Hunters deleted their folders, a synthetic unregistered `vault_<uuid>`
folder was deleted and `vault_keepme` was kept. Through the real `placeNewPlayer`, players
saved in a deleted and in a never-registered vault world were placed at the world spawn,
and an overworld player kept their position. A cold restart found nothing left to clean.
Running vault with a real client (CMA on Prism `Remastered 3.0.0`, joined through a
localhost relay straight to the Forge container, `evidence-281/mcf180-client-*`): the player
entered a vault and logged out inside it. A restart with fresh playerdata closed nothing and
the rejoin landed back in the live vault. After backdating `playerdata/<uuid>.dat` by 8 days,
startup logged "Vault 7f0188f5-... was closed because no player in it has played on this
server for 7 days", Vault Hunters deleted the folder and registry entry, and the rejoin was
placed at the overworld spawn (9.5, 136, -5.5) at full health.
Found on the way, not caused by this mod: on VH 6938 the first vault join loads every stored
vault snapshot (`PlayerSnapshotDump` -> `VaultSnapshots.getAll`). With MAIN's 10,662 build-6872
snapshots the server thread stalled and hit `OutOfMemoryError` at `-Xmx8G` after 2,038, so the
QA copy's `data/vault_snapshots` was moved aside to finish the run. With the folder archived, a
fresh vault entry took one 7.9 s hitch and Vault Hunters recreated the folder for new runs, so
the 6938 upgrade archives it on every server (`_deploy/<server>/MOVE.txt`); no code change.

**Files:** `AbandonedVaults.java` (new), `mixin/PlayerListMixin.java` (new),
`EventHandler.java`, `mixins.masucraftfixes.json`, `build.gradle` (version `1.7.0` -> `1.8.0`,
`vaultCleanupQa` source set), `src/vaultCleanupQa/` (local QA mod, not released).

### Retire the Vault v1_66 Migration; Target VH Remastered 3.0.0 (2026-10-14, v1.7.0)
**Problem:** The build 6574 v1_66 to v1_67 migration (v1.6.0) only ran on Vault build 6872
and had done its job. On VH Remastered 3.0.0 (build 6938) both the startup migration and
the snapshot mixin skip themselves, leaving dead code and an unused config option.

**Fix:** Removed `VaultV166Compatibility`, `VaultV166DiskMigration`,
`VaultSnapshotV166CompatibilityMixin`, `MasuCraftFixesConfig` and their registration;
the mixin plugin keeps only the Botania gate for `OrechidIgnemMixin`. Compiled against
the 6938 jar. `jar-api-compat` against 6938: no missing classes, members or mixin targets.

**Upgrade:** Confirm `world/data/masucraftfixes-v166-to-v167.properties` exists on every
server that once held build 6574 data before installing 1.7.0. The old
`config/masucraftfixes-common.toml` is no longer read and can be deleted.

**Files:** `MasuCraftFixes.java`, `EventHandler.java`, `MasuCraftFixesMixinPlugin.java`,
`mixins.masucraftfixes.json`, `mods.toml`, `build.gradle` (version `1.6.2` -> `1.7.0`,
Vault dependency 6872 -> 6938); four classes deleted.

### Dead-Player LuckPerms Crash (2026-09-29, v1.6.2)
**Problem:** A dedicated server crashed with `IllegalStateException: Capability
missing` from `LuckPermsInt.hasPermission(ServerPlayer, String)` during
`PatreonPerksHandler.tick`. Vanilla calls `remove(KILLED)` on a player 20 ticks
after death, and Forge invalidates entity capabilities on removal, so LuckPerms'
player adapter has no data for a player waiting on the death screen. A scheduled
or permission-change patron update for such a player threw on the server
thread; the tick path crashed the server, and the task path logged the error
and dropped the update.

**Solution:** `LuckPermsInt.permissionIfAvailable` returns empty for removed
players and for LuckPerms `IllegalStateException`s. Patron updates for a
removed player are rescheduled until respawn, an unavailable check throws
instead of revoking perks, and each update runs inside a logged guard.
`doesIgnoreLimit` keeps allow-on-unavailable and `canEditCommandBlocks` keeps
deny-on-unavailable.

**Validation:**
- Clean Java 17 build with no compiler warnings.
- Reproduced on a local copy of the VH Remastered MAIN server with 1.6.1:
  a LuckPerms node change while a player was dead logged `Capability missing`
  from `LuckPermsInt.hasPermission`.
- Same test with 1.6.2: no MasuCraftFixes error; the update was rescheduled
  through the tick path while the player was dead, then granted the patron
  tier after respawn; removing the node revoked it normally.
- LuckPerms 5.4.26 still logs its own `Capability missing` from
  `ForgeCommandListUpdater` on its async executor for dead players; that is
  upstream behavior and does not affect the server thread.

**Files:**
- `src/main/java/com/masuary/masucraftfixes/LuckPermsInt.java`
- `src/main/java/com/masuary/masucraftfixes/PatreonPerksHandler.java`
- `build.gradle` (version bumped `1.6.1` -> `1.6.2`)

### Orechid Ignem Nether-Biome Compatibility (2026-08-28, v1.6.1)
**Problem:** Botania 1.18.2-435 permits the Orechid Ignem to operate only when
the dimension type has a ceiling. MasuCraft's Nether is disabled, while
Overworld islands can use biomes in `#minecraft:is_nether`.

**Solution:** Added a server-side `OrechidIgnemMixin` that permits operation
when the biome at the flower's exact block position has the vanilla Nether
biome tag. The mixin leaves Botania's original ceiling-dimension rule intact,
does not run its added behavior on the logical client, and is skipped when
Botania is absent.

**Validation:**
- Clean Java 17 build passed against Botania `1.18.2-435`.
- The compile classpath resolved the exact CurseMaven artifact `3936568`.
- The reobfuscated JAR contains the mixin, config registration, server-side
  guard, biome lookup, and `BiomeTags.IS_NETHER` check.
- Dedicated-server gameplay validation remains required before deployment.

**Files:**
- `src/main/java/com/masuary/masucraftfixes/mixin/OrechidIgnemMixin.java` (new)
- `src/main/java/com/masuary/masucraftfixes/MasuCraftFixesMixinPlugin.java`
- `src/main/resources/mixins.masucraftfixes.json`
- `src/main/resources/META-INF/mods.toml`
- `build.gradle` (Botania compile target added, version bumped `1.6.0` -> `1.6.1`)

### Vault Build 6574 v1_66 Data Compatibility (2026-07-26, v1.6.0)
**Problem:** Vault Hunters build 6872 reuses the v1_66 schema version after changing
several versioned field registries. Worlds upgraded directly from build 6574 cannot
load `the_vault_Vaults.dat` or historical Vault snapshots because their v1_66 bit
streams are decoded with the new registry shape.

**Solution:** Added an exact-build migration profile for The Vault
`1.18.2-20.0.3-remastered.6872`. Before normal world loading, it temporarily
restores the build 6574 v1_66 definitions, atomically rewrites active Vault
records and historical snapshots as v1_67, verifies each replacement, and then
restores build 6872's native schema in the same process. Every changed original
is byte-verified under `world/data/masucraftfixes-v166-backup`, and a completion
marker is written to `world/data/masucraftfixes-v166-to-v167.properties`.

The profile is enabled by default for MasuCraft's controlled build 6574 to build
6872 rollout and ignored on every other Vault build. Once conversion succeeds,
the world contains standard v1_67 files and no longer depends on the temporary
reader. Disable it for a server from another source build with
`vaultDataCompatibility.enableLegacy6574V166Compatibility=false` in
`config/masucraftfixes-common.toml`.

**Validation:**
- Clean compile and build passed.
- A copy of the restored production world migrated all 18 active Vault records
  and all 8,220 historical snapshot files.
- The complete 244 MiB backup matched the pre-migration originals, including all
  8,220 snapshot files.
- Vault's native snapshot audit loaded all 8,220 references with zero corrupted
  snapshots after the temporary schema reader was removed.
- A cold restart with the compatibility setting disabled loaded the converted
  world successfully without the original saved-data error.
- The original production world was not modified during validation.

**Files:**
- `src/main/java/com/masuary/masucraftfixes/MasuCraftFixesConfig.java` (new)
- `src/main/java/com/masuary/masucraftfixes/MasuCraftFixesMixinPlugin.java` (new)
- `src/main/java/com/masuary/masucraftfixes/VaultV166Compatibility.java` (new)
- `src/main/java/com/masuary/masucraftfixes/VaultV166DiskMigration.java` (new)
- `src/main/java/com/masuary/masucraftfixes/mixin/VaultSnapshotV166CompatibilityMixin.java` (new)
- `build.gradle` (Vault dependency updated, version bumped 1.5.1 -> 1.6.0)
- `mixins.masucraftfixes.json` (registered exact-build mixin plugin and compatibility mixins)
- `META-INF/mods.toml` (updated description)

### Vault 20.0.3 Crafting Tweaks Compatibility (2026-07-26, v1.5.1)
**Problem:** Vault Hunters build 6872 added `MixinCraftingTweaksCompress`, which implements the same Crafting Tweaks dupe fix as `CompressMessageMixin`. Both mixins redirect the same `ItemStack.shrink(int)` call. Vault's strict injection therefore fails during startup after the MasuCraftFixes redirect applies first.

**Solution:** Removed `CompressMessageMixin` and the now-unused Crafting Tweaks build and runtime dependencies. Vault Hunters owns the dupe fix in 20.0.3 and later.

**Files:**
- `src/main/java/com/masuary/masucraftfixes/mixin/CompressMessageMixin.java` (removed)
- `deps/craftingtweaks-forge-1.18.2-14.0.9.jar` (removed)
- `build.gradle` (removed dependency, version bumped 1.5.0 -> 1.5.1)
- `mixins.masucraftfixes.json` (removed mixin registration)
- `META-INF/mods.toml` (removed mandatory `craftingtweaks` dependency)

### Angel Expertise Flight Fix (2026-03-28)
**Problem:** AngelExpertise.onTick() strips FTB `/fly` flight every tick when player isn't near an Angel Block, applying Slow Falling instead.

**Solution:** Added `AngelExpertiseMixin` that cancels `onTick()` when `FTBEPlayerData.fly == true`, preventing AngelExpertise from interfering with FTB-granted flight.

**Files:**
- `src/main/java/com/masuary/masucraftfixes/mixin/AngelExpertiseMixin.java` (new)
- `build.gradle` (added the_vault dependency)
- `mixins.masucraftfixes.json` (registered mixin)

### Crafting Tweaks Compress Dupe Fix (2026-04-30, v1.5.0)
**Problem:** Crafting Tweaks `COMPRESS_ONE` (Ctrl+K) hardcodes `craftsPossible = 1` in `CompressMessage.compressMouseSlot` without checking that the input stack has `recipeSize` items. Result: 1 iron ingot -> 1 iron block, server-wide dupe for any compressible item. Upstream issue [#202](https://github.com/TwelveIterationMods/CraftingTweaks/issues/202) labelled `lts` but never backported to the 1.18.2 line; 14.0.9 (Dec 2023) is the final 1.18.2 build and still ships the bug.

**Solution:** Added `CompressMessageMixin` with two injections inside `compressMouseSlot`:
- `@Redirect` on `mouseStack.shrink(itemsToRemove)` -- if `count < amount`, skip the shrink and set a thread-local flag.
- `@ModifyArg` on `addCraftedItemsToInventory(..., timesCrafted)` -- when flagged, force `timesCrafted` to `0` so the result loop produces nothing.

`COMPRESS_STACK` (Ctrl+Shift+K) and `COMPRESS_ALL` paths use correct count math and are not touched. Decompress paths have their own guard and are not touched.

**Files:**
- `deps/craftingtweaks-forge-1.18.2-14.0.9.jar` (new, copied from VH3R instance mods folder)
- `src/main/java/com/masuary/masucraftfixes/mixin/CompressMessageMixin.java` (new)
- `build.gradle` (added craftingtweaks dep, version bumped 1.4.0 -> 1.5.0)
- `mixins.masucraftfixes.json` (registered mixin)
- `META-INF/mods.toml` (added mandatory `craftingtweaks` dependency, `versionRange="[14.0.9,)"`)

**Retired in v1.5.1:** Vault Hunters 20.0.3 build 6872 added its own strict redirect for the same fix. The MasuCraftFixes mixin and Crafting Tweaks dependency were removed to avoid a startup injection conflict.
