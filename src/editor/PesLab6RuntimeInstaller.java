package editor;

import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Installs and checks the PESLab6 runtime engine (PesLab6.dll, RuntimeLoader,
 * PESLab6_Play.exe, and Kitserver helper modules) from a PESLab6_Contenido.pak
 * archive into <gameDir>/.peslab6/, creates the injected launcher exe next to
 * the original game executable with the "new" prefix (e.g. newPES6.exe +
 * newPES6.ini + PESLab6_LinkedPes6.txt), and copies the original exe's icon
 * into the new launcher on Windows.
 */
public final class PesLab6RuntimeInstaller {

	public static final String PAK_FILE_NAME = "PESLab6_Contenido.pak";

	public static final class LauncherResult {
		public final File launcherExe;
		public final File launcherIni;
		public final boolean iconCopied;

		public LauncherResult(File launcherExe, File launcherIni, boolean iconCopied) {
			this.launcherExe = launcherExe;
			this.launcherIni = launcherIni;
			this.iconCopied = iconCopied;
		}
	}

	private PesLab6RuntimeInstaller() {
	}

	/** Returns the target injected launcher File next to originalExe: e.g. PES6.exe -> newPES6.exe. */
	public static File injectedLauncherFile(File gameDir, File originalExe) {
		if (originalExe != null) {
			File dir = originalExe.getParentFile() != null ? originalExe.getParentFile() : gameDir;
			String name = originalExe.getName();
			String newName = name.toLowerCase().startsWith("new") ? name : ("new" + name);
			return new File(dir, newName);
		}
		if (gameDir != null) {
			return new File(gameDir, "newPES6.exe");
		}
		return null;
	}

	/** Returns the .ini sibling for a launcher exe (e.g. newPES6.exe -> newPES6.ini). */
	public static File launcherIniFile(File launcherExe) {
		if (launcherExe == null) {
			return null;
		}
		String name = launcherExe.getName();
		int dot = name.lastIndexOf('.');
		String base = dot > 0 ? name.substring(0, dot) : name;
		return new File(launcherExe.getParentFile(), base + ".ini");
	}

	/** Locate PesLab6_RuntimeLoader*.exe inside <gameDir>/.peslab6/runtime_loader/. */
	public static File findRuntimeLoaderExe(File gameDir) {
		if (gameDir == null) {
			return null;
		}
		File loaderDir = new File(new File(gameDir, ".peslab6"), "runtime_loader");
		if (!loaderDir.isDirectory()) {
			return null;
		}
		File[] exes = loaderDir.listFiles();
		if (exes != null) {
			for (int i = 0; i < exes.length; i++) {
				String n = exes[i].getName().toLowerCase();
				if (n.startsWith("peslab6_runtimeloader") && n.endsWith(".exe")) {
					return exes[i];
				}
			}
		}
		return null;
	}

	/** True when the core PESLab6 runtime binaries are present in gameDir. */
	public static boolean isInstalled(File gameDir) {
		if (gameDir == null || !gameDir.isDirectory()) {
			return false;
		}
		File root = new File(gameDir, ".peslab6");
		File dll = new File(root, "unica" + File.separator + "bin" + File.separator + "PesLab6.dll");
		File loaderExe = findRuntimeLoaderExe(gameDir);
		File playExe = findPlayExe(gameDir, null);
		return dll.isFile() && loaderExe != null && playExe != null;
	}

	/** Locate the injected launcher exe (preferring new<OriginalExe>, then fallbacks). */
	public static File findPlayExe(File gameDir) {
		return findPlayExe(gameDir, null);
	}

