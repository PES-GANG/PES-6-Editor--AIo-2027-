package editor;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;

/**
 * Clean-room Java 8 I/O & runtime publishing layer for PESLab6 project files
 * (.peslab6/PESLab6_Data/ and .peslab6/PESLab6_Data/runtime/).
 *
 * Follows the format specifications verified against PESLab6 BETA FIX 1.1:
 * - Validates format= headers strictly (refuses to overwrite unknown format versions).
 * - Enforces limits: league name <= 31 UTF-8 bytes, 8..64 leagues, <= 40 teams/league,
 *   unique external team IDs in 296..3193.
 * - Creates .bak-<stamp> backups before overwriting project INI files.
 * - Publishes complete runtime/ snapshots (leagues.ini, countries.ini, registry.ini,
 *   team_league_registry.ini with full reciprocity fields, PESLab6_TeamAssignments.txt,
 *   PESLab6_PlayerStore.bin, and league/country logo PNGs) compatible with
 *   PesLab6_RuntimeLoader + PesLab6.dll.
 */
public final class PesLab6Project {

	public static final String FORMAT_EDITOR_PROJECT = "PESLab6.EditorProject.v3";
	public static final String FORMAT_EXTERNAL_TEAMS = "PESLab6.ExternalTeams.v3";
	public static final String FORMAT_CUPS = "PESLab6.Cups.v1";
	public static final String FORMAT_RUNTIME_LEAGUES = "PESLab6.RuntimeLeagues.v3";
	public static final String FORMAT_RUNTIME_COUNTRIES = "PESLab6.Countries.v1";
	public static final String FORMAT_TEAM_LEAGUE_REGISTRY = "PESLab6.TeamLeagueRegistry.v1";

	public static final int MIN_NATIVE_CLUB_ID = 64;
	public static final int MAX_NATIVE_CLUB_ID = 203;
	public static final int MIN_EXTERNAL_ID = 296;
	public static final int MAX_EXTERNAL_ID = 3193;
	public static final int MAX_LEAGUES = 64;
	public static final int MAX_TEAMS_PER_LEAGUE = 40;
	public static final int MAX_OWN_CUPS = 64;
	public static final int MAX_LEAGUE_NAME_BYTES = 31;
	public static final int DEFAULT_DUMMY_SQUAD_SIZE = 22;

	private static final String PLAYER_STORE_MAGIC = "PL6PST60";
	private static final int PLAYER_STORE_VERSION = 1;
	private static final int PLAYER_STORE_RECORD_SIZE = 124;
	private static final int PLAYER_STORE_CAPACITY = 31937;

	public static final class Country {
		public int uid;
		public String name;
		public String logoRelative = "";

		public Country(int uid, String name) {
			this.uid = uid;
			this.name = name;
		}

		public String toString() {
			return name;
		}
	}

	public static final class League {
		public int uid;
		public int countryUid;
		public String name;
		public boolean original;
		public String logoRelative = "";
		public boolean showInLeagueMode = true;
		public final List<Integer> teamIds = new ArrayList<Integer>();

		public League(int uid, int countryUid, String name, boolean original) {
			this.uid = uid;
			this.countryUid = countryUid;
			this.name = name;
			this.original = original;
		}

		public String toString() {
			return name;
		}
	}

	public static final class ExternalTeam {
		public int id;
		public String name;
		public String shortName;
		public int leagueUid;
		public int order;
		public String logoRelative = "";
		public final int[] roster = new int[32];
		public final int[] shirtNumber = new int[32];

		public ExternalTeam(int id, String name, String shortName, int leagueUid) {
			this.id = id;
			this.name = name;
			this.shortName = shortName;
			this.leagueUid = leagueUid;
			for (int i = 0; i < 32; i++) {
				roster[i] = -1;
				shirtNumber[i] = i + 1;
			}
		}
	}

	public static final class ExternalPlayer {
		public int id;
		public String name;
		public final byte[] record = new byte[PLAYER_STORE_RECORD_SIZE];

		public ExternalPlayer(int id, String name, byte[] rec) {
			this.id = id;
			this.name = name;
			if (rec != null && rec.length == PLAYER_STORE_RECORD_SIZE) {
				// Records are kept exactly as given: imported players carry the face/hair layout that matches their
				// GDB texture (fserv now serves it through the virtual id). Only editor-made dummies are neutralised
				// (see buildDummyPlayerRecord).
				System.arraycopy(rec, 0, this.record, 0, PLAYER_STORE_RECORD_SIZE);
			}
		}

		public void setName(String newName) {
			String clean = newName == null ? "" : newName.trim();
			if (clean.length() > 15) {
				clean = clean.substring(0, 15);
			}
			this.name = clean;
			Arrays.fill(record, 0, 32, (byte) 0);
			byte[] u16 = clean.getBytes(StandardCharsets.UTF_16LE);
			System.arraycopy(u16, 0, record, 0, Math.min(30, u16.length));
			Arrays.fill(record, 32, 48, (byte) 0);
			byte[] asc = clean.toUpperCase().getBytes(StandardCharsets.US_ASCII);
			System.arraycopy(asc, 0, record, 32, Math.min(15, asc.length));
		}
	}

	public static final class NativeCup {
		public int index;
		public String name;
		public boolean isDefault = true;
		public String logo;
		public int teams;
		public String blocks = "";

		public NativeCup(int index, String name, int teams) {
			this.index = index;
			this.name = name;
			this.teams = teams;
			this.logo = index + ".png";
		}
	}

	public static final class OwnCup {
		public int uid;
		public String name;
		public int teams = 16;
		public int chosen = 16;
		public int eligible = 1; // 0=nationals, 1=clubs, 2=all
		public int format = 0;   // 0=knockout, 1=groups+knockout
		public boolean fixed = false;
		public String leagues = "";
		public String blocks = "";

		public OwnCup(int uid, String name) {
			this.uid = uid;
			this.name = name;
		}
	}

	public final File dataDir;
	public final List<Country> countries = new ArrayList<Country>();
	public final List<League> leagues = new ArrayList<League>();
	public final List<ExternalTeam> externalTeams = new ArrayList<ExternalTeam>();
	public final List<ExternalPlayer> externalPlayers = new ArrayList<ExternalPlayer>();
	public final List<NativeCup> nativeCups = new ArrayList<NativeCup>();
	public final List<OwnCup> ownCups = new ArrayList<OwnCup>();

	public PesLab6Project(File dataDir) {
		this.dataDir = dataDir;
		initDefaultNativeCups();
	}

	private void initDefaultNativeCups() {
		nativeCups.clear();
		String[] names = { "Reebok Cup", "International Cup", "European Cup", "African Cup",
				"American Cup", "Asia-Oceanian Cup", "Konami Cup" };
		int[] defaults = { 16, 32, 16, 8, 12, 5, 32 };
		for (int i = 0; i < names.length; i++) {
			nativeCups.add(new NativeCup(i, names[i], defaults[i]));
		}
	}

	/** Locate .peslab6/PESLab6_Data inside a PES 6 game folder. */
	public static File dataDirOf(File gameDir) {
		if (gameDir == null) {
			return null;
		}
		return new File(new File(gameDir, ".peslab6"), "PESLab6_Data");
	}

	/** Derive the PES 6 game folder from .peslab6/PESLab6_Data, or null if unrelated. */
	public File gameDir() {
		if (dataDir == null) {
			return null;
		}
		File p1 = dataDir.getParentFile();
		if (p1 != null && ".peslab6".equalsIgnoreCase(p1.getName())) {
			return p1.getParentFile();
		}
		return null;
	}

	/** FNV-1a 32-bit hash used by PESLab6_PlayerStore.bin over 124-byte player records. */
	public static int fnv1a32(byte[] data) {
		int h = 0x811C9DC5;
		for (int i = 0; i < data.length; i++) {
			h ^= (data[i] & 0xFF);
			h *= 16777619;
		}
		return h;
	}

	/** Launch injected new<Exe> (or PESLab6 Play.exe fallback) next to PES6.exe. */
	public static boolean launchPlayExe(File gameDir) throws IOException {
		return launchPlayExe(gameDir, null);
	}

	/** True when a process with this image name (e.g. PES6.exe) is running. Windows only; false elsewhere. */
	static boolean isProcessRunning(String image) {
		if (image == null || !System.getProperty("os.name", "").toLowerCase().contains("win")) {
			return false;
		}
		try {
			Process p = new ProcessBuilder("tasklist", "/FI", "IMAGENAME eq " + image, "/NH").redirectErrorStream(true)
					.start();
			java.io.BufferedReader br = new java.io.BufferedReader(
					new java.io.InputStreamReader(p.getInputStream(), java.nio.charset.Charset.defaultCharset()));
			String line;
			boolean found = false;
			while ((line = br.readLine()) != null) {
				if (line.toLowerCase().startsWith(image.toLowerCase())) {
					found = true;
				}
			}
			br.close();
			p.waitFor();
			return found;
		} catch (Exception e) {
			return false;
		}
	}

	/**
	 * A runtime loader left over from an earlier launch keeps its log file open; a second loader then dies at once
	 * with "file used by another process" (PesLab6_RuntimeConsole.log). Stops stale loaders before launching.
	 * Returns false (and leaves everything alone) when the game itself is still running.
	 */
	public static boolean prepareForLaunch(File gameDir, File originalExe) {
		String gameImage = originalExe != null ? originalExe.getName() : "PES6.exe";
		if (isProcessRunning(gameImage)) {
			return false;
		}
		String loader = "PesLab6_RuntimeLoader_v0_52a.exe";
		if (isProcessRunning(loader)) {
			try {
				new ProcessBuilder("taskkill", "/F", "/IM", loader).redirectErrorStream(true)
						.redirectOutput(ProcessBuilder.Redirect.to(new File(System.getProperty("os.name", "")
								.toLowerCase().contains("win") ? "NUL" : "/dev/null"))).start().waitFor();
				Thread.sleep(700);
			} catch (Exception ignored) {
			}
		}
		return true;
	}

	public static boolean launchPlayExe(File gameDir, File originalExe) throws IOException {
		File exe = PesLab6RuntimeInstaller.findPlayExe(gameDir, originalExe);
		if (exe == null || !exe.isFile()) {
			return false;
		}
		ProcessBuilder pb = new ProcessBuilder(exe.getAbsolutePath());
		pb.directory(exe.getParentFile());
		// The runtime loader (a child of the launcher) prints a banner with Console.WriteLine. With the default
		// pipe nobody reads, it blocks once the 4 KB pipe buffer is full (right after ~17 banner lines), before it
		// loads the leagues or injects anything. PESLab6's own editor redirects the loader's output to a file.
		File logDir = new File(gameDir, ".peslab6" + File.separator + "runtime_loader");
		File console = new File(logDir.isDirectory() ? logDir : gameDir, "PesLab6_RuntimeConsole.log");
		pb.redirectErrorStream(true);
		pb.redirectOutput(ProcessBuilder.Redirect.to(console));
		pb.redirectInput(ProcessBuilder.Redirect.from(new File(System.getProperty("os.name", "").toLowerCase().contains("win") ? "NUL" : "/dev/null")));
		pb.start();
		return true;
	}

	public static PesLab6Project load(File dataDir) throws IOException {
		return load(dataDir, null);
	}

	public static PesLab6Project load(File dataDir, OptionFile of) throws IOException {
		PesLab6Project proj = new PesLab6Project(dataDir);
		File ep = new File(dataDir, "editor_project.ini");
		if (ep.isFile()) {
			proj.loadEditorProject(ep);
		} else {
			proj.seedFromOptionFile(of);
		}
		File et = new File(dataDir, "external_teams.ini");
		if (et.isFile()) {
			proj.loadExternalTeams(et);
		}
		File cp = new File(dataDir, "PESLab6_Cups_v1.ini");
		if (cp.isFile()) {
			proj.loadCups(cp);
		}
		proj.loadPlayerStore(new File(new File(dataDir, "runtime"), "PESLab6_PlayerStore.bin"));
		return proj;
	}

	/**
	 * Initializes the 8 native club leagues (uid 0..7) from the currently open
	 * Option File and PES6.exe club groups so the user starts with their patch's
	 * real leagues and teams instead of empty placeholders.
	 */
	public void seedFromOptionFile(OptionFile of) {
		leagues.clear();
		String[] fallbackNames = { "Premier League", "Ligue 1", "Serie A", "Eredivisie",
				"Primera Division", "League A", "League B", "League C" };
		for (int i = 0; i < 8; i++) {
			leagues.add(new League(i, 0, fallbackNames[i], true));
		}
		if (of == null || of.data == null) {
			return;
		}
		try {
			LeagueGroups.Group[] groups = LeagueGroups.all(of);
			for (int i = 0; i < groups.length; i++) {
				LeagueGroups.Group g = groups[i];
				if (g.national) {
					continue;
				}
				int pair = g.exePair();
				if (pair < 0 || pair >= 8) {
					continue;
				}
				League lg = leagues.get(pair);
				String gName = LeagueGroups.name(of, g);
				if (gName != null && gName.trim().length() > 0) {
					lg.name = truncateUtf8(gName.trim(), MAX_LEAGUE_NAME_BYTES);
				}
				lg.teamIds.clear();
				if (!g.empty()) {
					for (int clubIdx = g.from; clubIdx <= g.to && lg.teamIds.size() < MAX_TEAMS_PER_LEAGUE; clubIdx++) {
						int teamId = clubIdx + MIN_NATIVE_CLUB_ID;
						if (teamId >= MIN_NATIVE_CLUB_ID && teamId <= MAX_NATIVE_CLUB_ID) {
							lg.teamIds.add(Integer.valueOf(teamId));
						}
					}
				}
			}
		} catch (RuntimeException ignored) {
			// Fallback to default 8 native leagues if OF/EXE cannot be inspected
		}
	}

