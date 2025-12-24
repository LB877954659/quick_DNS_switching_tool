package com.aotudns.config;

import java.util.ArrayList;
import java.util.List;

public class AppConfig {
    private String version = "1.0"; // 配置文件版本号
    private String autoApplyPreset;
    private String lastSelectedInterface; // 上次选择的网卡名称
    private List<DnsPreset> presets = new ArrayList<>();

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

    public String getAutoApplyPreset() {
        return autoApplyPreset;
    }

    public void setAutoApplyPreset(String autoApplyPreset) {
        this.autoApplyPreset = autoApplyPreset;
    }

    public List<DnsPreset> getPresets() {
        return presets;
    }

    public void setPresets(List<DnsPreset> presets) {
        this.presets = presets;
    }

    public String getLastSelectedInterface() {
        return lastSelectedInterface;
    }

    public void setLastSelectedInterface(String lastSelectedInterface) {
        this.lastSelectedInterface = lastSelectedInterface;
    }
}

