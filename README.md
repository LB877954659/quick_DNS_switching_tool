## DNS 切换工具（Java 1.8）

该工具在 **Windows** 下运行，基于 `netsh` 命令切换当前网卡的 DNS。提供预设管理、启动时自动启用指定 DNS，并保留关闭/启用预设的控制能力。可通过 `exe` 方式启动（利用 Launch4j 将 fat-jar 封装为可执行程序）。

### 功能
- 读取 `config/dns-presets.json` 中的 DNS 预设，支持多网卡多套 DNS。
- `list / apply / enable / disable / auto / dhcp / start` 多个命令，满足日常切换需求。
- `auto` 命令控制并 GUI 中提供“保存设置”按钮，以便开机自动应用。
- GUI 版本将每个预设渲染成按钮，单击立即切换，同时提供“查看当前 DNS”与“调试日志”，方便确认实际生效情况与排查失败原因。
- `maven-assembly-plugin` 生成可直接运行的 fat-jar。

### 快速开始
```powershell
# 1. 打包（需本地安装 Maven 3.x & JDK 1.8）
mvn clean package

# 2. 启动 GUI（需要管理员权限，因 netsh 需要，可用 javaw 隐藏控制台）
javaw -cp target/dns-switcher-1.0.0-jar-with-dependencies.jar com.aotudns.gui.DnsSwitcherGuiApp

# CLI 模式仍可使用：
java -jar target/dns-switcher-1.0.0-jar-with-dependencies.jar list
```

### 命令说明
```
list                 查看所有预设及状态
apply <name>         应用预设（按照配置写入主/备 DNS）
dhcp <interface>     将指定网卡 DNS 改回 DHCP
enable <name>        启用预设（允许 apply/start）
disable <name>       禁用预设
auto <name|none>     设置/关闭启动时自动应用的预设
start                立即执行 auto 中指定的预设
help                 查看帮助
```

### 配置文件
- 初次运行会把 `src/main/resources/dns-presets.json` 拷贝至 `config/dns-presets.json`。
- 每个预设包含：
  ```json
  {
    "name": "Cloudflare",
    "interfaceName": "以太网",          // netsh 中显示的网卡名字
    "primaryDns": "1.1.1.1",
    "secondaryDns": "1.0.0.1",
    "enabled": true
  }
  ```
- `autoApplyPreset` 用于控制 `start` 或无参数启动时是否自动执行该预设。设为 `""` 或使用命令 `auto none` 可关闭。

### 封装成 exe（Launch4j）
1. 安装 Launch4j（https://launch4j.sourceforge.net/），记住安装路径。
2. 打包 fat-jar：`mvn clean package`.
3. 如果想在 GUI 中操作，可直接在 Launch4j 中 `Load` 根目录下的 `launch4j-config.xml`，然后 `Build Wrapper`。配置指定入口 `com.aotudns.gui.DnsSwitcherGuiApp` 并引用 `manifest\aotuDNS.manifest` 用于请求管理员权限，如需更改权限策略或图标可直接编辑该文件。
4. 如果想自动化构建：
   ```powershell
   # 假设 Launch4j 安装在 C:\Program Files\Launch4j
   powershell -ExecutionPolicy Bypass -File scripts\build-exe.ps1 -Launch4jHome "C:\Program Files\Launch4j"
   ```
   - 该脚本会提前检查 `launch4j.exe`、生成 `dist\` 目录，并调用命令行完成封装。
   - 如需自定义配置，可增加 `-Config path\to\config.xml` 参数，或者修改仓库里的 `launch4j-config.xml`。
5. 生成的 `dist\aotuDNS.exe` 需通过“以管理员身份运行”才能修改 DNS。

> 若需完全无 JRE 依赖，也可借助第三方工具（如 `jlink + jpackage` 或 Inno Setup 搭建安装包），但这些超出 Java 8 的默认工具链。

### 注意事项
- 仅支持 Windows，且必须以管理员权限运行。
- `interfaceName` 必须与 `netsh interface show interface` 输出一致（区分大小写/空格）。
- 建议先使用 `list` 确认配置是否加载，再执行 `apply`。
- 执行前应确保已经关闭其他自动设置 DNS 的软件或策略，避免冲突。

