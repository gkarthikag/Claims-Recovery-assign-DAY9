package main.java.com.insure.recovery;


import java.io.FileInputStream;
import java.util.Properties;

public class Config {
    public final int workers;
    public final int backlogCapacity;
    public final long externalTimeoutMs;
    public final int retryLimit;
    public final int suspiciousWindowSec;
    public final int suspiciousThreshold;
    public final long throttlePauseMs;
    public final int urgentBurst;

    public Config(String[] args) {
        Properties p = new Properties();
        try (FileInputStream fis = new FileInputStream("src/main/resources/config.properties")) {
            p.load(fis);
        } catch (Exception ignore) {}

        this.workers = getArgInt(args, "--workers", Integer.parseInt(p.getProperty("workers", "8")));
        this.backlogCapacity = getArgInt(args, "--backlog", Integer.parseInt(p.getProperty("backlog", "100")));
        this.externalTimeoutMs = getArgLong(args, "--timeoutMs", Long.parseLong(p.getProperty("timeoutMs", "1500")));
        this.retryLimit = getArgInt(args, "--retries", Integer.parseInt(p.getProperty("retries", "3")));
        this.suspiciousWindowSec = getArgInt(args, "--suspiciousWindowSec", Integer.parseInt(p.getProperty("suspiciousWindowSec", "30")));
        this.suspiciousThreshold = getArgInt(args, "--suspiciousThreshold", Integer.parseInt(p.getProperty("suspiciousThreshold", "5")));
        this.throttlePauseMs = getArgLong(args, "--throttlePauseMs", Long.parseLong(p.getProperty("throttlePauseMs", "2000")));
        this.urgentBurst = getArgInt(args, "--urgentBurst", Integer.parseInt(p.getProperty("urgentBurst", "5")));
    }

    private int getArgInt(String[] args, String name, int def) {
        String v = getArg(args, name);
        return v == null ? def : Integer.parseInt(v);
    }
    private long getArgLong(String[] args, String name, long def) {
        String v = getArg(args, name);
        return v == null ? def : Long.parseLong(v);
    }
    private String getArg(String[] args, String name) {
        for (int i = 0; i < args.length - 1; i++) {
            if (args[i].equals(name)) return args[i+1];
        }
        return null;
    }
}

