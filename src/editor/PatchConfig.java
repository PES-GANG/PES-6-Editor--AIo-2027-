package editor;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.WeakHashMap;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

/**
 * Game folder, emblem file and GDB folder of the patch an option file belongs
 * to. Every option file (path) remembers its own settings, so several patches
 * can be edited, even at the same time in two windows.
 */
public final class PatchConfig {

	private static final String FILE = "PES6_patches.properties";
	private static final String LEGACY = "PES6_game_folder.properties";
	private static final Map<OptionFile, PatchConfig> REG = new WeakHashMap<OptionFile, PatchConfig>();

	private File ofFile;
	private File gameDir;
	private File exeOverride; // null = PES6.exe inside gameDir
	private File emblemFile; // null = automatic
	private int emblemEntry = -1; // -1 = automatic
	private File gdbOverride; // null = automatic
	private File textOverride; // null = automatic (s_text.afs, e_text.afs ...)
	private GameTexts texts;

	private GameEmblems emblems;
	private GdbAssets gdb;
	private boolean configured;

	private PatchConfig() {
	}

	public static synchronized PatchConfig get(OptionFile of) {
		PatchConfig c = REG.get(of);
		if (c == null) {
			c = new PatchConfig();
			REG.put(of, c);
		}
		return c;
	}

	// ------------------------------------------------------------ state

	File optionFile() {
		return ofFile;
	}

	File gameDir() {
		return gameDir;
	}

	/** Selected game executable (PES6.exe or custom-named .exe), or null. */
	File exeFile() {
		if (exeOverride != null && exeOverride.isFile()) {
			return exeOverride;
		}
		return autoExeFile(gameDir);
	}

	static File autoExeFile(File game) {
		if (game == null || !game.isDirectory()) {
			return null;
		}
		File f = GdbAssets.childFile(game, "PES6.exe");
		if (f != null && f.isFile()) {
			return f;
		}
		// Fallback for patches with a renamed PES 6 executable (~15-30 MB)
		File[] list = game.listFiles();
		if (list != null) {
			for (File c : list) {
				if (c.isFile() && c.getName().toLowerCase().endsWith(".exe") && c.length() > 10_000_000L
						&& c.length() < 40_000_000L) {
					return c;
				}
			}
		}
		return null;
	}

	File emblemFile() {
		return emblemFile;
	}

	int emblemEntry() {
		return emblemEntry;
	}

	boolean configured() {
		return configured;
	}

	/** Emblem of the game (checking GDB/flags/map.txt first if present, then 0_text.afs #536), or null. */
	synchronized BufferedImage emblem(int id) {
		if (id >= 0) {
			int kitId = (id >= Clubs.firstDefEmblem && id < Clubs.firstDefEmblem + Clubs.total)
					? (id - Clubs.firstDefEmblem + 64)
					: (id < 64 ? id : -1);
			if (kitId >= 0) {
				File ff = gdb().file("flags", kitId);
				if (ff != null && ff.isFile()) {
					try {
						BufferedImage png = javax.imageio.ImageIO.read(ff);
						if (png != null) {
							return png;
						}
					} catch (IOException e) {
						// fall back to 0_text.afs emblems
					}
				}
			}
		}
		GameEmblems e = emblems();
		return e == null ? null : e.get(id);
	}

	synchronized GameEmblems emblems() {
		if (emblems == null) {
			File src = emblemFile != null ? emblemFile : autoEmblemFile(gameDir);
			if (src == null) {
				return null;
			}
			int entry = emblemEntry;
			if (gameDir != null && GameEmblems.isAfs(src)) {
				File ov = afs2fsEmblemOverride(gameDir, src.getName(), entry >= 0 ? entry : GameEmblems.ENTRY);
				if (ov != null) {
					src = ov;
				}
			}
			emblems = new GameEmblems(src, entry);
		}
		return emblems.ok() ? emblems : null;
	}

	/** Forget the game emblems read (after updating them via afs2fs). */
	synchronized void reloadEmblems() {
		emblems = null;
	}

	String emblemStatus() {
		GameEmblems e = emblems();
		if (e != null) {
			return e.total() + " emblems from " + e.source();
		}
		if (emblems != null) {
			return "Emblems: " + emblems.error();
		}
		return "Emblems: no file (choose the game folder or the file)";
	}

