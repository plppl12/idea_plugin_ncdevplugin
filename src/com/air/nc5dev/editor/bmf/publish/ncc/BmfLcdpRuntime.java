package com.air.nc5dev.editor.bmf.publish.ncc;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipFile;

public final class BmfLcdpRuntime {
    private static final String BASE_ACTION = "nccloud/web/codeplatform/framework/action/base/BaseAction.class";
    private static final String BUSINESS_TYPE_FILTER =
            "nccloud/web/codeplatform/framework/action/base/sqlbuilder/BusitypeSqlBuilder.class";

    private BmfLcdpRuntime() {
    }

    public static boolean usesLegacyActions(String home) throws IOException {
        if (home == null || home.isBlank()) {
            return false;
        }
        Path root = Path.of(home);
        Path web = root.resolve("hotwebs/nccloud/WEB-INF/lib");
        if (!Files.isDirectory(web)) {
            return false;
        }
        return !containsWebClass(root, BASE_ACTION);
    }

    public static boolean supportsBusinessTypeFilter(String home) throws IOException {
        if (home == null || home.isBlank()) {
            return true;
        }
        Path root = Path.of(home);
        Path deployedWeb = root.resolve("hotwebs/nccloud/WEB-INF");
        return !Files.isDirectory(deployedWeb) || containsWebClass(root, BUSINESS_TYPE_FILTER);
    }

    private static boolean containsWebClass(Path home, String entry) throws IOException {
        Path web = home.resolve("hotwebs/nccloud/WEB-INF");
        return Files.isRegularFile(web.resolve("classes").resolve(entry))
                || containsClass(web.resolve("lib"), entry)
                || containsClass(home.resolve("modules/lcdp/client/lib"), entry);
    }

    private static boolean containsClass(Path directory, String entry) throws IOException {
        if (!Files.isDirectory(directory)) {
            return false;
        }
        try (DirectoryStream<Path> jars = Files.newDirectoryStream(directory, "*.jar")) {
            for (Path jar : jars) {
                try (ZipFile zip = new ZipFile(jar.toFile())) {
                    if (zip.getEntry(entry) != null) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
