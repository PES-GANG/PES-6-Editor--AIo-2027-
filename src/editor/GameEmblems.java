package editor;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/*
 * Reads the in-game (default) team emblems of one PES 6 installation / patch.
 *
 * The source can be:
 *   - a loose afs2fs file  <game>/kitserver/dat/0_text.afs/unnamed_536.bin
 *   - the game AFS          <game>/dat/0_text.afs  (entry 536, or a nearby one
 *                            if the patch moved it, or the entry set by hand)
 *   - any .bin/.afs file chosen by hand in "Folders of this patch".
 * Emblem image N is the image for emblem id N (115+club = club default emblem).
 */
public final class GameEmblems {

	static final int ENTRY = 536;
	private static final long VANILLA_535_LEN = 94400L;
	private static final String VANILLA_535_SHA256 = "f3ab236b0bf000fc0f4e198d9746bc7df191980addc982e9a830c1966dde9e4c";
	private static final long VANILLA_536_LEN = 201216L;
	private static final String VANILLA_536_SHA256 = "7ba26a0b0e9af1d91d02a02a2549974488a6fa93fc77539591d3e0c741a517d5";

	private static String sha256Hex(byte[] data) {
		try {
			MessageDigest md = MessageDigest.getInstance("SHA-256");
			byte[] dig = md.digest(data);
			StringBuilder sb = new StringBuilder(64);
			for (int i = 0; i < dig.length; i++) {
				int v = dig[i] & 0xff;
				if (v < 16) {
					sb.append('0');
				}
				sb.append(Integer.toHexString(v));
			}
			return sb.toString();
		} catch (Exception e) {
			return "";
		}
	}

	static boolean isVanillaKonamiPack(File f) {
		if (f == null || !f.isFile()) {
			return false;
		}
		long len = f.length();
		if (len != VANILLA_535_LEN && len != VANILLA_536_LEN) {
			return false;
		}
		try {
			String h = sha256Hex(readAll(f));
			return (len == VANILLA_535_LEN && VANILLA_535_SHA256.equals(h))
					|| (len == VANILLA_536_LEN && VANILLA_536_SHA256.equals(h));
		} catch (IOException e) {
			return false;
		}
	}

	/**
	 * True when an afs2fs loose file (e.g. kitserver/dat/0_text.afs/unnamed_536.flg
	 * copied by external tools like PESLab6 BETA 1) is an unmodified 2006 vanilla
	 * Konami emblem pack while the patch's dat/0_text.afs has custom patched emblems.
	 */
	static boolean isShadowingVanillaOverride(File gameDir, File looseFile, int entry) {
		if (gameDir == null || !isVanillaKonamiPack(looseFile)) {
			return false;
		}
		File dat = GdbAssets.child(gameDir, "dat");
		File afs = GdbAssets.childFile(dat, "0_text.afs");
		if (afs == null || !afs.isFile()) {
			return false;
		}
		try {
			byte[] arch = readAfsEntry(afs, entry);
			if (arch == null || arch.length == looseFile.length() && sha256Hex(arch).equals(sha256Hex(readAll(looseFile)))) {
				return false;
			}
			// The patch's own entry differs from the vanilla pack: the loose vanilla file shadows it.
			// (Some patches store it in a layout unwrap() does not recognise, so size is enough.)
			return isValidClubPack(unwrap(arch)) || arch.length >= 1024;
		} catch (IOException e) {
			return false;
		}
	}

	static List<File> findShadowingVanillaOverrides(OptionFile of) {
		List<File> out = new ArrayList<File>();
		File game = PatchConfig.get(of).gameDir();
		if (game == null) {
			return out;
		}
		for (int entry : new int[] { ENTRY - 1, ENTRY }) {
			String pat = "^(unnamed|unknow|unknown)_0*" + entry + "\\.[a-z0-9]+$";
			for (File root : PatchConfig.afs2fsRoots(game)) {
				File ka = GdbAssets.child(root, "0_text.afs");
				if (ka == null || !ka.isDirectory()) {
					continue;
				}
				String[] l = ka.list();
				for (int i = 0; l != null && i < l.length; i++) {
					if (l[i].toLowerCase().matches(pat)) {
						File f = new File(ka, l[i]);
						if (isShadowingVanillaOverride(game, f, entry) && !out.contains(f)) {
							out.add(f);
						}
					}
				}
			}
		}
		return out;
	}