	synchronized GdbAssets gdb() {
		if (gdb == null) {
			File d = gdbOverride != null ? gdbOverride : autoGdb(gameDir);
			gdb = new GdbAssets(d);
		}
		return gdb;
	}

	/** Menu textures (league logos) of the language text archive. */
	synchronized GameTexts texts() {
		if (texts == null) {
			File t = textOverride != null ? textOverride : autoTextFile(gameDir);
			texts = new GameTexts(t, afs2fsRoots(gameDir));
		}
		return texts;
	}

	/** Forget the menu textures read (after writing them). */
	synchronized void reloadTexts() {
		texts = null;
	}

	String label() {
		if (gameDir != null) {
			return gameDir.getAbsolutePath();
		}
		if (gdbOverride != null) {
			return "GDB: " + gdbOverride.getAbsolutePath();
		}
		return "not set up (Tools > Folders of this patch)";
	}

	private void resetCaches() {
		emblems = null;
		gdb = null;
		texts = null;
	}

	// ------------------------------------------------------------ leagues

	private static final String[] DEFAULT_GROUP = { "English league", "French league",
			"Italian league", "Dutch league", "Spanish league",
			"Other European teams", "Other Latin American teams" };
	private static final int[] GROUP_START = { 0, 20, 40, 60, 78, 98, 128, 140 };
	private static final int[] GROUP_LEAGUE = { 1, 2, 4, 5, 6, -1, -1 };

	/** Kitserver team id of a Team-tab list index (clubs first, then nations). */
	static int kitId(int listIndex) {
		return listIndex < Clubs.total ? listIndex + 64 : listIndex - Clubs.total;
	}

	/** League or "combinado" of a team in the Team tab list. */
	String group(OptionFile of, int listIndex) {
		if (listIndex < 0) {
			return "";
		}
		String g = gdb().group(kitId(listIndex));
		if (g != null && g.length() > 0) {
			return g;
		}
		if (listIndex >= Clubs.total) {
			int n = listIndex - Clubs.total;
			return n < 57 ? "National teams" : "Special teams";
		}
		for (int k = 0; k < DEFAULT_GROUP.length; k++) {
			if (listIndex >= GROUP_START[k] && listIndex < GROUP_START[k + 1]) {
				if (GROUP_LEAGUE[k] >= 0) {
					String n = Leagues.custom(of, GROUP_LEAGUE[k]);
					if (n != null) {
						return n;
					}
				}
				return DEFAULT_GROUP[k];
			}
		}
		return "";
	}

	// ------------------------------------------------------------ setup

	/**
	 * Called when an option file is opened: loads the saved folders for that
	 * file or detects them; asks only if it cannot decide.
	 */
	void attach(File optionFile, Component parent) {
		ofFile = optionFile == null ? null : optionFile.getAbsoluteFile();
		gameDir = null;
		exeOverride = null;
		emblemFile = null;
		emblemEntry = -1;
		gdbOverride = null;
		textOverride = null;
		configured = false;
		resetCaches();
		if (ofFile == null) {
			return;
		}
		if (load() && exeFile() != null && exeFile().isFile()) {
			return;
		}
		List<File> found = candidates(ofFile);
		File best = pickAutomatically(ofFile, found);
		if (best != null && gameDir == null) {
			gameDir = best;
			exeOverride = autoExeFile(best);
		}
		showDialog(parent, "Choose the game executable (PES6.exe) for this Option File.\n"
				+ "The editor reads league tables, national regions, chants, emblems, faces, boots and kits from the game.\n"
				+ "(If the detected PES6.exe below is right, just click Save; it will be remembered for this Option File.)");
	}

	/** After "Save As": the new path keeps the same folders. */
	void rename(File newPath) {
		ofFile = newPath == null ? null : newPath.getAbsoluteFile();
		if (configured()) {
			save();
		}
	}

	private static String key(File f) {
		String k = f.getAbsolutePath();
		if (File.separatorChar == '\\') {
			k = k.toLowerCase();
		}
		return k;
	}

	private static Properties readProps(String name) {
		Properties p = new Properties();
		File f = new File(name);
		if (f.isFile()) {
			try (FileInputStream in = new FileInputStream(f)) {
				p.load(in);
			} catch (IOException e) {
				// ignore
			}
		}
		return p;
	}

