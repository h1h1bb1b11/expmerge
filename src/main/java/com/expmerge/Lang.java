package com.expmerge;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** 语言文件加载与 {placeholder} 占位符替换。 */
public final class Lang {

    private static final String DEFAULT_LANGUAGE = "zh";
    private static final String[] SUPPORTED = {"zh", "en"};

    private static YamlConfiguration messages = new YamlConfiguration();
    private static String currentCode = DEFAULT_LANGUAGE;

    private Lang() {
    }

    /** 加载指定语言；auto 按系统语言选择，其他未知值回退到 zh。同时释放两种语言文件供服主编辑。 */
    public static void load(JavaPlugin plugin, String requested) {
        String code = requested == null ? "" : requested.trim().toLowerCase(Locale.ROOT);
        if (code.equals("auto") || code.isEmpty()) {
            code = Locale.getDefault().getLanguage().toLowerCase(Locale.ROOT).startsWith("zh") ? "zh" : "en";
        }
        if (!isSupported(code)) {
            plugin.getLogger().warning("language 仅支持 zh / en / auto，已回退到 " + DEFAULT_LANGUAGE);
            code = DEFAULT_LANGUAGE;
        }

        File dir = new File(plugin.getDataFolder(), "lang");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            plugin.getLogger().warning("无法创建语言目录: " + dir.getAbsolutePath());
            return;
        }
        for (String supported : SUPPORTED) {
            File file = new File(dir, supported + ".yml");
            if (!file.isFile()) {
                plugin.saveResource("lang/" + supported + ".yml", false);
            }
        }

        YamlConfiguration config = YamlConfiguration.loadConfiguration(new File(dir, code + ".yml"));
        // 数据目录中的语言文件缺少某个键时，回退到 jar 内置文本
        try (InputStream in = plugin.getResource("lang/" + code + ".yml")) {
            if (in != null) {
                config.setDefaults(YamlConfiguration.loadConfiguration(
                        new InputStreamReader(in, StandardCharsets.UTF_8)));
            }
        } catch (Exception e) {
            plugin.getLogger().warning("读取内置语言文件失败: " + e.getMessage());
        }
        messages = config;
        currentCode = code;
    }

    /** 读取单行文本并按 pairs（key, value 交替）替换 {key} 占位符，缺失时返回 key 本身。 */
    public static String tr(String key, Object... pairs) {
        return fill(messages.getString(key, key), pairs);
    }

    /** 读取多行文本（YAML 列表），每个元素都做占位符替换。 */
    public static List<String> trList(String key, Object... pairs) {
        List<String> raw = messages.getStringList(key);
        if (raw.isEmpty()) {
            String single = messages.getString(key);
            if (single == null) {
                return Collections.singletonList(key);
            }
            return Collections.singletonList(fill(single, pairs));
        }
        List<String> lines = new ArrayList<>(raw.size());
        for (String line : raw) {
            lines.add(fill(line, pairs));
        }
        return lines;
    }

    public static String prefix() {
        return messages.getString("prefix", "");
    }

    public static String language() {
        return currentCode;
    }

    private static String fill(String text, Object... pairs) {
        if (text == null) {
            return "";
        }
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            text = text.replace("{" + pairs[i] + "}", String.valueOf(pairs[i + 1]));
        }
        return text;
    }

    private static boolean isSupported(String code) {
        for (String supported : SUPPORTED) {
            if (supported.equals(code)) {
                return true;
            }
        }
        return false;
    }
}
