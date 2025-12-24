package com.aotudns.cli;

import com.aotudns.config.AppConfig;
import com.aotudns.config.ConfigService;
import com.aotudns.config.DnsPreset;
import com.aotudns.service.DnsService;
import com.aotudns.system.NetshExecutor;

import java.io.IOException;

public class DnsSwitcherApp {

    private final DnsService dnsService;

    public DnsSwitcherApp() {
        this.dnsService = new DnsService(new ConfigService(), new NetshExecutor());
    }

    public static void main(String[] args) {
        DnsSwitcherApp app = new DnsSwitcherApp();
        app.run(args);
    }

    private void run(String[] args) {
        if (args.length == 0) {
            autoApplyIfConfigured();
            printHelp();
            return;
        }
        String command = args[0].toLowerCase();
        try {
            switch (command) {
                case "list":
                    listPresets();
                    break;
                case "apply":
                    requireArgs(args, 2);
                    applyPreset(args[1]);
                    break;
                case "dhcp":
                    requireArgs(args, 2);
                    dnsService.resetToDhcp(args[1]);
                    System.out.println("已切回DHCP: " + args[1]);
                    break;
                case "enable":
                    requireArgs(args, 2);
                    togglePreset(args[1], true);
                    break;
                case "disable":
                    requireArgs(args, 2);
                    togglePreset(args[1], false);
                    break;
                case "auto":
                    requireArgs(args, 2);
                    setAutoPreset(args[1]);
                    break;
                case "start":
                    autoApplyIfConfigured();
                    break;
                case "help":
                default:
                    printHelp();
                    break;
            }
        } catch (Exception ex) {
            System.err.println("操作失败: " + ex.getMessage());
        }
    }

    private void listPresets() throws IOException {
        AppConfig config = dnsService.loadConfig();
        System.out.println("配置文件: " + dnsService.getConfigPath().toString());
        for (DnsPreset preset : config.getPresets()) {
            System.out.println(String.format("- %s [网卡=%s, 主DNS=%s, 备DNS=%s]",
                    preset.getName(),
                    preset.getInterfaceName(),
                    preset.getPrimaryDns(),
                    preset.getSecondaryDns() == null ? "-" : preset.getSecondaryDns()));
        }
        if (config.getAutoApplyPreset() != null && !config.getAutoApplyPreset().trim().isEmpty()) {
            System.out.println("开机自动应用: " + config.getAutoApplyPreset());
        } else {
            System.out.println("开机自动应用: 已关闭");
        }
    }

    private void applyPreset(String name) throws IOException {
        AppConfig config = dnsService.loadConfig();
        DnsPreset preset = dnsService.findPreset(config, name)
                .orElseThrow(() -> new IllegalArgumentException("未找到预设: " + name));
        // CLI模式下，尝试获取第一个连接的网卡
        java.util.List<DnsService.NetInterface> interfaces = dnsService.listInterfaces();
        String interfaceName = interfaces.stream()
                .filter(iface -> "connected".equalsIgnoreCase(iface.getStatus()))
                .findFirst()
                .map(DnsService.NetInterface::getName)
                .orElseThrow(() -> new IOException("未找到已连接的网卡"));
        dnsService.applyPreset(preset, interfaceName);
        System.out.println("已应用预设: " + preset.getName() + " (网卡: " + interfaceName + ")");
    }

    private void togglePreset(String name, boolean enabled) throws IOException {
        AppConfig config = dnsService.loadConfig();
        dnsService.setPresetEnabled(config, name, enabled);
        System.out.println(String.format("预设 %s 已设置为 %s",
                name, enabled ? "启用" : "禁用"));
    }

    private void setAutoPreset(String name) throws IOException {
        AppConfig config = dnsService.loadConfig();
        if ("none".equalsIgnoreCase(name) || "off".equalsIgnoreCase(name)) {
            config.setAutoApplyPreset("");
        } else {
            dnsService.findPreset(config, name)
                    .orElseThrow(() -> new IllegalArgumentException("未找到预设: " + name));
            config.setAutoApplyPreset(name);
        }
        dnsService.saveConfig(config);
        System.out.println("自动启用预设设置成功: " +
                (config.getAutoApplyPreset() == null || config.getAutoApplyPreset().isEmpty()
                        ? "已关闭"
                        : config.getAutoApplyPreset()));
    }

    private void autoApplyIfConfigured() {
        try {
            AppConfig config = dnsService.loadConfig();
            if (config.getAutoApplyPreset() == null || config.getAutoApplyPreset().trim().isEmpty()) {
                return;
            }
            DnsPreset preset = dnsService.findPreset(config, config.getAutoApplyPreset())
                    .orElseThrow(() -> new IllegalArgumentException("自动应用预设不存在: " + config.getAutoApplyPreset()));
            // CLI模式下，尝试获取第一个连接的网卡
            java.util.List<DnsService.NetInterface> interfaces = dnsService.listInterfaces();
            String interfaceName = interfaces.stream()
                    .filter(iface -> "connected".equalsIgnoreCase(iface.getStatus()))
                    .findFirst()
                    .map(DnsService.NetInterface::getName)
                    .orElseThrow(() -> new IOException("未找到已连接的网卡"));
            dnsService.applyPreset(preset, interfaceName);
            System.out.println("已自动应用预设: " + preset.getName() + " (网卡: " + interfaceName + ")");
        } catch (Exception ex) {
            System.err.println("自动应用失败: " + ex.getMessage());
        }
    }

    private void printHelp() {
        System.out.println("DNS 切换器用法:");
        System.out.println("  list                查看可用预设");
        System.out.println("  apply <name>        应用指定预设 (需管理员权限)");
        System.out.println("  dhcp <interface>    将指定网卡切回DHCP");
        System.out.println("  enable <name>       启用预设");
        System.out.println("  disable <name>      禁用预设");
        System.out.println("  auto <name|none>    设置/关闭开机自动启用预设");
        System.out.println("  start               如果配置了自动启用则立即执行");
        System.out.println("  help                查看此帮助");
    }

    private void requireArgs(String[] args, int minLength) {
        if (args.length < minLength) {
            throw new IllegalArgumentException("参数不足，输入 help 查看示例");
        }
    }
}

