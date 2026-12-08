package com.air.nc5dev.editor.bmf.publish.lcdp;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipFile;

final class BmfLcdpRuntime {
    private static final String BASE_ACTION = "nccloud/web/codeplatform/framework/action/base/BaseAction.class";

    private BmfLcdpRuntime() {
    }

    static boolean usesLegacyActions(String home) throws IOException {
        if (home == null || home.isBlank()) {
            return false;
        }
        Path root = Path.of(home);
        Path web = root.resolve("hotwebs/nccloud/WEB-INF/lib");
        if (!Files.isDirectory(web)) {
            return false;
        }
        return !containsBaseAction(web) && !containsBaseAction(root.resolve("modules/lcdp/client/lib"));
    }

    private static boolean containsBaseAction(Path directory) throws IOException {
        if (!Files.isDirectory(directory)) {
            return false;
        }
        try (DirectoryStream<Path> jars = Files.newDirectoryStream(directory, "*.jar")) {
            for (Path jar : jars) {
                try (ZipFile zip = new ZipFile(jar.toFile())) {
                    if (zip.getEntry(BASE_ACTION) != null) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
