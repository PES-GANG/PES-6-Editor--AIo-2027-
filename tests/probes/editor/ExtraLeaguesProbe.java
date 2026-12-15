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

			// 2. Create project, add country + extra league + external team + logo, publish runtime
			File dataDir = PesLab6Project.dataDirOf(sandbox);
			PesLab6Project proj = PesLab6Project.load(dataDir, null);
			check(proj.leagues.size() == 8, "Initial project seeded with 8 native leagues");

			PesLab6Project.Country chile = proj.addCountry("Chile");
			PesLab6Project.League extra = new PesLab6Project.League(proj.nextLeagueUid(), chile.uid, "Primera B Chile", false);
			extra.showInLeagueMode = true;
			extra.teamIds.add(Integer.valueOf(64)); // native club
			int extId = proj.nextExternalTeamId();
			check(extId == 296, "First external team ID is 296");
			PesLab6Project.ExternalTeam extTeam = new PesLab6Project.ExternalTeam(extId, "Deportes Temuco", "TEM", extra.uid);
			extTeam.roster[0] = 100;
			proj.externalTeams.add(extTeam);
			extra.teamIds.add(Integer.valueOf(extId));
			proj.leagues.add(extra);

			// Assign a test PNG logo
			File tmpPng = new File(sandbox, "test_logo.png");
			BufferedImage bi = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
			ImageIO.write(bi, "png", tmpPng);
			proj.assignLeagueLogo(extra, tmpPng);
			proj.assignCountryLogo(chile, tmpPng);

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
			check(leaguesTxt.contains("name=Primera B Chile"), "leagues.ini contains extra league name");
			check(leaguesTxt.contains("all_ids=64,296"), "leagues.ini contains all_ids=64,296");
			check(leaguesTxt.contains("logo=assets/leagues/league_8.png"), "leagues.ini contains published logo path");
			check(new File(rt, "assets/leagues/league_8.png").isFile(), "League logo copied to runtime/assets/leagues/");

			String countriesTxt = new String(Files.readAllBytes(countriesIni.toPath()), StandardCharsets.UTF_8);
			check(countriesTxt.contains("name=Chile") && countriesTxt.contains("league_uids=8"),
					"countries.ini maps Chile -> league_uids=8");

			String regTxt = new String(Files.readAllBytes(registryIni.toPath()), StandardCharsets.UTF_8);
			check(regTxt.contains("[team.296]") && regTxt.contains("name=Deportes Temuco"),
					"registry.ini contains external team 296");

			String tlrTxt = new String(Files.readAllBytes(teamLeagueIni.toPath()), StandardCharsets.UTF_8);
			check(tlrTxt.contains("format=PESLab6.TeamLeagueRegistry.v1") && tlrTxt.contains("kind=external"),
					"team_league_registry.ini valid with external team");

			String assignTxt = new String(Files.readAllBytes(assignments.toPath()), StandardCharsets.UTF_8);
			check(assignTxt.contains("296,0,100"), "PESLab6_TeamAssignments.txt contains 296,0,100");

			byte[] psBytes = Files.readAllBytes(playerStore.toPath());
			check(psBytes.length == 24 && new String(psBytes, 0, 8, StandardCharsets.US_ASCII).equals("PL6PST60"),
					"PESLab6_PlayerStore.bin has valid 24-byte PL6PST60 header");

			// 3. Reload round-trip
			PesLab6Project reloaded = PesLab6Project.load(dataDir, null);
			check(reloaded.leagues.size() == 9, "Reloaded project has 9 leagues");
			check(reloaded.countries.size() == 1 && "Chile".equals(reloaded.countries.get(0).name),
					"Reloaded project preserves Country");
			check(reloaded.externalTeams.size() == 1 && reloaded.externalTeams.get(0).id == 296,
					"Reloaded project preserves ExternalTeam 296");

			// 4. Smoke-instantiate ExtraLeaguesPanel & LeaguePanel
			OptionFile dummyOf = new OptionFile();
			LeaguePanel lp = new LeaguePanel(dummyOf);
			check(lp.extraLeaguesPan != null, "LeaguePanel embeds ExtraLeaguesPanel");

			System.out.println("ALL EXTRA LEAGUES PROBE CHECKS PASSED!");
		} finally {
			deleteRec(sandbox);
		}
	}
}