	private void initDefaultNativeLeagues() {
		leagues.clear();
		String[] defs = { "League 0", "League 1", "League 2", "League 3", "League 4", "League 5", "League 6", "League 7" };
		for (int i = 0; i < defs.length; i++) {
			leagues.add(new League(i, 0, defs[i], true));
		}
	}

	private void loadEditorProject(File file) throws IOException {
		Map<String, String> kv = readKeyValues(file);
		String fmt = kv.get("format");
		if (fmt != null && !FORMAT_EDITOR_PROJECT.equals(fmt)) {
			throw new IOException("Unsupported editor_project.ini format: " + fmt);
		}
		countries.clear();
		int cCount = parseInt(kv.get("country.count"), 0);
		for (int i = 0; i < cCount; i++) {
			int uid = parseInt(kv.get("country." + i + ".uid"), i + 1);
			String name = nonNull(kv.get("country." + i + ".name"), "Country " + uid);
			Country c = new Country(uid, name);
			c.logoRelative = nonNull(kv.get("country." + i + ".logo"), "");
			countries.add(c);
		}
		leagues.clear();
		int lCount = parseInt(kv.get("league.count"), 0);
		for (int i = 0; i < lCount; i++) {
			int uid = parseInt(kv.get("league." + i + ".uid"), i);
			int cuid = parseInt(kv.get("league." + i + ".countryUid"), 0);
			String name = nonNull(kv.get("league." + i + ".name"), "League " + uid);
			boolean orig = "1".equals(kv.get("league." + i + ".original")) || uid < 8;
			League lg = new League(uid, cuid, name, orig);
			lg.logoRelative = nonNull(kv.get("league." + i + ".logo"), "");
			lg.showInLeagueMode = !"0".equals(kv.get("league." + i + ".showInLeagueMode"));
			String tids = kv.get("league." + i + ".teams");
			if (tids != null && tids.trim().length() > 0) {
				String[] parts = tids.split(",");
				for (int k = 0; k < parts.length; k++) {
					String s = parts[k].trim();
					if (s.length() > 0) {
						try {
							lg.teamIds.add(Integer.valueOf(Integer.parseInt(s)));
						} catch (NumberFormatException ignored) {
						}
					}
				}
			}
			leagues.add(lg);
		}
		if (leagues.isEmpty()) {
			initDefaultNativeLeagues();
		}
	}

	private void loadExternalTeams(File file) throws IOException {
		Map<String, String> kv = readKeyValues(file);
		String fmt = kv.get("format");
		if (fmt != null && !FORMAT_EXTERNAL_TEAMS.equals(fmt)) {
			throw new IOException("Unsupported external_teams.ini format: " + fmt);
		}
		externalTeams.clear();
		int count = parseInt(kv.get("team.count"), 0);
		for (int i = 0; i < count; i++) {
			int id = parseInt(kv.get("team." + i + ".id"), MIN_EXTERNAL_ID + i);
			String name = nonNull(kv.get("team." + i + ".name"), "Team " + id);
			String sname = nonNull(kv.get("team." + i + ".shortName"), "T" + id);
			int luid = parseInt(kv.get("team." + i + ".leagueUid"), 8);
			ExternalTeam t = new ExternalTeam(id, name, sname, luid);
			t.order = parseInt(kv.get("team." + i + ".order"), i);
			t.logoRelative = nonNull(kv.get("team." + i + ".logo"), "");
			String rstr = kv.get("team." + i + ".roster");
			if (rstr != null && rstr.trim().length() > 0) {
				String[] parts = rstr.split(",");
				for (int s = 0; s < Math.min(32, parts.length); s++) {
					t.roster[s] = parseInt(parts[s].trim(), -1);
				}
			}
			String sstr = kv.get("team." + i + ".shirts");
			if (sstr != null && sstr.trim().length() > 0) {
				String[] parts = sstr.split(",");
				for (int s = 0; s < Math.min(32, parts.length); s++) {
					t.shirtNumber[s] = parseInt(parts[s].trim(), s + 1);
				}
			}
			externalTeams.add(t);
		}
	}

	private void loadCups(File file) throws IOException {
		Map<String, String> kv = readKeyValues(file);
		String fmt = kv.get("format");
		if (fmt != null && !FORMAT_CUPS.equals(fmt)) {
			throw new IOException("Unsupported PESLab6_Cups_v1.ini format: " + fmt);
		}
		for (int i = 0; i < nativeCups.size(); i++) {
			NativeCup nc = nativeCups.get(i);
			if (kv.containsKey("cup." + i + ".name")) {
				nc.name = kv.get("cup." + i + ".name");
			}
			if (kv.containsKey("cup." + i + ".default")) {
				nc.isDefault = "1".equals(kv.get("cup." + i + ".default"));
			}
			if (kv.containsKey("cup." + i + ".logo")) {
				nc.logo = kv.get("cup." + i + ".logo");
			}
			if (kv.containsKey("cup." + i + ".teams")) {
				nc.teams = parseInt(kv.get("cup." + i + ".teams"), nc.teams);
			}
			if (kv.containsKey("cup." + i + ".blocks")) {
				nc.blocks = nonNull(kv.get("cup." + i + ".blocks"), "");
			}
		}
		ownCups.clear();
		int kCount = parseInt(kv.get("custom.count"), 0);
		for (int k = 0; k < kCount; k++) {
			int uid = parseInt(kv.get("custom." + k + ".uid"), k + 1);
			String name = nonNull(kv.get("custom." + k + ".name"), "Cup " + uid);
			OwnCup oc = new OwnCup(uid, name);
			oc.teams = parseInt(kv.get("custom." + k + ".teams"), 16);
			oc.chosen = parseInt(kv.get("custom." + k + ".chosen"), oc.teams);
			oc.eligible = parseInt(kv.get("custom." + k + ".eligible"), 1);
			oc.format = parseInt(kv.get("custom." + k + ".format"), 0);
			oc.fixed = "1".equals(kv.get("custom." + k + ".fixed"));
			oc.leagues = nonNull(kv.get("custom." + k + ".leagues"), "");
			oc.blocks = nonNull(kv.get("custom." + k + ".blocks"), "");
			ownCups.add(oc);
		}
	}

	private void loadPlayerStore(File f) {
		externalPlayers.clear();
		if (f == null || !f.isFile() || f.length() < 24) {
			return;
		}
		try {
			byte[] all = Files.readAllBytes(f.toPath());
			String magic = new String(all, 0, 8, StandardCharsets.US_ASCII);
			if (!PLAYER_STORE_MAGIC.equals(magic)) {
				return;
			}
			ByteBuffer bb = ByteBuffer.wrap(all).order(ByteOrder.LITTLE_ENDIAN);
			bb.position(8);
			int ver = bb.getInt();
			int recSize = bb.getInt();
			int cap = bb.getInt();
			int entries = bb.getInt();
			if (ver != PLAYER_STORE_VERSION || recSize != PLAYER_STORE_RECORD_SIZE
					|| (cap != PLAYER_STORE_CAPACITY && cap != 23281) || entries < 0) {
				return;
			}
			for (int i = 0; i < entries && bb.remaining() >= 12 + PLAYER_STORE_RECORD_SIZE; i++) {
				bb.getInt(); // logicalIndex
				int pid = bb.getInt();
				bb.getInt(); // fingerprint
				byte[] rec = new byte[PLAYER_STORE_RECORD_SIZE];
				bb.get(rec);
				String name = extractPlayerName(rec, pid);
				externalPlayers.add(new ExternalPlayer(pid, name, rec));
			}
		} catch (Exception ignored) {
		}
	}

	private static String extractPlayerName(byte[] rec, int fallbackId) {
		int end = 0;
		while (end + 1 < 32) {
			if (rec[end] == 0 && rec[end + 1] == 0) {
				break;
			}
			end += 2;
		}
		if (end > 0) {
			String s = new String(rec, 0, end, StandardCharsets.UTF_16LE).trim();
			if (!s.isEmpty()) {
				return s;
			}
		}
		return "Player " + fallbackId;
	}

	/**
	 * Creates a new extra league with smart defaults:
	 * - default name if blank ("New League N")
	 * - generated default PNG shield logo in dataDir/assets/leagues/league_<uid>.png
	 * - 1 default external team ("Dummy FC", 296+) with 22 "Dummy 1..22" players & numbers 1..22.
	 */
	public League createDefaultExtraLeague(String nameOrEmpty, int countryUid) throws IOException {
		if (leagues.size() >= MAX_LEAGUES) {
			throw new IOException("Maximum of " + MAX_LEAGUES + " leagues reached.");
		}
		int uid = nextLeagueUid();
		String name = (nameOrEmpty == null || nameOrEmpty.trim().isEmpty())
				? ("New League " + (leagues.size() + 1))
				: nameOrEmpty.trim();
		name = truncateUtf8(name, MAX_LEAGUE_NAME_BYTES);

		League lg = new League(uid, countryUid, name, false);
		lg.showInLeagueMode = true;
		leagues.add(lg);

		// Default shield logo PNG
		generateDefaultLeagueLogo(lg);

		// Default team ("Dummy FC") with 22 Dummy players and shirt numbers 1..22
		createDefaultExternalTeam(lg, "Dummy FC", "DUM");
		return lg;
	}

	/**
	 * Creates a new external team (296..3193) in the given league populated with
	 * 22 external "Dummy 1".."Dummy 22" players and shirt numbers 1..22 so it is
	 * immediately playable in-game (passes PESLab6's 16..32 playable roster gate).
	 */
	public ExternalTeam createDefaultExternalTeam(League lg, String teamName, String shortName) throws IOException {
		if (lg == null) {
			throw new IOException("Target league is required.");
		}
		if (lg.teamIds.size() >= MAX_TEAMS_PER_LEAGUE) {
			throw new IOException("League '" + lg.name + "' already has " + MAX_TEAMS_PER_LEAGUE + " teams.");
		}
		int id = nextExternalTeamId();
		if (id < 0) {
			throw new IOException("No free external team IDs in " + MIN_EXTERNAL_ID + ".." + MAX_EXTERNAL_ID + ".");
		}
		String clean = (teamName == null || teamName.trim().isEmpty()) ? ("Dummy FC " + (id - MIN_EXTERNAL_ID + 1)) : teamName.trim();
		String sname = (shortName == null || shortName.trim().isEmpty())
				? (clean.length() >= 3 ? clean.substring(0, 3).toUpperCase() : clean.toUpperCase())
				: shortName.trim().toUpperCase();
		if (sname.length() > 3) {
			sname = sname.substring(0, 3);
		}
		ExternalTeam t = new ExternalTeam(id, clean, sname, lg.uid);
		t.order = lg.teamIds.size();

		for (int s = 0; s < DEFAULT_DUMMY_SQUAD_SIZE; s++) {
			int pid = nextExternalPlayerId();
			if (pid < 0) {
				break;
			}
			String pName = "Dummy " + (s + 1);
			ExternalPlayer ep = new ExternalPlayer(pid, pName, buildDummyPlayerRecord(pName, s));
			externalPlayers.add(ep);
			t.roster[s] = pid;
			t.shirtNumber[s] = s + 1;
		}
		externalTeams.add(t);
		lg.teamIds.add(Integer.valueOf(id));
		generateDefaultTeamLogo(t);
		return t;
	}

	/** Generates a clean 128x128 default emblem PNG for an external team. */
	public void generateDefaultTeamLogo(ExternalTeam t) throws IOException {
		if (t == null || dataDir == null) {
			return;
		}
		BufferedImage img = buildShieldImage(t.shortName != null && !t.shortName.isEmpty() ? t.shortName : ("T" + t.id),
				new Color(40, 110, 65), new Color(18, 56, 32));
		assignExternalTeamLogoImage(t, img);
	}

	/** Assigns a BufferedImage as an external team's PNG emblem in dataDir/assets/teams/<id>/badge.png. */
	public void assignExternalTeamLogoImage(ExternalTeam t, BufferedImage img) throws IOException {
		if (t == null || img == null || dataDir == null) {
			throw new IOException("Invalid external team emblem.");
		}
		String rel = "assets/teams/" + t.id + "/badge.png";
		File dst = new File(dataDir, rel.replace('/', File.separatorChar));
		File parent = dst.getParentFile();
		if (parent != null && !parent.exists() && !parent.mkdirs()) {
			throw new IOException("Could not create directory: " + parent.getAbsolutePath());
		}
		ImageIO.write(img, "png", dst);
		t.logoRelative = rel;
	}

	public void assignExternalTeamLogo(ExternalTeam t, File sourceImage) throws IOException {
		if (t == null || sourceImage == null || !sourceImage.isFile()) {
			throw new IOException("Invalid image file.");
		}
		BufferedImage img = ImageIO.read(sourceImage);
		if (img == null) {
			throw new IOException("Selected file is not a valid image.");
		}
		assignExternalTeamLogoImage(t, img);
	}