	static String repairShadowingVanillaOverrides(OptionFile of, String stamp) throws IOException {
		List<File> bad = findShadowingVanillaOverrides(of);
		if (bad.isEmpty()) {
			return "No vanilla afs2fs emblem overrides found.";
		}
		StringBuilder sb = new StringBuilder();
		for (File f : bad) {
			File bak = new File(f.getParentFile(), f.getName() + ".bak-" + stamp);
			if (!f.renameTo(bak)) {
				throw new IOException("Could not rename " + f.getAbsolutePath() + " to " + bak.getName());
			}
			sb.append("Moved vanilla ").append(f.getName()).append(" -> ").append(bak.getName()).append('\n');
		}
		PatchConfig.get(of).reloadEmblems();
		return sb.toString().trim();
	}

	private static byte[] readEffectivePack(AfsArchive afs, File gameDir, int entry) throws IOException {
		File ov = afs.overrideFile(entry);
		if (ov != null && isShadowingVanillaOverride(gameDir, ov, entry)) {
			return afs.readArchive(entry);
		}
		return afs.read(entry);
	}

	private int w, h;
	private int[] count = new int[3];
	private int[][] palette = new int[3][];
	private byte[][] pixels;
	private BufferedImage[] cache;
	private String source = "";
	private String error = "";

	/**
	 * @param file
	 *            the emblem texture file (.bin) or an AFS archive
	 * @param entry
	 *            AFS entry to use, or -1 to look for it around 536
	 */
	GameEmblems(File file, int entry) {
		try {
			load(file, entry);
		} catch (Exception e) {
			pixels = null;
		}
		if (pixels == null) {
			source = "";
			if (error.length() == 0) {
				error = "no emblems found in " + (file == null ? "(no file)" : file.getPath());
			}
		}
	}

	boolean ok() {
		return pixels != null;
	}

	int total() {
		return pixels == null ? 0 : pixels.length;
	}

	String source() {
		return source;
	}

	String error() {
		return error;
	}

	/** Image for an emblem id, or null. */
	synchronized BufferedImage get(int id) {
		if (pixels == null || id < 0 || id >= pixels.length) {
			return null;
		}
		if (cache[id] == null) {
			cache[id] = decodeImage(id);
		}
		return cache[id];
	}

	private void load(File f, int entry) throws IOException {
		if (f == null || !f.isFile()) {
			error = "file not found: " + (f == null ? "-" : f.getPath());
			return;
		}
		if (isAfs(f)) {
			if (entry >= 0) {
				byte[] d = readAfsEntry(f, entry);
				if (d != null) {
					parse(unwrap(d));
				}
				if (pixels != null) {
					source = f.getAbsolutePath() + " #" + entry;
				} else {
					error = "entry " + entry + " of " + f.getName() + " is not the emblem texture";
				}
				return;
			}
			for (int k = 0; k <= 64 && pixels == null; k++) {
				int idx = ENTRY + ((k % 2 == 0) ? k / 2 : -(k + 1) / 2);
				byte[] d = readAfsEntry(f, idx);
				if (d != null) {
					parse(unwrap(d));
					if (pixels != null && pixels.length < 115 + 140) {
						pixels = null;
					}
					if (pixels != null) {
						source = f.getAbsolutePath() + " #" + idx;
					}
				}
			}
			if (pixels == null) {
				// last resort: scan the whole archive for an emblem texture
				int n = afsCount(f);
				for (int idx = 0; idx < n && pixels == null; idx++) {
					byte[] d = readAfsEntry(f, idx);
					if (d != null && d.length > 96) {
						parse(unwrap(d));
						if (pixels != null && pixels.length < 115 + 140) {
							pixels = null;
						}
						if (pixels != null) {
							source = f.getAbsolutePath() + " #" + idx;
						}
					}
				}
			}
		} else {
			parse(unwrap(readAll(f)));
			if (pixels != null) {
				source = f.getAbsolutePath();
			}
		}
	}

