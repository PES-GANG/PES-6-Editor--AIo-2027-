package editor;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;

/*
 * File > Select... "Import from source": copies the clubs of one league of the
 * source patch (second Option File + its game folder, so kits, faces and
 * emblems come along) into a league of the open patch: either over the clubs
 * of a native league (in order) or as new teams of a created (extra) league.
 */
final class SourceImport {

	private SourceImport() {
	}

	private static final class Target {
		final String label;
		final LeagueGroups.Group group; // native target
		final TeamPanel.ExtraLeagueRow extra; // extra target

		Target(String label, LeagueGroups.Group g, TeamPanel.ExtraLeagueRow e) {
			this.label = label;
			this.group = g;
			this.extra = e;
		}

		public String toString() {
			return label;
		}
	}

	private static final class Source {
		final String label;
		final LeagueGroups.Group group;

		Source(String label, LeagueGroups.Group g) {
			this.label = label;
			this.group = g;
		}

		public String toString() {
			return label;
		}
	}

	/** Returns true when something was imported into the option file or the extra project. */
	static boolean show(Component parent, OptionFile of, OptionFile of2, TeamPanel teamPan, EmblemChooserDialog chooser) {
		if (of == null || of.fileName == null) {
			JOptionPane.showMessageDialog(parent, "Open an Option File first.");
			return false;
		}
		if (of2 == null || of2.fileName == null) {
			JOptionPane.showMessageDialog(parent, "Choose the source Option File first (File > Select... > Source).");
			return false;
		}
		final JComboBox<Source> srcBox = new JComboBox<Source>();
		LeagueGroups.Group[] sg = LeagueGroups.all(of2);
		for (int i = 0; i < sg.length; i++) {
			if (!sg[i].national && !sg[i].hidden() && !sg[i].empty()) {
				srcBox.addItem(new Source(LeagueGroups.name(of2, sg[i]) + "  (" + sg[i].size() + " clubs)", sg[i]));
			}
		}
		final JComboBox<Target> dstBox = new JComboBox<Target>();
		LeagueGroups.Group[] tg = LeagueGroups.all(of);
		for (int i = 0; i < tg.length; i++) {
			if (!tg[i].national && !tg[i].hidden() && !tg[i].empty()) {
				dstBox.addItem(new Target("Replace the clubs of: " + LeagueGroups.name(of, tg[i])
						+ "  (" + tg[i].size() + " clubs)", tg[i], null));
			}
		}
		List<TeamPanel.ExtraLeagueRow> extras = teamPan.extraLeagueRows();
		for (int i = 0; i < extras.size(); i++) {
			dstBox.addItem(new Target("New teams in created league: " + extras.get(i).league.name, null, extras.get(i)));
		}
		if (srcBox.getItemCount() == 0 || dstBox.getItemCount() == 0) {
			JOptionPane.showMessageDialog(parent, "No importable leagues found in the source or in this patch.");
			return false;
		}
		JPanel p = new JPanel(new java.awt.GridLayout(0, 1, 4, 4));
		p.add(new JLabel("Source league (from " + new File(of2.fileName).getName() + "):"));
		p.add(srcBox);
		p.add(new JLabel("Put its clubs into (kits, faces and emblems are copied with them):"));
		p.add(dstBox);
		if (JOptionPane.showConfirmDialog(parent, p, "Import from source", JOptionPane.OK_CANCEL_OPTION,
				JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
			return false;
		}
		Source src = (Source) srcBox.getSelectedItem();
		Target dst = (Target) dstBox.getSelectedItem();
		List<Integer> srcClubs = new ArrayList<Integer>();
		for (int c = src.group.from; c <= src.group.to && c < Clubs.total; c++) {
			srcClubs.add(Integer.valueOf(c));
		}
		int imported = 0;
		StringBuilder errs = new StringBuilder();
		if (dst.group != null) {
			List<Integer> dstClubs = new ArrayList<Integer>();
			for (int c = dst.group.from; c <= dst.group.to && c < Clubs.total; c++) {
				dstClubs.add(Integer.valueOf(c));
			}
			int n = Math.min(srcClubs.size(), dstClubs.size());
			if (JOptionPane.showConfirmDialog(parent, "Import " + n + " club(s) over the first " + n + " club(s) of '"
					+ dst.label.replace("Replace the clubs of: ", "") + "'? They are REPLACED.\n"
					+ "Use Tools > Teams & Leagues > Undo last League Pack import if needed.", "Import from source",
					JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) {
				return false;
			}
			byte[] snap = new byte[of.data.length];
			System.arraycopy(of.data, 0, snap, 0, of.data.length);
			LeaguePackIO.setUndo(snap, "source -> " + dst.label);
			for (int i = 0; i < n; i++) {
				try {
					File tmp = File.createTempFile("pes6src_", ".pes6team");
					try {
						TeamTransfer.export(of2, srcClubs.get(i).intValue(), tmp);
						TeamTransfer.importFromFile(of, dstClubs.get(i).intValue(), tmp, chooser);
						imported++;
					} finally {
						tmp.delete();
					}
				} catch (Exception ex) {
					errs.append("\n- ").append(Clubs.getName(of2, srcClubs.get(i).intValue())).append(": ").append(ex.getMessage());
				}
			}
			if (imported > 0) {
				teamPan.refreshAfterImport();
			}
		} else {
			PesLab6Project proj = dst.extra.project;
			PesLab6Project.League lg = dst.extra.league;
			int room = PesLab6Project.MAX_TEAMS_PER_LEAGUE - lg.teamIds.size();
			int n = Math.min(srcClubs.size(), room);
			if (n <= 0) {
				JOptionPane.showMessageDialog(parent, "League '" + lg.name + "' is full.");
				return false;
			}
			ExtraTeamEditPanel ep = teamPan.extraPanel();
			for (int i = 0; i < n; i++) {
				try {
					File tmp = File.createTempFile("pes6src_", ".pes6team");
					try {
						TeamTransfer.export(of2, srcClubs.get(i).intValue(), tmp);
						ep.importFileAsNewTeam(proj, lg, tmp);
						imported++;
					} finally {
						tmp.delete();
					}
				} catch (Exception ex) {
					errs.append("\n- ").append(Clubs.getName(of2, srcClubs.get(i).intValue())).append(": ").append(ex.getMessage());
				}
			}
			if (imported > 0) {
				ep.finishExtraImport(proj, "Imported " + imported + " team(s) from the source patch into '" + lg.name + "'.");
			}
		}
		JOptionPane.showMessageDialog(parent, "Imported " + imported + " of " + srcClubs.size() + " club(s)."
				+ (errs.length() > 0 ? "\nProblems:" + errs : ""), "Import from source",
				errs.length() > 0 ? JOptionPane.WARNING_MESSAGE : JOptionPane.INFORMATION_MESSAGE);
		return imported > 0;
	}
}
