package editor;

import java.awt.BorderLayout;
import java.awt.CardLayout;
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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.ListSelectionModel;
import javax.swing.event.TreeSelectionEvent;
import javax.swing.event.TreeSelectionListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;

/**
 * PESLab6-style Extra Leagues manager embedded inside the League/Cup tab.
 * Lets the user add up to 64 leagues, group them into countries, assign logos,
 * toggle League Mode visibility, assign native (64..203) or external (296..3193)
 * clubs, install the PESLab6 runtime from PESLab6_Contenido.pak, publish runtime/,
 * and launch the game with PESLab6 Play.exe.
 */
public class ExtraLeaguesPanel extends JPanel {

	private static final long serialVersionUID = 1L;
	private static final String CARD_EMPTY = "empty";
	private static final String CARD_LEAGUE = "league";
	private static final String CARD_COUNTRY = "country";

	private final OptionFile of;
	private PesLab6Project project;
	private File gameDir;
	private File gameExe;
	private boolean dirty;
	private boolean updatingUi;
	Runnable onProjectSaved;

	private final JLabel lblRuntime = new JLabel("Runtime: Not checked");
	private final JButton btnInstallRuntime = new JButton("Install Runtime (.pak)...");
	private final JButton btnSavePublish = new JButton("Save & Publish");
	private final JButton btnPlay = new JButton("Play with new exe");

	private final JLabel lblCount = new JLabel("Leagues: 0 / 64");
	private final DefaultMutableTreeNode rootNode = new DefaultMutableTreeNode("Leagues");
	private final DefaultTreeModel treeModel = new DefaultTreeModel(rootNode);
	private final JTree tree = new JTree(treeModel);

	private final CardLayout detailCards = new CardLayout();
	private final JPanel detailPanel = new JPanel(detailCards);

	// League detail widgets
	private PesLab6Project.League selectedLeague;
	private final JLabel lblLeagueTitle = new JLabel(" ");
	private final JTextField txtLeagueName = new JTextField(20);
	private final JComboBox<Object> cmbCountry = new JComboBox<Object>();
	private final JCheckBox chkLeagueMode = new JCheckBox("Show in League Mode", true);
	private final LogoPreviewBox leagueLogoBox = new LogoPreviewBox();
	private final JLabel lblTeamsHeader = new JLabel("Teams (0 / 40):");
	private final DefaultListModel<String> teamsModel = new DefaultListModel<String>();
	private final JList<String> teamsList = new JList<String>(teamsModel);

	// Country detail widgets
	private PesLab6Project.Country selectedCountry;
	private final JLabel lblCountryTitle = new JLabel(" ");
	private final JTextField txtCountryName = new JTextField(20);
	private final LogoPreviewBox countryLogoBox = new LogoPreviewBox();
	private final JLabel lblCountryLeagues = new JLabel(" ");

	private final JLabel status = new JLabel("Open an Option File to manage extra leagues.");

