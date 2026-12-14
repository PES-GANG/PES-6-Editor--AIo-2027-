package editor;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Automated verification probe for v0.0.47 features:
 * PesLab6Project (I/O roundtrip, limits, format guard, FNV-1a), FixStartingXIs, RebalanceRatingsDialog.
 */
public final class EzPortProbe {

	private static void check(boolean cond, String msg) {
		if (!cond) {
			throw new AssertionError("FAILED: " + msg);
		}
	}

	private static void testPesLab6() throws Exception {
		File tmp = Files.createTempDirectory("peslab6_probe_").toFile();
		try {
			PesLab6Project p = PesLab6Project.load(tmp);
			check(p.leagues.size() == 8, "default 8 native leagues");

			PesLab6Project.League extra = new PesLab6Project.League(p.nextLeagueUid(), 1, "Primera Division", false);
			extra.teamIds.add(Integer.valueOf(296));
			p.leagues.add(extra);

			PesLab6Project.ExternalTeam team = new PesLab6Project.ExternalTeam(296, "Colo-Colo", "COL", extra.uid);
			team.roster[0] = 5000;
			p.externalTeams.add(team);

			PesLab6Project.OwnCup cup = new PesLab6Project.OwnCup(p.nextOwnCupUid(), "Copa Libertadores");
			cup.teams = 32;
			cup.format = 1;
			p.ownCups.add(cup);

			p.save();

			PesLab6Project r = PesLab6Project.load(tmp);
			check(r.leagues.size() == 9, "roundtrip 9 leagues");
			check("Primera Division".equals(r.leagues.get(8).name), "roundtrip extra league name");
			check(r.externalTeams.size() == 1 && r.externalTeams.get(0).id == 296, "roundtrip external team 296");
			check(r.externalTeams.get(0).roster[0] == 5000, "roundtrip external roster");
			check(r.ownCups.size() == 1 && "Copa Libertadores".equals(r.ownCups.get(0).name), "roundtrip own cup");

			// Validation: league name > 31 UTF-8 bytes must fail
			r.leagues.get(8).name = "This League Name Is Way Too Long For PESLab6 Loader";
			boolean threw = false;
			try {
				r.validate();
			} catch (IOException expected) {
				threw = true;
			}
			check(threw, "rejects league name > 31 UTF-8 bytes");

			// Format guard: unknown format= must fail on load
			File bad = new File(tmp, "editor_project.ini");
			FileOutputStream fos = new FileOutputStream(bad);
			fos.write("format=PESLab6.EditorProject.v99\r\n".getBytes(StandardCharsets.UTF_8));
			fos.close();
			threw = false;
			try {
				PesLab6Project.load(tmp);
			} catch (IOException expected) {
				threw = true;
			}
			check(threw, "refuses unsupported format=");

			// FNV-1a 32-bit sanity
			int h1 = PesLab6Project.fnv1a32(new byte[124]);
			int h2 = PesLab6Project.fnv1a32(new byte[124]);
			check(h1 == h2 && h1 != 0, "FNV-1a deterministic");
		} finally {
			deleteRec(tmp);
		}
		System.out.println("[OK] PesLab6Project roundtrip + validation + format guard + FNV-1a");
	}

	private static void testFixXiAndRebalance() {
		OptionFile of = new OptionFile();
		// Put 12 players into club 0: slot 0 is a CF (id 10), slot 5 is a GK (id 15)
		for (int s = 0; s < 12; s++) {
			int pid = 10 + s;
			int a = Squads.slot32 + s * 2;
			of.data[a] = of.toByte(pid & 0xFF);
			of.data[a + 1] = of.toByte((pid >> 8) & 0xFF);
			of.data[Squads.num32 + s] = of.toByte(s + 1);
			for (int k = 0; k < Stats.ability99.length; k++) {
				Stats.setValue(of, pid, Stats.ability99[k], 70);
			}
			Stats.setValue(of, pid, Stats.regPos, s == 5 ? 0 : 12);
			Stats.setValue(of, pid, Stats.gk, s == 5 ? 1 : 0);
			if (s == 5) {
				Stats.setValue(of, pid, Stats.gkAbil, 88);
			}
		}

		boolean changed = FixStartingXIs.fixClub(of, 0);
		check(changed, "FixStartingXIs reordered club 0");
		int slot0Pid = (of.toInt(of.data[Squads.slot32 + 1]) << 8) | of.toInt(of.data[Squads.slot32]);
		check(slot0Pid == 15, "GK (pid 15) moved to slot 0");
		check(of.toInt(of.data[Squads.num32]) == 6, "GK kept shirt number 6");

		double before = RebalanceRatingsDialog.clubAverage(of, 0);
		int n = RebalanceRatingsDialog.applyDelta(of, 0, 5);
		double after = RebalanceRatingsDialog.clubAverage(of, 0);
		check(n == 12, "rebalanced 12 players");
		check(after > before + 4.0, "average increased by ~5");
		System.out.println("[OK] FixStartingXIs + RebalanceRatingsDialog");
	}

	private static void deleteRec(File f) {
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
		testPesLab6();
		testFixXiAndRebalance();
		System.out.println("ALL EZ PORT PROBE TESTS PASSED!");
	}
}
