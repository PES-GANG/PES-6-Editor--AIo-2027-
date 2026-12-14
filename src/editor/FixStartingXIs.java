package editor;

import java.awt.Component;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import javax.swing.JOptionPane;

/**
 * Picks the best starting XI for a club's formation and orders a balanced bench
 * (1 GK + defenders + midfielders + forwards), keeping shirt numbers attached to each player.
 * Ported from FL-PES2021-EZ-EDITOR (ez-v0.1.5).
 */
final class FixStartingXIs {

	private FixStartingXIs() {
	}

	/** Average of a player's 26 ability99 stats. */
	static double playerRating(OptionFile of, int pid) {
		if (!isValidPlayer(pid)) {
			return 0.0;
		}
		int sum = 0;
		for (int i = 0; i < Stats.ability99.length; i++) {
			sum += Stats.getValue(of, pid, Stats.ability99[i]);
		}
		return sum / (double) Stats.ability99.length;
	}

	private static boolean isValidPlayer(int pid) {
		return (pid > 0 && pid < Player.total)
				|| (pid >= Player.firstEdit && pid < Player.firstEdit + Player.totalEdit);
	}

	/** Map PES 6 formation position code (0..40) to a broad role group: 0=GK, 1=DEF, 2=MID, 3=FWD. */
	static int formPosGroup(int posCode) {
		if (posCode == 0) {
			return 0;
		}
		if (posCode >= 1 && posCode <= 9) {
			return 1; // CWP, CBT, SB
		}
		if (posCode >= 10 && posCode <= 28) {
			return 2; // DM, WB, CM, SM, AM
		}
		return 3; // WG, SS, CF
	}

	/** Map PES 6 player registered position (0..12) to group: 0=GK, 1=DEF, 2=MID, 3=FWD. */
	static int regPosGroup(int reg) {
		if (reg == 0) {
			return 0;
		}
		if (reg >= 2 && reg <= 4) {
			return 1;
		}
		if (reg >= 5 && reg <= 9) {
			return 2;
		}
		return 3;
	}

	private static double roleFitness(OptionFile of, int pid, int targetGroup) {
		double base = playerRating(of, pid);
		int reg = Stats.getValue(of, pid, Stats.regPos);
		int pGroup = regPosGroup(reg);
		boolean isGk = Stats.getValue(of, pid, Stats.gk) == 1 || reg == 0;
		if (targetGroup == 0) {
			int gkStat = Stats.getValue(of, pid, Stats.gkAbil);
			return isGk ? (gkStat * 1.5 + base * 0.5 + 100.0) : (gkStat * 0.5);
		}
		if (isGk) {
			return base - 60.0;
		}
		if (pGroup == targetGroup) {
			return base + 25.0;
		}
		if (Math.abs(pGroup - targetGroup) == 1) {
			return base + 8.0;
		}
		return base - 10.0;
	}

	private static int readSlotPid(OptionFile of, int club, int slot) {
		int a = Squads.slot32 + club * 64 + slot * 2;
		return (of.toInt(of.data[a + 1]) << 8) | of.toInt(of.data[a]);
	}

	private static void writeSlotPid(OptionFile of, int club, int slot, int pid) {
		int a = Squads.slot32 + club * 64 + slot * 2;
		of.data[a] = of.toByte(pid & 0xFF);
		of.data[a + 1] = of.toByte((pid >> 8) & 0xFF);
	}

	private static byte readSlotNum(OptionFile of, int club, int slot) {
		return of.data[Squads.num32 + club * 32 + slot];
	}

	private static void writeSlotNum(OptionFile of, int club, int slot, byte num) {
		of.data[Squads.num32 + club * 32 + slot] = num;
	}

