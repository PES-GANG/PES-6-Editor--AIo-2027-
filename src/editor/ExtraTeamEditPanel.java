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
import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * Right-hand editor card inside TeamPanel for PESLab6 Extra Leagues and
 * their External Teams (296..3193) + 22 Dummy players, allowing direct
 * editing from the Team tab.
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
	private final JTextField txtTeamName = new JTextField(16);
	private final JTextField txtTeamShort = new JTextField(4);
	private final DefaultListModel<String> squadModel = new DefaultListModel<String>();
	private final JList<String> squadList = new JList<String>(squadModel);
	private final JButton btnRenamePlayer = new JButton("Rename Player...");
	private final JButton btnChangeNum = new JButton("Change #...");
	private final JButton btnSaveTeam = new JButton("Save Team");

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
		p.setBorder(BorderFactory.createTitledBorder("Extra League (PESLab6+)"));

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
		JButton bPublish = new JButton("Save & Publish Runtime");
		r3.add(bAddTeam);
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
				saveAndRefresh("Renamed extra league to '" + name + "' and published runtime.");
			}
		};
		bSaveName.addActionListener(saveLgName);
		txtLgName.addActionListener(saveLgName);

		bLogo.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (project == null || currentLeague == null) {
					return;
				}
				JFileChooser ch = new JFileChooser(TeamTransfer.loadDirPref("lastDir.leaguePng", "lastDir.teamPng"));
				ch.setFileFilter(new FileNameExtensionFilter("Images (PNG, JPG, GIF, BMP)", "png", "jpg", "jpeg", "gif", "bmp"));
				if (ch.showOpenDialog(ExtraTeamEditPanel.this) != JFileChooser.APPROVE_OPTION) {
					return;
				}
				TeamTransfer.saveDirPref("lastDir.leaguePng", ch.getSelectedFile().getParentFile());
				try {
					project.assignLeagueLogo(currentLeague, ch.getSelectedFile());
					lgLogoBox.setImage(loadImg(project.resolveAssetFile(currentLeague.logoRelative)));
					saveAndRefresh("Updated league logo and published runtime.");
				} catch (Exception ex) {
					JOptionPane.showMessageDialog(ExtraTeamEditPanel.this, "Logo error: " + ex.getMessage());
				}
			}
		});

		bAddTeam.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (project == null || currentLeague == null) {
					return;
				}
				String sug = "Dummy FC " + (currentLeague.teamIds.size() + 1);
				Object in = JOptionPane.showInputDialog(ExtraTeamEditPanel.this,
						"New external team name (creates 22 Dummy players with numbers 1-22):",
						"Add External Team", JOptionPane.PLAIN_MESSAGE, null, null, sug);
				if (in == null) {
					return;
				}
				try {
					PesLab6Project.ExternalTeam t = project.createDefaultExternalTeam(currentLeague, in.toString().trim(), null);
					saveAndRefresh("Added team [" + t.id + "] " + t.name + " (22 Dummy players) & published.");
				} catch (Exception ex) {
					JOptionPane.showMessageDialog(ExtraTeamEditPanel.this, "Error: " + ex.getMessage());
				}
			}
		});

		bPublish.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				saveAndRefresh("Saved and published runtime.");
			}
		});
		return p;
	}

	private JPanel buildTeamCard() {
		JPanel p = new JPanel(new BorderLayout(6, 6));
		p.setBorder(BorderFactory.createTitledBorder("Extra League Team"));

		JPanel head = new JPanel();
		head.setLayout(new BoxLayout(head, BoxLayout.Y_AXIS));
		lblTeamTitle.setFont(lblTeamTitle.getFont().deriveFont(Font.BOLD, 13f));
		lblTeamTitle.setAlignmentX(LEFT_ALIGNMENT);
		head.add(lblTeamTitle);

		JPanel r1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
		r1.setAlignmentX(LEFT_ALIGNMENT);
		r1.add(new JLabel("Name:"));
		r1.add(txtTeamName);
		r1.add(new JLabel("Short:"));
		r1.add(txtTeamShort);
		r1.add(btnSaveTeam);
		head.add(r1);
		p.add(head, BorderLayout.NORTH);

		squadList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		JScrollPane sp = new JScrollPane(squadList);
		sp.setBorder(BorderFactory.createTitledBorder("Squad (22 Dummy players by default)"));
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
				saveAndRefresh("Updated team '" + currentExtTeam.name + "' and published runtime.");
			}
		};
		btnSaveTeam.addActionListener(saveTeam);
		txtTeamName.addActionListener(saveTeam);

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
				saveAndRefresh("Saved and published runtime.");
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
		lblStatus.setText("Edit league name, logo, or add external teams directly from Team tab.");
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
				+ (isExt ? "  (External Team)" : "  (Native Club assigned to Extra League)"));
		txtTeamName.setText(name);
		txtTeamName.setEnabled(isExt);
		txtTeamShort.setText(isExt ? ext.shortName : "");
		txtTeamShort.setEnabled(isExt);
		btnSaveTeam.setEnabled(isExt);
		btnRenamePlayer.setEnabled(isExt);
		btnChangeNum.setEnabled(isExt);
		refreshSquadList();
		lblStatus.setText(isExt
				? "Select any player to rename or change shirt number, then Save & Publish."
				: "This is a native club (64-203); edit its name/kits under its native club slot.");
		modeLayout.show(modeCards, MODE_TEAM);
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

	private int slotForListIndex(int listIdx) {
		if (currentExtTeam == null || listIdx < 0) {
			return -1;
		}
		int seen = 0;
		for (int s = 0; s < 32; s++) {
			if (currentExtTeam.roster[s] >= 0) {
				if (seen == listIdx) {
					return s;
				}
				seen++;
			}
		}
		return -1;
	}

	private void renameSelectedPlayer() {
		int slot = slotForListIndex(squadList.getSelectedIndex());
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
		int slot = slotForListIndex(squadList.getSelectedIndex());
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

	private void saveAndRefresh(String okMsg) {
		if (project == null) {
			return;
		}
		try {
			project.saveAndPublish(of);
			lblStatus.setText(okMsg);
			owner.refresh();
			if (owner.onExtraProjectChanged != null) {
				owner.onExtraProjectChanged.run();
			}
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(this, "Save & Publish failed:\n" + ex.getMessage(),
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
			setPreferredSize(new Dimension(64, 64));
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
