package editor;

import java.awt.Component;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * Full League Pack (.pes6league) export/import with in-memory Undo snapshot.
 * Bundles all clubs of a league as .pes6team entries inside a ZIP archive.
 * Ported from FL-PES2021-EZ-EDITOR (v0.3.0).
 */
final class LeaguePackIO {

	private static byte[] undoSnapshot = null;
	private static String undoLabel = "";

	private LeaguePackIO() {
	}

	static void setUndo(byte[] snapshot, String label) {
		undoSnapshot = snapshot;
		undoLabel = label;
	}

	static boolean canUndo() {
		return undoSnapshot != null;
	}

	static boolean undoLastImport(Component parent, OptionFile of) {
		if (undoSnapshot == null || of == null || of.data == null) {
			JOptionPane.showMessageDialog(parent, "No league pack import to undo.");
			return false;
		}
		System.arraycopy(undoSnapshot, 0, of.data, 0, Math.min(undoSnapshot.length, of.data.length));
		String lbl = undoLabel;
		undoSnapshot = null;
		undoLabel = "";
		JOptionPane.showMessageDialog(parent, "Reverted league import: " + lbl + "\nRemember to save (File > Save).",
				"Undo League Pack", JOptionPane.INFORMATION_MESSAGE);
		return true;
	}