	/** Deletes an external team (296..3193), removes it from all leagues, and cleans up orphan external players. */
	public boolean deleteExternalTeam(int teamId) {
		ExternalTeam target = null;
		for (int i = 0; i < externalTeams.size(); i++) {
			if (externalTeams.get(i).id == teamId) {
				target = externalTeams.remove(i);
				break;
			}
		}
		boolean removedFromLeague = false;
		for (int i = 0; i < leagues.size(); i++) {
			if (leagues.get(i).teamIds.remove(Integer.valueOf(teamId))) {
				removedFromLeague = true;
			}
		}
		removeOrphanExternalPlayers();
		return target != null || removedFromLeague;
	}

	public void removeOrphanExternalPlayers() {
		Set<Integer> referenced = new HashSet<Integer>();
		for (int i = 0; i < externalTeams.size(); i++) {
			ExternalTeam t = externalTeams.get(i);
			for (int s = 0; s < 32; s++) {
				if (t.roster[s] >= 5000) {
					referenced.add(Integer.valueOf(t.roster[s]));
				}
			}
		}
		for (int i = externalPlayers.size() - 1; i >= 0; i--) {
			if (!referenced.contains(Integer.valueOf(externalPlayers.get(i).id))) {
				externalPlayers.remove(i);
			}
		}
	}

	/** "Neutral composed face" bytes PESLab6 writes at record offset 84 for created players (copied from its editor). */
	private static final byte[] NEUTRAL_FACE = hexBytes(
			"00 08 01 00 1B 46 38 73 C9 08 0C 00 3E 00 00 00 0F 00 00 00 00 89 77 57 8B 08 00 00 69 04 00 70 73 DB B6 61 61 C3 86 6D");
	private static final byte[] NEUTRAL_FACE_MASK = hexBytes(
			"80 FF 00 EF 00 00 0F 00 00 00 00 FF 3F FF 07 60 E0 FF 03 00 00 00 00 00 00 F0 FF FF FF FF FF FF FF FF FF FF FF FF FF FF");

	private static byte[] hexBytes(String h) {
		String[] p = h.trim().split("\\s+");
		byte[] b = new byte[p.length];
		for (int i = 0; i < p.length; i++) {
			b[i] = (byte) Integer.parseInt(p[i], 16);
		}
		return b;
	}

	/**
	 * Created (external) players need the face-composition bits of their 124-byte record set to PESLab6's
	 * neutral value; otherwise the GDB face and hair of a record taken from another patch are applied on top of
	 * a different head layout (stretched face, hair showing teeth). Same rule as PESLab6's own editor.
	 */
	static boolean normalizeFaceData(byte[] rec) {
		if (rec == null || rec.length < 84 + NEUTRAL_FACE.length) {
			return false;
		}
		// PESLab6 "fixed created player appearance": skin colour 0, hair model 108, hair colour 7, socks 1
		boolean changed = setBits16(rec, 88, 6, 3, 0);
		changed |= setBits16(rec, 92, 0, 2047, 108);
		changed |= setBits16(rec, 94, 0, 63, 7);
		changed |= setBits16(rec, 100, 3, 3, 1);
		for (int i = 0; i < NEUTRAL_FACE.length; i++) {
			int cur = rec[84 + i] & 0xFF;
			int m = NEUTRAL_FACE_MASK[i] & 0xFF;
			int nv = (cur & ~m) | (NEUTRAL_FACE[i] & 0xFF & m);
			if (nv != cur) {
				rec[84 + i] = (byte) nv;
				changed = true;
			}
		}
		return changed;
	}

	private static boolean setBits16(byte[] b, int off, int shift, int mask, int value) {
		int cur = (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8);
		int nv = (cur & ~(mask << shift)) | ((value & mask) << shift);
		if (nv == cur) {
			return false;
		}
		b[off] = (byte) nv;
		b[off + 1] = (byte) (nv >> 8);
		return true;
	}

	/** GDB of the active patch, used to export/import the kits of external teams (may be null). */
	private GdbAssets kitGdb;

	void useGdb(GdbAssets g) {
		kitGdb = g;
	}

	/** Option File of the editor: imported players become NATIVE players of it (real faces through fserv). */
	private OptionFile kitOf;
	/** Ids imported as native players by the current import (their GDB faces are copied and mapped). */
	private final java.util.Set<Integer> importedNativeIds = new HashSet<Integer>();
	/** Short report of the last import (native players written into the Option File). */
	public String lastImportNote = "";
	/** Total native players written by imports since the project was opened. */
	public int nativeImportedTotal;

	void useOption(OptionFile of) {
		kitOf = of;
		kitGdb = of == null ? null : PatchConfig.get(of).gdb();
	}

	/** Native player ids already taken by created teams. */
	private java.util.Set<Integer> nativeIdsOfCreatedTeams() {
		java.util.Set<Integer> r = new HashSet<Integer>();
		for (int i = 0; i < externalTeams.size(); i++) {
			ExternalTeam t = externalTeams.get(i);
			for (int k = 0; k < 32; k++) {
				if (t.roster[k] > 0 && t.roster[k] < 5000) {
					r.add(Integer.valueOf(t.roster[k]));
				}
			}
		}
		return r;
	}

	/** Copies the gdb/uni/ entries of a .pes6team into GDB\\uni\\PESLab6\\<id> <name> and maps the team id to it. */
	private int importKitFolder(ExternalTeam t, java.util.zip.ZipFile zf) throws IOException {
		if (kitGdb == null || !kitGdb.ok()) {
			return 0;
		}
		File uni = kitGdb.categoryDir("uni");
		if (uni == null) {
			uni = new File(kitGdb.dir(), "uni");
		}
		String dest = "PESLab6\\" + t.id + " " + TeamTransfer.ascii(t.name).replaceAll("[^A-Za-z0-9 _-]+", "_").trim();
		File dir = new File(uni, dest.replace('\\', File.separatorChar));
		int n = 0;
		java.util.Enumeration<? extends java.util.zip.ZipEntry> en = zf.entries();
		while (en.hasMoreElements()) {
			java.util.zip.ZipEntry e = en.nextElement();
			String name = e.getName();
			if (e.isDirectory() || !name.startsWith("gdb/uni/") || name.contains("..")) {
				continue;
			}
			File out = new File(dir, name.substring("gdb/uni/".length()).replace('/', File.separatorChar));
			out.getParentFile().mkdirs();
			java.io.InputStream in = zf.getInputStream(e);
			try {
				Files.copy(in, out.toPath(), StandardCopyOption.REPLACE_EXISTING);
			} finally {
				in.close();
			}
			n++;
		}
		if (n > 0) {
			String stamp = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss").format(new java.util.Date());
			List<String> add = new ArrayList<String>();
			add.add(t.id + ",\"" + dest + "\"");
			TeamTransfer.editMap(kitGdb, "uni", new HashSet<Integer>(Arrays.asList(Integer.valueOf(t.id))), t.id, add,
					stamp);
			kitGdb.invalidate();
		}
		return n;
	}

	private static boolean copyZipEntry(java.util.zip.ZipFile zf, String name, File dest) throws IOException {
		java.util.zip.ZipEntry e = zf.getEntry(name);
		if (e == null || e.isDirectory() || name.contains("..")) {
			return false;
		}
		dest.getParentFile().mkdirs();
		java.io.InputStream in = zf.getInputStream(e);
		try {
			Files.copy(in, dest.toPath(), StandardCopyOption.REPLACE_EXISTING);
		} finally {
			in.close();
		}
		return true;
	}

	/**
	 * Faces / hair / boots / skins of the imported players: copied to GDB\<cat>\PESLab6\<team> and mapped to
	 * the NEW external player ids. Any old map.txt line of those ids (The Den may map ids 5000+ to other
	 * players) is commented out, which is what produced broken hair on imported players.
	 */
	private int importPlayerAssets(ExternalTeam t, java.util.zip.ZipFile zf, java.util.Properties props)
			throws IOException {
		if (kitGdb == null || !kitGdb.ok()) {
			return 0;
		}
		java.util.Set<Integer> ids = new HashSet<Integer>();
		for (int k = 0; k < 32; k++) {
			if (t.roster[k] >= 5000 || importedNativeIds.contains(Integer.valueOf(t.roster[k]))) {
				ids.add(Integer.valueOf(t.roster[k]));
			}
		}
		if (ids.isEmpty()) {
			return 0;
		}
		String stamp = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss").format(new java.util.Date());
		String folder = "PESLab6\\" + t.id + " " + TeamTransfer.ascii(t.name).replaceAll("[^A-Za-z0-9 _-]+", "_").trim();
		int copied = 0;
		for (int c = 0; c < TeamTransfer.CATS.length; c++) {
			String cat = TeamTransfer.CATS[c];
			List<String> add = new ArrayList<String>();
			for (int k = 0; k < 32; k++) {
				if (!ids.contains(Integer.valueOf(t.roster[k]))) {
					continue;
				}
				String rel = props.getProperty("player." + k + "." + cat);
				if (rel == null) {
					continue;
				}
				String dest = folder + "\\" + TeamTransfer.asciiPath(TeamTransfer.unnest(rel));
				File out = kitGdb.resolve(cat, dest);
				if (out == null || !copyZipEntry(zf, "gdb/" + cat + "/" + TeamTransfer.clean(rel), out)) {
					continue;
				}
				if (dest.toLowerCase().endsWith(".bin")) {
					File hd = TeamTransfer.pngFile(out);
					if (copyZipEntry(zf, TeamTransfer.pngKey("gdb/" + cat + "/" + TeamTransfer.clean(rel)), hd)) {
						shrinkPng(hd, MAX_HD_SIDE);
					}
				}
				copied++;
				String line = t.roster[k] + ",\"" + dest + "\"";
				String gl = "skins".equals(cat) ? props.getProperty("player." + k + ".gloves") : null;
				if (gl != null) {
					String gdest = folder + "\\" + TeamTransfer.asciiPath(TeamTransfer.unnest(gl));
					if (copyZipEntry(zf, "gdb/skins/" + TeamTransfer.clean(gl), kitGdb.resolve(cat, gdest))) {
						line = t.roster[k] + ", \"" + dest + "\", \"" + gdest + "\"";
					}
				}
				add.add(line);
			}
			TeamTransfer.editMap(kitGdb, cat, ids, -1, add.isEmpty() ? null : add, stamp,
					"cleared for imported external player");
		}
		kitGdb.invalidate();
		return copied;
	}

	/** Largest side (px) of the face / hair HD textures of created players. The Den's own faces are 512x512 and bigger PECH textures showed stretched faces and wrong hair in game. */
	static final int MAX_HD_SIDE = 1024;

	/** Downscales a PNG in place when a side is bigger than max (texture UVs are normalized, so no distortion). */
	static boolean shrinkPng(File f, int max) {
		try {
			int[] wh = pngSize(f);
			if (wh == null || (wh[0] <= max && wh[1] <= max)) {
				return false;
			}
			BufferedImage img = ImageIO.read(f);
			if (img == null) {
				return false;
			}
			double k = (double) max / Math.max(img.getWidth(), img.getHeight());
			int w = Math.max(1, (int) Math.round(img.getWidth() * k));
			int h = Math.max(1, (int) Math.round(img.getHeight() * k));
			BufferedImage cur = img;
			while (cur.getWidth() / 2 >= w && cur.getHeight() / 2 >= h) {
				cur = scaleTo(cur, cur.getWidth() / 2, cur.getHeight() / 2);
			}
			cur = scaleTo(cur, w, h);
			ImageIO.write(cur, "png", f);
			return true;
		} catch (Exception e) {
			return false;
		}
	}

	/** Width and height of a PNG without decoding it, or null. */
	private static int[] pngSize(File f) {
		try {
			javax.imageio.stream.ImageInputStream iis = ImageIO.createImageInputStream(f);
			try {
				java.util.Iterator<javax.imageio.ImageReader> it = ImageIO.getImageReaders(iis);
				if (!it.hasNext()) {
					return null;
				}
				javax.imageio.ImageReader r = it.next();
				try {
					r.setInput(iis);
					return new int[] { r.getWidth(0), r.getHeight(0) };
				} finally {
					r.dispose();
				}
			} finally {
				iis.close();
			}
		} catch (Exception e) {
			return null;
		}
	}

	private static BufferedImage scaleTo(BufferedImage src, int w, int h) {
		BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		try {
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			g.drawImage(src, 0, 0, w, h, null);
		} finally {
			g.dispose();
		}
		return out;
	}

	/** Shrinks the HD .png of faces and hair already copied to GDB\\<cat>\\PESLab6 by earlier imports. */
	int shrinkExistingHdTextures() {
		if (kitGdb == null || !kitGdb.ok()) {
			return 0;
		}
		int n = 0;
		String[] cats = { "faces", "hair" };
		for (int c = 0; c < cats.length; c++) {
			File cd = kitGdb.categoryDir(cats[c]);
			n += shrinkTree(cd == null ? null : new File(cd, "PESLab6"));
		}
		return n;
	}

