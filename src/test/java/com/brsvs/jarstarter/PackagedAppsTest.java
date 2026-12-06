package com.brsvs.jarstarter;

import java.nio.file.*;
import java.util.*;

public class PackagedAppsTest {
    public static void main(String[] args) throws Exception {
        Path root=Files.createTempDirectory("starter-apps-test-");
        try {
            Path folder=Files.createDirectories(root.resolve("rapor"));
            Files.write(folder.resolve("one.jar"),new byte[]{1});
            var first=PackagedApps.scan(root);check(first.apps().size()==1,"automatic single JAR discovery");
            Files.write(folder.resolve("two.jar"),new byte[]{2});
            check(PackagedApps.scan(root).errors().containsKey("rapor"),"ambiguous JARs rejected");
            Files.createDirectories(folder.resolve("config"));
            Files.writeString(folder.resolve("app.properties"),"name=Özel Rapor\njar=one.jar\nworkingDirectory=config\njvmArgs=-Xmx256m\nargs=\"iki kelime\"\n");
            var configured=PackagedApps.scan(root).apps().get(0);
            check(configured.name().equals("Özel Rapor") && configured.directory().equals(folder.resolve("config")),"UTF-8 descriptor and working directory");
            Files.write(folder.resolve("one.jar"),new byte[]{1,2});
            check(!PackagedApps.scan(root).apps().get(0).signature().equals(configured.signature()),"JAR replacement detected");
            Files.writeString(folder.resolve("app.properties"),"jar=../escape.jar\n");
            check(PackagedApps.scan(root).errors().containsKey("rapor"),"outside paths rejected");
            Files.delete(folder.resolve("app.properties"));Files.delete(folder.resolve("one.jar"));Files.delete(folder.resolve("two.jar"));
            check(PackagedApps.scan(root).apps().isEmpty(),"removed JAR disappears");
            check(PackagedApps.scan(root.resolve("missing")).apps().isEmpty(),"absent apps directory");
            System.out.println("PASS: packaged apps discovery, descriptor, ambiguity, replacement, containment and removal");
        } finally { try(var paths=Files.walk(root)){for(var path:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(path);} }
    }
    private static void check(boolean condition,String name){if(!condition)throw new AssertionError(name);}
}
