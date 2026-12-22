package com.artillexstudios.jiujiuwarps.libraries;


import com.artillexstudios.axapi.AxPlugin;
import com.artillexstudios.axapi.dependencies.DependencyManagerWrapper;
import com.artillexstudios.axapi.libraries.Library;
import com.artillexstudios.axapi.libraries.Relocation;
import com.artillexstudios.axapi.utils.file.FileUtils;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public enum Libraries {

    HIKARICP("com{}zaxxer:HikariCP:7.1.0", relocation("com{}zaxxer{}hikari", "com.artillexstudios.jiujiuwarps.libs.hikari")),

    MYSQL_CONNECTOR("com{}mysql:mysql-connector-j:9.7.0", relocation("com{}mysql", "com.artillexstudios.jiujiuwarps.libs.mysql")),

//    SQLITE("org{}xerial:sqlite-jdbc:3.49.1.0"),

    H2_JDBC("com{}h2database:h2:2.1.214"),

    POSTGRESQL("org{}postgresql:postgresql:42.7.5", relocation("org{}postgresql", "com.artillexstudios.jiujiuwarps.libs.postgresql")),

    COMMONS_COLLECTIONS("org{}apache{}commons:commons-collections4:4.5.0-M2");

    private final List<Relocation> relocations = new ArrayList<>();
    private final Library library;

    public static void load(AxPlugin plugin, DependencyManagerWrapper manager) {
        // Include the canonical Central endpoint as a fallback for common dependencies.
        manager.repository("https://repo.maven.apache.org/maven2/");
        // remove legacy libs
        File libs = new File(plugin.getDataFolder(), "libs");
        if (libs.exists()) {
            FileUtils.deleteNested(libs.toPath());
        }

        String database = new com.artillexstudios.axapi.config.Config(new File(plugin.getDataFolder(), "warps.yml")).getString("database.type", "h2");
        for (Libraries lib : Libraries.values()) {
            // These original dependencies are bundled by the normal Maven build.
            if (lib == H2_JDBC || lib == HIKARICP || lib == COMMONS_COLLECTIONS) continue;
            if (lib == MYSQL_CONNECTOR && !database.equalsIgnoreCase("mysql")) continue;
            if (lib == POSTGRESQL && !database.equalsIgnoreCase("postgresql")) continue;
            for (Relocation relocation : lib.relocations()) {
                manager.relocate(relocation);
            }
            FetchResult result = lib.fetchLibrary();
            if (result.failed()) break;
            manager.dependency(result.library());
        }
    }

    public record FetchResult(Library library, boolean exception) {
        public boolean failed() {
            return library == null && exception;
        }
    }

    @NotNull
    public FetchResult fetchLibrary() {
        return new FetchResult(this.library, false);
    }

    private static Relocation relocation(String from, String to) {
        return new Relocation(from.replace("{}", "."), to);
    }

    public List<Relocation> relocations() {
        return this.relocations;
    }

    Libraries(String lib, Relocation... relocation) {
        this(lib);
        this.relocations.addAll(Arrays.stream(relocation).toList());
    }

    Libraries(String lib) {
        String[] split = lib.replace("{}", ".").split(":");
        this.library = new Library(split[0], split[1], split[2], null, List.of());
    }
}