	public static File findPlayExe(File gameDir, File originalExe) {
		if (gameDir == null && originalExe == null) {
			return null;
		}
		File newExe = injectedLauncherFile(gameDir, originalExe);
		if (newExe != null && newExe.isFile()) {
			return newExe;
		}
		File dir = gameDir != null ? gameDir : (originalExe != null ? originalExe.getParentFile() : null);
		if (dir == null) {
			return null;
		}
		File[] candidates = {
			new File(dir, "newPES6.exe"),
			new File(dir, "PESLab6 Play.exe"),
			new File(dir, "PESLab6_Play.exe"),
			new File(new File(new File(dir, ".peslab6"), "runtime_loader"), "PESLab6_Play.exe"),
			new File(new File(new File(dir, ".peslab6"), "runtime_loader"), "PESLab6 Play.exe")
		};
		for (int i = 0; i < candidates.length; i++) {
			if (candidates[i].isFile()) {
				return candidates[i];
			}
		}
		return null;
	}

	/** Try to auto-locate PESLab6_Contenido.pak in common folders (game folder, editor folder, Downloads). */
	public static File findDefaultPak(File gameDir) {
		String home = System.getProperty("user.home");
		File[] candidates = {
			gameDir != null ? new File(gameDir, PAK_FILE_NAME) : null,
			new File(PAK_FILE_NAME),
			home != null ? new File(home, "Downloads" + File.separator + "PESLab6 BETA FIX 1.1" + File.separator + PAK_FILE_NAME) : null,
			home != null ? new File(home, "Downloads" + File.separator + PAK_FILE_NAME) : null
		};
		for (int i = 0; i < candidates.length; i++) {
			if (candidates[i] != null && candidates[i].isFile()) {
				return candidates[i];
			}
		}
		if (home != null) {
			File dl = new File(home, "Downloads");
			File[] kids = dl.listFiles();
			if (kids != null) {
				for (int i = 0; i < kids.length; i++) {
					if (kids[i].isDirectory() && kids[i].getName().toLowerCase().contains("peslab6")) {
						File pak = new File(kids[i], PAK_FILE_NAME);
						if (pak.isFile()) {
							return pak;
						}
					}
				}
			}
		}
		return null;
	}

	/** Backward-compatible overload when originalExe is not specified (defaults to PES6.exe). */
	public static int installFromPak(File pakFile, File gameDir) throws IOException {
		File defExe = gameDir != null ? new File(gameDir, "PES6.exe") : null;
		return installFromPak(pakFile, gameDir, defExe);
	}

	/**
	 * Extracts only the runtime engine files from PESLab6_Contenido.pak into
	 * <gameDir>/.peslab6/, writes runtime path & linked-exe files, and installs
	 * the "new<OriginalExe>" launcher next to the original executable (copying
	 * its icon when possible). Returns the number of extracted files.
	 */
	public static int installFromPak(File pakFile, File gameDir, File originalExe) throws IOException {
		if (pakFile == null || !pakFile.isFile()) {
			throw new IOException("PESLab6_Contenido.pak not found.");
		}
		if (gameDir == null || !gameDir.isDirectory()) {
			throw new IOException("Valid PES 6 game folder is required.");
		}
		File peslabRoot = new File(gameDir, ".peslab6");
		if (!peslabRoot.exists() && !peslabRoot.mkdirs()) {
			throw new IOException("Could not create " + peslabRoot.getAbsolutePath());
		}

		int extracted = 0;
		ZipFile zf = new ZipFile(pakFile);
		try {
			Enumeration<? extends ZipEntry> entries = zf.entries();
			byte[] buf = new byte[16384];
			while (entries.hasMoreElements()) {
				ZipEntry ze = entries.nextElement();
				if (ze.isDirectory()) {
					continue;
				}
				String name = ze.getName().replace('\\', '/');
				if (!shouldExtractForRuntime(name)) {
					continue;
				}
				File out = new File(peslabRoot, name.replace('/', File.separatorChar));
				String canonRoot = peslabRoot.getCanonicalPath();
				String canonOut = out.getCanonicalPath();
				if (!canonOut.startsWith(canonRoot + File.separator)) {
					continue;
				}
				File parent = out.getParentFile();
				if (parent != null && !parent.exists() && !parent.mkdirs()) {
					throw new IOException("Could not create directory: " + parent.getAbsolutePath());
				}
				InputStream in = zf.getInputStream(ze);
				try {
					BufferedOutputStream bos = new BufferedOutputStream(new FileOutputStream(out));
					try {
						int r;
						while ((r = in.read(buf)) != -1) {
							bos.write(buf, 0, r);
						}
					} finally {
						bos.close();
					}
				} finally {
					in.close();
				}
				extracted++;
			}
		} finally {
			zf.close();
		}

		if (extracted == 0) {
			throw new IOException("Selected archive does not contain PESLab6 runtime files.");
		}

		File runtimeDir = new File(PesLab6Project.dataDirOf(gameDir), "runtime");
		if (!runtimeDir.exists()) {
			runtimeDir.mkdirs();
		}
		writeRuntimePathLink(gameDir, runtimeDir);
		ensureInjectedLauncher(gameDir, originalExe);

		return extracted;
	}

