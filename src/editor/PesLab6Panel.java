package editor;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;

/**
 * PESLab6 project editor tab (Leagues+, External Teams 296-3193, Cups, Play PESLab6).
 * Keeps preferred size 780x560 so it never enlarges the non-resizable PES Editor window.
 */
public class PesLab6Panel extends JPanel {

	private final OptionFile of;
	private PesLab6Project project;
	private File gameDir;

	private final JLabel lblPath = new JLabel("No PESLab6 project loaded.");
	private final DefaultListModel<String> leaguesModel = new DefaultListModel<String>();
	private final JList<String> leaguesList = new JList<String>(leaguesModel);

	private final DefaultListModel<String> teamsModel = new DefaultListModel<String>();
	private final JList<String> teamsList = new JList<String>(teamsModel);

	private final DefaultListModel<String> cupsModel = new DefaultListModel<String>();
	private final JList<String> cupsList = new JList<String>(cupsModel);

	public PesLab6Panel(OptionFile of) {
		super(new BorderLayout(6, 6));
		this.of = of;
		setPreferredSize(new Dimension(780, 560));

		JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
		JButton bLoad = new JButton("Load from game folder");
		JButton bBrowse = new JButton("Choose PESLab6_Data...");
		JButton bSave = new JButton("Save & Publish Runtime");
		JButton bPlay = new JButton("Play PESLab6");
		top.add(bLoad);
		top.add(bBrowse);
		top.add(bSave);
		top.add(bPlay);
		add(top, BorderLayout.NORTH);

		JTabbedPane sub = new JTabbedPane();
		sub.addTab("Leagues+", buildLeaguesTab());
		sub.addTab("External Teams (296-3193)", buildTeamsTab());
		sub.addTab("Cups", buildCupsTab());
		add(sub, BorderLayout.CENTER);
		add(lblPath, BorderLayout.SOUTH);

		bLoad.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				refresh();
			}
		});
		bBrowse.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				JFileChooser fc = new JFileChooser();
				fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
				if (fc.showOpenDialog(PesLab6Panel.this) == JFileChooser.APPROVE_OPTION) {
					loadDataDir(fc.getSelectedFile());
				}
			}
		});
		bSave.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				saveProject();
			}
		});
		bPlay.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				playPesLab6();
			}
		});
	}

	private JPanel buildLeaguesTab() {
		JPanel p = new JPanel(new BorderLayout(6, 6));
		p.add(new JScrollPane(leaguesList), BorderLayout.CENTER);
		JPanel btns = new JPanel(new FlowLayout(FlowLayout.LEFT));
		JButton bAdd = new JButton("Add extra league...");
		JButton bRen = new JButton("Rename league...");
		JButton bDel = new JButton("Delete extra league");
		btns.add(bAdd);
		btns.add(bRen);
		btns.add(bDel);
		p.add(btns, BorderLayout.SOUTH);

		bAdd.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (project == null) {
					return;
				}
				String name = JOptionPane.showInputDialog(PesLab6Panel.this, "New league name (max 31 UTF-8 bytes):");
				if (name == null || name.trim().isEmpty()) {
					return;
				}
				int uid = project.nextLeagueUid();
				project.leagues.add(new PesLab6Project.League(uid, 0, name.trim(), false));
				refreshLists();
			}
		});
		bRen.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				int idx = leaguesList.getSelectedIndex();
				if (project == null || idx < 0 || idx >= project.leagues.size()) {
					return;
				}
				PesLab6Project.League lg = project.leagues.get(idx);
				String name = JOptionPane.showInputDialog(PesLab6Panel.this, "Rename league:", lg.name);
				if (name != null && name.trim().length() > 0) {
					lg.name = name.trim();
					refreshLists();
				}
			}
		});
		bDel.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				int idx = leaguesList.getSelectedIndex();
				if (project == null || idx < 0 || idx >= project.leagues.size()) {
					return;
				}
				PesLab6Project.League lg = project.leagues.get(idx);
				if (lg.original || lg.uid < 8) {
					JOptionPane.showMessageDialog(PesLab6Panel.this, "Native leagues (uid 0..7) cannot be deleted.");
					return;
				}
				project.leagues.remove(idx);
				refreshLists();
			}
		});
		return p;
	}

	private JPanel buildTeamsTab() {
		JPanel p = new JPanel(new BorderLayout(6, 6));
		p.add(new JScrollPane(teamsList), BorderLayout.CENTER);
		JPanel btns = new JPanel(new FlowLayout(FlowLayout.LEFT));
		JButton bAdd = new JButton("Add external team (296+)...");
		JButton bRen = new JButton("Rename team...");
		JButton bDel = new JButton("Delete team");
		btns.add(bAdd);
		btns.add(bRen);
		btns.add(bDel);
		p.add(btns, BorderLayout.SOUTH);

		bAdd.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (project == null) {
					return;
				}
				int id = project.nextExternalTeamId();
				if (id < 0) {
					JOptionPane.showMessageDialog(PesLab6Panel.this, "No free external team IDs in 296..3193.");
					return;
				}
				String name = JOptionPane.showInputDialog(PesLab6Panel.this, "New external team name (ID " + id + "):");
				if (name == null || name.trim().isEmpty()) {
					return;
				}
				String clean = name.trim();
				String shortName = clean.length() >= 3 ? clean.substring(0, 3).toUpperCase() : clean.toUpperCase();
				int leagueUid = project.leagues.size() > 8 ? project.leagues.get(8).uid : 0;
				PesLab6Project.ExternalTeam t = new PesLab6Project.ExternalTeam(id, clean, shortName, leagueUid);
				project.externalTeams.add(t);
				for (int i = 0; i < project.leagues.size(); i++) {
					if (project.leagues.get(i).uid == leagueUid) {
						project.leagues.get(i).teamIds.add(Integer.valueOf(id));
						break;
					}
				}
				refreshLists();
			}
		});
		bRen.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				int idx = teamsList.getSelectedIndex();
				if (project == null || idx < 0 || idx >= project.externalTeams.size()) {
					return;
				}
				PesLab6Project.ExternalTeam t = project.externalTeams.get(idx);
				String name = JOptionPane.showInputDialog(PesLab6Panel.this, "Rename external team:", t.name);
				if (name != null && name.trim().length() > 0) {
					t.name = name.trim();
					refreshLists();
				}
			}
		});
		bDel.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				int idx = teamsList.getSelectedIndex();
				if (project == null || idx < 0 || idx >= project.externalTeams.size()) {
					return;
				}
				PesLab6Project.ExternalTeam removed = project.externalTeams.remove(idx);
				for (int i = 0; i < project.leagues.size(); i++) {
					project.leagues.get(i).teamIds.remove(Integer.valueOf(removed.id));
				}
				refreshLists();
			}
		});
		return p;
	}

	private JPanel buildCupsTab() {
		JPanel p = new JPanel(new BorderLayout(6, 6));
		p.add(new JScrollPane(cupsList), BorderLayout.CENTER);
		JPanel btns = new JPanel(new FlowLayout(FlowLayout.LEFT));
		JButton bAdd = new JButton("Add custom cup...");
		JButton bDel = new JButton("Delete custom cup");
		btns.add(bAdd);
		btns.add(bDel);
		p.add(btns, BorderLayout.SOUTH);

		bAdd.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (project == null) {
					return;
				}
				String name = JOptionPane.showInputDialog(PesLab6Panel.this, "Custom cup name:");
				if (name == null || name.trim().isEmpty()) {
					return;
				}
				PesLab6Project.OwnCup oc = new PesLab6Project.OwnCup(project.nextOwnCupUid(), name.trim());
				project.ownCups.add(oc);
				refreshLists();
			}
		});
		bDel.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				int idx = cupsList.getSelectedIndex();
				if (project == null) {
					return;
				}
				int ownIdx = idx - project.nativeCups.size();
				if (ownIdx < 0 || ownIdx >= project.ownCups.size()) {
					JOptionPane.showMessageDialog(PesLab6Panel.this, "Select a custom cup (native cups 0..6 cannot be deleted).");
					return;
				}
				project.ownCups.remove(ownIdx);
				refreshLists();
			}
		});
		return p;
	}

	public void refresh() {
		File exe = of != null && of.fileName != null ? ExeLeagues.exeOf(of) : null;
		gameDir = exe != null ? exe.getParentFile() : null;
		if (gameDir == null) {
			lblPath.setText("Open an Option File (or choose PESLab6_Data manually) to manage PESLab6 projects.");
			return;
		}
		loadDataDir(PesLab6Project.dataDirOf(gameDir));
	}

	private void loadDataDir(File dir) {
		try {
			project = PesLab6Project.load(dir, of);
			lblPath.setText("PESLab6 project: " + dir.getAbsolutePath()
					+ (dir.isDirectory() ? "" : " (will be created on Save)"));
			refreshLists();
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(this, "Could not load PESLab6 project: " + ex.getMessage(),
					"PESLab6", JOptionPane.ERROR_MESSAGE);
		}
	}

	private void refreshLists() {
		leaguesModel.clear();
		teamsModel.clear();
		cupsModel.clear();
		if (project == null) {
			return;
		}
		for (int i = 0; i < project.leagues.size(); i++) {
			PesLab6Project.League lg = project.leagues.get(i);
			leaguesModel.addElement("[" + lg.uid + "] " + lg.name
					+ (lg.original ? " (native)" : " (extra)") + " — " + lg.teamIds.size() + " team(s)");
		}
		for (int i = 0; i < project.externalTeams.size(); i++) {
			PesLab6Project.ExternalTeam t = project.externalTeams.get(i);
			teamsModel.addElement("[" + t.id + "] " + t.name + " (" + t.shortName + ") — league uid " + t.leagueUid);
		}
		for (int i = 0; i < project.nativeCups.size(); i++) {
			PesLab6Project.NativeCup nc = project.nativeCups.get(i);
			cupsModel.addElement("[Native " + nc.index + "] " + nc.name + " (" + nc.teams + " teams)");
		}
		for (int i = 0; i < project.ownCups.size(); i++) {
			PesLab6Project.OwnCup oc = project.ownCups.get(i);
			cupsModel.addElement("[Custom #" + oc.uid + "] " + oc.name + " (" + oc.teams + " teams)");
		}
	}

	private void saveProject() {
		if (project == null) {
			JOptionPane.showMessageDialog(this, "Load a PESLab6 project first.");
			return;
		}
		try {
			File rt = project.saveAndPublish(of);
			if (onProjectSaved != null) {
				onProjectSaved.run();
			}
			JOptionPane.showMessageDialog(this, "Saved PESLab6 project & published runtime to:\n" + rt.getAbsolutePath(),
					"PESLab6", JOptionPane.INFORMATION_MESSAGE);
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(this, "Save failed: " + ex.getMessage(),
					"PESLab6", JOptionPane.ERROR_MESSAGE);
		}
	}

	Runnable onProjectSaved;

	void playPesLab6() {
		File exe = of != null && of.fileName != null ? ExeLeagues.exeOf(of) : null;
		File gd = exe != null ? exe.getParentFile() : gameDir;
		try {
			if (!PesLab6Project.launchPlayExe(gd, exe)) {
				JOptionPane.showMessageDialog(this, "Injected launcher (new" + (exe != null ? exe.getName() : "PES6.exe")
						+ ") not found in the PES 6 game folder.",
						"Play PESLab6", JOptionPane.WARNING_MESSAGE);
			}
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(this, "Could not launch game: " + ex.getMessage(),
					"Play PESLab6", JOptionPane.ERROR_MESSAGE);
		}
	}
}