	/** Game folders of every option file this editor has set up (for suggestions). */
	static List<File> knownGameDirs() {
		List<File> l = new ArrayList<File>();
		Properties p = readProps(FILE);
		for (String k : p.stringPropertyNames()) {
			if (k.endsWith("|game")) {
				String g = p.getProperty(k);
				if (g != null && g.length() > 0) {
					File f = new File(g);
					if (f.isDirectory() && !l.contains(f)) {
						l.add(f);
					}
				}
			}
		}
		return l;
	}

	private boolean load() {
		Properties p = readProps(FILE);
		String k = key(ofFile);
		String g = p.getProperty(k + "|game");
		String ex = p.getProperty(k + "|exe");
		String e = p.getProperty(k + "|emblems");
		String en = p.getProperty(k + "|entry");
		String d = p.getProperty(k + "|gdb");
		String tx = p.getProperty(k + "|text");
		textOverride = tx != null && tx.length() > 0 ? new File(tx) : null;
		if (g == null && ex == null && e == null && d == null) {
			return false;
		}
		exeOverride = ex != null && ex.length() > 0 ? new File(ex) : null;
		gameDir = g != null && g.length() > 0 ? new File(g)
				: (exeOverride != null ? exeOverride.getParentFile() : null);
		emblemFile = e != null && e.length() > 0 ? new File(e) : null;
		gdbOverride = d != null && d.length() > 0 ? new File(d) : null;
		try {
			emblemEntry = en != null && en.length() > 0 ? Integer.parseInt(en) : -1;
		} catch (NumberFormatException x2) {
			emblemEntry = -1;
		}
		configured = true;
		return true;
	}

	private synchronized void save() {
		if (ofFile == null) {
			return;
		}
		Properties p = readProps(FILE);
		String k = key(ofFile);
		p.setProperty(k + "|game", gameDir == null ? "" : gameDir.getAbsolutePath());
		p.setProperty(k + "|exe", exeOverride == null ? "" : exeOverride.getAbsolutePath());
		p.setProperty(k + "|emblems", emblemFile == null ? "" : emblemFile.getAbsolutePath());
		p.setProperty(k + "|entry", emblemEntry < 0 ? "" : String.valueOf(emblemEntry));
		p.setProperty(k + "|gdb", gdbOverride == null ? "" : gdbOverride.getAbsolutePath());
		p.setProperty(k + "|text", textOverride == null ? "" : textOverride.getAbsolutePath());
		try (FileOutputStream out = new FileOutputStream(FILE)) {
			p.store(out, "PES Editor AIo: patch folders of each option file");
		} catch (IOException e) {
			// not fatal
		}
	}

	// ------------------------------------------------------------ detection

	static boolean isGameDir(File d) {
		if (d == null || !d.isDirectory()) {
			return false;
		}
		String[] l = d.list();
		boolean exe = false;
		for (int i = 0; l != null && i < l.length; i++) {
			if (l[i].equalsIgnoreCase("PES6.exe")) {
				exe = true;
			}
		}
		return exe && (autoEmblemFile(d) != null || GdbAssets.child(d, "kitserver") != null);
	}

	static File afs2fsEmblemOverride(File game, String afsName, int entry) {
		if (game == null || afsName == null) {
			return null;
		}
		String pat = "^(unnamed|unknow|unknown)_0*" + entry + "\\.[a-z0-9]+$";
		for (File root : afs2fsRoots(game)) {
			File ka = GdbAssets.child(root, afsName);
			if (ka == null || !ka.isDirectory()) {
				continue;
			}
			String[] l = ka.list();
			for (int i = 0; l != null && i < l.length; i++) {
				if (l[i].toLowerCase().matches(pat)) {
					File f = new File(ka, l[i]);
					if (f.isFile()) {
						if (afsName.equalsIgnoreCase("0_text.afs")
								&& GameEmblems.isShadowingVanillaOverride(game, f, entry)) {
							continue;
						}
						return f;
					}
				}
			}
		}
		return null;
	}

	static File autoEmblemFile(File game) {
		if (game == null) {
			return null;
		}
		File ov = afs2fsEmblemOverride(game, "0_text.afs", GameEmblems.ENTRY);
		if (ov != null) {
			return ov;
		}
		File dat = GdbAssets.child(game, "dat");
		if (dat != null) {
			String[] l = dat.list();
			for (int i = 0; l != null && i < l.length; i++) {
				if (l[i].equalsIgnoreCase("0_text.afs") && new File(dat, l[i]).isFile()) {
					return new File(dat, l[i]);
				}
			}
		}
		return null;
	}