	private static int shrinkTree(File dir) {
		File[] list = dir == null ? null : dir.listFiles();
		int n = 0;
		if (list == null) {
			return 0;
		}
		for (int i = 0; i < list.length; i++) {
			if (list[i].isDirectory()) {
				n += shrinkTree(list[i]);
			} else if (list[i].getName().toLowerCase().endsWith(".png") && shrinkPng(list[i], MAX_HD_SIDE)) {
				n++;
			}
		}
		return n;
	}

	/**
	 * Comments out map.txt lines (faces, hair, boots, skins) of created players that do not point to our own
	 * GDB\\...\\PESLab6 folders. The patch may map ids 5000+ to other players, which shows broken hair on the
	 * imported ones. Returns how many ids were cleared. Needs useGdb().
	 */
	int clearStalePlayerMaps() throws IOException {
		if (kitGdb == null || !kitGdb.ok()) {
			return 0;
		}
		String stamp = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss").format(new java.util.Date());
		int total = 0;
		for (int c = 0; c < TeamTransfer.CATS.length; c++) {
			String cat = TeamTransfer.CATS[c];
			java.util.Set<Integer> stale = new HashSet<Integer>();
			for (int i = 0; i < externalTeams.size(); i++) {
				ExternalTeam t = externalTeams.get(i);
				for (int k = 0; k < 32; k++) {
					int pid = t.roster[k];
					if (pid < 5000) {
						continue;
					}
					String rel = kitGdb.mapped(cat, pid);
					if (rel != null && !TeamTransfer.clean(rel).toLowerCase().startsWith("peslab6/")) {
						stale.add(Integer.valueOf(pid));
					}
				}
			}
			if (!stale.isEmpty()) {
				TeamTransfer.editMap(kitGdb, cat, stale, -1, null, stamp, "cleared for created player");
				total += stale.size();
			}
		}
		if (total > 0) {
			kitGdb.invalidate();
		}
		return total;
	}

	/** PESLab6 shows created players to the game (and to fserv) under "virtual" ids: persistent id + this delta. */
	static final int VIRTUAL_DELTA = 0x80B8 - 5000;

	/**
	 * Virtual id of a created player: PlayerStore slot + 0x80B8, where the slot is the persistent id minus 5000
	 * (and minus the 391 ids 6000..6390 that belong to another bank). Confirmed for 5000..5999 from the fserv log;
	 * ids 6391+ follow the same contiguous-slot rule (not yet seen in a log). Returns -1 outside the domain.
	 */
	static int virtualId(int pid) {
		if (pid >= 5000 && pid <= 5999) {
			return pid + VIRTUAL_DELTA;
		}
		if (pid >= 6391 && pid <= 37327) {
			return pid - 5000 - 391 + 0x80B8;
		}
		return -1;
	}

	/**
	 * fserv, skins and bserv look players up by the id the game sees, which for a created player is its virtual id
	 * (log: "addr ... -> player 33171" for persistent id 5219), so map.txt lines keyed by 5000+ never match.
	 * Copies every faces/hair/boots/skins line of a created player (5000..5999) to its virtual id.
	 */
	int mirrorVirtualMaps() throws IOException {
		if (kitGdb == null || !kitGdb.ok()) {
			return 0;
		}
		String stamp = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss").format(new java.util.Date());
		int total = 0;
		for (int c = 0; c < TeamTransfer.CATS.length; c++) {
			String cat = TeamTransfer.CATS[c];
			java.util.Set<Integer> virt = new HashSet<Integer>();
			List<String> add = new ArrayList<String>();
			for (int i = 0; i < externalPlayers.size(); i++) {
				int pid = externalPlayers.get(i).id;
				int vid = virtualId(pid);
				if (vid < 0) {
					continue;
				}
				String rel = kitGdb.mapped(cat, pid);
				if (rel == null) {
					continue;
				}
				virt.add(Integer.valueOf(vid));
				String line = vid + ",\"" + TeamTransfer.clean(rel).replace('/', '\\') + "\"";
				if ("skins".equals(cat)) {
					String gl = kitGdb.mapped2("skins", pid);
					if (gl != null) {
						line = vid + ", \"" + TeamTransfer.clean(rel).replace('/', '\\') + "\", \""
								+ TeamTransfer.clean(gl).replace('/', '\\') + "\"";
					}
				}
				add.add(line);
			}
			if (!virt.isEmpty()) {
				TeamTransfer.editMap(kitGdb, cat, virt, -1, add, stamp, "replaced by mirror of created player");
				total += add.size();
			}
		}
		if (total > 0) {
			kitGdb.invalidate();
		}
		return total;
	}

	/** Imports a .pes6team package (name, shortName, emblem.png, 124-byte players & shirt numbers) into an ExternalTeam. */
	public int importPes6TeamIntoExternal(ExternalTeam t, File zipFile) throws IOException {
		if (t == null || zipFile == null || !zipFile.isFile()) {
			throw new IOException("Invalid .pes6team file.");
		}
		java.util.zip.ZipFile zf = new java.util.zip.ZipFile(zipFile);
		try {
			java.util.zip.ZipEntry pe = zf.getEntry("team.properties");
			java.util.Properties props = new java.util.Properties();
			if (pe != null) {
				java.io.InputStream in = zf.getInputStream(pe);
				try {
					props.load(new InputStreamReader(in, StandardCharsets.UTF_8));
				} finally {
					in.close();
				}
			}
			String name = props.getProperty("name");
			if (name != null && !name.trim().isEmpty()) {
				t.name = name.trim();
			}
			String abv = props.getProperty("abv");
			if (abv != null && !abv.trim().isEmpty()) {
				String s = abv.trim().toUpperCase();
				t.shortName = s.length() > 3 ? s.substring(0, 3) : s;
			}

			byte[] nums = readZipBytes(zf, "of/numbers.bin");
			// Release previous external players owned exclusively by this team before replacing
			for (int s = 0; s < 32; s++) {
				t.roster[s] = -1;
				t.shirtNumber[s] = (nums != null && s < nums.length && (nums[s] & 0xFF) < 99)
						? ((nums[s] & 0xFF) + 1) : (s + 1);
			}
			removeOrphanExternalPlayers();

			int importedPlayers = 0;
			importedNativeIds.clear();
			lastImportNote = "";
			java.util.List<Integer> nativeIds = new ArrayList<Integer>();
			if (kitOf != null && kitGdb != null && kitGdb.ok()) {
				int want = 0;
				for (int k = 0; k < 32; k++) {
					byte[] r0 = readZipBytes(zf, "players/" + k + ".bin");
					if (r0 != null && r0.length == PLAYER_STORE_RECORD_SIZE) {
						want++;
					}
				}
				TeamTransfer.Alloc al = TeamTransfer.allocateFree(kitOf, nativeIdsOfCreatedTeams(), want);
				nativeIds.addAll(al.ids);
				// Not enough safe free ids: also use the Master League default players (4414..4783)
				// that no team references. They stay NATIVE (normal head + GDB face), unlike the
				// virtual ids 32952+ that the game treats as edit players (composed head).
				if (al.missing > 0) {
					java.util.Set<Integer> usedAll = TeamTransfer.referenced(kitOf, -1);
					usedAll.addAll(nativeIdsOfCreatedTeams());
					usedAll.addAll(nativeIds);
					int extra = 0;
					for (int id = Player.firstML; id < Player.firstUnused && extra < al.missing; id++) {
						if (!usedAll.contains(Integer.valueOf(id))) {
							nativeIds.add(Integer.valueOf(id));
							extra++;
						}
					}
					al.freeAgents += extra;
				}
				if (!nativeIds.isEmpty()) {
					nativeImportedTotal += nativeIds.size();
					lastImportNote = nativeIds.size() + " player(s) were written as NATIVE players of the Option File ("
							+ al.unused + " free ids, " + al.freeAgents
							+ " replaced players without a team). Save the Option File (File > Save).";
				}
			}
			int nativeUsed = 0;
			for (int k = 0; k < 32; k++) {
				byte[] rec = readZipBytes(zf, "players/" + k + ".bin");
				if (rec == null || rec.length != PLAYER_STORE_RECORD_SIZE) {
					continue;
				}
				if (nativeUsed < nativeIds.size()) {
					int nid = nativeIds.get(nativeUsed++).intValue();
					System.arraycopy(rec, 0, kitOf.data, TeamTransfer.playerAdr(nid), PLAYER_STORE_RECORD_SIZE);
					t.roster[k] = nid;
					importedNativeIds.add(Integer.valueOf(nid));
					importedPlayers++;
					continue;
				}
				int newPid = nextExternalPlayerId();
				if (newPid < 0) {
					break;
				}
				String pName = extractPlayerName(rec, newPid);
				ExternalPlayer ep = new ExternalPlayer(newPid, pName, rec);
				externalPlayers.add(ep);
				t.roster[k] = newPid;
				importedPlayers++;
			}
			// Ensure at least 16 players so PESLab6 playable roster gate is satisfied
			for (int k = 0; k < 32 && countAssignedSlots(t) < 16; k++) {
				if (t.roster[k] < 0) {
					int newPid = nextExternalPlayerId();
					if (newPid < 0) {
						break;
					}
					String pName = "Dummy " + (k + 1);
					externalPlayers.add(new ExternalPlayer(newPid, pName, buildDummyPlayerRecord(pName, k)));
					t.roster[k] = newPid;
				}
			}

			java.util.zip.ZipEntry embEntry = zf.getEntry("emblem.png");
			if (embEntry != null) {
				java.io.InputStream ein = zf.getInputStream(embEntry);
				try {
					BufferedImage emb = ImageIO.read(ein);
					if (emb != null) {
						assignExternalTeamLogoImage(t, emb);
					}
				} finally {
					ein.close();
				}
			}
			try {
				importKitFolder(t, zf);
			} catch (IOException ex) {
				// kits are optional: the team itself was imported
			}
			try {
				importPlayerAssets(t, zf, props);
			} catch (IOException ex) {
				// faces are optional: the team itself was imported
			}
			return importedPlayers;
		} finally {
			zf.close();
		}
	}

	/** Exports an ExternalTeam (name, shortName, emblem.png, players & numbers) as a standard .pes6team ZIP package. */
	public int exportExternalTeamAsPes6Team(ExternalTeam t, League lg, File outZip) throws IOException {
		if (t == null || outZip == null) {
			throw new IOException("Invalid export parameters.");
		}
		java.util.Properties p = new java.util.Properties();
		p.setProperty("format", "1");
		p.setProperty("kind", "club");
		p.setProperty("name", t.name);
		p.setProperty("abv", nonNull(t.shortName, "DUM"));
		p.setProperty("group", lg != null ? lg.name : "Extra League");
		p.setProperty("squadSize", "32");

		byte[] numbers = new byte[32];
		Arrays.fill(numbers, (byte) 0xFF);

		java.util.zip.ZipOutputStream zos = new java.util.zip.ZipOutputStream(new FileOutputStream(outZip));
		int exportedPlayers = 0;
		try {
			for (int k = 0; k < 32; k++) {
				int num = t.shirtNumber[k];
				if (num >= 1 && num <= 99) {
					numbers[k] = (byte) (num - 1);
				}
				int pid = t.roster[k];
				if (pid < 0) {
					continue;
				}
				ExternalPlayer ep = findExternalPlayerById(pid);
				byte[] rec = ep != null ? ep.record : null;
				String pname = ep != null ? ep.name : null;
				if (rec == null && kitOf != null && pid > 0 && pid < 5000
						&& TeamTransfer.playerAdr(pid) + PLAYER_STORE_RECORD_SIZE <= kitOf.data.length) {
					rec = new byte[PLAYER_STORE_RECORD_SIZE];
					System.arraycopy(kitOf.data, TeamTransfer.playerAdr(pid), rec, 0, PLAYER_STORE_RECORD_SIZE);
					pname = extractPlayerName(rec, pid);
				}
				if (rec == null) {
					rec = buildDummyPlayerRecord("Dummy " + (k + 1), k);
					pname = "Dummy " + (k + 1);
				}
				p.setProperty("player." + k + ".id", String.valueOf(pid));
				p.setProperty("player." + k + ".name", pname);
				putZipEntry(zos, "players/" + k + ".bin", rec);
				exportedPlayers++;
			}
			p.setProperty("players", String.valueOf(exportedPlayers));
			putZipEntry(zos, "of/numbers.bin", numbers);

			File logo = resolveAssetFile(t.logoRelative);
			if (logo != null && logo.isFile()) {
				putZipEntry(zos, "emblem.png", Files.readAllBytes(logo.toPath()));
			}

			if (kitGdb != null && kitGdb.ok()) {
				java.util.Set<String> storedKeys = new HashSet<String>();
				Map<String, byte[]> af = new LinkedHashMap<String, byte[]>();
				for (int k = 0; k < 32; k++) {
					if (t.roster[k] < 0) {
						continue;
					}
					for (int c = 0; c < TeamTransfer.CATS.length; c++) {
						String cat = TeamTransfer.CATS[c];
						String arel = kitGdb.mapped(cat, t.roster[k]);
						if (arel != null && TeamTransfer.storeFile(af, storedKeys, kitGdb, cat, arel)) {
							p.setProperty("player." + k + "." + cat, TeamTransfer.clean(arel));
						}
					}
					String agl = kitGdb.mapped2("skins", t.roster[k]);
					if (agl != null && TeamTransfer.storeFile(af, storedKeys, kitGdb, "skins", agl)) {
						p.setProperty("player." + k + ".gloves", TeamTransfer.clean(agl));
					}
				}
				for (Map.Entry<String, byte[]> ae : af.entrySet()) {
					putZipEntry(zos, ae.getKey(), ae.getValue());
				}
				String rel = kitGdb.mapped("uni", t.id);
				File kdir = rel == null ? null : kitGdb.resolve("uni", rel);
				if (kdir != null && kdir.isDirectory()) {
					Map<String, byte[]> kf = new LinkedHashMap<String, byte[]>();
					int kn = TeamTransfer.addTree(kf, "gdb/uni/", kdir, "");
					for (Map.Entry<String, byte[]> ke : kf.entrySet()) {
						putZipEntry(zos, ke.getKey(), ke.getValue());
					}
					p.setProperty("kit.folder", TeamTransfer.clean(rel));
					p.setProperty("kit.files", String.valueOf(kn));
				}
			}

			java.io.ByteArrayOutputStream pb = new java.io.ByteArrayOutputStream();
			OutputStreamWriter pw = new OutputStreamWriter(pb, StandardCharsets.UTF_8);
			p.store(pw, "PES 6 Editor AIo external team package");
			pw.flush();
			putZipEntry(zos, "team.properties", pb.toByteArray());
		} finally {
			zos.close();
		}
		return exportedPlayers;
	}

