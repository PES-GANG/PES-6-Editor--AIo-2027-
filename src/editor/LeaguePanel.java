/*
 * PES Editor AIo - League tab: the league and cup names stored in the option
 * file, shown apart, with their logos from the game's text archive.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package editor;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import javax.swing.filechooser.FileNameExtensionFilter;

public class LeaguePanel extends JPanel {

	private static final long serialVersionUID = 1L;

	/** Option file slots 0..10 are leagues, 11..17 the cups of those leagues, 18..28 cups of their own. */
	static final int FIRST_CUP = 11;

	/** Names the game itself puts in the league slots (a clean PES 6 option file). */
	static final String[] LEAGUE_DEFAULT = { "International League", "League -England-", "League -France-",
			"League -Germany-", "Serie A", "Eredivisie", "Liga Española", "League A", "League B", "League C",
			"League D" };

	/** Logo textures (s_text/e_text.afs) of each slot; null = none known. */
	static final String[] LOGO = { "int_leag", "eng_leag", "fra_leag", "ger_leag", "ita_leag", "net_leag",
			"spa_leag", "ml_wefa_a", "ml_wefa_b", "ml_wefa_c", "ml_wefa_d",
			// cups (26 = Master League European cup, 27 = European Championship:
			// The Den draws the Europa League and Champions League logos there)
			"int_leag_cup", "eng_leag_cup", "fra_leag_cup", "ger_leag_cup", "ita_leag_cup", "net_leag_cup",
			"spa_leag_cup", "inter_cup", "euro_cup", "afr_cup", "ame_cup", "asia_cup", "konami_cup", "ml_cup_d2",
			"ml_cup_d1", "ml_cup", "ml_champ", "reebok_cup" };

	private final OptionFile of;
	TeamPanel teamPan;
	final ExtraLeaguesPanel extraLeaguesPan;
	private final JList leagues = new JList();
	/** Cups of the leagues (#11-#17), played in League mode. */
	private final JList leagueCups = new JList();
	/** Cups of their own (#18-#28): Cup menu and Master League. */
	private final JList cups = new JList();
	private final JList[] lists = { leagues, leagueCups, cups };
	static final int FIRST_OWN_CUP = 18;
	private final JLabel title = new JLabel(" ");
	private final JLabel info = new JLabel(" ");
	private final JLabel teams = new JLabel(" ");
	private final JTextField nameField = new JTextField(28);
	private final JButton saveName = new JButton("Save name");
	private final JButton resetName = new JButton("Use the patch's own name");
	private final JPanel logoBox = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
	private final JLabel status = new JLabel(" ");
	private int slot = -1;
	private boolean loading;
	private static File lastDir;

	public LeaguePanel(OptionFile opf) {
		super(new BorderLayout(0, 0));
		of = opf;
		extraLeaguesPan = new ExtraLeaguesPanel(opf);

		JPanel nativeTab = new JPanel(new BorderLayout(8, 6));
		nativeTab.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

		DefaultListCellRenderer r = new DefaultListCellRenderer() {
			private static final long serialVersionUID = 1L;

			public Component getListCellRendererComponent(JList l, Object v, int i, boolean s, boolean f) {
				int n = ((Integer) v).intValue();
				String custom = custom(n);
				String text = "#" + n + "   " + (custom != null ? custom : hint(n))
						+ (unused(n) ? "  (not in the game)" : custom != null ? "" : "  (patch's name)");
				JLabel c = (JLabel) super.getListCellRendererComponent(l, text, i, s, f);
				if ((custom == null || unused(n)) && !s) {
					c.setForeground(Color.GRAY);
				}
				return c;
			}
		};
		for (final JList l : lists) {
			l.setCellRenderer(r);
			l.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
			l.setFixedCellHeight(15);
			l.addListSelectionListener(new ListSelectionListener() {
				public void valueChanged(ListSelectionEvent e) {
					if (!e.getValueIsAdjusting() && !loading && l.getSelectedIndex() >= 0) {
						loading = true;
						for (JList o : lists) {
							if (o != l) {
								o.clearSelection();
							}
						}
						loading = false;
						show(((Integer) l.getSelectedValue()).intValue());
					}
				}
			});
		}
		JPanel left = new JPanel(new BorderLayout(0, 4));
		JScrollPane ls = new JScrollPane(leagues);
		ls.setBorder(BorderFactory.createTitledBorder("Leagues"));
		ls.setPreferredSize(new Dimension(290, 207));
		JScrollPane lcs = new JScrollPane(leagueCups);
		lcs.setBorder(BorderFactory.createTitledBorder("League cups (cup of each league)"));
		lcs.setPreferredSize(new Dimension(290, 147));
		JScrollPane cs = new JScrollPane(cups);
		cs.setBorder(BorderFactory.createTitledBorder("Cups (their own competitions)"));
		JPanel lower = new JPanel(new BorderLayout(0, 4));
		lower.add(lcs, BorderLayout.NORTH);
		lower.add(cs, BorderLayout.CENTER);
		left.add(ls, BorderLayout.NORTH);
		left.add(lower, BorderLayout.CENTER);
		left.setPreferredSize(new Dimension(290, 500));
		nativeTab.add(left, BorderLayout.WEST);

		JPanel right = new JPanel(new BorderLayout(4, 8));
		JPanel head = new JPanel();
		head.setLayout(new javax.swing.BoxLayout(head, javax.swing.BoxLayout.Y_AXIS));
		title.setFont(title.getFont().deriveFont(Font.BOLD, 15f));
		JPanel nameRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
		nameRow.add(new JLabel("Name:"));
		nameRow.add(nameField);
		JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
		btnRow.add(saveName);
		btnRow.add(resetName);
		teams.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createTitledBorder("Teams"),
				BorderFactory.createEmptyBorder(0, 4, 2, 4)));
		teams.setVerticalAlignment(javax.swing.SwingConstants.TOP);
		for (javax.swing.JComponent c : new javax.swing.JComponent[] { title, info, nameRow, btnRow, teams }) {
			c.setAlignmentX(LEFT_ALIGNMENT);
			head.add(c);
			head.add(javax.swing.Box.createVerticalStrut(4));
		}
		right.add(head, BorderLayout.NORTH);
		logoBox.setBorder(BorderFactory.createTitledBorder("Logo"));
		right.add(logoBox, BorderLayout.CENTER);
		JLabel note = new JLabel("<html><div style='width:360px'><font color='#666666'>Names are saved in the option file "
				+ "(File &gt; Save). Logos are changed in the game's text archive at once, with a .bak backup; close the "
				+ "game first.</font></div></html>");
		right.add(note, BorderLayout.SOUTH);
		nativeTab.add(right, BorderLayout.CENTER);
		nativeTab.add(status, BorderLayout.SOUTH);

		javax.swing.JTabbedPane tabs = new javax.swing.JTabbedPane();
		tabs.addTab("Native Leagues & Cups (Option File)", nativeTab);
		tabs.addTab("Add / Extra Leagues (PESLab6+)", extraLeaguesPan);
		add(tabs, BorderLayout.CENTER);
		setPreferredSize(new Dimension(780, 560));

		ActionListener save = new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				saveName();
			}
		};
		saveName.addActionListener(save);
		nameField.addActionListener(save);
		resetName.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				resetName();
			}
		});
		show(-1);
	}

	public void refresh() {
		Object[] sel = new Object[lists.length];
		for (int k = 0; k < lists.length; k++) {
			sel[k] = lists[k].getSelectedValue();
		}
		loading = true;
		List<Integer> a = new ArrayList<Integer>(), b = new ArrayList<Integer>(), c = new ArrayList<Integer>();
		for (int i = 0; i < Leagues.total; i++) {
			(i < FIRST_CUP ? a : i < FIRST_OWN_CUP ? b : c).add(Integer.valueOf(i));
		}
		leagues.setListData(a.toArray());
		leagueCups.setListData(b.toArray());
		cups.setListData(c.toArray());
		for (int k = 0; k < lists.length; k++) {
			if (sel[k] != null) {
				lists[k].setSelectedValue(sel[k], true);
			}
		}
		loading = false;
		show(slot);
		extraLeaguesPan.refresh();
	}

	// ------------------------------------------------------------ names

	/**
	 * The name the game takes from the option file, or null when the slot's flag
	 * is off and the game shows its own text (the patch's name).
	 */
	String custom(int n) {
		return of.data == null ? null : Leagues.custom(of, n);
	}

	/** Names of the Team-tab leagues that use this slot (null if none). */
	String teamTab(int n) {
		if (of.data == null || n >= FIRST_CUP) {
			return null;
		}
		StringBuilder b = new StringBuilder();
		try {
			for (LeagueGroups.Group g : LeagueGroups.all(of)) {
				if (g.leagueSlot == n && !g.empty()) {
					String t = LeagueGroups.name(of, g).replaceAll(" - page \\d+$", "");
					if (b.indexOf(t) < 0) {
						b.append(b.length() > 0 ? " / " : "").append(t);
					}
				}
			}
		} catch (RuntimeException e) {
			return null;
		}
		return b.length() > 0 ? b.toString() : null;
	}

	static String defaultName(int n) {
		if (n < FIRST_CUP) {
			return LEAGUE_DEFAULT[n];
		}
		String d = Leagues.def[n - FIRST_CUP];
		return n < 27 ? d + " Cup" : d;
	}

	/** Club groups (Team tab) that use league slot n. */
	private List<LeagueGroups.Group> leagueGroups(int n) {
		List<LeagueGroups.Group> l = new ArrayList<LeagueGroups.Group>();
		if (of.data == null) {
			return l;
		}
		LeagueGroups.Group[] all = LeagueGroups.all(of);
		for (int k = 0; k < all.length; k++) {
			if (!all[k].national && all[k].leagueSlot == n) {
				l.add(all[k]);
			}
		}
		return l;
	}

	private static String range(int a, int b) {
		return a == b ? "team id " + a : "team ids " + a + "-" + b;
	}

	/** Where the teams of slot n come from and how many there are (html). */
	String teams(int n) {
		if (unused(n)) {
			return "None: the game has no German league.";
		}
		if (n < FIRST_CUP) {
			if (n >= 7) {
				return "Master League (leagues A-D): how their teams are chosen is not checked in the game.";
			}
			if (n == 0) {
				return "<b>You choose them in the game: up to 20 teams</b> (checked with The Den). This is the "
						+ "International League of PES 6, a league of your own: the game asks for national teams, clubs "
						+ "or both, and you pick them from the whole team selector. No group of "
						+ "the Team tab is tied to it.";
			}
			List<LeagueGroups.Group> gs = leagueGroups(n);
			if (gs.isEmpty()) {
				return "No club group of PES6.exe uses this league.";
			}
			StringBuilder b = new StringBuilder();
			int total = 0;
			for (LeagueGroups.Group g : gs) {
				int sz = Math.max(0, g.size());
				total += sz;
				b.append(b.length() > 0 ? "<br>" : "").append("&bull; <b>").append(KitsDialog.esc(
						LeagueGroups.name(of, g))).append("</b> (Team tab): ").append(sz).append(" clubs, ")
						.append(g.empty() ? "no slots" : range(g.from + 64, g.to + 64));

				int p = g.exePair();
				if (p >= 0 && !"int2".equals(g.key)) {
					b.append(" (PES6.exe group ").append(ExeLeagues.EXE_NAMES[p]).append(")");
				}
			}
			String head = "<b>" + total + " teams</b>. They are the clubs of:<br>";
			return head + b + "<br>A league has at most 20 teams (one page of the team selector). To change them, "
					+ "move clubs in the Team tab.";
		}
		int l = n - FIRST_CUP;
		if (l == 0) {
			return "The teams you chose for league #0 (the International League, a league of your own).";
		}
		if (l < 7) {
			String c = custom(l);
			int total = 0;
			for (LeagueGroups.Group g : leagueGroups(l)) {
				total += Math.max(0, g.size());
			}
			return "The teams of league #" + l + " (" + KitsDialog.esc(c != null ? c : hint(l)) + "): <b>" + total
					+ " teams</b>.";
		}
		ExeLeagues e = ExeLeagues.read(ExeLeagues.exeOf(of));
		if (n >= 18 && n <= 22 && !e.natOk()) {
			return "National teams of a region of PES6.exe (" + KitsDialog.esc(e.problem != null ? e.problem
					: e.natProblem) + ").";
		}
		switch (n) {
		case 18:
			return "You choose them in the game among all the national teams: " + (e.natLast(4) - e.natFirst(0) + 1)
					+ " in the regions (team ids 0-56) plus the unlocked extra slots 57-63 (checked with The Den).";
		case 19:
			return regionTeams(e, new int[] { 0, 1 }, ExeLeagues.CUP_EXTRA_EUR);
		case 20:
			return regionTeams(e, new int[] { 2 }, -1) + "<br>Extra slots (57-63) never play this cup. "
					+ "Checked in game with The Den: all the teams of the region play.";
		case 21:
			return regionTeams(e, new int[] { 3 }, ExeLeagues.CUP_EXTRA_AME);
		case 22:
			return regionTeams(e, new int[] { 4 }, -1) + "<br>Extra slots (57-63) never play this cup.";
		case 23:
			return "You choose them in the game: the Konami Cup is the cup of your own, and the game asks for "
					+ "national teams, clubs or both.";
		case 24:
			return "Master League: the clubs of Division 2 (the league itself is named by the game's text"
					+ leagueTextNote(0x97 + 1) + ").";
		case 25:
			return "Master League: the clubs of Division 1 (the league itself is named by the game's text"
					+ leagueTextNote(0x97) + ").";
		case 28:
			return "You choose them in the game among all the clubs and national teams (checked with The Den).";
		default:
			return "Master League: European cup (how its teams are chosen is not checked in the game).";
		}
	}

	/** National teams of the given regions plus the cup's extra range (pair 21 or 23; -1 none). */
	private String regionTeams(ExeLeagues e, int[] regions, int extraPair) {
		StringBuilder b = new StringBuilder();
		int total = 0;
		for (int p : regions) {
			int sz = e.natLast(p) - e.natFirst(p) + 1;
			total += sz;
			b.append("&bull; ").append(KitsDialog.esc(ExeLeagues.REGION[p])).append(": ").append(sz)
					.append(" national teams, ").append(range(e.natFirst(p), e.natLast(p))).append("<br>");
		}
		if (extraPair > 0) {
			int f = NationalRegions.first(e, extraPair), t = NationalRegions.last(e, extraPair);
			if (f >= 0 && t >= f) {
				StringBuilder names = new StringBuilder();
				for (int id = f; id <= t; id++) {
					names.append(id > f ? ", " : "").append(KitsDialog.esc(TeamNames.national(of, id)));
				}
				total += t - f + 1;
				b.append("&bull; Extra: ").append(t - f + 1).append(" (").append(names).append(", ").append(range(f, t))
						.append("), if unlocked in the game<br>");
			} else {
				b.append("&bull; Extra slots: none<br>");
			}
		}
		return "<b>" + total + " national teams</b> can play it:<br>" + b
				+ "To change them: Team tab, right click on a national team.";
	}

	/** ", \"text\"" for string 0x6600nn of the patch, or "" if it cannot be read. */
	private String leagueTextNote(int nn) {
		try {
			java.util.Map<Integer, String> t = GameStrings.table(PatchConfig.get(of).texts().file(),
					PatchConfig.afs2fsRoots(PatchConfig.get(of).gameDir()), 0x66);
			String v = t.get(Integer.valueOf(nn));
			return v == null ? "" : ", \"" + KitsDialog.esc(v) + "\"";
		} catch (Exception e) {
			return "";
		}
	}

	/** Slots the game never shows: the German league (#3) and its cup (#14). */
	static boolean unused(int n) {
		return n == 3 || n == FIRST_CUP + 3;
	}

	/** What the game probably shows when the slot has no name of its own. */
	String hint(int n) {
		String g = of.data == null ? null : GameStrings.leagueText(of, n);
		if (g != null) {
			return g; // what the game really shows (the patch's text)
		}
		if (n < FIRST_CUP) {
			String tt = teamTab(n);
			return tt != null ? tt : defaultName(n);
		}
		if (n < FIRST_CUP + 7) {
			int l = n - FIRST_CUP;
			String c = custom(l);
			return "Cup of " + (c != null ? c : hint(l));
		}
		return defaultName(n);
	}

	/** Where the competition is played (checked in game with The Den, slots 18-23 and 28). */
	static String where(int n) {
		if (unused(n)) {
			return "not used. PES 6 has no German league: PES6.exe still knows it, with a name and logos, "
					+ "but no menu offers it";
		}
		if (n < FIRST_CUP) {
			return n < 7 ? "League mode" : "Master League (leagues A-D)";
		}
		if (n < FIRST_CUP + 7) {
			return "League mode, the cup of league #" + (n - FIRST_CUP);
		}
		if (n <= 23 || n == 28) {
			return "Cup menu";
		}
		return n == 24 ? "Master League, Division 2 cup" : n == 25 ? "Master League, Division 1 cup"
				: "Master League, European cup";
	}

	private void show(int n) {
		slot = n;
		logoBox.removeAll();
		boolean ok = n >= 0;
		nameField.setEnabled(ok);
		saveName.setEnabled(ok);
		resetName.setEnabled(ok);
		if (!ok) {
			teams.setText("<html>Choose a league or a cup to see where its teams come from.</html>");
			title.setText("Leagues and cups");
			info.setText("Choose a league or a cup to change its name and logo.");
			nameField.setText("");
			logoBox.revalidate();
			logoBox.repaint();
			return;
		}
		String c = custom(n);
		String tt = teamTab(n);
		title.setText("#" + n + "  " + (c != null ? c : hint(n)));
		StringBuilder i = new StringBuilder("<html><div style='width:380px'>").append(n < FIRST_CUP ? "League" : "Cup").append(" slot #")
				.append(n).append(" (in the original game: ").append(KitsDialog.esc(defaultName(n))).append(")");
		i.append("<br>In the game: ").append(where(n));
		teams.setText("<html><div style='width:350px'>" + teams(n) + "</div></html>");
		String gt = GameStrings.leagueText(of, n);
		i.append("<br>").append(c != null ? "The game shows the name written here."
				: gt != null ? "Not set in the option file: the game shows its own text, \"" + KitsDialog.esc(gt)
						+ "\" (" + KitsDialog.esc(PatchConfig.get(of).texts().file().getName()) + ")."
						: "Not set in the option file: the game shows the patch's own name.");
		info.setText(i.append("</div></html>").toString());
		nameField.setText(c != null ? c : hint(n));
		resetName.setEnabled(c != null);
		// logos
		GameTexts tx = PatchConfig.get(of).texts();
		if (LOGO[n] == null) {
			logoBox.add(new JLabel("The editor does not know a logo for this " + (n < FIRST_CUP ? "league." : "cup.")));
		} else if (!tx.ok()) {
			logoBox.add(new JLabel("<html>Logos not found: " + KitsDialog.esc(tx.error())
					+ ".<br>Check Tools &gt; Folders of this patch.</html>"));
		} else {
			List<String> names = new ArrayList<String>();
			for (String s : new String[] { "emb_" + LOGO[n] + "_4040", "emb_" + LOGO[n] + "_8080" }) {
				if (tx.has(s)) {
					names.add(s);
				}
			}
			if (names.isEmpty()) {
				logoBox.add(new JLabel("This patch has no logo for it (" + "emb_" + LOGO[n] + ")."));
			} else {
				logoBox.add(logo(names, tx));
				JLabel where = new JLabel("<html><div style='width:220px'>" + KitsDialog.esc(String.join(", ", names))
						+ "<br>in " + KitsDialog.esc(tx.file().getName()) + "</div></html>");
				logoBox.add(where);
			}
		}
		logoBox.revalidate();
		logoBox.repaint();
	}

	private void saveName() {
		if (slot < 0) {
			return;
		}
		String t = nameField.getText().trim();
		if (t.length() == 0) {
			resetName();
			return;
		}
		try {
			if (t.getBytes("UTF-8").length > Leagues.maxLen) {
				JOptionPane.showMessageDialog(this, "The name is too long (at most " + Leagues.maxLen + " bytes).",
						"League name", JOptionPane.WARNING_MESSAGE);
				return;
			}
		} catch (java.io.UnsupportedEncodingException e) {
			return;
		}
		Leagues.set(of, slot, t);
		status.setText("\"" + t + "\" saved in slot #" + slot + ". Remember File > Save.");
		repaintLists();
		show(slot);
	}

	/**
	 * Turns the slot's flag off so the game shows its own name again; leagues get
	 * the clean game's text back (as in a new option file), cups are emptied.
	 */
	private void resetName() {
		if (slot < 0) {
			return;
		}
		// like the game's own reset (VA 0x861690): its text in the slot, flag off
		String gt = GameStrings.leagueText(of, slot);
		Leagues.setBoth(of, slot, gt != null ? gt : slot < FIRST_CUP ? LEAGUE_DEFAULT[slot] : "", false);
		status.setText("Slot #" + slot + ": the game will show the patch's own name. Remember File > Save.");
		repaintLists();
		show(slot);
	}

	private void repaintLists() {
		for (JList l : lists) {
			l.repaint();
		}
		if (teamPan != null) {
			teamPan.refreshKeepSelection();
		}
	}

	// ------------------------------------------------------------ logos

	private JPanel logo(final List<String> names, final GameTexts tx) {
		JPanel b = new JPanel(new BorderLayout(2, 2));
		final BufferedImage img = tx.image(names.get(names.size() - 1));
		JPanel pic = new JPanel() {
			private static final long serialVersionUID = 1L;

			protected void paintComponent(Graphics g) {
				super.paintComponent(g);
				for (int y = 0; y < getHeight(); y += 8) {
					for (int x = 0; x < getWidth(); x += 8) {
						g.setColor(((x + y) / 8) % 2 == 0 ? new Color(210, 210, 210) : new Color(240, 240, 240));
						g.fillRect(x, y, 8, 8);
					}
				}
				if (img != null) {
					double k = Math.min((getWidth() - 4) / (double) img.getWidth(), (getHeight() - 4)
							/ (double) img.getHeight());
					int w = (int) (img.getWidth() * k), h = (int) (img.getHeight() * k);
					g.drawImage(img, (getWidth() - w) / 2, (getHeight() - h) / 2, w, h, null);
				}
			}
		};
		pic.setPreferredSize(new Dimension(160, 160));
		JButton change = new JButton("Change image...");
		change.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				changeLogo(names);
			}
		});
		JButton export = new JButton("Save PNG...");
		export.setEnabled(img != null);
		export.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				exportLogo(img);
			}
		});
		JPanel bt = new JPanel(new GridLayout(0, 1, 2, 2));
		bt.add(change);
		bt.add(export);
		b.add(pic, BorderLayout.CENTER);
		b.add(bt, BorderLayout.SOUTH);
		return b;
	}

	private void changeLogo(List<String> names) {
		JFileChooser ch = new JFileChooser(TeamTransfer.loadDirPref("lastDir.leaguePng", "lastDir.teamPng"));
		ch.setDialogTitle("Logo for " + title.getText() + " (PNG with transparency)");
		ch.setFileFilter(new FileNameExtensionFilter("Images (PNG, JPG, GIF, BMP)", "png", "jpg", "jpeg", "gif", "bmp"));
		if (ch.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		TeamTransfer.saveDirPref("lastDir.leaguePng", ch.getSelectedFile().getParentFile());
		try {
			BufferedImage src = ImageIO.read(ch.getSelectedFile());
			if (src == null) {
				throw new Exception("is not an image");
			}
			src = ImageTools.askBackground(this, src, "Change logo");
			if (src == null) {
				return;
			}
			if (JOptionPane.showConfirmDialog(this, "The logo will be changed in the game files ("
					+ PatchConfig.get(of).texts().file().getName() + ").\nClose PES 6 before continuing."
					+ "\nA .bak backup is saved the first time. Continue?", "Change logo",
					JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) {
				return;
			}
			String rep = PatchConfig.get(of).texts().replace(names, src);
			PatchConfig.get(of).reloadTexts();
			show(slot);
			JOptionPane.showMessageDialog(this, "Logo changed in:\n" + rep, "Change logo",
					JOptionPane.INFORMATION_MESSAGE);
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(this, "Could not change the logo:\n" + ex.getMessage()
					+ "\n(Is the game running?)", "Change logo", JOptionPane.ERROR_MESSAGE);
		}
	}

	private void exportLogo(BufferedImage img) {
		JFileChooser ch = new JFileChooser(lastDir);
		ch.setSelectedFile(new File(ch.getCurrentDirectory(), TeamTransfer.ascii(title.getText()).replaceAll(
				"[\\\\/:*?\"<>|]", "_") + ".png"));
		if (ch.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		lastDir = ch.getSelectedFile().getParentFile();
		try {
			File f = ch.getSelectedFile();
			if (!f.getName().toLowerCase().endsWith(".png")) {
				f = new File(f.getParentFile(), f.getName() + ".png");
			}
			ImageIO.write(img, "png", f);
			status.setText("Logo saved: " + f.getPath());
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(this, "Could not save:\n" + ex.getMessage());
		}
	}
}