	static boolean isAfs(File f) {
		try (RandomAccessFile raf = new RandomAccessFile(f, "r")) {
			byte[] h = new byte[4];
			if (raf.length() < 8) {
				return false;
			}
			raf.readFully(h);
			return h[0] == 'A' && h[1] == 'F' && h[2] == 'S';
		} catch (IOException e) {
			return false;
		}
	}

	private static int afsCount(File afs) {
		try (RandomAccessFile raf = new RandomAccessFile(afs, "r")) {
			byte[] head = new byte[8];
			raf.readFully(head);
			return u32(head, 4);
		} catch (IOException e) {
			return 0;
		}
	}

	private static byte[] readAll(File f) throws IOException {
		try (FileInputStream in = new FileInputStream(f)) {
			ByteArrayOutputStream out = new ByteArrayOutputStream((int) f.length());
			byte[] buf = new byte[65536];
			int n;
			while ((n = in.read(buf)) > 0) {
				out.write(buf, 0, n);
			}
			return out.toByteArray();
		}
	}

	private static byte[] readAfsEntry(File afs, int index) throws IOException {
		try (RandomAccessFile raf = new RandomAccessFile(afs, "r")) {
			byte[] head = new byte[8];
			raf.readFully(head);
			if (head[0] != 'A' || head[1] != 'F' || head[2] != 'S') {
				return null;
			}
			int n = u32(head, 0 + 4);
			if (index >= n) {
				return null;
			}
			byte[] toc = new byte[8];
			raf.seek(8L + 8L * index);
			raf.readFully(toc);
			long off = u32(toc, 0) & 0xffffffffL;
			int size = u32(toc, 4);
			if (size <= 0 || size > (16 << 20) || off + size > raf.length()) {
				return null;
			}
			byte[] data = new byte[size];
			raf.seek(off);
			raf.readFully(data);
			return data;
		}
	}

	/** Removes the WESYS zlib wrapper some AFS entries have. */
	private static byte[] unwrap(byte[] d) {
		if (d.length > 16 && d[3] == 'W' && d[4] == 'E' && d[5] == 'S' && d[6] == 'Y'
				&& d[7] == 'S') {
			int comp = u32(d, 8);
			int size = u32(d, 12);
			byte[] out = new byte[size];
			Inflater inf = new Inflater();
			try {
				inf.setInput(d, 16, Math.min(comp, d.length - 16));
				int got = 0;
				while (got < size && !inf.finished()) {
					int k = inf.inflate(out, got, size - got);
					if (k == 0) {
						break;
					}
					got += k;
				}
				return got == size ? out : null;
			} catch (Exception e) {
				return null;
			} finally {
				inf.end();
			}
		}
		return d;
	}

	private void parse(byte[] d) {
		pixels = null;
		if (d == null || d.length < 96 || u32(d, 0) != 1280) {
			return;
		}
		int px = u32(d, 32);
		w = d[36] & 0xff;
		h = d[37] & 0xff;
		if (w <= 0 || h <= 0 || px != w * h) {
			return;
		}
		int total = 0;
		for (int g = 0; g < 3; g++) {
			count[g] = u32(d, 40 + 12 * g + 4);
			if (count[g] < 0 || count[g] > 4096) {
				return;
			}
			total += count[g];
		}
		if (total == 0 || 80 + 8 * total > d.length) {
			return;
		}
		for (int g = 0; g < 3; g++) {
			int start = 32 + u32(d, 40 + 12 * g + 8);
			int end = g + 1 < 3 ? 32 + u32(d, 40 + 12 * (g + 1) + 8) : d.length;
			int colours = (end - start) / 4;
			if (colours != 16 && colours != 256) {
				colours = 256;
			}
			if (start < 0 || start + colours * 4 > d.length) {
				return;
			}
			int[] pal = new int[colours];
			for (int i = 0; i < colours; i++) {
				int o = start + 4 * i;
				int a = Math.min((d[o + 3] & 0xff) * 2, 255);
				pal[i] = (a << 24) | ((d[o] & 0xff) << 16) | ((d[o + 1] & 0xff) << 8)
						| (d[o + 2] & 0xff);
			}
			palette[g] = interlace(pal);
		}
		byte[][] pix = new byte[total][];
		for (int i = 0; i < total; i++) {
			int r = 80 + 8 * i;
			int len = u16(d, r + 2);
			int off = 32 + u32(d, r + 4);
			if (len <= 0 || off < 0 || off + len > d.length) {
				return;
			}
			pix[i] = inflate(d, off, len, px);
			if (pix[i] == null) {
				return;
			}
		}
		pixels = pix;
		cache = new BufferedImage[total];
	}

