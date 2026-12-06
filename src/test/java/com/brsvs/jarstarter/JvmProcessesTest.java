package com.brsvs.jarstarter;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Base64;

public class JvmProcessesTest {
    public static void main(String[] args) throws Exception {
        if (args.length > 0) { System.out.println("READY"); System.out.flush(); Thread.sleep(60000); return; }
        String path = "C:\\Java\\özel klasör\\bin\\java.exe";
        var parsed = JvmProcesses.parse("123\t42\t"+encode("java.exe")+"\t"+encode(path)+"\t"+encode("java -jar \"örnek uygulama.jar\"\t--arg")+"\t2026-12-06T01:02:03.0000000Z\t1048576\t15000000");
        check(parsed.pid()==123 && parsed.parentPid()==42 && parsed.executable().equals(path) && parsed.cpuSeconds()==1.5 && parsed.workingSetBytes()==1048576, "Unicode and numeric fields");
        var unavailable=JvmProcesses.parse("1\t0\t"+encode("javaw.exe")+"\t\t\t\t-1\t-1");
        check(unavailable.started()==null && unavailable.executable().isEmpty() && unavailable.workingSetBytes()==-1,"inaccessible fields");
        if (System.getProperty("os.name").startsWith("Windows")) {
            var child=new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin",JarSupport.javaName()).toString(),"-cp",System.getProperty("java.class.path"),JvmProcessesTest.class.getName(),"child").redirectErrorStream(true).start();
            try {
                check(new java.io.BufferedReader(new java.io.InputStreamReader(child.getInputStream())).readLine().equals("READY"),"external JVM started");
                var snapshot=JvmProcesses.snapshot();
                var self=snapshot.stream().filter(info->info.pid()==ProcessHandle.current().pid()).findFirst().orElseThrow();
                var external=snapshot.stream().filter(info->info.pid()==child.pid()).findFirst().orElseThrow();
                check(external.parentPid()==ProcessHandle.current().pid() && external.workingSetBytes()>0 && external.started()!=null && external.command().contains("child"),"live external JVM metrics");
                check(!self.executable().isBlank(),"current JVM path");
            } finally { child.destroyForcibly();child.waitFor(); }
        }
        System.out.println("PASS: JVM process parsing, inaccessible fields, live Windows snapshot, external process metrics");
    }
    private static String encode(String text){return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));}
    private static void check(boolean condition,String name){if(!condition)throw new AssertionError(name);}
}
