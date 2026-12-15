package editor;

import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import java.awt.image.WritableRaster;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import javax.imageio.ImageIO;
import javax.swing.JCheckBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * Export / import of a whole team (name, emblem, colours, OF kits, tactics,
 * squad with full player data and numbers, plus the kitserver GDB faces, hair,
 * boots, skins and kit folder) as a ".pes6team" package. The package can be
 * imported into any club slot of any PES 6 option file, from any patch.
 */
public final class TeamTransfer {

	static final String EXT = "pes6team";
	private static final int FORMAT = 1;
	static final String[] CATS = { "faces", "hair", "boots", "skins" };

	private TeamTransfer() {
	}

	// ------------------------------------------------------------ addresses

	static boolean isClub(int listIndex) {
		return listIndex < Clubs.total;
	}

	static int squadIndex(int listIndex) {
		return isClub(listIndex) ? listIndex + 73 : listIndex - Clubs.total;
	}

	static int formIndex(int listIndex) {
		return isClub(listIndex) ? listIndex + 64 : listIndex - Clubs.total;
	}

	static int squadSize(int listIndex) {
		return isClub(listIndex) ? 32 : 23;
	}

	static int slotAdr(int s) {
		return s < 73 ? Squads.slot23 + s * 46 : Squads.slot32 + (s - 73) * 64;
	}

	static int numAdr(int s) {
		return s < 73 ? Squads.num23 + s * 23 : Squads.num32 + (s - 73) * 32;
	}

	static int kitAdr(int listIndex) {
		return isClub(listIndex) ? Kits.startAdrC + Kits.sizeC * listIndex : Kits.startAdrN + Kits.sizeN
				* (listIndex - Clubs.total);
	}

	static int kitSize(int listIndex) {
		return isClub(listIndex) ? Kits.sizeC : Kits.sizeN;
	}

	static int playerAdr(int id) {
		return id >= Player.firstEdit ? Player.startAdrE + (id - Player.firstEdit) * 124 : Player.startAdr
				+ id * 124;
	}

	static int u16(byte[] d, int a) {
		return (d[a] & 0xFF) | ((d[a + 1] & 0xFF) << 8);
	}

	static boolean validId(int id) {
		return (id > 0 && id < Player.total)
				|| (id >= Player.firstEdit && id < Player.firstEdit + Player.totalEdit);
	}

	// ------------------------------------------------------------ export