	private static int countAssignedSlots(ExternalTeam t) {
		int n = 0;
		for (int i = 0; i < 32; i++) {
			if (t.roster[i] >= 0) {
				n++;
			}
		}
		return n;
	}

	private static byte[] readZipBytes(java.util.zip.ZipFile zf, String entryName) throws IOException {
		java.util.zip.ZipEntry ze = zf.getEntry(entryName);
		if (ze == null) {
			return null;
		}
		java.io.InputStream in = zf.getInputStream(ze);
		try {
			java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
			byte[] buf = new byte[4096];
			int r;
			while ((r = in.read(buf)) != -1) {
				bos.write(buf, 0, r);
			}
			return bos.toByteArray();
		} finally {
			in.close();
		}
	}

	private static void putZipEntry(java.util.zip.ZipOutputStream zos, String name, byte[] data) throws IOException {
		java.util.zip.ZipEntry ze = new java.util.zip.ZipEntry(name);
		zos.putNextEntry(ze);
		zos.write(data);
		zos.closeEntry();
	}

	/** Generates a clean 128x128 default shield PNG for a league in dataDir/assets/leagues/<uid>/logo.png. */
	public void generateDefaultLeagueLogo(League lg) throws IOException {
		if (lg == null || dataDir == null) {
			return;
		}
		BufferedImage img = buildShieldImage(buildBadgeText(lg.name, lg.uid),
				new Color(24, 66, 138), new Color(12, 32, 74));
		String rel = "assets/leagues/" + lg.uid + "/logo.png";
		File dst = new File(dataDir, rel.replace('/', File.separatorChar));
		File parent = dst.getParentFile();
		if (parent != null && !parent.exists() && !parent.mkdirs()) {
			throw new IOException("Could not create directory: " + parent.getAbsolutePath());
		}
		ImageIO.write(img, "png", dst);
		lg.logoRelative = rel;
	}

	private static BufferedImage buildShieldImage(String badge, Color topColor, Color botColor) {
		BufferedImage img = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		try {
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			Polygon shield = new Polygon(
					new int[] { 20, 108, 108, 64, 20 },
					new int[] { 14, 14, 78, 114, 78 }, 5);
			g.setPaint(new GradientPaint(0, 14, topColor, 0, 114, botColor));
			g.fillPolygon(shield);
			g.setColor(new Color(225, 185, 65));
			g.setStroke(new BasicStroke(5f));
			g.drawPolygon(shield);

			g.setFont(new Font("SansSerif", Font.BOLD, badge.length() <= 2 ? 38 : 28));
			g.setColor(Color.WHITE);
			FontMetrics fm = g.getFontMetrics();
			int tx = (128 - fm.stringWidth(badge)) / 2;
			int ty = 58 + (fm.getAscent() - fm.getDescent()) / 2;
			g.drawString(badge, tx, ty);
		} finally {
			g.dispose();
		}
		return img;
	}

	private static String buildBadgeText(String name, int uid) {
		if (name != null) {
			String[] parts = name.trim().split("\\s+");
			StringBuilder sb = new StringBuilder();
			for (int i = 0; i < parts.length && sb.length() < 3; i++) {
				if (parts[i].length() > 0 && Character.isLetterOrDigit(parts[i].charAt(0))) {
					sb.append(Character.toUpperCase(parts[i].charAt(0)));
				}
			}
			if (sb.length() >= 2) {
				return sb.toString();
			}
		}
		return "L" + (uid + 1);
	}

	/** Builds a valid 124-byte PES 6 player record for a Dummy player (slot 0 & 11 = GK). */
	public static byte[] buildDummyPlayerRecord(String name, int slotIndex) {
		byte[] rec = new byte[PLAYER_STORE_RECORD_SIZE];
		String clean = name == null ? "Dummy" : name.trim();
		if (clean.length() > 15) {
			clean = clean.substring(0, 15);
		}
		byte[] u16 = clean.getBytes(StandardCharsets.UTF_16LE);
		System.arraycopy(u16, 0, rec, 0, Math.min(30, u16.length));
		byte[] asc = clean.toUpperCase().getBytes(StandardCharsets.US_ASCII);
		System.arraycopy(asc, 0, rec, 32, Math.min(15, asc.length));
		// Balanced default stats (~70) in PES 6 stat bytes (48..105)
		for (int i = 52; i < 96; i++) {
			rec[i] = (byte) 70;
		}
		// Basic registered position flag (GK for slots 0 & 11)
		if (slotIndex == 0 || slotIndex == 11) {
			rec[50] = (byte) 0x01; // GK
		} else if (slotIndex <= 4 || (slotIndex >= 12 && slotIndex <= 15)) {
			rec[50] = (byte) 0x04; // CB/DF
		} else if (slotIndex <= 8 || (slotIndex >= 16 && slotIndex <= 18)) {
			rec[50] = (byte) 0x08; // CM/MF
		} else {
			rec[50] = (byte) 0x0C; // CF/FW
		}
		normalizeFaceData(rec);
		return rec;
	}

	/** Returns the next free external player ID accepted by IsExternalPlayerIdForBridge (5000..5999, 6391..37327). */
	public int nextExternalPlayerId() {
		Set<Integer> used = new HashSet<Integer>();
		for (int i = 0; i < externalPlayers.size(); i++) {
			used.add(Integer.valueOf(externalPlayers.get(i).id));
		}
		for (int i = 0; i < externalTeams.size(); i++) {
			ExternalTeam t = externalTeams.get(i);
			for (int s = 0; s < 32; s++) {
				if (t.roster[s] >= 5000) {
					used.add(Integer.valueOf(t.roster[s]));
				}
			}
		}
		for (int id = 5000; id <= 5999; id++) {
			if (!used.contains(Integer.valueOf(id))) {
				return id;
			}
		}
		for (int id = 6391; id <= 37327; id++) {
			if (!used.contains(Integer.valueOf(id))) {
				return id;
			}
		}
		return -1;
	}

	public ExternalPlayer findExternalPlayerById(int id) {
		for (int i = 0; i < externalPlayers.size(); i++) {
			if (externalPlayers.get(i).id == id) {
				return externalPlayers.get(i);
			}
		}
		return null;
	}

	/**
	 * Detects accidental vanilla 2006 Konami unnamed_535.flg (94,400 B) / unnamed_536.flg (201,216 B)
	 * inside kitserver/dat/0_text.afs/ that shadow a patch's real club emblems in-game.
	 */
	public static List<File> findShadowingVanillaEmblems(File gameDir) {
		List<File> found = new ArrayList<File>();
		if (gameDir == null || !gameDir.isDirectory()) {
			return found;
		}
		File[] ksCandidates = { new File(gameDir, "kitserver"), new File(gameDir, "Kitserver") };
		Set<String> seen = new HashSet<String>();
		for (int k = 0; k < ksCandidates.length; k++) {
			File dir = new File(new File(ksCandidates[k], "dat"), "0_text.afs");
			if (!dir.isDirectory()) {
				continue;
			}
			File f535 = new File(dir, "unnamed_535.flg");
			File f536 = new File(dir, "unnamed_536.flg");
			if (f535.isFile() && GameEmblems.isVanillaKonamiPack(f535) && seen.add(f535.getAbsolutePath().toLowerCase())) {
				found.add(f535);
			}
			if (f536.isFile() && GameEmblems.isVanillaKonamiPack(f536) && seen.add(f536.getAbsolutePath().toLowerCase())) {
				found.add(f536);
			}
		}
		return found;
	}

	/** Safely renames shadowing vanilla unnamed_535/536.flg files to .bak-<stamp> so patch emblems appear in-game. */
	public static int restoreShadowedVanillaEmblems(File gameDir) {
		List<File> list = findShadowingVanillaEmblems(gameDir);
		if (list.isEmpty()) {
			return 0;
		}
		String stamp = ExeLeagues.stamp();
		int renamed = 0;
		for (int i = 0; i < list.size(); i++) {
			File f = list.get(i);
			File bak = new File(f.getParentFile(), f.getName() + ".bak-" + stamp);
			if (f.renameTo(bak)) {
				renamed++;
			}
		}
		return renamed;
	}

	/** Validate all PESLab6 limits before writing. Throws IOException on violation. */
	public void validate() throws IOException {
		if (leagues.size() < 8 || leagues.size() > MAX_LEAGUES) {
			throw new IOException("League count must be between 8 and " + MAX_LEAGUES + " (got " + leagues.size() + ").");
		}
		Set<Integer> seenLeagueUids = new HashSet<Integer>();
		for (int i = 0; i < leagues.size(); i++) {
			League lg = leagues.get(i);
			if (!seenLeagueUids.add(Integer.valueOf(lg.uid))) {
				throw new IOException("Duplicate league UID: " + lg.uid);
			}
			if (lg.name == null || lg.name.trim().isEmpty()) {
				throw new IOException("League #" + lg.uid + " has an empty name.");
			}
			if (lg.name.getBytes(StandardCharsets.UTF_8).length > MAX_LEAGUE_NAME_BYTES) {
				throw new IOException("League '" + lg.name + "' exceeds " + MAX_LEAGUE_NAME_BYTES + " UTF-8 bytes.");
			}
			if (lg.teamIds.size() > MAX_TEAMS_PER_LEAGUE) {
				throw new IOException("League '" + lg.name + "' exceeds " + MAX_TEAMS_PER_LEAGUE + " teams.");
			}
		}
		Set<Integer> seenIds = new HashSet<Integer>();
		for (int i = 0; i < externalTeams.size(); i++) {
			ExternalTeam t = externalTeams.get(i);
			if (t.id < MIN_EXTERNAL_ID || t.id > MAX_EXTERNAL_ID) {
				throw new IOException("External team ID " + t.id + " out of valid range [" + MIN_EXTERNAL_ID + ".." + MAX_EXTERNAL_ID + "].");
			}
			if (!seenIds.add(Integer.valueOf(t.id))) {
				throw new IOException("Duplicate external team ID: " + t.id);
			}
		}
		if (ownCups.size() > MAX_OWN_CUPS) {
			throw new IOException("Custom cup count exceeds " + MAX_OWN_CUPS + ".");
		}
	}

	/** Save project INI files into dataDir with .bak-<stamp> backups. */
	public void save() throws IOException {
		validate();
		if (!dataDir.exists() && !dataDir.mkdirs()) {
			throw new IOException("Could not create directory: " + dataDir.getAbsolutePath());
		}
		String stamp = ExeLeagues.stamp();
		writeEditorProject(new File(dataDir, "editor_project.ini"), stamp);
		writeExternalTeams(new File(dataDir, "external_teams.ini"), stamp);
		writeCups(new File(dataDir, "PESLab6_Cups_v1.ini"), stamp);
	}

	/** Saves project INI files AND publishes the complete runtime/ snapshot for PesLab6_RuntimeLoader. */
	public File saveAndPublish(OptionFile of) throws IOException {
		ensureExtraLeagueLogos();
		try {
			kitGdb = PatchConfig.get(of).gdb();
			clearStalePlayerMaps();
			mirrorVirtualMaps();
			shrinkExistingHdTextures();
		} catch (IOException e) {
			// optional cleanup: never blocks Save & Publish
		}
		save();
		return publishRuntime(of);
	}

