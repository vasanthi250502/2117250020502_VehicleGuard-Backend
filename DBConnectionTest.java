package com.vehicleguard.database;

import java.sql.Connection;

public class DBConnectionTest {

    public static void main(String[] args) {

        Connection con = null;

        try {
            con = DBConnection.getConnection();

            if (con != null && !con.isClosed()) {
                System.out.println("================================");
                System.out.println("DATABASE CONNECTED SUCCESSFULLY!");
                System.out.println("Database Name: " + con.getCatalog());
                System.out.println("================================");
            }

        } catch (Exception e) {

            System.out.println("DATABASE CONNECTION FAILED!");
            e.printStackTrace();

        } finally {

            try {
                if (con != null) {
                    con.close();
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }
}