# Changelog

Every new jar adds 0.0.1 to the version (e.g. 0.0.1, 0.0.2, 0.0.3 ...).

## 0.0.79 AIo (2026-12-16)
- **Imports no longer overwrite existing players**: 0.0.78 reused Master League default players (4414..4783). Now the overflow goes to the EMPTY reserved ids 4784..4999 (216 slots nobody owns), which stay native (real face). The Option File player table is fixed at 5000 records, so native slots cannot go beyond that; the rest still uses created ids.

## 0.0.78 AIo (2026-12-16)
- **More imported players keep real faces**: players that become *native* ids of the Option File get the normal head + GDB face; created ids (32952+) land in the game's Edit-Player range and are drawn with a composed head. Besides the few free ids below 4414, imports now also reuse the Master League default players (4414..4783) that no team references (about 190 more native slots on The Den). Only the overflow still uses created ids. After importing, use File > Save for the Option File.

## 0.0.77 AIo (2026-12-15)
- **Imported players keep their own face/hair layout**: with 0.0.70/0.0.74 `fserv` finally serves the real GDB faces of created players, but 0.0.67/0.0.68 still overwrote the face-composition bits of every created player with PESLab6's neutral head (and fixed hair model 108 / colour 7 / skin 0). The real texture was then painted on a head of another shape (eyes and mouth displaced, hair band on the forehead). Records are now stored exactly as imported; only dummy players made in the editor (no GDB face) get the neutral head. **Players imported before 0.0.77 are already neutralised: import the pack/team again.**

## 0.0.76 AIo (2026-12-15)
- **"Play with new exe" from the editor now works when an old loader is still running**: the 0.0.75 console log showed `IOException ... PesLab6_RuntimeLoader_NATIONAL_PAGER_2X20_V5.log ... being used by another process`: a loader left over from an earlier launch (for instance one started by hand from `newPES6.exe`) kept its log open and the new loader died instantly. The editor now stops stale `PesLab6_RuntimeLoader_v0_52a.exe` processes first, and asks to close the game if PES6 itself is still running.

## 0.0.75 AIo (2026-12-15)
- **"Play with new exe" no longer freezes the PESLab6 loader (the real reason extra leagues never appeared)**: the loader prints a ~4 KB startup banner with `Console.WriteLine`; the editor started the launcher with Java's default output pipe and never read it, so the loader blocked on the 17th/18th banner line (its log stopped right after `...U9_ONLY_NEW_CHANGE`) and never loaded `leagues.ini`, never validated the 64-league layout and never injected its DLLs. The output is now redirected to `.peslab6/runtime_loader/PesLab6_RuntimeConsole.log`, like PESLab6's own editor does.

## 0.0.74 AIo (2026-12-15)
- **Virtual-id face/hair mapping for every created player (`PesLab6Project.virtualId`)**: 0.0.70 only mirrored ids 5000..5999. The virtual id is the PlayerStore slot + 0x80B8 (slot = id - 5000, minus the 391 ids 6000..6390 that belong to another bank), so ids 6391..37327 are mirrored too (slots stay below 65536). Confirmed from the fserv log for 5000..5999; 6391+ follows the same rule but has not been seen in a log yet. Large league imports now keep their real faces, hair, boots and skins for all players.

## 0.0.73 AIo (2026-12-15)
- **Runtime short names are always 3 letters/digits**: PESLab6's own editor refuses to publish a team unless its short name matches `[A-Za-z0-9]{3}`. Teams such as "CC" (Colo-Colo) were written as 2 characters. Save & Publish now writes exactly three (derived from the name when needed) to `registry.ini` and the emblem registry; the project file keeps the original text.

## 0.0.72 AIo (2026-12-15)
- **PESLab6 back on, now in the format the current engine reads (`PesLab6League32`)**: found in PESLab6's own editor (`League32PublisherGuard`) that after publishing it rewrites `leagues.ini`, `registry.ini` and `team_league_registry.ini` into the *logical league window* contract (`core_mode=LOGICAL_LEAGUE32_R3`, up to 64 logical leagues, page = index/8+1, physical uid = index%8, plus `league_page_N_uids`, `logical_*`/`physical_uid` keys on every league and team). We were writing the old `UNIVERSAL_COPYLEAGUE` contract with `external_league_limit_uid=7`, so the 9th league and beyond never appeared in the game. Save & Publish now applies the same rewrite.

## 0.0.71 AIo (2026-12-15)
- **PESLab6 switched off for now**: the PESLab6 tab, the "Play with new exe" menu item and the extra leagues in the Team list are hidden (`Editor.PESLAB6_ENABLED = false`), because the installed PESLab6 engine does not show the created leagues. Nothing was deleted; set the flag to `true` to bring it back.

## 0.0.70 AIo (2026-12-15)
- **Real faces, hair, boots and skins for created players (`PesLab6Project.mirrorVirtualMaps`)**: PESLab6 shows its created players to the game under *virtual* ids (persistent id + 27952, e.g. 5219 -> 33171: the `fserv` log prints `addr ... -> player 33171`), and `fserv`/`skins`/`bserv` look players up by that id. Our `map.txt` lines were keyed by 5000+, so they never matched and the game drew a composed face. Save & Publish now copies every faces/hair/boots/skins line of a created player (ids 5000..5999) to its virtual id. Ids 6391+ are not mirrored yet (their virtual range is not known).

## 0.0.69 AIo (2026-12-15)
- **Imported teams in created leagues now use native Option File players**: the other patch's players are written as real players of the Option File (free ids / players without a team, like a normal team import) and the created team's roster points to them, so the game draws them through `fserv` with their real GDB faces, hair, boots and skins. Created players (ids 5000+) never go through `fserv`, which is why their faces looked wrong. Players that do not fit fall back to created players. After importing, **File > Save** the Option File, then Save & Publish. Export of such teams reads the native records from the Option File.

## 0.0.68 AIo (2026-12-15)
- **Fixed appearance of created players (`PesLab6Project.normalizeFaceData`)**: PESLab6's editor also forces skin colour 0, hair model 108, hair colour 7 and socks 1 in the record of every created player (class `FixedCreatedPlayerAppearanceSupport`). 0.0.67 only did the "neutral composed face" part. Both rules together are now applied to created players on import and on project load (checked against PESLab6's classes on 3000 random records, both orders). The `fserv` log of a match shows that created players (ids 5000+) never go through `fserv`, so their GDB faces are not used by the game; the record bits decide how the head is drawn.