	/** True when an existing project on disk has any extra league missing runtime/assets/leagues/<uid>/logo.png. */
	public boolean needsRuntimeLogoRepair() {
		if (dataDir == null || !new File(dataDir, "editor_project.ini").isFile()) {
			return false;
		}
		File runtimeDir = new File(dataDir, "runtime");
		for (int i = 0; i < leagues.size(); i++) {
			League lg = leagues.get(i);
			File expected = new File(runtimeDir, ("assets/leagues/" + lg.uid + "/logo.png").replace('/', File.separatorChar));
			if (!expected.isFile()) {
				if (!lg.original || lg.uid >= 8 || resolveLeagueLogoSource(lg) != null) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * Ensures every extra league has a valid PNG logo stored at dataDir/assets/leagues/<uid>/logo.png
	 * (migrating legacy league_<uid>.png files from dataDir or runtime/ if present, or generating a default shield).
	 */
	public void ensureExtraLeagueLogos() throws IOException {
		if (dataDir == null) {
			return;
		}
		for (int i = 0; i < leagues.size(); i++) {
			League lg = leagues.get(i);
			String stdRel = "assets/leagues/" + lg.uid + "/logo.png";
			File stdFile = new File(dataDir, stdRel.replace('/', File.separatorChar));
			File src = resolveLeagueLogoSource(lg);
			if (src != null && src.isFile()) {
				if (!src.getCanonicalPath().equalsIgnoreCase(stdFile.getCanonicalPath())) {
					File parent = stdFile.getParentFile();
					if (parent != null && !parent.exists()) {
						parent.mkdirs();
					}
					Files.copy(src.toPath(), stdFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
				}
				lg.logoRelative = stdRel;
			} else if (!lg.original || lg.uid >= 8) {
				generateDefaultLeagueLogo(lg);
			}
		}
	}

	/**
	 * Generates .peslab6/PESLab6_Data/runtime/ with leagues.ini, countries.ini,
	 * registry.ini, team_league_registry.ini (with full reciprocity metadata),
	 * PESLab6_TeamAssignments.txt, PESLab6_PlayerStore.bin, and league/country logos.
	 */
	public File publishRuntime(OptionFile of) throws IOException {
		validate();
		File runtimeDir = new File(dataDir, "runtime");
		File leagueAssetsDir = new File(runtimeDir, "assets" + File.separator + "leagues");
		File countryAssetsDir = new File(runtimeDir, "assets" + File.separator + "countries");
		File teamAssetsDir = new File(runtimeDir, "assets" + File.separator + "teams");
		File[] dirs = { runtimeDir, leagueAssetsDir, countryAssetsDir, teamAssetsDir };
		for (int i = 0; i < dirs.length; i++) {
			if (!dirs[i].exists() && !dirs[i].mkdirs()) {
				throw new IOException("Could not create runtime directory: " + dirs[i].getAbsolutePath());
			}
		}

		// Publish league logos into runtime/assets/leagues/<uid>/logo.png (exact path expected by PesLab6_RuntimeLoader!)
		ensureExtraLeagueLogos();
		Map<Integer, String> publishedLeagueLogos = new HashMap<Integer, String>();
		for (int i = 0; i < leagues.size(); i++) {
			League lg = leagues.get(i);
			File src = resolveLeagueLogoSource(lg);
			if (src != null && src.isFile()) {
				String rel = "assets/leagues/" + lg.uid + "/logo.png";
				File dst = new File(runtimeDir, rel.replace('/', File.separatorChar));
				File dstParent = dst.getParentFile();
				if (dstParent != null && !dstParent.exists()) {
					dstParent.mkdirs();
				}
				Files.copy(src.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING);
				lg.logoRelative = rel;
				publishedLeagueLogos.put(Integer.valueOf(lg.uid), rel);
			}
		}
		Map<Integer, String> publishedCountryLogos = new HashMap<Integer, String>();
		for (int i = 0; i < countries.size(); i++) {
			Country c = countries.get(i);
			File src = resolveAssetFile(c.logoRelative);
			if (src != null && src.isFile()) {
				String rel = "assets/countries/country_" + c.uid + ".png";
				File dst = new File(runtimeDir, rel.replace('/', File.separatorChar));
				Files.copy(src.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING);
				publishedCountryLogos.put(Integer.valueOf(c.uid), rel);
			}
		}
		// Publish external team emblems into runtime/assets/teams/<id>/badge.png and GDB/PESLab6/emblems/<id>.png
		File gdbEmblemsDir = findGdbPeslabEmblemsDir();
		for (int i = 0; i < externalTeams.size(); i++) {
			ExternalTeam t = externalTeams.get(i);
			File src = resolveTeamLogoSource(t);
			if (src == null || !src.isFile()) {
				generateDefaultTeamLogo(t);
				src = resolveTeamLogoSource(t);
			}
			if (src != null && src.isFile()) {
				String rel = "assets/teams/" + t.id + "/badge.png";
				File dst = new File(runtimeDir, rel.replace('/', File.separatorChar));
				File dstParent = dst.getParentFile();
				if (dstParent != null && !dstParent.exists()) {
					dstParent.mkdirs();
				}
				Files.copy(src.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING);
				if (gdbEmblemsDir != null) {
					if (!gdbEmblemsDir.exists()) {
						gdbEmblemsDir.mkdirs();
					}
					BufferedImage big = ImageIO.read(src);
					if (big != null) {
						BufferedImage sm = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
						Graphics2D g64 = sm.createGraphics();
						try {
							g64.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
							g64.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
							g64.drawImage(big, 0, 0, 64, 64, null);
						} finally {
							g64.dispose();
						}
						ImageIO.write(sm, "png", new File(gdbEmblemsDir, t.id + ".png"));
					} else {
						Files.copy(src.toPath(), new File(gdbEmblemsDir, t.id + ".png").toPath(),
								StandardCopyOption.REPLACE_EXISTING);
					}
				}
			}
		}

		int extPlayerCount = writePlayerStore(new File(runtimeDir, "PESLab6_PlayerStore.bin"));
		writeRuntimeLeagues(new File(runtimeDir, "leagues.ini"), publishedLeagueLogos);
		writeRuntimeCountries(new File(runtimeDir, "countries.ini"), publishedCountryLogos);
		writeRuntimeRegistry(new File(runtimeDir, "registry.ini"), extPlayerCount);
		writeEmblemServerRegistry(new File(runtimeDir, "emblem_registry.ini"), extPlayerCount);
		File ksEmblemReg = findKitserverEmblemRegistryFile();
		if (ksEmblemReg != null) {
			File ksParent = ksEmblemReg.getParentFile();
			if (ksParent != null && !ksParent.exists()) {
				ksParent.mkdirs();
			}
			writeEmblemServerRegistry(ksEmblemReg, extPlayerCount);
		}
		writeRuntimeTeamLeagueRegistry(new File(runtimeDir, "team_league_registry.ini"), of);
		writeRuntimeTeamAssignments(new File(runtimeDir, "PESLab6_TeamAssignments.txt"));
		PesLab6League32.annotateDirectory(runtimeDir);

		File gd = gameDir();
		if (gd != null) {
			PesLab6RuntimeInstaller.writeRuntimePathLink(gd, runtimeDir);
			try {
				PesLab6RuntimeInstaller.installKitserverModules(gd);
			} catch (IOException e) {
				System.err.println("PESLab6 Kitserver modules not installed: " + e.getMessage());
			}
			File origExe = (of != null && of.fileName != null) ? ExeLeagues.exeOf(of) : new File(gd, "PES6.exe");
			PesLab6RuntimeInstaller.ensureInjectedLauncher(gd, origExe);
		}
		return runtimeDir;
	}

	private void writeRuntimeLeagues(File f, Map<Integer, String> logos) throws IOException {
		int count = leagues.size();
		int pages = (count + 7) / 8;
		BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8));
		try {
			w.write("; PESLab6 logical league database generated by PES 6 Editor AIo\r\n");
			w.write("[meta]\r\n");
			w.write("format=" + FORMAT_RUNTIME_LEAGUES + "\r\n");
			w.write("league_count=" + count + "\r\n");
			w.write("league_page_count=" + pages + "\r\n");
			for (int pg = 0; pg < pages; pg++) {
				StringBuilder uids = new StringBuilder();
				for (int i = pg * 8; i < Math.min(count, pg * 8 + 8); i++) {
					if (uids.length() > 0) {
						uids.append(',');
					}
					uids.append(leagues.get(i).uid);
				}
				w.write("league_page_" + (pg + 1) + "_uids=" + uids + "\r\n");
			}
			w.write("physical_slots=8\r\n");
			w.write("max_logical_leagues=" + MAX_LEAGUES + "\r\n");
			w.write("max_teams_per_league=" + MAX_TEAMS_PER_LEAGUE + "\r\n");
			w.write("\r\n");

			for (int i = 0; i < count; i++) {
				League lg = leagues.get(i);
				int pos = i + 1;
				int page = (i / 8) + 1;
				int slot = (i % 8) + 1;
				int physUid = i % 8;

				List<Integer> origIds = new ArrayList<Integer>();
				List<Integer> extIds = new ArrayList<Integer>();
				List<Integer> page1 = new ArrayList<Integer>();
				List<Integer> page2 = new ArrayList<Integer>();
				for (int k = 0; k < lg.teamIds.size(); k++) {
					int tid = lg.teamIds.get(k).intValue();
					if (tid >= MIN_EXTERNAL_ID && tid <= MAX_EXTERNAL_ID) {
						extIds.add(Integer.valueOf(tid));
					} else {
						origIds.add(Integer.valueOf(tid));
					}
					if (k < 20) {
						page1.add(Integer.valueOf(tid));
					} else if (k < MAX_TEAMS_PER_LEAGUE) {
						page2.add(Integer.valueOf(tid));
					}
				}

				w.write("[league." + i + "]\r\n");
				w.write("uid=" + lg.uid + "\r\n");
				w.write("index=" + i + "\r\n");
				w.write("logical_index=" + i + "\r\n");
				w.write("league_index=" + i + "\r\n");
				w.write("logical_league_index=" + i + "\r\n");
				w.write("position=" + pos + "\r\n");
				w.write("league_position=" + pos + "\r\n");
				w.write("page=" + page + "\r\n");
				w.write("logical_page=" + page + "\r\n");
				w.write("league_page=" + page + "\r\n");
				w.write("slot=" + slot + "\r\n");
				w.write("physical_uid=" + physUid + "\r\n");
				w.write("name=" + lg.name + "\r\n");
				w.write("original=" + (lg.original ? "1" : "0") + "\r\n");
				w.write("country_uid=" + lg.countryUid + "\r\n");
				w.write("show_in_league_mode=" + (lg.showInLeagueMode ? "1" : "0") + "\r\n");
				String logoRel = logos.get(Integer.valueOf(lg.uid));
				w.write("logo=" + (logoRel != null ? logoRel : "") + "\r\n");
				w.write("team_count=" + lg.teamIds.size() + "\r\n");
				w.write("original_count=" + origIds.size() + "\r\n");
				w.write("external_count=" + extIds.size() + "\r\n");
				w.write("all_ids=" + joinInts(lg.teamIds) + "\r\n");
				w.write("original_ids=" + joinInts(origIds) + "\r\n");
				w.write("external_ids=" + joinInts(extIds) + "\r\n");
				w.write("team_page_1=" + joinInts(page1) + "\r\n");
				w.write("team_page_2=" + joinInts(page2) + "\r\n");
				w.write("league_mode=0\r\n");
				w.write("total_count=" + lg.teamIds.size() + "\r\n");
				w.write("team_page_count=" + (page2.isEmpty() ? 1 : 2) + "\r\n");
				w.write("\r\n");
			}
		} finally {
			w.close();
		}
	}

	private void writeRuntimeCountries(File f, Map<Integer, String> logos) throws IOException {
		BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8));
		try {
			w.write("; PESLab6 countries hierarchy generated by PES 6 Editor AIo\r\n");
			w.write("[meta]\r\n");
			w.write("format=" + FORMAT_RUNTIME_COUNTRIES + "\r\n");
			int written = 0;
			for (int i = 0; i < countries.size(); i++) {
				Country c = countries.get(i);
				List<Integer> uids = new ArrayList<Integer>();
				for (int j = 0; j < leagues.size(); j++) {
					League lg = leagues.get(j);
					if (lg.countryUid == c.uid) {
						uids.add(Integer.valueOf(lg.uid));
					}
				}
				if (uids.isEmpty()) {
					continue;
				}
				w.write("\r\n[country." + written + "]\r\n");
				w.write("uid=" + c.uid + "\r\n");
				w.write("name=" + c.name + "\r\n");
				String logoRel = logos.get(Integer.valueOf(c.uid));
				w.write("logo=" + (logoRel != null ? logoRel : "") + "\r\n");
				w.write("league_uids=" + joinInts(uids) + "\r\n");
				written++;
			}
		} finally {
			w.close();
		}
	}