	/** Language text archive of the game (s_text.afs, e_text.afs ...): the newest one. */
	static File autoTextFile(File game) {
		File dat = GdbAssets.child(game, "dat");
		if (dat == null) {
			return null;
		}
		File best = null;
		String[] l = dat.list();
		for (int i = 0; l != null && i < l.length; i++) {
			String n = l[i].toLowerCase();
			if (n.matches("^[a-z]_text\\.afs$")) {
				File f = new File(dat, l[i]);
				if (f.isFile() && (best == null || f.lastModified() > best.lastModified())) {
					best = f;
				}
			}
		}
		return best;
	}

	/** Folders afs2fs reads loose AFS files from (kitserver\afs2fs.cfg "afs.root"). */
	static List<File> afs2fsRoots(File game) {
		List<File> out = new ArrayList<File>();
		File ks = GdbAssets.child(game, "kitserver");
		if (ks == null) {
			return out;
		}
		File cfg = null;
		String[] l = ks.list();
		for (int i = 0; l != null && i < l.length; i++) {
			if (l[i].equalsIgnoreCase("afs2fs.cfg")) {
				cfg = new File(ks, l[i]);
			}
		}
		if (cfg != null) {
			try {
				String[] lines = GdbAssets.decode(GdbAssets.readAll(cfg)).split("\r?\n");
				for (int i = 0; i < lines.length; i++) {
					java.util.regex.Matcher m = java.util.regex.Pattern.compile(
							"^\\s*afs\\.root\\s*=\\s*\"?([^\"]+)\"?").matcher(lines[i]);
					if (m.find()) {
						File r = new File(m.group(1).trim());
						if (!r.isAbsolute()) {
							r = new File(ks, m.group(1).trim().replace('\\', File.separatorChar));
						}
						if (r.isDirectory()) {
							out.add(r);
						}
					}
				}
			} catch (IOException e) {
				// ignore
			}
		}
		if (out.isEmpty()) {
			File d = GdbAssets.child(ks, "dat");
			if (d != null) {
				out.add(d);
			}
		}
		return out;
	}

	static File autoGdb(File game) {
		return GdbAssets.child(GdbAssets.child(game, "kitserver"), "GDB");
	}

	/** Game folders that may belong to this option file. */
	static List<File> candidates(File of) {
		Set<String> seen = new HashSet<String>();
		List<File> out = new ArrayList<File>();
		// portable installs keep the save folder inside the game folder
		for (File d = of.getParentFile(); d != null; d = d.getParentFile()) {
			add(out, seen, d);
		}
		Properties legacy = readProps(LEGACY);
		String g = legacy.getProperty("game");
		if (g != null) {
			add(out, seen, new File(g));
		}
		Properties p = readProps(FILE);
		for (String k : p.stringPropertyNames()) {
			if (k.endsWith("|game") && p.getProperty(k).length() > 0) {
				add(out, seen, new File(p.getProperty(k)));
			}
		}
		File[] roots = File.listRoots();
		for (int r = 0; roots != null && r < roots.length; r++) {
			File[] subs = roots[r].listFiles();
			for (int i = 0; subs != null && i < subs.length; i++) {
				if (!subs[i].isDirectory()) {
					continue;
				}
				add(out, seen, subs[i]);
				String n = subs[i].getName().toLowerCase();
				if (n.contains("game") || n.contains("juego") || n.contains("pes")
						|| n.contains("konami") || n.startsWith("program files")) {
					File[] subs2 = subs[i].listFiles();
					for (int j = 0; subs2 != null && j < subs2.length; j++) {
						if (subs2[j].isDirectory()) {
							add(out, seen, subs2[j]);
							if (subs2[j].getName().equalsIgnoreCase("KONAMI")) {
								File[] subs3 = subs2[j].listFiles();
								for (int q = 0; subs3 != null && q < subs3.length; q++) {
									add(out, seen, subs3[q]);
								}
							}
						}
					}
				}
			}
		}
		return out;
	}

	private static void add(List<File> out, Set<String> seen, File d) {
		if (d == null) {
			return;
		}
		String k = key(d);
		if (seen.add(k) && isGameDir(d)) {
			out.add(d);
		}
	}

