package editor;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;

/**
 * PESLab6 (by villapilla) tab: full Countries & Extra Leagues manager (up to 64 leagues,
 * logos, League Mode, runtime installer, Save & Publish, Play with new exe), plus
 * External Teams (296-3193) and Cups.
 * Keeps preferred size 780x560 so it never enlarges the non-resizable PES Editor window.
 */
public class PesLab6Panel extends JPanel {

	private static final long serialVersionUID = 1L;

	private final OptionFile of;
	final ExtraLeaguesPanel extraLeaguesPan;
	private PesLab6Project project;
	private File gameDir;
	Runnable onProjectSaved;

	private final DefaultListModel<String> teamsModel = new DefaultListModel<String>();
	private final JList<String> teamsList = new JList<String>(teamsModel);

	private final DefaultListModel<String> cupsModel = new DefaultListModel<String>();
	private final JList<String> cupsList = new JList<String>(cupsModel);

	public PesLab6Panel(OptionFile of) {
		super(new BorderLayout(0, 0));
		this.of = of;
		this.extraLeaguesPan = new ExtraLeaguesPanel(of);
		setPreferredSize(new Dimension(780, 560));

		this.extraLeaguesPan.onProjectSaved = new Runnable() {
			public void run() {
				reloadSecondaryTabs();
				if (onProjectSaved != null) {
					onProjectSaved.run();
				}
			}
		};

		JTabbedPane sub = new JTabbedPane();
		sub.addTab("Leagues+ (Countries & Extra Leagues)", extraLeaguesPan);
		sub.addTab("External Teams (296-3193)", buildTeamsTab());
		sub.addTab("Cups", buildCupsTab());
		add(sub, BorderLayout.CENTER);
	}

	private JPanel buildTeamsTab() {
		JPanel p = new JPanel(new BorderLayout(6, 6));
		p.add(new JScrollPane(teamsList), BorderLayout.CENTER);
		JPanel btns = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
		JButton bAdd = new JButton("+ Add Team (22 Dummy players)...");
		JButton bRen = new JButton("Rename Team...");
		JButton bDel = new JButton("Delete Team");
		JButton bSave = new JButton("Save & Publish Runtime");
		JButton bPlay = new JButton("Play with new exe");
		btns.add(bAdd);
		btns.add(bRen);
		btns.add(bDel);
		btns.add(bSave);
		btns.add(bPlay);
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
				PesLab6Project.League targetLg = project.leagues.size() > 8
						? project.leagues.get(project.leagues.size() - 1)
						: project.leagues.get(0);
				Object name = JOptionPane.showInputDialog(PesLab6Panel.this,
						"New external team name (ID " + id + ", assigned to '" + targetLg.name + "'):",
						"Add External Team", JOptionPane.PLAIN_MESSAGE, null, null, "Dummy FC");
				if (name == null) {
					return;
				}
				try {
					project.createDefaultExternalTeam(targetLg, name.toString().trim(), null);
					refreshLists();
				} catch (Exception ex) {
					JOptionPane.showMessageDialog(PesLab6Panel.this, ex.getMessage());
				}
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
				PesLab6Project.ExternalTeam t = project.externalTeams.get(idx);
				if (JOptionPane.showConfirmDialog(PesLab6Panel.this,
						"Delete team [" + t.id + "] " + t.name + "?",
						"Delete Team", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
					return;
				}
				project.deleteExternalTeam(t.id);
				refreshLists();
			}
		});
		bSave.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				saveSecondaryAndSync();
			}
		});
		bPlay.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				playWithNewExe();
			}
		});
		return p;
	}

	private JPanel buildCupsTab() {
		JPanel p = new JPanel(new BorderLayout(6, 6));
		p.add(new JScrollPane(cupsList), BorderLayout.CENTER);
		JPanel btns = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
		JButton bAdd = new JButton("Add custom cup...");
		JButton bDel = new JButton("Delete custom cup");
		JButton bSave = new JButton("Save & Publish Runtime");
		JButton bPlay = new JButton("Play with new exe");
		btns.add(bAdd);
		btns.add(bDel);
		btns.add(bSave);
		btns.add(bPlay);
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
		bSave.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				saveSecondaryAndSync();
			}
		});
		bPlay.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				playWithNewExe();
			}
		});
		return p;
	}

	public void refresh() {
		extraLeaguesPan.refresh();
		reloadSecondaryTabs();
	}

	private void reloadSecondaryTabs() {
		File exe = of != null && of.fileName != null ? ExeLeagues.exeOf(of) : null;
		gameDir = exe != null ? exe.getParentFile() : null;
		if (gameDir == null) {
			project = null;
			refreshLists();
			return;
		}
		try {
			project = PesLab6Project.load(PesLab6Project.dataDirOf(gameDir), of);
			refreshLists();
		} catch (Exception ignored) {
		}
	}

	private void refreshLists() {
		teamsModel.clear();
		cupsModel.clear();
		if (project == null) {
			return;
		}
		for (int i = 0; i < project.externalTeams.size(); i++) {
			PesLab6Project.ExternalTeam t = project.externalTeams.get(i);
			PesLab6Project.League lg = project.findLeagueByUid(t.leagueUid);
			String lgName = lg != null ? lg.name : ("UID " + t.leagueUid);
			teamsModel.addElement("[" + t.id + "] " + t.name + " (" + t.shortName + ") — " + lgName);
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

	private void saveSecondaryAndSync() {
		if (project == null) {
			JOptionPane.showMessageDialog(this, "Open an Option File first.");
			return;
		}
		try {
			File rt = project.saveAndPublish(of);
			extraLeaguesPan.refresh();
			refreshLists();
			if (onProjectSaved != null) {
				onProjectSaved.run();
			}
			JOptionPane.showMessageDialog(this, "Saved & published runtime to:\n" + rt.getAbsolutePath(),
					"PESLab6 (by villapilla)", JOptionPane.INFORMATION_MESSAGE);
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(this, "Save failed: " + ex.getMessage(),
					"PESLab6 (by villapilla)", JOptionPane.ERROR_MESSAGE);
		}
	}

	public void playWithNewExe() {
		extraLeaguesPan.playWithNewExe();
	}
}