	/**
	 * Creates or updates <gameDir>/new<OriginalExe> (copy of PESLab6_Play.exe),
	 * its matching <gameDir>/new<OriginalBase>.ini, and .peslab6/runtime_loader/PESLab6_LinkedPes6.txt,
	 * and copies the Win32 icon resources from originalExe into the new launcher.
	 * Returns null if the runtime loader is not installed yet.
	 */
	public static LauncherResult ensureInjectedLauncher(File gameDir, File originalExe) throws IOException {
		if (gameDir == null) {
			return null;
		}
		File peslabRoot = new File(gameDir, ".peslab6");
		File loaderDir = new File(peslabRoot, "runtime_loader");
		File sourcePlay = new File(loaderDir, "PESLab6_Play.exe");
		File loaderExe = findRuntimeLoaderExe(gameDir);
		if (!sourcePlay.isFile() || loaderExe == null) {
			return null;
		}

		File targetOrig = originalExe != null ? originalExe : new File(gameDir, "PES6.exe");
		File newExe = injectedLauncherFile(gameDir, targetOrig);
		File newIni = launcherIniFile(newExe);

		// Avoid overwriting original exe if someone somehow named it starting with "new"
		if (targetOrig.getCanonicalPath().equalsIgnoreCase(newExe.getCanonicalPath())) {
			newExe = new File(gameDir, "new_" + targetOrig.getName());
			newIni = launcherIniFile(newExe);
		}

		Files.copy(sourcePlay.toPath(), newExe.toPath(), StandardCopyOption.REPLACE_EXISTING);

		// Write matching .ini (PESLab6_Play.exe reads Path.ChangeExtension(Assembly.Location, ".ini"))
		String iniContent = "# PESLab6 Play: written by PES 6 Editor AIo on Save & Publish\r\n"
				+ "loader=" + loaderExe.getAbsolutePath() + "\r\n"
				+ "pes6=" + targetOrig.getName() + "\r\n";
		writeUtf8(newIni, iniContent);

		// Write PESLab6_LinkedPes6.txt so PESLab6_Play.exe recognizes this game folder
		writeUtf8(new File(loaderDir, "PESLab6_LinkedPes6.txt"), targetOrig.getAbsolutePath() + "\r\n");

		// Best-effort copy of Win32 RT_GROUP_ICON / RT_ICON resources from originalExe to newExe
		boolean iconCopied = false;
		if (targetOrig.isFile()) {
			iconCopied = copyExeIcon(targetOrig, newExe);
		}
		return new LauncherResult(newExe, newIni, iconCopied);
	}

