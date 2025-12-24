package com.aotudns.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

public class ConfigService {

    private static final String CONFIG_RELATIVE_PATH = "config/dns-presets.json";
    private static final String DEFAULT_RESOURCE = "/dns-presets.json";

    private final ObjectMapper objectMapper;
    private final Path configPath;

    public ConfigService() {
        this(Paths.get(CONFIG_RELATIVE_PATH));
    }

    public ConfigService(Path configPath) {
        this.configPath = configPath;
        this.objectMapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    }

    public AppConfig loadConfig() throws IOException {
        ensureConfigExists();
        AppConfig config = objectMapper.readValue(Files.newInputStream(configPath), AppConfig.class);
        // 检查版本号，只使用当前版本的配置
        if (config.getVersion() == null || !config.getVersion().equals("1.0")) {
            throw new IOException("配置文件版本不匹配，当前支持版本: 1.0，配置文件版本: " + 
                    (config.getVersion() == null ? "未知" : config.getVersion()));
        }
        return config;
    }

    public void saveConfig(AppConfig config) throws IOException {
        Files.createDirectories(configPath.getParent());
        objectMapper.writeValue(Files.newOutputStream(configPath), config);
    }

    public Path getConfigPath() {
        return configPath;
    }

    private void ensureConfigExists() throws IOException {
        if (Files.exists(configPath)) {
            return;
        }
        Files.createDirectories(configPath.getParent());
        try (InputStream in = getClass().getResourceAsStream(DEFAULT_RESOURCE)) {
            if (in == null) {
                throw new IOException("默认配置不存在: " + DEFAULT_RESOURCE);
            }
            Files.copy(in, configPath);
        }
    }
}