	private static final Set<String> STOP = new HashSet<String>(java.util.Arrays.asList(
			"pes", "pes6", "6", "the", "patch", "parche", "save", "folder1", "folder2",
			"konami", "documents", "documentos", "my", "mis", "users", "usuarios", "user",
			"win32pes6opt", "program", "files", "x86", "games", "game", "juegos", "juego",
			"de", "del", "la", "el", "and", "y", "pro", "evolution", "soccer", "edition",
			"onedrive", "desktop", "escritorio", "downloads", "descargas", "c", "d", "e", "f"));

	private static Set<String> tokens(String path) {
		Set<String> t = new HashSet<String>();
		String[] parts = path.toLowerCase().split("[^a-z0-9]+");
		for (int i = 0; i < parts.length; i++) {
			if (parts[i].length() > 0 && !STOP.contains(parts[i])) {
				t.add(parts[i]);
			}
		}
		return t;
	}

	private static String[] split(String p) {
		return p == null ? new String[0] : p.split("[\\\\/]+");
	}

	private static String join(String[] parts, int from) {
		StringBuilder b = new StringBuilder();
		for (int i = from; i < parts.length; i++) {
			b.append(parts[i]).append(' ');
		}
		return b.toString();
	}

	static int score(File of, File game) {
		if (of.getAbsolutePath().toLowerCase().startsWith(
				game.getAbsolutePath().toLowerCase() + File.separator)) {
			return 100; // save folder inside the game folder
		}
		// compare only the parts below the folder both paths share
		String[] pa = split(of.getAbsoluteFile().getParent());
		String[] pb = split(game.getAbsolutePath());
		int c = 0;
		while (c < pa.length && c < pb.length && pa[c].equalsIgnoreCase(pb[c])) {
			c++;
		}
		Set<String> a = tokens(join(pa, c));
		Set<String> b = tokens(join(pb, c));
		int s = 0;
		for (String x : b) {
			if (a.contains(x)) {
				s++;
			}
		}
		return s;
	}

	private static File pickAutomatically(File of, List<File> found) {
		File best = null;
		int bs = 0, second = 0;
		for (File f : found) {
			int s = score(of, f);
			if (s > bs) {
				second = bs;
				bs = s;
				best = f;
			} else if (s > second) {
				second = s;
			}
		}
		if (best != null && bs >= 1 && bs > second) {
			return best;
		}
		return null;
	}

	// ------------------------------------------------------------ dialog

