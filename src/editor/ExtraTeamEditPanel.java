package editor;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * Right-hand editor card and helper actions inside TeamPanel for PESLab6 Extra
 * Leagues and their External Teams (296..3193), supporting right-click actions
 * (Squad & numbers, Swap, Move to another league, Change emblem PNG, Export/Import
 * .pes6team, and Delete team).
 */
final class ExtraTeamEditPanel extends JPanel {

	private static final long serialVersionUID = 1L;
	private static final String MODE_LEAGUE = "league";
	private static final String MODE_TEAM = "team";

	private final OptionFile of;
	private final TeamPanel owner;
	private PesLab6Project project;
	private PesLab6Project.League currentLeague;
	private PesLab6Project.ExternalTeam currentExtTeam;
	private int currentTeamId = -1;

	private final CardLayout modeLayout = new CardLayout();
	private final JPanel modeCards = new JPanel(modeLayout);

	// League mode widgets
	private final JLabel lblLgTitle = new JLabel(" ");
	private final JTextField txtLgName = new JTextField(18);
	private final LogoBox lgLogoBox = new LogoBox();
	private final JLabel lblLgInfo = new JLabel(" ");

	// Team mode widgets
	private final JLabel lblTeamTitle = new JLabel(" ");
	private final LogoBox teamLogoBox = new LogoBox();
	private final JTextField txtTeamName = new JTextField(14);
	private final JTextField txtTeamShort = new JTextField(4);
	private final DefaultListModel<String> squadModel = new DefaultListModel<String>();
	private final JList<String> squadList = new JList<String>(squadModel);
	private final JButton btnTeamEmblem = new JButton("Emblem PNG...");
	private final JButton btnImportPkg = new JButton("Import .pes6team...");
	private final JButton btnExportPkg = new JButton("Export .pes6team...");
	private final JButton btnDeleteTeam = new JButton("Delete Team");
	private final JButton btnRenamePlayer = new JButton("Rename Player...");
	private final JButton btnChangeNum = new JButton("Change #...");
	private final JButton btnSaveTeam = new JButton("Save");

	private final JLabel lblStatus = new JLabel(" ");

	ExtraTeamEditPanel(OptionFile of, TeamPanel owner) {
		super(new BorderLayout(6, 6));
		this.of = of;
		this.owner = owner;
		setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

		modeCards.add(buildLeagueCard(), MODE_LEAGUE);
		modeCards.add(buildTeamCard(), MODE_TEAM);
		add(modeCards, BorderLayout.CENTER);
		add(lblStatus, BorderLayout.SOUTH);
	}

