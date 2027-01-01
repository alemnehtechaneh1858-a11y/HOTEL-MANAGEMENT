package hotelmanagement;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Manages JDBC connections to XAMPP MySQL (local) or Cloud MySQL (TiDB Cloud, Aiven, Railway, etc.)
 * via environment variables (DB_HOST, DB_PORT, DB_NAME, DB_USER, DB_PASSWORD, DB_SSL) or db.properties.
 */
public class DatabaseConnection {
    private static final String CONFIG_FILE = "db.properties";
    private static String host = "127.0.0.1";
    private static String port = "3307";
    private static String dbName = "hotel_management";
    private static String user = "root";
    private static String password = "";
    private static String useSsl = "false";

    static {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            try {
                Class.forName("com.mysql.jdbc.Driver");
            } catch (ClassNotFoundException ignored) {}
        }
        loadOrCreateConfig();
        if (env("DB_HOST") != null) host = env("DB_HOST");
        if (env("DB_PORT") != null) port = env("DB_PORT");
        if (env("DB_NAME") != null) dbName = env("DB_NAME");
        if (env("DB_USER") != null) user = env("DB_USER");
        if (System.getenv("DB_PASSWORD") != null) password = System.getenv("DB_PASSWORD");
        if (env("DB_SSL") != null) useSsl = env("DB_SSL");
    }

    private static String env(String key) {
        String v = System.getenv(key);
        return (v != null && !v.trim().isEmpty()) ? v.trim() : null;
    }

    public static synchronized void loadOrCreateConfig() {
        File f = new File(CONFIG_FILE);
        Properties props = new Properties();
        if (f.exists()) {
            try (InputStream in = new FileInputStream(f)) {
                props.load(new InputStreamReader(in, StandardCharsets.UTF_8));
                host = props.getProperty("db.host", "127.0.0.1").trim();
                port = props.getProperty("db.port", "3307").trim();
                dbName = props.getProperty("db.name", "hotel_management").trim();
                user = props.getProperty("db.user", "root").trim();
                password = props.getProperty("db.password", "");
                useSsl = props.getProperty("db.ssl", "false").trim();
                return;
            } catch (IOException ignored) {}
        }
        props.setProperty("db.host", host);
        props.setProperty("db.port", port);
        props.setProperty("db.name", dbName);
        props.setProperty("db.user", user);
        props.setProperty("db.password", password);
        props.setProperty("db.ssl", useSsl);
        try (OutputStream out = new FileOutputStream(f)) {
            props.store(new OutputStreamWriter(out, StandardCharsets.UTF_8),
                    "International Hotel Database Settings (Change db.host to server LAN IP on 2nd PC)");
        } catch (IOException ignored) {}
    }

    public static String getHost() { return host; }
    public static String getPort() { return port; }
    public static String getDbName() { return dbName; }
    public static String getUseSsl() { return useSsl; }

    public static Connection getConnection() throws SQLException {
        boolean ssl = "true".equalsIgnoreCase(useSsl);
        if (ssl) {
            // 1. Standard TiDB Cloud Serverless / MySQL 8 TLS parameters (sends SNI + TLS 1.2/1.3)
            String tidbUrl = "jdbc:mysql://" + host + ":" + port + "/" + dbName
                    + "?sslMode=VERIFY_IDENTITY&enabledTLSProtocols=TLSv1.2,TLSv1.3"
                    + "&useUnicode=true&characterEncoding=UTF-8";
            try {
                return DriverManager.getConnection(tidbUrl, user, password);
            } catch (SQLException exTidb) {
                // 2. Fallback for self-signed / non-SNI cloud MySQL or Connector/J 5.1
                String legacySslUrl = "jdbc:mysql://" + host + ":" + port + "/" + dbName
                        + "?useSSL=true&verifyServerCertificate=false&allowPublicKeyRetrieval=true"
                        + "&useUnicode=true&characterEncoding=UTF-8";
                try {
                    return DriverManager.getConnection(legacySslUrl, user, password);
                } catch (SQLException ignored) {
                    throw exTidb;
                }
            }
        }

        // Local XAMPP / non-SSL MySQL
        String localParams = "?useSSL=false&allowPublicKeyRetrieval=true&useUnicode=true&characterEncoding=UTF-8";
        String primaryUrl = "jdbc:mysql://" + host + ":" + port + "/" + dbName + localParams;
        try {
            return DriverManager.getConnection(primaryUrl, user, password);
        } catch (SQLException exPrimary) {
            if (!"3306".equals(port) && "127.0.0.1".equals(host)) {
                try {
                    return DriverManager.getConnection(
                            "jdbc:mysql://" + host + ":3306/" + dbName + localParams, user, password);
                } catch (SQLException ignored) {}
            }
            throw exPrimary;
        }
    }
}