	public ExtraLeaguesPanel(OptionFile of) {
		super(new BorderLayout(6, 6));
		this.of = of;
		setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));

		// Top bar: Runtime status + actions
		JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
		lblRuntime.setFont(lblRuntime.getFont().deriveFont(Font.BOLD));
		top.add(lblRuntime);
		top.add(btnInstallRuntime);
		top.add(btnSavePublish);
		top.add(btnPlay);
		add(top, BorderLayout.NORTH);

		// Left panel: Countries & Leagues tree
		JPanel left = new JPanel(new BorderLayout(4, 4));
		left.setPreferredSize(new Dimension(270, 440));
		lblCount.setBorder(BorderFactory.createEmptyBorder(0, 2, 0, 2));
		left.add(lblCount, BorderLayout.NORTH);

		tree.setRootVisible(false);
		tree.setShowsRootHandles(true);
		tree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
		tree.setCellRenderer(new TreeRenderer());
		JScrollPane treeScroll = new JScrollPane(tree);
		treeScroll.setBorder(BorderFactory.createTitledBorder("Countries & Leagues"));
		left.add(treeScroll, BorderLayout.CENTER);

		JPanel treeBtns = new JPanel(new GridLayout(2, 3, 3, 3));
		JButton bAddLeague = new JButton("+ League");
		JButton bAddCountry = new JButton("+ Country");
		JButton bDelete = new JButton("Delete");
		JButton bUp = new JButton("Up");
		JButton bDown = new JButton("Down");
		JButton bReload = new JButton("Reload");
		treeBtns.add(bAddLeague);
		treeBtns.add(bAddCountry);
		treeBtns.add(bDelete);
		treeBtns.add(bUp);
		treeBtns.add(bDown);
		treeBtns.add(bReload);
		left.add(treeBtns, BorderLayout.SOUTH);
		add(left, BorderLayout.WEST);

		// Right panel: detail cards
		detailPanel.add(buildEmptyCard(), CARD_EMPTY);
		detailPanel.add(buildLeagueCard(), CARD_LEAGUE);
		detailPanel.add(buildCountryCard(), CARD_COUNTRY);
		detailCards.show(detailPanel, CARD_EMPTY);
		add(detailPanel, BorderLayout.CENTER);

		add(status, BorderLayout.SOUTH);

		// Wire listeners
		tree.addTreeSelectionListener(new TreeSelectionListener() {
			public void valueChanged(TreeSelectionEvent e) {
				if (!updatingUi) {
					onTreeSelectionChanged();
				}
			}
		});
		bAddLeague.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				addLeague();
			}
		});
		bAddCountry.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				addCountry();
			}
		});
		bDelete.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				deleteSelected();
			}
		});
		bUp.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				moveSelectedLeague(-1);
			}
		});
		bDown.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				moveSelectedLeague(1);
			}
		});
		bReload.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				refresh();
			}
		});
		btnInstallRuntime.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				installRuntime();
			}
		});
		btnSavePublish.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				saveAndPublish();
			}
		});
		btnPlay.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				playWithNewExe();
			}
		});
	}

	private JPanel buildEmptyCard() {
		JPanel p = new JPanel(new BorderLayout());
		p.setBorder(BorderFactory.createTitledBorder("Extra Leagues (PESLab6+)"));
		JLabel lbl = new JLabel("<html><div style='width:380px;padding:12px'>"
				+ "<b>Add up to 64 leagues to PES 6</b><br><br>"
				+ "1. Select a league on the left, or click <b>+ League</b> / <b>+ Country</b>.<br>"
				+ "2. Assign native clubs (64-203) or create new external teams (296-3193), set a PNG logo, and toggle League Mode.<br>"
				+ "3. Click <b>Save &amp; Publish</b> to export <code>.peslab6/PESLab6_Data/runtime/</code>.<br>"
				+ "4. If this patch does not have the PESLab6 runtime yet, click <b>Install Runtime (.pak)...</b> "
				+ "and select <code>PESLab6_Contenido.pak</code>, then launch via <b>Play PESLab6</b>."
				+ "</div></html>");
		lbl.setVerticalAlignment(javax.swing.SwingConstants.TOP);
		p.add(lbl, BorderLayout.CENTER);
		return p;
	}

	private JPanel buildLeagueCard() {
		JPanel p = new JPanel(new BorderLayout(6, 6));
		p.setBorder(BorderFactory.createTitledBorder("Selected League"));

		JPanel form = new JPanel();
		form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));

		lblLeagueTitle.setFont(lblLeagueTitle.getFont().deriveFont(Font.BOLD, 14f));
		lblLeagueTitle.setAlignmentX(LEFT_ALIGNMENT);
		form.add(lblLeagueTitle);

		JPanel nameRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
		nameRow.setAlignmentX(LEFT_ALIGNMENT);
		nameRow.add(new JLabel("Name:"));
		nameRow.add(txtLeagueName);
		JButton bApplyName = new JButton("Apply");
		nameRow.add(bApplyName);
		form.add(nameRow);

		JPanel countryRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
		countryRow.setAlignmentX(LEFT_ALIGNMENT);
		countryRow.add(new JLabel("Country:"));
		cmbCountry.setPreferredSize(new Dimension(170, 24));
		countryRow.add(cmbCountry);
		countryRow.add(chkLeagueMode);
		form.add(countryRow);

		JPanel logoRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
		logoRow.setAlignmentX(LEFT_ALIGNMENT);
		logoRow.add(leagueLogoBox);
		JButton bChangeLogo = new JButton("Change Logo PNG...");
		JButton bClearLogo = new JButton("Clear");
		logoRow.add(bChangeLogo);
		logoRow.add(bClearLogo);
		form.add(logoRow);

		p.add(form, BorderLayout.NORTH);

		// Teams list inside the selected league
		JPanel teamsPane = new JPanel(new BorderLayout(4, 4));
		teamsPane.add(lblTeamsHeader, BorderLayout.NORTH);
		teamsList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		teamsPane.add(new JScrollPane(teamsList), BorderLayout.CENTER);

		JPanel teamBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
		JButton bAddNative = new JButton("+ Native Club...");
		JButton bAddExt = new JButton("+ New Team (296+)...");
		JButton bRemTeam = new JButton("Remove");
		JButton bDelTeam = new JButton("Delete Team");
		JButton bTeamUp = new JButton("Up");
		JButton bTeamDown = new JButton("Down");
		teamBtns.add(bAddNative);
		teamBtns.add(bAddExt);
		teamBtns.add(bRemTeam);
		teamBtns.add(bDelTeam);
		teamBtns.add(bTeamUp);
		teamBtns.add(bTeamDown);
		teamsPane.add(teamBtns, BorderLayout.SOUTH);
		p.add(teamsPane, BorderLayout.CENTER);

		ActionListener applyName = new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				applyLeagueName();
			}
		};
		bApplyName.addActionListener(applyName);
		txtLeagueName.addActionListener(applyName);
		cmbCountry.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (!updatingUi && selectedLeague != null) {
					Object sel = cmbCountry.getSelectedItem();
					int newUid = (sel instanceof PesLab6Project.Country) ? ((PesLab6Project.Country) sel).uid : 0;
					if (selectedLeague.countryUid != newUid) {
						selectedLeague.countryUid = newUid;
						markDirty("Assigned '" + selectedLeague.name + "' to country.");
						rebuildTree(selectedLeague);
					}
				}
			}
		});
		chkLeagueMode.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (!updatingUi && selectedLeague != null) {
					selectedLeague.showInLeagueMode = chkLeagueMode.isSelected();
					markDirty("Updated League Mode visibility for '" + selectedLeague.name + "'.");
				}
			}
		});
		bChangeLogo.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				changeLeagueLogo();
			}
		});
		bClearLogo.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (selectedLeague != null) {
					selectedLeague.logoRelative = "";
					leagueLogoBox.setImage(null);
					markDirty("Cleared logo for '" + selectedLeague.name + "'.");
				}
			}
		});
		bAddNative.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				addNativeClubToLeague();
			}
		});
		bAddExt.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				addExternalTeamToLeague();
			}
		});
		bRemTeam.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				removeSelectedTeamFromLeague();
			}
		});
		bDelTeam.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				deleteSelectedExternalTeam();
			}
		});
		bTeamUp.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				moveSelectedTeamInLeague(-1);
			}
		});
		bTeamDown.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				moveSelectedTeamInLeague(1);
			}
		});
		return p;
	}

	private JPanel buildCountryCard() {
		JPanel p = new JPanel(new BorderLayout(6, 6));
		p.setBorder(BorderFactory.createTitledBorder("Selected Country"));

		JPanel form = new JPanel();
		form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));

		lblCountryTitle.setFont(lblCountryTitle.getFont().deriveFont(Font.BOLD, 14f));
		lblCountryTitle.setAlignmentX(LEFT_ALIGNMENT);
		form.add(lblCountryTitle);

		JPanel nameRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
		nameRow.setAlignmentX(LEFT_ALIGNMENT);
		nameRow.add(new JLabel("Country Name:"));
		nameRow.add(txtCountryName);
		JButton bApply = new JButton("Apply");
		nameRow.add(bApply);
		form.add(nameRow);

		JPanel logoRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
		logoRow.setAlignmentX(LEFT_ALIGNMENT);
		logoRow.add(countryLogoBox);
		JButton bChangeLogo = new JButton("Change Flag PNG...");
		JButton bClearLogo = new JButton("Clear");
		JButton bAddLeagueHere = new JButton("+ Add League Here");
		logoRow.add(bChangeLogo);
		logoRow.add(bClearLogo);
		logoRow.add(bAddLeagueHere);
		form.add(logoRow);

		lblCountryLeagues.setAlignmentX(LEFT_ALIGNMENT);
		lblCountryLeagues.setBorder(BorderFactory.createEmptyBorder(8, 4, 4, 4));
		form.add(lblCountryLeagues);

		p.add(form, BorderLayout.NORTH);

		ActionListener apply = new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				applyCountryName();
			}
		};
		bApply.addActionListener(apply);
		txtCountryName.addActionListener(apply);
		bChangeLogo.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				changeCountryLogo();
			}
		});
		bClearLogo.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (selectedCountry != null) {
					selectedCountry.logoRelative = "";
					countryLogoBox.setImage(null);
					markDirty("Cleared flag for '" + selectedCountry.name + "'.");
				}
			}
		});
		bAddLeagueHere.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				addLeague();
			}
		});
		return p;
	}

	public void refresh() {
		gameExe = (of != null && of.fileName != null) ? ExeLeagues.exeOf(of) : null;
		gameDir = gameExe != null ? gameExe.getParentFile() : null;
		updateRuntimeStatus();
		if (gameDir == null) {
			project = null;
			rootNode.removeAllChildren();
			treeModel.reload();
			lblCount.setText("Leagues: 0 / 64");
			detailCards.show(detailPanel, CARD_EMPTY);
			status.setText("Open an Option File (with game PES6.exe set) to manage extra leagues.");
			return;
		}
		File dataDir = PesLab6Project.dataDirOf(gameDir);
		try {
			project = PesLab6Project.load(dataDir, of);
			boolean existed = new File(dataDir, "editor_project.ini").isFile();
			boolean autoRepaired = false;
			if (existed && project.needsRuntimeLogoRepair()) {
				project.saveAndPublish(of);
				autoRepaired = true;
			}
			dirty = false;
			rebuildTree(null);
			detailCards.show(detailPanel, CARD_EMPTY);
			status.setText(existed
					? ("Loaded PESLab6 project: " + dataDir.getAbsolutePath()
							+ (autoRepaired ? " (auto-published league logos)" : ""))
					: "Initialized from current patch (" + project.leagues.size()
							+ " native leagues). Click '+ League' to add more, then 'Save & Publish'.");
		} catch (Exception ex) {
			project = null;
			status.setText("Error loading PESLab6 project: " + ex.getMessage());
		}
	}

	private void updateRuntimeStatus() {
		boolean ok = PesLab6RuntimeInstaller.isInstalled(gameDir);
		File launcher = PesLab6RuntimeInstaller.findPlayExe(gameDir, gameExe);
		btnPlay.setText(launcher != null ? ("Play with new exe (" + launcher.getName() + ")") : "Play with new exe");
		if (gameDir == null) {
			lblRuntime.setText("Runtime: No game folder");
			lblRuntime.setForeground(Color.GRAY);
		} else if (ok) {
			lblRuntime.setText("Runtime: Ready");
			lblRuntime.setForeground(new Color(0, 128, 0));
		} else {
			lblRuntime.setText("Runtime: Not installed");
			lblRuntime.setForeground(new Color(180, 90, 0));
		}
	}

	private void rebuildTree(Object selectObj) {
		updatingUi = true;
		rootNode.removeAllChildren();
		if (project != null) {
			// Countries first, each containing its leagues
			for (int i = 0; i < project.countries.size(); i++) {
				PesLab6Project.Country c = project.countries.get(i);
				DefaultMutableTreeNode cNode = new DefaultMutableTreeNode(c);
				for (int j = 0; j < project.leagues.size(); j++) {
					PesLab6Project.League lg = project.leagues.get(j);
					if (lg.countryUid == c.uid) {
						cNode.add(new DefaultMutableTreeNode(lg));
					}
				}
				rootNode.add(cNode);
			}
			// Ungrouped leagues
			for (int j = 0; j < project.leagues.size(); j++) {
				PesLab6Project.League lg = project.leagues.get(j);
				if (lg.countryUid == 0 || project.findCountryByUid(lg.countryUid) == null) {
					rootNode.add(new DefaultMutableTreeNode(lg));
				}
			}
			int count = project.leagues.size();
			int pages = (count + 7) / 8;
			lblCount.setText("Leagues: " + count + " / " + PesLab6Project.MAX_LEAGUES
					+ "  (Pages: " + pages + "/8)" + (dirty ? " *" : ""));
		}
		treeModel.reload();
		for (int row = 0; row < tree.getRowCount(); row++) {
			tree.expandRow(row);
		}
		if (selectObj != null) {
			selectNodeForObject(rootNode, selectObj);
		}
		updatingUi = false;
		onTreeSelectionChanged();
	}

	private boolean selectNodeForObject(DefaultMutableTreeNode node, Object target) {
		if (node.getUserObject() == target) {
			TreePath path = new TreePath(node.getPath());
			tree.setSelectionPath(path);
			tree.scrollPathToVisible(path);
			return true;
		}
		for (int i = 0; i < node.getChildCount(); i++) {
			if (selectNodeForObject((DefaultMutableTreeNode) node.getChildAt(i), target)) {
				return true;
			}
		}
		return false;
	}

	private void onTreeSelectionChanged() {
		TreePath path = tree.getSelectionPath();
		if (path == null || project == null) {
			selectedLeague = null;
			selectedCountry = null;
			detailCards.show(detailPanel, CARD_EMPTY);
			return;
		}
		Object uo = ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
		if (uo instanceof PesLab6Project.League) {
			selectedLeague = (PesLab6Project.League) uo;
			selectedCountry = null;
			showLeagueDetails(selectedLeague);
			detailCards.show(detailPanel, CARD_LEAGUE);
		} else if (uo instanceof PesLab6Project.Country) {
			selectedCountry = (PesLab6Project.Country) uo;
			selectedLeague = null;
			showCountryDetails(selectedCountry);
			detailCards.show(detailPanel, CARD_COUNTRY);
		} else {
			selectedLeague = null;
			selectedCountry = null;
			detailCards.show(detailPanel, CARD_EMPTY);
		}
	}

	private void showLeagueDetails(PesLab6Project.League lg) {
		updatingUi = true;
		int idx = project.leagues.indexOf(lg);
		int page = (idx / 8) + 1;
		int slot = (idx % 8) + 1;
		lblLeagueTitle.setText("#" + (idx + 1) + " " + lg.name + "  [UID " + lg.uid
				+ ", Page " + page + " Slot " + slot + ", " + (lg.original ? "Native" : "Extra") + "]");
		txtLeagueName.setText(lg.name);
		chkLeagueMode.setSelected(lg.showInLeagueMode);

		DefaultComboBoxModel<Object> cm = new DefaultComboBoxModel<Object>();
		cm.addElement("(No country)");
		Object selCountry = "(No country)";
		for (int i = 0; i < project.countries.size(); i++) {
			PesLab6Project.Country c = project.countries.get(i);
			cm.addElement(c);
			if (c.uid == lg.countryUid) {
				selCountry = c;
			}
		}
		cmbCountry.setModel(cm);
		cmbCountry.setSelectedItem(selCountry);

		leagueLogoBox.setImage(loadImageSafe(project.resolveAssetFile(lg.logoRelative)));
		refreshLeagueTeamsList(lg);
		updatingUi = false;
	}

	private void refreshLeagueTeamsList(PesLab6Project.League lg) {
		teamsModel.clear();
		if (lg == null || project == null) {
			return;
		}
		lblTeamsHeader.setText("Teams in this league (" + lg.teamIds.size() + " / "
				+ PesLab6Project.MAX_TEAMS_PER_LEAGUE + "):");
		for (int i = 0; i < lg.teamIds.size(); i++) {
			int tid = lg.teamIds.get(i).intValue();
			boolean isExt = tid >= PesLab6Project.MIN_EXTERNAL_ID && tid <= PesLab6Project.MAX_EXTERNAL_ID;
			PesLab6Project.ExternalTeam ext = isExt ? project.findExternalTeamById(tid) : null;
			String name = project.resolveTeamName(of, tid, ext);
			teamsModel.addElement((i + 1) + ". [" + tid + "] " + name + (isExt ? "  (External)" : "  (Native)"));
		}
	}

	private void showCountryDetails(PesLab6Project.Country c) {
		updatingUi = true;
		lblCountryTitle.setText("Country: " + c.name + "  [UID " + c.uid + "]");
		txtCountryName.setText(c.name);
		countryLogoBox.setImage(loadImageSafe(project.resolveAssetFile(c.logoRelative)));
		StringBuilder sb = new StringBuilder("<html><b>Leagues in " + KitsDialog.esc(c.name) + ":</b><br>");
		int n = 0;
		for (int i = 0; i < project.leagues.size(); i++) {
			PesLab6Project.League lg = project.leagues.get(i);
			if (lg.countryUid == c.uid) {
				sb.append("&bull; ").append(KitsDialog.esc(lg.name))
						.append(" (").append(lg.teamIds.size()).append(" teams)<br>");
				n++;
			}
		}
		if (n == 0) {
			sb.append("<i>No leagues assigned yet. Click '+ Add League Here' or assign an existing league.</i>");
		}
		sb.append("</html>");
		lblCountryLeagues.setText(sb.toString());
		updatingUi = false;
	}

	private void addLeague() {
		if (project == null) {
			JOptionPane.showMessageDialog(this, "Open an Option File first.");
			return;
		}
		if (project.leagues.size() >= PesLab6Project.MAX_LEAGUES) {
			JOptionPane.showMessageDialog(this, "Maximum of " + PesLab6Project.MAX_LEAGUES + " leagues reached.");
			return;
		}
		String suggested = "New League " + (project.leagues.size() + 1);
		Object input = JOptionPane.showInputDialog(this,
				"New league name (leave default or blank for automatic name, default logo, Dummy FC + 22 Dummy players):",
				"Add Extra League", JOptionPane.PLAIN_MESSAGE, null, null, suggested);
		if (input == null) {
			return;
		}
		String clean = input.toString().trim();
		if (clean.getBytes(StandardCharsets.UTF_8).length > PesLab6Project.MAX_LEAGUE_NAME_BYTES) {
			JOptionPane.showMessageDialog(this, "Name exceeds 31 UTF-8 bytes.", "Add League", JOptionPane.WARNING_MESSAGE);
			return;
		}
		int countryUid = 0;
		if (selectedCountry != null) {
			countryUid = selectedCountry.uid;
		} else if (selectedLeague != null) {
			countryUid = selectedLeague.countryUid;
		}
		try {
			PesLab6Project.League lg = project.createDefaultExtraLeague(clean, countryUid);
			markDirty("Added league '" + lg.name + "' (default logo + Dummy FC with 22 Dummy players). Click 'Save & Publish'.");
			rebuildTree(lg);
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(this, "Could not add league: " + ex.getMessage(),
					"Add League", JOptionPane.ERROR_MESSAGE);
		}
	}

	private void addCountry() {
		if (project == null) {
			JOptionPane.showMessageDialog(this, "Open an Option File first.");
			return;
		}
		String name = JOptionPane.showInputDialog(this, "New country / group name:");
		if (name == null || name.trim().isEmpty()) {
			return;
		}
		PesLab6Project.Country c = project.addCountry(name.trim());
		markDirty("Added country '" + c.name + "'.");
		rebuildTree(c);
	}

	private void deleteSelected() {
		if (project == null) {
			return;
		}
		if (selectedLeague != null) {
			if (selectedLeague.original || selectedLeague.uid < 8) {
				JOptionPane.showMessageDialog(this, "Native leagues (UID 0..7) cannot be deleted.");
				return;
			}
			int res = JOptionPane.showConfirmDialog(this,
					"Delete extra league '" + selectedLeague.name + "'?",
					"Delete League", JOptionPane.YES_NO_OPTION);
			if (res != JOptionPane.YES_OPTION) {
				return;
			}
			String name = selectedLeague.name;
			project.leagues.remove(selectedLeague);
			selectedLeague = null;
			markDirty("Deleted league '" + name + "'.");
			rebuildTree(null);
		} else if (selectedCountry != null) {
			int res = JOptionPane.showConfirmDialog(this,
					"Delete country '" + selectedCountry.name + "'?\n(Its leagues will become ungrouped, not deleted.)",
					"Delete Country", JOptionPane.YES_NO_OPTION);
			if (res != JOptionPane.YES_OPTION) {
				return;
			}
			String name = selectedCountry.name;
			project.deleteCountry(selectedCountry.uid);
			selectedCountry = null;
			markDirty("Deleted country '" + name + "'.");
			rebuildTree(null);
		}
	}

	private void moveSelectedLeague(int delta) {
		if (project == null || selectedLeague == null) {
			return;
		}
		int idx = project.leagues.indexOf(selectedLeague);
		if (project.moveLeague(idx, delta)) {
			markDirty("Moved '" + selectedLeague.name + "' to position #" + (idx + delta + 1) + ".");
			rebuildTree(selectedLeague);
		}
	}

	private void applyLeagueName() {
		if (selectedLeague == null) {
			return;
		}
		String name = txtLeagueName.getText().trim();
		if (name.isEmpty()) {
			JOptionPane.showMessageDialog(this, "League name cannot be empty.");
			return;
		}
		if (name.getBytes(StandardCharsets.UTF_8).length > PesLab6Project.MAX_LEAGUE_NAME_BYTES) {
			JOptionPane.showMessageDialog(this, "League name exceeds 31 UTF-8 bytes.");
			return;
		}
		selectedLeague.name = name;
		markDirty("Renamed league to '" + name + "'.");
		rebuildTree(selectedLeague);
	}

	private void applyCountryName() {
		if (selectedCountry == null) {
			return;
		}
		String name = txtCountryName.getText().trim();
		if (name.isEmpty()) {
			return;
		}
		selectedCountry.name = name;
		markDirty("Renamed country to '" + name + "'.");
		rebuildTree(selectedCountry);
	}

	private void changeLeagueLogo() {
		if (project == null || selectedLeague == null) {
			return;
		}
		File f = choosePng("Choose league logo PNG");
		if (f == null) {
			return;
		}
		try {
			project.assignLeagueLogo(selectedLeague, f);
			leagueLogoBox.setImage(loadImageSafe(project.resolveAssetFile(selectedLeague.logoRelative)));
			markDirty("Updated logo for '" + selectedLeague.name + "'.");
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(this, "Could not set logo: " + ex.getMessage(),
					"League Logo", JOptionPane.ERROR_MESSAGE);
		}
	}

	private void changeCountryLogo() {
		if (project == null || selectedCountry == null) {
			return;
		}
		File f = choosePng("Choose country flag PNG");
		if (f == null) {
			return;
		}
		try {
			project.assignCountryLogo(selectedCountry, f);
			countryLogoBox.setImage(loadImageSafe(project.resolveAssetFile(selectedCountry.logoRelative)));
			markDirty("Updated flag for '" + selectedCountry.name + "'.");
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(this, "Could not set flag: " + ex.getMessage(),
					"Country Flag", JOptionPane.ERROR_MESSAGE);
		}
	}

	private void addNativeClubToLeague() {
		if (project == null || selectedLeague == null) {
			return;
		}
		if (selectedLeague.teamIds.size() >= PesLab6Project.MAX_TEAMS_PER_LEAGUE) {
			JOptionPane.showMessageDialog(this, "This league already has " + PesLab6Project.MAX_TEAMS_PER_LEAGUE + " teams.");
			return;
		}
		if (of == null || of.data == null) {
			JOptionPane.showMessageDialog(this, "Open an Option File to pick native clubs.");
			return;
		}
		List<String> choices = new ArrayList<String>();
		List<Integer> ids = new ArrayList<Integer>();
		for (int c = 0; c < Clubs.total; c++) {
			int tid = c + PesLab6Project.MIN_NATIVE_CLUB_ID;
			if (selectedLeague.teamIds.contains(Integer.valueOf(tid))) {
				continue;
			}
			String name = Clubs.getName(of, c);
			choices.add("[" + tid + "] " + (name != null ? name.trim() : ("Club " + tid)));
			ids.add(Integer.valueOf(tid));
		}
		if (choices.isEmpty()) {
			return;
		}
		Object picked = JOptionPane.showInputDialog(this,
				"Select a native club (64-203) to add to '" + selectedLeague.name + "':",
				"Add Native Club", JOptionPane.PLAIN_MESSAGE, null, choices.toArray(), choices.get(0));
		if (picked == null) {
			return;
		}
		int idx = choices.indexOf(picked);
		if (idx < 0) {
			return;
		}
		Integer teamId = ids.get(idx);
		// Remove from any other league to avoid duplicates
		for (int i = 0; i < project.leagues.size(); i++) {
			project.leagues.get(i).teamIds.remove(teamId);
		}
		selectedLeague.teamIds.add(teamId);
		markDirty("Added " + picked + " to '" + selectedLeague.name + "'.");
		refreshLeagueTeamsList(selectedLeague);
		rebuildTree(selectedLeague);
	}

	private void addExternalTeamToLeague() {
		if (project == null || selectedLeague == null) {
			return;
		}
		if (selectedLeague.teamIds.size() >= PesLab6Project.MAX_TEAMS_PER_LEAGUE) {
			JOptionPane.showMessageDialog(this, "This league already has " + PesLab6Project.MAX_TEAMS_PER_LEAGUE + " teams.");
			return;
		}
		int id = project.nextExternalTeamId();
		if (id < 0) {
			JOptionPane.showMessageDialog(this, "No free external team IDs in 296..3193.");
			return;
		}
		String suggested = "Dummy FC " + (selectedLeague.teamIds.size() + 1);
		Object input = JOptionPane.showInputDialog(this,
				"New external team name (ID " + id + ") for '" + selectedLeague.name + "'\n(Includes 22 Dummy players & numbers 1-22):",
				"Add External Team", JOptionPane.PLAIN_MESSAGE, null, null, suggested);
		if (input == null) {
			return;
		}
		try {
			PesLab6Project.ExternalTeam t = project.createDefaultExternalTeam(selectedLeague, input.toString().trim(), null);
			markDirty("Created external team [" + t.id + "] " + t.name + " (22 Dummy players) in '" + selectedLeague.name + "'.");
			refreshLeagueTeamsList(selectedLeague);
			rebuildTree(selectedLeague);
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(this, "Could not add external team: " + ex.getMessage(),
					"Add External Team", JOptionPane.ERROR_MESSAGE);
		}
	}

	private void removeSelectedTeamFromLeague() {
		if (project == null || selectedLeague == null) {
			return;
		}
		int idx = teamsList.getSelectedIndex();
		if (idx < 0 || idx >= selectedLeague.teamIds.size()) {
			return;
		}
		Integer removed = selectedLeague.teamIds.remove(idx);
		markDirty("Removed team [" + removed + "] from '" + selectedLeague.name + "'.");
		refreshLeagueTeamsList(selectedLeague);
		rebuildTree(selectedLeague);
	}

	private void deleteSelectedExternalTeam() {
		if (project == null || selectedLeague == null) {
			return;
		}
		int idx = teamsList.getSelectedIndex();
		if (idx < 0 || idx >= selectedLeague.teamIds.size()) {
			return;
		}
		int tid = selectedLeague.teamIds.get(idx).intValue();
		if (tid < PesLab6Project.MIN_EXTERNAL_ID || tid > PesLab6Project.MAX_EXTERNAL_ID) {
			JOptionPane.showMessageDialog(this,
					"Native clubs (64-203) cannot be deleted permanently; use 'Remove' to unassign from this league.");
			return;
		}
		PesLab6Project.ExternalTeam ext = project.findExternalTeamById(tid);
		String name = ext != null ? ext.name : ("Team " + tid);
		if (JOptionPane.showConfirmDialog(this,
				"Permanently delete created team [" + tid + "] " + name + " and its exclusive players?",
				"Delete Team", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
			return;
		}
		project.deleteExternalTeam(tid);
		markDirty("Deleted external team [" + tid + "] " + name + ".");
		refreshLeagueTeamsList(selectedLeague);
		rebuildTree(selectedLeague);
	}

	private void moveSelectedTeamInLeague(int delta) {
		if (project == null || selectedLeague == null) {
			return;
		}
		int idx = teamsList.getSelectedIndex();
		int target = idx + delta;
		if (idx < 0 || target < 0 || target >= selectedLeague.teamIds.size()) {
			return;
		}
		Integer tid = selectedLeague.teamIds.remove(idx);
		selectedLeague.teamIds.add(target, tid);
		markDirty("Reordered team [" + tid + "] inside '" + selectedLeague.name + "'.");
		refreshLeagueTeamsList(selectedLeague);
		teamsList.setSelectedIndex(target);
	}

	private void installRuntime() {
		if (gameDir == null) {
			JOptionPane.showMessageDialog(this, "Open an Option File (with PES6.exe configured) first.");
			return;
		}
		File pak = PesLab6RuntimeInstaller.findDefaultPak(gameDir);
		if (pak != null) {
			int ans = JOptionPane.showConfirmDialog(this,
					"Found " + PesLab6RuntimeInstaller.PAK_FILE_NAME + " at:\n" + pak.getAbsolutePath()
							+ "\n\nInstall the PESLab6 runtime engine into:\n" + gameDir.getAbsolutePath() + "\\.peslab6 ?",
					"Install PESLab6 Runtime", JOptionPane.YES_NO_CANCEL_OPTION);
			if (ans == JOptionPane.CANCEL_OPTION) {
				return;
			}
			if (ans == JOptionPane.NO_OPTION) {
				pak = null;
			}
		}
		if (pak == null) {
			JFileChooser fc = new JFileChooser(TeamTransfer.loadDirPref("lastDir.peslabPak", "lastDir.of"));
			fc.setDialogTitle("Select PESLab6_Contenido.pak");
			fc.setFileFilter(new FileNameExtensionFilter("PESLab6 Content Pack (*.pak)", "pak"));
			if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
				return;
			}
			pak = fc.getSelectedFile();
			TeamTransfer.saveDirPref("lastDir.peslabPak", pak.getParentFile());
		}
		try {
			int count = PesLab6RuntimeInstaller.installFromPak(pak, gameDir, gameExe);
			File newLauncher = PesLab6RuntimeInstaller.injectedLauncherFile(gameDir, gameExe);
			updateRuntimeStatus();
			String exeNote = (newLauncher != null && newLauncher.isFile())
					? ("\nInjected launcher created next to original exe:\n" + newLauncher.getAbsolutePath())
					: "";
			status.setText("Installed PESLab6 runtime (" + count + " files) + "
					+ (newLauncher != null ? newLauncher.getName() : "launcher"));
			JOptionPane.showMessageDialog(this,
					"PESLab6 runtime installed successfully (" + count + " files)." + exeNote
							+ "\n\nNext: click 'Save & Publish' and then launch "
							+ (newLauncher != null ? newLauncher.getName() : "PESLab6 Play") + ".",
					"Install PESLab6 Runtime", JOptionPane.INFORMATION_MESSAGE);
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(this, "Could not install runtime:\n" + ex.getMessage(),
					"Install PESLab6 Runtime", JOptionPane.ERROR_MESSAGE);
		}
	}

	private void saveAndPublish() {
		if (project == null) {
			JOptionPane.showMessageDialog(this, "Open an Option File first.");
			return;
		}
		try {
			File runtimeDir = project.saveAndPublish(of);
			dirty = false;
			checkAndOfferRestoreVanillaEmblems();
			updateRuntimeStatus();
			rebuildTree(selectedLeague != null ? selectedLeague : selectedCountry);
			File newLauncher = PesLab6RuntimeInstaller.findPlayExe(gameDir, gameExe);
			status.setText("Saved project and published runtime to: " + runtimeDir.getAbsolutePath());
			if (onProjectSaved != null) {
				onProjectSaved.run();
			}
			JOptionPane.showMessageDialog(this,
					"Saved PESLab6 project and published runtime snapshot:\n" + runtimeDir.getAbsolutePath()
							+ "\n\nLeagues published: " + project.leagues.size()
							+ (PesLab6RuntimeInstaller.isInstalled(gameDir)
									? "\n\nRuntime is Ready — launch via '"
											+ (newLauncher != null ? newLauncher.getName() : "Play PESLab6") + "'."
									: "\n\nNote: Runtime is not installed yet. Click 'Install Runtime (.pak)...' to enable extra leagues in-game."),
					"Save & Publish", JOptionPane.INFORMATION_MESSAGE);
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(this, "Save & Publish failed:\n" + ex.getMessage(),
					"Save & Publish", JOptionPane.ERROR_MESSAGE);
		}
	}

	void playWithNewExe() {
		if (gameDir == null) {
			JOptionPane.showMessageDialog(this, "Open an Option File first.");
			return;
		}
		try {
			if (project != null) {
				project.saveAndPublish(of);
				dirty = false;
				updateRuntimeStatus();
				rebuildTree(selectedLeague != null ? selectedLeague : selectedCountry);
				if (onProjectSaved != null) {
					onProjectSaved.run();
				}
			}
			File newExe = PesLab6RuntimeInstaller.injectedLauncherFile(gameDir, gameExe);
			if (newExe != null && !newExe.isFile() && PesLab6RuntimeInstaller.isInstalled(gameDir)) {
				PesLab6RuntimeInstaller.ensureInjectedLauncher(gameDir, gameExe);
			}
			if (!PesLab6Project.prepareForLaunch(gameDir, gameExe)) {
				JOptionPane.showMessageDialog(this,
						"PES 6 is still running. Close the game and press 'Play with new exe' again.",
						"Play with new exe", JOptionPane.WARNING_MESSAGE);
				return;
			}
			if (!PesLab6Project.launchPlayExe(gameDir, gameExe)) {
				JOptionPane.showMessageDialog(this,
						"Injected launcher (" + (newExe != null ? newExe.getName() : "newPES6.exe")
								+ ") not found in this game folder.\n"
								+ "Click 'Install Runtime (.pak)...' and select PESLab6_Contenido.pak first.",
						"Play with new exe", JOptionPane.WARNING_MESSAGE);
			}
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(this, "Could not publish/launch new exe:\n" + ex.getMessage(),
					"Play with new exe", JOptionPane.ERROR_MESSAGE);
		}
	}

	private void checkAndOfferRestoreVanillaEmblems() {
		java.util.List<File> shadowed = PesLab6Project.findShadowingVanillaEmblems(gameDir);
		if (shadowed.isEmpty()) {
			return;
		}
		int ans = JOptionPane.showConfirmDialog(this,
				"Detected unmodified 2006 Konami emblem files (unnamed_535.flg / unnamed_536.flg)\n"
						+ "inside kitserver\\dat\\0_text.afs\\ that override your patch's real emblems/licenses in-game.\n\n"
						+ "Rename them to .bak so your patch's real emblems appear in-game?",
				"Restore Patch Emblems", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
		if (ans == JOptionPane.YES_OPTION) {
			int n = PesLab6Project.restoreShadowedVanillaEmblems(gameDir);
			status.setText("Restored patch emblems (backed up " + n + " vanilla .flg file(s)).");
		}
	}

	private File choosePng(String title) {
		JFileChooser ch = new JFileChooser(TeamTransfer.loadDirPref("lastDir.leaguePng", "lastDir.teamPng"));
		ch.setDialogTitle(title);
		ch.setFileFilter(new FileNameExtensionFilter("Images (PNG, JPG, GIF, BMP)", "png", "jpg", "jpeg", "gif", "bmp"));
		if (ch.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
			return null;
		}
		TeamTransfer.saveDirPref("lastDir.leaguePng", ch.getSelectedFile().getParentFile());
		return ch.getSelectedFile();
	}

	private void markDirty(String msg) {
		dirty = true;
		status.setText(msg);
		if (project != null) {
			int count = project.leagues.size();
			int pages = (count + 7) / 8;
			lblCount.setText("Leagues: " + count + " / " + PesLab6Project.MAX_LEAGUES
					+ "  (Pages: " + pages + "/8) *");
		}
	}

	private static BufferedImage loadImageSafe(File f) {
		if (f == null || !f.isFile()) {
			return null;
		}
		try {
			return ImageIO.read(f);
		} catch (Exception ignored) {
			return null;
		}
	}

	private class TreeRenderer extends DefaultTreeCellRenderer {
		private static final long serialVersionUID = 1L;

		public Component getTreeCellRendererComponent(JTree t, Object value, boolean sel,
				boolean expanded, boolean leaf, int row, boolean hasFocus) {
			super.getTreeCellRendererComponent(t, value, sel, expanded, leaf, row, hasFocus);
			Object uo = ((DefaultMutableTreeNode) value).getUserObject();
			if (uo instanceof PesLab6Project.Country) {
				PesLab6Project.Country c = (PesLab6Project.Country) uo;
				setText("[Country] " + c.name);
				setFont(getFont().deriveFont(Font.BOLD));
			} else if (uo instanceof PesLab6Project.League) {
				PesLab6Project.League lg = (PesLab6Project.League) uo;
				int pos = project != null ? (project.leagues.indexOf(lg) + 1) : 0;
				setText("#" + pos + " " + lg.name + " (" + lg.teamIds.size() + ")"
						+ (lg.original ? "" : " [Extra]"));
				setFont(getFont().deriveFont(Font.PLAIN));
				if (!sel && !lg.original) {
					setForeground(new Color(0, 90, 160));
				}
			}
			return this;
		}
	}

	private static class LogoPreviewBox extends JPanel {
		private static final long serialVersionUID = 1L;
		private BufferedImage img;

		LogoPreviewBox() {
			setPreferredSize(new Dimension(56, 56));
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