	static void exportLeagueDialog(Component parent, OptionFile of) {
		if (of == null || of.fileName == null) {
			JOptionPane.showMessageDialog(parent, "Open an option file first.");
			return;
		}
		ExeLeagues ex = ExeLeagues.read(ExeLeagues.exeOf(of));
		if (!ex.ok()) {
			JOptionPane.showMessageDialog(parent, "Could not read leagues from PES6.exe: " + ex.problem,
					"Export League Pack", JOptionPane.WARNING_MESSAGE);
			return;
		}
		String[] leagueNames = LeagueSizes.names(of);
		String[] choices = new String[LeagueSizes.LEAGUES];
		for (int i = 0; i < choices.length; i++) {
			String n = (leagueNames[i] != null && leagueNames[i].length() > 0) ? leagueNames[i] : LeagueSizes.KEY[i];
			choices[i] = n + " (" + LeagueSizes.count(ex.club, i) + " clubs)";
		}
		Object picked = JOptionPane.showInputDialog(parent, "Select league to export:", "Export League Pack (.pes6league)",
				JOptionPane.QUESTION_MESSAGE, null, choices, choices[0]);
		if (picked == null) {
			return;
		}
		int leagueIdx = 0;
		for (int i = 0; i < choices.length; i++) {
			if (choices[i].equals(picked)) {
				leagueIdx = i;
				break;
			}
		}
		List<Integer> clubs = new ArrayList<Integer>();
		for (int c = 0; c < Clubs.total; c++) {
			if (ex.club[c] == leagueIdx) {
				clubs.add(Integer.valueOf(c));
			}
		}
		if (clubs.isEmpty()) {
			JOptionPane.showMessageDialog(parent, "Selected league has 0 clubs.");
			return;
		}

		JFileChooser fc = new JFileChooser();
		fc.setFileFilter(new FileNameExtensionFilter("PES 6 League Pack (*.pes6league)", "pes6league"));
		String safeName = choices[leagueIdx].replaceAll("[^A-Za-z0-9_-]+", "_");
		fc.setSelectedFile(new File(safeName + ".pes6league"));
		if (fc.showSaveDialog(parent) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		File out = fc.getSelectedFile();
		if (!out.getName().toLowerCase().endsWith(".pes6league")) {
			out = new File(out.getParentFile(), out.getName() + ".pes6league");
		}
		try {
			int n = exportLeagueZip(of, leagueNames[leagueIdx] != null ? leagueNames[leagueIdx] : LeagueSizes.KEY[leagueIdx], clubs, out);
			JOptionPane.showMessageDialog(parent,
					"Exported " + n + " club(s) to:\n" + out.getAbsolutePath(),
					"Export League Pack", JOptionPane.INFORMATION_MESSAGE);
		} catch (IOException ex2) {
			JOptionPane.showMessageDialog(parent, "Export failed: " + ex2.getMessage(),
					"Export League Pack", JOptionPane.ERROR_MESSAGE);
		}
	}

	/** Exports the given club indices (the clubs under one league header) as a .pes6league pack. */
	static void exportClubsDialog(Component parent, OptionFile of, String leagueName, List<Integer> clubs) {
		if (of == null || of.fileName == null || clubs == null || clubs.isEmpty()) {
			JOptionPane.showMessageDialog(parent, "This league has no clubs to export.");
			return;
		}
		JFileChooser fc = new JFileChooser(TeamTransfer.loadDirPref("lastDir.teamExport", "lastDir.of"));
		fc.setFileFilter(new FileNameExtensionFilter("PES 6 League Pack (*.pes6league)", "pes6league"));
		fc.setSelectedFile(new File(fc.getCurrentDirectory(), leagueName.replaceAll("[^A-Za-z0-9_-]+", "_") + ".pes6league"));
		if (fc.showSaveDialog(parent) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		File out = fc.getSelectedFile();
		if (!out.getName().toLowerCase().endsWith(".pes6league")) {
			out = new File(out.getParentFile(), out.getName() + ".pes6league");
		}
		TeamTransfer.saveDirPref("lastDir.teamExport", out.getParentFile());
		try {
			int n = exportLeagueZip(of, leagueName, clubs, out);
			JOptionPane.showMessageDialog(parent, "Exported " + n + " club(s) to:\n" + out.getAbsolutePath(),
					"Export League Pack", JOptionPane.INFORMATION_MESSAGE);
		} catch (IOException ex) {
			JOptionPane.showMessageDialog(parent, "Export failed: " + ex.getMessage(),
					"Export League Pack", JOptionPane.ERROR_MESSAGE);
		}
	}

	/** Imports a .pes6league pack over the given club indices (the clubs under one league header), in order. */
	static boolean importIntoClubsDialog(Component parent, OptionFile of, EmblemChooserDialog chooser,
			String leagueName, List<Integer> targetClubs) {
		if (of == null || of.fileName == null || targetClubs == null || targetClubs.isEmpty()) {
			JOptionPane.showMessageDialog(parent, "This league has no clubs to import over.");
			return false;
		}
		JFileChooser fc = new JFileChooser(TeamTransfer.loadDirPref("lastDir.teamExport", "lastDir.of"));
		fc.setFileFilter(new FileNameExtensionFilter("PES 6 League Pack (*.pes6league)", "pes6league"));
		if (fc.showOpenDialog(parent) != JFileChooser.APPROVE_OPTION) {
			return false;
		}
		File packFile = fc.getSelectedFile();
		TeamTransfer.saveDirPref("lastDir.teamExport", packFile.getParentFile());
		try {
			Properties meta = readLeagueMeta(packFile);
			if (!"PES6.LeaguePack.v1".equals(meta.getProperty("format", ""))) {
				JOptionPane.showMessageDialog(parent, "Unsupported league pack format: " + meta.getProperty("format", "(none)"),
						"Import League Pack", JOptionPane.ERROR_MESSAGE);
				return false;
			}
			int count = Integer.parseInt(meta.getProperty("club.count", "0"));
			int limit = Math.min(count, targetClubs.size());
			if (JOptionPane.showConfirmDialog(parent,
					"Import " + limit + " of " + count + " club(s) from '" + meta.getProperty("league.name", packFile.getName())
							+ "' over the first " + limit + " club(s) of '" + leagueName + "' (they are REPLACED)?\n"
							+ "Use Tools > Teams & Leagues > Undo last League Pack import if needed.",
					"Import League Pack", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) {
				return false;
			}
			undoSnapshot = new byte[of.data.length];
			System.arraycopy(of.data, 0, undoSnapshot, 0, of.data.length);
			undoLabel = meta.getProperty("league.name", packFile.getName()) + " -> " + leagueName;
			int imported = 0;
			for (int i = 0; i < limit; i++) {
				String entryFile = meta.getProperty("club." + i + ".file");
				if (entryFile == null) {
					continue;
				}
				File tmp = extractZipEntry(packFile, entryFile);
				if (tmp == null) {
					continue;
				}
				try {
					TeamTransfer.importFromFile(of, targetClubs.get(i).intValue(), tmp, chooser);
					imported++;
				} finally {
					tmp.delete();
				}
			}
			JOptionPane.showMessageDialog(parent, "Imported " + imported + " of " + count + " club(s) into " + leagueName + ".",
					"Import League Pack", JOptionPane.INFORMATION_MESSAGE);
			return imported > 0;
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(parent, "Import failed: " + ex.getMessage(),
					"Import League Pack", JOptionPane.ERROR_MESSAGE);
			return false;
		}
	}

	static int exportLeagueZip(OptionFile of, String leagueName, List<Integer> clubs, File out) throws IOException {
		Properties meta = new Properties();
		meta.setProperty("format", "PES6.LeaguePack.v1");
		meta.setProperty("league.name", leagueName);
		meta.setProperty("club.count", String.valueOf(clubs.size()));

		ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(out));
		try {
			for (int i = 0; i < clubs.size(); i++) {
				int c = clubs.get(i).intValue();
				String cname = Clubs.getName(of, c);
				meta.setProperty("club." + i + ".name", cname);
				String entryName = String.format("clubs/%02d_%s.pes6team", i, cname.replaceAll("[^A-Za-z0-9_-]+", "_"));
				meta.setProperty("club." + i + ".file", entryName);

				File tmp = File.createTempFile("pes6team_", ".pes6team");
				try {
					TeamTransfer.export(of, c, tmp);
					zos.putNextEntry(new ZipEntry(entryName));
					copyFileToStream(tmp, zos);
					zos.closeEntry();
				} finally {
					tmp.delete();
				}
			}
			zos.putNextEntry(new ZipEntry("league.properties"));
			ByteArrayOutputStream baos = new ByteArrayOutputStream();
			meta.store(baos, "PES 6 Editor AIo League Pack");
			zos.write(baos.toByteArray());
			zos.closeEntry();
		} finally {
			zos.close();
		}
		return clubs.size();
	}

	static boolean importLeagueDialog(Component parent, OptionFile of, EmblemChooserDialog chooser) {
		if (of == null || of.fileName == null) {
			JOptionPane.showMessageDialog(parent, "Open an option file first.");
			return false;
		}
		JFileChooser fc = new JFileChooser();
		fc.setFileFilter(new FileNameExtensionFilter("PES 6 League Pack (*.pes6league)", "pes6league"));
		if (fc.showOpenDialog(parent) != JFileChooser.APPROVE_OPTION) {
			return false;
		}
		File packFile = fc.getSelectedFile();
		try {
			Properties meta = readLeagueMeta(packFile);
			String fmt = meta.getProperty("format", "");
			if (!"PES6.LeaguePack.v1".equals(fmt)) {
				JOptionPane.showMessageDialog(parent, "Unsupported league pack format: " + fmt,
						"Import League Pack", JOptionPane.ERROR_MESSAGE);
				return false;
			}
			int count = Integer.parseInt(meta.getProperty("club.count", "0"));
			String lname = meta.getProperty("league.name", packFile.getName());

			ExeLeagues ex = ExeLeagues.read(ExeLeagues.exeOf(of));
			if (!ex.ok()) {
				JOptionPane.showMessageDialog(parent, "Could not read leagues from PES6.exe: " + ex.problem,
						"Import League Pack", JOptionPane.WARNING_MESSAGE);
				return false;
			}
			String[] leagueNames = LeagueSizes.names(of);
			String[] choices = new String[LeagueSizes.LEAGUES];
			for (int i = 0; i < choices.length; i++) {
				String n = (leagueNames[i] != null && leagueNames[i].length() > 0) ? leagueNames[i] : LeagueSizes.KEY[i];
				choices[i] = n + " (" + LeagueSizes.count(ex.club, i) + " clubs)";
			}
			Object picked = JOptionPane.showInputDialog(parent,
					"Import '" + lname + "' (" + count + " clubs) into target league:",
					"Import League Pack", JOptionPane.QUESTION_MESSAGE, null, choices, choices[0]);
			if (picked == null) {
				return false;
			}
			int targetLeague = 0;
			for (int i = 0; i < choices.length; i++) {
				if (choices[i].equals(picked)) {
					targetLeague = i;
					break;
				}
			}
			List<Integer> targetClubs = new ArrayList<Integer>();
			for (int c = 0; c < Clubs.total; c++) {
				if (ex.club[c] == targetLeague) {
					targetClubs.add(Integer.valueOf(c));
				}
			}

			// Save Undo snapshot before mutating OptionFile
			undoSnapshot = new byte[of.data.length];
			System.arraycopy(of.data, 0, undoSnapshot, 0, of.data.length);
			undoLabel = lname + " -> " + choices[targetLeague];

			int imported = 0;
			int limit = Math.min(count, targetClubs.size());
			for (int i = 0; i < limit; i++) {
				String entryFile = meta.getProperty("club." + i + ".file");
				if (entryFile == null) {
					continue;
				}
				File tmp = extractZipEntry(packFile, entryFile);
				if (tmp == null) {
					continue;
				}
				try {
					TeamTransfer.importFromFile(of, targetClubs.get(i).intValue(), tmp, chooser);
					imported++;
				} finally {
					tmp.delete();
				}
			}
			JOptionPane.showMessageDialog(parent,
					"Imported " + imported + " of " + count + " club(s) into " + choices[targetLeague]
							+ ".\nUse Tools > Teams & Leagues > Undo last League Pack import if needed.",
					"Import League Pack", JOptionPane.INFORMATION_MESSAGE);
			return imported > 0;
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(parent, "Import failed: " + ex.getMessage(),
					"Import League Pack", JOptionPane.ERROR_MESSAGE);
			return false;
		}
	}

	static Properties readLeagueMeta(File zipFile) throws IOException {
		Properties p = new Properties();
		java.util.zip.ZipFile zf = new java.util.zip.ZipFile(zipFile);
		try {
			ZipEntry ze = zf.getEntry("league.properties");
			if (ze != null) {
				InputStream in = zf.getInputStream(ze);
				try {
					p.load(in);
				} finally {
					in.close();
				}
			}
		} finally {
			zf.close();
		}
		return p;
	}

	/** Extracts one entry to a temp file. Random access: big packs (hundreds of MB) are not read from the start each time. */
	static File extractZipEntry(File zipFile, String name) throws IOException {
		java.util.zip.ZipFile zf = new java.util.zip.ZipFile(zipFile);
		try {
			ZipEntry ze = zf.getEntry(name);
			if (ze == null) {
				return null;
			}
			File tmp = File.createTempFile("pes6league_club_", ".pes6team");
			InputStream in = zf.getInputStream(ze);
			try {
				java.nio.file.Files.copy(in, tmp.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			} finally {
				in.close();
			}
			return tmp;
		} finally {
			zf.close();
		}
	}

	static void copyFileToStream(File src, ZipOutputStream out) throws IOException {
		InputStream in = new FileInputStream(src);
		try {
			byte[] buf = new byte[8192];
			int r;
			while ((r = in.read(buf)) > 0) {
				out.write(buf, 0, r);
			}
		} finally {
			in.close();
		}
	}
}