## 0.0.67 AIo (2026-12-15)
- **Created players get PESLab6's "neutral composed face" (`PesLab6Project.normalizeFaceData`)**: PESLab6's own editor rewrites the face-composition bits (record bytes 84..123, masked) of every created player. Our imports copied the 124-byte record of the other patch untouched, so the GDB face and hair were applied on top of a different head layout: stretched face, hair showing teeth and eyes. The same masked rewrite (checked against PESLab6's class on 2000 random records) is now applied to every created player when it is imported and when a project is loaded, so existing players are fixed on the next **Save & Publish**. Importing the same team over a native team always worked because that path does not go through PESLab6's player store.
- HD face / hair limit for created players back to 1024 px (0.0.66 used 512 and lost quality for nothing).

## 0.0.66 AIo (2026-12-15)
- **Face / hair textures of created players are now 512 px max (`PesLab6Project`)**: 0.0.65 used 1024, but faces and hair still showed wrong textures in game. The faces that work in The Den are 512x512, so imports and Save & Publish now scale every HD `.png` of `GDB\\faces\\PESLab6` and `GDB\\hair\\PESLab6` down to 512 (checked by header, only bigger files are rewritten).

## 0.0.65 AIo (2026-12-15)
- **Big HD faces / hair of created players are shrunk (`PesLab6Project`)**: The Den's faces are 512x512, PECH's are 1024 or 2048, and raising `fserv.cfg` limits (0.0.64) did not fix the stretched faces. Importing a team or league into a created league now scales the face / hair `.png` down to at most 1024 px (UVs are normalized, so nothing is distorted), and **Save & Publish** shrinks the ones already copied to `GDB\\faces\\PESLab6` and `GDB\\hair\\PESLab6`. 0.0.64's automatic `fserv.cfg` edit is removed.

## 0.0.64 AIo (2026-12-15)
- **Face / hair size limit of fserv (`PesLab6Project`)**: when faces and hair are imported into created teams, the editor reads the size of their HD `.png` and raises `hd.face.max.width/height` and `hd.hair.max.width/height` in `Kitserver\\fserv.cfg` if needed (never lowers them; backup `fserv.cfg.bak-<stamp>`). The Den limits faces to 1024x2048, but PECH faces are 2048x2048, which showed stretched faces and broken hair in game.

## 0.0.63 AIo (2026-12-15)
- **Faces, hair, boots and skins of created-league players (`PesLab6Project`)**: importing a `.pes6team` / `.pes6league` into a created team now copies each player's face, hair, boots and skin (with the HD `.png`) to `GDB\\<category>\\PESLab6\\<team id> <name>` and maps them to the NEW player id (5000+) in each `map.txt` (backup `map.txt.bak-<stamp>`). Before, the players kept no face/hair at all and showed broken hair in game. Exporting a created team or league now includes those files too.
- Save & Publish comments out any stale `map.txt` line of a created player id that does not point to a `PESLab6\\` folder.
- Re-import the league pack (0.0.62 or older imports have no faces).

## 0.0.62 AIo (2026-12-15)
- **Kits of created teams (296+) now travel with the team (`PesLab6Project`)**: exporting a created team (and a created league as `.pes6league`) includes its `GDB\\uni` kit folder (found through `uni\\map.txt`). Importing a team or league pack into a created team/league copies the kits to `GDB\\uni\\PESLab6\\<id> <name>` and writes `<id>,"<folder>"` in `uni\\map.txt` (backup `map.txt.bak-<stamp>`). Before, kits were dropped.
- **Big league packs (hundreds of MB)**: `.pes6league` entries are now read with random access (`ZipFile`) instead of scanning the whole pack from the start for every club. The editor also restarts itself once with `-Xmx3g` when it started with less than 1.5 GB of heap (64-bit Java only), so packs with many kits, faces and boots no longer run out of memory.

## 0.0.61 AIo (2026-12-15)
- **File > Select... window (`Editor`, new `SourceImport`)**: one place to (1) choose another Option File + its game folder as the active patch (the game folder is always asked), (2) choose a **source** Option File + its game folder, and (3) **import a league from the source patch**: its clubs are exported from the source (kits, faces and emblems are read from the source's own game folder) and imported either over the clubs of a native league (in order, with Undo in Tools > Teams & Leagues) or as new teams of a created league. **File > Open OF2...** now also asks for the source's game folder.

## 0.0.60 AIo (2026-12-15)
- **Import a single team (`.pes6team`) as a NEW team of an extra league (`ExtraTeamEditPanel`, `TeamPanel`)**: right-click an extra league's blue header > **Import team (.pes6team) here as a new team...** creates a new external team (296+) in that league with the package's name, players, shirt numbers and emblem (up to 40 teams per league). Before, `.pes6team` could only replace an existing created team.

## 0.0.59 AIo (2026-12-15)
- **Import / export league pack on the blue league header of the `Team` tab (`TeamPanel`, `LeaguePackIO`)**: right-click any league header (native leagues as well, not only extra ones) for **Import league pack (.pes6league) here...** (replaces that league's clubs in order, with Undo in Tools > Teams & Leagues) and **Export this league as pack (.pes6league)...**. Both use the clubs under that header, so no league picker is needed.

## 0.0.58 AIo (2026-12-15)
- **Fixed blank white emblems of created teams in game (`PesLab6RuntimeInstaller`, `PesLab6Project`)**: the PESLab6 loader leaves Kitserver untouched, so `PESLab6_EmblemServer.dll` / `PESLab6_KitProvider.dll` (extracted to `.peslab6/PESLab6_Data/kitserver_modules`) were never loaded and external teams showed white boxes. **Save & Publish** now copies those two modules (+ `PESLab6_EmblemServer.ini`) into the Kitserver folder and lists them in `kload.cfg` (`.bak-<date>` backups; `fserv.dll` / `bootserv.dll` are not replaced). Close the game first. Emblems copied to `GDB/PESLab6/emblems/<id>.png` are now 64x64.

## 0.0.57 AIo (2026-12-15)
- **Import / export league packs (`.pes6league`) on extra leagues (`ExtraTeamEditPanel`, `TeamPanel`, `LeaguePackIO`)**: right-click an extra league in the `Team` tab for **Import league pack (.pes6league) here...** (adds every club of the pack as a new external team 296+ with its players, shirt numbers and emblem, up to the 40-team limit; existing teams are kept) and **Export this league as pack (.pes6league)...** (native and external teams, same pack format as the native-league export, so packs can be moved between native and extra leagues).

## 0.0.56 AIo (2026-12-15)
- **Vanilla emblem packs in afs2fs are now offered for repair as soon as an Option File is opened (`Editor`, `Fixes`, `GameEmblems`)**: an unmodified Konami 2006 `kitserver/dat/0_text.afs/unnamed_535.flg` / `unnamed_536.flg` (often copied by PESLab6 BETA 1) overrides the patch's own club emblems in game, so teams show the old emblems. Previously this was only found in Fixes (beta) or on Save & Publish. Now a dialog offers to move them to `.bak-<date>` right away (nothing is changed without confirming). Detection also works when the patch's `0_text.afs` entry is stored in a layout the Editor cannot decode, as long as it differs from the vanilla pack.

## 0.0.55 AIo (2026-12-15)
- **Fixed patch emblems/licences being renamed to `.bak` on `Save & Publish` (`PesLab6Project.findShadowingVanillaEmblems`)**: the check for a vanilla 2006 `unnamed_535.flg` / `unnamed_536.flg` compared only the file size (94,400 B / 201,216 B). A patch's own edited emblem containers keep exactly that size, so they were flagged as vanilla and renamed, bringing back the original emblems. It now requires the SHA-256 of the unmodified Konami pack (`GameEmblems.isVanillaKonamiPack`), like Fixes (beta).

## 0.0.54 AIo (2026-12-15)
- **Automatic league logo migration & auto-publish on Option File load and `Play with new exe` (`PesLab6Project`, `ExtraLeaguesPanel`)**:
  - Loading an Option File whose `.peslab6` project still references legacy `assets/leagues/league_<uid>.png` (in `PESLab6_Data/` or `runtime/`) or is missing `runtime/assets/leagues/<uid>/logo.png` now automatically repairs, migrates (or generates a default shield logo if none exists), and re-publishes `runtime/` immediately on load.
  - Clicking **Play with new exe** now always runs **Save & Publish** automatically right before launching `new<OriginalExe>`, guaranteeing `runtime/assets/leagues/<uid>/logo.png` and `emblem_registry.ini` (including `<kitserver>/PESLab6_Data/runtime/emblem_registry.ini` when `PESLab6_EmblemServer.ini` is active) are up to date without needing an extra click.

## 0.0.53 AIo (2026-12-15)
- **Fixed extra league & created team logo loading in-game (`PesLab6Project`)**:
  - Publishes league logos to `runtime/assets/leagues/<uid>/logo.png` (and auto-migrates legacy `assets/leagues/league_<uid>.png` logos on Save & Publish) so `PesLab6_RuntimeLoader` and `PesLab6_LeagueMode` load them directly in-game.
  - Generates default shield PNG emblems for created external teams (`296..3193`), publishes them to `runtime/assets/teams/<id>/badge.png` and `<kitserver>/GDB/PESLab6/emblems/<id>.png`, and emits `emblem_key=0x2000+(id-296)` + `image=<id>.png` in `registry.ini`.
- **Consolidated all extra-league tools under `PESLab6 (by villapilla)` & replaced launcher button with `Play with new exe` (`Editor`, `LeaguePanel`, `PesLab6Panel`, `ExtraLeaguesPanel`)**:
  - Removed the `Add / Extra Leagues` sub-tab from `League/Cup` (keeping `League/Cup` strictly for native Option File leagues & cups) and unified the full Countries & Extra Leagues tree, External Teams (`296-3193`), and Cups inside the renamed **`PESLab6 (by villapilla)`** tab.
  - Replaced **Play PESLab6** with **Play with new exe** across the tab and **Tools > Patch & System**, launching `new<OriginalExe>` directly.
- **Full right-click context menu + `Delete team` for created teams in the `Team` tab (`TeamPanel`, `ExtraTeamEditPanel`, `PesLab6Project`)**:
  - Right-clicking a created team (`296+`) in `Team` now offers the same workflow as native clubs: **Squad and tactics...**, **Swap slot with another club...**, **Move to another league...**, **Change emblem PNG...**, **Export team...** (`.pes6team`), **Import team here...** (`.pes6team` full import of name, short name, emblem PNG, 124-byte players & shirt numbers), plus **Delete team...** (permanently removing the team and cleaning orphan external players).
  - Right-clicking an extra league header in `Team` also offers **+ Add new team here...**, **Sort the teams A-Z...**, **Change league logo PNG...**, and **Delete extra league...**.

## 0.0.52 AIo (2026-12-14)
- **Fixed `team_league_registry.ini` reciprocity so extra leagues load in-game (`PesLab6Project`)**:
  - Added the required `[meta]` totals (`team_count`, `native_team_count`, `external_team_count`, `max_team_id`) and per-team reciprocity fields (`league_position`, `team_order`) expected by `PesLab6_RuntimeLoader_v0_52a.exe`, eliminating the `UNIVERSAL_REGISTRY_NOT_LOADED` / `TEAM_POSITION_RECIPROCITY_FAIL` fatal error.
- **Automatic defaults for new extra leagues & teams (`PesLab6Project`, `ExtraLeaguesPanel`)**:
  - Clicking **+ League** (even with blank/default input) now automatically creates a default name (`New League N`), a generated default shield PNG logo, a default external team (`Dummy FC`, ID `296+`), and **22 playable external players** (`Dummy 1`..`Dummy 22` with default shirt numbers `1..22`) written into `PESLab6_PlayerStore.bin` and `PESLab6_TeamAssignments.txt`.
  - Adding any new external team also pre-populates 22 `Dummy` players (`1..22`) so it passes PESLab6's playable roster gate (16..32 players).
- **Extra Leagues & Teams directly inside the `Team` tab (`TeamPanel`, `ExtraTeamEditPanel`, `Editor`)**:
  - Added extra league headers and their teams to the `Team` list so newly added leagues appear right alongside native leagues, with an embedded panel to rename the league, change its PNG logo, add teams, rename external teams/short names, edit the 22 Dummy players' names & shirt numbers, and **Save & Publish Runtime** directly from `Team`.
- **Automatic patch emblem/license protection (`PesLab6Project`, `ExtraLeaguesPanel`)**:
  - On **Save & Publish**, detects accidental vanilla 2006 `unnamed_535.flg` (`94,400` B) / `unnamed_536.flg` (`201,216` B) files inside `kitserver/dat/0_text.afs/` shadowing the patch's real emblems in-game and offers one-click restoration (`.bak` backup).

## 0.0.51 AIo (2026-12-14)
- **Injected `new<OriginalExe>` launcher next to original game `.exe` with copied icon (`PesLab6RuntimeInstaller`, `PesLab6Project`, `ExtraLeaguesPanel`, `PesLab6Panel`)**:
  - When installing the PESLab6 runtime from `.pak` or clicking **Save & Publish**, the Editor now creates/updates `new<OriginalExe>` (e.g. `PES6.exe` -> `newPES6.exe`, `PECH26.exe` -> `newPECH26.exe`) right next to the original game executable, along with its matching `new<OriginalBase>.ini` (`loader=` + `pes6=`) and `.peslab6/runtime_loader/PESLab6_LinkedPes6.txt`.
  - Automatically copies all Win32 icon resources (`RT_ICON` / `RT_GROUP_ICON`) from the original game executable into `new<OriginalExe>` on Windows so it keeps the patch's icon.
  - Updated **Play PESLab6** to launch `new<OriginalExe>` directly (and display its name on the button).

## 0.0.50 AIo (2026-12-14)
- **PESLab6-style Add / Extra Leagues integrated inside `League/Cup` tab (`ExtraLeaguesPanel`, `LeaguePanel`, `PesLab6Project`, `PesLab6RuntimeInstaller`)**:
  - Added an **Add / Extra Leagues (PESLab6+)** sub-tab directly inside **League/Cup** with a Countries & Leagues tree (up to 64 leagues across 8 pages), move up/down ordering, country grouping, PNG league & country logos, `Show in League Mode` toggle, and per-league team management (assign/move native clubs `64-203` or create new external teams `296-3193`, up to 40 teams per league).
  - Automatically seeds the 8 native club leagues from the currently open Option File and `PES6.exe` when starting a new project, instead of empty placeholders.
  - Added full **Save & Publish** runtime snapshot generator exporting `.peslab6/PESLab6_Data/runtime/` (`leagues.ini` v3, `countries.ini` v1, `registry.ini` v4, `team_league_registry.ini` v1, `PESLab6_TeamAssignments.txt`, `PESLab6_PlayerStore.bin` preserving existing external players, published PNG logos, and `runtime_loader/PesLab6_RuntimePath.txt`).
  - Added built-in **Install Runtime (.pak)...** action that auto-detects or lets you select `PESLab6_Contenido.pak` and installs the PESLab6 runtime engine (`PesLab6.dll`, `PesLab6_RuntimeLoader`, `PESLab6_Play.exe`, Kitserver helper modules) directly into `<gameDir>/.peslab6/` so added leagues work in-game via **Play PESLab6**.
  - Kept the `PESLab6` tab synchronized with `League/Cup` and upgraded its Save button to **Save & Publish Runtime**.

## 0.0.49 AIo (2026-12-14)
- **Game executable (`PES6.exe`) selector alongside Option File (`PatchConfig`, `ExeLeagues`)**:
  - When opening an Option File for the first time (or if its saved executable is missing), the Editor now prompts to confirm or choose the game `.exe` (pre-filled with the auto-detected `PES6.exe`, and remembered per Option File in `PES6_patches.properties` as `|exe`).
  - Choosing a game `.exe` automatically derives the patch folder (`dat`, `kitserver`, `GDB`, `0_text.afs`) and supports custom-named PES 6 executables as well as `PES6.exe` (tested against *PECH PATCH 2026* and *The Den Patch 2026-27*).

## 0.0.48 AIo (2026-12-14)
- **Fixed wrong/vanilla club & national emblems on patched PES 6 installs (`GameEmblems`, `PatchConfig`, `Fixes`)**:
  - Automatically detects and skips accidental unmodified 2006 Konami `unnamed_535.flg` (`94,400` B) / `unnamed_536.flg` (`201,216` B) files in `kitserver/dat/0_text.afs/` (copied there by external tools such as PESLab6 BETA 1) whenever `dat/0_text.afs` contains custom patched emblems, so the Editor immediately displays the patch's real emblems (e.g. *The Den Patch 2026-27*).
  - Added **Fixes (beta) > Restore patch emblems shadowed by vanilla afs2fs (#535/#536)...** (and integrated into **Check everything...**) to safely rename those accidental vanilla `.flg` files to `.bak-<date>` so `afs2fs.dll` inside PES 6 in-game also displays the patch's real emblems.
  - Added support for `GDB/flags/map.txt` (`flags6.dll` HD PNG emblems) when present in a patch.

## 0.0.47 AIo (2026-12-14)
- **Ported key features from `FL-PES2021-EZ-EDITOR` to Java 8 Swing**:
  - **Tools > Teams & Leagues > Rebalance team ratings (star level)...** (`RebalanceRatingsDialog`): scales a club's player stats (clamped 40..99) relative to a reference club and N divisions below, or by a manual stat delta, with live before/after rating preview.
  - **Tools > Teams & Leagues > Fix starting XIs of all teams...** (`FixStartingXIs`): reorders every club's starting XI to match its formation roles and builds a balanced bench (GK + DEF + MID + FWD), keeping shirt numbers attached to each player.
  - **Tools > Teams & Leagues > Export/Import League Pack (`.pes6league`) + Undo** (`LeaguePackIO`): bundles all clubs of a league as `.pes6team` packages inside a single ZIP archive with in-memory Undo snapshot.
  - Reorganized **Tools** into themed submenus (*Teams & Leagues*, *Patch & System*).
- **New `PESLab6` tab & clean-room project I/O (`PesLab6Project`, `PesLab6Panel`)**:
  - Reads and writes `.peslab6/PESLab6_Data/` (`editor_project.ini` v3, `external_teams.ini` v3, `PESLab6_Cups_v1.ini` v1) with strict `format=` guard, limit validation (league names <= 31 UTF-8 bytes, 8..64 leagues, <= 40 teams/league, unique external IDs 296..3193), FNV-1a 32-bit helper, and `.bak-<stamp>` backups.
  - Sub-tabs for **Leagues+**, **External Teams (296-3193)**, and **Cups** (7 native + up to 64 custom cups), plus **Play PESLab6** launcher (`PESLab6 Play.exe`).

## 0.0.42 AIo (2026-12-02)
- Reorganized **Fixes (beta)** into game-mode categories and subcategories:
  - **Master League > Visual / UI**: *Team selector pages & League Structure (`PES6.exe`)...*
  - **Master League > Functional**: new *Unused player IDs 4784-4999 (compare & choose fix)...* dialog that shows live status, explains when to use each method (recommending moving players to safe Option File slots over modifying `PES6.exe`), and lets you launch either *Move players to safe slots (Option File - Recommended)...* or *Allow IDs 4784-4999 natively (`PES6.exe` patch)...* directly.
  - **Master League > Extras**: *Restore lost free agents from an older Option File...*
  - **League Mode > Functional**: renamed to a clearer *Fix league team counts (`leagues_size.dat`)...*
- `ExeLeagues.write` and `writeNational` now also automatically apply the dynamic League-Structure selector patch (`0x6DCAC0`/`0x6DCB30`) alongside `SelectorPages` whenever league sizes are edited.
- `ml5000`: made the PECH-specific `0x47EC63` stub optional so non-PECH executables that differ at that single address can still be patched cleanly.

## 0.0.41 AIo (2026-12-02)
- **Fixes (beta) > Master League: allow unused IDs 4784-4999 (PES6.exe patch)...** (`ml5000`): added the `0x68B355` 3-point salary fix — when a player's growth-curve byte (`+0x22` in cache / `+0x56` in the Option File, common on created/imported players in `4784–4999` and some `< 4784`) is `0`, `PES6.exe` now falls back to standard growth curve `1` instead of returning a 3-point salary. Cleanly upgrades EXEs already patched with `0.0.40`.

## 0.0.40 AIo (2026-12-02)
- **Fixes (beta) > Master League: team selector pages (PES6.exe)...** (and **Check everything...**): now also patches `page_slot_to_team` (`0x6DCAC0`) and `team_to_page_slot` (`0x6DCB30`) in `PES6.exe` (`ml_selector_fix`) to read club league ranges dynamically from Table A (`VA 0x00D5BF30`, pairs 8..15) instead of hardcoded original PES 6 ranges, fixing the Master League League-Structure team selector on patched EXEs with resized leagues.
- New **Fixes (beta) > Master League: allow unused IDs 4784-4999 (PES6.exe patch)...** (`ml5000`): patches `PES6.exe` so player IDs `4784–4999` work natively in Master League (42 loop limits raised to 5000, code cave at `0x4835E0` with 3-byte table getters `0x6AFB30`/`0x6AFB55`/`0x6AFBA0` including the neutral-10 salary/price fix when `0_text` entry is 0, Option File base stats hook at `0x67F5EB` fixing `stats = 1`, blank-slot guard, 4 Save/Load loops, and 14 transfer-search buffer guards). Automatically creates a timestamped `.bak` backup before modifying `PES6.exe`.

## 0.0.39 AIo (2026-12-02)
- Renamed the **Fixes** menu to **Fixes (beta)** to mark the Master League & League mode repair tools as beta while testing.

## 0.0.38 AIo (2026-12-02)
- Free player ids (team/player import and Fixes > Master League players): among the ids below 4414, empty slots first, then **duplicate free agents** (a copy of a player already in a squad: same name, nationality and age within 3 years, so nothing is lost), then the weakest free agents. Reports say how many real free agents are replaced. Ids 4784-4999 are a last resort and the import report warns about them.
- New **Fixes > Master League: restore lost free agents from an older option file...**: brings back free agents that imports or the 4784-4999 fix replaced, best first, into empty or duplicate slots only (nobody else is replaced), with their faces, hair, boots and skins taken from the commented map.txt lines (`# id,... # replaced ...`).
- Why the game loses those stats (doc 06): about 45 loops and tables of PES6.exe stop at player id 4784 (for example a 3-byte table of 4784 entries at VA 0x1056FC8 built by 0x6B0320); patching one compare is not enough, so the fix stays in the option file.

## 0.0.37 AIo (2026-12-02)
- New **Fixes** menu (next to Tools) for known game bugs:
  - **Check everything...**: one report of all the checks below, then fixes what is needed (with backups).
  - **Master League: team selector pages (PES6.exe)...**: PES6.exe has a second table of team selector pages (file offset 0xA847C8, the Master League team selection) that kept the original PES 6 league ranges. After league sizes change, a page is cut and goes on with the next league's teams or hidden "Edited" slots (seen in PECH: Primera B page showed Edited 1-8). Writes table A's ranges there. League moves (`ExeLeagues.write`, `writeNational`) now keep it in step by themselves.
  - **Master League: players in unused IDs 4784-4999...** (moved from Tools): now replaces the weakest free agents first, lists the free agents it replaces, also updates the ML/shop lists (squads 213-220), and reminds to start a new Master League.
  - **League mode: sizes (leagues_size.dat)...** (moved from Tools > Check League mode sizes).
- Docs: 06 and 07 (the second selector table, the 4784-4999 range).

## 0.0.36 AIo (2026-12-02)
- Master League "stats = 1" fix for unused player slots (IDs 4784–4999):
  - **Preventive fix:** importing teams (`.pes6team`) and players (`.pes6player`) now allocates safe unattached player IDs (`< 4414`) first and avoids reusing or allocating reserved unused slots (`4784–4999`) where PES 6 Master League resets stats to 1.
  - **Repair tool (`Tools > Fix Master League unused players (4784-4999)...`):** finds every squad player currently sitting in IDs `4784–4999`, relocates them to safe unattached slots (`< 4414`), updates all club and national squads, and remaps their IDs in Kitserver GDB `map.txt` files (`faces`, `hair`, `boots`, `skins`) with automatic backups.

## 0.0.35 AIo (2026-12-01)
- Squad and tactics:
  - Moved **"Assign generic faces (by nationality)"** (with optional "Keep current skin colour" and a "Select without GDB face" button) inside the **Clean look...** dialog.
  - Added a new **"Check faces..."** button directly below **Clean look...**: compares every squad player's name against his assigned GDB face filename (`0–100%`), highlights and preselects every face below an adjustable threshold (default **60%**), and lets you remove those mismatched GDB faces (and optionally hair + assign generic regional faces) in one click with automatic `map.txt` backup.

## 0.0.34 AIo (2026-12-01)
- Menu bar: added a "Donate" button next to Tools that opens `https://ko-fi.com/javierchileno33` in the browser.

## 0.0.33 AIo (2026-12-01)
- Remember last folders across sessions (`PES6_teams.properties`):
  - Changing team PNGs (club emblems, national flags, and league/cup logos) now saves and reopens the last folder used even after closing and reopening the editor.
  - Importing a team (`.pes6team`) now remembers its own last import folder (`lastDir.teamImport`) separately from team exports (`lastDir.teamExport`), so exporting a team does not overwrite your import folder.

## 0.0.32 AIo (2026-12-01)
- Fixed PECH crashing at start-up (before the main menu) after changing a league/cup logo in the League/Cup tab. The editor rewrote entries of `dat\s_text.afs` in place; now it never touches the `.afs`: the changed texture container goes to an afs2fs file (`kitserver\dat\s_text.afs\unknow_NNNNN.*`, backup of any previous one). Without Kitserver afs2fs the logo change is refused with a message.
- Texture containers are rebuilt faithfully: the last texture is no longer cut when the AFS entry is a few bytes shorter than the container, and the entry keeps at least its original size (zero padding), as the patches have it.

## 0.0.31 AIo (2026-12-01)
- Fixed a League mode crash after moving clubs between leagues (seen in PECH). League mode builds each league from the PES6.exe range into 20 slots and plays a fixed number of teams (20, Eredivisie 18, or `leaguesSize.<League>.numTeams` of Kitserver's `leagues_size.dat`). A league with fewer clubs than that number got "team" 0xFFFF and the game crashed.
- Moving a club to another league now updates `kitserver\leagues_size.dat` (backup `.bak-<date>`) when the `leagues_size` module is installed: numTeams = clubs in the league (even, max 20). Without the module, the confirm dialog warns in red when League mode would crash.
- New Tools > "Check League mode sizes...": compares the five League-mode leagues with `leagues_size.dat` and fixes it (for patches changed with an older version).

## 0.0.30 AIo (2026-12-01)
- Team tab: fixed the blue league header not updating when a league was renamed (it previously preferred the `#` section comment in `GDB\uni\map.txt` over the custom league name saved in the Option File). Custom league names now always take priority, and renaming or resetting a league in the League/Cup tab immediately refreshes the Team tab header too.

## 0.0.29 AIo (2026-11-30)
- Team tab — National teams editor: selecting any national team (0–63, including Classic/extra slots) now shows an editor panel on the right to change:
  - **Name** and **3-letter short name (acronym)** with "Save" buttons (written directly to PES6.exe's national team pointer tables and string pool, with `PES6.exe.bak-<date>` backup).
  - **Flag**: shows the real in-game flag, click to choose any of the patch's 115 flags (updated in PES6.exe), or click **"Load flag (PNG)..."** to replace the flag image in `0_text.afs` #535/#536 via Kitserver `afs2fs` (with optional background removal and backup).
  - **Kits...** (opens the Kitserver kits dialog for that national team) and **Squad and tactics...**.

## 0.0.28 AIo (2026-11-30)
- Team tab: added a "Save" button next to the club name and next to the 3-letter short name (acronym), so changes can be applied with a click instead of having to press Return.

## 0.0.27 AIo (2026-11-30)
- Squad and tactics: moved "Clean look..." below the player list alongside a new **"Assign generic looks..."** button.
- **"Assign generic looks..."**: preselects all players in the squad without a GDB face (multi-select with Ctrl+click / Shift+click) and assigns each one a unique, authentic PES 6 internal "build" face (head, brows, eyes, nose, cheeks, mouth, jaw), standard hair, facial hair and regional skin tone matching their nationality / geographic region (drawn from real internal build-face donors of the same nationality or region in the option file, with built-in PES 6 fallbacks). Optional "Keep each player's current skin colour" checkbox; height, weight, physique, boots, abilities, nationality and age are never touched.

## 0.0.26 AIo (2026-11-30)
- GDB face/hair browser: remembers whether you last used an external GDB ("Other GDB...") and automatically opens straight into that last GDB next time you open the window, until you click "This patch's GDB" to switch back.

## 0.0.25 AIo (2026-11-30)
- GDB face/hair browser: new "Other GDB..." button (and "This patch's GDB" to switch back) so you can scan another patch's game folder, GDB folder, or any facepack folder with the same name-proximity recommendations and 3D preview (including matching hair/face from that external GDB). Clicking "Copy to this GDB & assign" copies the selected `.bin` + HD `.png` (and matching hair/face if checked) into the open patch's `GDB\faces\Imported\<Team>\` / `GDB\hair\Imported\<Team>\` and assigns them in `map.txt` (with backup).

## 0.0.24 AIo (2026-11-30)
- GDB face and hair browser with name-proximity recommendations: double-click (or right-click > "Browse GDB face/hair (recommended by name)...") on the face or hair box in Squad and tactics to scan every `.bin` model in `GDB/faces` (or `GDB/hair`). The closest matches to the player's name (accent-insensitive, surname + first initial + fuzzy typo matching) are highlighted and ranked at the top with a percentage badge. Includes live rotatable 3D preview (face + matching hair together when available), search, folder filter, "Unused only" filter, one-click assignment (with optional matching hair/face) without duplicating GDB files, and an "Import BIN / PNG from file..." button for external files.

## 0.0.23 AIo (2026-11-30)
- Unlimited club moves, swaps and A-Z sorting without using Option File emblem slots: when the patch has Kitserver afs2fs, moving/swapping/sorting clubs now swaps their default game emblems directly inside `0_text.afs` entries #535 (small) and #536 (large) as afs2fs files (`kitserver/dat/0_text.afs/...`), leaving `0_text.afs` untouched and backing up any previous override. Uses 0 Option File emblem slots and preserves original emblem quality; the editor preview reloads the afs2fs emblems right away. Patches without Kitserver still fall back to the Option File emblem bank.

## 0.0.22 AIo (2026-11-30)
- Drag a club above or below another club in the Team tab to move its position without re-sorting the whole league (a horizontal line marks where it will land). The clubs in between shift by one slot so the game shows the exact same order; name, emblem, colours, stadium, kits, tactics, squad, kitserver kits (and anthems, logos, stadiums) and chants move with each club. Dropping between clubs of another league moves the club into that league at that exact position (updating PES6.exe league sizes). Dropping directly onto a club still swaps the two slots. PES6.exe and map.txt files are backed up first.

## 0.0.21 AIo (2026-11-30)
- Sort A-Z: right click on a league title in the Team tab > "Sort the teams A-Z (in the game too)", or Tools > "Sort all club leagues A-Z..." for every league (each page on its own). The clubs swap slots, so the game shows the new order; name, emblem, colours, stadium, kits, squad, tactics, kitserver kits (and anthems, logos, stadiums) and chants go with each club. Spanish alphabetical order, accents and capitals do not count. PES6.exe and the map.txt files are backed up.
  - A game emblem belongs to the slot, so it is copied into the option file to travel with its club: the window says how many of the free emblem places it uses, and refuses if there are not enough or if the game emblems cannot be read (Tools > Folders of this patch).

## 0.0.20 AIo (2026-11-30)
- Kits window: new "Export kit(s)..." button. Exports the selected kit or all the kits of the team, as a .zip or as a folder. Parts taken from other folders (shirt/shorts/socks.folder) that do not go in the export, and the mask, are copied in, so the export works on its own; it can be brought into any patch with "Import kit(s)...".
- Squad and tactics: new "Clean look..." button, for after importing a team or a player from another patch. It opens the squad with multiple selection (Ctrl+A all, Ctrl+click one more, Shift+click a range; the player selected in the squad comes preselected) and takes away, for the chosen players:
  - face and hair: their lines in GDB faces/map.txt and hair/map.txt are commented out, and in the option file a preset face becomes a "build" face and a special hair (id 1026 and up) the standard hair 0;
  - tattoos: their line in GDB skins/map.txt is commented out (gloves on that same line go too, and the report says how many).
  - Height, weight, skin colour and abilities are not touched. The map.txt files are backed up (map.txt.bak-<date>) and no file is deleted. Each row shows what the player has (face, hair, tattoos from the GDB, special face or hair) or "(plain)".

## 0.0.19 AIo (2026-11-30)
- Loading an image without transparency (a PNG or JPG with a white or other plain background) as a club emblem (Team tab > Load emblem) or as a league/cup logo or menu button now asks whether to remove that background, showing the image before and after. The background is the colour of most of the image's border; only the part connected to the border is removed, so the same colour inside the crest stays, and the outline gets a soft edge. Images that already have a transparent part are loaded as they are.

## 0.0.18 AIo (2026-11-29)
- League/Cup: three lists instead of two. "Leagues" (#0-#10), "League cups" (#11-#17, the cup of each league, played in League mode) and "Cups" (#18-#28, competitions of their own: Cup menu and Master League).

## 0.0.17 AIo (2026-11-29)
- League/Cup audit (PES6.exe read through, checked against the game with The Den):
  - The editor now reads the patch's own name of every league and cup from the game's text archive (string table 0x66 in s_text/e_text.afs; PES6.exe keeps the text id of each slot at VA 0xC96DEC). Slots without a name in the option file show exactly what the game shows (The Den: "Premier League", "Serie A Enilive", "FIFA World Cup Qatar 2022", "UEFA EURO"...), instead of the Team tab title or the original English name.
  - "Use the patch's own name" writes that text back with the flag off, like the game does.
  - Logos of the Master League slots: leagues A-D (#7-#10) = emb_ml_wefa_a..d, European cups #26 = emb_ml_cup, #27 = emb_ml_champ (The Den: Europa League and Champions League).
  - Where each slot is used, from PES6.exe: competition codes 0-10 cups, 11-14 International League, 15-27 the five leagues (and the German one, 22-23, which no menu offers), 58 Product Placement Cup; the league cups #11-#17 are the cups of those leagues in League mode; #24/#25 the Master League D2/D1 cups (the Master League leagues are named by game texts, not by the option file); #26/#27 its European cups.
  - Team tab, league title: shows the patch's own League mode name when the option file has none.

## 0.0.16 AIo (2026-11-29)
- League #0 corrected. It is the International League of PES 6, a league of your own: in the game you choose up to 20 teams (national teams, clubs or both) from the whole team selector. It is not the League A page, so 0.0.15 was wrong. Checked in PES6.exe (League mode, option 5 calls the team selector with national teams / clubs / both) and in game with The Den (Torneo Clausura, 20 teams).
- The League A group of the Team tab is no longer tied to league #0: renaming it changes only its kitserver title, not the International League name.
- League/Cup, Teams box: the World Cup (#18) and the Product Placement Cup (#28) are chosen in the game (national teams only / everyone), and the Konami Cup (#23) asks for national teams, clubs or both. Checked in PES6.exe (Cup mode menu) and in game.

## 0.0.15 AIo (2026-11-29)
- League/Cup, Teams box, with what was checked in the game (The Den):
  - League #0 (International League / Torneo Clausura) takes only the first page (PES6.exe group League A): 20 teams. The clubs of the second page (League B) do not play it.
  - The African Cup is played by all the teams of the Africa region (8 in The Den).

## 0.0.14 AIo (2026-11-29)
- League/Cup: new "Teams" box for every league and cup: where its teams come from and how many there are.
  - Leagues: the Team tab league(s) and the PES6.exe group behind it, with the number of clubs and their team ids.
  - League cups (#11-#17): the teams of their league.
  - Regional cups: the national teams of the region(s) and the extra slots the cup takes, with the count.
  - Other cups (World Cup, Konami Cup, Master League, Product Placement Cup): what is known about how their teams are chosen; what is not checked in the game says so.

## 0.0.13 AIo (2026-11-29)
- Team tab: a league title no longer shows the league logo (it is edited in the League/Cup tab); it keeps the team selector button.
- League/Cup: the German league (#3) and its cup (#14) are marked "not in the game". PES 6 has no German league: the option file keeps a name for it and the game files keep its logos (The Den put the Fantasy League logo there), but no menu shows it.

## 0.0.12 AIo (2026-11-29)
- Edit player (from Squad and tactics): new "Name and shirt" row to change the player's name (up to 15 letters), what his shirt says (up to 15 characters; accents removed, the game only has A-Z, dot, space and _) and his shirt number in that team (1-99, not repeated in the squad). Renaming keeps his callname (PES Editor used to clear it).
- Squad and tactics: the role list of a starter is split into Defence, Midfield and Attack, and every acronym shows its full name on mouse over (also the selected role). The position checkboxes of Edit player show their full names too.

## 0.0.11 AIo (2026-11-29)
- National teams: the regions (Europe page 1 and 2, Africa, America, Asia) are read from PES6.exe instead of fixed ranges.
- Right click on a national team > "Move to another region": the first or last team of a region passes to the neighbouring region by moving the limit in PES6.exe (tables A and B and the code copy, with a backup). The team keeps its slot (name, flag, kits, players); in the game it shows on the other selector page and plays that region's cup. In game, The Den's cups follow these ranges; a moved team has not been tried in the game yet.
- Extra national slots (57-63) show which selector page and which regional cup take them. Right click > "Regional cup of this extra slot": European Cup, American Cup or none. The game only lets those two cups take extra slots (the African and Asian Cups read none), and an extra slot must be unlocked in the game to play.

## 0.0.10 AIo (2026-11-29)
- Tools > Folders of this patch: the test now ends with a result, green "Correct" when the game folder, emblems, GDB and game texts are all found, or red "Error: files not found (...)" naming what is missing.
- Team tab: every league title shows how many teams it has out of the 20 a page of the game's team selector holds, "(18/20)", and "full" at 20. The "Move to another league" list shows the same and marks full leagues.

## 0.0.9 AIo (2026-11-29)
- Removed the Stat Adjust and OF2 Import tabs, File > Open OF2... and the Help menu.
- The League tab is now called League/Cup.

## 0.0.8 AIo (2026-11-29)
- League tab matches what the game shows. The game uses a league or cup name from the option file only when its "edited" flag is on; otherwise it shows the patch's own name. Names without the flag are now shown in grey as "(patch's name)", taken from the Team tab league (cups #11-#17: "Cup of <league>"), instead of the English names of the original game.
- Every league and cup shows its slot number (#0-#28) and where it is played (League mode, Cup menu, Master League).
- Each slot also has a short name (20 bytes, just before the long one). Saving a name now writes both. "Use the patch's own name" turns the flag off.
- The Team tab no longer uses league names that the game ignores (flag off).
- Fixed (from PES Editor 6.1.1): importing league names from another option file copied 21 bytes past the last league.

## 0.0.7 AIo (2026-11-29)
- League tab redone: **Leagues** (option file slots 0-10) and **Cups** (slots 11-28) in two separate lists. Slots still using the game's own name are shown in grey with "(game's name)".
- Each league or cup can be renamed (up to 61 UTF-8 bytes) or put back to the game's name ("Back to the game's name": cups are emptied so the game uses its own text; leagues get the clean PES 6 name back).
- The competition logo is shown next to the name (s_text/e_text.afs: emb_<x>_leag, emb_<x>_leag_cup, emb_<x>_cup), with Change image... (both sizes, .bak backup) and Save PNG.... Slots without a known logo (League A-D, European Masters, European Championship) say so.
- For leagues, shows which Team-tab league uses that slot.

## 0.0.6 AIo (2026-11-29)
- Install core modules now also makes PES6.exe load kitserver by itself (option on by default): the same change kitserver's setup.exe makes (entry point to a small LoadLibrary("kitserver\\kload") stub), checked byte for byte against setup.exe, only on the PES 6 v1.0 exe layout, with a PES6.exe.bak-<date> backup. setup.exe's Remove still undoes it.
- Tools > Restart as administrator (Windows): opens the editor again with administrator rights, for game folders that need them; also offered when PES6.exe cannot be written.
- Importing a team or player that was already imported once no longer nests folders (Imported\\Team\\Importados\\Team\\...).

## 0.0.5 AIo (2026-11-29)
- The editor now carries Kitserver 6.8.2 (official 2021-04-23 build by Juce and Robbie, unmodified, with its license): Install core modules works on a clean PES 6 without any other patch ("Use the Kitserver 6.8.2 that comes with the editor", on by default). refksrv (referee kits) is a separate module and is only installed when taken from a patch.

## 0.0.4 AIo (2026-11-29)
- Tools > **Install core modules (Kitserver 6)...**: copies the base kitserver modules into a game folder (for example a clean PES 6) from another patch or an unzipped Kitserver 6.8.x: kload, zlib1, libpng13, afs2fs, kserv, bserv, fserv, lodmixer, dxtools, stadium, bootserv, clock, psc, speeder, gloves, skins, refksrv, setup/keyconf/lodcfg, their .cfg files and the license; writes kload.cfg (or adds the missing modules to an existing one, with backup), afs2fs.cfg, kitserver\dat and the GDB folders. Shows whether PES6.exe already loads kitserver; if not, the last step is running kitserver\setup.exe once.
- Tools menu cleaned up: removed Export/Import stats (CSV), Get stats from PSD, Convert OF2 > OF1, Export team and Import team (teams are exported/imported with right click in the Team tab).

## 0.0.3 AIo (2026-11-29)
- Chants: each song row is Play / Export... / Import... / Delete (export saves that song as ADX).
- Callnames tab simplified: one table (ID, player, team, callname), sorted by name; any column sorts.
- Callnames: Export callname... / Import callname... (ADX). An imported callname goes to the player's own recording when only he uses it and it is empty or imported, else to a free number.
- Callnames: right click a player > Share callname: paste another player's ID and he gets the same callname.
- Callnames: "(no sound here)" marks callnames whose recording is empty in this patch; Bring sounds... copies them from another patch's commentary archive.
- Team (.pes6team) and player (.pes6player) packages carry their callname sounds.
- Removed "Set by number", "Same as player" and the separate names list.

## 0.0.2 AIo (2026-11-29)
- Chants tab: each team's chant (PES6.exe table) with its five songs; play, import or delete each song; copy the chant of another team; import/save a whole chant as ADX; remove imported sounds.
- Chants follow their club in slot swaps, league moves and team export/import.
- First Callnames tab: players' callnames, listen, give by name or number.
- Fix: warnings of club swaps were not shown in the league-move report.

## 0.0.1 AIo (2026-11-29)
First published version. Based on PES Editor 6.1.1. The whole user interface is in English.

- In-game emblems in the Team tab (read from the game's AFS).
- Per-patch folders (game, emblems, GDB, text AFS) with auto search; two windows at once.
- Team tab first and ordered like the game menu, with league titles; the Emblem, Logo and Stadium tabs were removed.
- Editable league names and logos (option file, `uni\map.txt`, `s_text.afs`/`e_text.afs`).
- Real names of the "Classic" national teams.
- Swap the slots of two clubs (drag one onto the other): registration, kits, tactics, squad, emblem and the kitserver `map.txt` files.
- Export/import teams between patches (`.pes6team`), with faces/hair (plus their HD PNG), boots, skins and kits.
- Squad and tactics window with a player card:
  - 3D face and hair (the `.bin` mesh) that you can rotate.
  - Face/hair import: BIN (required) / HD PNG / BIN + PNG.
  - Boots shown as a boot, a chooser with every boot in the patch, and import from another patch.
  - Delete, export and import a player (`.pes6player`).
- Kits button: mini-kits drawn like the kitserver does, choose a folder, import/replace/disable kits.
- Two-page groups are shown as in the game's team selector: Europe page 1 / page 2 and League A / League B are separate groups (20 teams per page); League B can be emptied and refilled.
- Change how many teams each league has: Team-Position table in PES6.exe (three copies validated, automatic backup); drag a club onto a league title.
