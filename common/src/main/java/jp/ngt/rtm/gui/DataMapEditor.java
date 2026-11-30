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

package jp.ngt.rtm.gui;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableCellEditor;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.util.function.BiPredicate;
import java.util.function.Consumer;

/**
 * port: Minecraft-free (1.12 took the GuiSelectModel and read its ResourceState here). The rows, suggestions, filter
 * and the OK action come from {@link GuiSelectModel}, so the same window also runs in the Swing helper process on
 * macOS ({@link tw.com.c_trec.rtmr.gui.swing.SwingHelperMain}). Look and behaviour are the 1.12 ones.
 */
public class DataMapEditor extends JFrame {
    private static final int DATA_COL = 2;

    /** key, value -> accepted (1.12: the DataFormatter filter of the key; no filter = accepted) */
    private final BiPredicate<String, Object> filter;
    private final String[][] suggestions;
    private JTable table;
    private JButton buttonOK;

    /**
     * @param scale       1.12: Minecraft window height / 720 (at least 1)
     * @param rowData     [row]{key, type, data}, sorted by key
     * @param suggestions [row] input suggestions (null / empty = text field)
     * @param onOk        the rows on OK, [row]{key, type, data} (1.12 set them into the DataMap here)
     */
    public DataMapEditor(int scale, String[][] rowData, String[][] suggestions, BiPredicate<String, Object> filter, Consumer<String[][]> onOk) {
        this.filter = filter;
        this.suggestions = suggestions;
        this.init(scale, rowData, onOk);
        this.setVisible(true);
    }

    private void init(int scale, String[][] rowData, Consumer<String[][]> onOk) {
        scale = (scale <= 0) ? 1 : scale;//マルチで負値になるので
        int fontSize = 16 * scale;
        Font font = new Font("Arial", Font.PLAIN, fontSize);

        this.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        this.setBounds(32, 32, 480 * scale, 640 * scale);
        this.setTitle("DataMap Editor");

        String[] columnNames = {"Key", "Type", "Data"};
        JTable table = new DMEditorTable(font, fontSize, rowData, columnNames);
        this.table = table;

        JScrollPane scrollPane = new JScrollPane(table);
        this.getContentPane().add(scrollPane, BorderLayout.CENTER);

        JPanel buttonPanel = new JPanel();
        buttonPanel.setLayout(new FlowLayout());

        JButton buttonOK = new JButton("OK");
        this.buttonOK = buttonOK;
        buttonOK.setFont(font);
        buttonOK.addActionListener((event) -> {
            String[][] result = new String[rowData.length][];
            for (int j = 0; j < rowData.length; ++j) {
                result[j] = new String[]{
                        (String) table.getModel().getValueAt(j, 0),
                        (String) table.getModel().getValueAt(j, 1),
                        String.valueOf(table.getModel().getValueAt(j, 2))};
            }
            onOk.accept(result);
            this.dispose();
        });
        buttonPanel.add(buttonOK);

        JButton buttonCancel = new JButton("Cancel");
        buttonCancel.setFont(font);
        buttonCancel.addActionListener((event) -> {
            this.dispose();
        });
        buttonPanel.add(buttonCancel);

        this.getContentPane().add(buttonPanel, BorderLayout.SOUTH);
    }

    /** self-test hook (EDT only) */
    public JTable getTable() {
        return this.table;
    }

    /** self-test hook (EDT only) */
    public JButton getOkButton() {
        return this.buttonOK;
    }

    public class DMEditorTable extends JTable {
        public DMEditorTable(Font font, int fontSize, String[][] rowData, String[] columnNames) {
            super(new DefaultTableModel(rowData, columnNames) {
                @Override
                public boolean isCellEditable(int row, int column) {
                    return column == DATA_COL;//Data列以外は編集不可
                }

                @Override
                public void setValueAt(Object aValue, int row, int column) {
                    if (column == DATA_COL) {
                        String key = rowData[row][0];
                        if (!DataMapEditor.this.filter.test(key, aValue)) {
                            return;
                        }
                    }
                    super.setValueAt(aValue, row, column);
                }
            });

            this.setFont(font);
            this.setRowHeight(fontSize);

            String[][] array = new String[rowData.length][];
            for (int i = 0; i < array.length; ++i) {
                String[] suggestions = DataMapEditor.this.suggestions[i];
                if (suggestions == null || suggestions.length == 0) {
                    array[i] = new String[0];
                } else {
                    array[i] = suggestions;
                }
            }
            this.getColumnModel().getColumn(DataMapEditor.DATA_COL).setCellEditor(new DMECellEditor(font, array));
        }
    }

    /**
     * 入力候補が複数の場合はComboBox、そうでない場合はTextFieldを使う
     */
    public class DMECellEditor extends AbstractCellEditor implements TableCellEditor {
        /**
         * [row][num]
         */
        private final String[][] suggestions;

        private JTextField text;
        private JComboBox combo;
        private Object value;
        private Component editor;

        public DMECellEditor(Font font, String[][] sug) {
            this.suggestions = sug;

            this.text = new JTextField();
            this.text.setFont(font);
            this.text.setBorder(BorderFactory.createEmptyBorder());
            this.combo = new JComboBox();
            this.combo.setFont(font);
            this.combo.setBorder(BorderFactory.createEmptyBorder());
        }

        @Override
        public Object getCellEditorValue() {
            //return this.value;
            return this.getCellValue();
        }

        @Override
        public boolean stopCellEditing() {
            if (this.editor instanceof JComboBox) {
                if (this.combo.isEditable()) {
                    this.combo.actionPerformed(new ActionEvent(this, 0, ""));
                }
            }
            this.value = this.getCellValue();
            return super.stopCellEditing();
        }

        private Object getCellValue() {
            if (this.editor instanceof JComboBox) {
                return ((JComboBox) this.editor).getSelectedItem();
            } else if (this.editor instanceof JTextField) {
                return ((JTextField) this.editor).getText();
            }
            return "";
        }

        @Override
        public Component getTableCellEditorComponent(JTable table, Object value, boolean isSelected, int row, int column) {
            String[] sa = this.suggestions[row];
            if (sa.length > 0) {
                this.combo.removeAllItems();
                for (String s : sa) {
                    this.combo.addItem(s);
                }
                this.combo.setSelectedItem(value);
                this.editor = this.combo;
            } else {
                this.text.setText(value.toString());
                this.editor = text;
            }
            return this.editor;
        }
    }
}
