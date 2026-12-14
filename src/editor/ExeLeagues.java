package editor;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Team ranges of the team selection groups inside PES6.exe (what Rechi's
 * "PES6 Team-Position Editor" changes). Each group is a pair (first, last)
 * of team ids (national teams 0..63, clubs 64..203; -1 = disabled), stored
 * three times:
 * <ul>
 * <li>table A at file offset 0x95BEF0 (u32 pairs; index 2g, 2g+1),</li>
 * <li>table B at 0x7EE5B0 (first 40 values, same layout),</li>
 * <li>the code that copies it to the stack: "mov dword [esp+0x118+4*i], imm32"
 * (c7 84 24 disp32 imm32), nationals i=1..9 at 0x70A1A6, clubs i=16..31 at
 * 0x70A233, 11 bytes apart.</li>
 * </ul>
 * Club groups (pairs 8..15): Premier League, Ligue 1, Serie A, Eredivisie,
 * Primera División, League A, League B, League C. A patch can rename them
 * (The Den: LaLiga, Serie A, Combinado del Mundo, Brasileirão, Liga
 * Profesional = League A + B pages, Combinado Sudamericano).
 */
final class ExeLeagues {

	static final int TABLE_A = 0x95BEF0, TABLE_B = 0x7EE5B0, CODE_NAT = 0x70A1A6, CODE_CLUB = 0x70A233;
	static final int FIRST_CLUB_VALUE = 16, CLUB_VALUES = 16; // values 16..31
	static final String[] EXE_NAMES = { "Premier League", "Ligue 1", "Serie A", "Eredivisie", "Primera Division",
			"League A", "League B", "League C" };

	final File exe;
	final int[] club = new int[CLUB_VALUES]; // values 16..31 (team ids, -1 = off)
	String problem;

	/*
	 * National team regions (checked in game with The Den, 2026-11-29):
	 * pairs 0..4 = Europe page 1, Europe page 2, Africa, America, Asia
	 * (values 0..9; value 0 is not in the code copy). The regional cups
	 * (function at VA 0x9E2600) also take an "extra" range of the slots
	 * 57..63 from table A only, and only for Europe page 2 (pair 21) and
	 * America (pair 23); Africa and Asia read no extra. The team selector
	 * (VA 0x793810) instead takes its extras from four instructions
	 * "mov dword [esp+0x24+8*g(+4)], id" at file 0x392C6B (8 bytes each).
	 * Every extra also needs the game's unlock check (VA 0x9CC4B0).
	 */
	static final int NAT_VALUES = 10, CUP_EXTRA_EUR = 21, CUP_EXTRA_AME = 23, SEL_EXTRA = 0x392C6B;
	static final String[] REGION = { "Europe (page 1)", "Europe (page 2)", "Africa", "America", "Asia & Oceania" };
	static final String[] REGION_CUP = { "European Cup", "European Cup", "African Cup", "American Cup",
			"Asia-Oceanian Cup" };
	final int[] nat = new int[NAT_VALUES];
	/** null when the national part of this exe is not the known layout. */
	String natProblem;
	/** Table A values 42..49 (pairs 21..24). */
	final int[] extra = new int[8];
	/** Team selector extras per selector group 0..7: {first, last}, -1 = none; null if unknown. */
	int[][] selExtra;

	private ExeLeagues(File f) {
		exe = f;
	}

	/** PES6.exe (or user-selected game .exe) of the patch of this option file, or null. */
	static File exeOf(OptionFile of) {
		return PatchConfig.get(of).exeFile();
	}