	static void exportTeam(Component parent, OptionFile of, int listIndex) {
		String name = teamName(of, listIndex);
		JFileChooser ch = new JFileChooser(loadDirPref("lastDir.teamExport", DIR_KEY));
		ch.setDialogTitle("Export " + name);
		ch.setFileFilter(new FileNameExtensionFilter("PES 6 team (*." + EXT + ")", EXT));
		ch.setSelectedFile(new File(ch.getCurrentDirectory(), ascii(name) + "." + EXT));
		if (ch.showSaveDialog(parent) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		File f = ch.getSelectedFile();
		if (!f.getName().toLowerCase().endsWith("." + EXT)) {
			f = new File(f.getParentFile(), f.getName() + "." + EXT);
		}
		if (f.exists()
				&& JOptionPane.showConfirmDialog(parent, f.getName() + " already exists. Replace it?",
						"Export team", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
			return;
		}
		saveDirPref("lastDir.teamExport", f.getParentFile());
		saveDirPref(DIR_KEY, f.getParentFile());
		try {
			String report = export(of, listIndex, f);
			JOptionPane.showMessageDialog(parent, report, "Team exported",
					JOptionPane.INFORMATION_MESSAGE);
		} catch (Exception e) {
			e.printStackTrace();
			JOptionPane.showMessageDialog(parent, "Could not export:\n" + e, "Export team",
					JOptionPane.ERROR_MESSAGE);
		}
	}

	/** Writes the package; returns a short report. */
	static String export(OptionFile of, int li, File out) throws IOException {
		PatchConfig pc = PatchConfig.get(of);
		GdbAssets gdb = pc.gdb();
		int s = squadIndex(li);
		int size = squadSize(li);
		Squads.fixForm(of, s, true);

		Properties p = new Properties();
		p.setProperty("format", String.valueOf(FORMAT));
		p.setProperty("kind", isClub(li) ? "club" : "national");
		p.setProperty("name", teamName(of, li));
		if (isClub(li)) {
			p.setProperty("abv", Clubs.getAbv(of, li));
		}
		p.setProperty("group", pc.group(of, li));
		p.setProperty("source.listIndex", String.valueOf(li));
		p.setProperty("source.optionFile", pc.optionFile() == null ? "" : pc.optionFile().getAbsolutePath());
		p.setProperty("source.game", pc.gameDir() == null ? "" : pc.gameDir().getAbsolutePath());
		p.setProperty("exported", new SimpleDateFormat("yyyy-MM-dd HH:mm").format(new Date()));
		p.setProperty("squadSize", String.valueOf(size));

		Map<String, byte[]> files = new LinkedHashMap<String, byte[]>();
		if (isClub(li)) {
			files.put("of/club.bin", Arrays.copyOfRange(of.data, Clubs.startAdr + li * Clubs.size,
					Clubs.startAdr + (li + 1) * Clubs.size));
		}
		files.put("of/kit.bin", Arrays.copyOfRange(of.data, kitAdr(li), kitAdr(li) + kitSize(li)));
		int fa = Formations.startAdr + formIndex(li) * Formations.size;
		files.put("of/formation.bin", Arrays.copyOfRange(of.data, fa, fa + Formations.size));
		files.put("of/slots.bin", Arrays.copyOfRange(of.data, slotAdr(s), slotAdr(s) + size * 2));
		files.put("of/numbers.bin", Arrays.copyOfRange(of.data, numAdr(s), numAdr(s) + size));

		int players = 0, assets = 0, callnames = 0;
		Set<String> stored = new HashSet<String>();
		for (int k = 0; k < size; k++) {
			int id = u16(of.data, slotAdr(s) + k * 2);
			if (!validId(id)) {
				continue;
			}
			players++;
			p.setProperty("player." + k + ".id", String.valueOf(id));
			p.setProperty("player." + k + ".name", new Player(of, id, 0).name);
			files.put("players/" + k + ".bin", Arrays.copyOfRange(of.data, playerAdr(id), playerAdr(id) + 124));
			byte[] call = CallnameSounds.recording(of, CallnameList.get(of, id));
			if (call != null) {
				files.put("callname/" + k + ".adx", call);
				p.setProperty("player." + k + ".callname", String.valueOf(CallnameList.get(of, id)));
				callnames++;
			}
			if (!gdb.ok()) {
				continue;
			}
			for (int c = 0; c < CATS.length; c++) {
				String rel = gdb.mapped(CATS[c], id);
				if (rel != null && storeFile(files, stored, gdb, CATS[c], rel)) {
					p.setProperty("player." + k + "." + CATS[c], clean(rel));
					assets++;
				}
			}
			String gloves = gdb.mapped2("skins", id);
			if (gloves != null && storeFile(files, stored, gdb, "skins", gloves)) {
				p.setProperty("player." + k + ".gloves", clean(gloves));
			}
		}
		p.setProperty("players", String.valueOf(players));

		// kit folder (kitserver uni)
		int kitFiles = 0;
		if (gdb.ok()) {
			int kid = PatchConfig.kitId(li);
			String rel = gdb.mapped("uni", kid);
			File dir = gdb.resolve("uni", rel);
			if (dir != null && dir.isDirectory()) {
				p.setProperty("kit.folder", clean(rel));
				kitFiles = addTree(files, "gdb/uni/", dir, "");
			}
		}
		p.setProperty("kit.files", String.valueOf(kitFiles));

		// emblem
		if (isClub(li)) {
			BufferedImage emb = emblemImage(of, li);
			if (emb != null) {
				ByteArrayOutputStream b = new ByteArrayOutputStream();
				ImageIO.write(emb, "png", b);
				files.put("emblem.png", b.toByteArray());
			}
		}

		// chant (five sounds; which one a team uses is in PES6.exe)
		int chantParts = 0;
		ChantTable ct = ChantTable.of(of);
		if (ct.ok()) {
			int ref = ct.get(PatchConfig.kitId(li));
			if (ChantTable.plausible(ref)) {
				byte[][] parts = Chants.read(of, ref);
				for (int i = 0; i < parts.length; i++) {
					if (parts[i] != null) {
						files.put("chant/" + (i + 1) + ".adx", parts[i]);
						chantParts++;
					}
				}
				if (chantParts > 0) {
					p.setProperty("chant.source", GameSounds.describe(of, ref));
				}
			}
		}
		p.setProperty("chant.parts", String.valueOf(chantParts));

		ByteArrayOutputStream pb = new ByteArrayOutputStream();
		p.store(pb, "PES Editor AIo team package");
		ZipOutputStream z = new ZipOutputStream(new FileOutputStream(out));
		try {
			z.putNextEntry(new ZipEntry("team.properties"));
			z.write(pb.toByteArray());
			z.closeEntry();
			for (Map.Entry<String, byte[]> e : files.entrySet()) {
				z.putNextEntry(new ZipEntry(e.getKey()));
				z.write(e.getValue());
				z.closeEntry();
			}
		} finally {
			z.close();
		}
		return teamName(of, li) + " exported to:\n" + out.getAbsolutePath() + "\n\n" + players
				+ " players, " + assets + " face/hair/boots/skin files, " + kitFiles
				+ " kit files" + (files.containsKey("emblem.png") ? ", emblem" : "")
				+ (chantParts > 0 ? ", chant (" + chantParts + " sounds)" : "")
				+ (callnames > 0 ? ", " + callnames + " callname sounds" : "")
				+ (gdb.ok() ? "" : "\n\n(No GDB set up: only the option file data was exported.)");
	}

	static boolean storeFile(Map<String, byte[]> files, Set<String> stored, GdbAssets gdb,
			String cat, String rel) throws IOException {
		String key = "gdb/" + cat + "/" + clean(rel);
		if (stored.contains(key)) {
			return true;
		}
		File f = gdb.resolve(cat, rel);
		if (f == null || !f.isFile()) {
			return false;
		}
		files.put(key, GdbAssets.readAll(f));
		stored.add(key);
		// kitserver HD faces/hair: "<name>.png" next to the .bin holds the real
		// texture (the texture inside the .bin is often only a placeholder)
		File png = GdbAssets.companionPng(f);
		if (png != null) {
			files.put(pngKey(key), GdbAssets.readAll(png));
		}
		return true;
	}

	/** Zip entry of the HD texture that goes with a .bin entry. */
	static String pngKey(String binKey) {
		int dot = binKey.lastIndexOf('.');
		return (dot > binKey.lastIndexOf('/') ? binKey.substring(0, dot) : binKey) + ".png";
	}

	/** Same path with the extension changed to .png. */
	static File pngFile(File bin) {
		String n = bin.getName();
		int dot = n.lastIndexOf('.');
		return new File(bin.getParentFile(), (dot > 0 ? n.substring(0, dot) : n) + ".png");
	}

	/** Copies a .bin and, if the package has it, its HD .png. */
	private static boolean copyWithPng(Package pk, String entry, File dest) throws IOException {
		if (!copyOut(pk, entry, dest)) {
			return false;
		}
		if (entry.toLowerCase().endsWith(".bin")) {
			copyOut(pk, pngKey(entry), pngFile(dest));
		}
		return true;
	}

	static int addTree(Map<String, byte[]> files, String prefix, File dir, String rel)
			throws IOException {
		int n = 0;
		File[] list = dir.listFiles();
		if (list == null) {
			return 0;
		}
		Arrays.sort(list);
		for (int i = 0; i < list.length; i++) {
			String r = rel.length() == 0 ? list[i].getName() : rel + "/" + list[i].getName();
			if (list[i].isDirectory()) {
				n += addTree(files, prefix, list[i], r);
			} else if (list[i].length() < (32 << 20)) {
				files.put(prefix + r, GdbAssets.readAll(list[i]));
				n++;
			}
		}
		return n;
	}

	/** Emblem of a club as seen in this patch (edited OF emblem or game emblem). */
	static BufferedImage emblemImage(OptionFile of, int club) {
		int f = Clubs.getEmblem(of, club);
		java.awt.Image img = null;
		if (f >= Clubs.firstFlag && f < Clubs.firstFlag + 150) {
			img = Emblems.getImage(of, f - Clubs.firstFlag);
		} else {
			img = PatchConfig.get(of).emblem(f);
		}
		if (img == null) {
			return null;
		}
		BufferedImage b = new BufferedImage(img.getWidth(null), img.getHeight(null),
				BufferedImage.TYPE_INT_ARGB);
		b.getGraphics().drawImage(img, 0, 0, null);
		return b;
	}

	static String teamName(OptionFile of, int li) {
		if (isClub(li)) {
			return Clubs.getName(of, li);
		}
		return TeamNames.national(of, li - Clubs.total);
	}

	// ------------------------------------------------------------ import

	/** Asks for a package and imports it into list position li. */
	static boolean importTeam(Component parent, OptionFile of, int li, EmblemChooserDialog chooser) {
		JFileChooser ch = new JFileChooser(loadDirPref("lastDir.teamImport", DIR_KEY));
		ch.setDialogTitle("Import team into the slot of " + teamName(of, li));
		ch.setFileFilter(new FileNameExtensionFilter("PES 6 team (*." + EXT + ")", EXT));
		if (ch.showOpenDialog(parent) != JFileChooser.APPROVE_OPTION) {
			return false;
		}
		saveDirPref("lastDir.teamImport", ch.getSelectedFile().getParentFile());
		saveDirPref(DIR_KEY, ch.getSelectedFile().getParentFile());
		Package pk;
		try {
			pk = Package.read(ch.getSelectedFile());
		} catch (Exception e) {
			JOptionPane.showMessageDialog(parent, "Not a valid team package:\n" + e,
					"Import team", JOptionPane.ERROR_MESSAGE);
			return false;
		}
		if (pk.club != isClub(li)) {
			JOptionPane.showMessageDialog(parent, pk.club ? "The package is a club: import it over a club."
					: "The package is a national team: import it over a national team.", "Import team",
					JOptionPane.WARNING_MESSAGE);
			return false;
		}
		PatchConfig pc = PatchConfig.get(of);
		GdbAssets gdb = pc.gdb();
		int s = squadIndex(li);
		Alloc alloc = allocate(of, s, squadSize(li), pk.playerSlots().size());
		JCheckBox cbGdb = new JCheckBox("Copy faces, hair, boots and skins to the GDB of this patch", gdb.ok());
		JCheckBox cbKit = new JCheckBox("Copy the kit folder (kitserver)", gdb.ok() && pk.kitFiles > 0);
		JCheckBox cbEmb = new JCheckBox("Import the emblem", pk.club && pk.emblem != null);
		JCheckBox cbStad = new JCheckBox("Keep the current stadium of the slot", true);
		boolean hasChant = pk.file("chant/1.adx") != null || pk.file("chant/2.adx") != null
				|| pk.file("chant/3.adx") != null || pk.file("chant/4.adx") != null || pk.file("chant/5.adx") != null;
		ChantTable chantTable = ChantTable.of(of);
		JCheckBox cbChant = new JCheckBox("Bring its chant (crowd songs; PES6.exe + afs2fs files)",
				hasChant && chantTable.ok());
		cbChant.setEnabled(hasChant && chantTable.ok());
		if (hasChant && !chantTable.ok()) {
			cbChant.setToolTipText(chantTable.problem);
		}
		cbGdb.setEnabled(gdb.ok());
		cbKit.setEnabled(gdb.ok() && pk.kitFiles > 0);
		cbEmb.setEnabled(pk.club && pk.emblem != null);
		cbStad.setEnabled(pk.club);
		JPanel panel = new JPanel(new GridLayout(0, 1));
		panel.add(new JLabel("Import " + pk.name + (pk.group.length() > 0 ? " (" + pk.group + ")" : "")
				+ " into the slot of " + teamName(of, li) + "."));
		panel.add(new JLabel(pk.playerSlots().size() + " players. Name, abbreviation, colours,"
				+ " kits, tactics and squad are replaced."));
		panel.add(new JLabel("Players: " + alloc.describe()));
		if (!gdb.ok()) {
			panel.add(new JLabel("This patch has no GDB set up: only the option file data is imported."));
		}
		panel.add(cbGdb);
		panel.add(cbKit);
		panel.add(cbEmb);
		panel.add(cbStad);
		panel.add(cbChant);
		panel.add(new JLabel("Changes go into the option file when you save (File > Save). "
				+ "Modified map.txt files are backed up."));
		if (alloc.missing > 0) {
			JOptionPane.showMessageDialog(parent, "Not enough free player IDs: missing "
					+ alloc.missing + ".", "Import team", JOptionPane.ERROR_MESSAGE);
			return false;
		}
		if (alloc.freeAgents > 0) {
			panel.add(new JLabel("Note: " + alloc.freeAgents
					+ " free agents (players without a team) of the patch will be used to make room."));
		}
		if (JOptionPane.showConfirmDialog(parent, panel, "Import team", JOptionPane.OK_CANCEL_OPTION,
				JOptionPane.QUESTION_MESSAGE) != JOptionPane.OK_OPTION) {
			return false;
		}
		try {
			String report = apply(of, li, pk, alloc, cbGdb.isSelected(), cbKit.isSelected(),
					cbEmb.isSelected(), cbStad.isSelected(), chooser);
			String calls = importCallnames(of, li, pk);
			if (calls.length() > 0) {
				int k = report.lastIndexOf("\nRemember");
				report = k >= 0 ? report.substring(0, k) + calls + report.substring(k) : report + "\n" + calls;
			}
			if (cbChant.isSelected()) {
				String c = Chants.importPackage(parent, of, li, pk);
				int k = report.lastIndexOf("\nRemember");
				report = k >= 0 ? report.substring(0, k) + c + report.substring(k) : report + "\n" + c;
			}
			JOptionPane.showMessageDialog(parent, report, "Team imported", JOptionPane.INFORMATION_MESSAGE);
			return true;
		} catch (Exception e) {
			e.printStackTrace();
			JOptionPane.showMessageDialog(parent, "Import error:\n" + e, "Import team",
					JOptionPane.ERROR_MESSAGE);
			return true;
		}
	}

	/** Non-interactive import of a .pes6team file into list position li (used by LeaguePackIO). */
	static String importFromFile(OptionFile of, int li, File file, EmblemChooserDialog chooser) throws IOException {
		Package pk = Package.read(file);
		if (pk.club != isClub(li)) {
			throw new IOException("Team type mismatch for " + pk.name);
		}
		GdbAssets gdb = PatchConfig.get(of).gdb();
		Alloc alloc = allocate(of, squadIndex(li), squadSize(li), pk.playerSlots().size());
		if (alloc.missing > 0) {
			throw new IOException("Not enough free player IDs for " + pk.name + " (missing " + alloc.missing + ")");
		}
		String report = apply(of, li, pk, alloc, gdb.ok(), gdb.ok() && pk.kitFiles > 0,
				pk.club && pk.emblem != null, true, chooser);
		importCallnames(of, li, pk);
		return report;
	}

	/**
	 * Callname sounds of the imported players: put in where this patch has
	 * no sound at their number (or at a free number). Players are in the
	 * squad slot they had in the package.
	 */
	static String importCallnames(OptionFile of, int li, Package pk) {
		CallnameSounds cs = new CallnameSounds(ExeLeagues.stamp());
		int s = squadIndex(li);
		try {
			for (int k = 0; k < squadSize(li); k++) {
				byte[] adx = pk.file("callname/" + k + ".adx");
				String v = pk.props.getProperty("player." + k + ".callname");
				if (adx == null || v == null) {
					continue;
				}
				int id = u16(of.data, slotAdr(s) + k * 2);
				if (validId(id)) {
					cs.bring(of, id, adx, Integer.parseInt(v.trim()));
				}
			}
		} catch (Exception e) {
			return "Callname sounds: " + e.getMessage() + "\n";
		}
		return cs.report();
	}

	/** The player ids chosen for the imported players. */
	static final class Alloc {
		List<Integer> ids = new ArrayList<Integer>();
		int reused, unused, freeAgents, mlUnsafe, missing;

		String describe() {
			StringBuilder b = new StringBuilder();
			b.append(reused).append(" replace current players of the slot");
			if (unused > 0) {
				b.append(", ").append(unused).append(" use free IDs (empty slots or duplicate copies)");
			}
			if (freeAgents > 0) {
				b.append(", ").append(freeAgents).append(" replace players without a team (the weakest)");
			}
			if (mlUnsafe > 0) {
				b.append(", ").append(mlUnsafe).append(" in IDs 4784-4999 (no other free ID left: they lose their stats in Master League)");
			}
			return b.toString();
		}
	}

	/** Ids referenced by any squad except squad s. */
	static Set<Integer> referenced(OptionFile of, int except) {
		Set<Integer> r = new HashSet<Integer>();
		for (int t = 0; t < 221; t++) {
			if (t == except) {
				continue;
			}
			int n = t < 73 ? 23 : 32;
			int a = slotAdr(t);
			for (int k = 0; k < n; k++) {
				int id = u16(of.data, a + k * 2);
				if (id != 0) {
					r.add(id);
				}
			}
		}
		return r;
	}

	/**
	 * Free native player ids for a team that has no squad of its own (a team of a created league):
	 * same rules as allocate(), ids in extraUsed (taken by other created teams) are skipped.
	 */
	static Alloc allocateFree(OptionFile of, Set<Integer> extraUsed, int needed) {
		Alloc al = new Alloc();
		Set<Integer> used = referenced(of, -1);
		used.addAll(extraUsed);
		Set<Integer> taken = new HashSet<Integer>();
		Set<Integer> dup = MasterLeagueFix.duplicates(of, used);
		for (int id : MasterLeagueFix.orderedFreeIds(of, new HashSet<Integer>(used), needed)) {
			if (!used.contains(id) && taken.add(id) && al.ids.size() < needed) {
				al.ids.add(id);
				if (MasterLeagueFix.isEmpty(of, id) || dup.contains(id)) {
					al.unused++;
				} else {
					al.freeAgents++;
				}
			}
		}
		al.missing = needed - al.ids.size();
		return al;
	}

	static Alloc allocate(OptionFile of, int s, int size, int needed) {
		Alloc al = new Alloc();
		Set<Integer> used = referenced(of, s);
		Set<Integer> taken = new HashSet<Integer>();
		int a = slotAdr(s);
		for (int k = 0; k < size && al.ids.size() < needed; k++) {
			int id = u16(of.data, a + k * 2);
			// Avoid reusing reserved unused slots (4784..4999) which break stats in Master League
			if (validId(id) && id < Player.firstUnused && !used.contains(id) && taken.add(id)) {
				al.ids.add(id);
				al.reused++;
			}
		}
		Set<Integer> own = new HashSet<Integer>();
		for (int k = 0; k < size; k++) {
			own.add(u16(of.data, a + k * 2));
		}
		// Safe unattached slots (< 4414) so players keep their stats in Master League: empty
		// slots and duplicate free agents first (nothing lost), then the weakest free agents
		Set<Integer> skip = new HashSet<Integer>(own);
		skip.addAll(taken);
		Set<Integer> dup = MasterLeagueFix.duplicates(of, referenced(of, -1));
		for (int id : MasterLeagueFix.orderedFreeIds(of, skip, needed - al.ids.size())) {
			if (!used.contains(id) && taken.add(id)) {
				al.ids.add(id);
				if (MasterLeagueFix.isEmpty(of, id) || dup.contains(id)) {
					al.unused++;
				} else {
					al.freeAgents++;
				}
			}
		}
		// Last resort only if zero safe slots remain
		for (int id = Player.firstUnused; id < Player.total && al.ids.size() < needed; id++) {
			if (!used.contains(id) && !own.contains(id) && taken.add(id)) {
				al.ids.add(id);
				al.mlUnsafe++;
			}
		}
		al.missing = needed - al.ids.size();
		return al;
	}

	static String apply(OptionFile of, int li, Package pk, Alloc alloc, boolean doGdb, boolean doKit,
			boolean doEmblem, boolean keepStadium, EmblemChooserDialog chooser) throws IOException {
		PatchConfig pc = PatchConfig.get(of);
		GdbAssets gdb = pc.gdb();
		int s = squadIndex(li);
		int size = squadSize(li);
		StringBuilder rep = new StringBuilder();

		int oldEmblem = pk.club ? Clubs.getEmblem(of, li) : -1;

		// --- club record
		if (pk.club && pk.clubRec != null) {
			int a = Clubs.startAdr + li * Clubs.size;
			byte keep54 = of.data[a + 54];
			byte stad = of.data[a + 81];
			System.arraycopy(pk.clubRec, 0, of.data, a, Clubs.size);
			of.data[a + 54] = keep54;
			if (keepStadium) {
				of.data[a + 81] = stad;
			}
			Clubs.setNameEdited(of, li);
			Clubs.setStadiumEdited(of, li);
			Clubs.setEmblem(of, li, null); // default until the emblem is imported
		}

		// --- OF kit data (logos of the other option file do not exist here)
		if (pk.kitRec != null && pk.kitRec.length == kitSize(li)) {
			System.arraycopy(pk.kitRec, 0, of.data, kitAdr(li), kitSize(li));
			for (int l = 0; l < 4; l++) {
				Kits.setLogoUnused(of, li, l);
			}
		}

		// --- tactics
		if (pk.formation != null && pk.formation.length == Formations.size) {
			System.arraycopy(pk.formation, 0, of.data, Formations.startAdr + formIndex(li) * Formations.size,
					Formations.size);
		}

		// --- squad
		int sa = slotAdr(s), na = numAdr(s);
		Map<Integer, Integer> newIdBySlot = new LinkedHashMap<Integer, Integer>();
		List<Integer> slots = pk.playerSlots();
		for (int k = 0; k < size; k++) {
			of.data[sa + k * 2] = 0;
			of.data[sa + k * 2 + 1] = 0;
			of.data[na + k] = (byte) 0xFF;
		}
		for (int j = 0; j < slots.size(); j++) {
			int k = slots.get(j);
			if (k >= size) {
				continue;
			}
			int id = alloc.ids.get(j);
			byte[] rec = pk.players.get(k);
			System.arraycopy(rec, 0, of.data, playerAdr(id), 124);
			of.data[sa + k * 2] = (byte) (id & 0xFF);
			of.data[sa + k * 2 + 1] = (byte) (id >> 8);
			if (pk.numbers != null && k < pk.numbers.length) {
				of.data[na + k] = pk.numbers[k];
			}
			newIdBySlot.put(k, id);
		}
		Squads.fixForm(of, s, true);
		rep.append(teamName(of, li)).append(": ").append(slots.size()).append(" players imported (")
				.append(alloc.describe()).append(").\n");

		// --- emblem
		if (pk.club && doEmblem && pk.emblem != null) {
			rep.append(importEmblem(of, li, pk.emblem, chooser, oldEmblem)).append('\n');
		}

		// --- GDB
		if (gdb.ok() && (doGdb || doKit)) {
			String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
			String folder = "Imported\\" + ascii(pk.name);
			Set<Integer> ids = new HashSet<Integer>(newIdBySlot.values());
			if (doGdb) {
				int copied = 0;
				for (int c = 0; c < CATS.length; c++) {
					String cat = CATS[c];
					List<String> add = new ArrayList<String>();
					add.add("# ==== Imported: " + ascii(pk.name) + " (" + stamp + ") ====");
					for (Map.Entry<Integer, Integer> e : newIdBySlot.entrySet()) {
						String rel = pk.props.getProperty("player." + e.getKey() + "." + cat);
						if (rel == null) {
							continue;
						}
						String dest = folder + "\\" + asciiPath(unnest(rel));
						if (copyWithPng(pk, "gdb/" + cat + "/" + rel, gdb.resolve(cat, dest))) {
							copied++;
							String line = e.getValue() + ",\"" + dest + "\"";
							if ("skins".equals(cat)) {
								String gl = pk.props.getProperty("player." + e.getKey() + ".gloves");
								if (gl != null) {
									String gdest = folder + "\\" + asciiPath(unnest(gl));
									if (copyWithPng(pk, "gdb/skins/" + gl, gdb.resolve(cat, gdest))) {
										line = e.getValue() + ", \"" + dest + "\", \"" + gdest + "\"";
									}
								}
							}
							add.add(line + "\t\t\t# " + ascii(pk.props.getProperty("player." + e.getKey()
									+ ".name", "")));
						}
					}
					editMap(gdb, cat, ids, -1, add.size() > 1 ? add : null, stamp);
				}
				rep.append(copied).append(" face/hair/boots/skin files copied to GDB\\...\\")
						.append(folder).append('\n');
			}
			if (doKit && pk.kitFiles > 0) {
				int kid = PatchConfig.kitId(li);
				String old = gdb.mapped("uni", kid);
				String parent = "";
				if (old != null) {
					String o = old.replace('/', '\\');
					int k = o.lastIndexOf('\\');
					if (k > 0) {
						parent = o.substring(0, k) + "\\";
					}
				}
				String dest = parent + kid + " " + ascii(pk.name) + " (imported)";
				File dir = gdb.resolve("uni", dest);
				int n = 0;
				for (String e : pk.entries) {
					if (e.startsWith("gdb/uni/") && !e.endsWith("/")) {
						String r = e.substring("gdb/uni/".length());
						if (copyOut(pk, e, new File(dir, r.replace('/', File.separatorChar)))) {
							n++;
						}
					}
				}
				List<String> add = new ArrayList<String>();
				add.add(kid + ",\"" + dest + "\"");
				editMap(gdb, "uni", new HashSet<Integer>(Arrays.asList(kid)), kid, add, stamp);
				rep.append(n).append(" kit files copied to GDB\\uni\\").append(dest).append('\n');
			}
			gdb.invalidate();
			rep.append("Changed map.txt files have a backup: map.txt.bak-").append(stamp).append('\n');
		}
		rep.append("\nRemember to save the option file (File > Save).");
		return rep.toString();
	}

	static String importEmblem(OptionFile of, int club, BufferedImage src, EmblemChooserDialog chooser,
			int f) {
		BufferedImage idx = toIndexed64(src);
		int slot = -1;
		if (f >= Clubs.firstFlag && f - Clubs.firstFlag < 50) {
			// reuse the edited emblem this club already had if nobody else uses it
			int e = f - Clubs.firstFlag;
			boolean shared = false;
			for (int c = 0; c < Clubs.total; c++) {
				if (c != club && Clubs.getEmblem(of, c) == f) {
					shared = true;
				}
			}
			if (!shared) {
				slot = Emblems.getLoc(of, e);
			}
		}
		if (slot < 0 && Emblems.getFree128(of) > 0) {
			slot = Emblems.count128(of);
		}
		if (slot < 0 && chooser != null) {
			slot = chooser.getFlag("No space: choose an emblem to replace", 2);
		}
		if (slot < 0 || slot >= 50) {
			return "Emblem: not imported (no free emblem space in this option file).";
		}
		if (!Emblems.set128(of, slot, idx)) {
			return "Emblem: the image could not be converted.";
		}
		Clubs.setEmblem(of, club, Emblems.getIndex(of, slot));
		return "Emblem imported.";
	}

	/** 64x64, max 127 colours + transparent, as the option file needs. */
	static BufferedImage toIndexed64(BufferedImage src) {
		BufferedImage a = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = a.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.drawImage(src, 0, 0, 64, 64, null);
		g.dispose();
		int[] px = a.getRGB(0, 0, 64, 64, null, 0, 64);
		List<int[]> colours = new ArrayList<int[]>();
		for (int i = 0; i < px.length; i++) {
			if ((px[i] >>> 24) >= 128) {
				colours.add(new int[] { (px[i] >> 16) & 255, (px[i] >> 8) & 255, px[i] & 255 });
			}
		}
		List<int[]> pal = medianCut(colours, 127);
		byte[] r = new byte[128], gg = new byte[128], b = new byte[128], al = new byte[128];
		for (int i = 0; i < pal.size(); i++) {
			r[i + 1] = (byte) pal.get(i)[0];
			gg[i + 1] = (byte) pal.get(i)[1];
			b[i + 1] = (byte) pal.get(i)[2];
			al[i + 1] = (byte) 255;
		}
		IndexColorModel cm = new IndexColorModel(8, 128, r, gg, b, al);
		BufferedImage out = new BufferedImage(64, 64, BufferedImage.TYPE_BYTE_INDEXED, cm);
		WritableRaster wr = out.getRaster();
		for (int i = 0; i < px.length; i++) {
			int v = 0;
			if ((px[i] >>> 24) >= 128) {
				int cr = (px[i] >> 16) & 255, cg = (px[i] >> 8) & 255, cb = px[i] & 255;
				int best = 0, bd = Integer.MAX_VALUE;
				for (int k = 0; k < pal.size(); k++) {
					int[] q = pal.get(k);
					int d = (q[0] - cr) * (q[0] - cr) + (q[1] - cg) * (q[1] - cg) + (q[2] - cb) * (q[2] - cb);
					if (d < bd) {
						bd = d;
						best = k;
					}
				}
				v = best + 1;
			}
			wr.setSample(i % 64, i / 64, 0, v);
		}
		return out;
	}

	private static List<int[]> medianCut(List<int[]> colours, int max) {
		Set<Integer> uniq = new HashSet<Integer>();
		List<int[]> distinct = new ArrayList<int[]>();
		for (int[] c : colours) {
			if (uniq.add((c[0] << 16) | (c[1] << 8) | c[2])) {
				distinct.add(c);
			}
		}
		if (distinct.size() <= max) {
			return distinct;
		}
		List<List<int[]>> boxes = new ArrayList<List<int[]>>();
		boxes.add(colours);
		while (boxes.size() < max) {
			int bi = -1, range = -1, ch = 0;
			for (int i = 0; i < boxes.size(); i++) {
				List<int[]> bx = boxes.get(i);
				if (bx.size() < 2) {
					continue;
				}
				for (int c = 0; c < 3; c++) {
					int lo = 255, hi = 0;
					for (int[] v : bx) {
						lo = Math.min(lo, v[c]);
						hi = Math.max(hi, v[c]);
					}
					if (hi - lo > range) {
						range = hi - lo;
						bi = i;
						ch = c;
					}
				}
			}
			if (bi < 0 || range <= 0) {
				break;
			}
			final int cc = ch;
			List<int[]> bx = boxes.remove(bi);
			java.util.Collections.sort(bx, new java.util.Comparator<int[]>() {
				public int compare(int[] x, int[] y) {
					return x[cc] - y[cc];
				}
			});
			int mid = bx.size() / 2;
			boxes.add(new ArrayList<int[]>(bx.subList(0, mid)));
			boxes.add(new ArrayList<int[]>(bx.subList(mid, bx.size())));
		}
		List<int[]> pal = new ArrayList<int[]>();
		for (List<int[]> bx : boxes) {
			if (bx.isEmpty()) {
				continue;
			}
			long sr = 0, sg = 0, sb = 0;
			for (int[] v : bx) {
				sr += v[0];
				sg += v[1];
				sb += v[2];
			}
			pal.add(new int[] { (int) (sr / bx.size()), (int) (sg / bx.size()), (int) (sb / bx.size()) });
		}
		return pal;
	}

	private static boolean copyOut(Package pk, String entry, File dest) throws IOException {
		byte[] d = pk.file(entry);
		if (d == null || dest == null) {
			return false;
		}
		dest.getParentFile().mkdirs();
		OutputStream o = new FileOutputStream(dest);
		try {
			o.write(d);
		} finally {
			o.close();
		}
		return true;
	}

	private static final Pattern ID_LINE = Pattern.compile("^\\s*(\\d+)\\s*,");

	/**
	 * Comments out the lines of the given ids and adds the new ones: right
	 * after the first replaced line when inPlaceId >= 0 (keeps the team in its
	 * league section), else at the end.
	 */
	static void editMap(GdbAssets gdb, String cat, Set<Integer> ids, int inPlaceId, List<String> add,
			String stamp) throws IOException {
		editMap(gdb, cat, ids, inPlaceId, add, stamp, "replaced on import");
	}

	/** Comments out the lines of ids (with "# note stamp") and adds lines; map.txt is backed up first. */
	static void editMap(GdbAssets gdb, String cat, Set<Integer> ids, int inPlaceId, List<String> add,
			String stamp, String note) throws IOException {
		File cd = gdb.categoryDir(cat);
		if (cd == null) {
			cd = new File(gdb.dir(), cat);
			cd.mkdirs();
		}
		File mf = new File(cd, "map.txt");
		byte[] raw = mf.isFile() ? GdbAssets.readAll(mf) : new byte[0];
		boolean bom = raw.length >= 3 && (raw[0] & 0xFF) == 0xEF && (raw[1] & 0xFF) == 0xBB
				&& (raw[2] & 0xFF) == 0xBF;
		String charset = utf8(raw) && nonAscii(raw) ? "UTF-8" : "windows-1252";
		String text = raw.length == 0 ? "" : GdbAssets.decode(raw);
		List<String> lines = new ArrayList<String>(Arrays.asList(text.split("\r?\n", -1)));
		if (!lines.isEmpty() && lines.get(lines.size() - 1).length() == 0) {
			lines.remove(lines.size() - 1);
		}
		boolean changed = false;
		int insertAt = -1;
		for (int i = 0; i < lines.size(); i++) {
			Matcher m = ID_LINE.matcher(lines.get(i));
			if (m.find()) {
				int id;
				try {
					id = Integer.parseInt(m.group(1));
				} catch (NumberFormatException e) {
					continue;
				}
				if (ids.contains(id)) {
					lines.set(i, "#" + lines.get(i) + "   # " + note + " " + stamp);
					changed = true;
					if (id == inPlaceId && insertAt < 0) {
						insertAt = i + 1;
					}
				}
			}
		}
		if (add != null && !add.isEmpty()) {
			if (insertAt >= 0) {
				lines.addAll(insertAt, add);
			} else {
				lines.add("");
				lines.addAll(add);
			}
			changed = true;
		}
		if (!changed) {
			return;
		}
		if (mf.isFile()) {
			File bak = new File(cd, "map.txt.bak-" + stamp);
			if (!bak.exists()) {
				OutputStream o = new FileOutputStream(bak);
				try {
					o.write(raw);
				} finally {
					o.close();
				}
			}
		}
		StringBuilder sb = new StringBuilder();
		for (String l : lines) {
			sb.append(l).append("\r\n");
		}
		OutputStream o = new FileOutputStream(mf);
		try {
			if (bom) {
				o.write(new byte[] { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF });
			}
			o.write(sb.toString().getBytes(charset));
		} finally {
			o.close();
		}
	}

	private static boolean utf8(byte[] raw) {
		try {
			java.nio.charset.Charset.forName("UTF-8").newDecoder().decode(java.nio.ByteBuffer.wrap(raw));
			return true;
		} catch (Exception e) {
			return false;
		}
	}

	private static boolean nonAscii(byte[] raw) {
		for (int i = 0; i < raw.length; i++) {
			if (raw[i] < 0) {
				return true;
			}
		}
		return false;
	}

	// ------------------------------------------------------------ package

	static final class Package {
		Properties props = new Properties();
		boolean club;
		String name = "", group = "";
		byte[] clubRec, kitRec, formation, slots, numbers;
		Map<Integer, byte[]> players = new LinkedHashMap<Integer, byte[]>();
		BufferedImage emblem;
		int kitFiles;
		List<String> entries = new ArrayList<String>();
		private final Map<String, byte[]> data = new LinkedHashMap<String, byte[]>();

		static Package read(File f) throws IOException {
			Package p = new Package();
			ZipFile z = new ZipFile(f);
			try {
				Enumeration<? extends ZipEntry> en = z.entries();
				while (en.hasMoreElements()) {
					ZipEntry e = en.nextElement();
					if (e.isDirectory() || e.getName().contains("..")) {
						continue;
					}
					InputStream in = z.getInputStream(e);
					ByteArrayOutputStream b = new ByteArrayOutputStream();
					byte[] buf = new byte[65536];
					int n;
					while ((n = in.read(buf)) > 0) {
						b.write(buf, 0, n);
					}
					in.close();
					p.data.put(e.getName(), b.toByteArray());
					p.entries.add(e.getName());
				}
			} finally {
				z.close();
			}
			byte[] pr = p.data.get("team.properties");
			if (pr == null) {
				throw new IOException("team.properties missing");
			}
			p.props.load(new ByteArrayInputStream(pr));
			p.club = "club".equals(p.props.getProperty("kind"));
			p.name = p.props.getProperty("name", "?");
			p.group = p.props.getProperty("group", "");
			p.clubRec = p.data.get("of/club.bin");
			p.kitRec = p.data.get("of/kit.bin");
			p.formation = p.data.get("of/formation.bin");
			p.slots = p.data.get("of/slots.bin");
			p.numbers = p.data.get("of/numbers.bin");
			int size = p.club ? 32 : 23;
			for (int k = 0; k < size; k++) {
				byte[] rec = p.data.get("players/" + k + ".bin");
				if (rec != null && rec.length == 124) {
					p.players.put(k, rec);
				}
			}
			for (String e : p.entries) {
				if (e.startsWith("gdb/uni/")) {
					p.kitFiles++;
				}
			}
			byte[] em = p.data.get("emblem.png");
			if (em != null) {
				p.emblem = ImageIO.read(new ByteArrayInputStream(em));
			}
			if (p.players.isEmpty()) {
				throw new IOException("the package has no players");
			}
			return p;
		}

		List<Integer> playerSlots() {
			return new ArrayList<Integer>(players.keySet());
		}

		byte[] file(String name) {
			return data.get(name);
		}
	}

	// ------------------------------------------------------------ helpers

	/** Map paths use backslashes; zip entries use forward slashes. */
	static String clean(String rel) {
		String r = rel.replace('\\', '/');
		while (r.startsWith("/")) {
			r = r.substring(1);
		}
		return r.replace("../", "");
	}

	/** Accent-free name safe for folders and kitserver maps. */
	static String ascii(String s) {
		if (s == null) {
			return "";
		}
		String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
		n = n.replaceAll("[^A-Za-z0-9 ._()'&-]", "").trim();
		return n.length() == 0 ? "team" : n;
	}

	/**
	 * Path of a file inside the package without a leading "Imported\Team\"
	 * (or the older "Importados\Team\"): a team that was already imported
	 * once would otherwise end up in Imported\Team\Importados\Team\...
	 */
	static String unnest(String rel) {
		String r = rel;
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)^(imported|importados)[\\\\/][^\\\\/]+[\\\\/](.+)$")
				.matcher(r);
		return m.find() ? m.group(2) : r;
	}

	static String asciiPath(String rel) {
		String[] parts = clean(rel).split("/");
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < parts.length; i++) {
			if (parts[i].length() == 0) {
				continue;
			}
			if (b.length() > 0) {
				b.append('\\');
			}
			b.append(ascii(parts[i]));
		}
		return b.toString();
	}

