package editor;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Clean-room Java 8 I/O layer for PESLab6 project files (.peslab6/PESLab6_Data/).
 * Follows the format specification and safety rules in Conocimiento-PES6 doc 16:
 * - Validates format= headers strictly (refuses to overwrite unknown format versions).
 * - Enforces limits: league name <= 31 UTF-8 bytes, 8..64 leagues, <= 40 teams/league,
 *   unique external team IDs in 296..3193.
 * - Creates .bak-<stamp> backups before writing any file.
 * - Never writes directly into runtime/ (PESLab6 regenerates runtime/ on Save/Play).
 */
public final class PesLab6Project {

	public static final String FORMAT_EDITOR_PROJECT = "PESLab6.EditorProject.v3";
	public static final String FORMAT_EXTERNAL_TEAMS = "PESLab6.ExternalTeams.v3";
	public static final String FORMAT_CUPS = "PESLab6.Cups.v1";

	public static final int MIN_EXTERNAL_ID = 296;
	public static final int MAX_EXTERNAL_ID = 3193;
	public static final int MAX_LEAGUES = 64;
	public static final int MAX_TEAMS_PER_LEAGUE = 40;
	public static final int MAX_OWN_CUPS = 64;
	public static final int MAX_LEAGUE_NAME_BYTES = 31;

	public static final class Country {
		public int uid;
		public String name;

		public Country(int uid, String name) {
			this.uid = uid;
			this.name = name;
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
	}

	public static final class ExternalTeam {
		public int id;
		public String name;
		public String shortName;
		public int leagueUid;
		public int order;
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

	/** FNV-1a 32-bit hash used by PESLab6_PlayerStore.bin over 124-byte player records. */
	public static int fnv1a32(byte[] data) {
		int h = 0x811C9DC5;
		for (int i = 0; i < data.length; i++) {
			h ^= (data[i] & 0xFF);
			h *= 16777619;
		}
		return h;
	}

	/** Launch PESLab6 Play.exe next to PES6.exe if present. */
	public static boolean launchPlayExe(File gameDir) throws IOException {
		if (gameDir == null) {
			return false;
		}
		File exe = new File(gameDir, "PESLab6 Play.exe");
		if (!exe.isFile()) {
			exe = new File(gameDir, "PESLab6_Play.exe");
		}
		if (!exe.isFile()) {
			return false;
		}
		ProcessBuilder pb = new ProcessBuilder(exe.getAbsolutePath());
		pb.directory(gameDir);
		pb.start();
		return true;
	}

	public static PesLab6Project load(File dataDir) throws IOException {
		PesLab6Project proj = new PesLab6Project(dataDir);
		File ep = new File(dataDir, "editor_project.ini");
		if (ep.isFile()) {
			proj.loadEditorProject(ep);
		} else {
			proj.initDefaultNativeLeagues();
		}
		File et = new File(dataDir, "external_teams.ini");
		if (et.isFile()) {
			proj.loadExternalTeams(et);
		}
		File cp = new File(dataDir, "PESLab6_Cups_v1.ini");
		if (cp.isFile()) {
			proj.loadCups(cp);
		}
		return proj;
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
			int uid = parseInt(kv.get("country." + i + ".uid"), i);
			String name = nonNull(kv.get("country." + i + ".name"), "Country " + uid);
			countries.add(new Country(uid, name));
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
						lg.teamIds.add(Integer.valueOf(Integer.parseInt(s)));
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
			String rstr = kv.get("team." + i + ".roster");
			if (rstr != null && rstr.trim().length() > 0) {
				String[] parts = rstr.split(",");
				for (int s = 0; s < Math.min(32, parts.length); s++) {
					t.roster[s] = parseInt(parts[s].trim(), -1);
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

	/** Validate all PESLab6 limits before writing. Throws IOException on violation. */
	public void validate() throws IOException {
		if (leagues.size() < 8 || leagues.size() > MAX_LEAGUES) {
			throw new IOException("League count must be between 8 and " + MAX_LEAGUES + " (got " + leagues.size() + ").");
		}
		for (int i = 0; i < leagues.size(); i++) {
			League lg = leagues.get(i);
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
				StringBuilder rb = new StringBuilder();
				for (int s = 0; s < 32; s++) {
					if (s > 0) {
						rb.append(',');
					}
					rb.append(t.roster[s]);
				}
				w.write("team." + i + ".roster=" + rb.toString() + "\r\n");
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
