package com.aotudns.service;

import com.aotudns.config.AppConfig;
import com.aotudns.config.ConfigService;
import com.aotudns.config.DnsPreset;
import com.aotudns.system.CommandResult;
import com.aotudns.system.NetshExecutor;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

public class DnsService {

    private final ConfigService configService;
    private final NetshExecutor netshExecutor;
    private Consumer<String> logger = message -> {
    };

    public static class NetInterface {
        private final int index;
        private final String metric;
        private final String mtu;
        private final String status;
        private final String name;

        public NetInterface(int index, String metric, String mtu, String status, String name) {
            this.index = index;
            this.metric = metric;
            this.mtu = mtu;
            this.status = status;
            this.name = name;
        }

        public int getIndex() {
            return index;
        }

        public String getMetric() {
            return metric;
        }

        public String getMtu() {
            return mtu;
        }

        public String getStatus() {
            return status;
        }

        public String getName() {
            return name;
        }

        @Override
        public String toString() {
            return String.format("%s (Idx=%d, 状态=%s)", name, index, status);
        }
    }

    public DnsService(ConfigService configService, NetshExecutor netshExecutor) {
        this.configService = configService;
        this.netshExecutor = netshExecutor;
    }

    public void setLogger(Consumer<String> logger) {
        this.logger = logger == null ? message -> {
        } : logger;
    }

    private void log(String message) {
        logger.accept(message);
    }

    public AppConfig loadConfig() throws IOException {
        return configService.loadConfig();
    }

    public void saveConfig(AppConfig config) throws IOException {
        configService.saveConfig(config);
    }

    public java.nio.file.Path getConfigPath() {
        return configService.getConfigPath();
    }

    public Optional<DnsPreset> findPreset(AppConfig config, String name) {
        return config.getPresets()
                .stream()
                .filter(p -> p.getName() != null && p.getName().equalsIgnoreCase(name))
                .findFirst();
    }

    public void setPresetEnabled(AppConfig config, String name, boolean enabled) throws IOException {
        DnsPreset preset = findPreset(config, name)
                .orElseThrow(() -> new IllegalArgumentException("未找到预设: " + name));
        preset.setEnabled(enabled);
        saveConfig(config);
    }

    public void applyPreset(DnsPreset preset, String interfaceName) throws IOException {
        validatePreset(preset);
        if (interfaceName == null || interfaceName.trim().isEmpty()) {
            throw new IllegalArgumentException("网卡名称不能为空");
        }
        log("开始应用预设: " + preset.getName() + " (网卡: " + interfaceName + ")");
        List<String> deleteArgs = new ArrayList<>();
        deleteArgs.add("interface");
        deleteArgs.add("ipv4");
        deleteArgs.add("delete");
        deleteArgs.add("dnsservers");
        deleteArgs.add("name=" + interfaceName.trim());
        // 某些系统下语法为 "all"，某些为 "address=all"，这里优先尝试 "address=all"，失败则退回 "all"
        deleteArgs.add("address=all");
        try {
            execute(deleteArgs, "清理旧DNS");
        } catch (IOException ex) {
            log("使用 address=all 清理DNS失败，尝试使用 all 语法: " + ex.getMessage());
            List<String> fallback = new ArrayList<>();
            fallback.add("interface");
            fallback.add("ipv4");
            fallback.add("delete");
            fallback.add("dnsservers");
            fallback.add("name=" + interfaceName.trim());
            fallback.add("all");
            try {
                execute(fallback, "清理旧DNS(all)");
            } catch (IOException ex2) {
                // 如果两种语法都失败，则记录日志但继续后续设置，避免整个流程中断
                log("清理旧DNS两种语法均失败，将直接覆盖写入新DNS: " + ex2.getMessage());
            }
        }

        List<String> primaryArgs = new ArrayList<>();
        primaryArgs.add("interface");
        primaryArgs.add("ipv4");
        primaryArgs.add("set");
        primaryArgs.add("dnsservers");
        primaryArgs.add("name=" + interfaceName.trim());
        // 兼容中文本地化 netsh：static 后直接跟 IP 和 primary
        primaryArgs.add("static");
        primaryArgs.add(preset.getPrimaryDns());
        primaryArgs.add("primary");
        primaryArgs.add("validate=no"); // 跳过 DNS 验证，避免因网络问题导致延迟
        execute(primaryArgs, "设置主DNS");

        if (preset.getSecondaryDns() != null && !preset.getSecondaryDns().trim().isEmpty()) {
            if (preset.getSecondaryDns().trim().equals(preset.getPrimaryDns().trim())) {
                log("备DNS与主DNS相同，跳过添加。");
                return;
            }
            List<String> secondaryArgs = new ArrayList<>();
            secondaryArgs.add("interface");
            secondaryArgs.add("ipv4");
            secondaryArgs.add("add");
            secondaryArgs.add("dnsservers");
            secondaryArgs.add("name=" + interfaceName.trim());
            secondaryArgs.add("address=" + preset.getSecondaryDns().trim());
            secondaryArgs.add("index=2");
            secondaryArgs.add("validate=no"); // 跳过 DNS 验证，避免因网络问题导致延迟
            try {
                execute(secondaryArgs, "设置备DNS");
            } catch (IOException ex) {
                String msg = ex.getMessage() == null ? "" : ex.getMessage();
                if (msg.contains("此对象已在列表中") || msg.toLowerCase().contains("already in the list")) {
                    log("备DNS已存在，忽略该错误。");
                } else {
                    throw ex;
                }
            }
        }
    }