	/** Reorders a club's 32-man squad into best XI for its formation + balanced bench. Returns true if changed. */
	static boolean fixClub(OptionFile of, int club) {
		final List<int[]> members = new ArrayList<int[]>();
		for (int s = 0; s < 32; s++) {
			int pid = readSlotPid(of, club, s);
			if (isValidPlayer(pid)) {
				members.add(new int[] { pid, of.toInt(readSlotNum(of, club, s)) });
			}
		}
		if (members.size() < 11) {
			return false;
		}

		int formIdx = club + 64;
		int[] targetGroups = new int[11];
		targetGroups[0] = 0;
		for (int i = 1; i < 11; i++) {
			targetGroups[i] = formPosGroup(of.toInt(Formations.getPos(of, formIdx, 0, i)));
		}

		boolean[] used = new boolean[members.size()];
		List<int[]> ordered = new ArrayList<int[]>(members.size());

		// 1. Pick best starting XI matching formation slot groups
		for (int i = 0; i < 11; i++) {
			int bestIdx = -1;
			double bestScore = -1e9;
			for (int m = 0; m < members.size(); m++) {
				if (used[m]) {
					continue;
				}
				double sc = roleFitness(of, members.get(m)[0], targetGroups[i]);
				if (sc > bestScore) {
					bestScore = sc;
					bestIdx = m;
				}
			}
			if (bestIdx >= 0) {
				used[bestIdx] = true;
				ordered.add(members.get(bestIdx));
			}
		}

		// 2. Balanced bench: 1 GK, 2 DEF, 2 MID, 2 FWD (then remaining by rating)
		int[] benchPlan = { 0, 1, 1, 2, 2, 3, 3 };
		for (int b = 0; b < benchPlan.length; b++) {
			int bestIdx = -1;
			double bestScore = -1e9;
			for (int m = 0; m < members.size(); m++) {
				if (used[m]) {
					continue;
				}
				double sc = roleFitness(of, members.get(m)[0], benchPlan[b]);
				if (sc > bestScore) {
					bestScore = sc;
					bestIdx = m;
				}
			}
			if (bestIdx >= 0) {
				used[bestIdx] = true;
				ordered.add(members.get(bestIdx));
			}
		}

		List<int[]> rest = new ArrayList<int[]>();
		for (int m = 0; m < members.size(); m++) {
			if (!used[m]) {
				rest.add(members.get(m));
			}
		}
		Collections.sort(rest, new Comparator<int[]>() {
			public int compare(int[] a, int[] b) {
				return Double.compare(playerRating(of, b[0]), playerRating(of, a[0]));
			}
		});
		ordered.addAll(rest);

		boolean changed = false;
		for (int s = 0; s < 32; s++) {
			int newPid = s < ordered.size() ? ordered.get(s)[0] : 0;
			byte newNum = s < ordered.size() ? of.toByte(ordered.get(s)[1]) : (byte) 0xFF;
			if (readSlotPid(of, club, s) != newPid || readSlotNum(of, club, s) != newNum) {
				changed = true;
			}
			writeSlotPid(of, club, s, newPid);
			writeSlotNum(of, club, s, newNum);
		}
		// Reset formation slot permutation to identity 0..31 so slot i plays position i
		for (int i = 0; i < 32; i++) {
			Formations.setSlot(of, formIdx, i, (byte) i);
		}
		return changed;
	}

	static int fixAllClubs(OptionFile of) {
		int count = 0;
		for (int c = 0; c < Clubs.total; c++) {
			if (fixClub(of, c)) {
				count++;
			}
		}
		return count;
	}

	static boolean runDialog(Component parent, OptionFile of) {
		if (of == null || of.fileName == null) {
			JOptionPane.showMessageDialog(parent, "Open an option file first.");
			return false;
		}
		int ans = JOptionPane.showConfirmDialog(
				parent,
				"Reorder the starting XI and bench of all " + Clubs.total + " clubs to match each team's formation?\n"
						+ "(Shirt numbers stay attached to their players; save the Option File afterwards.)",
				"Fix starting XIs of all teams",
				JOptionPane.OK_CANCEL_OPTION,
				JOptionPane.QUESTION_MESSAGE);
		if (ans != JOptionPane.OK_OPTION) {
			return false;
		}
		int n = fixAllClubs(of);
		JOptionPane.showMessageDialog(
				parent,
				"Updated starting XIs and balanced benches for " + n + " club(s).\nRemember to save (File > Save).",
				"Fix starting XIs of all teams",
				JOptionPane.INFORMATION_MESSAGE);
		return n > 0;
	}
}
