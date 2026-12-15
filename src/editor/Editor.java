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

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.Point;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.URL;

import java.util.List;
import java.util.ArrayList;

import javax.swing.ImageIcon;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JTabbedPane;

public class Editor extends JFrame {
	private JFileChooser chooser;

	private OptionFile of;

	private OptionFile of2;

	private File currentFile = null;

	private OptionFilter filter;

	protected EmblemPanel flagPanel;

	protected LogoPanel imagePanel;

	protected TransferPanel tranPanel;

	protected WENShopPanel wenShop;

	protected StadiumPanel stadPan;

	protected TeamPanel teamPan;

	protected LeaguePanel leaguePan;

	public static JFrame mainFrame;

	/** Editor windows open (File > New window); the program ends with the last one. */
	private static int openWindows = 0;

	JTabbedPane tabbedPane;

	PlayerImportDialog plImpDia;

	KitImportDialog kitImpDia;

	EmblemImportDialog flagImpDia;

	LogoImportDialog imageImpDia;

	PlayerDialog playerDia;

	EmblemChooserDialog flagChooser;

	FormationDialog teamDia;

	ImportPanel importPanel;

	LogoChooserDialog logoChooser;

	private CSVMaker csvMaker;

	private CSVLoader csvLoader;

	private JMenuItem csvItem;

	private JMenuItem csvLoadItem;

	private JMenuItem psdItem;

	private JMenuItem open2Item;

	private JMenuItem saveItem;

	private JMenuItem saveAsItem;

	private JFileChooser csvChooser;

	private JFileChooser csvImportChooser;

	private CSVSwitch csvSwitch;

	private CSVImportSwitch csvImportSwitch;

	private GlobalPanel globalPanel;

	private HelpDialog helpDia;

	private File settingsFile;

	static final String VERSION = readVersion();
	/** PESLab6 integration switch (set to false to hide the tab, the Play item and the extra leagues). */
	static final boolean PESLAB6_ENABLED = true;

	/** Version written by the build (file VERSION of the project), or "dev". */
	private static String readVersion() {
		try {
			java.io.InputStream in = Editor.class.getResourceAsStream("version.txt");
			if (in != null) {
				try {
					byte[] b = new byte[32];
					int n = in.read(b);
					String v = n > 0 ? new String(b, 0, n, "US-ASCII").trim() : "";
					if (v.length() > 0) {
						return v;
					}
				} finally {
					in.close();
				}
			}
		} catch (java.io.IOException e) {
			// fall through
		}
		return "dev";
	}

	static final String VERSION_NAME = "PES Editor " + VERSION + " AIo";

	private JMenuItem convertItem;

	private JMenuItem[] teamItems = new JMenuItem[0];

	public Editor() {
		super(VERSION_NAME);
		setIcon();
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);
		synchronized (Editor.class) {
			openWindows++;
		}
		addWindowListener(new java.awt.event.WindowAdapter() {
			public void windowClosed(java.awt.event.WindowEvent e) {
				synchronized (Editor.class) {
					openWindows--;
					if (openWindows <= 0) {
						System.exit(0);
					}
				}
			}
		});
		setResizable(false);
		Editor.mainFrame = this;

		filter = new OptionFilter();
		tabbedPane = new JTabbedPane();
		csvMaker = new CSVMaker();
		csvLoader = new CSVLoader();
		csvChooser = new JFileChooser();
		csvSwitch = new CSVSwitch();
		csvImportChooser = new JFileChooser();
		csvImportSwitch = new CSVImportSwitch();

		of = new OptionFile();
		of2 = new OptionFile();

		csvChooser.addChoosableFileFilter(new CSVFilter());
		csvChooser.setAcceptAllFileFilterUsed(false);
		csvChooser.setAccessory(csvSwitch);

		csvImportChooser.addChoosableFileFilter(new CSVFilter());
		csvImportChooser.setAcceptAllFileFilterUsed(false);
		csvImportChooser.setAccessory(csvImportSwitch);

		flagChooser = new EmblemChooserDialog(this, of);
		logoChooser = new LogoChooserDialog(this, of);
		plImpDia = new PlayerImportDialog(this, of, of2);
		kitImpDia = new KitImportDialog(this, of2);
		flagImpDia = new EmblemImportDialog(this, of2);
		imageImpDia = new LogoImportDialog(this, of, of2);
		playerDia = new PlayerDialog(this, of, plImpDia);

		teamDia = new FormationDialog(this, of);

		tranPanel = new TransferPanel(playerDia, of, teamDia);

		imagePanel = new LogoPanel(of, imageImpDia);
		globalPanel = new GlobalPanel(of, tranPanel);
		teamPan = new TeamPanel(of, tranPanel, flagChooser, of2, imagePanel,
				globalPanel, kitImpDia, logoChooser);
		flagPanel = new EmblemPanel(of, flagImpDia, teamPan);
		teamPan.flagPan = flagPanel;
		teamPan.squadDia = new TeamSquadDialog(this, of, playerDia);

		wenShop = new WENShopPanel(of);
		stadPan = new StadiumPanel(of, teamPan);
		leaguePan = new LeaguePanel(of);
		leaguePan.teamPan = teamPan;
		importPanel = new ImportPanel(of, of2, wenShop, stadPan, leaguePan,
				teamPan, flagPanel, imagePanel, tranPanel);

		helpDia = new HelpDialog(this);

