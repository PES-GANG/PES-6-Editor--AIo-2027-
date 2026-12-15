package editor;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import javax.imageio.ImageIO;

/**
 * End-to-end sandbox test for PesLab6RuntimeInstaller, PesLab6Project runtime
 * publishing (leagues.ini, countries.ini, registry.ini, team_league_registry.ini,
 * PESLab6_TeamAssignments.txt, PESLab6_PlayerStore.bin), and ExtraLeaguesPanel.
 */
public final class ExtraLeaguesProbe {

	private static void check(boolean cond, String msg) {
		if (!cond) {
			throw new AssertionError("FAILED: " + msg);
		}
		System.out.println("OK: " + msg);
	}

	private static void deleteRec(File f) {
		if (f == null || !f.exists()) {
			return;
		}
		if (f.isDirectory()) {
			File[] kids = f.listFiles();
			if (kids != null) {
				for (int i = 0; i < kids.length; i++) {
					deleteRec(kids[i]);
				}
			}
		}
		f.delete();
	}

	public static void main(String[] args) throws Exception {
		File sandbox = Files.createTempDirectory("pes6-extra-leagues-probe-").toFile();
		try {
			// 1. Test PAK runtime installation + new<Exe> launcher + Win32 icon copy
			File pak = PesLab6RuntimeInstaller.findDefaultPak(sandbox);
			if (pak != null && pak.isFile()) {
				File realExe = new File("D:\\PES 6 The Den Patch 2026-27\\PES6.exe");
				File sandboxOrigExe = new File(sandbox, "TheDenPES6.exe");
				if (realExe.isFile()) {
					Files.copy(realExe.toPath(), sandboxOrigExe.toPath());
				}
				int extracted = PesLab6RuntimeInstaller.installFromPak(pak, sandbox, sandboxOrigExe);
				check(extracted >= 10, "Extracted runtime files from PAK (" + extracted + ")");
				check(PesLab6RuntimeInstaller.isInstalled(sandbox), "Runtime detected as installed");
				File newExe = new File(sandbox, "newTheDenPES6.exe");
				File newIni = new File(sandbox, "newTheDenPES6.ini");
				File linkedTxt = new File(sandbox, ".peslab6\\runtime_loader\\PESLab6_LinkedPes6.txt");
				check(newExe.isFile(), "Injected launcher created as newTheDenPES6.exe");
				check(newIni.isFile(), "Matching launcher config created as newTheDenPES6.ini");
				check(linkedTxt.isFile(), "PESLab6_LinkedPes6.txt created");
				String iniTxt = new String(Files.readAllBytes(newIni.toPath()), StandardCharsets.UTF_8);
				check(iniTxt.contains("pes6=TheDenPES6.exe") && iniTxt.contains("loader="),
						"newTheDenPES6.ini points to loader and TheDenPES6.exe");
				File foundPlay = PesLab6RuntimeInstaller.findPlayExe(sandbox, sandboxOrigExe);
				check(foundPlay != null && "newTheDenPES6.exe".equals(foundPlay.getName()),
						"findPlayExe prefers newTheDenPES6.exe");
				if (sandboxOrigExe.isFile()) {
					PesLab6RuntimeInstaller.LauncherResult lr =
							PesLab6RuntimeInstaller.ensureInjectedLauncher(sandbox, sandboxOrigExe);
					check(lr != null && lr.iconCopied, "Copied Win32 icon resources from TheDenPES6.exe to newTheDenPES6.exe");
				}
			} else {
				System.out.println("SKIP: PESLab6_Contenido.pak not found on host");
			}

			// 2. Create project, test createDefaultExtraLeague("") -> default name, logo, Dummy FC, 22 Dummy players
			File dataDir = PesLab6Project.dataDirOf(sandbox);
			PesLab6Project proj = PesLab6Project.load(dataDir, null);
			check(proj.leagues.size() == 8, "Initial project seeded with 8 native leagues");
			// Seed 1 native club in league 0 so native_team_count > 0
			proj.leagues.get(0).teamIds.add(Integer.valueOf(64));

			PesLab6Project.Country chile = proj.addCountry("Chile");
			PesLab6Project.League extra = proj.createDefaultExtraLeague("", chile.uid);
			check("New League 9".equals(extra.name), "Blank league name gets default 'New League 9'");
			check(extra.teamIds.size() == 1 && extra.teamIds.get(0).intValue() == 296,
					"Default extra league gets 1 default team (ID 296)");
			check(proj.externalTeams.size() == 1 && "Dummy FC".equals(proj.externalTeams.get(0).name),
					"Default team is named Dummy FC");
			check(proj.externalPlayers.size() == 22, "Default team creates 22 Dummy players");
			check("Dummy 1".equals(proj.externalPlayers.get(0).name)
					&& "Dummy 22".equals(proj.externalPlayers.get(21).name),
					"Dummy players named Dummy 1 .. Dummy 22");
			check(proj.externalTeams.get(0).shirtNumber[0] == 1
					&& proj.externalTeams.get(0).shirtNumber[21] == 22,
					"Default shirt numbers 1..22 assigned");
			check(proj.resolveAssetFile(extra.logoRelative).isFile(),
					"Default shield PNG logo generated automatically");

			File rt = proj.saveAndPublish(null);
			check(rt.isDirectory(), "Published runtime/ directory exists");

			File leaguesIni = new File(rt, "leagues.ini");
			File countriesIni = new File(rt, "countries.ini");
			File registryIni = new File(rt, "registry.ini");
			File teamLeagueIni = new File(rt, "team_league_registry.ini");
			File assignments = new File(rt, "PESLab6_TeamAssignments.txt");
			File playerStore = new File(rt, "PESLab6_PlayerStore.bin");
			check(leaguesIni.isFile() && countriesIni.isFile() && registryIni.isFile()
					&& teamLeagueIni.isFile() && assignments.isFile() && playerStore.isFile(),
					"All 6 core runtime files generated");

			String leaguesTxt = new String(Files.readAllBytes(leaguesIni.toPath()), StandardCharsets.UTF_8);
			check(leaguesTxt.contains("format=PESLab6.RuntimeLeagues.v3"), "leagues.ini v3 format header");
			check(leaguesTxt.contains("league_count=9"), "leagues.ini league_count=9");
			check(leaguesTxt.contains("league_page_count=2"), "leagues.ini league_page_count=2");
			check(leaguesTxt.contains("[league.8]"), "leagues.ini contains [league.8]");
			check(leaguesTxt.contains("name=New League 9"), "leagues.ini contains default extra league name");
			check(leaguesTxt.contains("all_ids=296"), "leagues.ini contains all_ids=296");
			check(leaguesTxt.contains("logo=assets/leagues/8/logo.png"),
					"leagues.ini contains exact runtime logo path assets/leagues/8/logo.png");
			check(new File(rt, "assets/leagues/8/logo.png").isFile(),
					"League logo copied to runtime/assets/leagues/8/logo.png");
			check(new File(rt, "assets/teams/296/badge.png").isFile(),
					"External team emblem copied to runtime/assets/teams/296/badge.png");

			String countriesTxt = new String(Files.readAllBytes(countriesIni.toPath()), StandardCharsets.UTF_8);
			check(countriesTxt.contains("name=Chile") && countriesTxt.contains("league_uids=8"),
					"countries.ini maps Chile -> league_uids=8");

			String regTxt = new String(Files.readAllBytes(registryIni.toPath()), StandardCharsets.UTF_8);
			check(regTxt.contains("[team.296]") && regTxt.contains("name=Dummy FC")
					&& regTxt.contains("external_player_count=22")
					&& regTxt.contains("emblem_key=0x2000") && regTxt.contains("image=296.png"),
					"registry.ini contains Dummy FC, external_player_count=22, and emblem_key=0x2000");

			String tlrTxt = new String(Files.readAllBytes(teamLeagueIni.toPath()), StandardCharsets.UTF_8);
			check(tlrTxt.contains("format=PESLab6.TeamLeagueRegistry.v1")
					&& tlrTxt.contains("team_count=2")
					&& tlrTxt.contains("native_team_count=1")
					&& tlrTxt.contains("external_team_count=1")
					&& tlrTxt.contains("max_team_id=296")
					&& tlrTxt.contains("league_position=9")
					&& tlrTxt.contains("team_order=0"),
					"team_league_registry.ini has complete reciprocity metadata");

			String assignTxt = new String(Files.readAllBytes(assignments.toPath()), StandardCharsets.UTF_8);
			check(assignTxt.contains("296,0,5000") && assignTxt.contains("296,21,5021"),
					"PESLab6_TeamAssignments.txt assigns all 22 Dummy players");

			byte[] psBytes = Files.readAllBytes(playerStore.toPath());
			check(psBytes.length == 24 + 22 * (12 + 124)
					&& new String(psBytes, 0, 8, StandardCharsets.US_ASCII).equals("PL6PST60"),
					"PESLab6_PlayerStore.bin has valid PL6PST60 header + 22 player records");

			// 3. Reload round-trip preserves 22 Dummy players
			PesLab6Project reloaded = PesLab6Project.load(dataDir, null);
			check(reloaded.leagues.size() == 9, "Reloaded project has 9 leagues");
			check(reloaded.externalTeams.size() == 1 && reloaded.externalTeams.get(0).id == 296,
					"Reloaded project preserves Dummy FC (296)");
			check(reloaded.externalPlayers.size() == 22 && "Dummy 1".equals(reloaded.externalPlayers.get(0).name),
					"Reloaded project preserves all 22 Dummy players from PlayerStore");

			// 4. Test vanilla shadowing emblem detection & restore in sandbox
			File ksAfs = new File(sandbox, "kitserver\\dat\\0_text.afs");
			ksAfs.mkdirs();
			Files.write(new File(ksAfs, "unnamed_535.flg").toPath(), new byte[94400]);
			check(PesLab6Project.findShadowingVanillaEmblems(sandbox).size() == 1,
					"Detects shadowing vanilla unnamed_535.flg");
			check(PesLab6Project.restoreShadowedVanillaEmblems(sandbox) == 1
					&& PesLab6Project.findShadowingVanillaEmblems(sandbox).isEmpty(),
					"Restores shadowing vanilla emblem safely to .bak");

			// 5. Test .pes6team export/import into created external team + deleteExternalTeam
			File pkg = new File(sandbox, "DummyFC.pes6team");
			int expCount = reloaded.exportExternalTeamAsPes6Team(reloaded.externalTeams.get(0),
					reloaded.findLeagueByUid(8), pkg);
			check(expCount == 22 && pkg.isFile(), "Exported created external team as .pes6team (22 players)");
			PesLab6Project.ExternalTeam second = reloaded.createDefaultExternalTeam(reloaded.findLeagueByUid(8), "Second FC", "SEC");
			reloaded.externalPlayers.get(0).setName("Star Striker");
			reloaded.exportExternalTeamAsPes6Team(reloaded.externalTeams.get(0), reloaded.findLeagueByUid(8), pkg);
			int impCount = reloaded.importPes6TeamIntoExternal(second, pkg);
			check(impCount == 22 && "Dummy FC".equals(second.name), "Imported .pes6team into created external team");
			check(reloaded.deleteExternalTeam(second.id) && reloaded.externalTeams.size() == 1
					&& reloaded.externalPlayers.size() == 22,
					"deleteExternalTeam removes team and cleans orphan players");

			// 6. Test automatic legacy league_8.png -> assets/leagues/8/logo.png repair
			File publishedLogo = new File(rt, "assets/leagues/8/logo.png");
			File dataStdLogo = new File(dataDir, "assets/leagues/8/logo.png");
			File rtLegacyLogo = new File(rt, "assets/leagues/league_8.png");
			Files.copy(publishedLogo.toPath(), rtLegacyLogo.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			publishedLogo.delete();
			dataStdLogo.delete();
			PesLab6Project legacyProj = PesLab6Project.load(dataDir, null);
			legacyProj.findLeagueByUid(8).logoRelative = "assets/leagues/league_8.png";
			check(legacyProj.needsRuntimeLogoRepair(), "needsRuntimeLogoRepair detects missing runtime/assets/leagues/8/logo.png");
			legacyProj.saveAndPublish(null);
			check(publishedLogo.isFile() && dataStdLogo.isFile() && !legacyProj.needsRuntimeLogoRepair(),
					"Legacy runtime/assets/leagues/league_8.png migrated to assets/leagues/8/logo.png");

			// 7. Smoke-instantiate LeaguePanel (clean native) & PesLab6Panel (embeds ExtraLeaguesPanel)
			OptionFile dummyOf = new OptionFile();
			new LeaguePanel(dummyOf);
			PesLab6Panel plp = new PesLab6Panel(dummyOf);
			check(plp.extraLeaguesPan != null, "PesLab6Panel embeds ExtraLeaguesPanel");

			System.out.println("ALL EXTRA LEAGUES PROBE CHECKS PASSED!");
		} finally {
			deleteRec(sandbox);
		}
	}
}