	/**
	 * Copies all Win32 icon resources (RT_ICON=3 and RT_GROUP_ICON=14) from srcExe to dstExe
	 * using kernel32.dll via Windows PowerShell. Safe no-op (returns false) on non-Windows or error.
	 */
	public static boolean copyExeIcon(File srcExe, File dstExe) {
		if (srcExe == null || dstExe == null || !srcExe.isFile() || !dstExe.isFile()) {
			return false;
		}
		String os = System.getProperty("os.name", "").toLowerCase();
		if (!os.contains("win")) {
			return false;
		}
		File tmpScript = null;
		try {
			String ps = "$ErrorActionPreference = 'Stop'\r\n"
					+ "Add-Type -TypeDefinition @'\r\n"
					+ "using System;\r\n"
					+ "using System.Collections.Generic;\r\n"
					+ "using System.Runtime.InteropServices;\r\n"
					+ "public static class Pes6IconCopier {\r\n"
					+ "  private const uint LOAD_LIBRARY_AS_DATAFILE = 0x00000002;\r\n"
					+ "  private static readonly IntPtr RT_ICON = new IntPtr(3);\r\n"
					+ "  private static readonly IntPtr RT_GROUP_ICON = new IntPtr(14);\r\n"
					+ "  private delegate bool EnumResNameProc(IntPtr hModule, IntPtr lpszType, IntPtr lpszName, IntPtr lParam);\r\n"
					+ "  private delegate bool EnumResLangProc(IntPtr hModule, IntPtr lpszType, IntPtr lpszName, ushort wLang, IntPtr lParam);\r\n"
					+ "  [DllImport(\"kernel32.dll\", CharSet = CharSet.Unicode, SetLastError = true)]\r\n"
					+ "  private static extern IntPtr LoadLibraryEx(string lpFileName, IntPtr hFile, uint dwFlags);\r\n"
					+ "  [DllImport(\"kernel32.dll\", SetLastError = true)]\r\n"
					+ "  private static extern bool FreeLibrary(IntPtr hModule);\r\n"
					+ "  [DllImport(\"kernel32.dll\", CharSet = CharSet.Unicode, SetLastError = true)]\r\n"
					+ "  private static extern bool EnumResourceNames(IntPtr hModule, IntPtr lpszType, EnumResNameProc lpEnumFunc, IntPtr lParam);\r\n"
					+ "  [DllImport(\"kernel32.dll\", CharSet = CharSet.Unicode, SetLastError = true)]\r\n"
					+ "  private static extern bool EnumResourceLanguages(IntPtr hModule, IntPtr lpszType, IntPtr lpszName, EnumResLangProc lpEnumFunc, IntPtr lParam);\r\n"
					+ "  [DllImport(\"kernel32.dll\", CharSet = CharSet.Unicode, SetLastError = true)]\r\n"
					+ "  private static extern IntPtr FindResourceEx(IntPtr hModule, IntPtr lpType, IntPtr lpName, ushort wLanguage);\r\n"
					+ "  [DllImport(\"kernel32.dll\", SetLastError = true)]\r\n"
					+ "  private static extern IntPtr LoadResource(IntPtr hModule, IntPtr hResInfo);\r\n"
					+ "  [DllImport(\"kernel32.dll\", SetLastError = true)]\r\n"
					+ "  private static extern IntPtr LockResource(IntPtr hResData);\r\n"
					+ "  [DllImport(\"kernel32.dll\", SetLastError = true)]\r\n"
					+ "  private static extern uint SizeofResource(IntPtr hModule, IntPtr hResInfo);\r\n"
					+ "  [DllImport(\"kernel32.dll\", CharSet = CharSet.Unicode, SetLastError = true)]\r\n"
					+ "  private static extern IntPtr BeginUpdateResource(string pFileName, bool bDeleteExistingResources);\r\n"
					+ "  [DllImport(\"kernel32.dll\", CharSet = CharSet.Unicode, SetLastError = true, EntryPoint = \"UpdateResourceW\")]\r\n"
					+ "  private static extern bool UpdateResourceId(IntPtr hUpdate, IntPtr lpType, IntPtr lpName, ushort wLanguage, byte[] lpData, uint cbData);\r\n"
					+ "  [DllImport(\"kernel32.dll\", CharSet = CharSet.Unicode, SetLastError = true, EntryPoint = \"UpdateResourceW\")]\r\n"
					+ "  private static extern bool UpdateResourceStr(IntPtr hUpdate, IntPtr lpType, string lpName, ushort wLanguage, byte[] lpData, uint cbData);\r\n"
					+ "  [DllImport(\"kernel32.dll\", SetLastError = true)]\r\n"
					+ "  private static extern bool EndUpdateResource(IntPtr hUpdate, bool fDiscard);\r\n"
					+ "  private sealed class ResItem { public IntPtr Type; public IntPtr IdName; public string StrName; public ushort Lang; public byte[] Data; }\r\n"
					+ "  private static List<ResItem> ReadType(IntPtr mod, IntPtr resType) {\r\n"
					+ "    var list = new List<ResItem>();\r\n"
					+ "    EnumResourceNames(mod, resType, (h, t, n, p) => {\r\n"
					+ "      string sn = ((ulong)n.ToInt64() > 0xFFFF) ? Marshal.PtrToStringUni(n) : null;\r\n"
					+ "      EnumResourceLanguages(h, t, n, (h2, t2, n2, lang, p2) => {\r\n"
					+ "        IntPtr hInfo = FindResourceEx(h2, t2, n2, lang);\r\n"
					+ "        if (hInfo != IntPtr.Zero) {\r\n"
					+ "          uint sz = SizeofResource(h2, hInfo);\r\n"
					+ "          IntPtr hData = LoadResource(h2, hInfo);\r\n"
					+ "          IntPtr ptr = hData != IntPtr.Zero ? LockResource(hData) : IntPtr.Zero;\r\n"
					+ "          if (ptr != IntPtr.Zero && sz > 0) {\r\n"
					+ "            byte[] buf = new byte[sz];\r\n"
					+ "            Marshal.Copy(ptr, buf, 0, (int)sz);\r\n"
					+ "            list.Add(new ResItem { Type = t2, IdName = sn == null ? n2 : IntPtr.Zero, StrName = sn, Lang = lang, Data = buf });\r\n"
					+ "          }\r\n"
					+ "        }\r\n"
					+ "        return true;\r\n"
					+ "      }, IntPtr.Zero);\r\n"
					+ "      return true;\r\n"
					+ "    }, IntPtr.Zero);\r\n"
					+ "    return list;\r\n"
					+ "  }\r\n"
					+ "  private static bool WriteItem(IntPtr hUpd, ResItem it, byte[] data) {\r\n"
					+ "    uint len = data == null ? 0u : (uint)data.Length;\r\n"
					+ "    if (it.StrName != null) return UpdateResourceStr(hUpd, it.Type, it.StrName, it.Lang, data, len);\r\n"
					+ "    return UpdateResourceId(hUpd, it.Type, it.IdName, it.Lang, data, len);\r\n"
					+ "  }\r\n"
					+ "  public static bool Copy(string src, string dst) {\r\n"
					+ "    var items = new List<ResItem>();\r\n"
					+ "    IntPtr hSrc = LoadLibraryEx(src, IntPtr.Zero, LOAD_LIBRARY_AS_DATAFILE);\r\n"
					+ "    if (hSrc == IntPtr.Zero) return false;\r\n"
					+ "    try {\r\n"
					+ "      items.AddRange(ReadType(hSrc, RT_ICON));\r\n"
					+ "      items.AddRange(ReadType(hSrc, RT_GROUP_ICON));\r\n"
					+ "    } finally { FreeLibrary(hSrc); }\r\n"
					+ "    if (items.Count == 0) return false;\r\n"
					+ "    var existing = new List<ResItem>();\r\n"
					+ "    IntPtr hDstRead = LoadLibraryEx(dst, IntPtr.Zero, LOAD_LIBRARY_AS_DATAFILE);\r\n"
					+ "    if (hDstRead != IntPtr.Zero) {\r\n"
					+ "      try {\r\n"
					+ "        existing.AddRange(ReadType(hDstRead, RT_ICON));\r\n"
					+ "        existing.AddRange(ReadType(hDstRead, RT_GROUP_ICON));\r\n"
					+ "      } finally { FreeLibrary(hDstRead); }\r\n"
					+ "    }\r\n"
					+ "    IntPtr hUpd = BeginUpdateResource(dst, false);\r\n"
					+ "    if (hUpd == IntPtr.Zero) return false;\r\n"
					+ "    bool ok = true;\r\n"
					+ "    foreach (var e in existing) { WriteItem(hUpd, e, null); }\r\n"
					+ "    foreach (var it in items) {\r\n"
					+ "      if (!WriteItem(hUpd, it, it.Data)) { ok = false; break; }\r\n"
					+ "    }\r\n"
					+ "    return EndUpdateResource(hUpd, !ok) && ok;\r\n"
					+ "  }\r\n"
					+ "}\r\n"
					+ "'@\r\n"
					+ "$res = [Pes6IconCopier]::Copy($args[0], $args[1])\r\n"
					+ "if ($res) { Write-Output 'ICON_OK'; exit 0 } else { Write-Output 'ICON_FAIL'; exit 1 }\r\n";

			tmpScript = File.createTempFile("pes6-copy-icon-", ".ps1");
			writeUtf8(tmpScript, ps);

			ProcessBuilder pb = new ProcessBuilder(
					"powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass",
					"-File", tmpScript.getAbsolutePath(),
					srcExe.getAbsolutePath(), dstExe.getAbsolutePath());
			pb.redirectErrorStream(true);
			Process proc = pb.start();
			boolean sawOk = false;
			BufferedReader br = new BufferedReader(new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8));
			try {
				String line;
				while ((line = br.readLine()) != null) {
					if ("ICON_OK".equals(line.trim())) {
						sawOk = true;
					}
				}
			} finally {
				br.close();
			}
			int code = proc.waitFor();
			return code == 0 && sawOk;
		} catch (Exception ignored) {
			return false;
		} finally {
			if (tmpScript != null) {
				tmpScript.delete();
			}
		}
	}

	/** Writes .peslab6/runtime_loader/PesLab6_RuntimePath.txt if runtime_loader exists. */
	public static void writeRuntimePathLink(File gameDir, File runtimeDir) throws IOException {
		if (gameDir == null || runtimeDir == null) {
			return;
		}
		File loaderDir = new File(new File(gameDir, ".peslab6"), "runtime_loader");
		if (!loaderDir.isDirectory()) {
			return;
		}
		writeUtf8(new File(loaderDir, "PesLab6_RuntimePath.txt"), runtimeDir.getAbsolutePath() + "\r\n");
	}

	/** Kitserver modules that PESLab6 needs for external-team emblems (and kits); fserv/bootserv are NOT replaced. */
	private static final String[] KS_MODULES = { "PESLab6_EmblemServer.dll", "PESLab6_EmblemServer.ini", "PESLab6_KitProvider.dll" };

	/**
	 * Copies PESLab6_EmblemServer / PESLab6_KitProvider from .peslab6/PESLab6_Data/kitserver_modules into the
	 * game's Kitserver folder and lists the two DLLs in kload.cfg. Without them the in-game emblems of created
	 * teams are blank white boxes (the PESLab6 loader leaves Kitserver untouched). Existing files and kload.cfg
	 * are backed up as .bak-&lt;stamp&gt;. Returns a short report, or "" when nothing needed doing.
	 */
	public static String installKitserverModules(File gameDir) throws IOException {
		if (gameDir == null) {
			return "";
		}
		File src = new File(new File(new File(gameDir, ".peslab6"), "PESLab6_Data"), "kitserver_modules");
		File ks = null;
		File[] cands = { new File(gameDir, "Kitserver"), new File(gameDir, "kitserver") };
		for (int i = 0; i < cands.length && ks == null; i++) {
			if (cands[i].isDirectory() && new File(cands[i], "kload.cfg").isFile()) {
				ks = cands[i];
			}
		}
		if (ks == null || !src.isDirectory() || !new File(src, "PESLab6_EmblemServer.dll").isFile()) {
			return "";
		}
		String stamp = ExeLeagues.stamp();
		StringBuilder rep = new StringBuilder();
		for (int i = 0; i < KS_MODULES.length; i++) {
			File from = new File(src, KS_MODULES[i]);
			File to = new File(ks, KS_MODULES[i]);
			if (!from.isFile()) {
				continue;
			}
			if (to.isFile() && to.length() == from.length()
					&& java.util.Arrays.equals(Files.readAllBytes(to.toPath()), Files.readAllBytes(from.toPath()))) {
				continue;
			}
			if (to.isFile()) {
				Files.copy(to.toPath(), new File(ks, KS_MODULES[i] + ".bak-" + stamp).toPath(), StandardCopyOption.REPLACE_EXISTING);
			}
			Files.copy(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
			rep.append("Installed ").append(KS_MODULES[i]).append(" into ").append(ks.getName()).append(".\n");
		}
		File cfg = new File(ks, "kload.cfg");
		byte[] raw = Files.readAllBytes(cfg.toPath());
		String txt = new String(raw, StandardCharsets.ISO_8859_1);
		String[] want = { "PESLab6_KitProvider.dll", "PESLab6_EmblemServer.dll" };
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?m)^DLL\\.num\\s*=\\s*(\\d+)").matcher(txt);
		if (m.find()) {
			int num = Integer.parseInt(m.group(1));
			StringBuilder add = new StringBuilder();
			int added = 0;
			for (int i = 0; i < want.length; i++) {
				if (!txt.toLowerCase().contains(want[i].toLowerCase()) && new File(ks, want[i]).isFile()) {
					add.append("DLL.").append(num + added).append(" = \"kitserver\\").append(want[i]).append("\"\r\n");
					added++;
				}
			}
			if (added > 0) {
				Files.copy(cfg.toPath(), new File(ks, "kload.cfg.bak-" + stamp).toPath(), StandardCopyOption.REPLACE_EXISTING);
				int lastDll = -1;
				java.util.regex.Matcher dm = java.util.regex.Pattern.compile("(?m)^DLL\\.\\d+\\s*=.*\\r?\\n?").matcher(txt);
				while (dm.find()) {
					lastDll = dm.end();
				}
				String body = txt.substring(0, m.start(1)) + (num + added) + txt.substring(m.end(1));
				if (lastDll >= 0) {
					int shift = String.valueOf(num + added).length() - m.group(1).length();
					lastDll += shift;
					if (lastDll > 0 && body.charAt(lastDll - 1) != '\n') {
						add.insert(0, "\r\n");
					}
					body = body.substring(0, lastDll) + add + body.substring(lastDll);
				} else {
					body = body + "\r\n" + add;
				}
				Files.write(cfg.toPath(), body.getBytes(StandardCharsets.ISO_8859_1));
				rep.append("Registered ").append(added).append(" PESLab6 module(s) in kload.cfg (backup kload.cfg.bak-")
						.append(stamp).append(").\n");
			}
		}
		return rep.toString().trim();
	}

	private static void writeUtf8(File f, String content) throws IOException {
		OutputStreamWriter w = new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8);
		try {
			w.write(content);
		} finally {
			w.close();
		}
	}

	private static boolean shouldExtractForRuntime(String entryName) {
		String low = entryName.toLowerCase();
		if (low.startsWith("unica/bin/")) {
			return true;
		}
		if (low.startsWith("linesman/")) {
			return true;
		}
		if (low.startsWith("peslab6_data/kitserver_modules/")) {
			return true;
		}
		if (low.startsWith("runtime_loader/")) {
			return !low.endsWith(".cs");
		}
		return false;
	}
}