	/**
	 * PESLab6's own editor only publishes teams whose short name is exactly three letters or digits
	 * ({@code [A-Za-z0-9]{3}}); keep the runtime files within that contract.
	 */
	static String runtimeShort(ExternalTeam t) {
		StringBuilder sb = new StringBuilder();
		String src = nonNull(t.shortName, "");
		for (int i = 0; i < src.length() && sb.length() < 3; i++) {
			char c = Character.toUpperCase(src.charAt(i));
			if ((c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')) {
				sb.append(c);
			}
		}
		if (sb.length() < 3) {
			String nm = nonNull(t.name, "");
			for (int i = 0; i < nm.length() && sb.length() < 3; i++) {
				String d = java.text.Normalizer.normalize(String.valueOf(nm.charAt(i)), java.text.Normalizer.Form.NFD);
				char c = d.isEmpty() ? ' ' : Character.toUpperCase(d.charAt(0));
				if ((c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')) {
					sb.append(c);
				}
			}
		}
		while (sb.length() < 3) {
			sb.append('X');
		}
		return sb.toString();
	}

	private void writeRuntimeRegistry(File f, int extPlayerCount) throws IOException {
		Map<Integer, Integer> leagueIdxByUid = new HashMap<Integer, Integer>();
		for (int i = 0; i < leagues.size(); i++) {
			leagueIdxByUid.put(Integer.valueOf(leagues.get(i).uid), Integer.valueOf(i));
		}
		BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8));
		try {
			w.write("; PESLab6 Dynamic Team Registry v4\r\n");
			w.write("[registry]\r\n");
			w.write("first_external_id=" + MIN_EXTERNAL_ID + "\r\n");
			w.write("external_team_count=" + externalTeams.size() + "\r\n");
			w.write("external_player_count=" + extPlayerCount + "\r\n");
			w.write("player_store=PESLab6_PlayerStore.bin\r\n");
			w.write("team_assignment_store=PESLab6_TeamAssignments.txt\r\n");
			w.write("team_league_registry=team_league_registry.ini\r\n");
			w.write("team_league_registry_format=" + FORMAT_TEAM_LEAGUE_REGISTRY + "\r\n");
			w.write("player_store_capacity=" + PLAYER_STORE_CAPACITY + "\r\n");
			w.write("player_store_record_size=" + PLAYER_STORE_RECORD_SIZE + "\r\n");
			w.write("\r\n");

			for (int i = 0; i < externalTeams.size(); i++) {
				ExternalTeam t = externalTeams.get(i);
				Integer lIdx = leagueIdxByUid.get(Integer.valueOf(t.leagueUid));
				int emblemKey = 0x2000 + (t.id - MIN_EXTERNAL_ID);
				w.write("[team." + t.id + "]\r\n");
				w.write("id=" + t.id + "\r\n");
				w.write("name=" + t.name + "\r\n");
				w.write("short_name=" + runtimeShort(t) + "\r\n");
				w.write("league_uid=" + t.leagueUid + "\r\n");
				w.write("league_index=" + (lIdx != null ? lIdx.intValue() : 0) + "\r\n");
				w.write("order=" + t.order + "\r\n");
				w.write(String.format("emblem_key=0x%04X\r\n", Integer.valueOf(emblemKey)));
				w.write("image=" + t.id + ".png\r\n");
				for (int s = 0; s < 32; s++) {
					if (t.shirtNumber[s] >= 1 && t.shirtNumber[s] <= 99) {
						w.write("shirt_" + s + "=" + t.shirtNumber[s] + "\r\n");
					}
				}
				w.write("\r\n");
			}
		} finally {
			w.close();
		}
	}