	/** Reads and checks the three copies. problem != null if this exe is not the known layout. */
	static ExeLeagues read(File f) {
		ExeLeagues e = new ExeLeagues(f);
		if (f == null || !f.isFile()) {
			e.problem = "PES6.exe not found in the game folder (Tools > Folders of this patch).";
			return e;
		}
		try {
			RandomAccessFile r = new RandomAccessFile(f, "r");
			try {
				if (r.length() < TABLE_A + 4 * 57) {
					e.problem = "This PES6.exe is smaller than expected (another game version).";
					return e;
				}
				for (int i = 0; i < CLUB_VALUES; i++) {
					int idx = FIRST_CLUB_VALUE + i;
					int a = u32(r, TABLE_A + 4 * idx), b = u32(r, TABLE_B + 4 * idx);
					int o = CODE_CLUB + 11 * i;
					byte[] ins = new byte[11];
					r.seek(o - 7);
					r.readFully(ins);
					int disp = (ins[3] & 0xFF) | ((ins[4] & 0xFF) << 8) | ((ins[5] & 0xFF) << 16) | ((ins[6] & 0xFF) << 24);
					int c = (ins[7] & 0xFF) | ((ins[8] & 0xFF) << 8) | ((ins[9] & 0xFF) << 16) | ((ins[10] & 0xFF) << 24);
					if ((ins[0] & 0xFF) != 0xC7 || (ins[1] & 0xFF) != 0x84 || (ins[2] & 0xFF) != 0x24
							|| disp != 0x118 + 4 * idx) {
						e.problem = "This PES6.exe does not have the league table code where expected "
								+ "(another version or a modified exe). Left untouched.";
						return e;
					}
					if (a != b || a != c) {
						e.problem = "The three copies of the league table in this PES6.exe do not match "
								+ "(value " + idx + ": " + a + " / " + b + " / " + c + "). Left untouched.";
						return e;
					}
					e.club[i] = a;
				}
				readNational(e, r);
			} finally {
				r.close();
			}
		} catch (IOException ex) {
			e.problem = "Could not read PES6.exe: " + ex.getMessage();
		}
		return e;
	}

	private static void readNational(ExeLeagues e, RandomAccessFile r) throws IOException {
		for (int i = 0; i < NAT_VALUES; i++) {
			int a = u32(r, TABLE_A + 4 * i), b = u32(r, TABLE_B + 4 * i);
			if (a != b) {
				e.natProblem = "The two tables of national regions in PES6.exe do not match.";
				return;
			}
			if (i > 0) {
				byte[] ins = new byte[11];
				r.seek(CODE_NAT + 11 * (i - 1) - 7);
				r.readFully(ins);
				int disp = (ins[3] & 0xFF) | ((ins[4] & 0xFF) << 8) | ((ins[5] & 0xFF) << 16) | ((ins[6] & 0xFF) << 24);
				int c = (ins[7] & 0xFF) | ((ins[8] & 0xFF) << 8) | ((ins[9] & 0xFF) << 16) | ((ins[10] & 0xFF) << 24);
				if ((ins[0] & 0xFF) != 0xC7 || (ins[1] & 0xFF) != 0x84 || (ins[2] & 0xFF) != 0x24
						|| disp != 0x118 + 4 * i || c != a) {
					e.natProblem = "The national regions code of this PES6.exe is not where expected.";
					return;
				}
			}
			e.nat[i] = a;
		}
		for (int p = 0; p < 4; p++) {
			int f = e.nat[2 * p + 1] + 1;
			if (e.nat[2 * p + 2] != f) {
				e.natProblem = "The national regions in this PES6.exe are not consecutive.";
				return;
			}
		}
		for (int i = 0; i < 8; i++) {
			e.extra[i] = u32(r, TABLE_A + 4 * (42 + i));
		}
		int[][] se = new int[8][];
		for (int g = 0; g < 8; g++) {
			se[g] = new int[] { -1, -1 };
		}
		for (int k = 0; k < 4; k++) {
			byte[] ins = new byte[8];
			r.seek(SEL_EXTRA + 8 * k);
			r.readFully(ins);
			int d = ins[3] & 0xFF;
			int v = (ins[4] & 0xFF) | ((ins[5] & 0xFF) << 8) | ((ins[6] & 0xFF) << 16) | ((ins[7] & 0xFF) << 24);
			if ((ins[0] & 0xFF) != 0xC7 || (ins[1] & 0xFF) != 0x44 || (ins[2] & 0xFF) != 0x24 || d < 0x24 || d > 0x60
					|| (d - 0x24) % 4 != 0 || v < 57 || v > 63) {
				se = null;
				break;
			}
			se[(d - 0x24) / 8][((d - 0x24) / 4) % 2] = v;
		}
		e.selExtra = se;
	}

	boolean natOk() {
		return problem == null && natProblem == null;
	}

	/** First and last national team id (0..63) of region p (0..4). */
	int natFirst(int p) {
		return nat[2 * p];
	}

	int natLast(int p) {
		return nat[2 * p + 1];
	}

	/** Region (0..4) whose regional cup takes extra slot id (57..63) from table A, or -1. */
	int cupRegionOfExtra(int id) {
		if (inPair(id, extra[0], extra[1])) {
			return 1;
		}
		if (inPair(id, extra[4], extra[5])) {
			return 3;
		}
		return -1;
	}

	/** Selector group (0..7) that shows extra slot id on its page, or -1 (or -2 if unknown). */
	int selectorGroupOfExtra(int id) {
		if (selExtra == null) {
			return -2;
		}
		for (int g = 0; g < selExtra.length; g++) {
			if (inPair(id, selExtra[g][0], selExtra[g][1])) {
				return g;
			}
		}
		return -1;
	}

