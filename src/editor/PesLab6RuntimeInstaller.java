package editor;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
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
 * archive into <gameDir>/.peslab6/ so extra leagues added in PES 6 Editor AIo
 * work directly in-game.
 */
public final class PesLab6RuntimeInstaller {

	public static final String PAK_FILE_NAME = "PESLab6_Contenido.pak";

	private PesLab6RuntimeInstaller() {
	}

	/** True when the core PESLab6 runtime binaries are present in gameDir. */
	public static boolean isInstalled(File gameDir) {
		if (gameDir == null || !gameDir.isDirectory()) {
			return false;
		}
		File root = new File(gameDir, ".peslab6");
		File dll = new File(root, "unica" + File.separator + "bin" + File.separator + "PesLab6.dll");
		File loaderDir = new File(root, "runtime_loader");
		File playExe = findPlayExe(gameDir);
		if (!dll.isFile() || !loaderDir.isDirectory() || playExe == null) {
			return false;
		}
		File[] exes = loaderDir.listFiles();
		if (exes != null) {
			for (int i = 0; i < exes.length; i++) {
				String n = exes[i].getName().toLowerCase();
				if (n.startsWith("peslab6_runtimeloader") && n.endsWith(".exe")) {
					return true;
				}
			}
		}
		return false;
	}

	/** Locate PESLab6 Play.exe either at game root or inside .peslab6/runtime_loader/. */
	public static File findPlayExe(File gameDir) {
		if (gameDir == null) {
			return null;
		}
		File[] candidates = {
			new File(gameDir, "PESLab6 Play.exe"),
			new File(gameDir, "PESLab6_Play.exe"),
			new File(new File(new File(gameDir, ".peslab6"), "runtime_loader"), "PESLab6_Play.exe"),
			new File(new File(new File(gameDir, ".peslab6"), "runtime_loader"), "PESLab6 Play.exe")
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
		// Scan immediate subdirectories of Downloads for a folder containing PESLab6_Contenido.pak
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

	/**
	 * Extracts only the runtime engine files from PESLab6_Contenido.pak into
	 * <gameDir>/.peslab6/ and places PESLab6 Play.exe in <gameDir>.
	 * Returns the number of extracted files.
	 */
	public static int installFromPak(File pakFile, File gameDir) throws IOException {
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
				// Prevent Zip Slip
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

		// Copy PESLab6_Play.exe into gameDir as "PESLab6 Play.exe" for convenient launching
		File loaderPlay = new File(new File(peslabRoot, "runtime_loader"), "PESLab6_Play.exe");
		if (loaderPlay.isFile()) {
			File rootPlay = new File(gameDir, "PESLab6 Play.exe");
			if (!rootPlay.isFile()) {
				Files.copy(loaderPlay.toPath(), rootPlay.toPath(), StandardCopyOption.REPLACE_EXISTING);
			}
		}

		// Write PesLab6_RuntimePath.txt pointing to <gameDir>/.peslab6/PESLab6_Data/runtime
		File runtimeDir = new File(PesLab6Project.dataDirOf(gameDir), "runtime");
		if (!runtimeDir.exists()) {
			runtimeDir.mkdirs();
		}
		writeRuntimePathLink(gameDir, runtimeDir);

		return extracted;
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
		File link = new File(loaderDir, "PesLab6_RuntimePath.txt");
		OutputStreamWriter w = new OutputStreamWriter(new FileOutputStream(link), StandardCharsets.UTF_8);
		try {
			w.write(runtimeDir.getAbsolutePath());
			w.write("\r\n");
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
			// Skip C# source files (only runtime binaries/configs/assets are needed)
			return !low.endsWith(".cs");
		}
		return false;
	}
}