	private JPanel buildLeagueCard() {
		JPanel p = new JPanel();
		p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
		p.setBorder(BorderFactory.createTitledBorder("Extra League (PESLab6)"));

		lblLgTitle.setFont(lblLgTitle.getFont().deriveFont(Font.BOLD, 14f));
		lblLgTitle.setAlignmentX(LEFT_ALIGNMENT);
		p.add(lblLgTitle);

		JPanel r1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4));
		r1.setAlignmentX(LEFT_ALIGNMENT);
		r1.add(new JLabel("League name:"));
		r1.add(txtLgName);
		JButton bSaveName = new JButton("Save Name");
		r1.add(bSaveName);
		p.add(r1);

		JPanel r2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
		r2.setAlignmentX(LEFT_ALIGNMENT);
		r2.add(lgLogoBox);
		JButton bLogo = new JButton("Change Logo PNG...");
		r2.add(bLogo);
		p.add(r2);

		JPanel r3 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
		r3.setAlignmentX(LEFT_ALIGNMENT);
		JButton bAddTeam = new JButton("+ Add Team (22 Dummy players)");
		JButton bDelLg = new JButton("Delete Extra League");
		JButton bPublish = new JButton("Save & Publish Runtime");
		r3.add(bAddTeam);
		r3.add(bDelLg);
		r3.add(bPublish);
		p.add(r3);

		lblLgInfo.setAlignmentX(LEFT_ALIGNMENT);
		p.add(lblLgInfo);

		ActionListener saveLgName = new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (project == null || currentLeague == null) {
					return;
				}
				String name = txtLgName.getText().trim();
				if (name.isEmpty() || name.getBytes(StandardCharsets.UTF_8).length > PesLab6Project.MAX_LEAGUE_NAME_BYTES) {
					JOptionPane.showMessageDialog(ExtraTeamEditPanel.this,
							"League name must be 1..31 UTF-8 bytes.", "Extra League", JOptionPane.WARNING_MESSAGE);
					return;
				}
				currentLeague.name = name;
				saveAndRefresh(project, "Renamed extra league to '" + name + "' and published runtime.");
			}
		};
		bSaveName.addActionListener(saveLgName);
		txtLgName.addActionListener(saveLgName);

		bLogo.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				changeLeagueLogoAction(project, currentLeague);
			}
		});

		bAddTeam.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				addTeamToLeagueAction(project, currentLeague);
			}
		});

		bDelLg.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				deleteLeagueAction(project, currentLeague);
			}
		});

		bPublish.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				saveAndRefresh(project, "Saved and published runtime.");
			}
		});
		return p;
	}

	private JPanel buildTeamCard() {
		JPanel p = new JPanel(new BorderLayout(6, 6));
		p.setBorder(BorderFactory.createTitledBorder("Created / Extra League Team"));

		JPanel head = new JPanel();
		head.setLayout(new BoxLayout(head, BoxLayout.Y_AXIS));
		lblTeamTitle.setFont(lblTeamTitle.getFont().deriveFont(Font.BOLD, 13f));
		lblTeamTitle.setAlignmentX(LEFT_ALIGNMENT);
		head.add(lblTeamTitle);

		JPanel r1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
		r1.setAlignmentX(LEFT_ALIGNMENT);
		r1.add(teamLogoBox);
		r1.add(new JLabel("Name:"));
		r1.add(txtTeamName);
		r1.add(new JLabel("Short:"));
		r1.add(txtTeamShort);
		r1.add(btnSaveTeam);
		head.add(r1);

		JPanel r2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
		r2.setAlignmentX(LEFT_ALIGNMENT);
		r2.add(btnTeamEmblem);
		r2.add(btnImportPkg);
		r2.add(btnExportPkg);
		r2.add(btnDeleteTeam);
		head.add(r2);

		p.add(head, BorderLayout.NORTH);

		squadList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		JScrollPane sp = new JScrollPane(squadList);
		sp.setBorder(BorderFactory.createTitledBorder("Squad & Shirt Numbers"));
		p.add(sp, BorderLayout.CENTER);

		JPanel btns = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
		btns.add(btnRenamePlayer);
		btns.add(btnChangeNum);
		JButton bPublish = new JButton("Save & Publish Runtime");
		btns.add(bPublish);
		p.add(btns, BorderLayout.SOUTH);

		ActionListener saveTeam = new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (project == null || currentExtTeam == null) {
					return;
				}
				String name = txtTeamName.getText().trim();
				String sh = txtTeamShort.getText().trim().toUpperCase();
				if (name.isEmpty()) {
					return;
				}
				if (sh.length() > 3) {
					sh = sh.substring(0, 3);
				}
				currentExtTeam.name = name;
				currentExtTeam.shortName = sh.isEmpty() ? "DUM" : sh;
				saveAndRefresh(project, "Updated team '" + currentExtTeam.name + "' and published runtime.");
			}
		};
		btnSaveTeam.addActionListener(saveTeam);
		txtTeamName.addActionListener(saveTeam);

		btnTeamEmblem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				changeExternalTeamEmblemAction(project, currentExtTeam);
			}
		});
		btnImportPkg.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				importPes6TeamAction(project, currentExtTeam);
			}
		});
		btnExportPkg.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				exportPes6TeamAction(project, currentLeague, currentExtTeam);
			}
		});
		btnDeleteTeam.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				deleteExternalTeamAction(project, currentExtTeam);
			}
		});
		btnRenamePlayer.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				renameSelectedPlayer();
			}
		});
		btnChangeNum.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				changeSelectedPlayerNumber();
			}
		});
		bPublish.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				saveAndRefresh(project, "Saved and published runtime.");
			}
		});
		return p;
	}

	void showLeague(PesLab6Project proj, PesLab6Project.League lg) {
		this.project = proj;
		this.currentLeague = lg;
		this.currentExtTeam = null;
		this.currentTeamId = -1;
		lblLgTitle.setText(lg.name + "  [Extra League UID " + lg.uid + "]");
		txtLgName.setText(lg.name);
		lgLogoBox.setImage(loadImg(proj.resolveAssetFile(lg.logoRelative)));
		lblLgInfo.setText("Teams: " + lg.teamIds.size() + " / " + PesLab6Project.MAX_TEAMS_PER_LEAGUE);
		lblStatus.setText("Right-click any created team on the left for Import/Export/Move/Delete options.");
		modeLayout.show(modeCards, MODE_LEAGUE);
	}

	void showTeam(PesLab6Project proj, PesLab6Project.League lg, int teamId, PesLab6Project.ExternalTeam ext) {
		this.project = proj;
		this.currentLeague = lg;
		this.currentTeamId = teamId;
		this.currentExtTeam = ext;
		boolean isExt = ext != null;
		String name = proj.resolveTeamName(of, teamId, ext);
		lblTeamTitle.setText("[" + teamId + "] " + name + "  —  " + lg.name
				+ (isExt ? "  (Created Team)" : "  (Native Club assigned to Extra League)"));
		teamLogoBox.setImage(isExt ? loadImg(proj.resolveAssetFile(ext.logoRelative)) : null);
		txtTeamName.setText(name);
		txtTeamName.setEnabled(isExt);
		txtTeamShort.setText(isExt ? ext.shortName : "");
		txtTeamShort.setEnabled(isExt);
		btnSaveTeam.setEnabled(isExt);
		btnTeamEmblem.setEnabled(isExt);
		btnImportPkg.setEnabled(isExt);
		btnExportPkg.setEnabled(isExt);
		btnDeleteTeam.setEnabled(isExt);
		btnRenamePlayer.setEnabled(isExt);
		btnChangeNum.setEnabled(isExt);
		refreshSquadList();
		lblStatus.setText(isExt
				? "Right-click this team in the list for Squad, Import/Export .pes6team, Move, Swap, or Delete."
				: "Native club (64-203); right-click to open Squad & tactics or unassign from this extra league.");
		modeLayout.show(modeCards, MODE_TEAM);
	}

	// ---- Reusable actions invoked both from buttons and from TeamPanel right-click popup ----

	void openSquadDialogAction(PesLab6Project proj, PesLab6Project.League lg, PesLab6Project.ExternalTeam ext) {
		if (proj == null || ext == null) {
			return;
		}
		showTeam(proj, lg, ext.id, ext);
		JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(owner),
				"Squad & Numbers — " + ext.name + " [" + ext.id + "]");
		dlg.setModal(true);
		JPanel content = new JPanel(new BorderLayout(6, 6));
		content.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

		final DefaultListModel<String> dm = new DefaultListModel<String>();
		final JList<String> dl = new JList<String>(dm);
		final Runnable reload = new Runnable() {
			public void run() {
				dm.clear();
				for (int s = 0; s < 32; s++) {
					int pid = ext.roster[s];
					if (pid < 0) {
						continue;
					}
					PesLab6Project.ExternalPlayer ep = proj.findExternalPlayerById(pid);
					String pn = ep != null ? ep.name : ("Player " + pid);
					dm.addElement(String.format("#%02d  %-16s  [ID %d]",
							Integer.valueOf(ext.shirtNumber[s]), pn, Integer.valueOf(pid)));
				}
			}
		};
		reload.run();
		content.add(new JScrollPane(dl), BorderLayout.CENTER);

		JPanel btns = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
		JButton bRen = new JButton("Rename Player...");
		JButton bNum = new JButton("Change Shirt #...");
		JButton bAddP = new JButton("+ Add Dummy Player");
		JButton bClose = new JButton("Save & Close");
		btns.add(bRen);
		btns.add(bNum);
		btns.add(bAddP);
		btns.add(bClose);
		content.add(btns, BorderLayout.SOUTH);

		bRen.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				int slot = slotOfIndex(ext, dl.getSelectedIndex());
				if (slot < 0) {
					return;
				}
				int pid = ext.roster[slot];
				PesLab6Project.ExternalPlayer ep = proj.findExternalPlayerById(pid);
				String cur = ep != null ? ep.name : ("Dummy " + (slot + 1));
				String nv = JOptionPane.showInputDialog(dlg, "Player name (max 15 chars):", cur);
				if (nv != null && !nv.trim().isEmpty()) {
					if (ep == null) {
						ep = new PesLab6Project.ExternalPlayer(pid, nv.trim(),
								PesLab6Project.buildDummyPlayerRecord(nv.trim(), slot));
						proj.externalPlayers.add(ep);
					} else {
						ep.setName(nv.trim());
					}
					reload.run();
				}
			}
		});
		bNum.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				int slot = slotOfIndex(ext, dl.getSelectedIndex());
				if (slot < 0) {
					return;
				}
				String nv = JOptionPane.showInputDialog(dlg, "Shirt number (1-99):",
						String.valueOf(ext.shirtNumber[slot]));
				if (nv != null && !nv.trim().isEmpty()) {
					try {
						int num = Integer.parseInt(nv.trim());
						if (num >= 1 && num <= 99) {
							ext.shirtNumber[slot] = num;
							reload.run();
						}
					} catch (NumberFormatException ignored) {
					}
				}
			}
		});
		bAddP.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				for (int s = 0; s < 32; s++) {
					if (ext.roster[s] < 0) {
						int pid = proj.nextExternalPlayerId();
						if (pid < 0) {
							return;
						}
						String pn = "Dummy " + (s + 1);
						proj.externalPlayers.add(new PesLab6Project.ExternalPlayer(pid, pn,
								PesLab6Project.buildDummyPlayerRecord(pn, s)));
						ext.roster[s] = pid;
						ext.shirtNumber[s] = s + 1;
						reload.run();
						return;
					}
				}
				JOptionPane.showMessageDialog(dlg, "Squad already has 32 players.");
			}
		});
		bClose.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				dlg.dispose();
				saveAndRefresh(proj, "Saved squad changes for '" + ext.name + "' and published runtime.");
			}
		});

		dlg.setContentPane(content);
		dlg.setSize(440, 420);
		dlg.setLocationRelativeTo(owner);
		dlg.setVisible(true);
	}

	void changeExternalTeamEmblemAction(PesLab6Project proj, PesLab6Project.ExternalTeam ext) {
		if (proj == null || ext == null) {
			return;
		}
		JFileChooser ch = new JFileChooser(TeamTransfer.loadDirPref("lastDir.teamPng", "lastDir.leaguePng"));
		ch.setDialogTitle("Emblem for " + ext.name);
		ch.setFileFilter(new FileNameExtensionFilter("Images (PNG, JPG, GIF, BMP)", "png", "jpg", "jpeg", "gif", "bmp"));
		if (ch.showOpenDialog(owner) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		TeamTransfer.saveDirPref("lastDir.teamPng", ch.getSelectedFile().getParentFile());
		try {
			BufferedImage img = ImageIO.read(ch.getSelectedFile());
			if (img == null) {
				throw new Exception("Selected file is not an image.");
			}
			img = ImageTools.askBackground(owner, img, "Emblem for " + ext.name);
			if (img == null) {
				return;
			}
			proj.assignExternalTeamLogoImage(ext, img);
			saveAndRefresh(proj, "Updated emblem for '" + ext.name + "' and published runtime.");
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(owner, "Could not update emblem:\n" + ex.getMessage(),
					"Team Emblem", JOptionPane.ERROR_MESSAGE);
		}
	}

	void importPes6TeamAction(PesLab6Project proj, PesLab6Project.ExternalTeam ext) {
		if (proj == null || ext == null) {
			return;
		}
		JFileChooser ch = new JFileChooser(TeamTransfer.loadDirPref("lastDir.teamExport", "lastDir.of"));
		ch.setDialogTitle("Import .pes6team into " + ext.name + " [" + ext.id + "]");
		ch.setFileFilter(new FileNameExtensionFilter("PES 6 team (*.pes6team)", "pes6team"));
		if (ch.showOpenDialog(owner) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		TeamTransfer.saveDirPref("lastDir.teamExport", ch.getSelectedFile().getParentFile());
		try {
			proj.useOption(of);
			int count = proj.importPes6TeamIntoExternal(ext, ch.getSelectedFile());
			saveAndRefresh(proj, "Imported '" + ext.name + "' (" + count + " players) and published runtime.");
			JOptionPane.showMessageDialog(owner,
					"Imported '" + ext.name + "' (" + count + " players + emblem) into external team ID " + ext.id + ".\n" + proj.lastImportNote,
					"Import Team", JOptionPane.INFORMATION_MESSAGE);
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(owner, "Could not import .pes6team:\n" + ex.getMessage(),
					"Import Team", JOptionPane.ERROR_MESSAGE);
		}
	}

	void exportPes6TeamAction(PesLab6Project proj, PesLab6Project.League lg, PesLab6Project.ExternalTeam ext) {
		if (proj == null || ext == null) {
			return;
		}
		JFileChooser ch = new JFileChooser(TeamTransfer.loadDirPref("lastDir.teamExport", "lastDir.of"));
		ch.setDialogTitle("Export " + ext.name);
		ch.setFileFilter(new FileNameExtensionFilter("PES 6 team (*.pes6team)", "pes6team"));
		ch.setSelectedFile(new File(ch.getCurrentDirectory(), TeamTransfer.ascii(ext.name) + ".pes6team"));
		if (ch.showSaveDialog(owner) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		File out = ch.getSelectedFile();
		if (!out.getName().toLowerCase().endsWith(".pes6team")) {
			out = new File(out.getParentFile(), out.getName() + ".pes6team");
		}
		TeamTransfer.saveDirPref("lastDir.teamExport", out.getParentFile());
		try {
			proj.useOption(of);
			int count = proj.exportExternalTeamAsPes6Team(ext, lg, out);
			JOptionPane.showMessageDialog(owner,
					"Exported '" + ext.name + "' (" + count + " players) to:\n" + out.getAbsolutePath(),
					"Export Team", JOptionPane.INFORMATION_MESSAGE);
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(owner, "Could not export team:\n" + ex.getMessage(),
					"Export Team", JOptionPane.ERROR_MESSAGE);
		}
	}

	void moveExternalTeamToLeagueAction(PesLab6Project proj, PesLab6Project.League fromLg, PesLab6Project.ExternalTeam ext) {
		if (proj == null || ext == null) {
			return;
		}
		List<PesLab6Project.League> targets = new ArrayList<PesLab6Project.League>();
		List<String> labels = new ArrayList<String>();
		for (int i = 0; i < proj.leagues.size(); i++) {
			PesLab6Project.League lg = proj.leagues.get(i);
			if (fromLg != null && lg.uid == fromLg.uid) {
				continue;
			}
			if (lg.teamIds.size() >= PesLab6Project.MAX_TEAMS_PER_LEAGUE) {
				continue;
			}
			targets.add(lg);
			labels.add("#" + (i + 1) + " " + lg.name + " (" + lg.teamIds.size() + "/40)");
		}
		if (targets.isEmpty()) {
			JOptionPane.showMessageDialog(owner, "No other leagues with free slots available.");
			return;
		}
		Object picked = JOptionPane.showInputDialog(owner,
				"Move '" + ext.name + "' to league:", "Move to another league",
				JOptionPane.PLAIN_MESSAGE, null, labels.toArray(), labels.get(0));
		if (picked == null) {
			return;
		}
		int idx = labels.indexOf(picked);
		if (idx < 0) {
			return;
		}
		PesLab6Project.League dst = targets.get(idx);
		for (int i = 0; i < proj.leagues.size(); i++) {
			proj.leagues.get(i).teamIds.remove(Integer.valueOf(ext.id));
		}
		dst.teamIds.add(Integer.valueOf(ext.id));
		ext.leagueUid = dst.uid;
		saveAndRefresh(proj, "Moved '" + ext.name + "' to '" + dst.name + "' and published runtime.");
	}

	void swapOrderInExtraLeagueAction(PesLab6Project proj, PesLab6Project.League lg, int teamId) {
		if (proj == null || lg == null || lg.teamIds.size() < 2) {
			return;
		}
		List<Integer> others = new ArrayList<Integer>();
		List<String> labels = new ArrayList<String>();
		int myIdx = lg.teamIds.indexOf(Integer.valueOf(teamId));
		if (myIdx < 0) {
			return;
		}
		for (int i = 0; i < lg.teamIds.size(); i++) {
			int tid = lg.teamIds.get(i).intValue();
			if (tid == teamId) {
				continue;
			}
			others.add(Integer.valueOf(i));
			labels.add("#" + (i + 1) + " " + proj.resolveTeamName(of, tid, proj.findExternalTeamById(tid)));
		}
		Object picked = JOptionPane.showInputDialog(owner,
				"Swap position inside '" + lg.name + "' with:", "Swap slot",
				JOptionPane.PLAIN_MESSAGE, null, labels.toArray(), labels.get(0));
		if (picked == null) {
			return;
		}
		int idx = labels.indexOf(picked);
		if (idx < 0) {
			return;
		}
		int otherPos = others.get(idx).intValue();
		Integer tmp = lg.teamIds.get(myIdx);
		lg.teamIds.set(myIdx, lg.teamIds.get(otherPos));
		lg.teamIds.set(otherPos, tmp);
		saveAndRefresh(proj, "Swapped team order in '" + lg.name + "' and published runtime.");
	}

	void deleteExternalTeamAction(PesLab6Project proj, PesLab6Project.ExternalTeam ext) {
		if (proj == null || ext == null) {
			return;
		}
		if (JOptionPane.showConfirmDialog(owner,
				"Permanently delete created team '" + ext.name + "' [ID " + ext.id + "] and its exclusive players?",
				"Delete Team", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) {
			return;
		}
		String deletedName = ext.name;
		proj.deleteExternalTeam(ext.id);
		saveAndRefresh(proj, "Deleted team '" + deletedName + "' and published runtime.");
	}

	void unassignNativeFromExtraLeagueAction(PesLab6Project proj, PesLab6Project.League lg, int teamId) {
		if (proj == null || lg == null) {
			return;
		}
		lg.teamIds.remove(Integer.valueOf(teamId));
		saveAndRefresh(proj, "Unassigned club [" + teamId + "] from '" + lg.name + "'.");
	}

	void addTeamToLeagueAction(PesLab6Project proj, PesLab6Project.League lg) {
		if (proj == null || lg == null) {
			return;
		}
		String sug = "Dummy FC " + (lg.teamIds.size() + 1);
		Object in = JOptionPane.showInputDialog(owner,
				"New external team name (creates default emblem + 22 Dummy players with numbers 1-22):",
				"Add Team to " + lg.name, JOptionPane.PLAIN_MESSAGE, null, null, sug);
		if (in == null) {
			return;
		}
		try {
			PesLab6Project.ExternalTeam t = proj.createDefaultExternalTeam(lg, in.toString().trim(), null);
			saveAndRefresh(proj, "Added team [" + t.id + "] " + t.name + " (22 Dummy players) & published.");
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(owner, "Error: " + ex.getMessage());
		}
	}

	/** Non-interactive: creates a new external team in lg and imports a .pes6team file into it. Does not publish. */
	int importFileAsNewTeam(PesLab6Project proj, PesLab6Project.League lg, File pes6team) throws Exception {
		PesLab6Project.ExternalTeam t = proj.createDefaultExternalTeam(lg, "Imported team", null);
		try {
			proj.useOption(of);
			return proj.importPes6TeamIntoExternal(t, pes6team);
		} catch (Exception ex) {
			proj.deleteExternalTeam(t.id);
			throw ex;
		}
	}

	/** Saves, publishes and refreshes after importFileAsNewTeam calls. */
	void finishExtraImport(PesLab6Project proj, String msg) {
		saveAndRefresh(proj, msg);
	}

	/** Imports a .pes6team package as a NEW external team of an extra league. */
	void importNewTeamIntoLeagueAction(PesLab6Project proj, PesLab6Project.League lg) {
		if (proj == null || lg == null) {
			return;
		}
		if (lg.teamIds.size() >= PesLab6Project.MAX_TEAMS_PER_LEAGUE) {
			JOptionPane.showMessageDialog(owner, "League '" + lg.name + "' already has "
					+ PesLab6Project.MAX_TEAMS_PER_LEAGUE + " teams.");
			return;
		}
		JFileChooser ch = new JFileChooser(TeamTransfer.loadDirPref("lastDir.teamExport", "lastDir.of"));
		ch.setDialogTitle("Import .pes6team as a new team in " + lg.name);
		ch.setFileFilter(new FileNameExtensionFilter("PES 6 team (*.pes6team)", "pes6team"));
		if (ch.showOpenDialog(owner) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		TeamTransfer.saveDirPref("lastDir.teamExport", ch.getSelectedFile().getParentFile());
		try {
			PesLab6Project.ExternalTeam t = proj.createDefaultExternalTeam(lg, "Imported team", null);
			int count;
			try {
				proj.useOption(of);
				count = proj.importPes6TeamIntoExternal(t, ch.getSelectedFile());
			} catch (Exception ex) {
				proj.deleteExternalTeam(t.id);
				throw ex;
			}
			saveAndRefresh(proj, "Imported '" + t.name + "' (" + count + " players) into '" + lg.name + "' and published runtime.");
			JOptionPane.showMessageDialog(owner, "Imported '" + t.name + "' (" + count + " players + emblem) as new team ID "
					+ t.id + " in '" + lg.name + "'.\n" + proj.lastImportNote, "Import Team", JOptionPane.INFORMATION_MESSAGE);
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(owner, "Could not import .pes6team:\n" + ex.getMessage(),
					"Import Team", JOptionPane.ERROR_MESSAGE);
		}
	}

	/** Imports a .pes6league pack as new external teams (each with its players and emblem) into an extra league. */
	void importLeaguePackAction(PesLab6Project proj, PesLab6Project.League lg) {
		if (proj == null || lg == null) {
			return;
		}
		JFileChooser ch = new JFileChooser(TeamTransfer.loadDirPref("lastDir.teamExport", "lastDir.of"));
		ch.setDialogTitle("Import league pack (.pes6league) into " + lg.name);
		ch.setFileFilter(new FileNameExtensionFilter("PES 6 League Pack (*.pes6league)", "pes6league"));
		if (ch.showOpenDialog(owner) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		File pack = ch.getSelectedFile();
		TeamTransfer.saveDirPref("lastDir.teamExport", pack.getParentFile());
		try {
			java.util.Properties meta = LeaguePackIO.readLeagueMeta(pack);
			if (!"PES6.LeaguePack.v1".equals(meta.getProperty("format", ""))) {
				throw new Exception("Unsupported league pack format: " + meta.getProperty("format", "(none)"));
			}
			int count = Integer.parseInt(meta.getProperty("club.count", "0"));
			int room = PesLab6Project.MAX_TEAMS_PER_LEAGUE - lg.teamIds.size();
			int todo = Math.min(count, room);
			if (todo <= 0) {
				throw new Exception("League '" + lg.name + "' is full (" + PesLab6Project.MAX_TEAMS_PER_LEAGUE + " teams).");
			}
			if (JOptionPane.showConfirmDialog(owner,
					"Import " + todo + " of " + count + " team(s) from '" + meta.getProperty("league.name", pack.getName())
							+ "' as NEW external teams in '" + lg.name + "'?\nExisting teams are kept.",
					"Import League Pack", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) {
				return;
			}
			int done = 0;
			int players = 0;
			proj.nativeImportedTotal = 0;
			for (int i = 0; i < count && done < todo; i++) {
				String entry = meta.getProperty("club." + i + ".file");
				if (entry == null) {
					continue;
				}
				File tmp = LeaguePackIO.extractZipEntry(pack, entry);
				if (tmp == null) {
					continue;
				}
				try {
					PesLab6Project.ExternalTeam t = proj.createDefaultExternalTeam(lg,
							meta.getProperty("club." + i + ".name", "Team " + (i + 1)), null);
					proj.useOption(of);
					players += proj.importPes6TeamIntoExternal(t, tmp);
					done++;
				} finally {
					tmp.delete();
				}
			}
			saveAndRefresh(proj, "Imported " + done + " team(s) into '" + lg.name + "' and published runtime.");
			JOptionPane.showMessageDialog(owner, "Imported " + done + " of " + count + " team(s) (" + players
					+ " players) into '" + lg.name + "'."
					+ (proj.nativeImportedTotal > 0 ? "\n\n" + proj.nativeImportedTotal
					+ " player(s) were written as native Option File players: use File > Save to save the Option File." : ""),
					"Import League Pack", JOptionPane.INFORMATION_MESSAGE);
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(owner, "Could not import league pack:\n" + ex.getMessage(),
					"Import League Pack", JOptionPane.ERROR_MESSAGE);
		}
	}

	/** Exports every team of an extra league (external and native) as a .pes6league pack. */
	void exportLeaguePackAction(PesLab6Project proj, PesLab6Project.League lg) {
		if (proj == null || lg == null || lg.teamIds.isEmpty()) {
			return;
		}
		JFileChooser ch = new JFileChooser(TeamTransfer.loadDirPref("lastDir.teamExport", "lastDir.of"));
		ch.setDialogTitle("Export league pack: " + lg.name);
		ch.setFileFilter(new FileNameExtensionFilter("PES 6 League Pack (*.pes6league)", "pes6league"));
		ch.setSelectedFile(new File(ch.getCurrentDirectory(), TeamTransfer.ascii(lg.name) + ".pes6league"));
		if (ch.showSaveDialog(owner) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		File out = ch.getSelectedFile();
		if (!out.getName().toLowerCase().endsWith(".pes6league")) {
			out = new File(out.getParentFile(), out.getName() + ".pes6league");
		}
		TeamTransfer.saveDirPref("lastDir.teamExport", out.getParentFile());
		try {
			java.util.Properties meta = new java.util.Properties();
			meta.setProperty("format", "PES6.LeaguePack.v1");
			meta.setProperty("league.name", lg.name);
			java.util.zip.ZipOutputStream zos = new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(out));
			int n = 0;
			try {
				for (int k = 0; k < lg.teamIds.size(); k++) {
					int tid = lg.teamIds.get(k).intValue();
					PesLab6Project.ExternalTeam ext = proj.findExternalTeamById(tid);
					String name = proj.resolveTeamName(of, tid, ext);
					File tmp = File.createTempFile("pes6team_", ".pes6team");
					try {
						if (ext != null) {
							proj.useOption(of);
							proj.exportExternalTeamAsPes6Team(ext, lg, tmp);
						} else if (tid >= PesLab6Project.MIN_NATIVE_CLUB_ID && tid <= PesLab6Project.MAX_NATIVE_CLUB_ID) {
							TeamTransfer.export(of, tid - PesLab6Project.MIN_NATIVE_CLUB_ID, tmp);
						} else {
							continue;
						}
						String entry = String.format("clubs/%02d_%s.pes6team", Integer.valueOf(n),
								name.replaceAll("[^A-Za-z0-9_-]+", "_"));
						meta.setProperty("club." + n + ".name", name);
						meta.setProperty("club." + n + ".file", entry);
						zos.putNextEntry(new java.util.zip.ZipEntry(entry));
						LeaguePackIO.copyFileToStream(tmp, zos);
						zos.closeEntry();
						n++;
					} finally {
						tmp.delete();
					}
				}
				meta.setProperty("club.count", String.valueOf(n));
				zos.putNextEntry(new java.util.zip.ZipEntry("league.properties"));
				java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
				meta.store(baos, "PES 6 Editor AIo League Pack");
				zos.write(baos.toByteArray());
				zos.closeEntry();
			} finally {
				zos.close();
			}
			JOptionPane.showMessageDialog(owner, "Exported " + n + " team(s) to:\n" + out.getAbsolutePath(),
					"Export League Pack", JOptionPane.INFORMATION_MESSAGE);
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(owner, "Could not export league pack:\n" + ex.getMessage(),
					"Export League Pack", JOptionPane.ERROR_MESSAGE);
		}
	}

	void sortExtraLeagueAction(final PesLab6Project proj, PesLab6Project.League lg) {
		if (proj == null || lg == null || lg.teamIds.size() < 2) {
			return;
		}
		Collections.sort(lg.teamIds, new Comparator<Integer>() {
			public int compare(Integer a, Integer b) {
				String na = proj.resolveTeamName(of, a.intValue(), proj.findExternalTeamById(a.intValue()));
				String nb = proj.resolveTeamName(of, b.intValue(), proj.findExternalTeamById(b.intValue()));
				return na.compareToIgnoreCase(nb);
			}
		});
		saveAndRefresh(proj, "Sorted '" + lg.name + "' A-Z and published runtime.");
	}

	void changeLeagueLogoAction(PesLab6Project proj, PesLab6Project.League lg) {
		if (proj == null || lg == null) {
			return;
		}
		JFileChooser ch = new JFileChooser(TeamTransfer.loadDirPref("lastDir.leaguePng", "lastDir.teamPng"));
		ch.setFileFilter(new FileNameExtensionFilter("Images (PNG, JPG, GIF, BMP)", "png", "jpg", "jpeg", "gif", "bmp"));
		if (ch.showOpenDialog(owner) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		TeamTransfer.saveDirPref("lastDir.leaguePng", ch.getSelectedFile().getParentFile());
		try {
			proj.assignLeagueLogo(lg, ch.getSelectedFile());
			saveAndRefresh(proj, "Updated logo for '" + lg.name + "' and published runtime.");
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(owner, "Logo error: " + ex.getMessage());
		}
	}

	void deleteLeagueAction(PesLab6Project proj, PesLab6Project.League lg) {
		if (proj == null || lg == null) {
			return;
		}
		if (lg.original || lg.uid < 8) {
			JOptionPane.showMessageDialog(owner, "Native leagues (UID 0..7) cannot be deleted.");
			return;
		}
		if (JOptionPane.showConfirmDialog(owner,
				"Delete extra league '" + lg.name + "' and all external teams inside it?",
				"Delete Extra League", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) {
			return;
		}
		List<Integer> copy = new ArrayList<Integer>(lg.teamIds);
		for (int i = 0; i < copy.size(); i++) {
			int tid = copy.get(i).intValue();
			if (tid >= PesLab6Project.MIN_EXTERNAL_ID && tid <= PesLab6Project.MAX_EXTERNAL_ID) {
				proj.deleteExternalTeam(tid);
			}
		}
		proj.leagues.remove(lg);
		saveAndRefresh(proj, "Deleted extra league '" + lg.name + "' and published runtime.");
	}

	private void refreshSquadList() {
		squadModel.clear();
		if (currentExtTeam == null || project == null) {
			return;
		}
		for (int s = 0; s < 32; s++) {
			int pid = currentExtTeam.roster[s];
			if (pid < 0) {
				continue;
			}
			PesLab6Project.ExternalPlayer ep = project.findExternalPlayerById(pid);
			String pName = ep != null ? ep.name : ("Player " + pid);
			int num = currentExtTeam.shirtNumber[s];
			squadModel.addElement(String.format("#%02d  %-16s  [ID %d]", Integer.valueOf(num), pName, Integer.valueOf(pid)));
		}
	}

	private static int slotOfIndex(PesLab6Project.ExternalTeam ext, int listIdx) {
		if (ext == null || listIdx < 0) {
			return -1;
		}
		int seen = 0;
		for (int s = 0; s < 32; s++) {
			if (ext.roster[s] >= 0) {
				if (seen == listIdx) {
					return s;
				}
				seen++;
			}
		}
		return -1;
	}

	private void renameSelectedPlayer() {
		int slot = slotOfIndex(currentExtTeam, squadList.getSelectedIndex());
		if (slot < 0 || currentExtTeam == null || project == null) {
			return;
		}
		int pid = currentExtTeam.roster[slot];
		PesLab6Project.ExternalPlayer ep = project.findExternalPlayerById(pid);
		String cur = ep != null ? ep.name : ("Dummy " + (slot + 1));
		String res = JOptionPane.showInputDialog(this, "New player name (max 15 chars):", cur);
		if (res == null || res.trim().isEmpty()) {
			return;
		}
		if (ep == null) {
			ep = new PesLab6Project.ExternalPlayer(pid, res.trim(), PesLab6Project.buildDummyPlayerRecord(res.trim(), slot));
			project.externalPlayers.add(ep);
		} else {
			ep.setName(res.trim());
		}
		refreshSquadList();
		lblStatus.setText("Renamed player #" + currentExtTeam.shirtNumber[slot] + " to '" + ep.name + "'. Click Save & Publish.");
	}

	private void changeSelectedPlayerNumber() {
		int slot = slotOfIndex(currentExtTeam, squadList.getSelectedIndex());
		if (slot < 0 || currentExtTeam == null) {
			return;
		}
		String res = JOptionPane.showInputDialog(this, "Shirt number (1-99):",
				String.valueOf(currentExtTeam.shirtNumber[slot]));
		if (res == null || res.trim().isEmpty()) {
			return;
		}
		try {
			int num = Integer.parseInt(res.trim());
			if (num < 1 || num > 99) {
				throw new NumberFormatException();
			}
			currentExtTeam.shirtNumber[slot] = num;
			refreshSquadList();
			lblStatus.setText("Updated shirt number to #" + num + ". Click Save & Publish.");
		} catch (NumberFormatException ex) {
			JOptionPane.showMessageDialog(this, "Enter a number between 1 and 99.");
		}
	}

	private void saveAndRefresh(PesLab6Project proj, String okMsg) {
		if (proj == null) {
			return;
		}
		try {
			proj.saveAndPublish(of);
			lblStatus.setText(okMsg);
			owner.refreshKeepSelection();
			if (owner.onExtraProjectChanged != null) {
				owner.onExtraProjectChanged.run();
			}
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(owner, "Save & Publish failed:\n" + ex.getMessage(),
					"Extra League", JOptionPane.ERROR_MESSAGE);
		}
	}

	private static BufferedImage loadImg(File f) {
		if (f == null || !f.isFile()) {
			return null;
		}
		try {
			return ImageIO.read(f);
		} catch (Exception ignored) {
			return null;
		}
	}

	private static class LogoBox extends JPanel {
		private static final long serialVersionUID = 1L;
		private BufferedImage img;

		LogoBox() {
			setPreferredSize(new Dimension(52, 52));
			setBorder(BorderFactory.createLineBorder(Color.GRAY));
		}

		void setImage(BufferedImage i) {
			img = i;
			repaint();
		}

		protected void paintComponent(Graphics g) {
			super.paintComponent(g);
			for (int y = 0; y < getHeight(); y += 8) {
				for (int x = 0; x < getWidth(); x += 8) {
					g.setColor(((x + y) / 8) % 2 == 0 ? new Color(215, 215, 215) : new Color(242, 242, 242));
					g.fillRect(x, y, 8, 8);
				}
			}
			if (img != null) {
				double k = Math.min((getWidth() - 4) / (double) img.getWidth(),
						(getHeight() - 4) / (double) img.getHeight());
				int w = Math.max(1, (int) (img.getWidth() * k));
				int h = Math.max(1, (int) (img.getHeight() * k));
				g.drawImage(img, (getWidth() - w) / 2, (getHeight() - h) / 2, w, h, null);
			}
		}
	}
}
