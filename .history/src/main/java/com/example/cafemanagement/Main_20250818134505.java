package com.example.cafemanagement;

import javax.swing.*;

public class Main {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            LoginDialog login = new LoginDialog(null);
            login.setVisible(true);

            if (login.isAuthenticated()) {
                User user = login.getLoggedInUser();
                new ModernCafeUI(user).setVisible(true);
            } else {
                System.out.println("Login cancelled or failed.");
                System.exit(0);
            }
        });
    }
}
