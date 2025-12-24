package com.aotudns.gui;

import com.aotudns.config.AppConfig;
import com.aotudns.config.ConfigService;
import com.aotudns.config.DnsPreset;
import com.aotudns.service.DnsService;
import com.aotudns.system.NetshExecutor;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Desktop;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Dimension;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 简单的 Swing 界面，提供预设选择与应用。
 */
public class DnsSwitcherGuiApp extends JFrame {

    private final DnsService dnsService;
    private AppConfig config;
    private JPanel presetButtonsPanel;
    private JLabel selectedLabel;
    private JCheckBox enabledCheck;
    private JComboBox<DnsService.NetInterface> interfaceCombo;
    private JTextArea presetDetails;
    private JButton dhcpButton;
    private DnsPreset selectedPreset;
    private DnsPreset appliedPreset; // 当前已应用的预设
    private Map<String, JButton> presetButtonMap = new HashMap<>(); // 预设名称到按钮的映射
    private JTextArea logArea;
    private JScrollPane debugScroll;
    private JCheckBox debugCheck;

    public DnsSwitcherGuiApp() throws IOException {
        super("aotuDNS 切换器");
        this.dnsService = new DnsService(new ConfigService(), new NetshExecutor());
        this.dnsService.setLogger(this::logDebug);
        initUi();
        loadConfig();
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setSize(640, 480);
        setLocationRelativeTo(null);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                new DnsSwitcherGuiApp().setVisible(true);
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(null,
                        "初始化失败: " + ex.getMessage(),
                        "错误",
                        JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    private void initUi() {
        presetButtonsPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 12));

        selectedLabel = new JLabel("请选择 DNS 预设");
        selectedLabel.setFont(selectedLabel.getFont().deriveFont(Font.BOLD, 14f));

        JPanel top = new JPanel(new BorderLayout(8, 8));
        top.add(new JLabel("单击按钮立即切换 DNS:"), BorderLayout.WEST);
        top.add(selectedLabel, BorderLayout.CENTER);

        presetDetails = new JTextArea();
        presetDetails.setEditable(false);
        presetDetails.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));

        enabledCheck = new JCheckBox("启用该预设");
        enabledCheck.setVisible(false); // 逻辑上不再需要"启用"开关，保持字段仅为兼容旧配置

        interfaceCombo = new JComboBox<>();
        interfaceCombo.addActionListener(e -> onInterfaceSelected());

        JPanel interfacePanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        interfacePanel.add(new JLabel("选择网卡:"));
        interfacePanel.add(interfaceCombo);

        dhcpButton = new JButton("清空 DNS");
        JButton refreshButton = new JButton("刷新配置");
        JButton openConfigButton = new JButton("打开配置文件");
        JButton verifyButton = new JButton("查看当前 DNS");

        dhcpButton.addActionListener(e -> resetSelectedInterface());
        refreshButton.addActionListener(e -> refreshConfig());
        openConfigButton.addActionListener(e -> openConfigFile());
        verifyButton.addActionListener(e -> showCurrentDns());

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttonPanel.add(openConfigButton);
        buttonPanel.add(refreshButton);
        buttonPanel.add(dhcpButton);
        buttonPanel.add(verifyButton);

        debugCheck = new JCheckBox("显示调试日志");
        JButton clearLogButton = new JButton("清空日志");
        clearLogButton.addActionListener(e -> logArea.setText(""));
        debugCheck.addActionListener(e -> {
            debugScroll.setVisible(debugCheck.isSelected());
            revalidate();
        });

        logArea = new JTextArea();
        logArea.setEditable(false);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        debugScroll = new JScrollPane(logArea);
        debugScroll.setPreferredSize(new Dimension(0, 140));
        debugScroll.setVisible(false);

        JPanel debugControl = new JPanel(new FlowLayout(FlowLayout.LEFT));
        debugControl.add(debugCheck);
        debugControl.add(clearLogButton);

        JPanel debugPanel = new JPanel(new BorderLayout());
        debugPanel.add(debugControl, BorderLayout.NORTH);
        debugPanel.add(debugScroll, BorderLayout.CENTER);

        JScrollPane presetButtonScroll = new JScrollPane(presetButtonsPanel);
        presetButtonScroll.setPreferredSize(new Dimension(260, 0));

        JPanel centerPanel = new JPanel(new BorderLayout(8, 8));
        centerPanel.add(presetButtonScroll, BorderLayout.WEST);
        centerPanel.add(new JScrollPane(presetDetails), BorderLayout.CENTER);

        JPanel southPanel = new JPanel(new BorderLayout());
        southPanel.add(buttonPanel, BorderLayout.NORTH);
        southPanel.add(debugPanel, BorderLayout.CENTER);

        JPanel topPanel = new JPanel(new BorderLayout(8, 8));
        topPanel.add(top, BorderLayout.NORTH);
        topPanel.add(interfacePanel, BorderLayout.SOUTH);

        getContentPane().setLayout(new BorderLayout(10, 10));
        getContentPane().add(topPanel, BorderLayout.NORTH);
        getContentPane().add(centerPanel, BorderLayout.CENTER);
        getContentPane().add(southPanel, BorderLayout.SOUTH);
    }

    private void loadConfig() throws IOException {
        this.config = dnsService.loadConfig();
        rebuildPresetButtons(config.getPresets());
    }

    private void rebuildPresetButtons(List<DnsPreset> presets) {
        presetButtonsPanel.removeAll();
        presetButtonMap.clear();
        selectedPreset = null;
        for (DnsPreset preset : presets) {
            JButton button = new JButton(preset.getName());
            button.setPreferredSize(new Dimension(110, 70));
            button.addActionListener(e -> onPresetButtonClicked(preset));
            presetButtonsPanel.add(button);
            presetButtonMap.put(preset.getName(), button);
        }
        updateButtonStyles(); // 更新按钮样式
        presetButtonsPanel.revalidate();
        presetButtonsPanel.repaint();
        if (presets.isEmpty()) {
            presetDetails.setText("尚未配置任何 DNS 预设。\n请编辑 config/dns-presets.json 后点击“刷新配置”。");
            setActionEnabled(false);
            selectedLabel.setText("暂无预设");
        } else {
            selectPreset(presets.get(0));
        }
    }

    private void onPresetButtonClicked(DnsPreset preset) {
        selectPreset(preset);
        applySelectedPreset();
    }

    private void selectPreset(DnsPreset preset) {
        selectedPreset = preset;
        if (preset == null) {
            selectedLabel.setText("请选择 DNS 预设");
            interfaceCombo.removeAllItems();
            presetDetails.setText("");
            setActionEnabled(false);
            return;
        }
        selectedLabel.setText("当前预设: " + preset.getName());
        setActionEnabled(true);
        
        // 更新预设详情显示（使用当前选中的网卡）
        String secondary = preset.getSecondaryDns() == null || preset.getSecondaryDns().trim().isEmpty()
                ? "-" : preset.getSecondaryDns();
        DnsService.NetInterface selectedInterface = (DnsService.NetInterface) interfaceCombo.getSelectedItem();
        String interfaceName = selectedInterface != null ? selectedInterface.getName() : "加载中...";
        presetDetails.setText(String.format("名称: %s%n网卡: %s%n主 DNS: %s%n备 DNS: %s%n",
                preset.getName(),
                interfaceName,
                preset.getPrimaryDns(),
                secondary));
        
        // 如果下拉框为空，加载网卡列表
        if (interfaceCombo.getItemCount() == 0) {
            updateInterfaceCombo(preset);
        }
    }

    private void applySelectedPreset() {
        DnsPreset preset = selectedPreset;
        if (preset == null) {
            return;
        }
        DnsService.NetInterface selectedInterface = (DnsService.NetInterface) interfaceCombo.getSelectedItem();
        // 如果下拉框为空或没有选中项，尝试自动选择第一个已连接的网卡
        if (selectedInterface == null) {
            if (interfaceCombo.getItemCount() == 0) {
                // 如果下拉框为空，说明网卡列表还在加载中，等待一下
                SwingUtilities.invokeLater(() -> {
                    // 延迟100ms后重试
                    javax.swing.Timer timer = new javax.swing.Timer(100, e -> {
                        applySelectedPreset();
                        ((javax.swing.Timer) e.getSource()).stop();
                    });
                    timer.setRepeats(false);
                    timer.start();
                });
                return;
            }
            // 如果有选项但没有选中，选择第一个已连接的网卡
            for (int i = 0; i < interfaceCombo.getItemCount(); i++) {
                DnsService.NetInterface ni = interfaceCombo.getItemAt(i);
                if ("connected".equalsIgnoreCase(ni.getStatus())) {
                    interfaceCombo.setSelectedIndex(i);
                    selectedInterface = ni;
                    break;
                }
            }
            // 如果还是没有，选择第一个
            if (selectedInterface == null && interfaceCombo.getItemCount() > 0) {
                interfaceCombo.setSelectedIndex(0);
                selectedInterface = interfaceCombo.getItemAt(0);
            }
        }
        if (selectedInterface == null) {
            JOptionPane.showMessageDialog(this,
                    "未找到可用网卡",
                    "错误",
                    JOptionPane.ERROR_MESSAGE);
            return;
        }
        String interfaceName = selectedInterface.getName();
        runTask("已应用预设: " + preset.getName(), () -> {
            dnsService.applyPreset(preset, interfaceName);
            return null;
        });
    }

    private void resetSelectedInterface() {
        DnsPreset preset = selectedPreset;
        if (preset == null) {
            return;
        }
        DnsService.NetInterface selectedInterface = (DnsService.NetInterface) interfaceCombo.getSelectedItem();
        if (selectedInterface == null) {
            JOptionPane.showMessageDialog(this,
                    "请先选择网卡",
                    "错误",
                    JOptionPane.ERROR_MESSAGE);
            return;
        }
        String interfaceName = selectedInterface.getName();
        runTask("已清空 DNS: " + interfaceName, () -> {
            dnsService.resetToDhcp(interfaceName);
            return null;
        });
    }

    private void updateInterfaceCombo(DnsPreset preset) {
        // 移除所有 ActionListener 避免重复添加
        for (java.awt.event.ActionListener listener : interfaceCombo.getActionListeners()) {
            interfaceCombo.removeActionListener(listener);
        }
        interfaceCombo.removeAllItems();
        setActionEnabled(false);
        SwingWorker<java.util.List<DnsService.NetInterface>, Void> worker = new SwingWorker<java.util.List<DnsService.NetInterface>, Void>() {
            @Override
            protected java.util.List<DnsService.NetInterface> doInBackground() throws Exception {
                return dnsService.listInterfaces();
            }

            @Override
            protected void done() {
                setActionEnabled(true);
                try {
                    java.util.List<DnsService.NetInterface> interfaces = get();
                    // 只添加已连接的网卡
                    for (DnsService.NetInterface ni : interfaces) {
                        if ("connected".equalsIgnoreCase(ni.getStatus())) {
                            interfaceCombo.addItem(ni);
                        }
                    }
                    // 优先选择上次保存的网卡
                    String lastInterface = config.getLastSelectedInterface();
                    boolean found = false;
                    if (lastInterface != null && !lastInterface.trim().isEmpty()) {
                        for (int i = 0; i < interfaceCombo.getItemCount(); i++) {
                            DnsService.NetInterface ni = interfaceCombo.getItemAt(i);
                            if (ni.getName().equalsIgnoreCase(lastInterface.trim())) {
                                interfaceCombo.setSelectedIndex(i);
                                found = true;
                                break;
                            }
                        }
                    }
                    // 如果没有找到保存的网卡，选择第一个（所有显示的网卡都是已连接的）
                    if (!found && interfaceCombo.getItemCount() > 0) {
                        interfaceCombo.setSelectedIndex(0);
                    }
                    // 如果没有已连接的网卡，显示提示
                    if (interfaceCombo.getItemCount() == 0) {
                        logDebug("[WARN] 未找到已连接的网卡");
                    }
                    interfaceCombo.addActionListener(e -> onInterfaceSelected());
                    // 更新预设详情显示（使用当前选中的网卡）
                    DnsService.NetInterface currentSelected = (DnsService.NetInterface) interfaceCombo.getSelectedItem();
                    if (preset != null && currentSelected != null) {
                        String secondary = preset.getSecondaryDns() == null || preset.getSecondaryDns().trim().isEmpty()
                                ? "-" : preset.getSecondaryDns();
                        presetDetails.setText(String.format("名称: %s%n网卡: %s%n主 DNS: %s%n备 DNS: %s%n",
                                preset.getName(),
                                currentSelected.getName(),
                                preset.getPrimaryDns(),
                                secondary));
                    }
                } catch (Exception ex) {
                    logDebug("[ERROR] 加载网卡列表失败: " + ex.getMessage());
                }
            }
        };
        worker.execute();
    }

    private void onInterfaceSelected() {
        DnsService.NetInterface selected = (DnsService.NetInterface) interfaceCombo.getSelectedItem();
        if (selected == null) {
            return;
        }
        // 保存选择的网卡到配置
        String interfaceName = selected.getName();
        if (!interfaceName.equals(config.getLastSelectedInterface())) {
            config.setLastSelectedInterface(interfaceName);
            try {
                dnsService.saveConfig(config);
            } catch (IOException ex) {
                logDebug("[ERROR] 保存网卡选择失败: " + ex.getMessage());
            }
        }
        // 更新预设详情显示
        DnsPreset preset = selectedPreset;
        if (preset != null) {
            String secondary = preset.getSecondaryDns() == null || preset.getSecondaryDns().trim().isEmpty()
                    ? "-" : preset.getSecondaryDns();
            presetDetails.setText(String.format("名称: %s%n网卡: %s%n主 DNS: %s%n备 DNS: %s%n",
                    preset.getName(),
                    interfaceName,
                    preset.getPrimaryDns(),
                    secondary));
        }
    }

    private void refreshConfig() {
        runTask("配置已刷新", () -> {
            loadConfig();
            return null;
        });
    }

    private void openConfigFile() {
        try {
            Path path = dnsService.getConfigPath();
            Files.createDirectories(path.getParent());
            if (!Files.exists(path)) {
                dnsService.saveConfig(config);
            }
            Desktop.getDesktop().open(path.toFile());
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this,
                    "无法打开配置文件: " + ex.getMessage(),
                    "错误",
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private void runTask(String successMessage, Callable<Void> task) {
        setActionEnabled(false);
        SwingWorker<Void, Void> worker = new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                return task.call();
            }

            @Override
            protected void done() {
                setActionEnabled(true);
                try {
                    get();
                    // 如果是应用预设操作，更新已应用的预设并刷新按钮样式
                    if (successMessage.startsWith("已应用预设:")) {
                        appliedPreset = selectedPreset;
                        updateButtonStyles();
                        selectedLabel.setText("当前预设: " + (selectedPreset != null ? selectedPreset.getName() : "") + " ✓");
                    } else if (successMessage.startsWith("已清空 DNS:")) {
                        // 清空DNS后，清除已应用的预设状态
                        appliedPreset = null;
                        updateButtonStyles();
                        selectedLabel.setText("当前预设: " + (selectedPreset != null ? selectedPreset.getName() : ""));
                    }
                    // 移除成功弹窗，只在日志中记录
                    logDebug("[成功] " + successMessage);
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(DnsSwitcherGuiApp.this,
                            "操作失败: " + ex.getMessage(),
                            "错误",
                            JOptionPane.ERROR_MESSAGE);
                    logDebug("[ERROR] " + ex.getMessage());
                }
            }
        };
        worker.execute();
    }

    private void updateButtonStyles() {
        // 重置所有按钮样式
        for (JButton button : presetButtonMap.values()) {
            button.setBackground(null);
            button.setBorder(javax.swing.BorderFactory.createEmptyBorder(4, 4, 4, 4));
        }
        // 高亮当前已应用的预设按钮
        if (appliedPreset != null) {
            JButton appliedButton = presetButtonMap.get(appliedPreset.getName());
            if (appliedButton != null) {
                appliedButton.setBackground(new java.awt.Color(100, 200, 100)); // 浅绿色背景
                appliedButton.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(0, 150, 0), 2)); // 绿色边框
            }
        }
    }

    private void setActionEnabled(boolean enabled) {
        dhcpButton.setEnabled(enabled);
        interfaceCombo.setEnabled(enabled);
    }

    private void showCurrentDns() {
        DnsService.NetInterface selectedInterface = (DnsService.NetInterface) interfaceCombo.getSelectedItem();
        if (selectedInterface == null) {
            JOptionPane.showMessageDialog(this,
                    "请先选择网卡",
                    "错误",
                    JOptionPane.ERROR_MESSAGE);
            return;
        }
        String interfaceName = selectedInterface.getName();
        setActionEnabled(false);
        SwingWorker<String, Void> worker = new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws Exception {
                return dnsService.showDnsServers(interfaceName);
            }

            @Override
            protected void done() {
                setActionEnabled(true);
                try {
                    String result = get();
                    if (result == null || result.trim().isEmpty()) {
                        result = "netsh 未返回 DNS 信息，请确认网卡名称是否正确，或尝试以管理员权限运行。";
                    }
                    logDebug("[DNS 原始输出] " + System.lineSeparator() + result);

                    // 从 netsh 输出中提取 IPv4 地址，构造对齐良好的摘要展示
                    String[] ips = extractIpv4Addresses(result);
                    String primary = ips.length > 0 ? ips[0] : "-";
                    String secondary = ips.length > 1 ? ips[1] : "-";

                    String summary = String.format(
                            "网卡:   %s%n主 DNS: %s%n备 DNS: %s",
                            interfaceName,
                            primary,
                            secondary
                    );

                    JTextArea area = new JTextArea(summary);
                    area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
                    area.setEditable(false);
                    area.setOpaque(false);
                    JOptionPane.showMessageDialog(DnsSwitcherGuiApp.this,
                            area,
                            "当前 DNS (" + interfaceName + ")",
                            JOptionPane.INFORMATION_MESSAGE);
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(DnsSwitcherGuiApp.this,
                            "读取 DNS 失败: " + ex.getMessage(),
                            "错误",
                            JOptionPane.ERROR_MESSAGE);
                    logDebug("[ERROR] " + ex.getMessage());
                }
            }
        };
        worker.execute();
    }


    private String[] extractIpv4Addresses(String text) {
        Pattern p = Pattern.compile("\\b(\\d{1,3}(?:\\.\\d{1,3}){3})\\b");
        Matcher m = p.matcher(text);
        java.util.List<String> list = new java.util.ArrayList<String>();
        while (m.find()) {
            list.add(m.group(1));
        }
        return list.toArray(new String[list.size()]);
    }

    private void logDebug(String message) {
        SwingUtilities.invokeLater(() -> {
            logArea.append(message + System.lineSeparator());
            logArea.setCaretPosition(logArea.getDocument().getLength());
        });
    }
}