    public void resetToDhcp(String interfaceName) throws IOException {
        if (interfaceName == null || interfaceName.trim().isEmpty()) {
            throw new IllegalArgumentException("网卡名称不能为空");
        }
        
        // 先尝试删除所有DNS服务器
        List<String> deleteArgs = new ArrayList<>();
        deleteArgs.add("interface");
        deleteArgs.add("ipv4");
        deleteArgs.add("delete");
        deleteArgs.add("dnsservers");
        deleteArgs.add("name=" + interfaceName.trim());
        deleteArgs.add("address=all");
        try {
            execute(deleteArgs, "清空DNS");
        } catch (IOException ex) {
            log("使用 address=all 清空DNS失败，尝试使用 all 语法: " + ex.getMessage());
            List<String> fallback = new ArrayList<>();
            fallback.add("interface");
            fallback.add("ipv4");
            fallback.add("delete");
            fallback.add("dnsservers");
            fallback.add("name=" + interfaceName.trim());
            fallback.add("all");
            try {
                execute(fallback, "清空DNS(all)");
            } catch (IOException ex2) {
                // 如果删除失败，尝试设置为none
                log("删除DNS失败，尝试设置为none: " + ex2.getMessage());
                List<String> setNoneArgs = new ArrayList<>();
                setNoneArgs.add("interface");
                setNoneArgs.add("ipv4");
                setNoneArgs.add("set");
                setNoneArgs.add("dnsservers");
                setNoneArgs.add("name=" + interfaceName.trim());
                setNoneArgs.add("static");
                setNoneArgs.add("none");
                execute(setNoneArgs, "清空DNS(none)");
            }
        }
    }

    public String showDnsServers(String interfaceName) throws IOException {
        List<String> args = new ArrayList<>();
        args.add("interface");
        args.add("ipv4");
        args.add("show");
        args.add("dnsservers");
        args.add("name=" + interfaceName.trim());
        CommandResult result = execute(args, "查询DNS");
        return result.getStdout().isEmpty() ? result.getStderr() : result.getStdout();
    }

    public List<NetInterface> listInterfaces() throws IOException {
        List<String> args = new ArrayList<>();
        args.add("interface");
        args.add("ipv4");
        args.add("show");
        args.add("interfaces");
        CommandResult result = execute(args, "查询网卡");
        String output = result.getStdout();
        List<NetInterface> list = new ArrayList<>();
        if (output == null) {
            return list;
        }
        String[] lines = output.split("\\r?\\n");
        boolean inTable = false;
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (!inTable) {
                if (line.startsWith("Idx") || line.startsWith("IDX") || line.startsWith("索引")) {
                    inTable = true;
                }
                continue;
            }
            // 期望格式: Idx  Met   MTU   状态   名称
            String normalized = raw;
            // 使用多个空格作为分隔符，但保留名称字段中的空格
            String[] parts = normalized.trim().split("\\s+");
            if (parts.length < 5) {
                continue;
            }
            try {
                int index = Integer.parseInt(parts[0]);
                String metric = parts[1];
                String mtu = parts[2];
                String status = parts[3];
                // 名称可能包含空格，将剩余部分拼回去
                StringBuilder nameBuilder = new StringBuilder();
                for (int i = 4; i < parts.length; i++) {
                    if (i > 4) {
                        nameBuilder.append(' ');
                    }
                    nameBuilder.append(parts[i]);
                }
                String name = nameBuilder.toString();
                list.add(new NetInterface(index, metric, mtu, status, name));
            } catch (NumberFormatException ignored) {
                // 非数据行，跳过
            }
        }
        return list;
    }

    private CommandResult execute(List<String> args, String action) throws IOException {
        try {
            String command = "netsh " + String.join(" ", args);
            log("[CMD] " + command);
            CommandResult result = netshExecutor.run(args);
            log(String.format("[RESULT] exit=%d, stdout=%s, stderr=%s",
                    result.getExitCode(),
                    result.getStdout(),
                    result.getStderr()));
            if (!result.isSuccess()) {
                String message = result.getStderr().isEmpty() ? result.getStdout() : result.getStderr();
                throw new IOException(action + "失败 (exitCode=" + result.getExitCode() + "): " + message.trim());
            }
            return result;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(action + "被中断", e);
        }
    }


    private void validatePreset(DnsPreset preset) {
        if (preset == null) {
            throw new IllegalArgumentException("预设不能为空");
        }
        // 不再检查interfaceName，因为现在从GUI选择
        if (preset.getPrimaryDns() == null || preset.getPrimaryDns().trim().isEmpty()) {
            throw new IllegalArgumentException("预设缺少主DNS");
        }
    }
}

