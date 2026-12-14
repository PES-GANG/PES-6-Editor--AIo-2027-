package editor;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

/**
 * Rebalance a club's player ratings relative to a reference league and N divisions below,
 * or by a direct stat delta (clamped to 40..99). Ported from FL-PES2021-EZ-EDITOR (ez-v0.1.11).
 */
final class RebalanceRatingsDialog {

	private static final double POINTS_PER_DIVISION = 4.5;

	private RebalanceRatingsDialog() {
	}

	static List<Integer> clubPlayers(OptionFile of, int club) {
		List<Integer> list = new ArrayList<Integer>();
		for (int s = 0; s < 32; s++) {
			int a = Squads.slot32 + club * 64 + s * 2;
			int pid = (of.toInt(of.data[a + 1]) << 8) | of.toInt(of.data[a]);
			if ((pid > 0 && pid < Player.total)
					|| (pid >= Player.firstEdit && pid < Player.firstEdit + Player.totalEdit)) {
				list.add(Integer.valueOf(pid));
			}
		}
		return list;
	}

	static double clubAverage(OptionFile of, int club) {
		List<Integer> pids = clubPlayers(of, club);
		if (pids.isEmpty()) {
			return 0.0;
		}
		double sum = 0.0;
		for (int i = 0; i < pids.size(); i++) {
			sum += FixStartingXIs.playerRating(of, pids.get(i).intValue());
		}
		return sum / pids.size();
	}

	/** Shift every ability99 stat of all players in club by delta, clamped to [40, 99]. */
	static int applyDelta(OptionFile of, int club, int delta) {
		if (delta == 0) {
			return 0;
		}
		List<Integer> pids = clubPlayers(of, club);
		for (int i = 0; i < pids.size(); i++) {
			int pid = pids.get(i).intValue();
			for (int k = 0; k < Stats.ability99.length; k++) {
				int cur = Stats.getValue(of, pid, Stats.ability99[k]);
				int nxt = Math.max(40, Math.min(99, cur + delta));
				Stats.setValue(of, pid, Stats.ability99[k], nxt);
			}
			Stats.setValue(of, pid, Stats.abilityEdited, 1);
		}
		return pids.size();
	}

	static boolean showDialog(Component parent, final OptionFile of, int initialClub) {
		if (of == null || of.fileName == null) {
			JOptionPane.showMessageDialog(parent, "Open an option file first.");
			return false;
		}
		final String[] clubNames = Clubs.getNames(of);
		final JComboBox<String> cbClub = new JComboBox<String>(clubNames);
		if (initialClub >= 0 && initialClub < clubNames.length) {
			cbClub.setSelectedIndex(initialClub);
		}

		final JComboBox<String> cbRef = new JComboBox<String>(clubNames);
		cbRef.setSelectedIndex(0);

		final JSpinner spDivs = new JSpinner(new SpinnerNumberModel(0, -3, 5, 1));
		final JSpinner spManual = new JSpinner(new SpinnerNumberModel(0, -25, 25, 1));
		final JLabel lblPreview = new JLabel(" ");
		final int[] computedDelta = new int[] { 0 };
		final boolean[] applied = new boolean[] { false };

		final Runnable updatePreview = new Runnable() {
			public void run() {
				int c = cbClub.getSelectedIndex();
				int r = cbRef.getSelectedIndex();
				int divs = ((Number) spDivs.getValue()).intValue();
				int manual = ((Number) spManual.getValue()).intValue();
				double curAvg = clubAverage(of, c);
				double refAvg = clubAverage(of, r);
				int delta = manual != 0 ? manual : (int) Math.round((refAvg - divs * POINTS_PER_DIVISION) - curAvg);
				computedDelta[0] = delta;
				double afterAvg = Math.max(40.0, Math.min(99.0, curAvg + delta));
				lblPreview.setText(String.format(
						"Current avg: %.1f  |  Reference: %.1f  |  Delta: %+d  ->  Projected: %.1f",
						curAvg, refAvg, delta, afterAvg));
			}
		};

		ActionListener al = new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				updatePreview.run();
			}
		};
		ChangeListener cl = new ChangeListener() {
			public void stateChanged(ChangeEvent e) {
				updatePreview.run();
			}
		};
		cbClub.addActionListener(al);
		cbRef.addActionListener(al);
		spDivs.addChangeListener(cl);
		spManual.addChangeListener(cl);
		updatePreview.run();

		final JDialog dlg = new JDialog(JOptionPane.getFrameForComponent(parent), "Rebalance team ratings (star level)", true);
		JPanel form = new JPanel(new GridLayout(0, 2, 8, 6));
		form.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
		form.add(new JLabel("Club to rebalance:"));
		form.add(cbClub);
		form.add(new JLabel("Reference club (tier baseline):"));
		form.add(cbRef);
		form.add(new JLabel("Divisions below reference (-3..5):"));
		form.add(spDivs);
		form.add(new JLabel("Manual stat delta (0 = use reference):"));
		form.add(spManual);

		JPanel south = new JPanel(new BorderLayout(8, 8));
		south.setBorder(BorderFactory.createEmptyBorder(0, 10, 10, 10));
		south.add(lblPreview, BorderLayout.NORTH);
		JPanel btns = new JPanel();
		JButton bApply = new JButton("Apply rebalance");
		JButton bCancel = new JButton("Cancel");
		btns.add(bApply);
		btns.add(bCancel);
		south.add(btns, BorderLayout.SOUTH);

		bApply.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				int c = cbClub.getSelectedIndex();
				int n = applyDelta(of, c, computedDelta[0]);
				applied[0] = n > 0;
				JOptionPane.showMessageDialog(dlg,
						"Adjusted " + n + " player(s) in " + clubNames[c] + " by " + computedDelta[0] + " stat points.",
						"Rebalance team ratings", JOptionPane.INFORMATION_MESSAGE);
				dlg.dispose();
			}
		});
		bCancel.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				dlg.dispose();
			}
		});

		dlg.getContentPane().add(form, BorderLayout.CENTER);
		dlg.getContentPane().add(south, BorderLayout.SOUTH);
		dlg.pack();
		dlg.setLocationRelativeTo(parent);
		dlg.setVisible(true);
		return applied[0];
	}
}
