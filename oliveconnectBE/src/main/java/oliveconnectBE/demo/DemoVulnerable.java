package oliveconnectBE.demo;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

/** DEMO RAPPORT : failles volontaires pour Semgrep et SonarQube. Jamais fusionné. */
public class DemoVulnerable {

    private static final String PASSWORD = "admin123";

    public ResultSet findUser(String name) throws Exception {
        Connection c = DriverManager.getConnection("jdbc:mysql://localhost/db", "root", PASSWORD);
        Statement s = c.createStatement();
        return s.executeQuery("SELECT * FROM users WHERE name = '" + name + "'");
    }

    public void run(String cmd) throws Exception {
        Runtime.getRuntime().exec(cmd);
    }

    public int division(String s) {
        String value = null;
        if (s.isEmpty()) {
            return value.length();
        }
        return 10 / Integer.parseInt(s);
    }
}
