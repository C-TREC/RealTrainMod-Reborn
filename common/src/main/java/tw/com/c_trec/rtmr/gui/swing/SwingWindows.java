/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package tw.com.c_trec.rtmr.gui.swing;

import javax.swing.*;
import java.awt.*;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * port: the 1.12 colour chooser (GuiSelectModel#openColorChooser) and signboard font list (GuiSignboard#openFontGui /
 * openListGui) as Minecraft-free code, used in the game process (Windows / Linux) and in the Swing helper process
 * (macOS, {@link SwingHelperMain}). The windows are built exactly as in 1.12.
 */
public final class SwingWindows {
    /** root pane client property: the JColorChooser / the font JComboBox / the OK JButton (self-test hooks) */
    public static final String PROP_CHOOSER = "rtm.chooser", PROP_BOX = "rtm.box", PROP_OK = "rtm.ok";

    private SwingWindows() {
    }

    /** 1.12 GuiSelectModel#openColorChooser; onChange gets every selection change (RGB) */
    public static JFrame openColorChooser(int initial, IntConsumer onChange) {
        JFrame frame = new JFrame();
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        frame.setBounds(20, 20, 450, 400);
        frame.setTitle("Select Color");

        JColorChooser chooser = new JColorChooser(new Color(initial));
        chooser.getSelectionModel().addChangeListener((event) -> {
            int color = chooser.getColor().getRGB() & 0xFFFFFF;//ARGB
            onChange.accept(color);
        });
        frame.getContentPane().add(chooser, BorderLayout.CENTER);
        frame.getRootPane().putClientProperty(PROP_CHOOSER, chooser);

        frame.setVisible(true);
        return frame;
    }

    /**
     * 1.12 GuiSignboard#openFontGui; onOk gets Font#getName of the selection.
     *
     * @param closeIsCancel false = 1.12 (the close box does nothing, only OK / Cancel close it); the helper process
     *                      passes true so that closing its window cancels
     */
    public static JFrame openFontList(String prevFont, boolean closeIsCancel, Consumer<String> onOk) {
        GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
        Font[] fonts = ge.getAllFonts();
        int index = 0;
        for (int i = 0; i < fonts.length; ++i) {
            if (prevFont.equals(fonts[i].getFontName())) {
                index = i;
                break;
            }
        }
        JComboBox<Font> box = new JComboBox<>(fonts);
        box.setSelectedIndex(index);
        box.setRenderer(new ComboItemFont());

        return openListGui("Select Font", box, closeIsCancel, () -> onOk.accept(((Font) box.getSelectedItem()).getName()));
    }

    /** 1.12 GuiSignboard#openListGui */
    private static <E> JFrame openListGui(String name, JComboBox<E> box, boolean closeIsCancel, Runnable ok) {
        JFrame frame = new JFrame(name);
        frame.setDefaultCloseOperation(closeIsCancel ? JFrame.DISPOSE_ON_CLOSE : JFrame.DO_NOTHING_ON_CLOSE);
        frame.setSize(320, 180);
        frame.setLocationByPlatform(true);
        frame.setResizable(false);

        JPanel panelSelectFont = new JPanel();
        panelSelectFont.add(box);

        JButton buttonOK = new JButton("OK");
        buttonOK.addActionListener((event) -> {
            ok.run();
            frame.dispose();
        });
        JButton buttonCancel = new JButton("Cancel");
        buttonCancel.addActionListener((event) -> {
            frame.dispose();
        });
        JPanel panelButton = new JPanel();
        panelButton.setLayout(new BoxLayout(panelButton, BoxLayout.X_AXIS));
        panelButton.add(buttonOK);
        panelButton.add(buttonCancel);

        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.add(panelSelectFont);
        panel.add(panelButton);

        frame.getContentPane().add(panel);
        frame.getRootPane().putClientProperty(PROP_BOX, box);
        frame.getRootPane().putClientProperty(PROP_OK, buttonOK);

        frame.setVisible(true);
        return frame;
    }

    /** 1.12 GuiSignboard.ComboItemFont */
    public static class ComboItemFont extends JLabel implements ListCellRenderer {
        public ComboItemFont() {
            this.setOpaque(true);
        }

        @Override
        public Component getListCellRendererComponent(JList list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
            Font font = (Font) value;
            this.setText(font.getName());
            this.setFont(new Font(font.getName(), font.getStyle(), 12));
            if (isSelected) {
                this.setForeground(Color.white);
                this.setBackground(Color.black);
            } else {
                this.setForeground(Color.black);
                this.setBackground(Color.white);
            }
            return this;
        }
    }
}