	/** Settings window. Returns true when the user saved. */
	boolean showDialog(Component parent, String intro) {
		Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
		if (parent instanceof Window) {
			owner = (Window) parent;
		}
		final JDialog d = new JDialog(owner, "Patch folders & Game EXE", java.awt.Dialog.ModalityType.APPLICATION_MODAL);
		File initialExe = exeFile();
		final JTextField exeF = new JTextField(initialExe == null ? "" : initialExe.getAbsolutePath(), 38);
		final JTextField game = new JTextField(gameDir == null ? "" : gameDir.getAbsolutePath(), 38);
		final JTextField emb = new JTextField(emblemFile == null ? "" : emblemFile.getAbsolutePath(), 38);
		final JTextField entry = new JTextField(emblemEntry < 0 ? "" : String.valueOf(emblemEntry), 6);
		final JTextField gdbF = new JTextField(gdbOverride == null ? "" : gdbOverride.getAbsolutePath(), 38);
		final JTextField txt = new JTextField(textOverride == null ? "" : textOverride.getAbsolutePath(), 38);
		final JTextArea status = new JTextArea(7, 60);
		final JLabel result = new JLabel(" ");
		result.setFont(result.getFont().deriveFont(java.awt.Font.BOLD, 14f));
		status.setEditable(false);
		status.setLineWrap(true);
		status.setWrapStyleWord(true);
		final List<File> found = ofFile == null ? new ArrayList<File>() : candidates(ofFile);
		final JComboBox detected = new JComboBox(found.toArray());
		if (gameDir == null && !found.isEmpty()) {
			File best = found.get(0);
			int bs = -1;
			for (File f : found) {
				int s = score(ofFile, f);
				if (s > bs) {
					bs = s;
					best = f;
				}
			}
			detected.setSelectedItem(best);
			game.setText(best.getAbsolutePath());
			File ae = autoExeFile(best);
			if (ae != null) {
				exeF.setText(ae.getAbsolutePath());
			}
		}
		final boolean[] saved = { false };

		final Runnable test = new Runnable() {
			public void run() {
				PatchConfig t = new PatchConfig();
				t.ofFile = ofFile;
				t.read(exeF, game, emb, entry, gdbF, txt);
				StringBuilder s = new StringBuilder();
				File ef = t.exeFile();
				if (ef == null || !ef.isFile()) {
					s.append("Warning: PES6.exe not found (choose the game .exe above).\n");
				} else {
					ExeLeagues exl = ExeLeagues.read(ef);
					s.append("Game EXE: ").append(ef.getAbsolutePath())
							.append(exl.ok() ? " (league table OK)\n" : " (" + exl.problem + ")\n");
				}
				s.append(t.emblemStatus()).append('\n');
				GdbAssets g = t.gdb();
				if (g.ok()) {
					s.append("GDB: ").append(g.dir().getAbsolutePath()).append('\n');
					s.append("  faces: ").append(count(g, "faces")).append(", hair: ")
							.append(count(g, "hair")).append(", boots: ").append(count(g, "boots"))
							.append(", skins: ").append(count(g, "skins")).append(", kits: ")
							.append(count(g, "uni")).append('\n');
					s.append(g.group(64) != null ? "  Leagues: read from uni\\map.txt\n"
							: "  Leagues: uni\\map.txt has no section titles; default groups are used\n");
				} else {
					s.append("GDB: not found (kitserver faces, hair, boots and leagues will not be shown)\n");
				}
				if (g.ok()) {
					StringBuilder sub = new StringBuilder();
					String[] l = g.dir().list();
					java.util.Arrays.sort(l == null ? new String[0] : l);
					for (int i = 0; l != null && i < l.length; i++) {
						if (new File(g.dir(), l[i]).isDirectory()) {
							sub.append(sub.length() > 0 ? ", " : "").append(l[i]);
						}
					}
					s.append("  GDB subfolders: ").append(sub).append('\n');
				}
				GameTexts tx = t.texts();
				if (tx.ok()) {
					s.append("League logos and team menu: ").append(tx.file().getAbsolutePath())
							.append(" (English league logo in ").append(tx.where("emb_eng_leag_4040")).append(")\n");
				} else {
					s.append("League logos: ").append(tx.error()).append('\n');
				}
				List<File> roots = afs2fsRoots(t.gameDir);
				if (!roots.isEmpty()) {
					s.append("afs2fs loose files: ").append(roots.get(0).getAbsolutePath()).append('\n');
				}
				// overall result: everything the editor reads from the patch must be there
				List<String> missing = new ArrayList<String>();
				if (t.gameDir == null || !isGameDir(t.gameDir)) {
					missing.add("game folder (PES6.exe)");
				}
				if (t.emblems() == null) {
					missing.add("emblems");
				}
				if (!g.ok()) {
					missing.add("GDB folder");
				}
				if (!tx.ok()) {
					missing.add("game texts (league logos)");
				}
				if (missing.isEmpty()) {
					result.setForeground(new java.awt.Color(0, 140, 0));
					result.setText("Correct");
				} else {
					result.setForeground(new java.awt.Color(200, 0, 0));
					StringBuilder m = new StringBuilder();
					for (String x : missing) {
						m.append(m.length() > 0 ? ", " : "").append(x);
					}
					result.setText("Error: files not found (" + m + ")");
				}
				status.setText(s.toString());
				status.setCaretPosition(0);
			}
		};

		JButton exeBut = new JButton("Choose...");
		exeBut.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				File f = chooseExe(d, exeF.getText().length() > 0 ? exeF.getText() : game.getText(),
						"Select game executable (PES6.exe)");
				if (f != null) {
					exeF.setText(f.getAbsolutePath());
					if (f.getParentFile() != null) {
						game.setText(f.getParentFile().getAbsolutePath());
						emb.setText("");
						entry.setText("");
						gdbF.setText("");
						txt.setText("");
					}
					test.run();
				}
			}
		});
		JButton gameBut = new JButton("Choose...");
		gameBut.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				File f = choose(d, game.getText(), true, "Game folder (where PES6.exe is)");
				if (f != null) {
					game.setText(f.getAbsolutePath());
					File ae = autoExeFile(f);
					if (ae != null) {
						exeF.setText(ae.getAbsolutePath());
					}
					test.run();
				}
			}
		});
		JButton embBut = new JButton("Choose...");
		embBut.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				File f = choose(d, emb.getText().length() > 0 ? emb.getText() : game.getText(), false,
						"Emblem file: 0_text.afs or unnamed_536.bin");
				if (f != null) {
					emb.setText(f.getAbsolutePath());
					test.run();
				}
			}
		});
		JButton gdbBut = new JButton("Choose...");
		gdbBut.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				File f = choose(d, gdbF.getText().length() > 0 ? gdbF.getText() : game.getText(), true,
						"Kitserver GDB folder (the one with faces, hair, boots, uni)");
				if (f != null) {
					gdbF.setText(f.getAbsolutePath());
					test.run();
				}
			}
		});
		JButton useDet = new JButton("Use");
		useDet.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				Object o = detected.getSelectedItem();
				if (o instanceof File) {
					File gd = (File) o;
					game.setText(gd.getAbsolutePath());
					File ae = autoExeFile(gd);
					exeF.setText(ae == null ? "" : ae.getAbsolutePath());
					emb.setText("");
					entry.setText("");
					gdbF.setText("");
					txt.setText("");
					test.run();
				}
			}
		});
		useDet.setEnabled(!found.isEmpty());
		JButton txtBut = new JButton("Choose...");
		txtBut.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				File f = choose(d, txt.getText().length() > 0 ? txt.getText() : game.getText(), false,
						"Game text file: s_text.afs, e_text.afs ...");
				if (f != null) {
					txt.setText(f.getAbsolutePath());
					test.run();
				}
			}
		});
		final Runnable autoSearch = new Runnable() {
			public void run() {
				File g = game.getText().trim().length() > 0 ? new File(game.getText().trim()) : null;
				if (g == null || !isGameDir(g)) {
					File best = null;
					int bs = -1;
					for (File f : found) {
						int sc = ofFile == null ? 0 : score(ofFile, f);
						if (sc > bs) {
							bs = sc;
							best = f;
						}
					}
					if (best != null && (g == null || !g.isDirectory())) {
						g = best;
					}
				}
				if (g == null) {
					status.setText("First choose the game folder (where PES6.exe is) and press Auto search again.");
					return;
				}
				game.setText(g.getAbsolutePath());
				File ae = autoExeFile(g);
				if (ae != null && exeF.getText().trim().length() == 0) {
					exeF.setText(ae.getAbsolutePath());
				}
				File em = autoEmblemFile(g);
				emb.setText(em == null ? "" : em.getAbsolutePath());
				entry.setText("");
				File gd = autoGdb(g);
				gdbF.setText(gd == null ? "" : gd.getAbsolutePath());
				File tf = autoTextFile(g);
				txt.setText(tf == null ? "" : tf.getAbsolutePath());
				test.run();
			}
		};
		JButton autoBut = new JButton("Auto search");
		autoBut.setToolTipText("Searches inside the game folder: emblems, kitserver\\GDB (faces, hair, boots, kits) and league logos");
		autoBut.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				autoSearch.run();
			}
		});
		JButton testBut = new JButton("Test");
		testBut.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				test.run();
			}
		});
		JButton ok = new JButton("Save");
		ok.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				read(exeF, game, emb, entry, gdbF, txt);
				configured = true;
				save();
				saved[0] = true;
				d.setVisible(false);
			}
		});
		JButton cancel = new JButton("Cancel");
		cancel.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				d.setVisible(false);
			}
		});

		JPanel form = new JPanel(new GridBagLayout());
		GridBagConstraints c = new GridBagConstraints();
		c.insets = new Insets(3, 4, 3, 4);
		c.anchor = GridBagConstraints.WEST;
		int y = 0;
		c.gridx = 0;
		c.gridy = y++;
		c.gridwidth = 3;
		JTextArea introArea = new JTextArea(intro == null ? "" : intro);
		introArea.setEditable(false);
		introArea.setOpaque(false);
		form.add(introArea, c);
		c.gridy = y++;
		form.add(new JLabel("Option file: " + (ofFile == null ? "-" : ofFile.getAbsolutePath())), c);
		c.gridwidth = 1;
		y = row(form, c, y, "Installations found:", detected, useDet);
		y = row(form, c, y, "Game executable (PES6.exe):", exeF, exeBut);
		y = row(form, c, y, "Game folder:", game, gameBut);
		y = row(form, c, y, "Emblems (empty = auto):", emb, embBut);
		y = row(form, c, y, "Emblem AFS entry (empty = auto):", entry, null);
		y = row(form, c, y, "GDB folder (empty = auto):", gdbF, gdbBut);
		y = row(form, c, y, "Game texts (empty = auto):", txt, txtBut);

		JPanel buttons = new JPanel();
		buttons.add(autoBut);
		buttons.add(testBut);
		buttons.add(ok);
		buttons.add(cancel);
		JPanel main = new JPanel(new BorderLayout(4, 4));
		main.add(form, BorderLayout.NORTH);
		main.add(new JScrollPane(status), BorderLayout.CENTER);
		JPanel bottom = new JPanel(new BorderLayout(4, 4));
		result.setBorder(javax.swing.BorderFactory.createEmptyBorder(2, 6, 0, 6));
		bottom.add(result, BorderLayout.NORTH);
		bottom.add(buttons, BorderLayout.SOUTH);
		main.add(bottom, BorderLayout.SOUTH);
		d.getContentPane().add(main);
		d.pack();
		d.setMinimumSize(new Dimension(d.getWidth(), d.getHeight()));
		d.setLocationRelativeTo(owner);
		if (!configured) {
			autoSearch.run();
		} else {
			test.run();
		}
		d.setVisible(true);
		d.dispose();
		return saved[0];
	}

	private void read(JTextField exeF, JTextField game, JTextField emb, JTextField entry, JTextField gdbF, JTextField txt) {
		String ex = exeF.getText().trim();
		String g = game.getText().trim(), e = emb.getText().trim(), d = gdbF.getText().trim();
		String tx = txt.getText().trim();
		exeOverride = ex.length() > 0 ? new File(ex) : null;
		textOverride = tx.length() > 0 ? new File(tx) : null;
		gameDir = g.length() > 0 ? new File(g) : (exeOverride != null ? exeOverride.getParentFile() : null);
		emblemFile = e.length() > 0 ? new File(e) : null;
		gdbOverride = d.length() > 0 ? new File(d) : null;
		try {
			emblemEntry = entry.getText().trim().length() > 0 ? Integer.parseInt(entry.getText().trim()) : -1;
		} catch (NumberFormatException x) {
			emblemEntry = -1;
		}
		resetCaches();
	}

	private static int count(GdbAssets g, String cat) {
		String[] l = g.lines(cat);
		int n = 0;
		for (int i = 0; i < l.length; i++) {
			if (l[i].trim().matches("^\\d+\\s*,.*")) {
				n++;
			}
		}
		return n;
	}

	private static int row(JPanel p, GridBagConstraints c, int y, String label, Component field,
			Component button) {
		c.gridy = y;
		c.gridx = 0;
		c.fill = GridBagConstraints.NONE;
		p.add(new JLabel(label), c);
		c.gridx = 1;
		c.fill = GridBagConstraints.HORIZONTAL;
		p.add(field, c);
		c.fill = GridBagConstraints.NONE;
		if (button != null) {
			c.gridx = 2;
			p.add(button, c);
		}
		return y + 1;
	}

	private static File chooseExe(Component parent, String start, String title) {
		File st = start != null && start.length() > 0 ? new File(start) : null;
		if (st != null && st.isFile()) {
			st = st.getParentFile();
		}
		JFileChooser ch = new JFileChooser(st);
		ch.setFileSelectionMode(JFileChooser.FILES_ONLY);
		ch.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("PES 6 Executable (*.exe)", "exe"));
		ch.setDialogTitle(title);
		if (ch.showOpenDialog(parent) == JFileChooser.APPROVE_OPTION) {
			return ch.getSelectedFile();
		}
		return null;
	}

	private static File choose(Component parent, String start, boolean dirs, String title) {
		JFileChooser ch = new JFileChooser(start != null && start.length() > 0 ? new File(start) : null);
		ch.setFileSelectionMode(dirs ? JFileChooser.DIRECTORIES_ONLY : JFileChooser.FILES_ONLY);
		ch.setDialogTitle(title);
		if (ch.showOpenDialog(parent) == JFileChooser.APPROVE_OPTION) {
			return ch.getSelectedFile();
		}
		return null;
	}
}