	private void writeEmblemServerRegistry(File f, int extPlayerCount) throws IOException {
		Map<Integer, Integer> leagueIdxByUid = new HashMap<Integer, Integer>();
		for (int i = 0; i < leagues.size(); i++) {
			leagueIdxByUid.put(Integer.valueOf(leagues.get(i).uid), Integer.valueOf(i));
		}
		BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8));
		try {
			w.write("; EmblemServer registry: external teams only. Native teams use the user's own patch resources.\r\n");
			w.write("[registry]\r\n");
			w.write("first_external_id=" + MIN_EXTERNAL_ID + "\r\n");
			w.write("original_team_count=0\r\n");
			w.write("external_team_count=" + externalTeams.size() + "\r\n");
			w.write("external_player_count=" + extPlayerCount + "\r\n\r\n");
			for (int i = 0; i < externalTeams.size(); i++) {
				ExternalTeam t = externalTeams.get(i);
				Integer lIdx = leagueIdxByUid.get(Integer.valueOf(t.leagueUid));
				int idx = lIdx != null ? lIdx.intValue() : 0;
				League lg = findLeagueByUid(t.leagueUid);
				int emblemKey = 0x2000 + (t.id - MIN_EXTERNAL_ID);
				w.write("[team." + t.id + "]\r\n");
				w.write("name=" + t.name + "\r\n");
				w.write("short_name=" + runtimeShort(t) + "\r\n");
				w.write("league_uid=" + t.leagueUid + "\r\n");
				w.write("league_index=" + idx + "\r\n");
				w.write("logical_league_index=" + idx + "\r\n");
				w.write("league_page=" + ((idx / 8) + 1) + "\r\n");
				w.write("physical_uid=" + (idx % 8) + "\r\n");
				w.write("league_position=" + (idx + 1) + "\r\n");
				w.write("team_order=" + t.order + "\r\n");
				w.write("league_name=" + (lg != null ? lg.name : "") + "\r\n");
				w.write(String.format("emblem_key=0x%04X\r\n", Integer.valueOf(emblemKey)));
				w.write("badge=assets/teams/" + t.id + "/badge.png\r\n\r\n");
			}
		} finally {
			w.close();
		}
	}

	private void writeRuntimeTeamLeagueRegistry(File f, OptionFile of) throws IOException {
		int count = leagues.size();
		int pages = (count + 7) / 8;
		Map<Integer, ExternalTeam> extById = new HashMap<Integer, ExternalTeam>();
		for (int i = 0; i < externalTeams.size(); i++) {
			ExternalTeam t = externalTeams.get(i);
			extById.put(Integer.valueOf(t.id), t);
		}

		// Precompute exact totals & deduplicated per-league team lists for strict reciprocity checks
		List<List<Integer>> leagueTeamsClean = new ArrayList<List<Integer>>();
		Set<Integer> globalSeen = new HashSet<Integer>();
		int nativeCount = 0;
		int extCount = 0;
		int maxTeamId = -1;
		for (int i = 0; i < count; i++) {
			League lg = leagues.get(i);
			List<Integer> clean = new ArrayList<Integer>();
			for (int k = 0; k < lg.teamIds.size(); k++) {
				int tid = lg.teamIds.get(k).intValue();
				if (!globalSeen.add(Integer.valueOf(tid))) {
					continue;
				}
				clean.add(Integer.valueOf(tid));
				if (tid >= MIN_EXTERNAL_ID && tid <= MAX_EXTERNAL_ID) {
					extCount++;
				} else {
					nativeCount++;
				}
				if (tid > maxTeamId) {
					maxTeamId = tid;
				}
			}
			leagueTeamsClean.add(clean);
		}
		int totalTeams = nativeCount + extCount;

		BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8));
		try {
			w.write("; PESLab6 Universal Team/League Registry v1\r\n");
			w.write("[meta]\r\n");
			w.write("format=" + FORMAT_TEAM_LEAGUE_REGISTRY + "\r\n");
			w.write("league_count=" + count + "\r\n");
			w.write("league_page_count=" + pages + "\r\n");
			w.write("team_count=" + totalTeams + "\r\n");
			w.write("native_team_count=" + nativeCount + "\r\n");
			w.write("external_team_count=" + extCount + "\r\n");
			w.write("max_team_id=" + maxTeamId + "\r\n");
			w.write("current_stable_runtime=PESLAB6_EXTERNAL_TEAMS_1140_V1\r\n");
			w.write("core_mode=UNIVERSAL_COPYLEAGUE_EXTERNAL_296_375\r\n");
			w.write("core_contract=PESLab6.UniversalCopyLeague.v1\r\n");
			w.write("current_runtime_external_scope=" + MIN_EXTERNAL_ID + "-" + MAX_EXTERNAL_ID + "\r\n");
			w.write("current_runtime_external_league_limit_uid=7\r\n");
			w.write("current_runtime_cross_league_external_ids=" + MIN_EXTERNAL_ID + "-" + MAX_EXTERNAL_ID + "\r\n");
			w.write("current_runtime_external_supported_league_uids=0,1,2,3,4,5,6,7\r\n");
			w.write("future_core_policy=ANY_TEAM_ID_ANY_LEAGUE\r\n");
			w.write("\r\n");

			for (int i = 0; i < count; i++) {
				League lg = leagues.get(i);
				List<Integer> tids = leagueTeamsClean.get(i);
				w.write("[league." + lg.uid + "]\r\n");
				w.write("uid=" + lg.uid + "\r\n");
				w.write("index=" + i + "\r\n");
				w.write("position=" + (i + 1) + "\r\n");
				w.write("page=" + ((i / 8) + 1) + "\r\n");
				w.write("slot=" + ((i % 8) + 1) + "\r\n");
				w.write("name=" + lg.name + "\r\n");
				w.write("team_count=" + tids.size() + "\r\n");
				w.write("team_ids=" + joinInts(tids) + "\r\n");
				w.write("\r\n");
			}

			for (int i = 0; i < count; i++) {
				League lg = leagues.get(i);
				List<Integer> tids = leagueTeamsClean.get(i);
				int lgPos = i + 1;
				for (int j = 0; j < tids.size(); j++) {
					int tid = tids.get(j).intValue();
					boolean isExt = tid >= MIN_EXTERNAL_ID && tid <= MAX_EXTERNAL_ID;
					String tName = resolveTeamName(of, tid, extById.get(Integer.valueOf(tid)));
					w.write("[team." + tid + "]\r\n");
					w.write("id=" + tid + "\r\n");
					w.write("kind=" + (isExt ? "external" : "native") + "\r\n");
					w.write("name=" + tName + "\r\n");
					w.write("league_uid=" + lg.uid + "\r\n");
					w.write("league_index=" + i + "\r\n");
					w.write("league_position=" + lgPos + "\r\n");
					w.write("team_order=" + j + "\r\n");
					w.write("\r\n");
				}
			}
		} finally {
			w.close();
		}
	}

	private void writeRuntimeTeamAssignments(File f) throws IOException {
		BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8));
		try {
			w.write("# PESLab6 effective roster assignments and explicit overrides\n");
			w.write("# team_id,slot,player_id\n");
			for (int i = 0; i < externalTeams.size(); i++) {
				ExternalTeam t = externalTeams.get(i);
				for (int s = 0; s < 32; s++) {
					if (t.roster[s] >= 0) {
						w.write(t.id + "," + s + "," + t.roster[s] + "\n");
					}
				}
			}
		} finally {
			w.close();
		}
	}

	/**
	 * Writes PESLab6_PlayerStore.bin with all external players sorted by ascending playerId,
	 * each with its exact 124-byte record and FNV-1a 32-bit fingerprint.
	 */
	private int writePlayerStore(File f) throws IOException {
		// Deduplicate and sort by playerId ascending (required by PesLab6_RuntimeLoader)
		Map<Integer, ExternalPlayer> byId = new HashMap<Integer, ExternalPlayer>();
		for (int i = 0; i < externalPlayers.size(); i++) {
			ExternalPlayer p = externalPlayers.get(i);
			if ((p.id >= 5000 && p.id <= 5999) || (p.id >= 6391 && p.id <= 37327)) {
				byId.put(Integer.valueOf(p.id), p);
			}
		}
		List<ExternalPlayer> sorted = new ArrayList<ExternalPlayer>(byId.values());
		Collections.sort(sorted, new Comparator<ExternalPlayer>() {
			public int compare(ExternalPlayer a, ExternalPlayer b) {
				return Integer.compare(a.id, b.id);
			}
		});

		int totalSize = 24 + sorted.size() * (12 + PLAYER_STORE_RECORD_SIZE);
		ByteBuffer bb = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN);
		bb.put(PLAYER_STORE_MAGIC.getBytes(StandardCharsets.US_ASCII));
		bb.putInt(PLAYER_STORE_VERSION);
		bb.putInt(PLAYER_STORE_RECORD_SIZE);
		bb.putInt(PLAYER_STORE_CAPACITY);
		bb.putInt(sorted.size());
		for (int i = 0; i < sorted.size(); i++) {
			ExternalPlayer p = sorted.get(i);
			bb.putInt(i); // logicalIndex
			bb.putInt(p.id);
			bb.putInt(fnv1a32(p.record));
			bb.put(p.record);
		}
		FileOutputStream out = new FileOutputStream(f);
		try {
			out.write(bb.array());
		} finally {
			out.close();
		}
		return sorted.size();
	}

	/** Copies and saves a PNG logo for a league into dataDir/assets/leagues/<uid>/logo.png. */
	public void assignLeagueLogo(League lg, File sourceImage) throws IOException {
		if (lg == null || sourceImage == null || !sourceImage.isFile()) {
			throw new IOException("Invalid image file.");
		}
		BufferedImage img = ImageIO.read(sourceImage);
		if (img == null) {
			throw new IOException("Selected file is not a valid image.");
		}
		String rel = "assets/leagues/" + lg.uid + "/logo.png";
		File dst = new File(dataDir, rel.replace('/', File.separatorChar));
		File dir = dst.getParentFile();
		if (dir != null && !dir.exists() && !dir.mkdirs()) {
			throw new IOException("Could not create directory: " + dir.getAbsolutePath());
		}
		ImageIO.write(img, "png", dst);
		lg.logoRelative = rel;
	}

	private File resolveLeagueLogoSource(League lg) {
		File f = resolveAssetFile(lg.logoRelative);
		if (f != null && f.isFile()) {
			return f;
		}
		File rtDir = new File(dataDir, "runtime");
		File[] candidates = {
			new File(dataDir, ("assets/leagues/" + lg.uid + "/logo.png").replace('/', File.separatorChar)),
			new File(rtDir, ("assets/leagues/" + lg.uid + "/logo.png").replace('/', File.separatorChar)),
			new File(dataDir, ("assets/leagues/league_" + lg.uid + ".png").replace('/', File.separatorChar)),
			new File(rtDir, ("assets/leagues/league_" + lg.uid + ".png").replace('/', File.separatorChar))
		};
		for (int i = 0; i < candidates.length; i++) {
			if (candidates[i].isFile()) {
				return candidates[i];
			}
		}
		return null;
	}

	private File resolveTeamLogoSource(ExternalTeam t) {
		File f = resolveAssetFile(t.logoRelative);
		if (f != null && f.isFile()) {
			return f;
		}
		File std = new File(dataDir, ("assets/teams/" + t.id + "/badge.png").replace('/', File.separatorChar));
		if (std.isFile()) {
			return std;
		}
		return null;
	}

	private File findKitserverEmblemRegistryFile() {
		File gd = gameDir();
		if (gd == null || !gd.isDirectory()) {
			return null;
		}
		File[] ks = { new File(gd, "kitserver"), new File(gd, "Kitserver") };
		for (int i = 0; i < ks.length; i++) {
			if (ks[i].isDirectory() && new File(ks[i], "PESLab6_EmblemServer.ini").isFile()) {
				return new File(ks[i], "PESLab6_Data" + File.separator + "runtime" + File.separator + "emblem_registry.ini");
			}
		}
		return null;
	}

	private File findGdbPeslabEmblemsDir() {
		File gd = gameDir();
		if (gd == null || !gd.isDirectory()) {
			return null;
		}
		File[] ks = { new File(gd, "kitserver"), new File(gd, "Kitserver") };
		for (int i = 0; i < ks.length; i++) {
			if (ks[i].isDirectory()) {
				return new File(ks[i], "GDB" + File.separator + "PESLab6" + File.separator + "emblems");
			}
		}
		return null;
	}

	/** Copies and saves a PNG logo for a country into dataDir/assets/countries/country_<uid>.png. */
	public void assignCountryLogo(Country c, File sourceImage) throws IOException {
		if (c == null || sourceImage == null || !sourceImage.isFile()) {
			throw new IOException("Invalid image file.");
		}
		BufferedImage img = ImageIO.read(sourceImage);
		if (img == null) {
			throw new IOException("Selected file is not a valid image.");
		}
		File dir = new File(dataDir, "assets" + File.separator + "countries");
		if (!dir.exists() && !dir.mkdirs()) {
			throw new IOException("Could not create directory: " + dir.getAbsolutePath());
		}
		String rel = "assets/countries/country_" + c.uid + ".png";
		File dst = new File(dataDir, rel.replace('/', File.separatorChar));
		ImageIO.write(img, "png", dst);
		c.logoRelative = rel;
	}

	public File resolveAssetFile(String relativePath) {
		if (relativePath == null || relativePath.trim().isEmpty()) {
			return null;
		}
		String clean = relativePath.trim().replace('/', File.separatorChar).replace('\\', File.separatorChar);
		File f = new File(clean);
		if (f.isAbsolute()) {
			return f;
		}
		File inData = new File(dataDir, clean);
		if (inData.isFile()) {
			return inData;
		}
		File inRuntime = new File(new File(dataDir, "runtime"), clean);
		if (inRuntime.isFile()) {
			return inRuntime;
		}
		return inData;
	}

	public String resolveTeamName(OptionFile of, int teamId, ExternalTeam ext) {
		if (ext != null && ext.name != null && !ext.name.trim().isEmpty()) {
			return ext.name;
		}
		if (teamId >= MIN_NATIVE_CLUB_ID && teamId <= MAX_NATIVE_CLUB_ID && of != null && of.data != null) {
			try {
				String n = Clubs.getName(of, teamId - MIN_NATIVE_CLUB_ID);
				if (n != null && !n.trim().isEmpty()) {
					return n.trim();
				}
			} catch (RuntimeException ignored) {
			}
		}
		return "Team " + teamId;
	}

	private void backupIfExists(File f, String stamp) throws IOException {
		if (f.isFile()) {
			File bak = new File(f.getParentFile(), f.getName() + ".bak-" + stamp);
			Files.copy(f.toPath(), bak.toPath(), StandardCopyOption.REPLACE_EXISTING);
		}
	}

	private void writeEditorProject(File f, String stamp) throws IOException {
		backupIfExists(f, stamp);
		BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8));
		try {
			w.write("format=" + FORMAT_EDITOR_PROJECT + "\r\n");
			w.write("country.count=" + countries.size() + "\r\n");
			for (int i = 0; i < countries.size(); i++) {
				Country c = countries.get(i);
				w.write("country." + i + ".uid=" + c.uid + "\r\n");
				w.write("country." + i + ".name=" + c.name + "\r\n");
				if (c.logoRelative != null && !c.logoRelative.isEmpty()) {
					w.write("country." + i + ".logo=" + c.logoRelative + "\r\n");
				}
			}
			w.write("league.count=" + leagues.size() + "\r\n");
			for (int i = 0; i < leagues.size(); i++) {
				League lg = leagues.get(i);
				w.write("league." + i + ".uid=" + lg.uid + "\r\n");
				w.write("league." + i + ".countryUid=" + lg.countryUid + "\r\n");
				w.write("league." + i + ".name=" + lg.name + "\r\n");
				w.write("league." + i + ".original=" + (lg.original ? "1" : "0") + "\r\n");
				w.write("league." + i + ".logo=" + nonNull(lg.logoRelative, "") + "\r\n");
				w.write("league." + i + ".showInLeagueMode=" + (lg.showInLeagueMode ? "1" : "0") + "\r\n");
				w.write("league." + i + ".teams=" + joinInts(lg.teamIds) + "\r\n");
			}
		} finally {
			w.close();
		}
	}

	private void writeExternalTeams(File f, String stamp) throws IOException {
		backupIfExists(f, stamp);
		BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8));
		try {
			w.write("format=" + FORMAT_EXTERNAL_TEAMS + "\r\n");
			w.write("team.count=" + externalTeams.size() + "\r\n");
			for (int i = 0; i < externalTeams.size(); i++) {
				ExternalTeam t = externalTeams.get(i);
				w.write("team." + i + ".id=" + t.id + "\r\n");
				w.write("team." + i + ".name=" + t.name + "\r\n");
				w.write("team." + i + ".shortName=" + nonNull(t.shortName, "") + "\r\n");
				w.write("team." + i + ".leagueUid=" + t.leagueUid + "\r\n");
				w.write("team." + i + ".order=" + t.order + "\r\n");
				if (t.logoRelative != null && !t.logoRelative.isEmpty()) {
					w.write("team." + i + ".logo=" + t.logoRelative + "\r\n");
				}
				StringBuilder rb = new StringBuilder();
				StringBuilder sb = new StringBuilder();
				for (int s = 0; s < 32; s++) {
					if (s > 0) {
						rb.append(',');
						sb.append(',');
					}
					rb.append(t.roster[s]);
					sb.append(t.shirtNumber[s]);
				}
				w.write("team." + i + ".roster=" + rb.toString() + "\r\n");
				w.write("team." + i + ".shirts=" + sb.toString() + "\r\n");
			}
		} finally {
			w.close();
		}
	}

	private void writeCups(File f, String stamp) throws IOException {
		backupIfExists(f, stamp);
		BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8));
		try {
			w.write("format=" + FORMAT_CUPS + "\r\n");
			w.write("count=" + nativeCups.size() + "\r\n");
			for (int i = 0; i < nativeCups.size(); i++) {
				NativeCup nc = nativeCups.get(i);
				w.write("cup." + i + ".name=" + nc.name + "\r\n");
				w.write("cup." + i + ".default=" + (nc.isDefault ? "1" : "0") + "\r\n");
				w.write("cup." + i + ".logo=" + nonNull(nc.logo, i + ".png") + "\r\n");
				if (i >= 2 && i <= 5) {
					w.write("cup." + i + ".teams=" + nc.teams + "\r\n");
					w.write("cup." + i + ".blocks=" + nonNull(nc.blocks, "") + "\r\n");
				}
			}
			w.write("custom.count=" + ownCups.size() + "\r\n");
			for (int k = 0; k < ownCups.size(); k++) {
				OwnCup oc = ownCups.get(k);
				w.write("custom." + k + ".uid=" + oc.uid + "\r\n");
				w.write("custom." + k + ".name=" + oc.name + "\r\n");
				w.write("custom." + k + ".teams=" + oc.teams + "\r\n");
				w.write("custom." + k + ".chosen=" + oc.chosen + "\r\n");
				w.write("custom." + k + ".eligible=" + oc.eligible + "\r\n");
				w.write("custom." + k + ".format=" + oc.format + "\r\n");
				w.write("custom." + k + ".fixed=" + (oc.fixed ? "1" : "0") + "\r\n");
				w.write("custom." + k + ".leagues=" + nonNull(oc.leagues, "") + "\r\n");
				w.write("custom." + k + ".blocks=" + nonNull(oc.blocks, "") + "\r\n");
			}
		} finally {
			w.close();
		}
	}

	public int nextCountryUid() {
		int max = 0;
		for (int i = 0; i < countries.size(); i++) {
			if (countries.get(i).uid > max) {
				max = countries.get(i).uid;
			}
		}
		return max + 1;
	}

	public Country addCountry(String name) {
		Country c = new Country(nextCountryUid(), name.trim());
		countries.add(c);
		return c;
	}

	public void deleteCountry(int uid) {
		for (int i = 0; i < countries.size(); i++) {
			if (countries.get(i).uid == uid) {
				countries.remove(i);
				break;
			}
		}
		for (int i = 0; i < leagues.size(); i++) {
			if (leagues.get(i).countryUid == uid) {
				leagues.get(i).countryUid = 0;
			}
		}
	}

	public boolean moveLeague(int index, int delta) {
		int target = index + delta;
		if (index < 0 || index >= leagues.size() || target < 0 || target >= leagues.size()) {
			return false;
		}
		League lg = leagues.remove(index);
		leagues.add(target, lg);
		return true;
	}

	public Country findCountryByUid(int uid) {
		for (int i = 0; i < countries.size(); i++) {
			if (countries.get(i).uid == uid) {
				return countries.get(i);
			}
		}
		return null;
	}

	public League findLeagueByUid(int uid) {
		for (int i = 0; i < leagues.size(); i++) {
			if (leagues.get(i).uid == uid) {
				return leagues.get(i);
			}
		}
		return null;
	}

	public ExternalTeam findExternalTeamById(int id) {
		for (int i = 0; i < externalTeams.size(); i++) {
			if (externalTeams.get(i).id == id) {
				return externalTeams.get(i);
			}
		}
		return null;
	}

	public int nextLeagueUid() {
		int max = 7;
		for (int i = 0; i < leagues.size(); i++) {
			if (leagues.get(i).uid > max) {
				max = leagues.get(i).uid;
			}
		}
		return max + 1;
	}

	public int nextExternalTeamId() {
		Set<Integer> used = new HashSet<Integer>();
		for (int i = 0; i < externalTeams.size(); i++) {
			used.add(Integer.valueOf(externalTeams.get(i).id));
		}
		for (int id = MIN_EXTERNAL_ID; id <= MAX_EXTERNAL_ID; id++) {
			if (!used.contains(Integer.valueOf(id))) {
				return id;
			}
		}
		return -1;
	}

	public int nextOwnCupUid() {
		int max = 0;
		for (int i = 0; i < ownCups.size(); i++) {
			if (ownCups.get(i).uid > max) {
				max = ownCups.get(i).uid;
			}
		}
		return max + 1;
	}

	public static String truncateUtf8(String s, int maxBytes) {
		if (s == null) {
			return "";
		}
		if (s.getBytes(StandardCharsets.UTF_8).length <= maxBytes) {
			return s;
		}
		StringBuilder sb = new StringBuilder();
		int used = 0;
		for (int i = 0; i < s.length(); i++) {
			String ch = s.substring(i, i + 1);
			int len = ch.getBytes(StandardCharsets.UTF_8).length;
			if (used + len > maxBytes) {
				break;
			}
			sb.append(ch);
			used += len;
		}
		return sb.toString();
	}

	private static Map<String, String> readKeyValues(File file) throws IOException {
		Map<String, String> map = new LinkedHashMap<String, String>();
		BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8));
		try {
			String line;
			while ((line = br.readLine()) != null) {
				String s = line.trim();
				if (s.length() == 0 || s.startsWith("#") || s.startsWith(";") || s.startsWith("[")) {
					continue;
				}
				int eq = s.indexOf('=');
				if (eq > 0) {
					map.put(s.substring(0, eq).trim(), s.substring(eq + 1).trim());
				}
			}
		} finally {
			br.close();
		}
		return map;
	}

	private static int parseInt(String s, int fallback) {
		if (s == null) {
			return fallback;
		}
		try {
			return Integer.parseInt(s.trim());
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	private static String nonNull(String s, String def) {
		return s == null ? def : s;
	}

	private static String joinInts(List<Integer> list) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < list.size(); i++) {
			if (i > 0) {
				sb.append(',');
			}
			sb.append(list.get(i));
		}
		return sb.toString();
	}
}