	/** PS2 CLUT ordering: swaps blocks 8-15 and 16-23 in every 32 entries. */
	private static int[] interlace(int[] p) {
		int[] o = p.clone();
		for (int b = 0; b + 32 <= p.length; b += 32) {
			for (int k = 0; k < 8; k++) {
				o[b + 8 + k] = p[b + 16 + k];
				o[b + 16 + k] = p[b + 8 + k];
			}
		}
		return o;
	}

	private BufferedImage decodeImage(int id) {
		int g = 0, acc = 0;
		while (g < 3 && id >= acc + count[g]) {
			acc += count[g];
			g++;
		}
		int[] pal = palette[Math.min(g, 2)];
		BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		byte[] p = pixels[id];
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int c = p[y * w + x] & 0xff;
				img.setRGB(x, y, pal[c < pal.length ? c : pal.length - 1]);
			}
		}
		return img;
	}

	private static byte[] inflate(byte[] d, int off, int len, int size) {
		byte[] out = new byte[size];
		Inflater inf = new Inflater();
		try {
			inf.setInput(d, off, len);
			int got = 0;
			while (got < size && !inf.finished()) {
				int k = inf.inflate(out, got, size - got);
				if (k == 0) {
					break;
				}
				got += k;
			}
			return got == size ? out : null;
		} catch (Exception e) {
			return null;
		} finally {
			inf.end();
		}
	}

	private static int u16(byte[] b, int o) {
		return (b[o] & 0xff) | ((b[o + 1] & 0xff) << 8);
	}

	private static int u32(byte[] b, int o) {
		return (b[o] & 0xff) | ((b[o + 1] & 0xff) << 8) | ((b[o + 2] & 0xff) << 16)
				| ((b[o + 3] & 0xff) << 24);
	}

	private static void putU32(byte[] b, int o, int v) {
		b[o] = (byte) v;
		b[o + 1] = (byte) (v >> 8);
		b[o + 2] = (byte) (v >> 16);
		b[o + 3] = (byte) (v >> 24);
	}

	private static boolean isWesys(byte[] d) {
		return d != null && d.length > 16 && d[3] == 'W' && d[4] == 'E' && d[5] == 'S' && d[6] == 'Y'
				&& d[7] == 'S';
	}

	private static byte[] wrapWesys(byte[] origHeader, byte[] data) {
		Deflater def = new Deflater(Deflater.DEFAULT_COMPRESSION);
		try {
			def.setInput(data);
			def.finish();
			ByteArrayOutputStream out = new ByteArrayOutputStream(data.length + 32);
			out.write(origHeader, 0, 8);
			out.write(new byte[8], 0, 8); // placeholders for comp and uncomp sizes
			byte[] buf = new byte[16384];
			while (!def.finished()) {
				int n = def.deflate(buf);
				if (n <= 0) {
					break;
				}
				out.write(buf, 0, n);
			}
			byte[] res = out.toByteArray();
			putU32(res, 8, res.length - 16);
			putU32(res, 12, data.length);
			return res;
		} finally {
			def.end();
		}
	}

	/** Checks that d is a 1280 emblem pack where all 140 club emblems share group 1's palette. */
	private static boolean isValidClubPack(byte[] d) {
		if (d == null || d.length < 96 || u32(d, 0) != 1280) {
			return false;
		}
		int px = u32(d, 32);
		int w = d[36] & 0xff, h = d[37] & 0xff;
		if (w <= 0 || h <= 0 || px != w * h) {
			return false;
		}
		int c0 = u32(d, 44), c1 = u32(d, 56), c2 = u32(d, 68);
		if (c0 < 0 || c1 < 0 || c2 < 0 || c0 > Clubs.firstDefEmblem
				|| c0 + c1 < Clubs.firstDefEmblem + Clubs.total) {
			return false;
		}
		return 80 + 8 * (c0 + c1 + c2) <= d.length;
	}

	private static AfsArchive openEmblemAfs(OptionFile of) {
		PatchConfig pc = PatchConfig.get(of);
		File game = pc.gameDir();
		if (game == null) {
			return null;
		}
		List<File> roots = PatchConfig.afs2fsRoots(game);
		if (roots.isEmpty()) {
			return null;
		}
		File afsFile = pc.emblemFile();
		if (afsFile == null || !isAfs(afsFile)) {
			File dat = GdbAssets.child(game, "dat");
			afsFile = GdbAssets.childFile(dat, "0_text.afs");
		}
		if (afsFile == null || !afsFile.isFile()) {
			return null;
		}
		AfsArchive afs = AfsArchive.open(afsFile, roots);
		return afs.ok() ? afs : null;
	}

	/**
	 * True when this patch has afs2fs and a valid club emblem pack in 0_text.afs,
	 * so club moves/sorts can swap game emblems via afs2fs without using any
	 * option file emblem slots.
	 */
	static boolean canSwapInAfs2fs(OptionFile of) {
		AfsArchive afs = openEmblemAfs(of);
		if (afs == null) {
			return false;
		}
		PatchConfig pc = PatchConfig.get(of);
		int largeEntry = pc.emblemEntry() >= 0 ? pc.emblemEntry() : ENTRY;
		if (largeEntry < 0 || largeEntry >= afs.count()) {
			return false;
		}
		try {
			byte[] raw = readEffectivePack(afs, PatchConfig.get(of).gameDir(), largeEntry);
			return isValidClubPack(unwrap(raw));
		} catch (IOException e) {
			return false;
		}
	}

	/**
	 * Swaps club game emblems (both small #535 and large #536 when present)
	 * directly in afs2fs files (kitserver/dat/0_text.afs/...), leaving
	 * 0_text.afs untouched and using 0 option file emblem slots.
	 */
	static String swapInAfs2fs(OptionFile of, List<int[]> clubSwaps, String stamp) throws IOException {
		if (clubSwaps == null || clubSwaps.isEmpty()) {
			return "";
		}
		AfsArchive afs = openEmblemAfs(of);
		if (afs == null) {
			throw new IOException("afs2fs / 0_text.afs not available for this patch.");
		}
		PatchConfig pc = PatchConfig.get(of);
		File gameDir = pc.gameDir();
		int largeEntry = pc.emblemEntry() >= 0 ? pc.emblemEntry() : ENTRY;
		int smallEntry = largeEntry - 1;
		List<Integer> entries = new ArrayList<Integer>();
		if (smallEntry >= 0 && smallEntry < afs.count()) {
			try {
				if (isValidClubPack(unwrap(readEffectivePack(afs, gameDir, smallEntry)))) {
					entries.add(Integer.valueOf(smallEntry));
				}
			} catch (IOException e) {
				// ignore if small pack is missing
			}
		}
		if (largeEntry < 0 || largeEntry >= afs.count() || !isValidClubPack(unwrap(readEffectivePack(afs, gameDir, largeEntry)))) {
			throw new IOException("Could not find a valid club emblem pack at entry #" + largeEntry + ".");
		}
		entries.add(Integer.valueOf(largeEntry));

		List<String> done = new ArrayList<String>();
		for (Integer ent : entries) {
			int e = ent.intValue();
			byte[] raw = readEffectivePack(afs, gameDir, e);
			boolean wesys = isWesys(raw);
			byte[] d = wesys ? unwrap(raw) : raw.clone();
			if (!isValidClubPack(d)) {
				throw new IOException("Entry #" + e + " is not a valid club emblem pack.");
			}
			for (int[] s : clubSwaps) {
				int ra = 80 + 8 * (Clubs.firstDefEmblem + s[0]);
				int rb = 80 + 8 * (Clubs.firstDefEmblem + s[1]);
				// Bytes 0..1 are the sequential group index (0, 1, 2...); swap only bytes 2..7 (len + off)
				for (int k = 2; k < 8; k++) {
					byte t = d[ra + k];
					d[ra + k] = d[rb + k];
					d[rb + k] = t;
				}
			}
			byte[] out = wesys ? wrapWesys(raw, d) : d;
			afs.install(e, out, stamp);
			done.add("#" + e);
		}
		pc.reloadEmblems();
		return "Game emblems moved via afs2fs (" + afs.file.getName() + " " + String.join(", ", done)
				+ "; 0 option file emblem slots used).\n";
	}

	/**
	 * Replaces flag/emblem image 'emblemId' (e.g. 0..114 for national flags) in
	 * 0_text.afs #535 (small) and #536 (large) via afs2fs, quantizing the image
	 * to the pack's existing group palette. Leaves 0_text.afs untouched.
	 */
	static String replaceInAfs2fs(OptionFile of, int emblemId, BufferedImage img, String stamp) throws IOException {
		if (img == null) {
			throw new IOException("No image provided.");
		}
		AfsArchive afs = openEmblemAfs(of);
		if (afs == null) {
			throw new IOException("afs2fs / 0_text.afs not available. Set up Tools > Folders of this patch and Kitserver.");
		}
		PatchConfig pc = PatchConfig.get(of);
		File gameDir = pc.gameDir();
		int largeEntry = pc.emblemEntry() >= 0 ? pc.emblemEntry() : ENTRY;
		int smallEntry = largeEntry - 1;
		List<Integer> entries = new ArrayList<Integer>();
		if (smallEntry >= 0 && smallEntry < afs.count()) {
			try {
				if (isValidClubPack(unwrap(readEffectivePack(afs, gameDir, smallEntry)))) {
					entries.add(Integer.valueOf(smallEntry));
				}
			} catch (IOException e) {
				// ignore
			}
		}
		if (largeEntry < 0 || largeEntry >= afs.count() || !isValidClubPack(unwrap(readEffectivePack(afs, gameDir, largeEntry)))) {
			throw new IOException("Could not find a valid emblem pack at entry #" + largeEntry + ".");
		}
		entries.add(Integer.valueOf(largeEntry));

		List<String> done = new ArrayList<String>();
		for (Integer ent : entries) {
			int e = ent.intValue();
			byte[] raw = readEffectivePack(afs, gameDir, e);
			boolean wesys = isWesys(raw);
			byte[] d = wesys ? unwrap(raw) : raw.clone();
			byte[] updated = replaceEntryInPack(d, emblemId, img);
			byte[] out = wesys ? wrapWesys(raw, updated) : updated;
			afs.install(e, out, stamp);
			done.add("#" + e);
		}
		pc.reloadEmblems();
		return "Flag updated via afs2fs (" + afs.file.getName() + " " + String.join(", ", done) + ").";
	}

	private static byte[] replaceEntryInPack(byte[] d, int id, BufferedImage src) throws IOException {
		if (!isValidClubPack(d)) {
			throw new IOException("Not a valid 1280 emblem pack.");
		}
		int w = d[36] & 0xff, h = d[37] & 0xff;
		int[] cnt = { u32(d, 44), u32(d, 56), u32(d, 68) };
		int total = cnt[0] + cnt[1] + cnt[2];
		if (id < 0 || id >= total) {
			throw new IOException("Flag index " + id + " out of range (0.." + (total - 1) + ").");
		}
		int g = 0, acc = 0;
		while (g < 2 && id >= acc + cnt[g]) {
			acc += cnt[g];
			g++;
		}
		int palStart0 = 32 + u32(d, 48);
		int palStart = 32 + u32(d, 40 + 12 * g + 8);
		int palEnd = g + 1 < 3 ? 32 + u32(d, 40 + 12 * (g + 1) + 8) : d.length;
		int colours = (palEnd - palStart) / 4;
		if (colours != 16 && colours != 256) {
			colours = 256;
		}
		int[] rawPal = new int[colours];
		for (int i = 0; i < colours; i++) {
			int o = palStart + 4 * i;
			int a = Math.min((d[o + 3] & 0xff) * 2, 255);
			rawPal[i] = (a << 24) | ((d[o] & 0xff) << 16) | ((d[o + 1] & 0xff) << 8) | (d[o + 2] & 0xff);
		}
		int[] pal = interlace(rawPal);

		// Scale image to w x h
		BufferedImage scaled = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D g2 = scaled.createGraphics();
		try {
			g2.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
					java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
			g2.drawImage(src, 0, 0, w, h, null);
		} finally {
			g2.dispose();
		}

		// Quantize pixels to nearest colour in group's palette
		byte[] idxPix = new byte[w * h];
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int argb = scaled.getRGB(x, y);
				idxPix[y * w + x] = (byte) nearestColour(argb, pal);
			}
		}

		// Zlib-compress idxPix
		byte[] comp;
		Deflater def = new Deflater(Deflater.DEFAULT_COMPRESSION);
		try {
			def.setInput(idxPix);
			def.finish();
			ByteArrayOutputStream bos = new ByteArrayOutputStream(w * h);
			byte[] buf = new byte[4096];
			while (!def.finished()) {
				int n = def.deflate(buf);
				if (n <= 0) {
					break;
				}
				bos.write(buf, 0, n);
			}
			comp = bos.toByteArray();
		} finally {
			def.end();
		}
		if (comp.length > 0xFFFF) {
			throw new IOException("Compressed flag image too large (" + comp.length + " bytes).");
		}

		// Append compressed data right before palette[0] (16-byte aligned) and shift palettes
		int insertAt = (palStart0 + 15) & ~15;
		int newPalStart0 = (insertAt + comp.length + 15) & ~15;
		int shift = newPalStart0 - palStart0;
		byte[] out = new byte[d.length + shift];
		System.arraycopy(d, 0, out, 0, palStart0);
		System.arraycopy(comp, 0, out, insertAt, comp.length);
		System.arraycopy(d, palStart0, out, newPalStart0, d.length - palStart0);

		// Update the 3 palette offsets in header (48, 60, 72)
		for (int k = 0; k < 3; k++) {
			int po = 40 + 12 * k + 8;
			putU32(out, po, u32(d, po) + shift);
		}
		// Update entry id's len (u16 at r+2) and off (u32 at r+4, relative to 32)
		int r = 80 + 8 * id;
		out[r + 2] = (byte) comp.length;
		out[r + 3] = (byte) (comp.length >> 8);
		putU32(out, r + 4, insertAt - 32);
		return out;
	}

	private static int nearestColour(int argb, int[] pal) {
		int a = (argb >>> 24) & 0xff;
		int r = (argb >>> 16) & 0xff;
		int g = (argb >>> 8) & 0xff;
		int b = argb & 0xff;
		int best = 0;
		long bestD = Long.MAX_VALUE;
		for (int i = 0; i < pal.length; i++) {
			int pa = (pal[i] >>> 24) & 0xff;
			int pr = (pal[i] >>> 16) & 0xff;
			int pg = (pal[i] >>> 8) & 0xff;
			int pb = pal[i] & 0xff;
			long da = a - pa;
			long dr = r - pr;
			long dg = g - pg;
			long db = b - pb;
			long dist = (a < 32 && pa < 32) ? da * da : (da * da * 4 + dr * dr + dg * dg + db * db);
			if (dist < bestD) {
				bestD = dist;
				best = i;
			}
		}
		return best;
	}
}