		// Team first (like the game's team selection), Transfer as it was.
		// Emblem, Logo and Stadium tabs removed: emblems are edited from Team.
		tabbedPane.addTab("Team", null, teamPan, null);
		tabbedPane.addTab("Transfer", null, tranPanel, null);
		tabbedPane.addTab("League/Cup", null, leaguePan, null);
		chantsPan = new ChantsPanel(of);
		tabbedPane.addTab("Chants", null, chantsPan, null);
		callPan = new CallnamesPanel(of);
		tabbedPane.addTab("Callnames", null, callPan, null);
		pesLab6Pan = new PesLab6Panel(of);
		pesLab6Pan.onProjectSaved = new Runnable() {
			public void run() {
				teamPan.refresh();
			}
		};
		teamPan.onExtraProjectChanged = new Runnable() {
			public void run() {
				pesLab6Pan.refresh();
			}
		};
		if (PESLAB6_ENABLED) {
			tabbedPane.addTab("PESLab6 (by villapilla)", null, pesLab6Pan, null);
		}
		tabbedPane.addTab("PES / Shop", null, wenShop, null);
		// Stat Adjust and OF2 Import tabs removed (0.0.9); the panels are still
		// built because other code refreshes them.

		settingsFile = new File("PFE_settings.dat");
		chooser = new JFileChooser(loadSet());

		chooser.setAcceptAllFileFilterUsed(false);
		chooser.addChoosableFileFilter(filter);
		chooser.setAccessory(new OptionPreview(chooser));

