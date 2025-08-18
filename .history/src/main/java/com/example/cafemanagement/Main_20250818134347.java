package com.example.cafemanagement;

import javax.swing.*;

public class Main {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            LoginDialog login = new LoginDialog(null);
            login.setVisible(true);

            User user = login.getLoggedInUser();
            if (user != null) {
                new ModernCafeUI(user).setVisible(true);
            } else {
                System.out.println("Login cancelled or failed.");
                System.exit(0);
            }
        });
    }
}
