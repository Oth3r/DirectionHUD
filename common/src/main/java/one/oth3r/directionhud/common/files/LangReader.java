package one.oth3r.directionhud.common.files;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import one.oth3r.directionhud.DirectionHUD;
import one.oth3r.directionhud.utils.CTxT;
import one.oth3r.directionhud.utils.Utl;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** One read-only snapshot shared by the command and HUD language paths. */
public final class LangReader {
    private static final Gson JSON = new Gson();
    private static final TypeToken<Map<String,String>> STRINGS = new TypeToken<>() {};
    private static final Pattern SLOT = Pattern.compile("%%|%(?:(\\d{1,6})\\$)?[sdf]");
    private static volatile Map<String, String> translations = Map.of();

    private final String translationKey;
    private final Object[] placeholders;

    public LangReader(String translationKey, Object... placeholders) {
        this.translationKey = translationKey;
        this.placeholders = placeholders;
    }

    public static LangReader of(String key, Object... args) { return new LangReader(key, args); }

    public CTxT getTxT() {
        return format(getLanguageValue(translationKey), placeholders);
    }

    static CTxT format(String template, Object... placeholders) {
        if (template.indexOf('%') < 0) return new CTxT(template);
        var matcher = SLOT.matcher(template);
        var result = new CTxT();
        int end = 0, next = 0;
        while (matcher.find()) {
            if (end < matcher.start()) result.append(template.substring(end, matcher.start()));
            if (matcher.group().equals("%%")) result.append("%");
            else {
                int index = matcher.group(1) == null ? next++ : Integer.parseInt(matcher.group(1)) - 1;
                if (placeholders == null || index < 0 || index >= placeholders.length) result.append(matcher.group());
                else result.append(Utl.getTxTFromObj(placeholders[index]));
            }
            end = matcher.end();
        }
        if (end < template.length()) result.append(template.substring(end));
        return result;
    }

    public static void loadLanguageFile() {
        try {
            translations = load(Path.of(DirectionHUD.getData().getConfigDirectory()), FileData.getConfig().getLang());
        } catch (IOException | RuntimeException error) {
            DirectionHUD.LOGGER.warning("语言文件加载失败，保留已有翻译：" + error.getMessage());
            if (translations.isEmpty()) translations = defaults();
        }
    }

    private static Map<String,String> defaults() {
        try { return load(null, "zh_cn"); }
        catch (IOException error) { throw new IllegalStateException("内置语言文件不可用", error); }
    }

    static Map<String,String> load(Path folder, String name) throws IOException {
        String id = name != null && name.matches("[A-Za-z]{2,3}_[A-Za-z]{2,5}") ? name.toLowerCase(Locale.ROOT) : "zh_cn";
        var merged = new HashMap<String,String>();
        bundled(merged, "en_us");
        if (!"en_us".equals(id)) bundled(merged, id);
        if (folder != null) {
            for (Path path : new Path[]{folder.resolve(id + ".json"), folder.resolve("lang").resolve(id + ".json")}) {
                if (Files.isRegularFile(path)) {
                    try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                        merged.putAll(JSON.fromJson(reader, STRINGS));
                    }
                }
            }
        }
        return Map.copyOf(merged);
    }

    private static void bundled(Map<String,String> target, String id) throws IOException {
        var stream = LangReader.class.getResourceAsStream("/assets/directionhud/lang/" + id + ".json");
        if (stream == null) {
            if (id.equals("en_us")) throw new IOException("缺少内置英文语言文件");
            return;
        }
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            target.putAll(JSON.fromJson(reader, STRINGS));
        }
    }

    public static String getLanguageValue(String key) { return translations.getOrDefault(key, key); }
}
