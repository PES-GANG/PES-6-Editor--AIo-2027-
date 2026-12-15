/*
 * Copyright 2008-9 Compulsion
 * <pes_compulsion@yahoo.co.uk>
 * <http://www.purplehaze.eclipse.co.uk/>
 * <http://uk.geocities.com/pes_compulsion/>
 *
 * This file is part of PES Editor.
 *
 * PES Editor is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * PES Editor is distributed in the hope that it will be useful, * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with PES Editor.  If not, see <http://www.gnu.org/licenses/>.
 */
package editor;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Image;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.io.File;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JColorChooser;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;

public class TeamPanel extends JPanel implements ActionListener,
		ListSelectionListener, MouseListener {
	OptionFile of;

	OptionFile of2;

	JList list;

	JTextField editor;

	JTextField abvEditor;

	TransferPanel tran;

	/** Squad + tactics window opened with a right click on the list. */
	TeamSquadDialog squadDia;

	/** League / "combinado" of the selected team and the patch folder. */
	private final JLabel groupLabel = new JLabel(" ");

	private final JLabel patchLabel = new JLabel(" ");

	String[] team = new String[Clubs.total];

	String[] abv = new String[Clubs.total];

	JButton badgeButton;

	JButton backButton;

	JComboBox stadiumBox;

	JButton kitsBut;

	JPanel panel3;

	EmblemChooserDialog flagChooser;

	LogoChooserDialog logoChooser;

	LogoPanel imagePan;

	EmblemPanel flagPan;

	private boolean ok = false;

	private GlobalPanel globalPanel;

	private BackChooserDialog backChooser;

	private JButton colour1But;

	private JButton colour2But;

	private KitImportDialog kitImpDia;

	private DefaultIcon defaultIcon = new DefaultIcon();

	public TeamPanel(OptionFile opf, TransferPanel tr, EmblemChooserDialog fc,
			OptionFile opf2, LogoPanel ip, GlobalPanel gp, KitImportDialog kd,
			LogoChooserDialog lc) {
		super(new BorderLayout());
		of = opf;
		of2 = opf2;
		tran = tr;
		flagChooser = fc;
		logoChooser = lc;
		imagePan = ip;
		kitImpDia = kd;
		globalPanel = gp;
		
		backChooser = new BackChooserDialog(null);
		
		PESUtils.javaUI();
		
		backButton = new JButton(new ImageIcon(Emblems
				.get16(of, -1, false, false)));
		backButton.setBackground(new Color(204, 204, 204));
		backButton.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				int t = selectedTeam();
				if (t != -1) {
					byte f = backChooser.getBack(getEmblemImage(), Clubs.getRed(of, t), Clubs.getGreen(of, t),
							Clubs.getBlue(of, t));
					if (f != 99) {
						Clubs.setBack(of, t, f);
						backButton.setIcon(backChooser.flagButton[f].getIcon());
					}
				}
			}
		});

		colour1But = new JButton();
		colour1But.setPreferredSize(new Dimension(20, 20));
		colour1But.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				int t = selectedTeam();
				if (t != -1) {
					Color newColor = JColorChooser.showDialog(null,
							"BG Colour 1", Clubs.getColor(of, t, false));
					if (newColor != null) {
						Clubs.setColor(of, t, false, newColor);
						colour1But.setBackground(newColor);
						updateBackBut();
					}
				}
			}
		});

		colour2But = new JButton();
		colour2But.setPreferredSize(new Dimension(20, 20));
		colour2But.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				int t = selectedTeam();
				if (t != -1) {
					Color newColor = JColorChooser.showDialog(null,
							"BG Colour 2", Clubs.getColor(of, t, true));
					if (newColor != null) {
						Clubs.setColor(of, t, true, newColor);
						colour2But.setBackground(newColor);
						updateBackBut();
					}
				}
			}
		});
		
		badgeButton = new JButton(new ImageIcon(Emblems.get16(of, -1, false,
				false)));
		badgeButton.setBackground(new Color(204, 204, 204));
		badgeButton.addMouseListener(this);
		badgeButton
				.setToolTipText("Left click to change, right click to default");
		badgeButton.setAlignmentX(CENTER_ALIGNMENT);
		
		PESUtils.systemUI();

		JButton copyBut = new JButton(new CopySwapIcon(false));
		copyBut.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				int t = selectedTeam();
				if (t != -1) {
					Clubs.setColor(of, t, true, Clubs.getColor(of, t, false));
					colour2But.setBackground(colour1But.getBackground());
					updateBackBut();
				}
			}
		});
		JButton swapBut = new JButton(new CopySwapIcon(true));
		swapBut.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				int t = selectedTeam();
				if (t != -1) {
					
					Color col = Clubs.getColor(of, t, false);
					Clubs.setColor(of, t, false, Clubs.getColor(of, t, true));
					Clubs.setColor(of, t, true, col);
					colour1But.setBackground(Clubs.getColor(of, t, false));
					colour2But.setBackground(Clubs.getColor(of, t, true));

					updateBackBut();
				}
			}
		});

		
		stadiumBox = new JComboBox();
		stadiumBox.setAlignmentX(CENTER_ALIGNMENT);
		stadiumBox.setPreferredSize(new Dimension(375, 25));
		stadiumBox.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				int s = stadiumBox.getSelectedIndex();
				int t = selectedTeam();
				if (e.getActionCommand() == "y" && s != -1 && t != -1) {
					Clubs.setStadium(of, t, s);
				}
			}
		});
		
		list = new JList() {
			public String getToolTipText(java.awt.event.MouseEvent e) {
				int row = locationToIndex(e.getPoint());
				java.awt.Rectangle r = row >= 0 ? getCellBounds(row, row) : null;
				String base = super.getToolTipText(e);
				int i = teamAt(row);
				if (r != null && r.contains(e.getPoint()) && ok && groupAt(row) != null) {
					return "Click to edit the name and logos of " + groupNames.get(groupAt(row));
				}
				if (r != null && r.contains(e.getPoint()) && ok && i >= 0) {
					String g = PatchConfig.get(of).group(of, i);
					String t = (g.length() > 0 ? g + " - " : "")
							+ "drag above/below a club to move position, onto a club to swap, or onto a league title to change league; right click: more options";
					return base == null ? t : t + " | " + base;
				}
				return base;
			}
		};
		javax.swing.ToolTipManager.sharedInstance().registerComponent(list);
		// drag a club between clubs to move its position, onto a club to swap, or onto a league title to change league
		list.setDragEnabled(true);
		list.setDropMode(javax.swing.DropMode.ON_OR_INSERT);
		list.setTransferHandler(new javax.swing.TransferHandler() {
			public int getSourceActions(javax.swing.JComponent c) {
				return MOVE;
			}

			protected java.awt.datatransfer.Transferable createTransferable(javax.swing.JComponent c) {
				int t = selectedTeam();
				if (t < 0 || t >= Clubs.total) {
					return null;
				}
				return new java.awt.datatransfer.StringSelection(dragTag() + t);
			}

			public boolean canImport(javax.swing.TransferHandler.TransferSupport sup) {
				if (!sup.isDrop() || !sup.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.stringFlavor)) {
					return false;
				}
				JList.DropLocation dl = (JList.DropLocation) sup.getDropLocation();
				if (dl.isInsert()) {
					InsertTarget it = insertTarget(dl.getIndex());
					if (it == null) {
						return false;
					}
					int a = selectedTeam();
					if (a >= 0 && a < Clubs.total && it.group.contains(a)) {
						int posA = a - it.group.from;
						if (it.pos == posA || it.pos == posA + 1) {
							return false;
						}
					}
					return true;
				}
				int t = teamAt(dl.getIndex());
				LeagueGroups.Group g = groupAt(dl.getIndex());
				return (t >= 0 && t < Clubs.total) || (g != null && !g.national);
			}

			public boolean importData(javax.swing.TransferHandler.TransferSupport sup) {
				if (!canImport(sup)) {
					return false;
				}
				try {
					String v = (String) sup.getTransferable().getTransferData(
							java.awt.datatransfer.DataFlavor.stringFlavor);
					if (v == null || !v.startsWith(dragTag())) {
						return false; // from another window / option file
					}
					final int a = Integer.parseInt(v.substring(dragTag().length()));
					JList.DropLocation dl = (JList.DropLocation) sup.getDropLocation();
					if (dl.isInsert()) {
						final InsertTarget it = insertTarget(dl.getIndex());
						if (it == null) {
							return false;
						}
						final LeagueGroups.Group src = LeagueGroups.of(of, a);
						if (src != null && src.key.equals(it.group.key)) {
							int posA = a - src.from;
							if (it.pos == posA || it.pos == posA + 1) {
								return false;
							}
							final int dest = it.pos < posA ? src.from + it.pos : src.from + it.pos - 1;
							javax.swing.SwingUtilities.invokeLater(new Runnable() {
								public void run() {
									askReorder(a, dest, src);
								}
							});
							return true;
						}
						javax.swing.SwingUtilities.invokeLater(new Runnable() {
							public void run() {
								askLeagueMove(a, it.group, it.pos);
							}
						});
						return true;
					}
					final int dropRow = dl.getIndex();
					final LeagueGroups.Group dropGroup = groupAt(dropRow);
					if (dropGroup != null) {
						javax.swing.SwingUtilities.invokeLater(new Runnable() {
							public void run() {
								askLeagueMove(a, dropGroup);
							}
						});
						return true;
					}
					final int b = teamAt(dropRow);
					if (a == b) {
						return false;
					}
					javax.swing.SwingUtilities.invokeLater(new Runnable() {
						public void run() {
							askSwap(a, b);
						}
					});
					return true;
				} catch (Exception ex) {
					return false;
				}
			}
		});
		list.setCellRenderer(new javax.swing.DefaultListCellRenderer() {
			public java.awt.Component getListCellRendererComponent(JList l, Object v, int idx, boolean sel,
					boolean foc) {
				if (v instanceof LeagueGroups.Group) {
					String n = groupNames.get(v);
					LeagueGroups.Group gv = (LeagueGroups.Group) v;
					String cnt = "";
					if (!gv.hidden()) {
						// one menu page of the game's team selector holds 20 teams
						int sz = Math.max(0, gv.size());
						cnt = "   (" + sz + "/" + gv.capacity() + (sz >= gv.capacity() ? ", full)" : ")");
					}
					JLabel c = (JLabel) super.getListCellRendererComponent(l, " " + (n == null ? "" : n) + cnt, idx,
							sel, foc);
					c.setFont(c.getFont().deriveFont(java.awt.Font.BOLD));
					if (!sel) {
						c.setBackground(new Color(0x2E, 0x4A, 0x7A));
						c.setForeground(Color.WHITE);
					}
					return c;
				}
				if (v instanceof ExtraLeagueRow) {
					ExtraLeagueRow el = (ExtraLeagueRow) v;
					String label = " " + el.league.name + "  [Extra]   (" + el.league.teamIds.size()
							+ "/" + PesLab6Project.MAX_TEAMS_PER_LEAGUE + ")";
					JLabel c = (JLabel) super.getListCellRendererComponent(l, label, idx, sel, foc);
					c.setFont(c.getFont().deriveFont(java.awt.Font.BOLD));
					if (!sel) {
						c.setBackground(new Color(0x4A, 0x2E, 0x7A));
						c.setForeground(Color.WHITE);
					}
					return c;
				}
				if (v instanceof ExtraTeamRow) {
					ExtraTeamRow et = (ExtraTeamRow) v;
					String name = et.project.resolveTeamName(of, et.teamId, et.extTeam);
					String tag = et.extTeam != null ? ("  [" + et.teamId + "]") : ("  [Native " + et.teamId + "]");
					return super.getListCellRendererComponent(l, "     " + name + tag, idx, sel, foc);
				}
				int t = v instanceof Integer ? ((Integer) v).intValue() : -1;
				String txt = t >= 0 && t < listText.length && listText[t] != null ? listText[t] : String.valueOf(v);
				return super.getListCellRendererComponent(l, "     " + txt, idx, sel, foc);
			}
		});
		list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		list.setLayoutOrientation(JList.VERTICAL);
		list.setVisibleRowCount(11);
		list.addListSelectionListener(this);
		list.addMouseListener(this);
		editor = new JTextField(14);
		editor.setToolTipText("Enter new name and press Return or click Save");
		abvEditor = new JTextField(4);
		abvEditor.setToolTipText("Enter new 3-letter short name and press Return or click Save");
		editor.addActionListener(this);
		abvEditor.addActionListener(this);
		JButton saveNameBut = new JButton("Save");
		saveNameBut.setToolTipText("Apply the new club name and short name");
		saveNameBut.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				applyTeamNames(true);
			}
		});
		JButton saveAbvBut = new JButton("Save");
		saveAbvBut.setToolTipText("Apply the new 3-letter short name and club name");
		saveAbvBut.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				applyTeamNames(false);
			}
		});
		JPanel flagPanel = new JPanel();
		JPanel stadiumPanel = new JPanel();
		JPanel panel = new JPanel();
		JPanel panel2 = new JPanel();
		panel3 = new JPanel();
		panel3.setLayout(new BoxLayout(panel3, BoxLayout.Y_AXIS));
		stadiumPanel.add(stadiumBox);
		panel.add(editor);
		panel.add(saveNameBut);
		panel2.add(abvEditor);
		panel2.add(saveAbvBut);
		panel3.add(panel);
		panel3.add(panel2);
		JLabel badgeLab = new JLabel("Emblem");
		badgeLab.setAlignmentX(CENTER_ALIGNMENT);
		panel3.add(badgeLab);
		panel3.add(badgeButton);
		JButton pngBut = new JButton("Load emblem (PNG)...");
		pngBut.setAlignmentX(CENTER_ALIGNMENT);
		pngBut.setToolTipText("Sets an image as the emblem of this club (stored in the option file)");
		pngBut.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				loadEmblemPng();
			}
		});
		panel3.add(pngBut);
		JLabel flagLab = new JLabel("Flag");
		flagLab.setAlignmentX(CENTER_ALIGNMENT);

		JPanel bgColPan = new JPanel(new BorderLayout());
		JPanel colPan = new JPanel(new GridLayout(0, 1));
		colPan.add(colour1But);
		colPan.add(colour2But);
		bgColPan.add(copyBut, BorderLayout.WEST);
		bgColPan.add(colPan, BorderLayout.CENTER);
		bgColPan.add(swapBut, BorderLayout.EAST);

		JPanel backPanel = new JPanel(new BorderLayout());
		backPanel.add(bgColPan, BorderLayout.NORTH);
		backPanel.add(backButton, BorderLayout.SOUTH);
		flagPanel.add(backPanel);

		panel3.add(Box.createRigidArea(new Dimension(0, 10)));

		panel3.add(flagLab);
		panel3.add(flagPanel);
		panel3.add(Box.createRigidArea(new Dimension(0, 30)));
		JLabel stadLab = new JLabel("Stadium");
		stadLab.setAlignmentX(CENTER_ALIGNMENT);
		panel3.add(stadLab);
		panel3.add(stadiumPanel);
		kitsBut = new JButton("Kits...");
		kitsBut.setAlignmentX(CENTER_ALIGNMENT);
		kitsBut.setToolTipText("Kitserver kits (GDB\\uni) of this team: in-game preview, "
				+ "choose another folder and import kits from other patches");
		kitsBut.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				int t = selectedTeam();
				if (t >= 0) {
					KitsDialog.open(TeamPanel.this, of, t, teamTitle(t).trim());
				}
			}
		});
		JPanel kitsPanel = new JPanel();
		kitsPanel.add(kitsBut);
		panel3.add(kitsPanel);

		JPanel bPanel = new JPanel();
		panel3.add(bPanel);

		JScrollPane scroll = new JScrollPane(
				JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
				JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		scroll.setViewportView(list);
		add(scroll, BorderLayout.WEST);
		groupLabel.setFont(groupLabel.getFont().deriveFont(java.awt.Font.BOLD, 13f));
		groupLabel.setHorizontalAlignment(JLabel.CENTER);
		patchLabel.setFont(patchLabel.getFont().deriveFont(java.awt.Font.PLAIN, 10f));
		patchLabel.setHorizontalAlignment(JLabel.CENTER);
		JPanel info = new JPanel(new GridLayout(0, 1));
		info.add(groupLabel);
		info.add(patchLabel);
		leaguePan = new LeagueEditPanel(of, this);
		nationalPan = new NationalEditPanel(of, this);
		extraPan = new ExtraTeamEditPanel(of, this);
		cards.add(panel3, "team");
		cards.add(nationalPan, "national");
		cards.add(leaguePan, "league");
		cards.add(extraPan, "extra");
		JPanel empty = new JPanel(new BorderLayout());
		JLabel hint = new JLabel("<html><center>Choose a team, or a league title to change its name and logos."
				+ "<br>Right click on a team: squad and tactics, export and import.</center></html>",
				JLabel.CENTER);
		empty.add(hint, BorderLayout.CENTER);
		cards.add(empty, "empty");
		JPanel centre = new JPanel(new BorderLayout());
		centre.add(info, BorderLayout.NORTH);
		centre.add(cards, BorderLayout.CENTER);
		add(centre, BorderLayout.CENTER);
	}

	private final java.awt.CardLayout cardLayout = new java.awt.CardLayout();

	private final JPanel cards = new JPanel(cardLayout);

	private LeagueEditPanel leaguePan;

	private NationalEditPanel nationalPan;

	private ExtraTeamEditPanel extraPan;

	Runnable onExtraProjectChanged;

	static final class ExtraLeagueRow {
		final PesLab6Project project;
		final PesLab6Project.League league;

		ExtraLeagueRow(PesLab6Project p, PesLab6Project.League l) {
			this.project = p;
			this.league = l;
		}
	}

	static final class ExtraTeamRow {
		final PesLab6Project project;
		final PesLab6Project.League league;
		final int teamId;
		final PesLab6Project.ExternalTeam extTeam;

		ExtraTeamRow(PesLab6Project p, PesLab6Project.League l, int id, PesLab6Project.ExternalTeam ext) {
			this.project = p;
			this.league = l;
			this.teamId = id;
			this.extTeam = ext;
		}
	}

	private void showCard(String name) {
		cardLayout.show(cards, name);
	}

	/** Updates the league and patch labels for the selected team. */
	void updateInfo() {
		int i = selectedTeam();
		PatchConfig pc = PatchConfig.get(of);
		LeagueGroups.Group grp = groupAt(list.getSelectedIndex());
		if (grp != null) {
			groupLabel.setText(" ");
		} else if (i >= 0) {
			String g = pc.group(of, i);
			groupLabel.setText(g.length() > 0 ? "League / group: " + g : " ");
		} else {
			groupLabel.setText(" ");
		}
		patchLabel.setText("Patch: " + pc.label());
	}

	public void refresh() {
		stadiumBox.setActionCommand("n");
		stadiumBox.removeAllItems();
		for (int s = 0; s < Stadia.total; s++) {
			stadiumBox.addItem(Stadia.get(of, s));
		}

		stadiumBox.setSelectedIndex(-1);
		stadiumBox.setActionCommand("y");
		backButton.setIcon(new ImageIcon(Emblems.get16(of, -1, false, false)));
		badgeButton.setIcon(new ImageIcon(Emblems.get16(of, -1, false, false)));
		team = Clubs.getNames(of);
		for (int t = 0; t < Clubs.total; t++) {
			listText[t] = Clubs.getAbv(of, t) + "     " + team[t];
		}
		globalPanel.updateTeamBox(team);
		ExeLeagues exe = ExeLeagues.read(ExeLeagues.exeOf(of));
		for (int n = 0; n < 64; n++) {
			listText[n + Clubs.total] = TeamNames.national(of, n);
			if (n >= 57 && exe.natOk()) {
				// extra slots: which selector page and which regional cup take them
				listText[n + Clubs.total] += "     (" + NationalRegions.extraInfo(exe, n) + ")";
			}
		}
		rows.clear();
		groupNames.clear();
		LeagueGroups.Group[] groups = LeagueGroups.all(of);
		for (int g = 0; g < groups.length; g++) {
			LeagueGroups.Group gr = groups[g];
			rows.add(gr);
			groupNames.put(gr, LeagueGroups.name(of, gr));
			for (int t = gr.from; t <= gr.to; t++) {
				rows.add(Integer.valueOf(t));
			}
		}
		appendExtraLeaguesToRows();
		ok = false;
		list.setListData(rows.toArray());
		showCard("empty");
		ok = true;
		updateInfo();

	}

	/** Appends PESLab6 extra leagues (uid >= 8) and their teams to the Team list so they can be edited directly here. */
	private void appendExtraLeaguesToRows() {
		if (!Editor.PESLAB6_ENABLED || of == null || of.fileName == null) {
			return;
		}
		File exe = ExeLeagues.exeOf(of);
		if (exe == null || exe.getParentFile() == null) {
			return;
		}
		File dataDir = PesLab6Project.dataDirOf(exe.getParentFile());
		if (dataDir == null || !new File(dataDir, "editor_project.ini").isFile()) {
			return;
		}
		try {
			PesLab6Project proj = PesLab6Project.load(dataDir, of);
			for (int i = 0; i < proj.leagues.size(); i++) {
				PesLab6Project.League lg = proj.leagues.get(i);
				if (lg.original && lg.uid < 8) {
					continue;
				}
				rows.add(new ExtraLeagueRow(proj, lg));
				for (int k = 0; k < lg.teamIds.size(); k++) {
					int tid = lg.teamIds.get(k).intValue();
					PesLab6Project.ExternalTeam ext = proj.findExternalTeamById(tid);
					rows.add(new ExtraTeamRow(proj, lg, tid, ext));
				}
			}
		} catch (Exception ignored) {
		}
	}

	/** Applies the edited club name and/or 3-letter short name and stays on the club. */
	private void applyTeamNames(boolean fromName) {
		int t = selectedTeam();
		if (t < 0 || t >= Clubs.total) {
			return;
		}
		String name = editor.getText();
		String abvText = abvEditor.getText().trim().toUpperCase();
		boolean nameOk = name.length() > 0 && name.length() <= 48;
		boolean abvOk = abvText.length() == 3;
		if (fromName && !nameOk) {
			javax.swing.JOptionPane.showMessageDialog(this, "Club name must be 1 to 48 characters.",
					"Club name", javax.swing.JOptionPane.WARNING_MESSAGE);
			return;
		}
		if (!fromName && !abvOk) {
			javax.swing.JOptionPane.showMessageDialog(this, "Short name (acronym) must be exactly 3 characters.",
					"Short name", javax.swing.JOptionPane.WARNING_MESSAGE);
			return;
		}
		boolean changed = false;
		if (nameOk && !name.equals(Clubs.getName(of, t))) {
			Clubs.setName(of, t, name);
			changed = true;
		}
		if (abvOk && !abvText.equals(Clubs.getAbv(of, t))) {
			Clubs.setAbv(of, t, abvText);
			changed = true;
		}
		if (changed) {
			refresh();
			tran.refresh();
			selectTeam(t);
		}
	}

	public void actionPerformed(ActionEvent evt) {
		if (evt.getSource() == editor) {
			String text = editor.getText();
			if (text.length() <= 48 && text.length() > 0) {
				int t = selectedTeam();
				Clubs.setName(of, t, text);
				refresh();
				tran.refresh();
				int nt = nextTeam(t);
				if (nt >= 0 && nt < Clubs.total) {
					selectTeam(nt);
					editor.requestFocusInWindow();
					editor.selectAll();
				}

			}
		} else {
			String text = abvEditor.getText();
			if (text.length() == 3) {
				text = text.toUpperCase();
				int t = selectedTeam();
				Clubs.setAbv(of, t, text);
				refresh();
				tran.refresh();
				int nt = nextTeam(t);
				if (nt >= 0 && nt < Clubs.total) {
					selectTeam(nt);
					abvEditor.requestFocusInWindow();
					abvEditor.selectAll();
				}

			}
		}
	}

	public void valueChanged(ListSelectionEvent e) {
		if (ok && e.getValueIsAdjusting() == false) {
			int selRow = list.getSelectedIndex();
			Object selObj = (selRow >= 0 && selRow < rows.size()) ? rows.get(selRow) : null;
			if (selObj instanceof ExtraLeagueRow) {
				ExtraLeagueRow el = (ExtraLeagueRow) selObj;
				groupLabel.setText(el.league.name + " (Extra League)");
				extraPan.showLeague(el.project, el.league);
				showCard("extra");
				return;
			}
			if (selObj instanceof ExtraTeamRow) {
				ExtraTeamRow et = (ExtraTeamRow) selObj;
				groupLabel.setText(et.league.name + " (Extra League)");
				extraPan.showTeam(et.project, et.league, et.teamId, et.extTeam);
				showCard("extra");
				return;
			}
			int i = selectedTeam();
			updateInfo();
			LeagueGroups.Group grp = groupAt(list.getSelectedIndex());
			if (grp != null && grp.hidden()) {
				showCard("empty");
				return;
			}
			if (grp != null) {
				leaguePan.show(grp);
				showCard("league");
				return;
			}
			if (i >= Clubs.total) {
				nationalPan.showTeam(i - Clubs.total);
				showCard("national");
				return;
			}
			showCard(i >= 0 && i < Clubs.total ? "team" : "empty");
			if (i >= 0 && i < Clubs.total) {

				int f = Clubs.getEmblem(of, i);
				if (f >= Clubs.firstFlag && f < Clubs.firstFlag + 150) {
					f = f - Clubs.firstFlag;
					badgeButton.setIcon(new ImageIcon(Emblems.getImage(of, f)));
				} else {
					java.awt.image.BufferedImage game = PatchConfig.get(of).emblem(f);
					if (game != null) {
						badgeButton.setIcon(new ImageIcon(game));
					} else if (f == i + Clubs.firstDefEmblem) {
						badgeButton.setIcon(defaultIcon);
					} else {
						badgeButton.setIcon(new ImageIcon(Emblems.get16(of, -1,
								false, false)));
					}
				}

				colour1But.setBackground(Clubs.getColor(of, i, false));
				colour2But.setBackground(Clubs.getColor(of, i, true));

				updateBackBut();

				stadiumBox.setActionCommand("n");
				stadiumBox.setSelectedIndex(Clubs.getStadium(of, i));
				stadiumBox.setActionCommand("y");
				editor.setText(team[i]);

				abvEditor.setText(Clubs.getAbv(of, i));

			} else {
				editor.setText("");
				abvEditor.setText("");
				stadiumBox.setActionCommand("n");
				stadiumBox.setSelectedIndex(-1);
				stadiumBox.setActionCommand("y");
				badgeButton.setIcon(new ImageIcon(Emblems.get16(of, -1, false,
						false)));
			}
		}
	}

	public int getInt(byte[] b) {
		int i = 0;
		if (b.length == 2) {
			i = (of.toInt(b[1]) << 8) | (of.toInt(b[0]) & 0xFF);
		}
		return i;
	}

	public void mousePressed(MouseEvent e) {}

	public void mouseReleased(MouseEvent e) {
		if (e.getSource() == list && (e.isPopupTrigger() || e.getButton() == MouseEvent.BUTTON3)) {
			final int row = list.locationToIndex(e.getPoint());
			java.awt.Rectangle r = (row >= 0) ? list.getCellBounds(row, row) : null;
			if (r == null || !r.contains(e.getPoint())) {
				return;
			}
			list.setSelectedIndex(row);
			final Object rowObj = (row >= 0 && row < rows.size()) ? rows.get(row) : null;
			if (rowObj instanceof ExtraTeamRow) {
				showExtraTeamPopup((ExtraTeamRow) rowObj, e.getX(), e.getY());
				return;
			}
			if (rowObj instanceof ExtraLeagueRow) {
				showExtraLeaguePopup((ExtraLeagueRow) rowObj, e.getX(), e.getY());
				return;
			}
			final int i = teamAt(row);
			if (i < 0) {
				final LeagueGroups.Group hg = groupAt(row);
				if (hg != null && !hg.national && !hg.hidden() && !hg.empty()) {
					final String hgName = nameOfGroup(hg.key);
					final java.util.List<Integer> hgClubs = new java.util.ArrayList<Integer>();
					for (int c = hg.from; c <= hg.to && c < Clubs.total; c++) {
						hgClubs.add(Integer.valueOf(c));
					}
					javax.swing.JPopupMenu hm = new javax.swing.JPopupMenu();
					javax.swing.JMenuItem impLg = new javax.swing.JMenuItem("Import league pack (.pes6league) here...");
					impLg.addActionListener(new ActionListener() {
						public void actionPerformed(ActionEvent a) {
							if (LeaguePackIO.importIntoClubsDialog(TeamPanel.this, of, flagChooser, hgName, hgClubs)) {
								refresh();
								tran.refresh();
								if (flagPan != null) {
									flagPan.refresh();
								}
							}
						}
					});
					javax.swing.JMenuItem expLg = new javax.swing.JMenuItem("Export this league as pack (.pes6league)...");
					expLg.addActionListener(new ActionListener() {
						public void actionPerformed(ActionEvent a) {
							LeaguePackIO.exportClubsDialog(TeamPanel.this, of, hgName, hgClubs);
						}
					});
					hm.add(impLg);
					hm.add(expLg);
					if (LeagueSort.sortable(hg)) {
						javax.swing.JMenuItem so = new javax.swing.JMenuItem("Sort the teams A-Z (in the game too)...");
						so.addActionListener(new ActionListener() {
							public void actionPerformed(ActionEvent a) {
								sortLeague(hg);
							}
						});
						hm.addSeparator();
						hm.add(so);
					}
					hm.show(list, e.getX(), e.getY());
				}
				return;
			}
			final String title = teamTitle(i);
			javax.swing.JPopupMenu menu = new javax.swing.JPopupMenu();
			javax.swing.JMenuItem squad = new javax.swing.JMenuItem("Squad and tactics...");
			squad.addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent a) {
					openSquad(i);
				}
			});
			javax.swing.JMenuItem exp = new javax.swing.JMenuItem("Export team...");
			exp.addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent a) {
					TeamTransfer.exportTeam(TeamPanel.this, of, i);
				}
			});
			javax.swing.JMenuItem imp = new javax.swing.JMenuItem("Import team here (replaces " + title + ")...");
			imp.addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent a) {
					importTeam(i);
				}
			});
			javax.swing.JMenuItem move = new javax.swing.JMenuItem("Swap slot with another club...");
			move.addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent a) {
					chooseSwap(i);
				}
			});
			move.setEnabled(i < Clubs.total);
			javax.swing.JMenuItem resize = new javax.swing.JMenuItem("Move to another league (changing league sizes)...");
			resize.setToolTipText("Makes one league bigger and another smaller in PES6.exe (you can also drag the club "
					+ "onto the league title)");
			resize.addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent a) {
					chooseLeagueMove(i);
				}
			});
			resize.setEnabled(i < Clubs.total);
			squad.setEnabled(squadDia != null);
			menu.add(squad);
			if (i >= Clubs.total) {
				final int n = i - Clubs.total;
				if (n < 57) {
					javax.swing.JMenuItem reg = new javax.swing.JMenuItem("Move to another region (selector page and regional cup)...");
					reg.addActionListener(new ActionListener() {
						public void actionPerformed(ActionEvent a) {
							chooseRegion(n);
						}
					});
					menu.add(reg);
				} else {
					javax.swing.JMenuItem cup = new javax.swing.JMenuItem("Regional cup of this extra slot...");
					cup.addActionListener(new ActionListener() {
						public void actionPerformed(ActionEvent a) {
							chooseExtraCup(n);
						}
					});
					menu.add(cup);
				}
			} else {
				menu.add(move);
				menu.add(resize);
			}
			menu.addSeparator();
			menu.add(exp);
			menu.add(imp);
			menu.show(list, e.getX(), e.getY());
		}
	}

	private void showExtraTeamPopup(final ExtraTeamRow et, int x, int y) {
		javax.swing.JPopupMenu menu = new javax.swing.JPopupMenu();
		if (et.extTeam != null) {
			final String title = et.extTeam.name;
			javax.swing.JMenuItem squad = new javax.swing.JMenuItem("Squad and tactics...");
			squad.addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent a) {
					extraPan.openSquadDialogAction(et.project, et.league, et.extTeam);
				}
			});
			javax.swing.JMenuItem swap = new javax.swing.JMenuItem("Swap slot with another club...");
			swap.setEnabled(et.league != null && et.league.teamIds.size() >= 2);
			swap.addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent a) {
					extraPan.swapOrderInExtraLeagueAction(et.project, et.league, et.teamId);
				}
			});
			javax.swing.JMenuItem move = new javax.swing.JMenuItem("Move to another league...");
			move.addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent a) {
					extraPan.moveExternalTeamToLeagueAction(et.project, et.league, et.extTeam);
				}
			});
			javax.swing.JMenuItem emb = new javax.swing.JMenuItem("Change emblem PNG...");
			emb.addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent a) {
					extraPan.changeExternalTeamEmblemAction(et.project, et.extTeam);
				}
			});
			javax.swing.JMenuItem exp = new javax.swing.JMenuItem("Export team...");
			exp.addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent a) {
					extraPan.exportPes6TeamAction(et.project, et.league, et.extTeam);
				}
			});
			javax.swing.JMenuItem imp = new javax.swing.JMenuItem("Import team here (replaces " + title + ")...");
			imp.addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent a) {
					extraPan.importPes6TeamAction(et.project, et.extTeam);
				}
			});
			javax.swing.JMenuItem del = new javax.swing.JMenuItem("Delete team...");
			del.addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent a) {
					extraPan.deleteExternalTeamAction(et.project, et.extTeam);
				}
			});
			menu.add(squad);
			menu.add(swap);
			menu.add(move);
			menu.add(emb);
			menu.addSeparator();
			menu.add(exp);
			menu.add(imp);
			menu.addSeparator();
			menu.add(del);
		} else {
			final int clubIdx = et.teamId - PesLab6Project.MIN_NATIVE_CLUB_ID;
			final boolean validClub = clubIdx >= 0 && clubIdx < Clubs.total;
			final String title = validClub ? teamTitle(clubIdx) : ("Club " + et.teamId);
			javax.swing.JMenuItem squad = new javax.swing.JMenuItem("Squad and tactics...");
			squad.setEnabled(validClub && squadDia != null);
			squad.addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent a) {
					openSquad(clubIdx);
				}
			});
			javax.swing.JMenuItem swap = new javax.swing.JMenuItem("Swap slot in this extra league...");
			swap.setEnabled(et.league != null && et.league.teamIds.size() >= 2);
			swap.addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent a) {
					extraPan.swapOrderInExtraLeagueAction(et.project, et.league, et.teamId);
				}
			});
			javax.swing.JMenuItem exp = new javax.swing.JMenuItem("Export team...");
			exp.setEnabled(validClub);
			exp.addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent a) {
					TeamTransfer.exportTeam(TeamPanel.this, of, clubIdx);
				}
			});
			javax.swing.JMenuItem imp = new javax.swing.JMenuItem("Import team here (replaces " + title + ")...");
			imp.setEnabled(validClub);
			imp.addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent a) {
					importTeam(clubIdx);
				}
			});
			javax.swing.JMenuItem rem = new javax.swing.JMenuItem("Remove from this extra league");
			rem.addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent a) {
					extraPan.unassignNativeFromExtraLeagueAction(et.project, et.league, et.teamId);
				}
			});
			menu.add(squad);
			menu.add(swap);
			menu.addSeparator();
			menu.add(exp);
			menu.add(imp);
			menu.addSeparator();
			menu.add(rem);
		}
		menu.show(list, x, y);
	}

	private void showExtraLeaguePopup(final ExtraLeagueRow el, int x, int y) {
		javax.swing.JPopupMenu hm = new javax.swing.JPopupMenu();
		javax.swing.JMenuItem add = new javax.swing.JMenuItem("+ Add new team here (22 Dummy players)...");
		add.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent a) {
				extraPan.addTeamToLeagueAction(el.project, el.league);
			}
		});
		javax.swing.JMenuItem so = new javax.swing.JMenuItem("Sort the teams A-Z (in the game too)...");
		so.setEnabled(el.league != null && el.league.teamIds.size() >= 2);
		so.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent a) {
				extraPan.sortExtraLeagueAction(el.project, el.league);
			}
		});
		javax.swing.JMenuItem logo = new javax.swing.JMenuItem("Change league logo PNG...");
		logo.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent a) {
				extraPan.changeLeagueLogoAction(el.project, el.league);
			}
		});
		javax.swing.JMenuItem del = new javax.swing.JMenuItem("Delete extra league...");
		del.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent a) {
				extraPan.deleteLeagueAction(el.project, el.league);
			}
		});
		javax.swing.JMenuItem impLg = new javax.swing.JMenuItem("Import league pack (.pes6league) here...");
		impLg.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent a) {
				extraPan.importLeaguePackAction(el.project, el.league);
			}
		});
		javax.swing.JMenuItem expLg = new javax.swing.JMenuItem("Export this league as pack (.pes6league)...");
		expLg.setEnabled(el.league != null && !el.league.teamIds.isEmpty());
		expLg.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent a) {
				extraPan.exportLeaguePackAction(el.project, el.league);
			}
		});
		javax.swing.JMenuItem impTeam = new javax.swing.JMenuItem("Import team (.pes6team) here as a new team...");
		impTeam.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent a) {
				extraPan.importNewTeamIntoLeagueAction(el.project, el.league);
			}
		});
		hm.add(add);
		hm.add(impTeam);
		hm.add(impLg);
		hm.add(expLg);
		hm.add(so);
		hm.add(logo);
		hm.addSeparator();
		hm.add(del);
		hm.show(list, x, y);
	}

	private String dragTag() {
		return "pes6team:" + System.identityHashCode(of) + ":";
	}

	private String groupName(int team) {
		LeagueGroups.Group g = LeagueGroups.of(of, team);
		String n = g == null ? null : groupNames.get(g);
		return n == null ? "" : n;
	}

	/** National team n (0..56): pass it to the neighbouring region by moving the limit in PES6.exe. */
	void chooseRegion(int n) {
		final String title = "Move to another region";
		ExeLeagues e = ExeLeagues.read(ExeLeagues.exeOf(of));
		String why = NationalRegions.whyNot(e, n);
		String name = TeamNames.national(of, n);
		if (why != null) {
			javax.swing.JOptionPane.showMessageDialog(this, name + " cannot change region.\n\n" + why, title,
					javax.swing.JOptionPane.WARNING_MESSAGE);
			return;
		}
		int p = NationalRegions.regionOf(e, n);
		java.util.List<Integer> t = NationalRegions.targets(e, n);
		int target = t.get(0).intValue();
		if (t.size() > 1) {
			String[] opt = new String[t.size()];
			for (int k = 0; k < opt.length; k++) {
				opt[k] = ExeLeagues.REGION[t.get(k).intValue()];
			}
			Object c = javax.swing.JOptionPane.showInputDialog(this, "Which region does " + name + " go to?", title,
					javax.swing.JOptionPane.QUESTION_MESSAGE, null, opt, opt[0]);
			if (c == null) {
				return;
			}
			for (int k = 0; k < opt.length; k++) {
				if (opt[k].equals(c)) {
					target = t.get(k).intValue();
				}
			}
		}
		int[] v = NationalRegions.moved(e, n, target);
		StringBuilder q = new StringBuilder("<html><b>Move " + esc(name) + " from " + esc(ExeLeagues.REGION[p]) + " to "
				+ esc(ExeLeagues.REGION[target]) + "?</b><br><br>");
		q.append("It keeps its slot (name, flag, kits and players do not change); only the limit between the two regions "
				+ "moves in PES6.exe.<br>In the game it will be on the " + esc(ExeLeagues.REGION[target])
				+ " page of the team selector and play the " + esc(ExeLeagues.REGION_CUP[target]) + ".<br><br>");
		q.append("<table cellpadding=1>");
		for (int k = 0; k < 5; k++) {
			int a = NationalRegions.size(e, k), b = v[2 * k + 1] - v[2 * k] + 1;
			q.append("<tr><td>").append(esc(ExeLeagues.REGION[k])).append("&nbsp;&nbsp;</td><td align=right>").append(a)
					.append("</td><td>&rarr;</td><td align=right>").append(a != b ? "<b>" + b + "</b>" : "" + b)
					.append("</td></tr>");
		}
		q.append("</table><br>PES6.exe is backed up first. <b>Close the game</b> before accepting.</html>");
		if (javax.swing.JOptionPane.showConfirmDialog(this, q.toString(), title, javax.swing.JOptionPane.OK_CANCEL_OPTION,
				javax.swing.JOptionPane.QUESTION_MESSAGE) != javax.swing.JOptionPane.OK_OPTION) {
			return;
		}
		try {
			String stamp = ExeLeagues.stamp();
			e.writeNational(v, stamp);
			LeagueGroups.forget();
			refresh();
			selectTeam(Clubs.total + n);
			javax.swing.JOptionPane.showMessageDialog(this, name + " is now in " + ExeLeagues.REGION[target]
					+ ".\nBackup: " + e.exe.getName() + ".bak-" + stamp, title, javax.swing.JOptionPane.INFORMATION_MESSAGE);
		} catch (Exception ex) {
			javax.swing.JOptionPane.showMessageDialog(this, "Could not change PES6.exe:\n" + ex.getMessage()
					+ "\n\n(Is the game running? PES6.exe cannot be changed while it runs.)", title,
					javax.swing.JOptionPane.ERROR_MESSAGE);
		}
	}

	/** Extra national slot n (57..63): choose the regional cup that takes it (European or American). */
	void chooseExtraCup(int n) {
		final String title = "Regional cup of an extra slot";
		ExeLeagues e = ExeLeagues.read(ExeLeagues.exeOf(of));
		String name = TeamNames.national(of, n);
		if (!e.natOk()) {
			javax.swing.JOptionPane.showMessageDialog(this, e.problem != null ? e.problem : e.natProblem, title,
					javax.swing.JOptionPane.WARNING_MESSAGE);
			return;
		}
		String[] opt = { "No regional cup", "European Cup (with Europe page 2)", "American Cup (with America)" };
		int cur = e.cupRegionOfExtra(n) == 1 ? 1 : e.cupRegionOfExtra(n) == 3 ? 2 : 0;
		Object c = javax.swing.JOptionPane.showInputDialog(this, "<html>" + esc(name) + " is in extra slot " + n
				+ " (" + esc(NationalRegions.extraInfo(e, n)) + ").<br><br>"
				+ "In PES6.exe only the European and the American Cup take extra slots; the African and Asian Cups "
				+ "do not<br>(that would need a change in the game's code). The team selector page does not change.<br><br>"
				+ "Which regional cup should it play?</html>", title, javax.swing.JOptionPane.QUESTION_MESSAGE, null, opt,
				opt[cur]);
		if (c == null) {
			return;
		}
		int choice = -1;
		for (int k = 1; k < opt.length; k++) {
			if (opt[k].equals(c)) {
				choice = k - 1;
			}
		}
		if (choice + 1 == cur) {
			return;
		}
		String[] err = new String[1];
		int[] r = NationalRegions.cupChange(e, n, choice, err);
		if (r == null) {
			javax.swing.JOptionPane.showMessageDialog(this, err[0], title, javax.swing.JOptionPane.WARNING_MESSAGE);
			return;
		}
		StringBuilder q = new StringBuilder("<html><b>Extra slots of each regional cup after the change:</b><br><br>");
		String[] cups = { "European Cup", "American Cup" };
		for (int k = 0; k < 2; k++) {
			q.append(cups[k]).append(": ");
			if (r[2 * k] < 0) {
				q.append("none");
			} else {
				for (int id = r[2 * k]; id <= r[2 * k + 1]; id++) {
					q.append(id > r[2 * k] ? ", " : "").append(esc(TeamNames.national(of, id)));
				}
			}
			q.append("<br>");
		}
		q.append("<br>An extra slot only plays if the game has it unlocked (PES Shop).<br>")
				.append("PES6.exe is backed up first. <b>Close the game</b> before accepting.</html>");
		if (javax.swing.JOptionPane.showConfirmDialog(this, q.toString(), title, javax.swing.JOptionPane.OK_CANCEL_OPTION,
				javax.swing.JOptionPane.QUESTION_MESSAGE) != javax.swing.JOptionPane.OK_OPTION) {
			return;
		}
		try {
			String stamp = ExeLeagues.stamp();
			e.writeCupExtra(ExeLeagues.CUP_EXTRA_EUR, r[0], r[1], stamp);
			e.writeCupExtra(ExeLeagues.CUP_EXTRA_AME, r[2], r[3], stamp);
			LeagueGroups.forget();
			refresh();
			selectTeam(Clubs.total + n);
		} catch (Exception ex) {
			javax.swing.JOptionPane.showMessageDialog(this, "Could not change PES6.exe:\n" + ex.getMessage()
					+ "\n\n(Is the game running? PES6.exe cannot be changed while it runs.)", title,
					javax.swing.JOptionPane.ERROR_MESSAGE);
		}
	}

	/** Popup: pick the league the club goes to (its size grows by one). */
	void chooseLeagueMove(int a) {
		if (a < 0 || a >= Clubs.total) {
			return;
		}
		java.util.List<LeagueGroups.Group> gs = LeagueMove.clubGroups(LeagueGroups.all(of));
		java.util.List<String> labels = new java.util.ArrayList<String>();
		final java.util.List<LeagueGroups.Group> opts = new java.util.ArrayList<LeagueGroups.Group>();
		for (LeagueGroups.Group g : gs) {
			if (!g.contains(a)) {
				int sz = Math.max(0, g.size());
				labels.add(groupNames.get(g) + "  (" + sz + "/" + g.capacity() + " teams"
						+ (sz >= g.capacity() ? ", full: cannot take more" : "") + ")");
				opts.add(g);
			}
		}
		javax.swing.JComboBox box = new javax.swing.JComboBox(labels.toArray());
		JPanel p = new JPanel(new GridLayout(0, 1));
		p.add(new JLabel("Which league does " + team[a] + " (" + groupName(a) + ")?"));
		p.add(new JLabel("That league will have one team more and " + groupName(a) + " one less."));
		p.add(box);
		if (javax.swing.JOptionPane.showConfirmDialog(this, p, "Move to another league", javax.swing.JOptionPane.OK_CANCEL_OPTION,
				javax.swing.JOptionPane.QUESTION_MESSAGE) == javax.swing.JOptionPane.OK_OPTION && box.getSelectedIndex() >= 0) {
			askLeagueMove(a, opts.get(box.getSelectedIndex()));
		}
	}

	/** Confirms and moves club a into league g, changing the league sizes in PES6.exe. */
	void askLeagueMove(int a, LeagueGroups.Group g) {
		askLeagueMove(a, g, -1);
	}

	/**
	 * Confirms and moves club a into league g, optionally placing it at 0-based
	 * position targetPos inside g (shifting g's existing clubs as needed).
	 */
	void askLeagueMove(int a, LeagueGroups.Group g, int targetPos) {
		if (a < 0 || a >= Clubs.total || g == null) {
			return;
		}
		LeagueMove.Plan plan = LeagueMove.plan(of, a, g, targetPos);
		if (plan.problem != null) {
			javax.swing.JOptionPane.showMessageDialog(this, plan.problem, "Move to another league",
					javax.swing.JOptionPane.WARNING_MESSAGE);
			return;
		}
		String posNote = targetPos >= 0 ? " (position #" + (targetPos + 1) + ")" : "";
		StringBuilder q = new StringBuilder("<html><b>Move " + esc(team[a]) + " to " + esc(nameOfGroup(g.key))
				+ posNote + "?</b><br><br>");
		q.append("Teams per league (changed in PES6.exe):<br><table cellpadding=1>");
		for (int i = 0; i < plan.before.size(); i++) {
			LeagueGroups.Group b = plan.before.get(i), n = plan.after.get(i);
			boolean ch = b.size() != n.size();
			q.append("<tr><td>").append(esc(nameOfGroup(b.key))).append("&nbsp;&nbsp;</td><td align=right>").append(b.size())
					.append("</td><td>&rarr;</td><td align=right>").append(ch ? "<b>" + n.size() + "</b>" : "" + n.size())
					.append("</td></tr>");
		}
		q.append("</table><br>");
		if (plan.swaps.size() > 6) {
			q.append("So that every league keeps its teams and order, ").append(plan.swaps.size())
					.append(" slot shifts are made.<br><br>");
		} else if (plan.swaps.size() > 0) {
			q.append("So that every league keeps its teams, these slots are swapped:<br>");
			for (int[] s : plan.swaps) {
				q.append("&nbsp;&bull; ").append(esc(team[s[0]])).append(" &harr; ").append(esc(team[s[1]])).append("<br>");
			}
			q.append("<br>");
		}
		int need = LeagueMove.emblemsNeeded(of, plan);
		int free = Emblems.getFree128(of);
		if (need > free) {
			javax.swing.JOptionPane.showMessageDialog(this, "This needs " + need + " emblem places in the option file "
					+ "(game emblems belong to the slot) and there are " + free + " left.\nDelete emblems you do not use and try again.",
					"Move to another league", javax.swing.JOptionPane.WARNING_MESSAGE);
			return;
		}
		java.util.List<String> bad = LeagueMove.unreadableEmblems(of, plan);
		if (!bad.isEmpty()) {
			q.append("<font color='#c00000'><b>Careful:</b> cannot read the game emblem of ")
					.append(esc(String.join(", ", bad))).append(".<br>Those emblems belong to the slot, so in the game ")
					.append("they would look swapped.<br>Set up Tools &gt; Folders of this patch (emblems) first, or accept anyway.</font><br><br>");
		}
		q.append("PES6.exe and the map.txt files are backed up. <b>Close the game</b> before accepting.<br>")
				.append("Then save the option file (File &gt; Save).<br><br>");
		LeagueSizes.Check lm = LeagueSizes.check(of, plan.values);
		if (lm.crash) {
			q.append("<font color='#c00000'>");
		} else {
			q.append("<font color='#a05000'>");
		}
		for (String l : lm.lines) {
			q.append(esc(l)).append("<br>");
		}
		if (lm.datChanges) {
			q.append("kitserver\\leagues_size.dat is updated to match (backup kept).<br>");
		}
		q.append("</font></html>");
		if (javax.swing.JOptionPane.showConfirmDialog(this, q.toString(), "Move to another league",
				javax.swing.JOptionPane.OK_CANCEL_OPTION, javax.swing.JOptionPane.QUESTION_MESSAGE) != javax.swing.JOptionPane.OK_OPTION) {
			return;
		}
		try {
			String rep = LeagueMove.apply(of, plan);
			refresh();
			tran.refresh();
			if (flagPan != null) {
				flagPan.refresh();
			}
			selectTeam(plan.finalSlot);
			javax.swing.JOptionPane.showMessageDialog(this, team[plan.finalSlot] + " is now in "
					+ groupName(plan.finalSlot) + ".\n\n" + rep + "\nRemember to save the option file (File > Save).",
					"Move to another league", javax.swing.JOptionPane.INFORMATION_MESSAGE);
		} catch (Exception ex) {
			ex.printStackTrace();
			javax.swing.JOptionPane.showMessageDialog(this, "Failed:\n" + ex.getMessage()
					+ "\n\n(Is the game running? PES6.exe cannot be changed while it runs.)", "Move to another league",
					javax.swing.JOptionPane.ERROR_MESSAGE);
		}
	}

	// ------------------------------------------------------------ A-Z

	/** Group (as now) with the given key, or null. */
	private LeagueGroups.Group groupByKey(String key) {
		for (LeagueGroups.Group g : LeagueGroups.all(of)) {
			if (g.key.equals(key)) {
				return g;
			}
		}
		return null;
	}

	/** Puts the clubs of one league in alphabetical order (they swap slots). */
	void sortLeague(LeagueGroups.Group g) {
		final String title = "Sort A-Z";
		java.util.List<int[]> sw = LeagueSort.plan(of, g);
		String gname = nameOfGroup(g.key);
		if (sw.isEmpty()) {
			javax.swing.JOptionPane.showMessageDialog(this, gname + " is already in alphabetical order.", title,
					javax.swing.JOptionPane.INFORMATION_MESSAGE);
			return;
		}
		int need = LeagueSort.emblemsNeeded(of, sw), free = Emblems.getFree128(of);
		if (need > free) {
			javax.swing.JOptionPane.showMessageDialog(this, "This needs " + need + " emblem places in the option file "
					+ "(a game emblem belongs to the slot, so it is copied into the option file to travel with its club) "
					+ "and there are " + free + " left.\nDelete emblems you do not use and try again.", title,
					javax.swing.JOptionPane.WARNING_MESSAGE);
			return;
		}
		java.util.List<String> bad = LeagueSort.unreadableEmblems(of, sw);
		if (!bad.isEmpty()) {
			javax.swing.JOptionPane.showMessageDialog(this, "The editor cannot read the game emblem of " + bad.size()
					+ (bad.size() == 1 ? " club" : " clubs") + " (" + String.join(", ", bad.subList(0, Math.min(5, bad.size())))
					+ (bad.size() > 5 ? "..." : "") + ").\nA game emblem belongs to the slot, so after sorting the clubs "
					+ "would show each other's emblems.\n\nSet up Tools > Folders of this patch (emblems: 0_text.afs) "
					+ "and try again.", title, javax.swing.JOptionPane.WARNING_MESSAGE);
			return;
		}
		java.util.List<String> names = LeagueSort.sortedNames(of, g);
		StringBuilder q = new StringBuilder("<html><b>Put the " + names.size() + " teams of " + esc(gname)
				+ " in alphabetical order?</b><br><br><table cellpadding=0><tr><td valign=top>");
		int half = (names.size() + 1) / 2;
		for (int k = 0; k < names.size(); k++) {
			if (k == half) {
				q.append("</td><td>&nbsp;&nbsp;&nbsp;&nbsp;</td><td valign=top>");
			}
			q.append(k + 1).append(". ").append(esc(names.get(k))).append("<br>");
		}
		q.append("</td></tr></table><br>");
		if (need > 0) {
			q.append("Uses ").append(need).append(" of the ").append(free).append(" free emblem places of the option file ")
					.append("(a game emblem belongs to the slot,<br>so it is copied into the option file to travel with its club).<br><br>");
		}
		q.append("The clubs swap slots (").append(sw.size()).append(sw.size() == 1 ? " swap" : " swaps")
				.append("), so the game shows them in this order too.<br>Name, emblem, kits, squad, tactics, kitserver kits ")
				.append("and chants go with each club.<br><br>PES6.exe and the map.txt files are backed up. <b>Close the game</b> ")
				.append("before accepting.<br>Then save the option file (File &gt; Save).</html>");
		if (javax.swing.JOptionPane.showConfirmDialog(this, q.toString(), title, javax.swing.JOptionPane.OK_CANCEL_OPTION,
				javax.swing.JOptionPane.QUESTION_MESSAGE) != javax.swing.JOptionPane.OK_OPTION) {
			return;
		}
		try {
			String rep = LeagueSort.apply(of, sw);
			afterSort();
			javax.swing.JOptionPane.showMessageDialog(this, gname + " is in alphabetical order.\n\n" + rep
					+ "\nRemember to save the option file (File > Save).", title, javax.swing.JOptionPane.INFORMATION_MESSAGE);
		} catch (Exception ex) {
			afterSort();
			javax.swing.JOptionPane.showMessageDialog(this, "Failed:\n" + ex.getMessage()
					+ "\n\n(Is the game running? PES6.exe cannot be changed while it runs.)", title,
					javax.swing.JOptionPane.ERROR_MESSAGE);
		}
	}

	/** All the club leagues (each page on its own) in alphabetical order. */
	void sortAllLeagues() {
		final String title = "Sort all leagues A-Z";
		java.util.List<String> keys = new java.util.ArrayList<String>();
		java.util.List<String> lines = new java.util.ArrayList<String>();
		int swaps = 0;
		java.util.Set<Integer> moved = new java.util.HashSet<Integer>();
		for (LeagueGroups.Group g : LeagueGroups.all(of)) {
			if (!LeagueSort.sortable(g)) {
				continue;
			}
			java.util.List<int[]> sw = LeagueSort.plan(of, g);
			if (sw.isEmpty()) {
				continue;
			}
			keys.add(g.key);
			lines.add(nameOfGroup(g.key) + " (" + sw.size() + (sw.size() == 1 ? " swap)" : " swaps)"));
			swaps += sw.size();
			for (int[] x : sw) {
				moved.add(Integer.valueOf(x[0]));
				moved.add(Integer.valueOf(x[1]));
			}
		}
		if (keys.isEmpty()) {
			javax.swing.JOptionPane.showMessageDialog(this, "All the leagues are already in alphabetical order.", title,
					javax.swing.JOptionPane.INFORMATION_MESSAGE);
			return;
		}
		java.util.List<int[]> allSw = new java.util.ArrayList<int[]>();
		for (Integer c : moved) {
			allSw.add(new int[] { c.intValue(), c.intValue() });
		}
		java.util.List<String> bad = LeagueSort.unreadableEmblems(of, allSw);
		if (!bad.isEmpty()) {
			javax.swing.JOptionPane.showMessageDialog(this, "The editor cannot read the game emblem of " + bad.size()
					+ (bad.size() == 1 ? " club" : " clubs") + ".\nA game emblem belongs to the slot, so after sorting the "
					+ "clubs would show each other's emblems.\n\nSet up Tools > Folders of this patch (emblems: 0_text.afs) "
					+ "and try again.", title, javax.swing.JOptionPane.WARNING_MESSAGE);
			return;
		}
		int need = 0;
		if (!GameEmblems.canSwapInAfs2fs(of)) {
			for (Integer c : moved) {
				if (Clubs.getEmblem(of, c.intValue()) < Clubs.firstFlag) {
					need++;
				}
			}
		}
		int free = Emblems.getFree128(of);
		if (need > free) {
			javax.swing.JOptionPane.showMessageDialog(this, "This needs " + need + " emblem places in the option file "
					+ "and there are " + free + " left.\nInstall Kitserver (Tools > Install core modules) so game emblems "
					+ "move via afs2fs without using option file slots, or delete emblems you do not use.", title,
					javax.swing.JOptionPane.WARNING_MESSAGE);
			return;
		}
		StringBuilder q = new StringBuilder("<html><b>Put every club league in alphabetical order?</b><br><br>");
		for (String l : lines) {
			q.append("&bull; ").append(esc(l)).append("<br>");
		}
		if (need > 0) {
			q.append("<br>Uses ").append(need).append(" of the ").append(free).append(" free emblem places of the option file.<br>");
		}
		q.append("<br>Each page of a league is sorted on its own. The clubs swap slots, so the game shows the new order;<br>")
				.append("name, emblem, kits, squad, tactics, kitserver kits and chants go with each club.<br><br>")
				.append("PES6.exe and the map.txt files are backed up. <b>Close the game</b> before accepting.<br>")
				.append("Then save the option file (File &gt; Save).</html>");
		if (javax.swing.JOptionPane.showConfirmDialog(this, q.toString(), title, javax.swing.JOptionPane.OK_CANCEL_OPTION,
				javax.swing.JOptionPane.QUESTION_MESSAGE) != javax.swing.JOptionPane.OK_OPTION) {
			return;
		}
		StringBuilder rep = new StringBuilder();
		String stamp = ExeLeagues.stamp();
		try {
			for (String k : keys) {
				LeagueGroups.Group g = groupByKey(k);
				java.util.List<int[]> sw = LeagueSort.plan(of, g);
				if (!sw.isEmpty()) {
					String r = LeagueSort.apply(of, sw, stamp);
					for (String line : r.split("\n")) {
						if (line.startsWith("Warning") && rep.indexOf(line) < 0) {
							rep.append(line).append('\n');
						}
					}
				}
			}
			afterSort();
			javax.swing.JOptionPane.showMessageDialog(this, keys.size() + (keys.size() == 1 ? " league" : " leagues")
					+ " sorted (" + swaps + " swaps).\nKits, chants and the rest moved with the clubs; backups were made.\n"
					+ rep + "\nRemember to save the option file (File > Save).", title,
					javax.swing.JOptionPane.INFORMATION_MESSAGE);
		} catch (Exception ex) {
			afterSort();
			javax.swing.JOptionPane.showMessageDialog(this, "Failed:\n" + ex.getMessage()
					+ "\n\n(Is the game running? PES6.exe cannot be changed while it runs.)", title,
					javax.swing.JOptionPane.ERROR_MESSAGE);
		}
	}

	private void afterSort() {
		refresh();
		tran.refresh();
		if (flagPan != null) {
			flagPan.refresh();
		}
	}

	/** Name shown for a group key (groups are rebuilt from PES6.exe, so match by key). */
	private String nameOfGroup(String key) {
		for (java.util.Map.Entry<LeagueGroups.Group, String> e : groupNames.entrySet()) {
			if (e.getKey().key.equals(key)) {
				return e.getValue();
			}
		}
		return key;
	}

	private static String esc(String t) {
		return t == null ? "" : t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}

	/** Popup: pick the club whose slot this one takes. */
	void chooseSwap(int a) {
		if (a < 0 || a >= Clubs.total) {
			return;
		}
		java.util.List<String> labels = new java.util.ArrayList<String>();
		final java.util.List<Integer> ids = new java.util.ArrayList<Integer>();
		LeagueGroups.Group[] groups = LeagueGroups.all(of);
		for (int g = 0; g < groups.length; g++) {
			LeagueGroups.Group gr = groups[g];
			if (gr.national) {
				continue;
			}
			for (int t = gr.from; t <= gr.to; t++) {
				if (t != a) {
					labels.add(groupNames.get(gr) + "  -  " + team[t]);
					ids.add(t);
				}
			}
		}
		javax.swing.JComboBox box = new javax.swing.JComboBox(labels.toArray());
		box.setMaximumRowCount(25);
		JPanel p = new JPanel(new GridLayout(0, 1));
		p.add(new JLabel("Which slot does " + team[a] + " (" + groupName(a) + ")?"));
		p.add(new JLabel("The club in that slot takes the place of " + team[a] + "."));
		p.add(box);
		if (javax.swing.JOptionPane.showConfirmDialog(this, p, "Swap clubs", javax.swing.JOptionPane.OK_CANCEL_OPTION,
				javax.swing.JOptionPane.QUESTION_MESSAGE) == javax.swing.JOptionPane.OK_OPTION && box.getSelectedIndex() >= 0) {
			askSwap(a, ids.get(box.getSelectedIndex()).intValue());
		}
	}

	private static final class InsertTarget {
		final LeagueGroups.Group group;
		final int pos; // 0-based position inside group (0 .. group.size())

		InsertTarget(LeagueGroups.Group group, int pos) {
			this.group = group;
			this.pos = pos;
		}
	}

	/** Resolves a JList insert row (between two rows) to a club group and 0-based position inside it, or null. */
	private InsertTarget insertTarget(int insertRow) {
		if (insertRow <= 0 || insertRow > rows.size()) {
			return null;
		}
		Object prev = rows.get(insertRow - 1);
		if (prev instanceof LeagueGroups.Group) {
			LeagueGroups.Group g = (LeagueGroups.Group) prev;
			return g.national ? null : new InsertTarget(g, 0);
		}
		if (prev instanceof Integer) {
			int prevTeam = ((Integer) prev).intValue();
			if (prevTeam < 0 || prevTeam >= Clubs.total) {
				return null;
			}
			for (int r = insertRow - 2; r >= 0; r--) {
				Object o = rows.get(r);
				if (o instanceof LeagueGroups.Group) {
					LeagueGroups.Group g = (LeagueGroups.Group) o;
					return g.national ? null : new InsertTarget(g, (prevTeam - g.from) + 1);
				}
			}
		}
		return null;
	}

	/** Confirms and moves club a to slot dest inside its league, shifting the clubs in between. */
	void askReorder(int a, int dest, LeagueGroups.Group g) {
		final String title = "Move club position";
		String err = TeamSwap.check(a, dest);
		if (err != null) {
			javax.swing.JOptionPane.showMessageDialog(this, err, title, javax.swing.JOptionPane.WARNING_MESSAGE);
			return;
		}
		java.util.List<int[]> sw = TeamSwap.movePlan(a, dest);
		if (sw.isEmpty()) {
			return;
		}
		int need = LeagueSort.emblemsNeeded(of, sw), free = Emblems.getFree128(of);
		if (need > free) {
			javax.swing.JOptionPane.showMessageDialog(this, "This needs " + need + " emblem places in the option file "
					+ "(a game emblem belongs to the slot, so it is copied into the option file to travel with its club) "
					+ "and there are " + free + " left.\nDelete emblems you do not use and try again.", title,
					javax.swing.JOptionPane.WARNING_MESSAGE);
			return;
		}
		java.util.List<String> bad = LeagueSort.unreadableEmblems(of, sw);
		if (!bad.isEmpty()) {
			javax.swing.JOptionPane.showMessageDialog(this, "The editor cannot read the game emblem of " + bad.size()
					+ (bad.size() == 1 ? " club" : " clubs") + " ("
					+ String.join(", ", bad.subList(0, Math.min(5, bad.size()))) + (bad.size() > 5 ? "..." : "")
					+ ").\nA game emblem belongs to the slot, so after moving the clubs would show each other's emblems.\n\n"
					+ "Set up Tools > Folders of this patch (emblems: 0_text.afs) and try again.", title,
					javax.swing.JOptionPane.WARNING_MESSAGE);
			return;
		}
		String gname = nameOfGroup(g.key);
		int rank = (dest - g.from) + 1;
		String where;
		if (dest < a) {
			where = "above " + esc(team[dest]);
		} else {
			where = "below " + esc(team[dest]);
		}
		StringBuilder q = new StringBuilder("<html><b>Move " + esc(team[a]) + " to #" + rank + " in " + esc(gname)
				+ " (" + where + ")?</b><br><br>");
		int shifted = Math.abs(dest - a);
		q.append(shifted).append(shifted == 1 ? " club shifts" : " clubs shift")
				.append(" by one slot so the game shows this exact order too.<br>")
				.append("Name, emblem, colours, stadium, kits, tactics, squad, kitserver kits and chants move with each club.<br><br>");
		if (need > 0) {
			q.append("Uses ").append(need).append(" of the ").append(free)
					.append(" free emblem places of the option file.<br><br>");
		}
		q.append("PES6.exe and the map.txt files are backed up. <b>Close the game</b> before accepting.<br>")
				.append("Then save the option file (File &gt; Save).</html>");
		if (javax.swing.JOptionPane.showConfirmDialog(this, q.toString(), title, javax.swing.JOptionPane.OK_CANCEL_OPTION,
				javax.swing.JOptionPane.QUESTION_MESSAGE) != javax.swing.JOptionPane.OK_OPTION) {
			return;
		}
		try {
			String rep = TeamSwap.move(of, a, dest);
			afterSort();
			selectTeam(dest);
			javax.swing.JOptionPane.showMessageDialog(this, rep, title, javax.swing.JOptionPane.INFORMATION_MESSAGE);
		} catch (Exception ex) {
			afterSort();
			javax.swing.JOptionPane.showMessageDialog(this, "Could not move the club:\n" + ex.getMessage()
					+ "\n\n(Is the game running? PES6.exe cannot be changed while it runs.)", title,
					javax.swing.JOptionPane.ERROR_MESSAGE);
		}
	}

	/** Confirms and exchanges the slots of clubs a and b. */
	void askSwap(int a, int b) {
		String err = TeamSwap.check(a, b);
		if (err != null) {
			javax.swing.JOptionPane.showMessageDialog(this, err, "Swap clubs", javax.swing.JOptionPane.WARNING_MESSAGE);
			return;
		}
		String q = "Move " + team[a] + " (" + groupName(a) + ") to the slot of " + team[b] + " (" + groupName(b) + ")?\n\n"
				+ "The two clubs swap places:\n"
				+ team[b] + " goes to " + groupName(a) + ".\n\n"
				+ "Name, emblem, colours, stadium, kits, tactics, squad and kitserver kits are moved.";
		if (javax.swing.JOptionPane.showConfirmDialog(this, q, "Swap clubs", javax.swing.JOptionPane.OK_CANCEL_OPTION,
				javax.swing.JOptionPane.QUESTION_MESSAGE) != javax.swing.JOptionPane.OK_OPTION) {
			return;
		}
		try {
			String rep = TeamSwap.swap(of, a, b);
			refresh();
			tran.refresh();
			if (flagPan != null) {
				flagPan.refresh();
			}
			selectTeam(b);
			javax.swing.JOptionPane.showMessageDialog(this, rep, "Club moved", javax.swing.JOptionPane.INFORMATION_MESSAGE);
		} catch (Exception ex) {
			ex.printStackTrace();
			javax.swing.JOptionPane.showMessageDialog(this, "Could not move the club:\n" + ex.getMessage(), "Swap clubs",
					javax.swing.JOptionPane.ERROR_MESSAGE);
		}
	}

	String teamTitle(int i) {
		return (i < Clubs.total && team != null) ? team[i]
				: String.valueOf(listText[i]).trim();
	}

	void openSquad(int i) {
		if (squadDia != null && i >= 0) {
			selectTeam(i);
			squadDia.show(i, teamTitle(i));
			tran.refresh();
			refreshBadge();
		}
	}

	/** Extra (PESLab6) leagues currently listed, for "import from source". */
	java.util.List<ExtraLeagueRow> extraLeagueRows() {
		java.util.List<ExtraLeagueRow> out = new java.util.ArrayList<ExtraLeagueRow>();
		for (int i = 0; i < rows.size(); i++) {
			if (rows.get(i) instanceof ExtraLeagueRow) {
				out.add((ExtraLeagueRow) rows.get(i));
			}
		}
		return out;
	}

	ExtraTeamEditPanel extraPanel() {
		return extraPan;
	}

	void refreshAfterImport() {
		refresh();
		tran.refresh();
		if (flagPan != null) {
			flagPan.refresh();
		}
	}

	/** Imports a team package into list position i (then refreshes everything). */
	void importTeam(int i) {
		if (TeamTransfer.importTeam(this, of, i, flagChooser)) {
			refresh();
			tran.refresh();
			if (flagPan != null) {
				flagPan.refresh();
			}
			selectTeam(i);
			refreshBadge();
		}
	}

	public void mouseEntered(MouseEvent e) {}

	public void mouseExited(MouseEvent e) {}

	public void mouseClicked(MouseEvent e) {
		int clicks = e.getClickCount();
		int ti = selectedTeam();
		if (e.getSource() == list && e.getButton() == MouseEvent.BUTTON1
				&& clicks == 2) {
			if (of2.fileName != null) {
				if (ti != -1) {
					int t2 = kitImpDia.show(ti);
					if (t2 != -1) {
						importKit(ti, t2);
					}
				}
			}
		}
		
		
		
		if (e.getSource() == badgeButton && clicks == 1) {
			if ((e.getButton() == MouseEvent.BUTTON3 || (e.getButton() == MouseEvent.BUTTON1 && e
					.isControlDown()))) {

				if (ti != -1 && ti < Clubs.total) {
					Clubs.setEmblem(of, ti, null);
					java.awt.image.BufferedImage game = PatchConfig.get(of).emblem(ti + Clubs.firstDefEmblem);
					badgeButton.setIcon(game != null ? new ImageIcon(game) : defaultIcon);
					updateBackBut();
				}

			} else if (e.getButton() == MouseEvent.BUTTON1) {
				int t = selectedTeam();
				if (t != -1) {
					int f = flagChooser.getFlag("Choose Emblem", 0);
					if (f != -1) {
						if (f < 50) {
							badgeButton.setIcon(new ImageIcon(Emblems.get128(
									of, f, false, false)));
						} else {
							badgeButton.setIcon(new ImageIcon(Emblems.get16(of,
									f - 50, false, false)));
						}
						Clubs.setEmblem(of, t, Emblems.getIndex(of, f));
						updateBackBut();
					}
				}
			}
		}
	}

	/** Club emblem from a PNG/JPG file (converted to 64x64, 128 colours). */
	void loadEmblemPng() {
		int t = selectedTeam();
		if (t < 0 || t >= Clubs.total) {
			return;
		}
		javax.swing.JFileChooser ch = new javax.swing.JFileChooser(
				TeamTransfer.loadDirPref("lastDir.teamPng", "lastDir.leaguePng"));
		ch.setDialogTitle("Emblem for " + team[t]);
		ch.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Images (PNG, JPG, GIF, BMP)",
				"png", "jpg", "jpeg", "gif", "bmp"));
		if (ch.showOpenDialog(this) != javax.swing.JFileChooser.APPROVE_OPTION) {
			return;
		}
		TeamTransfer.saveDirPref("lastDir.teamPng", ch.getSelectedFile().getParentFile());
		try {
			java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(ch.getSelectedFile());
			if (img == null) {
				throw new Exception("is not an image");
			}
			img = ImageTools.askBackground(this, img, "Emblem for " + team[t]);
			if (img == null) {
				return;
			}
			String r = TeamTransfer.importEmblem(of, t, img, flagChooser, Clubs.getEmblem(of, t));
			refreshBadge();
			if (flagPan != null) {
				flagPan.refresh();
			}
			javax.swing.JOptionPane.showMessageDialog(this, r + "\nRemember to save with File > Save.");
		} catch (Exception ex) {
			javax.swing.JOptionPane.showMessageDialog(this, "Could not load the emblem:\n" + ex.getMessage());
		}
	}

	/** Re-reads the badge of the selected team (after changing the game folder). */
	public void refreshBadge() {
		int r = list.getSelectedIndex();
		if (r >= 0) {
			list.clearSelection();
			list.setSelectedIndex(r);
		}
	}

	/** Rebuilds the list (names may have changed) keeping the selected row. */
	void refreshKeepSelection() {
		int r = list.getSelectedIndex();
		refresh();
		if (r >= 0 && r < rows.size()) {
			list.setSelectedIndex(r);
			list.ensureIndexIsVisible(r);
		}
	}

	// ---- rows: league titles and teams, in the order of the game menu ----

	private final java.util.List<Object> rows = new java.util.ArrayList<Object>();

	private String[] listText = new String[64 + Clubs.total];

	private final java.util.Map<LeagueGroups.Group, String> groupNames = new java.util.HashMap<LeagueGroups.Group, String>();

	int teamAt(int row) {
		if (row < 0 || row >= rows.size()) {
			return -1;
		}
		Object o = rows.get(row);
		return o instanceof Integer ? ((Integer) o).intValue() : -1;
	}

	LeagueGroups.Group groupAt(int row) {
		if (row < 0 || row >= rows.size()) {
			return null;
		}
		Object o = rows.get(row);
		return o instanceof LeagueGroups.Group ? (LeagueGroups.Group) o : null;
	}

	/** Selected team (clubs 0..139, national teams 140..203) or -1. */
	public int selectedTeam() {
		return teamAt(list.getSelectedIndex());
	}

	int rowOf(int team) {
		for (int r = 0; r < rows.size(); r++) {
			if (teamAt(r) == team) {
				return r;
			}
		}
		return -1;
	}

	public void selectTeam(int team) {
		int r = rowOf(team);
		if (r >= 0) {
			list.setSelectedIndex(r);
			list.ensureIndexIsVisible(r);
		}
	}

	/** Next team below this one in the list, or -1. */
	int nextTeam(int team) {
		for (int r = rowOf(team) + 1; r > 0 && r < rows.size(); r++) {
			if (teamAt(r) >= 0) {
				return teamAt(r);
			}
		}
		return -1;
	}

	private void updateBackBut() {
		int i = selectedTeam();
		backButton.setIcon(backChooser.getFlagBG(getEmblemImage(), Clubs.getBack(of, i),
				Clubs.getRed(of, i), Clubs.getGreen(of, i),
				Clubs.getBlue(of, i)));
	}

	private Image getEmblemImage() {
		Image image = null;
		int id = selectedTeam();
		int f = Clubs.getEmblem(of, id);
		if (f >= Clubs.firstFlag && f < Clubs.firstFlag + 150) {
			ImageIcon icon = (ImageIcon) badgeButton.getIcon();
			image = icon.getImage();
		} else {
			image = PatchConfig.get(of).emblem(f);
		}
		return image;
	}

	private void importKit(int t1, int t2) {
		int emblem1 = 0;
		if (t1 < Clubs.total) {
			emblem1 = Clubs.getEmblem(of, t1) - Clubs.firstFlag;
			if (emblem1 >= 0 && emblem1 < 150) {
				Emblems.deleteImage(of, emblem1);
			}
		}
		byte[] logos = new byte[4];
		boolean[] delete = new boolean[4];
		for (int l = 0; l < 4; l++) {
			delete[l] = true;
			if (Kits.logoUsed(of, t1, l)) {
				logos[l] = Kits.getLogo(of, t1, l);
			} else {
				logos[l] = 88;
			}
		}
		for (int t = 0; t < 202; t++) {
			for (int l = 0; t != t1 && l < 4; l++) {
				if (logos[l] != 88) {
					for (int k = 0; k < 4; k++) {
						if (Kits.getLogo(of, t, k) == logos[l]) {
							if (Kits.logoUsed(of, t, k)) {
								delete[l] = false;
							} else {
								Kits.setLogoUnused(of, t, k);
							}
						}
					}
				}
			}
		}

		for (int l = 0; l < 4; l++) {
			if (delete[l] && logos[l] >= 0 && logos[l] < 80) {
				Logos.delete(of, logos[l]);
			}
		}

		if (t1 < Clubs.total) {
			int emblem2 = Clubs.getEmblem(of2, t2) - Clubs.firstFlag;
			byte[] embIndex = null;
			if (emblem2 >= 0 && emblem2 < 150) {
				embIndex = Emblems.getIndex(of2, emblem2);
				if (emblem2 < 50) {
					if (Emblems.getFree128(of) > 0) {
						Emblems.import128(of, Emblems.count128(of), of2, Emblems
								.getLoc(of2, emblem2));
						embIndex = Emblems.getIndex(of, Emblems.count128(of) - 1);
					} else {
						int rep = flagChooser.getFlag("Replace Emblem", 2);
						if (rep != -1) {
							Emblems.import128(of, rep, of2, Emblems.getLoc(of2,
									emblem2));
							embIndex = Emblems.getIndex(of, rep);
						} else {
							embIndex = null;
						}
					}
				} else {
					if (Emblems.getFree16(of) > 0) {
						Emblems.import16(of, Emblems.count16(of), of2, Emblems
								.getLoc(of2, emblem2) - 50);
						embIndex = Emblems.getIndex(of, Emblems.count16(of) + 49);
					} else {
						int rep = flagChooser.getFlag("Replace Emblem", 1);
						if (rep != -1) {
							Emblems.import16(of, rep - 50, of2, Emblems.getLoc(of2,
									emblem2) - 50);
							embIndex = Emblems.getIndex(of, rep);
						} else {
							embIndex = null;
						}
					}
				}
			}

			Clubs.importClub(of, t1, of2, t2);
			if (emblem2 >= 0 && emblem2 < 150) {
				Clubs.setEmblem(of, t1, embIndex);
			}
		}

		Kits.importKit(of, t1, of2, t2);

		for (int l = 0; l < 4; l++) {
			if (Kits.logoUsed(of2, t2, l)) {
				boolean dupe = false;
				for (int k = 0; !dupe && k < l; k++) {
					if (Kits.getLogo(of2, t2, l) == Kits.getLogo(of2, t2, k)) {
						dupe = true;
					}
				}
				if (!dupe) {
					byte targ = logoChooser.getFlag("Choose logo to replace",
							Logos.get(of2, Kits.getLogo(of2, t2, l), false));
					if (targ != 88) {
						Logos.importLogo(of2, Kits.getLogo(of2, t2, l), of,
								targ);
						for (int k = l; k < 4; k++) {
							if (Kits.getLogo(of2, t2, l) == Kits.getLogo(of2,
									t2, k)) {
								Kits.setLogo(of, t1, k, targ);
							}
						}
					} else {
						for (int k = l; k < 4; k++) {
							if (Kits.getLogo(of2, t2, l) == Kits.getLogo(of2,
									t2, k)) {
								Kits.setLogoUnused(of, t1, k);
							}
						}
					}
				}
			}
		}

		flagPan.refresh();
		imagePan.refresh();
		tran.refresh();
		refresh();
	}

}
