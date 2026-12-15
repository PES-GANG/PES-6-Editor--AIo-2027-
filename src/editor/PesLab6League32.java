package editor;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Rewrites the runtime files into the "logical league window" contract that the
 * current PESLab6 engine reads (core_mode LOGICAL_LEAGUE32_R3): up to 64 logical
 * leagues, projected on the 8 physical slots as page = index / 8 + 1 and
 * physical uid = index % 8. Mirrors what PESLab6's own editor does after publishing.
 */
final class PesLab6League32 {
	private PesLab6League32() {
	}

	static void annotateDirectory(File runtimeDir) throws IOException {
		File f = new File(runtimeDir, "leagues.ini");
		if (f.isFile()) {
			annotateLeagues(f.toPath());
		}
		f = new File(runtimeDir, "registry.ini");
		if (f.isFile()) {
			annotateRegistry(f.toPath(), false);
		}
		f = new File(runtimeDir, "team_league_registry.ini");
		if (f.isFile()) {
			annotateRegistry(f.toPath(), true);
		}
	}

	private static boolean hasKey(String line, String... keys) {
		for (int i = 0; i < keys.length; i++) {
			if (line.startsWith(keys[i] + "=")) {
				return true;
			}
		}
		return false;
	}

	private static int parse(String s, int def) {
		try {
			return Integer.parseInt(s.trim());
		} catch (Exception e) {
			return def;
		}
	}

	private static void annotateLeagues(Path p) throws IOException {
		List<String> in = Files.readAllLines(p, StandardCharsets.UTF_8);
		List<String> out = new ArrayList<String>(in.size() + 96);
		int cur = -1;
		for (int i = 0; i < in.size(); i++) {
			String line = in.get(i);
			if (line.startsWith("[league.") && line.endsWith("]")) {
				cur = parse(line.substring(8, line.length() - 1), -1);
			} else if (line.startsWith("[")) {
				cur = -1;
			}
			if (cur >= 0 && hasKey(line, "logical_index", "logical_page", "physical_uid")) {
				continue;
			}
			out.add(line);
			if (cur >= 0 && line.startsWith("uid=")) {
				out.add("logical_index=" + cur);
				out.add("logical_page=" + (cur / 8 + 1));
				out.add("physical_uid=" + (cur % 8));
			}
		}
		Files.write(p, out, StandardCharsets.UTF_8);
	}

	private static void annotateRegistry(Path p, boolean core) throws IOException {
		List<String> in = Files.readAllLines(p, StandardCharsets.UTF_8);
		List<String> out = new ArrayList<String>(in.size() + 512);
		boolean inLeague = false;
		for (int i = 0; i < in.size(); i++) {
			String line = in.get(i);
			if (line.startsWith("[")) {
				inLeague = line.startsWith("[league.");
			}
			if (hasKey(line, "logical_league_index", "league_page", "logical_index", "logical_page",
					"physical_uid")) {
				// recomputed below from league_index / index
				boolean team = !inLeague && !line.startsWith("[");
				if (team || inLeague) {
					continue;
				}
			}
			if (core && line.startsWith("core_mode=")) {
				out.add("core_mode=LOGICAL_LEAGUE32_R3");
				continue;
			}
			if (core && line.startsWith("core_contract=")) {
				out.add("core_contract=PESLab6.LogicalLeagueWindow.v1");
				continue;
			}
			if (core && line.startsWith("current_runtime_external_league_limit_uid=")) {
				out.add("current_runtime_logical_league_limit_index=63");
				continue;
			}
			if (core && line.startsWith("current_runtime_external_supported_league_uids=")) {
				out.add("current_runtime_external_supported_logical_indexes=0-63");
				out.add("physical_league_uid_window=0-7");
				out.add("logical_projection=page:logical_index/8,physical_uid:logical_index%8");
				continue;
			}
			out.add(line);
			if (line.startsWith("league_index=")) {
				int idx = parse(line.substring(13), -1);
				if (idx >= 0) {
					out.add("logical_league_index=" + idx);
					out.add("league_page=" + (idx / 8 + 1));
					out.add("physical_uid=" + (idx % 8));
				}
			} else if (core && inLeague && line.startsWith("index=")) {
				int idx = parse(line.substring(6), -1);
				if (idx >= 0) {
					out.add("logical_index=" + idx);
					out.add("logical_page=" + (idx / 8 + 1));
					out.add("physical_uid=" + (idx % 8));
				}
			}
		}
		Files.write(p, out, StandardCharsets.UTF_8);
	}
}
