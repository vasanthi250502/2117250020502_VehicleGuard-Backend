package com.vehicleguard.database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public final class DBConnection {

    private DBConnection() {
    }

    public static Connection getConnection() throws SQLException {

        String host = System.getenv("DB_HOST");
        String port = System.getenv("DB_PORT");
        String database = System.getenv("DB_NAME");
        String user = System.getenv("DB_USER");
        String password = System.getenv("DB_PASSWORD");

        if (host == null || port == null ||
            database == null || user == null ||
            password == null) {

            throw new SQLException(
                "Database environment variables are missing!"
            );
        }

        String url = "jdbc:mysql://" + host + ":" + port + "/"
                + database + "?sslMode=REQUIRED";

        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new SQLException(
                "MySQL JDBC Driver not found!", e
            );
        }

        return DriverManager.getConnection(url, user, password);
    }
}