	private static boolean inPair(int id, int f, int l) {
		return f >= 0 && l >= f && id >= f && id <= l;
	}

	/** Writes the national regions (values 0..9) to table A, table B and the code (backup first). */
	void writeNational(int[] values, String stamp) throws IOException {
		if (values.length != NAT_VALUES || values[0] != nat[0]) {
			throw new IOException("invalid data");
		}
		backup(stamp);
		RandomAccessFile r = new RandomAccessFile(exe, "rw");
		try {
			for (int i = 0; i < NAT_VALUES; i++) {
				put(r, TABLE_A + 4 * i, values[i]);
				put(r, TABLE_B + 4 * i, values[i]);
				if (i > 0) {
					put(r, CODE_NAT + 11 * (i - 1), values[i]);
				}
				nat[i] = values[i];
			}
			syncSelectorPages(r);
		} finally {
			r.close();
		}
		if (MlExePatches.statusMlSelector(exe) == MlExePatches.STATUS_UNPATCHED) {
			MlExePatches.applyMlSelector(exe, stamp);
		}
	}

	/** Writes the cup extra range of pair 21 (Europe) or 23 (America) in table A; -1/-1 = none. */
	void writeCupExtra(int pair, int first, int last, String stamp) throws IOException {
		if (pair != CUP_EXTRA_EUR && pair != CUP_EXTRA_AME) {
			throw new IOException("invalid pair");
		}
		if (!(first == -1 && last == -1) && (first < 57 || last > 63 || first > last)) {
			throw new IOException("invalid range");
		}
		backup(stamp);
		RandomAccessFile r = new RandomAccessFile(exe, "rw");
		try {
			put(r, TABLE_A + 4 * (2 * pair), first);
			put(r, TABLE_A + 4 * (2 * pair + 1), last);
			extra[2 * pair - 42] = first;
			extra[2 * pair - 41] = last;
		} finally {
			r.close();
		}
	}

	private void backup(String stamp) throws IOException {
		File bak = new File(exe.getParentFile(), exe.getName() + ".bak-" + stamp);
		if (!bak.exists()) {
			KitsDialog.copy(exe, bak);
		}
	}

	boolean ok() {
		return problem == null;
	}

	/** First/last team id of club pair p (0..7), -1 when disabled. */
	int first(int p) {
		return club[2 * p];
	}

	int last(int p) {
		return club[2 * p + 1];
	}

	/**
	 * Writes the club pairs to the three places (backup PES6.exe.bak-stamp
	 * first, once per stamp).
	 */
	void write(int[] values, String stamp) throws IOException {
		if (values.length != CLUB_VALUES) {
			throw new IOException("invalid data");
		}
		File bak = new File(exe.getParentFile(), exe.getName() + ".bak-" + stamp);
		if (!bak.exists()) {
			KitsDialog.copy(exe, bak);
		}
		RandomAccessFile r = new RandomAccessFile(exe, "rw");
		try {
			for (int i = 0; i < CLUB_VALUES; i++) {
				int idx = FIRST_CLUB_VALUE + i;
				put(r, TABLE_A + 4 * idx, values[i]);
				put(r, TABLE_B + 4 * idx, values[i]);
				put(r, CODE_CLUB + 11 * i, values[i]);
				club[i] = values[i];
			}
			syncSelectorPages(r);
		} finally {
			r.close();
		}
		if (MlExePatches.statusMlSelector(exe) == MlExePatches.STATUS_UNPATCHED) {
			MlExePatches.applyMlSelector(exe, stamp);
		}
	}

	/**
	 * Keeps the second selector page table (SelectorPages, read by the Master League team
	 * selection) in step with table A. Skipped when that table is not where expected.
	 */
	private void syncSelectorPages(RandomAccessFile r) throws IOException {
		SelectorPages s = SelectorPages.read(exe);
		if (s.ok()) {
			s.write(r, SelectorPages.expected(this));
		}
	}

	static String stamp() {
		return new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
	}

	private static int u32(RandomAccessFile r, long o) throws IOException {
		r.seek(o);
		int b0 = r.read(), b1 = r.read(), b2 = r.read(), b3 = r.read();
		return b0 | (b1 << 8) | (b2 << 16) | (b3 << 24);
	}

	private static void put(RandomAccessFile r, long o, int v) throws IOException {
		r.seek(o);
		r.write(new byte[] { (byte) v, (byte) (v >> 8), (byte) (v >> 16), (byte) (v >> 24) });
	}
}