	private static final String DIR_KEY = "lastDir";

	/** Reads a saved folder preference from PES6_teams.properties (with optional fallback key). */
	static File loadDirPref(String key, String fallbackKey) {
		Properties p = new Properties();
		try (java.io.FileInputStream in = new java.io.FileInputStream("PES6_teams.properties")) {
			p.load(in);
		} catch (IOException e) {
			return null;
		}
		String d = p.getProperty(key);
		if ((d == null || d.length() == 0) && fallbackKey != null) {
			d = p.getProperty(fallbackKey);
		}
		if (d == null || d.length() == 0) {
			return null;
		}
		File f = new File(d);
		return f.isDirectory() ? f : null;
	}

	/** Saves a folder preference to PES6_teams.properties without overwriting other keys. */
	static void saveDirPref(String key, File d) {
		if (d == null) {
			return;
		}
		Properties p = new Properties();
		try (java.io.FileInputStream in = new java.io.FileInputStream("PES6_teams.properties")) {
			p.load(in);
		} catch (IOException e) {
			// none yet
		}
		p.setProperty(key, d.getAbsolutePath());
		try (FileOutputStream out = new FileOutputStream("PES6_teams.properties")) {
			p.store(out, null);
		} catch (IOException e) {
			// ignore
		}
	}
}