		buildMenu();
		getContentPane().add(tabbedPane);
		pack();
		tabbedPane.setVisible(false);
		setVisible(true);
		openFile();
	}

	private ChantsPanel chantsPan;
	private CallnamesPanel callPan;
	private PesLab6Panel pesLab6Pan;

	/** Closes this editor and opens it again as administrator (Windows asks first). */
	/** Fixes > League mode: sizes: leagues_size.dat against the league table of PES6.exe. */
	void checkLeagueSizes() {
		String title = "League mode sizes";
		if (of.fileName == null) {
			JOptionPane.showMessageDialog(this, "Open an option file first.");
			return;
		}
		ExeLeagues ex = ExeLeagues.read(ExeLeagues.exeOf(of));
		if (!ex.ok()) {
			JOptionPane.showMessageDialog(this, ex.problem, title, JOptionPane.WARNING_MESSAGE);
			return;
		}
		LeagueSizes.Check c = LeagueSizes.check(of, ex.club);
		String[] names = LeagueSizes.names(of);
		StringBuilder b = new StringBuilder();
		for (int p = 0; p < LeagueSizes.LEAGUES; p++) {
			b.append(names[p] != null ? names[p] : LeagueSizes.KEY[p]).append(": ").append(LeagueSizes.count(ex.club, p))
					.append(" clubs, League mode plays ").append(c.want[p]).append('\n');
		}
		b.append(c.dll ? "(Kitserver leagues_size module: yes)\n\n" : "(Kitserver leagues_size module: no, the game's own sizes)\n\n");
		if (c.lines.isEmpty()) {
			JOptionPane.showMessageDialog(this, b + "All good.", title, JOptionPane.INFORMATION_MESSAGE);
			return;
		}
		b.append(c.text());
		if (!c.datChanges) {
			JOptionPane.showMessageDialog(this, b.toString(), title,
					c.crash ? JOptionPane.WARNING_MESSAGE : JOptionPane.INFORMATION_MESSAGE);
			return;
		}
		b.append("\nUpdate kitserver\\leagues_size.dat now? (a backup is kept; close the game first)");
		if (JOptionPane.showConfirmDialog(this, b.toString(), title, JOptionPane.OK_CANCEL_OPTION,
				JOptionPane.QUESTION_MESSAGE) != JOptionPane.OK_OPTION) {
			return;
		}
		try {
			String stamp = ExeLeagues.stamp();
			LeagueSizes.write(c, stamp);
			JOptionPane.showMessageDialog(this, "leagues_size.dat updated (backup leagues_size.dat.bak-" + stamp + ").",
					title, JOptionPane.INFORMATION_MESSAGE);
		} catch (Exception ex2) {
			JOptionPane.showMessageDialog(this, "Failed: " + ex2.getMessage(), title, JOptionPane.ERROR_MESSAGE);
		}
	}

	private void refreshAfterFix() {
		tranPanel.refresh();
		teamPan.refresh();
		callPan.refresh();
	}

	void restartAsAdmin() {
		if (JOptionPane.showConfirmDialog(this, "The editor will close and open again with administrator rights\n"
				+ "(Windows asks for permission). Save your option file first (File > Save).\n\nContinue?",
				"Restart as administrator", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) {
			return;
		}
		if (AdminRestart.restart(this)) {
			System.exit(0);
		}
	}

	private void buildMenu() {
		JMenuBar mb = new JMenuBar();
		JMenu menu = new JMenu("File");
		JMenu help = new JMenu("Help");
		JMenu tool = new JMenu("Tools");
		JMenuItem openItem = new JMenuItem("Open...");
		open2Item = new JMenuItem("Open OF2...");
		saveItem = new JMenuItem("Save");
		saveAsItem = new JMenuItem("Save As...");
		JMenuItem exitItem = new JMenuItem("Exit");
		JMenuItem newWinItem = new JMenuItem("New window (open another option file / patch)...");
		newWinItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				Point p = getLocation();
				Editor ed = new Editor();
				ed.setLocation(p.x + 40, p.y + 40);
			}
		});
		JMenuItem helpItem = new JMenuItem("PES Editor Help...");
		JMenuItem aboutItem = new JMenuItem("About...");
		convertItem = new JMenuItem("Convert OF2 > OF1");

		csvItem = new JMenuItem("Export stats to CSV file...");
		csvLoadItem = new JMenuItem("Import stats from CSV file...");

		psdItem = new JMenuItem("Get stats from PSD...");

		exitItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				dispose();
			}
		});
		openItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent o) {
				openFile();
			}
		});
		open2Item.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent o2) {
				openSourceFile();
			}
		});
		saveItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent v) {
				if (currentFile != null) {
					if (currentFile.delete() && of.saveXPS(currentFile)) {
						saveOkMsg(currentFile);
						chooser.setSelectedFile(null);
					} else {
						saveFailMsg();
					}
				}
			}
		});
		saveAsItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent a) {
				if (currentFile != null) {
					int returnVal = chooser.showSaveDialog(getContentPane());
					saveSet();
					if (returnVal == JFileChooser.APPROVE_OPTION) {
						File dest = chooser.getSelectedFile();
						if (of.format == 0) {
							if ((PESUtils.getExtension(dest) == null)
									|| !(PESUtils.getExtension(dest)
											.equals(PESUtils.xps))) {
								dest = new File(dest.getParent()
										+ File.separator + dest.getName()
										+ ".xps");
							}
						}
						if (of.format == 2) {
							if ((PESUtils.getExtension(dest) == null)
									|| !(PESUtils.getExtension(dest)
											.equals(PESUtils.psu))) {
								dest = new File(dest.getParent()
										+ File.separator + dest.getName()
										+ ".psu");
							}
						}
						if (of.format == 3) {
							if ((PESUtils.getExtension(dest) == null)
									|| !(PESUtils.getExtension(dest)
											.equals(PESUtils.max))) {
								dest = new File(dest.getParent()
										+ File.separator + dest.getName()
										+ ".max");
							}
						}

						if (fileNameLegal(dest.getName())) {
							if (dest.exists()) {
								int n = JOptionPane
										.showConfirmDialog(
												getContentPane(),
												dest.getName()
														+ "\nAlready exists in:\n"
														+ dest.getParent()
														+ "\nAre you sure you want to replace this file?",
												"Replace:  " + dest.getName(),
												JOptionPane.YES_NO_OPTION,
												JOptionPane.WARNING_MESSAGE,
												null);
								if (n == 0) {
									if (dest.delete() && of.saveXPS(dest)) {
										currentFile = dest;
										PatchConfig.get(of).rename(dest);
										setTitle(windowTitle());
										saveOkMsg(dest);
										chooser.setSelectedFile(null);
									} else {
										saveFailMsg();
									}
								}
							} else {

								if (of.saveXPS(dest)) {
									currentFile = dest;
									PatchConfig.get(of).rename(dest);
									setTitle(windowTitle());
									saveOkMsg(dest);
									chooser.setSelectedFile(null);
								} else {
									saveFailMsg();
								}

							}
						} else {
							illNameMsg();
						}
					}
				}
			}
		});

		helpItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent h) {
				helpDia.setVisible(true);
			}
		});

		aboutItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent h) {
				JOptionPane
						.showMessageDialog(
								getContentPane(),
								VERSION_NAME + "  (All in One)"
										+ "\n\n2026 javierchileno33 + Claude (Anthropic AI): in-game emblems, patch folders,"
										+ "\n   squad window with 3D faces/hair, boots, kits, leagues & slots (PES6.exe),"
										+ "\n   team/player import-export between patches"
										+ "\n\nBased on PES Editor 6.1.1:"
										+ "\n\u00a9 Copyright 2006-7 Compulsion"
										+ "\n2011, 2012 juce (CSV import feature)"
										+ "\n2019 PeterC10(Various enhancements)"
										+ "\n2017-19 lazanet (PSD connection)"
										+ "\n\nWebsite:\nwww.purplehaze.eclipse.co.uk"
										+ "\n\nContact:\npes_compulsion@yahoo.co.uk"
										+ "\n\nThis program is free software: you can redistribute it and/or modify"
										+ "\nit under the terms of the GNU General Public License as published by"
										+ "\nthe Free Software Foundation, either version 3 of the License, or"
										+ "\n(at your option) any later version."
										+ "\n\nThis program is distributed in the hope that it will be useful,"
										+ "\nbut WITHOUT ANY WARRANTY; without even the implied warranty of"
										+ "\nMERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the"
										+ "\nGNU General Public License for more details."
										+ "\n\nYou should have received a copy of the GNU General Public License"
										+ "\nalong with this program.  If not, see www.gnu.org/licenses."
										+ "\n\nThanks to:"
										+ "\nAbhishek, Arsenal666, djsaunders, dragonskin, Flipper, gothi,"
										+ "\nJayz123, JeffT, PLF, SFCMike, TheBoss, timo the owl, Tricky",
								"About " + VERSION_NAME,
								JOptionPane.PLAIN_MESSAGE, getIcon());
			}
		});

		csvItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent c) {
				if (currentFile != null) {
					int returnVal = csvChooser.showSaveDialog(getContentPane());
					if (returnVal == JFileChooser.APPROVE_OPTION) {
						File dest = csvChooser.getSelectedFile();
						// PeterC10 MOD: Always include column headings in the CSV export
						final boolean head = true;
						final boolean extra = csvSwitch.extra.isSelected();
						final boolean create = csvSwitch.create.isSelected();
						if ((PESUtils.getExtension(dest) == null)
								|| !(PESUtils.getExtension(dest)
										.equals(PESUtils.csv))) {
							dest = new File(dest.getParent() + File.separator
									+ dest.getName() + ".csv");
						}

						if (fileNameLegal(dest.getName())) {
							if (dest.exists()) {
								int n = JOptionPane
										.showConfirmDialog(
												getContentPane(),
												dest.getName()
														+ "\nAlready exists in:\n"
														+ dest.getParent()
														+ "\nAre you sure you want to replace this file?",
												"Replace:  " + dest.getName(),
												JOptionPane.YES_NO_OPTION,
												JOptionPane.WARNING_MESSAGE,
												null);
								if (n == 0) {
									final File f = new File(dest.getPath());
									final List<String> changes = new ArrayList<String>();
									final ProgressUI ui = new ProgressUI("CSV Export");
									ui.doTask(new ProgressTask() {
										public void doIt() {
											if (f.delete() && csvMaker.makeFile(
													ui, of, f, head, extra, create)) {
												saveOkMsg(f);
											} else {
												ui.done();
												saveFailMsg();
											}
										}
									});
								}
							} else {

								final File f = new File(dest.getPath());
								final ProgressUI ui = new ProgressUI("CSV Export");
								ui.doTask(new ProgressTask() {
									public void doIt() {
										if (csvMaker.makeFile(ui, of, f, head, extra, create)) {
											saveOkMsg(f);
										} else {
											saveFailMsg();
										}
									}
								});
							}
						} else {
							illNameMsg();
						}
					}
				}
			}
		});

		csvLoadItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent c) {
				if (currentFile != null) {
					int returnVal = csvImportChooser.showOpenDialog(getContentPane());
					if (returnVal == JFileChooser.APPROVE_OPTION) {
						File src = csvImportChooser.getSelectedFile();
						final boolean updateClubTeams = csvImportSwitch.updateClubTeams.isSelected();
						final boolean updateNationalTeams = csvImportSwitch.updateNationalTeams.isSelected();
						final boolean updateClassicTeams = csvImportSwitch.updateClassicTeams.isSelected();
						if ((PESUtils.getExtension(src) == null)
								|| !(PESUtils.getExtension(src)
										.equals(PESUtils.csv))) {
							src = new File(src.getParent() + File.separator
									+ src.getName() + ".csv");
						}

						if (fileNameLegal(src.getName())) {
							if (src.exists()) {
								final File f = new File(src.getPath());
								final List<String> changes = new ArrayList<String>();
								final ProgressUI ui = new ProgressUI("CSV Import");
								ui.doTask(new ProgressTask() {
									public void doIt() {
										if (csvLoader.loadFile(ui, of, f, updateClubTeams, updateNationalTeams, updateClassicTeams, changes)) {
											tranPanel.refresh();
											csvLoadOkMsg(f, changes);
										} else {
											csvLoadFailMsg();
										}
									}
								});
							}
						} else {
							illNameMsg();
						}
					}
				}
			}
		});
		
		psdItem.addActionListener(new ActionListener(){
			public void actionPerformed(ActionEvent c){
				new PSDConnPanel();
			}
		});

		convertItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent a) {
				System.arraycopy(of2.data, OptionFile.block[2], of.data,
						OptionFile.block[2], OptionFile.blockSize[2]);
				System.arraycopy(of2.data, OptionFile.block[3], of.data,
						OptionFile.block[3], OptionFile.blockSize[3]);
				System.arraycopy(of2.data, OptionFile.block[4], of.data,
						OptionFile.block[4], OptionFile.blockSize[4]);
				System.arraycopy(of2.data, OptionFile.block[5], of.data,
						OptionFile.block[5], OptionFile.blockSize[5]);
				System.arraycopy(of2.data, OptionFile.block[6], of.data,
						OptionFile.block[6], OptionFile.blockSize[6]);
				System.arraycopy(of2.data, OptionFile.block[7], of.data,
						OptionFile.block[7], OptionFile.blockSize[7]);
				System.arraycopy(of2.data, OptionFile.block[8], of.data,
						OptionFile.block[8], OptionFile.blockSize[8]);
				System.arraycopy(of2.data, 657116, of.data, 657116, 828);
				
				if (!of.isWE() && of2.isWE()) {
					Convert.allKitModel(of);
					Convert.allPlayers(of, Convert.WE2007_PES6);
				}
				if (of.isWE() && !of2.isWE()) {
					Convert.allPlayers(of, Convert.PES6_WE2007);
				}
				
				flagPanel.refresh();
				imagePanel.refresh();
				tranPanel.refresh();
				stadPan.refresh();
				teamPan.refresh();
				leaguePan.refresh();
				chantsPan.refresh();
				callPan.refresh();
				if (PESLAB6_ENABLED) {
					pesLab6Pan.refresh();
				}
				importPanel.disableAll();
				convertItem.setEnabled(false);
			}
		});

		JMenuItem selectItem = new JMenuItem("Select...");
		selectItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				selectDialog();
			}
		});
		menu.add(newWinItem);
		menu.addSeparator();
		menu.add(selectItem);
		menu.add(openItem);
		menu.add(saveItem);
		menu.add(saveAsItem);
		menu.add(exitItem);
		JMenuItem gameDirItem = new JMenuItem("Folders of this patch (emblems, faces, leagues)...");
		gameDirItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (currentFile == null) {
					return;
				}
				if (PatchConfig.get(of).showDialog(Editor.this,
						"Game folder and patch files of this option file.\n"
								+ "Leave a field empty to search for it automatically inside the game folder.")) {
					teamPan.refreshBadge();
					teamPan.updateInfo();
					setTitle(windowTitle());
				}
			}
		});
		JMenuItem expItem = new JMenuItem("Export selected team (Team tab)...");
		expItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				int i = teamPan.selectedTeam();
				if (i < 0) {
					JOptionPane.showMessageDialog(Editor.this, "Select a team in the Team tab.");
					return;
				}
				TeamTransfer.exportTeam(Editor.this, of, i);
			}
		});
		JMenuItem impItem = new JMenuItem("Import team over the selected one (Team tab)...");
		impItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				int i = teamPan.selectedTeam();
				if (i < 0) {
					JOptionPane.showMessageDialog(Editor.this, "In the Team tab, select the team you want to replace.");
					return;
				}
				teamPan.importTeam(i);
			}
		});
		JMenuItem sortItem = new JMenuItem("Sort all club leagues A-Z...");
		sortItem.setToolTipText("Puts the clubs of every league in alphabetical order, in the game too (they swap slots)");
		sortItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (of.fileName == null) {
					JOptionPane.showMessageDialog(Editor.this, "Open an option file first.");
					return;
				}
				teamPan.sortAllLeagues();
			}
		});
		JMenu teamsLeaguesMenu = new JMenu("Teams & Leagues");
		teamsLeaguesMenu.add(sortItem);
		teamsLeaguesMenu.addSeparator();
		teamsLeaguesMenu.add(expItem);
		teamsLeaguesMenu.add(impItem);
		teamsLeaguesMenu.addSeparator();
		JMenuItem expLeagueItem = new JMenuItem("Export League Pack (.pes6league)...");
		expLeagueItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				LeaguePackIO.exportLeagueDialog(Editor.this, of);
			}
		});
		JMenuItem impLeagueItem = new JMenuItem("Import League Pack (.pes6league)...");
		impLeagueItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (LeaguePackIO.importLeagueDialog(Editor.this, of, flagChooser)) {
					refreshAfterFix();
				}
			}
		});
		JMenuItem undoLeagueItem = new JMenuItem("Undo last League Pack import");
		undoLeagueItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (LeaguePackIO.undoLastImport(Editor.this, of)) {
					refreshAfterFix();
				}
			}
		});
		teamsLeaguesMenu.add(expLeagueItem);
		teamsLeaguesMenu.add(impLeagueItem);
		teamsLeaguesMenu.add(undoLeagueItem);
		teamsLeaguesMenu.addSeparator();
		JMenuItem rebalanceItem = new JMenuItem("Rebalance team ratings (star level)...");
		rebalanceItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				int sel = teamPan.selectedTeam();
				if (RebalanceRatingsDialog.showDialog(Editor.this, of, sel >= 0 && sel < Clubs.total ? sel : 0)) {
					refreshAfterFix();
				}
			}
		});
		JMenuItem fixXiItem = new JMenuItem("Fix starting XIs of all teams...");
		fixXiItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (FixStartingXIs.runDialog(Editor.this, of)) {
					refreshAfterFix();
				}
			}
		});
		teamsLeaguesMenu.add(rebalanceItem);
		teamsLeaguesMenu.add(fixXiItem);

		JMenu patchMenu = new JMenu("Patch & System");
		patchMenu.add(gameDirItem);
		JMenuItem playLabItem = new JMenuItem("Play with new exe");
		playLabItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				pesLab6Pan.playWithNewExe();
			}
		});
		if (PESLAB6_ENABLED) {
			patchMenu.add(playLabItem);
		}

		tool.add(teamsLeaguesMenu);
		tool.add(patchMenu);
		JMenu fixes = new JMenu("Fixes (beta)");
		fixes.setToolTipText("Known game bugs the editor can check and repair, grouped by game mode");
		JMenuItem allFixItem = new JMenuItem("Check everything...");
		allFixItem.setToolTipText("Checks all fixes in one report and repairs what is needed");
		allFixItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (of.fileName == null) {
					JOptionPane.showMessageDialog(Editor.this, "Open an option file first.");
					return;
				}
				if (Fixes.checkAll(Editor.this, of)) {
					refreshAfterFix();
				}
			}
		});

		// --- Master League category ---
		JMenu mlMenu = new JMenu("Master League");
		JMenu mlVisualMenu = new JMenu("Visual / UI");
		JMenu mlFuncMenu = new JMenu("Functional");
		JMenu mlExtrasMenu = new JMenu("Extras");

		JMenuItem selFixItem = new JMenuItem("Team selector pages & League Structure (PES6.exe)...");
		selFixItem.setToolTipText("Fixes Master League team selection pages that are cut or show Edited/hidden teams (Table A + 0x6DCAC0/0x6DCB30)");
		selFixItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (of.fileName == null) {
					JOptionPane.showMessageDialog(Editor.this, "Open an option file first.");
					return;
				}
				Fixes.selectorDialog(Editor.this, of);
			}
		});
		mlVisualMenu.add(selFixItem);

		JMenuItem mlIdsChooseItem = new JMenuItem("Unused player IDs 4784-4999 (compare & choose fix)...");
		mlIdsChooseItem.setToolTipText("Compares moving players to safe Option File slots (recommended) vs. patching PES6.exe (ml5000)");
		mlIdsChooseItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (of.fileName == null) {
					JOptionPane.showMessageDialog(Editor.this, "Open an option file first.");
					return;
				}
				if (Fixes.unusedIdsChooserDialog(Editor.this, of)) {
					refreshAfterFix();
				}
			}
		});
		JMenuItem mlFixItem = new JMenuItem("Move players to safe slots (Option File - Recommended)...");
		mlFixItem.setToolTipText("Recommended over patching PES6.exe: moves squad players out of unused IDs (4784-4999) into safe slots (< 4414) and remaps GDB");
		mlFixItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (of.fileName == null) {
					JOptionPane.showMessageDialog(Editor.this, "Open an option file first.");
					return;
				}
				if (MasterLeagueFix.runDialog(Editor.this, of)) {
					refreshAfterFix();
				}
			}
		});
		JMenuItem ml5000Item = new JMenuItem("Allow IDs 4784-4999 natively (PES6.exe patch)...");
		ml5000Item.setToolTipText("Patches PES6.exe (ml5000) so IDs 4784-4999 keep real stats, salary/price, AI transfers and save/load in Master League");
		ml5000Item.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (of.fileName == null) {
					JOptionPane.showMessageDialog(Editor.this, "Open an option file first.");
					return;
				}
				Fixes.ml5000Dialog(Editor.this, of);
			}
		});
		mlFuncMenu.add(mlIdsChooseItem);
		mlFuncMenu.addSeparator();
		mlFuncMenu.add(mlFixItem);
		mlFuncMenu.add(ml5000Item);

		JMenuItem restoreItem = new JMenuItem("Restore lost free agents from an older Option File...");
		restoreItem.setToolTipText("Brings back free agents that older imports or slot relocations replaced, into empty or duplicate slots only");
		restoreItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (of.fileName == null) {
					JOptionPane.showMessageDialog(Editor.this, "Open an option file first.");
					return;
				}
				if (FreeAgentRestore.runDialog(Editor.this, of)) {
					refreshAfterFix();
				}
			}
		});
		mlExtrasMenu.add(restoreItem);

		mlMenu.add(mlVisualMenu);
		mlMenu.add(mlFuncMenu);
		mlMenu.add(mlExtrasMenu);

		// --- League Mode category ---
		JMenu leagueMenu = new JMenu("League Mode");
		JMenu leagueFuncMenu = new JMenu("Functional");
		JMenuItem sizesItem = new JMenuItem("Fix league team counts (leagues_size.dat)...");
		sizesItem.setToolTipText("Makes League mode play the exact number of clubs in each league (prevents crashes or missing teams)");
		sizesItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				checkLeagueSizes();
			}
		});
		leagueFuncMenu.add(sizesItem);
		leagueMenu.add(leagueFuncMenu);

		JMenuItem embFixItem = new JMenuItem("Restore patch emblems shadowed by vanilla afs2fs (#535/#536)...");
		embFixItem.setToolTipText("Backs up and removes accidental vanilla unnamed_535.flg / unnamed_536.flg files in kitserver/dat/0_text.afs that hide patched 0_text.afs emblems");
		embFixItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (of.fileName == null) {
					JOptionPane.showMessageDialog(Editor.this, "Open an option file first.");
					return;
				}
				if (Fixes.emblemOverrideDialog(Editor.this, of)) {
					refreshAfterFix();
				}
			}
		});

		fixes.add(allFixItem);
		fixes.add(embFixItem);
		fixes.addSeparator();
		fixes.add(mlMenu);
		fixes.add(leagueMenu);
		JMenuItem coreItem = new JMenuItem("Install core modules (Kitserver 6)...");
		coreItem.setToolTipText("Puts the base kitserver modules in a game folder, for example a clean PES 6");
		coreItem.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				KitserverInstall.showDialog(Editor.this, of.fileName == null ? null : of);
			}
		});
		tool.add(coreItem);
		if (AdminRestart.windows()) {
			final boolean admin = AdminRestart.elevated();
			JMenuItem adminItem = new JMenuItem(admin ? "Running as administrator" : "Restart as administrator...");
			adminItem.setEnabled(!admin && AdminRestart.jar() != null);
			adminItem.setToolTipText("For game folders that need administrator rights (for example under C:\\Program Files)");
			adminItem.addActionListener(new ActionListener() {
				public void actionPerformed(ActionEvent e) {
					restartAsAdmin();
				}
			});
			tool.addSeparator();
			tool.add(adminItem);
		}
		teamItems = new JMenuItem[] { gameDirItem, expItem, impItem };
		for (int k = 0; k < teamItems.length; k++) {
			teamItems[k].setEnabled(false);
		}
		mb.add(menu);
		mb.add(tool);
		mb.add(fixes);
		javax.swing.JButton donateBut = new javax.swing.JButton("Donate");
		donateBut.setFocusable(false);
		donateBut.setBorderPainted(false);
		donateBut.setContentAreaFilled(false);
		donateBut.setForeground(new java.awt.Color(0x00, 0x66, 0xCC));
		donateBut.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
		donateBut.setToolTipText("Support PES Editor AIo on Ko-fi (https://ko-fi.com/javierchileno33)");
		donateBut.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				final String url = "https://ko-fi.com/javierchileno33";
				try {
					if (java.awt.Desktop.isDesktopSupported()
							&& java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.BROWSE)) {
						java.awt.Desktop.getDesktop().browse(new java.net.URI(url));
						return;
					}
				} catch (Exception ex) {
					// fall through to dialog
				}
				JOptionPane.showMessageDialog(Editor.this, "Support PES Editor AIo on Ko-fi:\n" + url,
						"Donate", JOptionPane.INFORMATION_MESSAGE);
			}
		});
		mb.add(donateBut);
		setJMenuBar(mb);
		csvItem.setEnabled(false);
		csvLoadItem.setEnabled(false);
		psdItem.setEnabled(false);
		open2Item.setEnabled(false);
		saveItem.setEnabled(false);
		saveAsItem.setEnabled(false);
		convertItem.setEnabled(false);
	}

	private boolean fileNameLegal(String fileName) {
		boolean legal = true;
		if (fileName.indexOf("\\") != -1) {
			legal = false;
		}
		if (fileName.indexOf("/") != -1) {
			legal = false;
		}
		if (fileName.indexOf(":") != -1) {
			legal = false;
		}
		if (fileName.indexOf("*") != -1) {
			legal = false;
		}
		if (fileName.indexOf("?") != -1) {
			legal = false;
		}
		if (fileName.indexOf("\"") != -1) {
			legal = false;
		}
		if (fileName.indexOf("<") != -1) {
			legal = false;
		}
		if (fileName.indexOf(">") != -1) {
			legal = false;
		}
		if (fileName.indexOf("|") != -1) {
			legal = false;
		}
		return legal;
	}

	private void saveFailMsg() {
		JOptionPane.showMessageDialog(getContentPane(), "Save failed", "Error",
				JOptionPane.ERROR_MESSAGE);
	}

	private void openFailMsg() {
		JOptionPane.showMessageDialog(getContentPane(), "Could not open file",
				"Error", JOptionPane.ERROR_MESSAGE);
	}

	private void saveOkMsg(File dest) {
		JOptionPane.showMessageDialog(getContentPane(), dest.getName()
				+ "\nSaved in:\n" + dest.getParent(),
				"File Successfully Saved", JOptionPane.INFORMATION_MESSAGE);
	}

	private void csvLoadFailMsg() {
		JOptionPane.showMessageDialog(getContentPane(), "Could not import data",
				"CSV Import Error", JOptionPane.ERROR_MESSAGE);
	}

	private void csvLoadOkMsg(File src, List<String> changes) {
		StringBuilder message = new StringBuilder("Players data imported from:\n" + src.getPath());
		if (!changes.isEmpty()) {
			message.append("\n\nChanges made ("+changes.size()+"):");
			for (int i=0; i<Math.min(changes.size(),15); i++) {
				message.append("\n"+changes.get(i));
			}
			if (changes.size()>15) {
				message.append("\n...");
				message.append("\n"+changes.get(changes.size()-1));
			}
		}
		JOptionPane.showMessageDialog(getContentPane(),
				message.toString(),
				"CSV Import Done", JOptionPane.INFORMATION_MESSAGE);
	}

	private void illNameMsg() {
		JOptionPane
				.showMessageDialog(
						getContentPane(),
						"File name cannot contain the following characters:\n\\ / : * ? \" < > |",
						"Error", JOptionPane.ERROR_MESSAGE);
	}

	private void setIcon() {
		URL imageURL = this.getClass().getResource("data/icon.png");
		if (imageURL != null) {
			ImageIcon icon = new ImageIcon(imageURL);
			setIconImage(icon.getImage());
		}
	}

	private ImageIcon getIcon() {
		ImageIcon icon = null;
		URL imageURL = this.getClass().getResource("data/icon.png");
		if (imageURL != null) {
			icon = new ImageIcon(imageURL);
		}
		return icon;
	}

	/** Option file and patch in the title, so two windows can be told apart. */
	private String windowTitle() {
		if (currentFile == null) {
			return VERSION_NAME;
		}
		String t = VERSION_NAME + " - " + currentFile.getName();
		File p = currentFile.getAbsoluteFile().getParentFile();
		StringBuilder where = new StringBuilder();
		for (int k = 0; p != null && k < 3; k++, p = p.getParentFile()) {
			where.insert(0, p.getName() + (where.length() > 0 ? "\\" : ""));
		}
		t += "  [" + where + "]";
		File g = PatchConfig.get(of).gameDir();
		if (g != null) {
			t += "  -  game: " + g.getName();
		}
		return t;
	}

	/** Opens the second (source) Option File and asks for its game folder, so kits/faces/emblems can be imported from it. */
	private boolean openSourceFile() {
		chooser.setDialogTitle("Select the SOURCE Option File (to import teams and leagues from)");
		int returnVal = chooser.showOpenDialog(getContentPane());
		chooser.setDialogTitle(null);
		if (returnVal == JFileChooser.APPROVE_OPTION && filter.accept(chooser.getSelectedFile())) {
			if (chooser.getSelectedFile().isFile() && of2.readXPS(chooser.getSelectedFile())) {
				Squads.fixAll(of2);
				PatchConfig.get(of2).attach(chooser.getSelectedFile(), this);
				PatchConfig.get(of2).showDialog(this, "Choose the game folder / executable (PES6.exe) of the SOURCE patch.\n"
						+ "Kits, faces and emblems of its teams are read from there when you import them.");
				plImpDia.refresh();
				flagImpDia.of2Open = true;
				imageImpDia.refresh();
				importPanel.refresh();
				flagPanel.refresh();
				teamPan.list.setToolTipText("Double click to import kit from OF2");
				convertItem.setEnabled(of.fileName != null);
				return true;
			}
			teamPan.list.setToolTipText(null);
			plImpDia.of2Open = false;
			flagImpDia.of2Open = false;
			imageImpDia.of2Open = false;
			flagPanel.refresh();
			importPanel.refresh();
			convertItem.setEnabled(false);
			openFailMsg();
		}
		return false;
	}

	/** File > Select...: change the active patch or choose the source patch to import from. */
	private void selectDialog() {
		final javax.swing.JDialog d = new javax.swing.JDialog(this, "Select", true);
		javax.swing.JPanel p = new javax.swing.JPanel(new java.awt.GridLayout(0, 1, 6, 6));
		p.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 10, 10, 10));
		final javax.swing.JLabel active = new javax.swing.JLabel("Active patch: "
				+ (currentFile != null ? currentFile.getPath() : "(none)"));
		final javax.swing.JLabel source = new javax.swing.JLabel("Source patch: "
				+ (of2.fileName != null ? of2.fileName : "(none)"));
		javax.swing.JButton bActive = new javax.swing.JButton("Choose another Option File + game folder (active patch)...");
		bActive.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				File before = currentFile;
				openFile();
				if (currentFile != null && currentFile != before) {
					PatchConfig.get(of).showDialog(Editor.this, "Choose the game folder / executable (PES6.exe) for this Option File.");
				}
				active.setText("Active patch: " + (currentFile != null ? currentFile.getPath() : "(none)"));
			}
		});
		javax.swing.JButton bSource = new javax.swing.JButton("Choose source Option File + game folder (to import from)...");
		bSource.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (openSourceFile()) {
					source.setText("Source patch: " + of2.fileName);
				}
			}
		});
		javax.swing.JButton bImport = new javax.swing.JButton("Import a league from the source patch (with kits)...");
		bImport.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				if (SourceImport.show(Editor.this, of, of2, teamPan, flagChooser)) {
					refreshAfterFix();
				}
			}
		});
		javax.swing.JButton bClose = new javax.swing.JButton("Close");
		bClose.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				d.dispose();
			}
		});
		p.add(active);
		p.add(bActive);
		p.add(source);
		p.add(bSource);
		p.add(bImport);
		p.add(bClose);
		d.setContentPane(p);
		d.pack();
		d.setLocationRelativeTo(this);
		d.setVisible(true);
	}

	private void openFile() {
		int returnVal = chooser.showOpenDialog(getContentPane());
		saveSet();
		if (returnVal == JFileChooser.APPROVE_OPTION
				&& filter.accept(chooser.getSelectedFile())) {
			if (chooser.getSelectedFile().isFile()
					&& of.readXPS(chooser.getSelectedFile())) {
				currentFile = chooser.getSelectedFile();
				Squads.fixAll(of);
				PatchConfig.get(of).attach(currentFile, this);
				Fixes.offerEmblemOverrideFixOnOpen(this, of);
				setTitle(windowTitle());
				for (int k = 0; k < teamItems.length; k++) {
					teamItems[k].setEnabled(true);
				}
				flagPanel.refresh();
				imagePanel.refresh();
				tranPanel.refresh();
				wenShop.wenPanel.refresh();
				wenShop.shopPanel.status.setText("");
				stadPan.refresh();
				teamPan.refresh();
				leaguePan.refresh();
				chantsPan.refresh();
				callPan.refresh();
				if (PESLAB6_ENABLED) {
					pesLab6Pan.refresh();
				}
				tabbedPane.setVisible(true);
				importPanel.refresh();
				csvItem.setEnabled(true);
				psdItem.setEnabled(true);
				csvLoadItem.setEnabled(true);
				open2Item.setEnabled(true);
				saveItem.setEnabled(true);
				saveAsItem.setEnabled(true);

				if (of2.fileName != null) {
					convertItem.setEnabled(true);
				} else {
					convertItem.setEnabled(false);
				}
				
			} else {
				csvItem.setEnabled(false);
				csvLoadItem.setEnabled(false);
				psdItem.setEnabled(false);
				open2Item.setEnabled(false);
				saveItem.setEnabled(false);
				saveAsItem.setEnabled(false);
				tabbedPane.setVisible(false);

				convertItem.setEnabled(false);
				setTitle(VERSION_NAME);
				openFailMsg();
			}
		}
	}

	private boolean saveSet() {
		boolean done = true;
		if (chooser.getCurrentDirectory() != null) {
			try {
				if (settingsFile.exists()) {
					settingsFile.delete();
				}
				FileOutputStream out = new FileOutputStream(settingsFile);
				ObjectOutputStream s = new ObjectOutputStream(out);
				s.writeObject(chooser.getCurrentDirectory());
				s.flush();
				s.close();
				out.close();
			} catch (IOException e) {
				done = false;
			}
		}
		return done;
	}

	private File loadSet() {
		File dir = null;
		if (settingsFile.exists()) {
			try {
				FileInputStream in = new FileInputStream(settingsFile);
				ObjectInputStream s = new ObjectInputStream(in);
				dir = (File) s.readObject();

				s.close();
				in.close();
				if (dir != null && !dir.exists()) {
					dir = null;
				}
			} catch (Exception e) {
			}
		}
		return dir;
	}

	/** Starts the editor again with a bigger heap when it began with a small one (big league packs). */
	private static boolean relaunchWithMoreMemory(String[] args) {
		try {
			if (Runtime.getRuntime().maxMemory() >= 1500L * 1024 * 1024 || args.length > 0
					|| !"64".equals(System.getProperty("sun.arch.data.model"))
					|| System.getProperty("pes6.relaunched") != null) {
				return false;
			}
			File jar = AdminRestart.jar();
			if (jar == null) {
				return false;
			}
			File java = new File(System.getProperty("java.home"), "bin" + File.separator
					+ (AdminRestart.windows() ? "javaw.exe" : "java"));
			if (!java.isFile()) {
				return false;
			}
			new ProcessBuilder(java.getAbsolutePath(), "-Xmx3g", "-Dpes6.relaunched=1", "-jar", jar.getAbsolutePath())
					.directory(new File(System.getProperty("user.dir"))).start();
			return true;
		} catch (Exception e) {
			return false;
		}
	}

	public static void main(String[] args) throws IOException {
		if (relaunchWithMoreMemory(args)) {
			return;
		}
		javax.swing.SwingUtilities.invokeLater(new Runnable() {
            public void run() {
            	PESUtils.systemUI();
        		System.setProperty("swing.metalTheme", "steel");
                new Editor();
            }
        });
	}
}
